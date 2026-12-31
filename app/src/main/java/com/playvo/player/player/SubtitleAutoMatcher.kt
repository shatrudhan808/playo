package com.playvo.player.player

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.core.net.toUri
import com.playvo.player.domain.model.MediaItemModel
import com.playvo.player.domain.model.MediaType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

object SubtitleAutoMatcher {

    val SUPPORTED_EXTENSIONS = setOf("srt", "vtt", "ass", "ssa")

    fun findMatchingSubtitleFile(videoFile: File): File? {
        val parent = videoFile.parentFile ?: return null
        if (!parent.exists() || !parent.isDirectory) return null
        val baseName = videoFile.nameWithoutExtension.trim()
        if (baseName.isEmpty()) return null
        val siblings = parent.listFiles()?.filter { it.isFile } ?: return null
        val matchedName = matchCandidateDisplayNames(baseName, siblings.map { it.name }) ?: return null
        return siblings.firstOrNull { it.name == matchedName }
    }

    fun matchCandidateDisplayNames(videoBaseName: String, candidateNames: List<String>): String? {
        val cleanBase = videoBaseName.trim().lowercase()
        if (cleanBase.isEmpty()) return null

        val subtitleCandidates = candidateNames.filter { name ->
            val ext = name.substringAfterLast('.', "").lowercase()
            ext in SUPPORTED_EXTENSIONS
        }
        if (subtitleCandidates.isEmpty()) return null

        subtitleCandidates.firstOrNull { name ->
            name.substringBeforeLast('.').trim().equals(cleanBase, ignoreCase = true)
        }?.let { return it }

        return subtitleCandidates.firstOrNull { name ->
            val subBase = name.substringBeforeLast('.').trim().lowercase()
            subBase.startsWith("$cleanBase.") ||
                subBase.startsWith("${cleanBase}_") ||
                subBase.startsWith("$cleanBase-")
        }
    }

    suspend fun findMatchingSubtitle(
        context: Context,
        item: MediaItemModel
    ): Pair<Uri, String>? = withContext(Dispatchers.IO) {
        if (item.type != MediaType.VIDEO) return@withContext null
        val uriString = item.uriString
        if (uriString.startsWith("http://") ||
            uriString.startsWith("https://") ||
            uriString.startsWith("smb://") ||
            uriString.startsWith("rtsp://")
        ) {
            return@withContext null
        }

        if (uriString.startsWith("file://")) {
            val filePath = uriString.toUri().path ?: return@withContext null
            val matched = findMatchingSubtitleFile(File(filePath)) ?: return@withContext null
            return@withContext Uri.fromFile(matched) to matched.name
        }

        if (!uriString.startsWith("content://media/")) {
            return@withContext null
        }

        var displayName = ""
        var dataPath = ""
        var relativePath = ""
        val projection = buildList {
            add(MediaStore.Video.Media.DISPLAY_NAME)
            add(MediaStore.Video.Media.DATA)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Video.Media.RELATIVE_PATH)
            }
        }.toTypedArray()

        runCatching {
            context.contentResolver.query(uriString.toUri(), projection, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(MediaStore.Video.Media.DISPLAY_NAME)
                    val dataIdx = cursor.getColumnIndex(MediaStore.Video.Media.DATA)
                    val relIdx = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        cursor.getColumnIndex(MediaStore.Video.Media.RELATIVE_PATH)
                    } else -1
                    if (nameIdx >= 0) displayName = cursor.getString(nameIdx).orEmpty()
                    if (dataIdx >= 0) dataPath = cursor.getString(dataIdx).orEmpty()
                    if (relIdx >= 0) relativePath = cursor.getString(relIdx).orEmpty()
                }
            }
        }

        if (dataPath.isNotBlank()) {
            findMatchingSubtitleFile(File(dataPath))?.let { matchedFile ->
                return@withContext Uri.fromFile(matchedFile) to matchedFile.name
            }
        }

        val baseName = displayName.substringBeforeLast('.').ifBlank { item.title }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            relativePath.isNotBlank() &&
            baseName.isNotBlank()
        ) {
            val filesUri = MediaStore.Files.getContentUri("external")
            val candidates = mutableListOf<Pair<Long, String>>()
            runCatching {
                context.contentResolver.query(
                    filesUri,
                    arrayOf(MediaStore.Files.FileColumns._ID, MediaStore.Files.FileColumns.DISPLAY_NAME),
                    "${MediaStore.MediaColumns.RELATIVE_PATH} = ? AND ${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ?",
                    arrayOf(relativePath, "$baseName%"),
                    null
                )?.use { cursor ->
                    val idCol = cursor.getColumnIndex(MediaStore.Files.FileColumns._ID)
                    val nameCol = cursor.getColumnIndex(MediaStore.Files.FileColumns.DISPLAY_NAME)
                    if (idCol >= 0 && nameCol >= 0) {
                        while (cursor.moveToNext()) {
                            val fid = cursor.getLong(idCol)
                            val fname = cursor.getString(nameCol).orEmpty()
                            if (fname.isNotBlank()) {
                                candidates += fid to fname
                            }
                        }
                    }
                }
            }
            val matchedName = matchCandidateDisplayNames(baseName, candidates.map { it.second })
            val matchedPair = candidates.firstOrNull { it.second == matchedName }
            if (matchedPair != null) {
                return@withContext ContentUris.withAppendedId(filesUri, matchedPair.first) to matchedPair.second
            }
        }

        null
    }
}
