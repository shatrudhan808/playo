package com.playvo.player.domain.repository

import android.net.Uri
import androidx.paging.PagingData
import com.playvo.player.domain.model.AiProviderMode
import com.playvo.player.domain.model.AlbumModel
import com.playvo.player.domain.model.AndroidAutoSettings
import com.playvo.player.domain.model.ArtistModel
import com.playvo.player.domain.model.ConflictPolicy
import com.playvo.player.domain.model.FolderModel
import com.playvo.player.domain.model.GenreModel
import com.playvo.player.domain.model.HistoryEntryModel
import com.playvo.player.domain.model.LastPlaybackMode
import com.playvo.player.domain.model.LibraryPermissionState
import com.playvo.player.domain.model.MediaItemModel
import com.playvo.player.domain.model.PlaylistModel
import com.playvo.player.domain.model.RepeatMode
import com.playvo.player.domain.model.RestoredPlaybackSession
import com.playvo.player.domain.model.SmartPlaylistType
import com.playvo.player.domain.model.SortDirection
import com.playvo.player.domain.model.SortOption
import com.playvo.player.domain.model.SubtitleColorPreset
import com.playvo.player.domain.model.SubtitleEdgeStyle
import com.playvo.player.domain.model.ThemePersonalizationConfig
import com.playvo.player.domain.model.UserPreferences
import com.playvo.player.domain.model.VideoAspectRatio
import com.playvo.player.domain.model.VideoGestureConfig
import com.playvo.player.domain.model.VideoViewMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

interface MediaLibraryRepository {
    fun observeAllMedia(): Flow<List<MediaItemModel>>
    fun observeAudio(sortOption: SortOption, sortDirection: SortDirection): Flow<List<MediaItemModel>>
    fun observeVideos(sortOption: SortOption, sortDirection: SortDirection): Flow<List<MediaItemModel>>
    fun observeAlbums(): Flow<List<AlbumModel>>
    fun observeArtists(): Flow<List<ArtistModel>>
    fun observeGenres(): Flow<List<GenreModel>>
    fun observeFolders(): Flow<List<FolderModel>>
    fun observeFavorites(): Flow<List<MediaItemModel>>
    fun observeAlbumTracks(albumId: Long): Flow<List<MediaItemModel>>
    fun observeArtistTracks(artistName: String): Flow<List<MediaItemModel>>
    fun observeGenreTracks(genreName: String): Flow<List<MediaItemModel>>
    fun observeFolderMedia(folderPath: String): Flow<List<MediaItemModel>>
    fun observeSmartPlaylist(type: SmartPlaylistType): Flow<List<MediaItemModel>>
    fun searchMedia(query: String): Flow<List<MediaItemModel>>
    fun pagedAudio(): Flow<PagingData<MediaItemModel>>
    fun pagedVideos(): Flow<PagingData<MediaItemModel>>
    suspend fun getMediaById(id: String): MediaItemModel?
    suspend fun scanLibrary(): Result<Int>
    suspend fun importSafUris(uris: List<Uri>): List<MediaItemModel>
    suspend fun importExternalUri(uri: Uri, explicitMimeType: String? = null): MediaItemModel? = null
    suspend fun toggleFavorite(mediaId: String)
    suspend fun setFavoritesBatch(mediaIds: List<String>, favorite: Boolean)
    suspend fun saveResumePosition(mediaId: String, positionMs: Long)
    fun observeRecycleBin(): Flow<List<MediaItemModel>> = emptyFlow()
    suspend fun moveToRecycleBin(mediaId: String) {}
    suspend fun restoreFromRecycleBin(mediaId: String) {}
    suspend fun deleteMediaRecord(mediaId: String)
    fun checkPermissionState(): LibraryPermissionState
    fun requiredMediaPermissions(): Array<String>
    fun scheduleBackgroundScan()
}

interface PlaylistRepository {
    fun observePlaylists(): Flow<List<PlaylistModel>>
    fun observePlaylistMedia(playlistId: Long): Flow<List<MediaItemModel>>
    suspend fun createPlaylist(name: String, description: String = ""): Long
    suspend fun renamePlaylist(playlistId: Long, newName: String)
    suspend fun deletePlaylist(playlistId: Long)
    suspend fun addMediaToPlaylist(playlistId: Long, mediaId: String)
    suspend fun addMediaListToPlaylist(playlistId: Long, mediaIds: List<String>)
    suspend fun reorderPlaylistTrack(playlistId: Long, fromIndex: Int, toIndex: Int)
    suspend fun removeMediaFromPlaylist(playlistId: Long, mediaId: String)
}

interface PlaybackHistoryRepository {
    fun observeHistory(): Flow<List<HistoryEntryModel>>
    suspend fun recordPlayback(mediaId: String, positionMs: Long)
    suspend fun clearHistory()
}

