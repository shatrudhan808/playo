package com.playvo.player.data.repository

import android.content.Context
import android.net.Uri
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.map
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.playvo.player.data.local.PreferencesDataStore
import com.playvo.player.data.local.dao.HistoryDao
import com.playvo.player.data.local.dao.MediaDao
import com.playvo.player.data.local.dao.PlaylistDao
import com.playvo.player.data.local.entity.HistoryEntity
import com.playvo.player.data.local.entity.MediaEntity
import com.playvo.player.data.local.entity.PlaylistEntity
import com.playvo.player.data.local.entity.PlaylistMediaCrossRef
import com.playvo.player.data.mediastore.MediaStoreScanner
import com.playvo.player.data.worker.LibrarySyncWorker
import com.playvo.player.domain.model.AiProviderMode
import com.playvo.player.domain.model.AlbumModel
import com.playvo.player.domain.model.AndroidAutoSettings
import com.playvo.player.domain.model.ArtistModel
import com.playvo.player.domain.model.ConflictPolicy
import com.playvo.player.domain.model.FolderModel
import com.playvo.player.domain.model.GenreModel
import com.playvo.player.domain.model.HistoryEntryModel
import com.playvo.player.domain.model.LibraryPermissionState
import com.playvo.player.domain.model.MediaItemModel
import com.playvo.player.domain.model.MediaType
import com.playvo.player.domain.model.PlaylistModel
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
import com.playvo.player.domain.repository.MediaLibraryRepository
import com.playvo.player.domain.repository.PlaybackHistoryRepository
import com.playvo.player.domain.repository.PlaylistRepository
import com.playvo.player.domain.repository.PreferencesRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import com.playvo.player.core.ops.AppTelemetry
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MediaLibraryRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val mediaDao: MediaDao,
    private val scanner: MediaStoreScanner,
    private val preferencesDataStore: PreferencesDataStore,
    private val telemetry: AppTelemetry = AppTelemetry()
) : MediaLibraryRepository {

    private val excludedFoldersFlow: Flow<Set<String>> =
        preferencesDataStore.preferencesFlow
            .map { it.excludedFolderPaths }
            .distinctUntilChanged()

    private fun Flow<List<MediaItemModel>>.filterExcludedFolders(): Flow<List<MediaItemModel>> =
        combine(this, excludedFoldersFlow) { items, excluded ->
            if (excluded.isEmpty()) items else items.filterNot { it.folderPath in excluded }
        }

    override fun observeAllMedia(): Flow<List<MediaItemModel>> =
        mediaDao.observeAllMedia().map { list -> list.map { it.toDomain() } }.filterExcludedFolders()

    override fun observeAudio(
        sortOption: SortOption,
        sortDirection: SortDirection
    ): Flow<List<MediaItemModel>> =
        combine(mediaDao.observeAllAudio(), excludedFoldersFlow) { list, excluded ->
            list.map { it.toDomain() }
                .filterNot { it.folderPath in excluded }
                .sortedWithOption(sortOption, sortDirection)
        }

    override fun observeVideos(
        sortOption: SortOption,
        sortDirection: SortDirection
    ): Flow<List<MediaItemModel>> =
        combine(mediaDao.observeAllVideos(), excludedFoldersFlow) { list, excluded ->
            list.map { it.toDomain() }
                .filterNot { it.folderPath in excluded }
                .sortedWithOption(sortOption, sortDirection)
        }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    override fun observeAlbums(): Flow<List<AlbumModel>> =
        excludedFoldersFlow.flatMapLatest { excluded ->
            val list = if (excluded.isEmpty()) listOf("__none__") else excluded.toList()
            mediaDao.observeAlbumSummaries(
                excludedFolders = list,
                hasExcluded = if (excluded.isEmpty()) 0 else 1
            ).map { rows ->
                rows.map { row ->
                    AlbumModel(
                        id = row.albumId,
                        title = row.album,
                        artist = row.artist.ifBlank { "Unknown Artist" },
                        trackCount = row.trackCount,
                        artworkUriString = row.artworkUriString,
                        totalDurationMs = row.totalDurationMs
                    )
                }
            }
        }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    override fun observeArtists(): Flow<List<ArtistModel>> =
        excludedFoldersFlow.flatMapLatest { excluded ->
            val list = if (excluded.isEmpty()) listOf("__none__") else excluded.toList()
            mediaDao.observeArtistSummaries(
                excludedFolders = list,
                hasExcluded = if (excluded.isEmpty()) 0 else 1
            ).map { rows ->
                rows.map { row ->
                    ArtistModel(
                        name = row.artist,
                        trackCount = row.trackCount,
                        albumCount = row.albumCount,
                        artworkUriString = row.artworkUriString
                    )
                }
            }
        }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    override fun observeGenres(): Flow<List<GenreModel>> =
        excludedFoldersFlow.flatMapLatest { excluded ->
            val list = if (excluded.isEmpty()) listOf("__none__") else excluded.toList()
            mediaDao.observeGenreSummaries(
                excludedFolders = list,
                hasExcluded = if (excluded.isEmpty()) 0 else 1
            ).map { rows ->
                rows.map { row ->
                    GenreModel(
                        name = row.genre,
                        trackCount = row.trackCount,
                        albumCount = row.albumCount,
                        totalDurationMs = row.totalDurationMs,
                        artworkUriString = row.artworkUriString
                    )
                }
            }
        }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    override fun observeFolders(): Flow<List<FolderModel>> =
        excludedFoldersFlow.flatMapLatest { excluded ->
            val list = if (excluded.isEmpty()) listOf("__none__") else excluded.toList()
            mediaDao.observeFolderSummaries(
                excludedFolders = list,
                hasExcluded = if (excluded.isEmpty()) 0 else 1
            ).map { rows ->
                rows.map { row ->
                    FolderModel(
                        path = row.folderPath,
                        name = row.folderName.ifBlank { "Folder" },
                        itemCount = row.itemCount,
                        audioCount = row.audioCount,
                        videoCount = row.videoCount,
                        totalSizeBytes = row.totalSizeBytes,
                        previewArtworkUri = row.previewArtworkUri
                    )
                }
            }
        }

    override fun observeFavorites(): Flow<List<MediaItemModel>> =
        mediaDao.observeFavorites().map { list -> list.map { it.toDomain() } }.filterExcludedFolders()

    override fun observeAlbumTracks(albumId: Long): Flow<List<MediaItemModel>> =
        mediaDao.observeByAlbum(albumId).map { list -> list.map { it.toDomain() } }.filterExcludedFolders()

    override fun observeArtistTracks(artistName: String): Flow<List<MediaItemModel>> =
        mediaDao.observeByArtist(artistName).map { list -> list.map { it.toDomain() } }.filterExcludedFolders()

    override fun observeGenreTracks(genreName: String): Flow<List<MediaItemModel>> =
        mediaDao.observeByGenreNormalized(genreName)
            .map { list -> list.map { it.toDomain() } }
            .filterExcludedFolders()

    override fun observeFolderMedia(folderPath: String): Flow<List<MediaItemModel>> =
        mediaDao.observeByFolder(folderPath).map { list -> list.map { it.toDomain() } }.filterExcludedFolders()

    override fun observeSmartPlaylist(type: SmartPlaylistType): Flow<List<MediaItemModel>> =
        when (type) {
            SmartPlaylistType.RECENTLY_ADDED ->
                mediaDao.observeRecentlyAddedAudio(50).map { list -> list.map { it.toDomain() } }.filterExcludedFolders()
            SmartPlaylistType.MOST_PLAYED ->
                mediaDao.observeMostPlayedAudio(50).map { list -> list.map { it.toDomain() } }.filterExcludedFolders()
            SmartPlaylistType.RECENTLY_PLAYED ->
                mediaDao.observeRecentlyPlayedAudio(50).map { list -> list.map { it.toDomain() } }.filterExcludedFolders()
            SmartPlaylistType.FAVORITES ->
                mediaDao.observeFavorites().map { list -> list.map { it.toDomain() } }.filterExcludedFolders()
            SmartPlaylistType.NEVER_PLAYED ->
                mediaDao.observeNeverPlayedAudio(50).map { list -> list.map { it.toDomain() } }.filterExcludedFolders()
            SmartPlaylistType.FREQUENT_ARTISTS ->
                combine(mediaDao.observeAllAudio(), excludedFoldersFlow) { list, excluded ->
                    val tracks = list.map { it.toDomain() }.filterNot { it.folderPath in excluded }
                    val topArtists = tracks
                        .groupBy { it.artist }
                        .entries
                        .sortedByDescending { (_, artistTracks) -> artistTracks.sumOf { it.playCount } }
                        .take(3)
                        .map { it.key }
                        .toSet()
                    tracks.filter { it.artist in topArtists }
                        .sortedByDescending { it.playCount }
                        .take(50)
                }
        }

    override fun searchMedia(query: String): Flow<List<MediaItemModel>> {
        val trimmed = query.trim()
        val ftsQuery = buildFtsPrefixQuery(trimmed)
        val source = if (ftsQuery != null) {
            mediaDao.searchMediaFts(ftsQuery)
        } else {
            mediaDao.searchMedia(trimmed)
        }
        return source.map { list -> list.map { it.toDomain() } }.filterExcludedFolders()
    }

    private fun buildFtsPrefixQuery(raw: String): String? {
        if (raw.length < 2) return null
        val tokens = raw.split(Regex("\\s+"))
            .map { it.replace(Regex("[^\\p{L}\\p{N}]"), "") }
            .filter { it.length >= 2 }
        if (tokens.isEmpty()) return null
        return tokens.joinToString(" ") { "$it*" }
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    override fun pagedAudio(): Flow<PagingData<MediaItemModel>> =
        excludedFoldersFlow.flatMapLatest { excluded ->
            val excludedList = if (excluded.isEmpty()) listOf("__none__") else excluded.toList()
            val hasExcluded = if (excluded.isEmpty()) 0 else 1
            Pager(PagingConfig(pageSize = 30, enablePlaceholders = false)) {
                mediaDao.pagingAudioFiltered(excludedList, hasExcluded)
            }.flow.map { pagingData -> pagingData.map { it.toDomain() } }
        }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    override fun pagedVideos(): Flow<PagingData<MediaItemModel>> =
        excludedFoldersFlow.flatMapLatest { excluded ->
            val excludedList = if (excluded.isEmpty()) listOf("__none__") else excluded.toList()
            val hasExcluded = if (excluded.isEmpty()) 0 else 1
            Pager(PagingConfig(pageSize = 20, enablePlaceholders = false)) {
                mediaDao.pagingVideosFiltered(excludedList, hasExcluded)
            }.flow.map { pagingData -> pagingData.map { it.toDomain() } }
        }

    override suspend fun getMediaById(id: String): MediaItemModel? =
        mediaDao.getById(id)?.toDomain()

    override suspend fun scanLibrary(): Result<Int> = withContext(Dispatchers.IO) {
        val startedAtMs = System.currentTimeMillis()
        runCatching {
            val prefs = preferencesDataStore.preferencesFlow.first()
            val existingStamps = mediaDao.getAllSyncStamps().associateBy { it.id }
            val scanned = scanner.scanAllMedia(
                hideShortAudioClips = prefs.hideShortAudioClips,
                hideVoiceNotesAndRecordings = prefs.hideVoiceNotesAndRecordings
            )

            // Delta-diff: only read full row & upsert for new or metadata-changed media items.
            val changedIds = mutableListOf<String>()
            val changedItems = mutableListOf<MediaItemModel>()
            for (item in scanned) {
                val stamp = existingStamps[item.id]
                val isChanged = stamp == null ||
                    stamp.title != item.title ||
                    stamp.sizeBytes != item.sizeBytes ||
                    stamp.durationMs != item.durationMs ||
                    stamp.dateAddedSec != item.dateAddedSec ||
                    stamp.artworkUriString != item.artworkUriString ||
                    stamp.folderPath != item.folderPath ||
                    stamp.mimeType != item.mimeType
                if (isChanged) {
                    changedIds.add(item.id)
                    changedItems.add(item)
                }
            }

            val existingById = if (changedIds.isEmpty()) {
                emptyMap()
            } else {
                changedIds.chunked(MediaDao.SQLITE_BATCH_SIZE)
                    .flatMap { chunk -> mediaDao.getByIds(chunk) }
                    .associateBy { it.id }
            }

            val toUpsert = changedItems.map { item ->
                val old = existingById[item.id]
                MediaEntity.fromDomain(
                    item.copy(
                        isFavorite = old?.isFavorite ?: false,
                        lastPositionMs = old?.lastPositionMs ?: 0L,
                        playCount = old?.playCount ?: 0,
                        lastPlayedAtMs = old?.lastPlayedAtMs ?: 0L,
                        isTrashed = old?.isTrashed ?: false,
                        trashedAtMs = old?.trashedAtMs ?: 0L
                    )
                )
            }

            // Set-diff stale deletion avoids SQLite NOT IN bind-parameter crashes on 1K-50K+ libraries.
            val toDeleteIds = mutableListOf<String>()
            if (scanner.hasAudioPermission()) {
                val activeAudioIds = scanned.asSequence()
                    .filter { it.type == MediaType.AUDIO }
                    .map { it.id }
                    .toHashSet()
                val existingAudioIds = mediaDao.getMediaStoreIdsByType(MediaType.AUDIO.name)
                existingAudioIds.forEach { id -> if (id !in activeAudioIds) toDeleteIds.add(id) }
            }
            if (scanner.hasVideoPermission()) {
                val activeVideoIds = scanned.asSequence()
                    .filter { it.type == MediaType.VIDEO }
                    .map { it.id }
                    .toHashSet()
                val existingVideoIds = mediaDao.getMediaStoreIdsByType(MediaType.VIDEO.name)
                existingVideoIds.forEach { id -> if (id !in activeVideoIds) toDeleteIds.add(id) }
            }

            mediaDao.applyDeltaSync(toUpsert = toUpsert, toDeleteIds = toDeleteIds)
            telemetry.recordMetric(
                name = "library_scan",
                durationMs = System.currentTimeMillis() - startedAtMs,
                extra = mapOf(
                    "total" to scanned.size.toString(),
                    "upserted" to toUpsert.size.toString(),
                    "deleted" to toDeleteIds.size.toString()
                )
            )
            scanned.size
        }.onFailure { err ->
            telemetry.recordNonFatal("library_scan", err)
        }
    }

    override suspend fun importSafUris(uris: List<Uri>): List<MediaItemModel> =
        withContext(Dispatchers.IO) {
            val existingById = mediaDao.getAllSnapshot().associateBy { it.id }
            val imported = uris.mapNotNull { uri ->
                scanner.resolveSafUri(uri)?.let { item ->
                    val old = existingById[item.id]
                    item.copy(
                        isFavorite = old?.isFavorite ?: false,
                        lastPositionMs = old?.lastPositionMs ?: 0L,
                        playCount = old?.playCount ?: 0,
                        lastPlayedAtMs = old?.lastPlayedAtMs ?: 0L,
                        isTrashed = old?.isTrashed ?: false,
                        trashedAtMs = old?.trashedAtMs ?: 0L
                    )
                }
            }
            if (imported.isNotEmpty()) {
                mediaDao.upsertAll(imported.map { MediaEntity.fromDomain(it) })
            }
            imported
        }

    override suspend fun importExternalUri(uri: Uri, explicitMimeType: String?): MediaItemModel? =
        withContext(Dispatchers.IO) {
            val uriString = uri.toString()
            val existing = mediaDao.getByUriString(uriString)?.toDomain()
            if (existing != null) {
                if (existing.isTrashed) {
                    mediaDao.setTrashed(existing.id, isTrashed = false, trashedAtMs = 0L)
                    return@withContext existing.copy(isTrashed = false, trashedAtMs = 0L)
                }
                return@withContext existing
            }

            val prefs = preferencesDataStore.preferencesFlow.first()
            val resolved = scanner.resolveExternalUri(
                uri = uri,
                explicitMimeType = explicitMimeType,
                allowInsecureHttp = prefs.allowInsecureHttpStreams
            ) ?: return@withContext null
            val savedOld = mediaDao.getById(resolved.id)
            val merged = resolved.copy(
                isFavorite = savedOld?.isFavorite ?: false,
                lastPositionMs = savedOld?.lastPositionMs ?: 0L,
                playCount = savedOld?.playCount ?: 0,
                lastPlayedAtMs = savedOld?.lastPlayedAtMs ?: 0L,
                isTrashed = false,
                trashedAtMs = 0L
            )
            mediaDao.upsert(MediaEntity.fromDomain(merged))
            merged
        }

    override suspend fun toggleFavorite(mediaId: String) {
        val current = mediaDao.getById(mediaId) ?: return
        mediaDao.setFavorite(mediaId, !current.isFavorite)
    }

    override suspend fun setFavoritesBatch(mediaIds: List<String>, favorite: Boolean) {
        val distinctIds = mediaIds.distinct()
        if (distinctIds.isEmpty()) return
        distinctIds.chunked(MediaDao.SQLITE_BATCH_SIZE).forEach { chunk ->
            mediaDao.setFavoritesForIds(chunk, favorite)
        }
    }

    override suspend fun saveResumePosition(mediaId: String, positionMs: Long) {
        mediaDao.updateLastPosition(mediaId, positionMs.coerceAtLeast(0L))
    }

    override fun observeRecycleBin(): Flow<List<MediaItemModel>> =
        mediaDao.observeTrashedMedia().map { list -> list.map { it.toDomain() } }

    override suspend fun moveToRecycleBin(mediaId: String) {
        mediaDao.setTrashed(
            id = mediaId,
            isTrashed = true,
            trashedAtMs = System.currentTimeMillis()
        )
    }

    override suspend fun restoreFromRecycleBin(mediaId: String) {
        mediaDao.setTrashed(
            id = mediaId,
            isTrashed = false,
            trashedAtMs = 0L
        )
    }

    override suspend fun deleteMediaRecord(mediaId: String) {
        mediaDao.deleteById(mediaId)
    }

    override fun checkPermissionState(): LibraryPermissionState = scanner.checkPermissionState()

    override fun requiredMediaPermissions(): Array<String> = scanner.requiredMediaPermissions()

    override fun scheduleBackgroundScan() {
        val request = OneTimeWorkRequestBuilder<LibrarySyncWorker>().build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            LibrarySyncWorker.WORK_NAME,
            ExistingWorkPolicy.KEEP,
            request
        )
    }

    private fun List<MediaItemModel>.sortedWithOption(
        option: SortOption,
        direction: SortDirection
    ): List<MediaItemModel> {
        val comparator = when (option) {
            SortOption.TITLE -> compareBy<MediaItemModel> { it.title.lowercase() }
            SortOption.ARTIST -> compareBy { it.artist.lowercase() }
            SortOption.ALBUM -> compareBy { it.album.lowercase() }
            SortOption.DATE_ADDED -> compareBy { it.dateAddedSec }
            SortOption.DURATION -> compareBy { it.durationMs }
            SortOption.SIZE -> compareBy { it.sizeBytes }
        }
        return if (direction == SortDirection.ASCENDING) {
            sortedWith(comparator)
        } else {
            sortedWith(comparator.reversed())
        }
    }
}

