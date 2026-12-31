package com.playvo.player.data.repository

import android.content.Context
import android.net.Uri
import com.playvo.player.data.local.dao.EqualizerPresetDao
import com.playvo.player.data.local.dao.LyricsDao
import com.playvo.player.data.local.dao.MediaPlaybackSettingsDao
import com.playvo.player.data.local.dao.MusicStatisticsDao
import com.playvo.player.data.local.dao.PlaybackBookmarkDao
import com.playvo.player.data.local.dao.PlaybackProfileDao
import com.playvo.player.data.local.entity.EqualizerPresetEntity
import com.playvo.player.data.local.entity.LyricsEntity
import com.playvo.player.data.local.entity.MediaPlaybackSettingsEntity
import com.playvo.player.data.local.entity.MusicStatisticsEntity
import com.playvo.player.data.local.entity.PlaybackBookmarkEntity
import com.playvo.player.data.local.entity.PlaybackProfileEntity
import com.playvo.player.domain.model.EqualizerPresetModel
import com.playvo.player.domain.model.LyricsModel
import com.playvo.player.domain.model.MediaItemModel
import com.playvo.player.domain.model.MediaPlaybackSettingsModel
import com.playvo.player.domain.model.MusicStatsModel
import com.playvo.player.domain.model.PlaybackBookmarkModel
import com.playvo.player.domain.model.PlaybackProfileModel
import com.playvo.player.domain.model.VideoAspectRatio
import com.playvo.player.domain.repository.BookmarkRepository
import com.playvo.player.domain.repository.EqualizerRepository
import com.playvo.player.domain.repository.LyricsRepository
import com.playvo.player.domain.repository.MediaPlaybackSettingsRepository
import com.playvo.player.domain.repository.MusicStatsRepository
import com.playvo.player.domain.repository.PlaybackProfileRepository
import com.playvo.player.util.LrcAndSubtitleParser
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BookmarkRepositoryImpl @Inject constructor(
    private val bookmarkDao: PlaybackBookmarkDao
) : BookmarkRepository {
    override fun observeBookmarksForMedia(mediaId: String): Flow<List<PlaybackBookmarkModel>> =
        bookmarkDao.observeBookmarksForMedia(mediaId).map { list -> list.map { it.toDomain() } }

    override fun observeAllBookmarks(): Flow<List<PlaybackBookmarkModel>> =
        bookmarkDao.observeAllBookmarks().map { list -> list.map { it.toDomain() } }

    override suspend fun addBookmark(
        mediaId: String,
        timestampMs: Long,
        title: String,
        notes: String
    ): Long = bookmarkDao.upsertBookmark(
        PlaybackBookmarkEntity(
            mediaId = mediaId,
            timestampMs = timestampMs.coerceAtLeast(0L),
            title = title.trim().ifBlank { "Bookmark" },
            notes = notes.trim()
        )
    )

    override suspend fun updateBookmark(bookmark: PlaybackBookmarkModel) {
        bookmarkDao.updateBookmark(
            PlaybackBookmarkEntity(
                id = bookmark.id,
                mediaId = bookmark.mediaId,
                timestampMs = bookmark.timestampMs.coerceAtLeast(0L),
                title = bookmark.title.trim().ifBlank { "Bookmark" },
                notes = bookmark.notes.trim(),
                createdAtMs = bookmark.createdAtMs
            )
        )
    }

    override suspend fun deleteBookmark(bookmarkId: Long) =
        bookmarkDao.deleteBookmark(bookmarkId)
}