interface PreferencesRepository {
    val preferences: Flow<UserPreferences>
    suspend fun setOnboardingCompleted(completed: Boolean)
    suspend fun setAutoScanOnLaunch(enabled: Boolean)
    suspend fun setHideShortAudioClips(enabled: Boolean)
    suspend fun setResumeVideoPosition(enabled: Boolean)
    suspend fun setDefaultPlaybackSpeed(speed: Float)
    suspend fun setSort(option: SortOption, direction: SortDirection)
    suspend fun setVideoSort(option: SortOption, direction: SortDirection) = setSort(option, direction)
    suspend fun setSeekIntervalSec(seconds: Int)
    suspend fun setBackgroundVideoPlayback(enabled: Boolean)
    suspend fun setVideoViewMode(mode: VideoViewMode)
    suspend fun setDefaultAspectRatio(aspectRatio: VideoAspectRatio)
    suspend fun setSubtitleStyle(
        fontSizeSp: Float,
        edgeStyle: SubtitleEdgeStyle,
        backgroundOpacity: Float,
        delayMs: Long,
        textColor: SubtitleColorPreset = SubtitleColorPreset.WHITE,
        bottomPaddingPercent: Int = 8
    )
    suspend fun setControlsAutoHideSec(seconds: Int)
    suspend fun setGestureConfig(config: VideoGestureConfig)
    suspend fun setCrossfadeDurationSec(seconds: Int)
    suspend fun setGaplessPlaybackEnabled(enabled: Boolean)
    suspend fun setLoudnessNormalization(enabled: Boolean, targetGainMb: Int)
    suspend fun setActiveProfileId(profileId: Long?)
    suspend fun setAutoPipEnabled(enabled: Boolean)
    // Phase 4
    suspend fun setAiCloudConsentGranted(granted: Boolean)
    suspend fun setAiPreferredMode(mode: AiProviderMode)
    suspend fun setActivityRecommendationsEnabled(enabled: Boolean)
    suspend fun setPreferredAudioLanguage(language: String)
    suspend fun setPreferredSubtitleLanguage(language: String)
    suspend fun setAutoNextEnabled(enabled: Boolean)
    suspend fun setVaultAutoLockMinutes(minutes: Int)
    suspend fun applyThemePersonalization(config: ThemePersonalizationConfig)
    suspend fun setActivePersonalizationProfileId(profileId: Long?)
    // Phase 5
    suspend fun setLocalDiscoveryConsentGranted(granted: Boolean)
    suspend fun updateAndroidAutoSettings(settings: AndroidAutoSettings)
    suspend fun getOrCreateContinuityDeviceId(): String
    suspend fun setContinuityDeviceName(name: String)
    suspend fun updateContinuitySyncOptions(
        syncPositions: Boolean? = null,
        syncPlaylists: Boolean? = null,
        syncBookmarks: Boolean? = null,
        syncNotes: Boolean? = null,
        syncPreferences: Boolean? = null,
        conflictPolicy: ConflictPolicy? = null,
        wifiOnly: Boolean? = null,
        lastSyncedAtMs: Long? = null
    )
    suspend fun setAllowInsecureHttpStreams(allowed: Boolean)
    suspend fun addExcludedFolderPath(path: String) {}
    suspend fun removeExcludedFolderPath(path: String) {}
    suspend fun clearExcludedFolders() {}
    suspend fun setStopPlaybackOnTaskRemoved(enabled: Boolean) {}
    suspend fun setHideVoiceNotesAndRecordings(enabled: Boolean) {}
    suspend fun addRecentSearchQuery(query: String) {}
    suspend fun clearRecentSearchQueries() {}
}

interface PlaybackRepository {
    suspend fun savePlaybackSession(
        queue: List<MediaItemModel>,
        currentMediaId: String?,
        positionMs: Long,
        shuffleEnabled: Boolean,
        repeatMode: RepeatMode,
        playbackSpeed: Float,
        lastMode: LastPlaybackMode,
        externalSubtitlesByMediaId: Map<String, Pair<String, String?>> = emptyMap()
    )

    suspend fun saveQueue(
        queue: List<MediaItemModel>,
        externalSubtitlesByMediaId: Map<String, Pair<String, String?>> = emptyMap()
    )

    suspend fun updateExternalSubtitle(
        mediaId: String,
        subtitleUri: String?,
        subtitleLabel: String?
    )

    suspend fun restorePlaybackSession(): RestoredPlaybackSession?

    suspend fun clearPlaybackSession()

    suspend fun saveQueueAsPlaylist(name: String, queue: List<MediaItemModel>): Long
}