@Singleton
class PlaylistRepositoryImpl @Inject constructor(
    private val playlistDao: PlaylistDao
) : PlaylistRepository {
    override fun observePlaylists(): Flow<List<PlaylistModel>> =
        playlistDao.observePlaylistsWithCounts().map { rows ->
            rows.map { row ->
                PlaylistModel(
                    id = row.playlist.id,
                    name = row.playlist.name,
                    description = row.playlist.description,
                    itemCount = row.itemCount,
                    createdAtMs = row.playlist.createdAtMs,
                    coverUriString = row.coverUriString,
                    totalDurationMs = row.totalDurationMs,
                    updatedAtMs = row.playlist.updatedAtMs,
                    smartRule = row.playlist.smartRule
                )
            }
        }

    override fun observePlaylistMedia(playlistId: Long): Flow<List<MediaItemModel>> =
        playlistDao.observeMediaForPlaylist(playlistId).map { list -> list.map { it.toDomain() } }

    override suspend fun createPlaylist(name: String, description: String): Long =
        playlistDao.createPlaylist(
            PlaylistEntity(name = name.trim(), description = description.trim())
        )

    override suspend fun renamePlaylist(playlistId: Long, newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isNotBlank()) {
            playlistDao.renamePlaylist(playlistId, trimmed)
        }
    }

    override suspend fun deletePlaylist(playlistId: Long) =
        playlistDao.deletePlaylist(playlistId)

    override suspend fun addMediaToPlaylist(playlistId: Long, mediaId: String) =
        playlistDao.addMediaAtEnd(playlistId, listOf(mediaId))

    override suspend fun addMediaListToPlaylist(playlistId: Long, mediaIds: List<String>) {
        if (mediaIds.isNotEmpty()) {
            playlistDao.addMediaAtEnd(playlistId, mediaIds.distinct())
        }
    }

    override suspend fun reorderPlaylistTrack(playlistId: Long, fromIndex: Int, toIndex: Int) =
        playlistDao.reorderTrack(playlistId, fromIndex, toIndex)

    override suspend fun removeMediaFromPlaylist(playlistId: Long, mediaId: String) =
        playlistDao.removeMediaFromPlaylist(playlistId, mediaId)
}