@Singleton
class PlaybackProfileRepositoryImpl @Inject constructor(
    private val profileDao: PlaybackProfileDao
) : PlaybackProfileRepository {

    override fun observeProfiles(): Flow<List<PlaybackProfileModel>> =
        profileDao.observeAllProfiles().map { list -> list.map { it.toDomain() } }

    override suspend fun ensureBuiltInProfiles() {
        if (profileDao.getAllSnapshot().isNotEmpty()) return
        profileDao.insertAll(
            listOf(
                PlaybackProfileEntity(
                    name = "Movie Mode",
                    description = "1.0x • Subtitles on • Landscape lock • Fit Cinema",
                    playbackSpeed = 1.0f,
                    subtitlesEnabled = true,
                    subtitleFontSizeSp = 19f,
                    preferredAudioLanguage = "",
                    aspectRatioName = VideoAspectRatio.FIT.name,
                    orientationLockLandscape = true,
                    resumeEnabled = true,
                    gesturesEnabled = true,
                    isBuiltIn = true
                ),
                PlaybackProfileEntity(
                    name = "Lecture Mode",
                    description = "1.5x • Subtitles on • Larger captions • Resume on",
                    playbackSpeed = 1.5f,
                    subtitlesEnabled = true,
                    subtitleFontSizeSp = 22f,
                    preferredAudioLanguage = "",
                    aspectRatioName = VideoAspectRatio.FIT.name,
                    orientationLockLandscape = false,
                    resumeEnabled = true,
                    gesturesEnabled = true,
                    isBuiltIn = true
                ),
                PlaybackProfileEntity(
                    name = "Music Mode",
                    description = "1.0x • Subtitles off • Standard speed",
                    playbackSpeed = 1.0f,
                    subtitlesEnabled = false,
                    subtitleFontSizeSp = 18f,
                    preferredAudioLanguage = "",
                    aspectRatioName = VideoAspectRatio.FIT.name,
                    orientationLockLandscape = false,
                    resumeEnabled = false,
                    gesturesEnabled = true,
                    isBuiltIn = true
                ),
                PlaybackProfileEntity(
                    name = "Workout Mode",
                    description = "1.1x • Gestures simplified • Subtitles off",
                    playbackSpeed = 1.1f,
                    subtitlesEnabled = false,
                    subtitleFontSizeSp = 18f,
                    preferredAudioLanguage = "",
                    aspectRatioName = VideoAspectRatio.FILL.name,
                    orientationLockLandscape = false,
                    resumeEnabled = false,
                    gesturesEnabled = false,
                    isBuiltIn = true
                ),
                PlaybackProfileEntity(
                    name = "Custom Mode",
                    description = "Personalized speed, captions & gesture layout",
                    playbackSpeed = 1.0f,
                    subtitlesEnabled = true,
                    subtitleFontSizeSp = 18f,
                    preferredAudioLanguage = "",
                    aspectRatioName = VideoAspectRatio.FIT.name,
                    orientationLockLandscape = false,
                    resumeEnabled = true,
                    gesturesEnabled = true,
                    isBuiltIn = true
                )
            )
        )
    }

    override suspend fun getProfileById(id: Long): PlaybackProfileModel? =
        profileDao.getById(id)?.toDomain()

    override suspend fun saveProfile(profile: PlaybackProfileModel): Long =
        profileDao.upsertProfile(PlaybackProfileEntity.fromDomain(profile))

    override suspend fun deleteCustomProfile(profileId: Long) =
        profileDao.deleteCustomProfile(profileId)
}

