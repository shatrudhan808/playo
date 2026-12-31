package com.playvo.player.domain.repository

import android.net.Uri
import com.playvo.player.domain.model.EqualizerPresetModel
import com.playvo.player.domain.model.LyricsModel
import com.playvo.player.domain.model.MediaItemModel
import com.playvo.player.domain.model.MediaPlaybackSettingsModel
import com.playvo.player.domain.model.MusicStatsModel
import com.playvo.player.domain.model.PlaybackBookmarkModel
import com.playvo.player.domain.model.PlaybackProfileModel
import kotlinx.coroutines.flow.Flow

interface BookmarkRepository {
    fun observeBookmarksForMedia(mediaId: String): Flow<List<PlaybackBookmarkModel>>
    fun observeAllBookmarks(): Flow<List<PlaybackBookmarkModel>>
    suspend fun addBookmark(
        mediaId: String,
        timestampMs: Long,
        title: String,
        notes: String = ""
    ): Long
    suspend fun updateBookmark(bookmark: PlaybackBookmarkModel)
    suspend fun deleteBookmark(bookmarkId: Long)
}

interface PlaybackProfileRepository {
    fun observeProfiles(): Flow<List<PlaybackProfileModel>>
    suspend fun ensureBuiltInProfiles()
    suspend fun getProfileById(id: Long): PlaybackProfileModel?
    suspend fun saveProfile(profile: PlaybackProfileModel): Long
    suspend fun deleteCustomProfile(profileId: Long)
}

interface LyricsRepository {
    fun observeLyrics(mediaId: String): Flow<LyricsModel?>
    suspend fun resolveLyrics(item: MediaItemModel): LyricsModel?
    suspend fun importLyricsFromUri(mediaId: String, uri: Uri): Result<LyricsModel>
    suspend fun saveLyricsText(mediaId: String, rawText: String, sourceLabel: String = "Manual"): LyricsModel
    suspend fun clearLyrics(mediaId: String)
}

interface EqualizerRepository {
    fun observePresets(): Flow<List<EqualizerPresetModel>>
    suspend fun ensureBuiltInPresets()
    suspend fun saveCustomPreset(
        name: String,
        bandLevelsMb: List<Int>,
        bassBoostStrength: Int,
        virtualizerStrength: Int
    ): Long
    suspend fun deleteCustomPreset(presetId: Long)
}

interface MusicStatsRepository {
    fun observeStats(mediaId: String): Flow<MusicStatsModel?>
    fun observeTopPlayedStats(limit: Int = 50): Flow<List<MusicStatsModel>>
    suspend fun recordListenDuration(mediaId: String, deltaMs: Long)
    suspend fun recordSkip(mediaId: String)
}

interface MediaPlaybackSettingsRepository {
    fun observeSettings(mediaId: String): Flow<MediaPlaybackSettingsModel?>
    suspend fun getSettings(mediaId: String): MediaPlaybackSettingsModel?
    suspend fun saveSettings(settings: MediaPlaybackSettingsModel)
}