@Singleton
class PlaybackHistoryRepositoryImpl @Inject constructor(
    private val historyDao: HistoryDao,
    private val mediaDao: MediaDao
) : PlaybackHistoryRepository {
    override fun observeHistory(): Flow<List<HistoryEntryModel>> =
        historyDao.observeRecentHistory().map { rows ->
            rows.map { row ->
                HistoryEntryModel(
                    historyId = row.historyId,
                    mediaItem = row.media.toDomain(),
                    playedAtMs = row.playedAtMs,
                    positionMs = row.positionMs
                )
            }
        }

    override suspend fun recordPlayback(mediaId: String, positionMs: Long) {
        val now = System.currentTimeMillis()
        mediaDao.recordPlay(mediaId, positionMs.coerceAtLeast(0L), now)
        historyDao.deleteEntriesForMedia(mediaId)
        historyDao.insertHistory(
            HistoryEntity(
                mediaId = mediaId,
                playedAtMs = now,
                positionMs = positionMs.coerceAtLeast(0L)
            )
        )
    }

    override suspend fun clearHistory() = historyDao.clearAll()
}

@Singleton
class PreferencesRepositoryImpl @Inject constructor(
    private val dataStore: PreferencesDataStore
) : PreferencesRepository {
    override val preferences: Flow<UserPreferences> = dataStore.preferencesFlow

    override suspend fun setOnboardingCompleted(completed: Boolean) =
        dataStore.setOnboardingCompleted(completed)

    override suspend fun setAutoScanOnLaunch(enabled: Boolean) =
        dataStore.setAutoScanOnLaunch(enabled)

    override suspend fun setHideShortAudioClips(enabled: Boolean) =
        dataStore.setHideShortAudioClips(enabled)

    override suspend fun setResumeVideoPosition(enabled: Boolean) =
        dataStore.setResumeVideoPosition(enabled)

    override suspend fun setDefaultPlaybackSpeed(speed: Float) =
        dataStore.setDefaultPlaybackSpeed(speed)

    override suspend fun setSort(option: SortOption, direction: SortDirection) =
        dataStore.setSort(option, direction)

    override suspend fun setVideoSort(option: SortOption, direction: SortDirection) =
        dataStore.setVideoSort(option, direction)

    override suspend fun setSeekIntervalSec(seconds: Int) =
        dataStore.setSeekIntervalSec(seconds)

    override suspend fun setBackgroundVideoPlayback(enabled: Boolean) =
        dataStore.setBackgroundVideoPlayback(enabled)

    override suspend fun setVideoViewMode(mode: VideoViewMode) =
        dataStore.setVideoViewMode(mode)

    override suspend fun setDefaultAspectRatio(aspectRatio: VideoAspectRatio) =
        dataStore.setDefaultAspectRatio(aspectRatio)

    override suspend fun setSubtitleStyle(
        fontSizeSp: Float,
        edgeStyle: SubtitleEdgeStyle,
        backgroundOpacity: Float,
        delayMs: Long,
        textColor: SubtitleColorPreset,
        bottomPaddingPercent: Int
    ) = dataStore.setSubtitleStyle(
        fontSizeSp = fontSizeSp,
        edgeStyle = edgeStyle,
        backgroundOpacity = backgroundOpacity,
        delayMs = delayMs,
        textColor = textColor,
        bottomPaddingPercent = bottomPaddingPercent
    )

    override suspend fun setControlsAutoHideSec(seconds: Int) =
        dataStore.setControlsAutoHideSec(seconds)

    override suspend fun setGestureConfig(config: VideoGestureConfig) =
        dataStore.setGestureConfig(config)

    override suspend fun setCrossfadeDurationSec(seconds: Int) =
        dataStore.setCrossfadeDurationSec(seconds)

    override suspend fun setGaplessPlaybackEnabled(enabled: Boolean) =
        dataStore.setGaplessPlaybackEnabled(enabled)

    override suspend fun setLoudnessNormalization(enabled: Boolean, targetGainMb: Int) =
        dataStore.setLoudnessNormalization(enabled, targetGainMb)

    override suspend fun setActiveProfileId(profileId: Long?) =
        dataStore.setActiveProfileId(profileId)

    override suspend fun setAutoPipEnabled(enabled: Boolean) =
        dataStore.setAutoPipEnabled(enabled)

    override suspend fun setAiCloudConsentGranted(granted: Boolean) =
        dataStore.setAiCloudConsentGranted(granted)

    override suspend fun setAiPreferredMode(mode: AiProviderMode) =
        dataStore.setAiPreferredMode(mode)

    override suspend fun setActivityRecommendationsEnabled(enabled: Boolean) =
        dataStore.setActivityRecommendationsEnabled(enabled)

    override suspend fun setPreferredAudioLanguage(language: String) =
        dataStore.setPreferredAudioLanguage(language)

    override suspend fun setPreferredSubtitleLanguage(language: String) =
        dataStore.setPreferredSubtitleLanguage(language)

    override suspend fun setAutoNextEnabled(enabled: Boolean) =
        dataStore.setAutoNextEnabled(enabled)

    override suspend fun setVaultAutoLockMinutes(minutes: Int) =
        dataStore.setVaultAutoLockMinutes(minutes)

    override suspend fun applyThemePersonalization(config: ThemePersonalizationConfig) =
        dataStore.applyThemePersonalization(config)

    override suspend fun setActivePersonalizationProfileId(profileId: Long?) =
        dataStore.setActivePersonalizationProfileId(profileId)

    override suspend fun setLocalDiscoveryConsentGranted(granted: Boolean) =
        dataStore.setLocalDiscoveryConsentGranted(granted)

    override suspend fun updateAndroidAutoSettings(settings: AndroidAutoSettings) =
        dataStore.updateAndroidAutoSettings(settings)

    override suspend fun getOrCreateContinuityDeviceId(): String =
        dataStore.getOrCreateContinuityDeviceId()

    override suspend fun setContinuityDeviceName(name: String) =
        dataStore.setContinuityDeviceName(name)

    override suspend fun updateContinuitySyncOptions(
        syncPositions: Boolean?,
        syncPlaylists: Boolean?,
        syncBookmarks: Boolean?,
        syncNotes: Boolean?,
        syncPreferences: Boolean?,
        conflictPolicy: ConflictPolicy?,
        wifiOnly: Boolean?,
        lastSyncedAtMs: Long?
    ) = dataStore.updateContinuitySyncOptions(
        syncPositions = syncPositions,
        syncPlaylists = syncPlaylists,
        syncBookmarks = syncBookmarks,
        syncNotes = syncNotes,
        syncPreferences = syncPreferences,
        conflictPolicy = conflictPolicy,
        wifiOnly = wifiOnly,
        lastSyncedAtMs = lastSyncedAtMs
    )

    override suspend fun setAllowInsecureHttpStreams(allowed: Boolean) =
        dataStore.setAllowInsecureHttpStreams(allowed)

    override suspend fun addExcludedFolderPath(path: String) =
        dataStore.addExcludedFolderPath(path)

    override suspend fun removeExcludedFolderPath(path: String) =
        dataStore.removeExcludedFolderPath(path)

    override suspend fun clearExcludedFolders() =
        dataStore.clearExcludedFolders()

    override suspend fun setStopPlaybackOnTaskRemoved(enabled: Boolean) =
        dataStore.setStopPlaybackOnTaskRemoved(enabled)

    override suspend fun setHideVoiceNotesAndRecordings(enabled: Boolean) =
        dataStore.setHideVoiceNotesAndRecordings(enabled)

    override suspend fun addRecentSearchQuery(query: String) =
        dataStore.addRecentSearchQuery(query)

    override suspend fun clearRecentSearchQueries() =
        dataStore.clearRecentSearchQueries()
}