@Singleton
class LyricsRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val lyricsDao: LyricsDao
) : LyricsRepository {

    override fun observeLyrics(mediaId: String): Flow<LyricsModel?> =
        lyricsDao.observeLyrics(mediaId).map { entity ->
            entity?.let {
                LrcAndSubtitleParser.parseLyrics(
                    mediaId = it.mediaId,
                    rawText = it.rawText,
                    sourceLabel = it.sourceLabel
                ).copy(updatedAtMs = it.updatedAtMs)
            }
        }

    override suspend fun resolveLyrics(item: MediaItemModel): LyricsModel? =
        withContext(Dispatchers.IO) {
            val cached = lyricsDao.getLyrics(item.id)
            if (cached != null) {
                return@withContext LrcAndSubtitleParser.parseLyrics(
                    mediaId = cached.mediaId,
                    rawText = cached.rawText,
                    sourceLabel = cached.sourceLabel
                ).copy(updatedAtMs = cached.updatedAtMs)
            }

            val companionText = findCompanionLyricsFile(item)
            if (companionText != null && companionText.first.isNotBlank()) {
                return@withContext saveLyricsText(
                    mediaId = item.id,
                    rawText = companionText.first,
                    sourceLabel = companionText.second
                )
            }
            null
        }

    override suspend fun importLyricsFromUri(mediaId: String, uri: Uri): Result<LyricsModel> =
        withContext(Dispatchers.IO) {
            runCatching {
                val raw = context.contentResolver.openInputStream(uri)?.use { stream ->
                    readBoundedUtf8(stream, MAX_LYRICS_IMPORT_BYTES)
                }.orEmpty()
                require(raw.isNotBlank()) { "Selected lyrics file is empty" }
                saveLyricsText(mediaId, raw, "Imported LRC/TXT")
            }
        }

    private fun readBoundedUtf8(stream: java.io.InputStream, maxBytes: Int): String {
        val buffer = ByteArray(8192)
        val out = java.io.ByteArrayOutputStream()
        var total = 0
        while (true) {
            val read = stream.read(buffer)
            if (read <= 0) break
            total += read
            require(total <= maxBytes) { "Lyrics file exceeds maximum size of 2 MB." }
            out.write(buffer, 0, read)
        }
        return out.toString(Charsets.UTF_8.name())
    }

    companion object {
        private const val MAX_LYRICS_IMPORT_BYTES = 2 * 1024 * 1024
    }

    override suspend fun saveLyricsText(
        mediaId: String,
        rawText: String,
        sourceLabel: String
    ): LyricsModel {
        val parsed = LrcAndSubtitleParser.parseLyrics(mediaId, rawText, sourceLabel)
        lyricsDao.upsertLyrics(
            LyricsEntity(
                mediaId = mediaId,
                rawText = parsed.rawText,
                isSynced = parsed.isSynced,
                sourceLabel = sourceLabel,
                updatedAtMs = parsed.updatedAtMs
            )
        )
        return parsed
    }

    override suspend fun clearLyrics(mediaId: String) = lyricsDao.deleteLyrics(mediaId)

    private fun findCompanionLyricsFile(item: MediaItemModel): Pair<String, String>? {
        val dirPath = item.folderPath
        if (dirPath.isBlank() || dirPath.startsWith("SAF://")) return null
        val dir = File(dirPath)
        if (!dir.exists() || !dir.isDirectory) return null
        val baseTitle = item.title.trim()
        val candidates = listOf(
            File(dir, "$baseTitle.lrc"),
            File(dir, "$baseTitle.txt")
        )
        val match = candidates.firstOrNull { it.exists() && it.canRead() && it.length() in 1L..512_000L }
            ?: return null
        return runCatching {
            match.readText() to if (match.extension.equals("lrc", true)) "Local .lrc" else "Local .txt"
        }.getOrNull()
    }
}

