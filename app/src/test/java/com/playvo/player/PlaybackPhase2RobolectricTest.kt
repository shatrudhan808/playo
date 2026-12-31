package com.playvo.player

import android.content.Context
import android.net.Uri
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.media3.common.MimeTypes
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.playvo.player.data.local.MediaXDatabase
import com.playvo.player.data.local.PreferencesDataStore
import com.playvo.player.data.local.entity.MediaEntity
import com.playvo.player.data.repository.MediaPlaybackSettingsRepositoryImpl
import com.playvo.player.data.repository.MusicStatsRepositoryImpl
import com.playvo.player.data.repository.PlaybackHistoryRepositoryImpl
import com.playvo.player.data.repository.PlaybackRepositoryImpl
import com.playvo.player.data.repository.PlaylistRepositoryImpl
import com.playvo.player.data.repository.PreferencesRepositoryImpl
import com.playvo.player.domain.model.AbRepeatState
import com.playvo.player.domain.model.DecoderInfo
import com.playvo.player.domain.model.GenreModel
import com.playvo.player.domain.model.LastPlaybackMode
import com.playvo.player.domain.model.LibraryPermissionState
import com.playvo.player.domain.model.MediaItemModel
import com.playvo.player.domain.model.MediaTrackInfo
import com.playvo.player.domain.model.MediaType
import com.playvo.player.domain.model.PlaybackState
import com.playvo.player.domain.model.RepeatMode
import com.playvo.player.domain.model.SmartPlaylistType
import com.playvo.player.domain.model.SortDirection
import com.playvo.player.domain.model.SortOption
import com.playvo.player.domain.model.SubtitleEdgeStyle
import com.playvo.player.domain.model.SubtitleStyleConfig
import com.playvo.player.domain.model.UserPreferences
import com.playvo.player.domain.model.VideoAspectRatio
import com.playvo.player.domain.model.VideoViewMode
import com.playvo.player.domain.repository.MediaLibraryRepository
import com.playvo.player.player.Media3PlayerController
import com.playvo.player.player.MediaItemConverter
import com.playvo.player.player.MediaSessionCommands
import com.playvo.player.player.MediaXPlaybackService
import com.playvo.player.ui.components.PlaybackSlider
import com.playvo.player.ui.screens.player.AspectRatioSheet
import com.playvo.player.ui.screens.player.AudioPlayerContent
import com.playvo.player.ui.screens.player.AudioTrackSelectionSheet
import com.playvo.player.ui.screens.player.DecoderInfoSheet
import com.playvo.player.ui.screens.player.PlaybackQueueSheet
import com.playvo.player.ui.screens.player.PlayerSettingsSheet
import com.playvo.player.ui.screens.player.SubtitleSelectionSheet
import com.playvo.player.ui.theme.MediaXTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
class PlaybackPhase2RobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var database: MediaXDatabase
    private lateinit var prefsStore: PreferencesDataStore
    private lateinit var playlistRepo: PlaylistRepositoryImpl
    private lateinit var playbackRepo: PlaybackRepositoryImpl

    private val sampleAudio1 = MediaItemModel(
        id = "audio_1",
        mediaStoreId = 1L,
        uriString = "content://media/external/audio/media/1",
        title = "Violet Horizon",
        artist = "Synth Lab",
        album = "Night Drive",
        albumId = 10L,
        folderName = "Music",
        folderPath = "Music/",
        durationMs = 210_000L,
        sizeBytes = 6_400_000L,
        mimeType = "audio/mpeg",
        dateAddedSec = 1000L,
        type = MediaType.AUDIO
    )

    private val sampleAudio2 = MediaItemModel(
        id = "audio_2",
        mediaStoreId = 2L,
        uriString = "content://media/external/audio/media/2",
        title = "Astral Rain",
        artist = "Synth Lab",
        album = "Night Drive",
        albumId = 10L,
        folderName = "Music",
        folderPath = "Music/",
        durationMs = 195_000L,
        sizeBytes = 5_800_000L,
        mimeType = "audio/flac",
        dateAddedSec = 1050L,
        type = MediaType.AUDIO
    )

    private val sampleVideo = MediaItemModel(
        id = "video_1",
        mediaStoreId = 3L,
        uriString = "content://media/external/video/media/3",
        title = "Cyber City Demo",
        artist = "",
        album = "",
        albumId = 0L,
        folderName = "Movies",
        folderPath = "Movies/",
        durationMs = 600_000L,
        sizeBytes = 140_000_000L,
        mimeType = "video/mp4",
        dateAddedSec = 1100L,
        width = 1920,
        height = 1080,
        bitrate = 8_000_000,
        type = MediaType.VIDEO
    )

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, MediaXDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        prefsStore = PreferencesDataStore(context)
        playlistRepo = PlaylistRepositoryImpl(database.playlistDao())
        playbackRepo = PlaybackRepositoryImpl(
            playbackQueueDao = database.playbackQueueDao(),
            mediaDao = database.mediaDao(),
            preferencesDataStore = prefsStore,
            playlistRepository = playlistRepo
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `playback repository saves restores and converts queue to playlist`() = runBlocking {
        database.mediaDao().upsertAll(
            listOf(
                MediaEntity.fromDomain(sampleAudio1),
                MediaEntity.fromDomain(sampleAudio2),
                MediaEntity.fromDomain(sampleVideo)
            )
        )

        playbackRepo.savePlaybackSession(
            queue = listOf(sampleAudio1, sampleAudio2, sampleVideo),
            currentMediaId = sampleAudio2.id,
            positionMs = 42_500L,
            shuffleEnabled = true,
            repeatMode = RepeatMode.ALL,
            playbackSpeed = 1.5f,
            lastMode = LastPlaybackMode.AUDIO,
            externalSubtitlesByMediaId = mapOf(
                sampleVideo.id to ("content://subs/demo.srt" to "demo.srt")
            )
        )

        val restored = playbackRepo.restorePlaybackSession()
        assertNotNull(restored)
        restored!!
        assertEquals(3, restored.queue.size)
        assertEquals(sampleAudio2.id, restored.currentItem?.id)
        assertEquals(1, restored.currentIndex)
        assertEquals(42_500L, restored.positionMs)
        assertTrue(restored.shuffleEnabled)
        assertEquals(RepeatMode.ALL, restored.repeatMode)
        assertEquals(1.5f, restored.playbackSpeed, 0.001f)
        assertEquals(LastPlaybackMode.AUDIO, restored.lastMode)
        assertEquals(
            "content://subs/demo.srt" to "demo.srt",
            restored.externalSubtitlesByMediaId[sampleVideo.id]
        )

        val savedPlaylistId = playbackRepo.saveQueueAsPlaylist(
            name = "Session Mix",
            queue = restored.queue
        )
        val playlistItems = playlistRepo.observePlaylistMedia(savedPlaylistId).first()
        assertEquals(3, playlistItems.size)

        playbackRepo.clearPlaybackSession()
        assertNull(playbackRepo.restorePlaybackSession())
    }

    @Test
    fun `preferences datastore persists Phase 2 playback controls`() = runBlocking {
        prefsStore.setSeekIntervalSec(15)
        prefsStore.setBackgroundVideoPlayback(true)
        prefsStore.setVideoViewMode(VideoViewMode.LIST)
        prefsStore.setDefaultAspectRatio(VideoAspectRatio.RATIO_16_9)
        prefsStore.setSubtitleStyle(
            fontSizeSp = 24f,
            edgeStyle = SubtitleEdgeStyle.DROP_SHADOW,
            backgroundOpacity = 0.7f,
            delayMs = 500L
        )
        prefsStore.setControlsAutoHideSec(6)

        val prefs = prefsStore.preferencesFlow.first()
        assertEquals(15, prefs.seekIntervalSec)
        assertTrue(prefs.backgroundVideoPlayback)
        assertEquals(VideoViewMode.LIST, prefs.videoViewMode)
        assertEquals(VideoAspectRatio.RATIO_16_9, prefs.defaultAspectRatio)
        assertEquals(24f, prefs.subtitleFontSizeSp, 0.01f)
        assertEquals(SubtitleEdgeStyle.DROP_SHADOW, prefs.subtitleEdgeStyle)
        assertEquals(0.7f, prefs.subtitleBackgroundOpacity, 0.01f)
        assertEquals(500L, prefs.subtitleDelayMs)
        assertEquals(6, prefs.controlsAutoHideSec)
    }

    @Test
    fun `player controller keeps miniplayer session active when backgrounded with allowVideoPause false`() = runBlocking {
        database.mediaDao().upsertAll(listOf(MediaEntity.fromDomain(sampleVideo)))
        playbackRepo.savePlaybackSession(
            queue = listOf(sampleVideo),
            currentMediaId = sampleVideo.id,
            positionMs = 12_000L,
            shuffleEnabled = false,
            repeatMode = RepeatMode.OFF,
            playbackSpeed = 1.0f,
            lastMode = LastPlaybackMode.VIDEO
        )
        val controller = Media3PlayerController(
            context = context,
            mediaLibraryRepository = NoOpMediaLibraryRepository(),
            historyRepository = PlaybackHistoryRepositoryImpl(database.historyDao(), database.mediaDao()),
            preferencesRepository = PreferencesRepositoryImpl(prefsStore),
            playbackRepository = playbackRepo,
            mediaPlaybackSettingsRepository = MediaPlaybackSettingsRepositoryImpl(database.mediaPlaybackSettingsDao()),
            musicStatsRepository = MusicStatsRepositoryImpl(database.musicStatisticsDao()),
            continuityRepository = dagger.Lazy<com.playvo.player.domain.repository.ContinuityRepository> { NoOpContinuityRepository() }
        )

        controller.restoreLastSessionIfIdle()
        val deadlineMs = System.currentTimeMillis() + 3_000L
        while (controller.playbackState.value.currentItem == null &&
            System.currentTimeMillis() < deadlineMs
        ) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(25L)
        }
        assertEquals(sampleVideo.id, controller.playbackState.value.currentItem?.id)

        controller.seekTo(18_500L)
        controller.onAppBackgrounded(allowVideoPause = false)
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertEquals(sampleVideo.id, controller.playbackState.value.currentItem?.id)
        assertEquals(18_500L, controller.playbackState.value.positionMs)

        controller.onAppForegrounded()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertEquals(sampleVideo.id, controller.playbackState.value.currentItem?.id)

        val persistDeadlineMs = System.currentTimeMillis() + 3_000L
        while (playbackRepo.restorePlaybackSession()?.positionMs != 18_500L &&
            System.currentTimeMillis() < persistDeadlineMs
        ) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(25L)
        }
        assertEquals(18_500L, playbackRepo.restorePlaybackSession()?.positionMs)
    }

    @Test
    fun `media item converter infers subtitle mime types and builds configurations`() {
        assertEquals(
            MimeTypes.APPLICATION_SUBRIP,
            MediaItemConverter.inferSubtitleMimeType("content://doc/sub.srt", "sub.srt")
        )
        assertEquals(
            MimeTypes.TEXT_VTT,
            MediaItemConverter.inferSubtitleMimeType("content://doc/track.vtt", null)
        )
        assertEquals(
            MimeTypes.TEXT_SSA,
            MediaItemConverter.inferSubtitleMimeType("content://doc/anime.ass", "anime.ass")
        )

        val mediaItem = MediaItemConverter.toMedia3Item(
            item = sampleVideo,
            externalSubtitleUri = "content://doc/track.vtt",
            externalSubtitleLabel = "English VTT"
        )
        assertEquals(sampleVideo.id, mediaItem.mediaId)
        assertEquals(1, mediaItem.localConfiguration?.subtitleConfigurations?.size)
        assertEquals(
            MimeTypes.TEXT_VTT,
            mediaItem.localConfiguration?.subtitleConfigurations?.first()?.mimeType
        )
    }

    @Test
    fun `player controller restores queue reorders removes and manages aspect ratio and ab repeat`() = runBlocking {
        database.mediaDao().upsertAll(
            listOf(
                MediaEntity.fromDomain(sampleAudio1),
                MediaEntity.fromDomain(sampleAudio2)
            )
        )
        playbackRepo.savePlaybackSession(
            queue = listOf(sampleAudio1, sampleAudio2),
            currentMediaId = sampleAudio1.id,
            positionMs = 15_000L,
            shuffleEnabled = false,
            repeatMode = RepeatMode.ONE,
            playbackSpeed = 1.25f,
            lastMode = LastPlaybackMode.AUDIO
        )

        val controller = Media3PlayerController(
            context = context,
            mediaLibraryRepository = NoOpMediaLibraryRepository(),
            historyRepository = PlaybackHistoryRepositoryImpl(database.historyDao(), database.mediaDao()),
            preferencesRepository = PreferencesRepositoryImpl(prefsStore),
            playbackRepository = playbackRepo,
            mediaPlaybackSettingsRepository = MediaPlaybackSettingsRepositoryImpl(database.mediaPlaybackSettingsDao()),
            musicStatsRepository = MusicStatsRepositoryImpl(database.musicStatisticsDao()),
            continuityRepository = dagger.Lazy<com.playvo.player.domain.repository.ContinuityRepository> { NoOpContinuityRepository() }
        )

        controller.restoreLastSessionIfIdle()
        val deadlineMs = System.currentTimeMillis() + 3_000L
        while (controller.playbackState.value.currentItem == null &&
            System.currentTimeMillis() < deadlineMs
        ) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(25L)
        }

        val state = controller.playbackState.value
        assertEquals(sampleAudio1.id, state.currentItem?.id)
        assertEquals(2, state.queue.size)
        assertEquals(RepeatMode.ONE, state.repeatMode)
        assertEquals(1.25f, state.playbackSpeed, 0.01f)

        controller.moveQueueItem(0, 1)
        assertEquals(listOf(sampleAudio2.id, sampleAudio1.id), controller.playbackState.value.queue.map { it.id })

        controller.playNext(sampleVideo)
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertEquals(listOf(sampleAudio2.id, sampleAudio1.id, sampleVideo.id), controller.playbackState.value.queue.map { it.id })

        controller.removeFromQueue(2)
        controller.removeFromQueue(0)
        assertEquals(listOf(sampleAudio1.id), controller.playbackState.value.queue.map { it.id })

        controller.setAspectRatio(VideoAspectRatio.ZOOM)
        assertEquals(VideoAspectRatio.ZOOM, controller.playbackState.value.aspectRatio)

        controller.setAbRepeatPointA()
        assertEquals(15_000L, controller.playbackState.value.abRepeat.pointAMs)
        assertFalse(controller.playbackState.value.abRepeat.isActive)
        controller.clearAbRepeat()
        assertEquals(AbRepeatState(), controller.playbackState.value.abRepeat)

        val persistDeadlineMs = System.currentTimeMillis() + 3_000L
        while (database.playbackQueueDao().getQueueSnapshot().size != 1 &&
            System.currentTimeMillis() < persistDeadlineMs
        ) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(25L)
        }
        assertEquals(listOf(sampleAudio1.id), database.playbackQueueDao().getQueueSnapshot().map { it.mediaId })
    }

    @Test
    fun `audio player screen triggers transport shuffle repeat and queue sheet`() {
        var playPauseClicks = 0
        var shuffleClicks = 0
        var repeatClicks = 0
        var moveCalled = false

        composeRule.setContent {
            MediaXTheme {
                AudioPlayerContent(
                    playbackState = PlaybackState(
                        currentItem = sampleAudio1,
                        queue = listOf(sampleAudio1, sampleAudio2),
                        currentIndex = 0,
                        isPlaying = true,
                        positionMs = 50_000L,
                        durationMs = 210_000L,
                        playbackSpeed = 1.0f
                    ),
                    onBackClick = {},
                    onTogglePlayPause = { playPauseClicks++ },
                    onSkipNext = {},
                    onSkipPrevious = {},
                    onSeekTo = {},
                    onToggleShuffle = { shuffleClicks++ },
                    onCycleRepeat = { repeatClicks++ },
                    onSetSpeed = {},
                    onToggleFavorite = {},
                    onAddToPlaylist = {},
                    onShowMediaInfo = {},
                    onPlayQueueItemAt = {},
                    onMoveQueueItem = { _, _ -> moveCalled = true },
                    onRemoveQueueItem = {},
                    onSaveQueueAsPlaylist = {},
                    onRetry = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("audio_player_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("audio_player_play_pause").performClick()
        composeRule.onNodeWithTag("audio_player_shuffle").performClick()
        composeRule.onNodeWithTag("audio_player_repeat").performClick()
        composeRule.onNodeWithTag("audio_player_queue_button").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("queue_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("queue_move_down_0").performClick()

        assertEquals(1, playPauseClicks)
        assertEquals(1, shuffleClicks)
        assertEquals(1, repeatClicks)
        assertTrue(moveCalled)
    }

    @Test
    fun `audio track selection sheet selects track`() {
        var selectedTrackIdx = -1
        composeRule.setContent {
            MediaXTheme {
                AudioTrackSelectionSheet(
                    audioTracks = listOf(
                        MediaTrackInfo(0, 0, "a0", "English • Stereo", "en", "audio/mp4a-latm", true, false, 2, 48000),
                        MediaTrackInfo(1, 0, "a1", "Japanese • Stereo", "ja", "audio/mp4a-latm", false, false, 2, 48000)
                    ),
                    onDismiss = {},
                    onSelectTrack = { g, _ -> selectedTrackIdx = g }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("audio_track_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("audio_track_option_1").performClick()
        assertEquals(1, selectedTrackIdx)
    }

    @Test
    fun `aspect ratio sheet selects zoom mode`() {
        var selectedAspect: VideoAspectRatio? = null
        composeRule.setContent {
            MediaXTheme {
                AspectRatioSheet(
                    currentRatio = VideoAspectRatio.FIT,
                    onDismiss = {},
                    onSelectRatio = { selectedAspect = it }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("aspect_ratio_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("aspect_ratio_option_zoom").performClick()
        assertEquals(VideoAspectRatio.ZOOM, selectedAspect)
    }

    @Test
    fun `decoder info sheet displays telemetry`() {
        composeRule.setContent {
            MediaXTheme {
                DecoderInfoSheet(
                    item = sampleVideo,
                    decoderInfo = DecoderInfo(
                        videoCodec = "avc1.640028",
                        videoMimeType = "video/avc",
                        resolution = "1920 x 1080",
                        frameRate = 60f,
                        videoBitrateBps = 8_000_000,
                        audioCodec = "mp4a.40.2",
                        audioChannels = 2,
                        audioSampleRateHz = 48000,
                        renderedFrames = 1200,
                        droppedFrames = 0
                    ),
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("decoder_info_sheet").assertIsDisplayed()
        composeRule.onNodeWithText("1920 x 1080").assertIsDisplayed()
        composeRule.onNodeWithText("avc1.640028").assertIsDisplayed()
    }

    @Test
    fun `player settings sheet updates seek interval`() {
        var selectedSeekInterval = 0
        composeRule.setContent {
            MediaXTheme {
                PlayerSettingsSheet(
                    preferences = UserPreferences(seekIntervalSec = 10),
                    onDismiss = {},
                    onSetSeekInterval = { selectedSeekInterval = it },
                    onSetBackgroundVideo = {},
                    onSetResumeVideo = {},
                    onSetAutoHideSec = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("player_settings_sheet").assertIsDisplayed()
        composeRule.onNodeWithText("30s").performClick()
        assertEquals(30, selectedSeekInterval)
    }

    @Test
    fun `subtitle sheet renders external picker and style controls`() {
        var externalPickerClicked = false
        var updatedDelay = 0L
        composeRule.setContent {
            MediaXTheme {
                SubtitleSelectionSheet(
                    subtitleTracks = listOf(
                        MediaTrackInfo(0, 0, "s0", "English • SRT", "en", MimeTypes.APPLICATION_SUBRIP, true)
                    ),
                    externalSubtitleLabel = null,
                    subtitleStyle = SubtitleStyleConfig(),
                    onDismiss = {},
                    onSelectTrack = { _, _ -> },
                    onPickExternalSubtitle = { externalPickerClicked = true },
                    onClearExternalSubtitle = {},
                    onUpdateStyle = { updatedDelay = it.delayMs }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("subtitle_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("subtitle_pick_external_button").performClick()
        composeRule.onNodeWithText("+500ms").performClick()
        assertTrue(externalPickerClicked)
        assertEquals(500L, updatedDelay)
    }

    @Test
    fun `queue sheet displays save playlist button and triggers remove`() {
        var removedIdx = -1
        composeRule.setContent {
            MediaXTheme {
                PlaybackQueueSheet(
                    queue = listOf(sampleAudio1, sampleAudio2),
                    currentIndex = 0,
                    onDismiss = {},
                    onPlayAt = {},
                    onMoveItem = { _, _ -> },
                    onRemoveItem = { removedIdx = it },
                    onSaveAsPlaylist = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("queue_save_playlist_button").assertIsDisplayed()
        composeRule.onNodeWithTag("queue_remove_1").performClick()
        assertEquals(1, removedIdx)
    }

    @Test
    fun `playback slider renders compact progress bar and close action contracts exist`() {
        composeRule.setContent {
            MediaXTheme {
                PlaybackSlider(
                    positionMs = 45_000L,
                    durationMs = 180_000L,
                    onSeekTo = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("playback_slider").assertIsDisplayed()
        composeRule.onNodeWithText("0:45").assertIsDisplayed()
        composeRule.onNodeWithText("3:00").assertIsDisplayed()
        assertEquals("com.playvo.player.action.CLOSE_MEDIA_PLAYER", MediaXPlaybackService.ACTION_CLOSE_MEDIA_PLAYER)
        assertEquals(MediaSessionCommands.ACTION_SESSION_DISMISSED, MediaSessionCommands.COMMAND_SESSION_DISMISSED.customAction)
    }

    private class NoOpMediaLibraryRepository : MediaLibraryRepository {
        override fun observeAllMedia(): Flow<List<MediaItemModel>> = emptyFlow()
        override fun observeAudio(sortOption: SortOption, sortDirection: SortDirection): Flow<List<MediaItemModel>> = emptyFlow()
        override fun observeVideos(sortOption: SortOption, sortDirection: SortDirection): Flow<List<MediaItemModel>> = emptyFlow()
        override fun observeAlbums() = emptyFlow<List<com.playvo.player.domain.model.AlbumModel>>()
        override fun observeArtists() = emptyFlow<List<com.playvo.player.domain.model.ArtistModel>>()
        override fun observeGenres(): Flow<List<GenreModel>> = emptyFlow()
        override fun observeFolders() = emptyFlow<List<com.playvo.player.domain.model.FolderModel>>()
        override fun observeFavorites(): Flow<List<MediaItemModel>> = emptyFlow()
        override fun observeAlbumTracks(albumId: Long): Flow<List<MediaItemModel>> = emptyFlow()
        override fun observeArtistTracks(artistName: String): Flow<List<MediaItemModel>> = emptyFlow()
        override fun observeGenreTracks(genreName: String): Flow<List<MediaItemModel>> = emptyFlow()
        override fun observeFolderMedia(folderPath: String): Flow<List<MediaItemModel>> = emptyFlow()
        override fun observeSmartPlaylist(type: SmartPlaylistType): Flow<List<MediaItemModel>> = emptyFlow()
        override fun searchMedia(query: String): Flow<List<MediaItemModel>> = emptyFlow()
        override fun pagedAudio() = emptyFlow<androidx.paging.PagingData<MediaItemModel>>()
        override fun pagedVideos() = emptyFlow<androidx.paging.PagingData<MediaItemModel>>()
        override suspend fun getMediaById(id: String): MediaItemModel? = null
        override suspend fun scanLibrary(): Result<Int> = Result.success(0)
        override suspend fun importSafUris(uris: List<Uri>): List<MediaItemModel> = emptyList()
        override suspend fun toggleFavorite(mediaId: String) {}
        override suspend fun setFavoritesBatch(mediaIds: List<String>, favorite: Boolean) {}
        override suspend fun saveResumePosition(mediaId: String, positionMs: Long) {}
        override suspend fun deleteMediaRecord(mediaId: String) {}
        override fun checkPermissionState(): LibraryPermissionState = LibraryPermissionState.GRANTED
        override fun requiredMediaPermissions(): Array<String> = emptyArray()
        override fun scheduleBackgroundScan() {}
    }

    private class NoOpContinuityRepository : com.playvo.player.domain.repository.ContinuityRepository {
        override val accountState = kotlinx.coroutines.flow.MutableStateFlow(com.playvo.player.domain.model.ContinuityAccountState())
        override fun observeDevices() = emptyFlow<List<com.playvo.player.domain.model.ContinuityDeviceModel>>()
        override fun observePlaybackSyncRecords() = emptyFlow<List<com.playvo.player.domain.model.PlaybackSyncSummary>>()
        override fun observeOpenConflicts() = emptyFlow<List<com.playvo.player.domain.model.SyncConflictModel>>()
        override fun observePendingOperations() = emptyFlow<List<com.playvo.player.domain.model.PendingSyncOperationModel>>()
        override fun observeContinuityPrefs() = kotlinx.coroutines.flow.flowOf(com.playvo.player.domain.model.ContinuityPrefsModel())
        override suspend fun tryAutoSignIn() = Result.success(com.playvo.player.domain.model.ContinuityAccountState())
        override suspend fun signInWithGoogle(activity: android.app.Activity) = Result.success(com.playvo.player.domain.model.ContinuityAccountState())
        override suspend fun signOut() {}
        override suspend fun deleteAccountData() = Result.success(Unit)
        override suspend fun registerOrHeartbeatCurrentDevice(customName: String?) =
            Result.success(com.playvo.player.domain.model.ContinuityDeviceModel(deviceId = "test", deviceName = "Test"))
        override suspend fun renameDevice(deviceId: String, newName: String) = Result.success(Unit)
        override suspend fun revokeDevice(deviceId: String) = Result.success(Unit)
        override suspend fun syncNow() = Result.success(0)
        override suspend fun queuePlaybackPositionSync(item: MediaItemModel, positionMs: Long, completed: Boolean) {}
        override suspend fun updateContinuityPrefs(
            syncPositions: Boolean?,
            syncPlaylists: Boolean?,
            syncBookmarks: Boolean?,
            syncNotes: Boolean?,
            syncPreferences: Boolean?,
            conflictPolicy: com.playvo.player.domain.model.ConflictPolicy?,
            wifiOnly: Boolean?
        ) = Result.success(Unit)
        override suspend fun resolveConflict(conflictId: String, useLocal: Boolean) = Result.success(Unit)
        override suspend fun resumeFromSyncedRecord(fingerprint: String) =
            Result.failure<MediaItemModel>(IllegalStateException("Unused"))
        override suspend fun getDiagnosticsSnapshot() = com.playvo.player.domain.model.NetworkDiagnosticsSnapshot()
    }
}
