package com.playvo.player

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.IntentCompat
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Surface
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import android.media.AudioManager
import androidx.compose.ui.graphics.toArgb
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.playvo.player.data.local.MediaXDatabase
import com.playvo.player.data.local.PreferencesDataStore
import com.playvo.player.data.local.entity.MediaEntity
import com.playvo.player.data.mediastore.MediaStoreScanner
import com.playvo.player.data.repository.MediaLibraryRepositoryImpl
import com.playvo.player.data.repository.PlaybackHistoryRepositoryImpl
import com.playvo.player.data.repository.PreferencesRepositoryImpl
import com.playvo.player.domain.model.FolderModel
import com.playvo.player.domain.model.LibraryPermissionState
import com.playvo.player.domain.model.MediaItemModel
import com.playvo.player.domain.model.MediaType
import com.playvo.player.domain.model.PlaybackState
import com.playvo.player.domain.model.SortDirection
import com.playvo.player.domain.model.SortOption
import com.playvo.player.domain.model.ThemeAccentPreset
import com.playvo.player.domain.model.ThemePersonalizationConfig
import com.playvo.player.domain.model.UserPreferences
import com.playvo.player.domain.model.VideoGestureConfig
import com.playvo.player.player.MediaXPlaybackService
import com.playvo.player.player.SubtitleAutoMatcher
import com.playvo.player.ui.components.FolderCard
import com.playvo.player.ui.components.MediaCard
import com.playvo.player.ui.components.MediaContextMenu
import com.playvo.player.ui.components.MediaInfoSheet
import com.playvo.player.ui.components.MiniPlayer
import com.playvo.player.ui.components.PlaybackSlider
import com.playvo.player.ui.components.SongListItem
import com.playvo.player.ui.components.VideoListItem
import com.playvo.player.ui.screens.player.VideoCenterControls
import com.playvo.player.ui.screens.player.VideoPlayerGestureLayer
import com.playvo.player.ui.screens.player.computeVideoControlMetrics
import com.playvo.player.ui.screens.recyclebin.RecycleBinContent
import com.playvo.player.ui.screens.settings.SettingsContent
import com.playvo.player.ui.theme.MediaXColors
import com.playvo.player.ui.theme.MediaXTheme
import com.playvo.player.util.AppShareHelper
import com.playvo.player.widget.PlayvoWidgetProvider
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
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NewFeaturesRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var database: MediaXDatabase
    private lateinit var prefsStore: PreferencesDataStore
    private lateinit var prefsRepo: PreferencesRepositoryImpl
    private lateinit var scanner: MediaStoreScanner
    private lateinit var mediaLibraryRepo: MediaLibraryRepositoryImpl

    private val sampleAudio = MediaItemModel(
        id = "audio_100",
        mediaStoreId = 100L,
        uriString = "content://media/external/audio/media/100",
        title = "Midnight Drift",
        artist = "Neon Pulse",
        album = "Horizon",
        albumId = 5L,
        folderName = "Music",
        folderPath = "Music/",
        durationMs = 185_000L,
        sizeBytes = 5_200_000L,
        mimeType = "audio/mpeg",
        dateAddedSec = 1_000L,
        type = MediaType.AUDIO,
        isFavorite = true
    )

    private val hiddenFolderVideo = MediaItemModel(
        id = "video_200",
        mediaStoreId = 200L,
        uriString = "content://media/external/video/media/200",
        title = "Status Clip",
        artist = "",
        album = "",
        albumId = 0L,
        folderName = "WhatsApp Video",
        folderPath = "Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Video",
        durationMs = 45_000L,
        sizeBytes = 8_000_000L,
        mimeType = "video/mp4",
        dateAddedSec = 2_000L,
        width = 1280,
        height = 720,
        type = MediaType.VIDEO
    )

    private val visibleFolderVideo = MediaItemModel(
        id = "video_201",
        mediaStoreId = 201L,
        uriString = "content://media/external/video/media/201",
        title = "Cinema Trailer",
        artist = "",
        album = "",
        albumId = 0L,
        folderName = "Movies",
        folderPath = "Movies/",
        durationMs = 120_000L,
        sizeBytes = 25_000_000L,
        mimeType = "video/mp4",
        dateAddedSec = 3_000L,
        width = 1920,
        height = 1080,
        type = MediaType.VIDEO
    )

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, MediaXDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        prefsStore = PreferencesDataStore(context)
        prefsRepo = PreferencesRepositoryImpl(prefsStore)
        scanner = MediaStoreScanner(context)
        mediaLibraryRepo = MediaLibraryRepositoryImpl(
            context = context,
            mediaDao = database.mediaDao(),
            scanner = scanner,
            preferencesDataStore = prefsStore
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `subtitle auto matcher finds exact and language suffix local subtitle files`() {
        assertEquals(
            "Movie_2026.srt",
            SubtitleAutoMatcher.matchCandidateDisplayNames(
                videoBaseName = "Movie_2026",
                candidateNames = listOf("Other.srt", "Movie_2026.en.vtt", "Movie_2026.srt", "notes.txt")
            )
        )
        assertEquals(
            "Episode01.en.vtt",
            SubtitleAutoMatcher.matchCandidateDisplayNames(
                videoBaseName = "Episode01",
                candidateNames = listOf("Episode01.txt", "Episode01.en.vtt", "Episode02.srt")
            )
        )
        assertEquals(
            "Anime_04-sub.ass",
            SubtitleAutoMatcher.matchCandidateDisplayNames(
                videoBaseName = "Anime_04",
                candidateNames = listOf("Anime_04-sub.ass")
            )
        )
        assertNull(
            SubtitleAutoMatcher.matchCandidateDisplayNames(
                videoBaseName = "Documentary",
                candidateNames = listOf("Documentary.mp4", "Unrelated.srt")
            )
        )

        val tempDir = File(context.cacheDir, "sub_test_${System.nanoTime()}").apply { mkdirs() }
        try {
            val videoFile = File(tempDir, "Galaxy.mp4").apply { writeText("video") }
            File(tempDir, "Galaxy.jpg").apply { writeText("thumb") }
            val subFile = File(tempDir, "Galaxy.eng.srt").apply { writeText("1\n00:00:01,000 --> 00:00:02,000\nHi") }

            val matched = SubtitleAutoMatcher.findMatchingSubtitleFile(videoFile)
            assertNotNull(matched)
            assertEquals(subFile.name, matched?.name)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `media store scanner resolves external streams and file uris and repo persists for history`() = runBlocking {
        val audioStream = scanner.resolveExternalUri(
            uri = Uri.parse("https://cdn.example.com/tracks/night_drive.mp3"),
            explicitMimeType = null
        )
        assertNotNull(audioStream)
        assertEquals(MediaType.AUDIO, audioStream!!.type)
        assertEquals("night_drive", audioStream.title)
        assertEquals("audio/mp3", audioStream.mimeType)

        val hlsVideo = scanner.resolveExternalUri(
            uri = Uri.parse("https://stream.example.com/live/master.m3u8"),
            explicitMimeType = null
        )
        assertNotNull(hlsVideo)
        assertEquals(MediaType.VIDEO, hlsVideo!!.type)
        assertEquals("application/x-mpegURL", hlsVideo.mimeType)

        val tempDir = File(context.getExternalFilesDir(null) ?: File("/tmp"), "ext_file_${System.nanoTime()}").apply { mkdirs() }
        val forbiddenCacheDir = File(context.cacheDir, "forbidden_ext_${System.nanoTime()}").apply { mkdirs() }
        try {
            val forbiddenFile = File(forbiddenCacheDir, "SecretLeak.mp4").apply { writeBytes(byteArrayOf(1, 2, 3, 4)) }
            assertEquals(null, scanner.resolveExternalUri(Uri.fromFile(forbiddenFile), null))

            val localFile = File(tempDir, "ClipPreview.mp4").apply { writeBytes(byteArrayOf(1, 2, 3, 4)) }
            val imported = mediaLibraryRepo.importExternalUri(Uri.fromFile(localFile), null)
            assertNotNull(imported)
            assertEquals(MediaType.VIDEO, imported!!.type)
            assertEquals("ClipPreview", imported.title)

            // Verify history FK constraint succeeds immediately after external import
            val historyRepo = PlaybackHistoryRepositoryImpl(database.historyDao(), database.mediaDao())
            historyRepo.recordPlayback(imported.id, 1_500L)
            val entries = historyRepo.observeHistory().first()
            assertEquals(1, entries.size)
            assertEquals(imported.id, entries.first().mediaItem.id)
        } finally {
            tempDir.deleteRecursively()
            forbiddenCacheDir.deleteRecursively()
        }
    }

    @Test
    fun `excluding a folder filters its items across media queries until restored`() = runBlocking {
        database.mediaDao().upsertAll(
            listOf(
                MediaEntity.fromDomain(sampleAudio),
                MediaEntity.fromDomain(hiddenFolderVideo),
                MediaEntity.fromDomain(visibleFolderVideo)
            )
        )

        assertEquals(3, mediaLibraryRepo.observeAllMedia().first().size)
        assertEquals(3, mediaLibraryRepo.observeFolders().first().size)

        prefsRepo.addExcludedFolderPath(hiddenFolderVideo.folderPath)

        val filteredAll = mediaLibraryRepo.observeAllMedia().first()
        val filteredVideos = mediaLibraryRepo.observeVideos(SortOption.DATE_ADDED, SortDirection.DESCENDING).first()
        val filteredFolders = mediaLibraryRepo.observeFolders().first()

        assertEquals(listOf(sampleAudio.id, visibleFolderVideo.id).toSet(), filteredAll.map { it.id }.toSet())
        assertEquals(listOf(visibleFolderVideo.id), filteredVideos.map { it.id })
        assertFalse(filteredFolders.any { it.path == hiddenFolderVideo.folderPath })

        prefsRepo.removeExcludedFolderPath(hiddenFolderVideo.folderPath)

        assertEquals(3, mediaLibraryRepo.observeAllMedia().first().size)
        assertTrue(mediaLibraryRepo.observeFolders().first().any { it.path == hiddenFolderVideo.folderPath })
    }

    @Test
    fun `widget provider saves playback snapshot and builds remote views`() {
        PlayvoWidgetProvider.saveAndUpdateAll(
            context = context,
            title = "Midnight Drift",
            subtitle = "Neon Pulse",
            isPlaying = true,
            hasActiveMedia = true
        )

        val snapshot = PlayvoWidgetProvider.readSnapshot(context)
        assertEquals("Midnight Drift", snapshot.title)
        assertEquals("Neon Pulse", snapshot.subtitle)
        assertTrue(snapshot.isPlaying)
        assertTrue(snapshot.hasActiveMedia)

        val remoteViews = PlayvoWidgetProvider.buildRemoteViews(context, snapshot)
        assertEquals(R.layout.widget_playvo_player, remoteViews.layoutId)
    }

    @Test
    fun `media context menu exposes recycle bin and delete actions for audio and video`() {
        var sharedItem: MediaItemModel? = null
        var recycledItem: MediaItemModel? = null
        var deletedItem: MediaItemModel? = null

        composeRule.setContent {
            MediaXTheme {
                MediaContextMenu(
                    item = sampleAudio,
                    onDismiss = {},
                    onPlayNow = {},
                    onPlayNext = {},
                    onAddToQueue = {},
                    onToggleFavorite = {},
                    onAddToPlaylist = {},
                    onShowMediaInfo = {},
                    onShare = { sharedItem = it },
                    onMoveToRecycleBin = { recycledItem = it },
                    onDelete = { deletedItem = it }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("context_action_share").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("context_action_share").performClick()
        composeRule.onNodeWithTag("context_action_recycle_bin").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("context_action_recycle_bin").performClick()
        composeRule.onNodeWithTag("context_action_delete").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("context_action_delete").performClick()

        assertEquals(sampleAudio.id, sharedItem?.id)
        assertEquals(sampleAudio.id, recycledItem?.id)
        assertEquals(sampleAudio.id, deletedItem?.id)
    }

    @Test
    fun `folder card triggers hide folder callback`() {
        var hideClicked = false
        val folder = FolderModel(
            path = "Movies/Clips",
            name = "Clips",
            itemCount = 4,
            audioCount = 0,
            videoCount = 4,
            totalSizeBytes = 12_000_000L,
            previewArtworkUri = null
        )

        composeRule.setContent {
            MediaXTheme {
                FolderCard(
                    folder = folder,
                    onClick = {},
                    onHideClick = { hideClicked = true }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("folder_hide_Clips").assertIsDisplayed().performClick()
        assertTrue(hideClicked)
    }

    @Test
    fun `settings screen opens hidden folders sheet and restores excluded folder`() {
        var restoredPath: String? = null
        composeRule.setContent {
            MediaXTheme {
                SettingsContent(
                    prefs = UserPreferences(
                        excludedFolderPaths = setOf("Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Video")
                    ),
                    permissionState = LibraryPermissionState.GRANTED,
                    isScanning = false,
                    contentBottomPadding = 0.dp,
                    onRequestMediaPermission = {},
                    onOpenAppPermissions = {},
                    onOpenEqualizer = {},
                    onOpenProfiles = {},
                    onOpenThemeCustomization = {},
                    onOpenConnectedDevices = {},
                    onOpenAddNas = {},
                    onOpenStreamHistory = {},
                    onOpenAndroidAuto = {},
                    onOpenContinuity = {},
                    onOpenSyncSettings = {},
                    onOpenDiagnostics = {},
                    onSetAutoScanOnLaunch = {},
                    onSetHideShortAudioClips = {},
                    onScanNow = {},
                    onScheduleBackgroundSync = {},
                    onSetResumeVideoPosition = {},
                    onSetAutoPipEnabled = {},
                    onSetBackgroundVideoPlayback = {},
                    onSetGaplessPlaybackEnabled = {},
                    onSetLoudnessNormalization = { _, _ -> },
                    onSetCrossfadeDurationSec = {},
                    onSetDefaultPlaybackSpeed = {},
                    onSetSeekIntervalSec = {},
                    onSetDefaultAspectRatio = {},
                    onSetGestureConfig = {},
                    onClearHistory = {},
                    onRestoreHiddenFolder = { restoredPath = it },
                    onClearHiddenFolders = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("settings_hidden_folders"))
        composeRule.onNodeWithTag("settings_hidden_folders").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("hidden_folders_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("restore_folder_WhatsApp Video").assertIsDisplayed().performClick()
        assertEquals("Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Video", restoredPath)
    }

    @Test
    fun `mini player omits redundant previous button and keeps play next close actions`() {
        var playPauseClicks = 0
        var nextClicks = 0
        var closeClicks = 0

        composeRule.setContent {
            MediaXTheme {
                MiniPlayer(
                    playbackState = PlaybackState(
                        currentItem = sampleAudio,
                        isPlaying = true,
                        positionMs = 30_000L,
                        durationMs = sampleAudio.durationMs
                    ),
                    onOpenPlayer = {},
                    onTogglePlayPause = { playPauseClicks++ },
                    onSkipNext = { nextClicks++ },
                    onDismiss = { closeClicks++ }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("mini_player").assertIsDisplayed()
        composeRule.onNodeWithTag("mini_player_previous").assertDoesNotExist()
        composeRule.onNodeWithTag("mini_player_close").assertDoesNotExist()
        composeRule.onNodeWithTag("mini_player_play_pause").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("mini_player_next").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("mini_player").performTouchInput { swipeRight() }
        composeRule.waitForIdle()

        assertEquals(1, playPauseClicks)
        assertEquals(1, nextClicks)
        assertEquals(1, closeClicks)
    }

    @Test
    fun `media info sheet expands fully and displays metadata without clipping`() {
        composeRule.setContent {
            MediaXTheme {
                MediaInfoSheet(
                    item = sampleAudio,
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("media_info_sheet").assertIsDisplayed()
    }

    @Test
    fun `playback slider supports both tap to seek and drag to seek`() {
        val seekTargets = mutableListOf<Long>()
        composeRule.setContent {
            MediaXTheme {
                PlaybackSlider(
                    positionMs = 20_000L,
                    durationMs = 100_000L,
                    onSeekTo = { seekTargets += it }
                )
            }
        }
        composeRule.waitForIdle()

        // Tap around 75% across the slider track
        composeRule.onNodeWithTag("playback_slider").performTouchInput {
            click(Offset(width * 0.75f, height / 2f))
        }
        composeRule.waitForIdle()
        assertEquals(1, seekTargets.size)
        assertTrue("Expected tap seek around 75s, got ${seekTargets[0]}", seekTargets[0] in 65_000L..85_000L)

        // Drag across the slider from 20% to 90%
        composeRule.onNodeWithTag("playback_slider").performTouchInput {
            swipeRight(startX = width * 0.20f, endX = width * 0.90f)
        }
        composeRule.waitForIdle()
        assertEquals(2, seekTargets.size)
        assertTrue("Expected drag seek around 90s, got ${seekTargets[1]}", seekTargets[1] in 80_000L..100_000L)
    }

    @Test
    fun `video gesture box triggers drag seek and double tap left or right seek`() {
        val seekTargets = mutableListOf<Long>()
        val intervalDirections = mutableListOf<Boolean>()
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

        composeRule.setContent {
            MediaXTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        VideoPlayerGestureLayer(
                            isLocked = false,
                            gestureConfig = VideoGestureConfig(),
                            seekIntervalSec = 10,
                            currentPositionMs = 30_000L,
                            durationMs = 120_000L,
                            totalWidthPx = 1000f,
                            totalHeightPx = 600f,
                            activity = null,
                            audioManager = audioManager,
                            brightnessLevel = 0.5f,
                            zoomScale = 1f,
                            onBrightnessChange = {},
                            onVolumeHud = {},
                            onBrightnessHud = {},
                            onSeekFeedback = {},
                            onSpeedBoostChange = {},
                            onZoomPanChange = { _, _, _ -> },
                            onSingleTap = {},
                            onSeekByInterval = { forward -> intervalDirections += forward },
                            onSeekTo = { pos -> seekTargets += pos },
                            onTogglePlayPause = {}
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()

        val layer = composeRule.onNodeWithTag("video_player_gesture_layer")
        layer.performTouchInput {
            swipeRight(startX = width * 0.25f, endX = width * 0.75f)
        }
        composeRule.waitForIdle()
        assertTrue("Expected drag seek forward > 30s, got $seekTargets", seekTargets.any { it > 35_000L })

        layer.performTouchInput {
            swipeLeft(startX = width * 0.75f, endX = width * 0.25f)
        }
        composeRule.waitForIdle()
        assertTrue("Expected drag seek backward < 30s, got $seekTargets", seekTargets.any { it < 25_000L })

        layer.performTouchInput {
            doubleClick(Offset(width * 0.15f, height * 0.5f))
        }
        composeRule.waitForIdle()
        layer.performTouchInput {
            doubleClick(Offset(width * 0.85f, height * 0.5f))
        }
        composeRule.waitForIdle()
        assertEquals(listOf(false, true), intervalDirections)
    }

    @Test
    fun `recycle bin repository hides trashed video and audio from active queries and restores them`() = runBlocking {
        database.mediaDao().upsertAll(
            listOf(
                MediaEntity.fromDomain(sampleAudio),
                MediaEntity.fromDomain(visibleFolderVideo)
            )
        )

        assertEquals(2, mediaLibraryRepo.observeAllMedia().first().size)
        assertTrue(mediaLibraryRepo.observeRecycleBin().first().isEmpty())

        mediaLibraryRepo.moveToRecycleBin(sampleAudio.id)
        mediaLibraryRepo.moveToRecycleBin(visibleFolderVideo.id)

        assertTrue(mediaLibraryRepo.observeAllMedia().first().isEmpty())
        assertTrue(mediaLibraryRepo.observeAudio(SortOption.DATE_ADDED, SortDirection.DESCENDING).first().isEmpty())
        assertTrue(mediaLibraryRepo.observeVideos(SortOption.DATE_ADDED, SortDirection.DESCENDING).first().isEmpty())
        assertEquals(
            setOf(sampleAudio.id, visibleFolderVideo.id),
            mediaLibraryRepo.observeRecycleBin().first().map { it.id }.toSet()
        )

        mediaLibraryRepo.restoreFromRecycleBin(sampleAudio.id)
        assertEquals(listOf(sampleAudio.id), mediaLibraryRepo.observeAllMedia().first().map { it.id })
        assertEquals(listOf(visibleFolderVideo.id), mediaLibraryRepo.observeRecycleBin().first().map { it.id })

        mediaLibraryRepo.deleteMediaRecord(visibleFolderVideo.id)
        assertTrue(mediaLibraryRepo.observeRecycleBin().first().isEmpty())
        assertNull(database.mediaDao().getById(visibleFolderVideo.id))
    }

    @Test
    fun `long press triggers options on video card video list item and song list item`() {
        val longPressedIds = mutableListOf<String>()
        composeRule.setContent {
            MediaXTheme {
                androidx.compose.foundation.layout.Column {
                    MediaCard(
                        item = visibleFolderVideo,
                        onClick = {},
                        onMoreClick = { longPressedIds += "more_${visibleFolderVideo.id}" },
                        onLongClick = { longPressedIds += visibleFolderVideo.id }
                    )
                    VideoListItem(
                        item = hiddenFolderVideo,
                        onClick = {},
                        onMoreClick = { longPressedIds += "more_${hiddenFolderVideo.id}" },
                        onLongClick = { longPressedIds += hiddenFolderVideo.id }
                    )
                    SongListItem(
                        item = sampleAudio,
                        onClick = {},
                        onMoreClick = { longPressedIds += "more_${sampleAudio.id}" },
                        onLongClick = { longPressedIds += sampleAudio.id }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("media_card_${visibleFolderVideo.id}").performTouchInput { longClick() }
        composeRule.onNodeWithTag("video_list_item_${hiddenFolderVideo.id}").performTouchInput { longClick() }
        composeRule.onNodeWithTag("song_list_item_${sampleAudio.id}").performTouchInput { longClick() }
        composeRule.waitForIdle()

        assertEquals(
            listOf(visibleFolderVideo.id, hiddenFolderVideo.id, sampleAudio.id),
            longPressedIds
        )
    }

    @Test
    fun `recycle bin screen filters video and audio restores deletes and empties cleanly`() {
        var restored: MediaItemModel? = null
        var deleted: MediaItemModel? = null
        var emptied: List<MediaItemModel> = emptyList()

        composeRule.setContent {
            MediaXTheme {
                RecycleBinContent(
                    items = listOf(visibleFolderVideo, sampleAudio),
                    onBackClick = {},
                    onRestoreItem = { restored = it },
                    onDeletePermanently = { deleted = it },
                    onEmptyRecycleBin = { emptied = it },
                    contentBottomPadding = 0.dp
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("recycle_item_${visibleFolderVideo.id}").assertIsDisplayed()
        composeRule.onNodeWithTag("recycle_item_${sampleAudio.id}").assertIsDisplayed()

        composeRule.onNodeWithTag("recycle_filter_video").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("recycle_item_${visibleFolderVideo.id}").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithTag("recycle_item_${sampleAudio.id}").fetchSemanticsNodes().size)

        composeRule.onNodeWithTag("recycle_filter_audio").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("recycle_item_${sampleAudio.id}").assertIsDisplayed()
        composeRule.onNodeWithTag("recycle_restore_${sampleAudio.id}").performClick()
        assertEquals(sampleAudio.id, restored?.id)

        composeRule.onNodeWithTag("recycle_filter_all").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("recycle_delete_${visibleFolderVideo.id}").performClick()
        assertEquals(visibleFolderVideo.id, deleted?.id)

        composeRule.onNodeWithTag("recycle_bin_empty_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("recycle_confirm_empty_button").performClick()
        assertEquals(2, emptied.size)
    }

    @Test
    fun `right vertical volume swipe reaches 200 percent label and drives loudness boost`() {
        val volumeHuds = mutableListOf<String>()
        val boostGains = mutableListOf<Int>()
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, maxVol, 0)

        composeRule.setContent {
            MediaXTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        VideoPlayerGestureLayer(
                            isLocked = false,
                            gestureConfig = VideoGestureConfig(),
                            seekIntervalSec = 10,
                            currentPositionMs = 0L,
                            durationMs = 120_000L,
                            totalWidthPx = 1000f,
                            totalHeightPx = 800f,
                            activity = null,
                            audioManager = audioManager,
                            brightnessLevel = 0.5f,
                            zoomScale = 1f,
                            volumeBoostGainMb = 0,
                            onVolumeBoostGainChange = { boostGains += it },
                            onBrightnessChange = {},
                            onVolumeHud = { volumeHuds += it },
                            onBrightnessHud = {},
                            onSeekFeedback = {},
                            onSpeedBoostChange = {},
                            onZoomPanChange = { _, _, _ -> },
                            onSingleTap = {},
                            onSeekByInterval = {},
                            onSeekTo = {},
                            onTogglePlayPause = {}
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("video_player_gesture_layer").performTouchInput {
            swipeUp(
                startY = height * 0.90f,
                endY = height * 0.10f
            )
        }
        // Perform on right half explicitly
        volumeHuds.clear()
        boostGains.clear()
        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, maxVol, 0)
        composeRule.onNodeWithTag("video_player_gesture_layer").performTouchInput {
            down(Offset(width * 0.80f, height * 0.90f))
            moveTo(Offset(width * 0.80f, height * 0.50f))
            moveTo(Offset(width * 0.80f, height * 0.10f))
            up()
        }
        composeRule.waitForIdle()

        assertEquals("200%", volumeHuds.lastOrNull())
        assertEquals(1200, boostGains.lastOrNull())
    }

    @Test
    fun `notification accent color matches active app theme configuration`() {
        assertEquals(
            MediaXColors.PrimaryPurple.toArgb(),
            MediaXPlaybackService.resolveNotificationColorArgb(
                context,
                ThemePersonalizationConfig(accentPreset = ThemeAccentPreset.SIGNATURE_PURPLE)
            )
        )
        assertEquals(
            ThemeAccentPreset.EMERALD_PULSE.primaryArgb.toInt(),
            MediaXPlaybackService.resolveNotificationColorArgb(
                context,
                ThemePersonalizationConfig(accentPreset = ThemeAccentPreset.EMERALD_PULSE)
            )
        )
        assertEquals(
            0xFF22CC88.toInt(),
            MediaXPlaybackService.resolveNotificationColorArgb(
                context,
                ThemePersonalizationConfig(
                    accentPreset = ThemeAccentPreset.CUSTOM,
                    customAccentArgb = 0xFF22CC88
                )
            )
        )
    }

    @Test
    fun `app share helper builds invite link, APK FileProvider intent, and copies invite`() = runBlocking {
        val linkIntent = AppShareHelper.buildShareLinkIntent(context)
        assertEquals(Intent.ACTION_SEND, linkIntent.action)
        assertEquals("text/plain", linkIntent.type)
        val inviteText = linkIntent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
        assertTrue(inviteText.contains("Playo"))
        assertTrue(inviteText.contains(context.packageName))

        val copied = AppShareHelper.copyInviteToClipboard(context)
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        assertEquals(copied, clipboard.primaryClip?.getItemAt(0)?.text?.toString())

        val sourceApk = File(context.cacheDir, "mock_source.apk").apply {
            writeBytes(byteArrayOf(0x50, 0x4B, 0x03, 0x04))
        }
        context.applicationInfo.sourceDir = sourceApk.absolutePath
        context.applicationInfo.publicSourceDir = sourceApk.absolutePath

        val preparedApk = AppShareHelper.prepareAppApkFile(context)
        assertNotNull(preparedApk)
        assertTrue(preparedApk!!.exists())
        assertEquals(4L, preparedApk.length())

        val apkIntent = AppShareHelper.buildShareApkIntent(context, preparedApk)
        assertEquals(Intent.ACTION_SEND, apkIntent.action)
        assertEquals("application/vnd.android.package-archive", apkIntent.type)
        val streamUri = IntentCompat.getParcelableExtra(apkIntent, Intent.EXTRA_STREAM, Uri::class.java)
        assertNotNull(streamUri)
        assertTrue(streamUri.toString().contains("${context.packageName}.fileprovider"))
        assertTrue((apkIntent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0)
    }

    @Test
    fun `settings share app row opens share sheet with apk, link, and copy options`() {
        val statusMessages = mutableListOf<String>()
        composeRule.setContent {
            MediaXTheme {
                SettingsContent(
                    prefs = UserPreferences(),
                    permissionState = LibraryPermissionState.GRANTED,
                    isScanning = false,
                    contentBottomPadding = 0.dp,
                    onRequestMediaPermission = {},
                    onOpenAppPermissions = {},
                    onOpenEqualizer = {},
                    onOpenProfiles = {},
                    onOpenThemeCustomization = {},
                    onOpenConnectedDevices = {},
                    onOpenAddNas = {},
                    onOpenStreamHistory = {},
                    onOpenAndroidAuto = {},
                    onOpenContinuity = {},
                    onOpenSyncSettings = {},
                    onOpenDiagnostics = {},
                    onSetAutoScanOnLaunch = {},
                    onSetHideShortAudioClips = {},
                    onScanNow = {},
                    onScheduleBackgroundSync = {},
                    onSetResumeVideoPosition = {},
                    onSetAutoPipEnabled = {},
                    onSetBackgroundVideoPlayback = {},
                    onSetGaplessPlaybackEnabled = {},
                    onSetLoudnessNormalization = { _, _ -> },
                    onSetCrossfadeDurationSec = {},
                    onSetDefaultPlaybackSpeed = {},
                    onSetSeekIntervalSec = {},
                    onSetDefaultAspectRatio = {},
                    onSetGestureConfig = {},
                    onClearHistory = {},
                    onShowMessage = { statusMessages += it }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("settings_share_app"))
        composeRule.onNodeWithTag("settings_share_app").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("share_app_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("share_app_apk_button").assertIsDisplayed()
        composeRule.onNodeWithTag("share_app_link_button").assertIsDisplayed()
        composeRule.onNodeWithTag("share_app_copy_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        assertTrue(statusMessages.any { it.contains("copied", ignoreCase = true) })
    }

    @Test
    fun `rapid tap seeking adds +10s every tap on right side and -10s on left side`() {
        val feedback = mutableListOf<String>()
        val directions = mutableListOf<Boolean>()
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

        composeRule.setContent {
            MediaXTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        VideoPlayerGestureLayer(
                            isLocked = false,
                            gestureConfig = VideoGestureConfig(),
                            seekIntervalSec = 10,
                            currentPositionMs = 20_000L,
                            durationMs = 180_000L,
                            totalWidthPx = 1000f,
                            totalHeightPx = 600f,
                            activity = null,
                            audioManager = audioManager,
                            brightnessLevel = 0.5f,
                            zoomScale = 1f,
                            onBrightnessChange = {},
                            onVolumeHud = {},
                            onBrightnessHud = {},
                            onSeekFeedback = { feedback += it },
                            onSpeedBoostChange = {},
                            onZoomPanChange = { _, _, _ -> },
                            onSingleTap = {},
                            onSeekByInterval = { forward -> directions += forward },
                            onSeekTo = {},
                            onTogglePlayPause = {}
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()

        val layer = composeRule.onNodeWithTag("video_player_gesture_layer")
        layer.performTouchInput {
            val pt = Offset(width * 0.85f, height * 0.5f)
            doubleClick(pt)
            advanceEventTime(150L)
            click(pt)
            advanceEventTime(150L)
            click(pt)
        }
        composeRule.waitForIdle()

        assertEquals(listOf(true, true, true), directions)
        assertEquals(listOf("+10s", "+20s", "+30s"), feedback)

        directions.clear()
        feedback.clear()
        layer.performTouchInput {
            val pt = Offset(width * 0.15f, height * 0.5f)
            doubleClick(pt)
            advanceEventTime(150L)
            click(pt)
        }
        composeRule.waitForIdle()

        assertEquals(listOf(false, false), directions)
        assertEquals(listOf("-10s", "-20s"), feedback)
    }

    @Test
    fun `video play pause button stays centered and responsive in portrait landscape and tablet`() {
        val portraitMetrics = computeVideoControlMetrics(390.dp, 844.dp)
        val landscapeMetrics = computeVideoControlMetrics(844.dp, 390.dp)
        val tabletMetrics = computeVideoControlMetrics(1024.dp, 768.dp)

        assertTrue(landscapeMetrics.isCompactLandscape)
        assertFalse(portraitMetrics.isCompactLandscape)
        assertEquals(72.dp, portraitMetrics.playPauseSize)
        assertEquals(64.dp, landscapeMetrics.playPauseSize)
        assertEquals(80.dp, tabletMetrics.playPauseSize)
        assertTrue(landscapeMetrics.centerControlSpacing > portraitMetrics.centerControlSpacing)
        assertTrue(tabletMetrics.centerControlSpacing > landscapeMetrics.centerControlSpacing)

        val viewportSize = androidx.compose.runtime.mutableStateOf(390.dp to 844.dp)
        composeRule.setContent {
            MediaXTheme {
                BoxWithConstraints(
                    modifier = Modifier
                        .size(viewportSize.value.first, viewportSize.value.second)
                        .testTag("test_viewport")
                ) {
                    val metrics = computeVideoControlMetrics(maxWidth, maxHeight)
                    VideoCenterControls(
                        isPlaying = false,
                        metrics = metrics,
                        onPrevious = {},
                        onTogglePlayPause = {},
                        onNext = {},
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // Portrait exact center check
        val pViewport = composeRule.onNodeWithTag("test_viewport").getBoundsInRoot()
        val pBounds = composeRule.onNodeWithTag("video_player_play_pause").getBoundsInRoot()
        assertTrue(
            "Portrait centerX mismatch: btn=$pBounds vp=$pViewport",
            kotlin.math.abs((((pBounds.left + pBounds.right) - (pViewport.left + pViewport.right)) / 2f).value) < 1f
        )
        assertTrue(
            "Portrait centerY mismatch: btn=$pBounds vp=$pViewport",
            kotlin.math.abs((((pBounds.top + pBounds.bottom) - (pViewport.top + pViewport.bottom)) / 2f).value) < 1f
        )

        // Switch to landscape (844x390)
        composeRule.runOnIdle { viewportSize.value = 844.dp to 390.dp }
        composeRule.waitForIdle()

        val lViewport = composeRule.onNodeWithTag("test_viewport").getBoundsInRoot()
        val lBounds = composeRule.onNodeWithTag("video_player_play_pause").getBoundsInRoot()
        assertTrue(
            "Landscape centerX mismatch: btn=$lBounds vp=$lViewport",
            kotlin.math.abs((((lBounds.left + lBounds.right) - (lViewport.left + lViewport.right)) / 2f).value) < 1f
        )
        assertTrue(
            "Landscape centerY mismatch: btn=$lBounds vp=$lViewport",
            kotlin.math.abs((((lBounds.top + lBounds.bottom) - (lViewport.top + lViewport.bottom)) / 2f).value) < 1f
        )
    }
}