@Singleton
class EqualizerRepositoryImpl @Inject constructor(
    private val presetDao: EqualizerPresetDao
) : EqualizerRepository {

    override fun observePresets(): Flow<List<EqualizerPresetModel>> =
        presetDao.observeAllPresets().map { list -> list.map { it.toDomain() } }

    override suspend fun ensureBuiltInPresets() {
        if (presetDao.getAllSnapshot().isNotEmpty()) return
        presetDao.insertAll(
            listOf(
                EqualizerPresetEntity(
                    name = "Playo Signature",
                    bandLevelsCsv = "300,150,0,250,400",
                    bassBoostStrength = 350,
                    virtualizerStrength = 250,
                    isBuiltIn = true
                ),
                EqualizerPresetEntity(
                    name = "Deep Bass",
                    bandLevelsCsv = "550,350,0,-100,150",
                    bassBoostStrength = 650,
                    virtualizerStrength = 150,
                    isBuiltIn = true
                ),
                EqualizerPresetEntity(
                    name = "Vocal Clarity",
                    bandLevelsCsv = "-200,0,350,400,200",
                    bassBoostStrength = 0,
                    virtualizerStrength = 100,
                    isBuiltIn = true
                ),
                EqualizerPresetEntity(
                    name = "Late Night",
                    bandLevelsCsv = "200,100,-100,150,250",
                    bassBoostStrength = 200,
                    virtualizerStrength = 300,
                    isBuiltIn = true
                )
            )
        )
    }

    override suspend fun saveCustomPreset(
        name: String,
        bandLevelsMb: List<Int>,
        bassBoostStrength: Int,
        virtualizerStrength: Int
    ): Long = presetDao.upsertPreset(
        EqualizerPresetEntity(
            name = name.trim().ifBlank { "Custom Preset" },
            bandLevelsCsv = bandLevelsMb.joinToString(","),
            bassBoostStrength = bassBoostStrength,
            virtualizerStrength = virtualizerStrength,
            isBuiltIn = false
        )
    )

    override suspend fun deleteCustomPreset(presetId: Long) =
        presetDao.deleteCustomPreset(presetId)
}

@Singleton
class MusicStatsRepositoryImpl @Inject constructor(
    private val statsDao: MusicStatisticsDao
) : MusicStatsRepository {
    override fun observeStats(mediaId: String): Flow<MusicStatsModel?> =
        statsDao.observeStats(mediaId).map { it?.toDomain() }

    override fun observeTopPlayedStats(limit: Int): Flow<List<MusicStatsModel>> =
        statsDao.observeTopPlayedStats(limit).map { list -> list.map { it.toDomain() } }

    override suspend fun recordListenDuration(mediaId: String, deltaMs: Long) {
        if (deltaMs <= 0L) return
        val existing = statsDao.getStats(mediaId)
        val updated = if (existing == null) {
            MusicStatisticsEntity(
                mediaId = mediaId,
                playCount = 1,
                totalListenMs = deltaMs,
                lastPlayedAtMs = System.currentTimeMillis()
            )
        } else {
            existing.copy(
                totalListenMs = existing.totalListenMs + deltaMs,
                lastPlayedAtMs = System.currentTimeMillis()
            )
        }
        statsDao.upsertStats(updated)
    }

    override suspend fun recordSkip(mediaId: String) {
        val existing = statsDao.getStats(mediaId) ?: MusicStatisticsEntity(mediaId = mediaId)
        statsDao.upsertStats(existing.copy(skipCount = existing.skipCount + 1))
    }
}

@Singleton
class MediaPlaybackSettingsRepositoryImpl @Inject constructor(
    private val dao: MediaPlaybackSettingsDao
) : MediaPlaybackSettingsRepository {
    override fun observeSettings(mediaId: String): Flow<MediaPlaybackSettingsModel?> =
        dao.observeSettings(mediaId).map { it?.toDomain() }

    override suspend fun getSettings(mediaId: String): MediaPlaybackSettingsModel? =
        dao.getSettings(mediaId)?.toDomain()

    override suspend fun saveSettings(settings: MediaPlaybackSettingsModel) {
        dao.upsertSettings(
            MediaPlaybackSettingsEntity(
                mediaId = settings.mediaId,
                playbackSpeed = settings.playbackSpeed,
                aspectRatioName = settings.aspectRatio?.name,
                preferredAudioLang = settings.preferredAudioLang,
                preferredSubtitleLang = settings.preferredSubtitleLang,
                subtitleDelayMs = settings.subtitleDelayMs,
                zoomScale = settings.zoomScale
            )
        )
    }
}
