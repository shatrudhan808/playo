package com.playvo.player.data.mediastore

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.core.content.ContextCompat
import com.playvo.player.connectivity.NetworkStreamValidator
import com.playvo.player.domain.model.LibraryPermissionState
import com.playvo.player.domain.model.MediaItemModel
import com.playvo.player.domain.model.MediaType
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.URI
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MediaStoreScanner @Inject constructor(
    @ApplicationContext private val context: Context
) {

    fun requiredMediaPermissions(): Array<String> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            arrayOf(
                Manifest.permission.READ_MEDIA_AUDIO,
                Manifest.permission.READ_MEDIA_VIDEO
            )
        } else {
            arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
    }

    fun checkPermissionState(): LibraryPermissionState {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val audioGranted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_MEDIA_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            val videoGranted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_MEDIA_VIDEO
            ) == PackageManager.PERMISSION_GRANTED

            when {
                audioGranted && videoGranted -> LibraryPermissionState.GRANTED
                audioGranted || videoGranted -> LibraryPermissionState.PARTIAL
                else -> LibraryPermissionState.DENIED
            }
        } else {
            val readGranted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
            if (readGranted) LibraryPermissionState.GRANTED else LibraryPermissionState.DENIED
        }
    }

    fun hasAudioPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_MEDIA_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
        }
    }

    fun hasVideoPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_MEDIA_VIDEO
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
        }
    }

    suspend fun scanAllMedia(
        hideShortAudioClips: Boolean,
        hideVoiceNotesAndRecordings: Boolean = false
    ): List<MediaItemModel> =
        withContext(Dispatchers.IO) {
            val results = mutableListOf<MediaItemModel>()
            if (hasAudioPermission()) {
                results += scanAudio(hideShortAudioClips, hideVoiceNotesAndRecordings)
            }
            if (hasVideoPermission()) {
                results += scanVideos()
            }
            results
        }

    private fun scanAudio(
        hideShortAudioClips: Boolean,
        hideVoiceNotesAndRecordings: Boolean = false
    ): List<MediaItemModel> {
        val items = mutableListOf<MediaItemModel>()
        val contentUri = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val minDurationMs = if (hideShortAudioClips) 10_000L else 1_000L
        val legacyGenreMap = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            buildLegacyGenreMap()
        } else {
            emptyMap()
        }

        val projection = buildList {
            add(MediaStore.Audio.Media._ID)
            add(MediaStore.Audio.Media.TITLE)
            add(MediaStore.Audio.Media.DISPLAY_NAME)
            add(MediaStore.Audio.Media.ARTIST)
            add(MediaStore.Audio.Media.ALBUM)
            add(MediaStore.Audio.Media.ALBUM_ID)
            add(MediaStore.Audio.Media.DURATION)
            add(MediaStore.Audio.Media.SIZE)
            add(MediaStore.Audio.Media.MIME_TYPE)
            add(MediaStore.Audio.Media.DATE_ADDED)
            add(MediaStore.Audio.Media.DATA)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Audio.Media.RELATIVE_PATH)
                add(MediaStore.Audio.Media.BUCKET_DISPLAY_NAME)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                add(MediaStore.Audio.Media.BITRATE)
                add(MediaStore.Audio.Media.GENRE)
            }
        }.toTypedArray()

        val selection = if (hideShortAudioClips) {
            "(${MediaStore.Audio.Media.IS_MUSIC} != 0 OR ${MediaStore.Audio.Media.DURATION} >= ?) AND ${MediaStore.Audio.Media.DURATION} >= ?"
        } else {
            "${MediaStore.Audio.Media.IS_MUSIC} != 0 OR ${MediaStore.Audio.Media.DURATION} >= ?"
        }
        val selectionArgs = if (hideShortAudioClips) {
            arrayOf(minDurationMs.toString(), minDurationMs.toString())
        } else {
            arrayOf(minDurationMs.toString())
        }

        context.contentResolver.query(
            contentUri,
            projection,
            selection,
            selectionArgs,
            "${MediaStore.Audio.Media.DATE_ADDED} DESC"
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val titleCol = cursor.getColumnIndex(MediaStore.Audio.Media.TITLE)
            val nameCol = cursor.getColumnIndex(MediaStore.Audio.Media.DISPLAY_NAME)
            val artistCol = cursor.getColumnIndex(MediaStore.Audio.Media.ARTIST)
            val albumCol = cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM)
            val albumIdCol = cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM_ID)
            val durationCol = cursor.getColumnIndex(MediaStore.Audio.Media.DURATION)
            val sizeCol = cursor.getColumnIndex(MediaStore.Audio.Media.SIZE)
            val mimeCol = cursor.getColumnIndex(MediaStore.Audio.Media.MIME_TYPE)
            val dateCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATE_ADDED)
            val dataCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATA)
            val relPathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                cursor.getColumnIndex(MediaStore.Audio.Media.RELATIVE_PATH)
            } else -1
            val bucketCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                cursor.getColumnIndex(MediaStore.Audio.Media.BUCKET_DISPLAY_NAME)
            } else -1
            val bitrateCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                cursor.getColumnIndex(MediaStore.Audio.Media.BITRATE)
            } else -1
            val genreCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                cursor.getColumnIndex(MediaStore.Audio.Media.GENRE)
            } else -1

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                val duration = if (durationCol >= 0) cursor.getLong(durationCol) else 0L
                if (hideShortAudioClips && duration < 10_000L) continue

                val displayName = if (nameCol >= 0) cursor.getString(nameCol).orEmpty() else ""
                val rawTitle = if (titleCol >= 0) cursor.getString(titleCol).orEmpty() else ""
                val title = rawTitle.ifBlank { displayName.substringBeforeLast('.') }.ifBlank { "Untitled Audio" }

                val rawArtist = if (artistCol >= 0) cursor.getString(artistCol).orEmpty() else ""
                val artist = if (rawArtist.isBlank() || rawArtist == "<unknown>") "Unknown Artist" else rawArtist

                val rawAlbum = if (albumCol >= 0) cursor.getString(albumCol).orEmpty() else ""
                val album = if (rawAlbum.isBlank() || rawAlbum == "<unknown>") "Unknown Album" else rawAlbum

                val albumId = if (albumIdCol >= 0) cursor.getLong(albumIdCol) else 0L
                val size = if (sizeCol >= 0) cursor.getLong(sizeCol) else 0L
                val mimeType = if (mimeCol >= 0) cursor.getString(mimeCol).orEmpty() else "audio/*"
                val dateAdded = if (dateCol >= 0) cursor.getLong(dateCol) else 0L
                val dataPath = if (dataCol >= 0) cursor.getString(dataCol).orEmpty() else ""
                val relativePath = if (relPathCol >= 0) cursor.getString(relPathCol).orEmpty() else ""
                val bucketName = if (bucketCol >= 0) cursor.getString(bucketCol).orEmpty() else ""
                val bitrate = if (bitrateCol >= 0) cursor.getInt(bitrateCol) else 0
                val rawGenre = if (genreCol >= 0) {
                    cursor.getString(genreCol).orEmpty()
                } else {
                    legacyGenreMap[id].orEmpty()
                }
                val genre = if (rawGenre.isBlank() || rawGenre == "<unknown>") "Uncategorized" else rawGenre

                val (folderName, folderPath) = resolveFolder(relativePath, bucketName, dataPath)
                if (hideVoiceNotesAndRecordings && isVoiceNoteOrSystemAudio(dataPath, relativePath, folderName)) {
                    continue
                }
                val itemUri = ContentUris.withAppendedId(contentUri, id).toString()
                val artworkUri = if (albumId > 0L) {
                    "content://media/external/audio/albumart/$albumId"
                } else {
                    null
                }

                items += MediaItemModel(
                    id = "audio_$id",
                    mediaStoreId = id,
                    uriString = itemUri,
                    title = title,
                    artist = artist,
                    album = album,
                    albumId = albumId,
                    folderName = folderName,
                    folderPath = folderPath,
                    durationMs = duration,
                    sizeBytes = size,
                    mimeType = mimeType.ifBlank { "audio/*" },
                    dateAddedSec = dateAdded,
                    bitrate = bitrate,
                    artworkUriString = artworkUri,
                    type = MediaType.AUDIO,
                    genre = genre
                )
            }
        }
        return items
    }

    private fun isVoiceNoteOrSystemAudio(
        dataPath: String,
        relativePath: String,
        folderName: String
    ): Boolean {
        val haystack = "$dataPath|$relativePath|$folderName".lowercase()
        return EXCLUDED_VOICE_AND_SYSTEM_TOKENS.any { token -> haystack.contains(token) }
    }

    private fun buildLegacyGenreMap(): Map<Long, String> {
        val result = mutableMapOf<Long, String>()
        runCatching {
            context.contentResolver.query(
                MediaStore.Audio.Genres.EXTERNAL_CONTENT_URI,
                arrayOf(MediaStore.Audio.Genres._ID, MediaStore.Audio.Genres.NAME),
                null,
                null,
                null
            )?.use { gCursor ->
                val gidCol = gCursor.getColumnIndex(MediaStore.Audio.Genres._ID)
                val gNameCol = gCursor.getColumnIndex(MediaStore.Audio.Genres.NAME)
                if (gidCol < 0 || gNameCol < 0) return result
                while (gCursor.moveToNext()) {
                    val gid = gCursor.getLong(gidCol)
                    val gName = gCursor.getString(gNameCol).orEmpty().trim()
                    if (gName.isBlank()) continue
                    val membersUri = MediaStore.Audio.Genres.Members.getContentUri("external", gid)
                    context.contentResolver.query(
                        membersUri,
                        arrayOf(MediaStore.Audio.Genres.Members.AUDIO_ID),
                        null,
                        null,
                        null
                    )?.use { mCursor ->
                        val aidCol = mCursor.getColumnIndex(MediaStore.Audio.Genres.Members.AUDIO_ID)
                        if (aidCol >= 0) {
                            while (mCursor.moveToNext()) {
                                result.putIfAbsent(mCursor.getLong(aidCol), gName)
                            }
                        }
                    }
                }
            }
        }
        return result
    }

    private fun scanVideos(): List<MediaItemModel> {
        val items = mutableListOf<MediaItemModel>()
        val contentUri = MediaStore.Video.Media.EXTERNAL_CONTENT_URI

        val projection = buildList {
            add(MediaStore.Video.Media._ID)
            add(MediaStore.Video.Media.TITLE)
            add(MediaStore.Video.Media.DISPLAY_NAME)
            add(MediaStore.Video.Media.DURATION)
            add(MediaStore.Video.Media.SIZE)
            add(MediaStore.Video.Media.MIME_TYPE)
            add(MediaStore.Video.Media.DATE_ADDED)
            add(MediaStore.Video.Media.WIDTH)
            add(MediaStore.Video.Media.HEIGHT)
            add(MediaStore.Video.Media.DATA)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Video.Media.RELATIVE_PATH)
                add(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                add(MediaStore.Video.Media.BITRATE)
            }
        }.toTypedArray()

        context.contentResolver.query(
            contentUri,
            projection,
            null,
            null,
            "${MediaStore.Video.Media.DATE_ADDED} DESC"
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
            val titleCol = cursor.getColumnIndex(MediaStore.Video.Media.TITLE)
            val nameCol = cursor.getColumnIndex(MediaStore.Video.Media.DISPLAY_NAME)
            val durationCol = cursor.getColumnIndex(MediaStore.Video.Media.DURATION)
            val sizeCol = cursor.getColumnIndex(MediaStore.Video.Media.SIZE)
            val mimeCol = cursor.getColumnIndex(MediaStore.Video.Media.MIME_TYPE)
            val dateCol = cursor.getColumnIndex(MediaStore.Video.Media.DATE_ADDED)
            val widthCol = cursor.getColumnIndex(MediaStore.Video.Media.WIDTH)
            val heightCol = cursor.getColumnIndex(MediaStore.Video.Media.HEIGHT)
            val dataCol = cursor.getColumnIndex(MediaStore.Video.Media.DATA)
            val relPathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                cursor.getColumnIndex(MediaStore.Video.Media.RELATIVE_PATH)
            } else -1
            val bucketCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                cursor.getColumnIndex(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
            } else -1
            val bitrateCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                cursor.getColumnIndex(MediaStore.Video.Media.BITRATE)
            } else -1

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                val displayName = if (nameCol >= 0) cursor.getString(nameCol).orEmpty() else ""
                val rawTitle = if (titleCol >= 0) cursor.getString(titleCol).orEmpty() else ""
                val title = rawTitle.ifBlank { displayName.substringBeforeLast('.') }.ifBlank { "Untitled Video" }
                val duration = if (durationCol >= 0) cursor.getLong(durationCol) else 0L
                val size = if (sizeCol >= 0) cursor.getLong(sizeCol) else 0L
                val mimeType = if (mimeCol >= 0) cursor.getString(mimeCol).orEmpty() else "video/*"
                val dateAdded = if (dateCol >= 0) cursor.getLong(dateCol) else 0L
                val width = if (widthCol >= 0) cursor.getInt(widthCol) else 0
                val height = if (heightCol >= 0) cursor.getInt(heightCol) else 0
                val dataPath = if (dataCol >= 0) cursor.getString(dataCol).orEmpty() else ""
                val relativePath = if (relPathCol >= 0) cursor.getString(relPathCol).orEmpty() else ""
                val bucketName = if (bucketCol >= 0) cursor.getString(bucketCol).orEmpty() else ""
                val bitrate = if (bitrateCol >= 0) cursor.getInt(bitrateCol) else 0

                val (folderName, folderPath) = resolveFolder(relativePath, bucketName, dataPath)
                val itemUri = ContentUris.withAppendedId(contentUri, id).toString()

                items += MediaItemModel(
                    id = "video_$id",
                    mediaStoreId = id,
                    uriString = itemUri,
                    title = title,
                    artist = "",
                    album = "",
                    albumId = 0L,
                    folderName = folderName,
                    folderPath = folderPath,
                    durationMs = duration,
                    sizeBytes = size,
                    mimeType = mimeType.ifBlank { "video/*" },
                    dateAddedSec = dateAdded,
                    width = width,
                    height = height,
                    bitrate = bitrate,
                    artworkUriString = itemUri,
                    type = MediaType.VIDEO
                )
            }
        }
        return items
    }

    suspend fun resolveSafUri(uri: Uri, explicitMimeType: String? = null): MediaItemModel? = withContext(Dispatchers.IO) {
        if (isDisallowedInternalUri(uri)) {
            return@withContext null
        }
        runCatching {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: SecurityException) {
            }

            var displayName = uri.lastPathSegment?.substringAfterLast('/') ?: "Imported Media"
            var sizeBytes = 0L
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIndex >= 0) displayName = cursor.getString(nameIndex).orEmpty().ifBlank { displayName }
                    if (sizeIndex >= 0) sizeBytes = cursor.getLong(sizeIndex)
                }
            }

            val detectedMime = context.contentResolver.getType(uri)
                ?.takeUnless { it == "application/octet-stream" }
                ?: explicitMimeType?.takeUnless { it == "*/*" || it == "application/octet-stream" }
                ?: inferMimeFromName(displayName)
                ?: "video/*"
            val isVideo = !detectedMime.startsWith("audio")
            var title = displayName.substringBeforeLast('.').ifBlank { displayName }
            var artist = if (isVideo) "" else "Unknown Artist"
            var album = if (isVideo) "" else "Imported Files"
            var genre = if (isVideo) "" else "Imported"
            var durationMs = 0L
            var width = 0
            var height = 0

            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, uri)
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                    ?.takeIf { it.isNotBlank() }?.let { title = it }
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                    ?.takeIf { it.isNotBlank() }?.let { artist = it }
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
                    ?.takeIf { it.isNotBlank() }?.let { album = it }
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_GENRE)
                    ?.takeIf { it.isNotBlank() }?.let { genre = it }
                durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull() ?: 0L
                width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                    ?.toIntOrNull() ?: 0
                height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                    ?.toIntOrNull() ?: 0
            } catch (_: Exception) {
            } finally {
                runCatching { retriever.release() }
            }

            val stableId = "saf_${sha256Short(uri.toString())}"
            MediaItemModel(
                id = stableId,
                mediaStoreId = stableId.hashCode().toLong(),
                uriString = uri.toString(),
                title = title,
                artist = artist,
                album = album,
                albumId = 0L,
                folderName = "Imported Files",
                folderPath = "SAF://Imported",
                durationMs = durationMs,
                sizeBytes = sizeBytes,
                mimeType = detectedMime,
                dateAddedSec = System.currentTimeMillis() / 1000L,
                width = width,
                height = height,
                artworkUriString = if (isVideo) uri.toString() else null,
                type = if (isVideo) MediaType.VIDEO else MediaType.AUDIO,
                isSafDocument = true,
                genre = genre
            )
        }.getOrNull()
    }

    suspend fun resolveExternalUri(
        uri: Uri,
        explicitMimeType: String? = null,
        allowInsecureHttp: Boolean = false
    ): MediaItemModel? =
        withContext(Dispatchers.IO) {
            if (isDisallowedInternalUri(uri)) {
                return@withContext null
            }
            val scheme = uri.scheme?.lowercase().orEmpty()
            when (scheme) {
                "http", "https", "rtsp" -> {
                    val validator = NetworkStreamValidator()
                    val validation = validator.validate(uri.toString(), allowInsecureHttp = allowInsecureHttp)
                    if (!validation.isValid) {
                        return@withContext null
                    }
                    val lastSeg = uri.lastPathSegment.orEmpty().substringBefore('?')
                    val mime = explicitMimeType?.takeUnless { it == "*/*" }
                        ?: inferMimeFromName(lastSeg)
                        ?: "video/*"
                    val isAudio = mime.startsWith("audio")
                    val title = lastSeg.substringBeforeLast('.').ifBlank { uri.host ?: "Network Stream" }
                    val safeUriString = runCatching {
                        NetworkStreamValidator.sanitizeDisplayUrl(URI(validation.normalizedUrl))
                    }.getOrDefault(validation.normalizedUrl)
                    val stableId = "ext_${sha256Short(safeUriString)}"
                    MediaItemModel(
                        id = stableId,
                        mediaStoreId = stableId.hashCode().toLong(),
                        uriString = safeUriString,
                        title = title,
                        artist = if (isAudio) (uri.host ?: "External Stream") else "",
                        album = if (isAudio) "Network Stream" else "",
                        albumId = 0L,
                        folderName = "External Stream",
                        folderPath = "EXTERNAL://Stream",
                        durationMs = 0L,
                        sizeBytes = 0L,
                        mimeType = mime,
                        dateAddedSec = System.currentTimeMillis() / 1000L,
                        artworkUriString = null,
                        type = if (isAudio) MediaType.AUDIO else MediaType.VIDEO,
                        isSafDocument = true,
                        genre = if (isAudio) "Stream" else ""
                    )
                }
                "file" -> {
                    val path = uri.path ?: return@withContext null
                    val canonicalPath = runCatching { File(path).canonicalPath }.getOrNull()
                        ?: return@withContext null
                    if (isProtectedInternalPath(canonicalPath)) {
                        return@withContext null
                    }
                    val file = File(canonicalPath)
                    val displayName = file.name.ifBlank { "External Media" }
                    val mime = explicitMimeType?.takeUnless { it == "*/*" || it == "application/octet-stream" }
                        ?: inferMimeFromName(displayName)
                        ?: "video/*"
                    val isVideo = !mime.startsWith("audio")
                    var title = displayName.substringBeforeLast('.').ifBlank { displayName }
                    var artist = if (isVideo) "" else "Unknown Artist"
                    var album = if (isVideo) "" else "External Files"
                    var genre = if (isVideo) "" else "Imported"
                    var durationMs = 0L
                    var width = 0
                    var height = 0

                    val retriever = MediaMetadataRetriever()
                    try {
                        retriever.setDataSource(path)
                        retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                            ?.takeIf { it.isNotBlank() }?.let { title = it }
                        retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                            ?.takeIf { it.isNotBlank() }?.let { artist = it }
                        retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
                            ?.takeIf { it.isNotBlank() }?.let { album = it }
                        retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_GENRE)
                            ?.takeIf { it.isNotBlank() }?.let { genre = it }
                        durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                            ?.toLongOrNull() ?: 0L
                        width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                            ?.toIntOrNull() ?: 0
                        height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                            ?.toIntOrNull() ?: 0
                    } catch (_: Exception) {
                    } finally {
                        runCatching { retriever.release() }
                    }

                    val stableId = "ext_${sha256Short(uri.toString())}"
                    MediaItemModel(
                        id = stableId,
                        mediaStoreId = stableId.hashCode().toLong(),
                        uriString = uri.toString(),
                        title = title,
                        artist = artist,
                        album = album,
                        albumId = 0L,
                        folderName = file.parentFile?.name?.ifBlank { "External Files" } ?: "External Files",
                        folderPath = file.parentFile?.absolutePath ?: "EXTERNAL://File",
                        durationMs = durationMs,
                        sizeBytes = runCatching { if (file.exists()) file.length() else 0L }.getOrDefault(0L),
                        mimeType = mime,
                        dateAddedSec = System.currentTimeMillis() / 1000L,
                        width = width,
                        height = height,
                        artworkUriString = if (isVideo) uri.toString() else null,
                        type = if (isVideo) MediaType.VIDEO else MediaType.AUDIO,
                        isSafDocument = true,
                        genre = genre
                    )
                }
                else -> resolveSafUri(uri, explicitMimeType)
            }
        }

    private fun inferMimeFromName(fileName: String): String? {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        return when (ext) {
            "mp3", "m4a", "aac", "flac", "wav", "ogg", "opus", "wma", "amr" -> "audio/$ext"
            "mp4", "mkv", "webm", "avi", "mov", "flv", "3gp", "ts", "m4v" -> "video/$ext"
            "m3u8" -> "application/x-mpegURL"
            "mpd" -> "application/dash+xml"
            else -> null
        }
    }

    private fun resolveFolder(
        relativePath: String,
        bucketName: String,
        dataPath: String
    ): Pair<String, String> {
        val cleanRel = relativePath.trimEnd('/')
        if (cleanRel.isNotBlank()) {
            val name = bucketName.ifBlank { cleanRel.substringAfterLast('/', cleanRel) }
            return name to cleanRel
        }
        if (dataPath.isNotBlank()) {
            val parent = File(dataPath).parentFile
            val path = parent?.absolutePath.orEmpty().ifBlank { "Device Storage" }
            val name = bucketName.ifBlank { parent?.name.orEmpty().ifBlank { "Device Storage" } }
            return name to path
        }
        return (bucketName.ifBlank { "Device Storage" }) to "Device Storage"
    }

    private fun isDisallowedInternalUri(uri: Uri): Boolean {
        val scheme = uri.scheme?.lowercase().orEmpty()
        if (scheme == "vault") return true
        if (scheme == "content") {
            val authority = uri.authority?.lowercase().orEmpty()
            if (authority == "${context.packageName}.fileprovider".lowercase()) return true
        }
        return false
    }

    private fun isProtectedInternalPath(canonicalPath: String): Boolean {
        val lower = canonicalPath.lowercase()
        if (lower.contains("private_vault") ||
            lower.contains("/data/data/") ||
            lower.contains("/data/user/") ||
            lower.endsWith(".mxv") ||
            lower.endsWith(".vault_auth.bin")
        ) {
            return true
        }
        val protectedDirs = listOfNotNull(
            runCatching { context.filesDir.canonicalPath }.getOrNull(),
            runCatching { context.cacheDir.canonicalPath }.getOrNull(),
            runCatching { context.dataDir.canonicalPath }.getOrNull()
        )
        return protectedDirs.any { dir ->
            canonicalPath == dir || canonicalPath.startsWith("$dir${File.separator}")
        }
    }

    private fun sha256Short(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
        return digest.take(8).joinToString("") { "%02x".format(it) }
    }

    private companion object {
        val EXCLUDED_VOICE_AND_SYSTEM_TOKENS = listOf(
            "whatsapp voice notes",
            "whatsapp audio",
            "telegram audio",
            "call recordings",
            "call_recordings",
            "/recordings/",
            "|recordings",
            "/voice recorder/",
            "/voicerecorder/",
            "/notifications/",
            "|notifications",
            "/ringtones/",
            "|ringtones",
            "/alarms/",
            "|alarms"
        )
    }
}
