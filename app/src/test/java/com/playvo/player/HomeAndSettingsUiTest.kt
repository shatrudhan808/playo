package com.playvo.player

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import com.playvo.player.domain.model.HomeFeedModel
import com.playvo.player.domain.model.LibraryPermissionState
import com.playvo.player.domain.model.MediaItemModel
import com.playvo.player.domain.model.MediaType
import com.playvo.player.domain.model.PlaylistModel
import com.playvo.player.domain.model.SortDirection
import com.playvo.player.domain.model.SortOption
import com.playvo.player.domain.model.UiState
import com.playvo.player.domain.model.UserPreferences
import com.playvo.player.domain.model.VideoAppGroupModel
import com.playvo.player.domain.model.VideoViewMode
import com.playvo.player.domain.usecase.VideoAppClassifier
import com.playvo.player.ui.screens.home.HomeFeedContent
import com.playvo.player.ui.screens.settings.SettingsContent
import com.playvo.player.ui.screens.videos.VideoFilter
import com.playvo.player.ui.screens.videos.VideosScreenContent
import com.playvo.player.ui.screens.videos.VideosUiData
import com.playvo.player.ui.theme.MediaXTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class HomeAndSettingsUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleAudio(id: String, title: String, favorite: Boolean = false) = MediaItemModel(
        id = id,
        mediaStoreId = 10L,
        uriString = "content://media/external/audio/media/$id",
        title = title,
        artist = "Artist",
        album = "Album",
        albumId = 1L,
        folderName = "Music",
        folderPath = "Music/",
        durationMs = 180_000L,
        sizeBytes = 4_000_000L,
        mimeType = "audio/mpeg",
        dateAddedSec = 100L,
        type = MediaType.AUDIO,
        isFavorite = favorite
    )

    private fun sampleVideo(
        id: String,
        title: String,
        folderName: String,
        folderPath: String,
        dateAddedSec: Long = 200L
    ) = MediaItemModel(
        id = id,
        mediaStoreId = id.hashCode().toLong(),
        uriString = "content://media/external/video/media/$id",
        title = title,
        artist = "",
        album = "",
        albumId = 0L,
        folderName = folderName,
        folderPath = folderPath,
        durationMs = 95_000L,
        sizeBytes = 12_000_000L,
        mimeType = "video/mp4",
        dateAddedSec = dateAddedSec,
        width = 1920,
        height = 1080,
        artworkUriString = "content://media/external/video/media/$id",
        type = MediaType.VIDEO
    )

    @Test
    fun `home omits recent music intelligence ecosystem and hides empty favorites and playlists`() {
        val emptyCollectionsFeed = HomeFeedModel(
            recentAudio = listOf(sampleAudio("a1", "Midnight Signal")),
            favoriteCount = 0,
            playlistCount = 0,
            historyCount = 0,
            totalAudioCount = 1,
            totalVideoCount = 0
        )

        composeRule.setContent {
            MediaXTheme {
                HomeFeedContent(
                    feed = emptyCollectionsFeed,
                    permissionState = LibraryPermissionState.GRANTED,
                    currentPlayingId = null,
                    onOpenFavorites = {},
                    onOpenPlaylists = {},
                    onOpenPlaylist = { _, _ -> },
                    onOpenHistory = {},
                    onOpenVideos = {},
                    onOpenMusic = {},
                    onPlayMedia = { _, _ -> },
                    onMediaMoreClick = {},
                    onToggleFavorite = {},
                    onRequestMediaPermission = {},
                    onPickSafFiles = {},
                    onRescan = {},
                    contentBottomPadding = 0.dp
                )
            }
        }
        composeRule.waitForIdle()

        assertEquals(0, composeRule.onAllNodesWithText("Recent Music").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithText("Midnight Signal").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithText("Intelligence & Privacy").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithText("Connectivity & Ecosystem").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithTag("home_hub_ai").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithTag("home_hub_vault").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithTag("home_hub_devices").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithTag("home_chip_favorites").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithTag("home_chip_playlists").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithTag("home_favorites_section").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithTag("home_playlists_section").fetchSemanticsNodes().size)
    }

    @Test
    fun `home displays app-wise video headings and filters videos by app`() {
        val whatsappVideo = sampleVideo(
            id = "wa_1",
            title = "Trip Clip",
            folderName = "WhatsApp Video",
            folderPath = "Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Video"
        )
        val instaVideo = sampleVideo(
            id = "ig_1",
            title = "Reel Highlight",
            folderName = "Instagram",
            folderPath = "Movies/Instagram"
        )
        val groups = VideoAppClassifier.groupVideos(listOf(whatsappVideo, instaVideo))
        assertEquals(listOf("whatsapp", "instagram"), groups.map { it.id })

        val feedWithAppVideos = HomeFeedModel(
            recentlyAdded = listOf(whatsappVideo, instaVideo),
            videoAppGroups = groups,
            totalAudioCount = 0,
            totalVideoCount = 2
        )

        composeRule.setContent {
            MediaXTheme {
                HomeFeedContent(
                    feed = feedWithAppVideos,
                    permissionState = LibraryPermissionState.GRANTED,
                    currentPlayingId = null,
                    onOpenFavorites = {},
                    onOpenPlaylists = {},
                    onOpenPlaylist = { _, _ -> },
                    onOpenHistory = {},
                    onOpenVideos = {},
                    onOpenMusic = {},
                    onPlayMedia = { _, _ -> },
                    onMediaMoreClick = {},
                    onToggleFavorite = {},
                    onRequestMediaPermission = {},
                    onPickSafFiles = {},
                    onRescan = {},
                    contentBottomPadding = 0.dp
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("home_feed_list").performScrollToNode(hasTestTag("home_videos_by_app_section"))
        composeRule.onNodeWithTag("home_videos_by_app_section").assertIsDisplayed()
        composeRule.onNodeWithTag("home_feed_list").performScrollToNode(hasTestTag("home_video_app_heading_whatsapp"))
        composeRule.onNodeWithTag("home_video_app_heading_whatsapp").assertIsDisplayed()
        composeRule.onNodeWithTag("home_feed_list").performScrollToNode(hasTestTag("home_video_app_heading_instagram"))
        composeRule.onNodeWithTag("home_video_app_heading_instagram").assertIsDisplayed()

        composeRule.onNodeWithTag("home_feed_list").performScrollToNode(hasTestTag("home_video_app_chips"))
        composeRule.onNodeWithTag("home_video_app_chip_whatsapp").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("home_feed_list").performScrollToNode(hasTestTag("home_video_app_heading_whatsapp"))
        composeRule.onNodeWithTag("home_video_app_heading_whatsapp").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithTag("home_video_app_heading_instagram").fetchSemanticsNodes().size)
    }

    @Test
    fun `home displays favorites and playlists sections when they exist`() {
        val favTrack = sampleAudio("fav1", "Starlight Pulse", favorite = true)
        val playlist = PlaylistModel(
            id = 42L,
            name = "Late Night Mix",
            description = "Evening tracks",
            itemCount = 4,
            createdAtMs = 1_000L
        )
        val populatedFeed = HomeFeedModel(
            recentAudio = emptyList(),
            favorites = listOf(favTrack),
            playlists = listOf(playlist),
            favoriteCount = 1,
            playlistCount = 1,
            historyCount = 0,
            totalAudioCount = 1,
            totalVideoCount = 0
        )

        var openedPlaylistId: Long? = null
        composeRule.setContent {
            MediaXTheme {
                HomeFeedContent(
                    feed = populatedFeed,
                    permissionState = LibraryPermissionState.GRANTED,
                    currentPlayingId = null,
                    onOpenFavorites = {},
                    onOpenPlaylists = {},
                    onOpenPlaylist = { id, _ -> openedPlaylistId = id },
                    onOpenHistory = {},
                    onOpenVideos = {},
                    onOpenMusic = {},
                    onPlayMedia = { _, _ -> },
                    onMediaMoreClick = {},
                    onToggleFavorite = {},
                    onRequestMediaPermission = {},
                    onPickSafFiles = {},
                    onRescan = {},
                    contentBottomPadding = 0.dp
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("home_chip_favorites").assertIsDisplayed()
        composeRule.onNodeWithTag("home_chip_playlists").assertIsDisplayed()
        composeRule.onNodeWithTag("home_favorites_section").assertIsDisplayed()
        composeRule.onNodeWithTag("home_feed_list").performScrollToNode(hasTestTag("home_playlists_section"))
        composeRule.onNodeWithTag("home_playlists_section").assertIsDisplayed()
        composeRule.onNodeWithTag("home_feed_list").performScrollToNode(hasTestTag("home_playlist_card_42"))
        composeRule.onNodeWithTag("home_playlist_card_42").performClick()
        assertEquals(42L, openedPlaylistId)
    }

    @Test
    fun `home shows recycle bin pill only when items exist and opens recycle bin on click`() {
        var openedRecycleBin = false
        val recycleBinCount = androidx.compose.runtime.mutableIntStateOf(0)

        composeRule.setContent {
            MediaXTheme {
                HomeFeedContent(
                    feed = HomeFeedModel(
                        historyCount = 1,
                        recycleBinCount = recycleBinCount.intValue,
                        totalAudioCount = 1
                    ),
                    permissionState = LibraryPermissionState.GRANTED,
                    currentPlayingId = null,
                    onOpenFavorites = {},
                    onOpenPlaylists = {},
                    onOpenPlaylist = { _, _ -> },
                    onOpenHistory = {},
                    onOpenRecycleBin = { openedRecycleBin = true },
                    onOpenVideos = {},
                    onOpenMusic = {},
                    onPlayMedia = { _, _ -> },
                    onMediaMoreClick = {},
                    onToggleFavorite = {},
                    onRequestMediaPermission = {},
                    onPickSafFiles = {},
                    onRescan = {},
                    contentBottomPadding = 0.dp
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("home_chip_history").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithTag("home_chip_recycle_bin").fetchSemanticsNodes().size)

        composeRule.runOnIdle { recycleBinCount.intValue = 3 }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("home_chip_recycle_bin").assertIsDisplayed().performClick()
        assertTrue(openedRecycleBin)
    }

    @Test
    fun `settings omits intelligence and privacy rows and confirms before clearing history`() {
        var cleared = false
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
                    onClearHistory = { cleared = true }
                )
            }
        }
        composeRule.waitForIdle()

        assertEquals(0, composeRule.onAllNodesWithTag("settings_open_vault").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithTag("settings_open_ai").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithTag("settings_open_storage").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithTag("settings_open_duplicates").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithText("Private Vault").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithText("AI Media Assistant").fetchSemanticsNodes().size)

        composeRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("settings_open_theme"))
        composeRule.onNodeWithTag("settings_open_theme").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("settings_clear_history"))
        composeRule.onNodeWithTag("settings_clear_history").performClick()
        composeRule.waitForIdle()
        assertFalse(cleared)
        composeRule.onNodeWithText("Clear playback history?").assertIsDisplayed()
        composeRule.onNodeWithText("Clear").performClick()
        assertTrue(cleared)
    }

    @Test
    fun `videos screen top section displays filter chips play all and sort menu without overlap`() {
        val v1 = sampleVideo("v1", "Clip One", "Camera", "DCIM/Camera")
        val v2 = sampleVideo("v2", "Clip Two", "Movies", "Movies/")
        var playedQueueSize = 0

        composeRule.setContent {
            MediaXTheme {
                VideosScreenContent(
                    uiState = UiState.Success(
                        VideosUiData(
                            videos = listOf(v1, v2),
                            filter = VideoFilter.ALL,
                            sortOption = SortOption.DATE_ADDED,
                            sortDirection = SortDirection.DESCENDING
                        )
                    ),
                    permissionState = LibraryPermissionState.GRANTED,
                    contentBottomPadding = 0.dp,
                    onSearchClick = {},
                    onPlayVideo = { _, queue -> playedQueueSize = queue.size },
                    onMediaMoreClick = {},
                    onRequestMediaPermission = {},
                    onPickVideoViaPicker = {},
                    onSelectFilter = {},
                    onSetSort = { _, _ -> },
                    onRefreshAndScan = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("mediax_top_bar").assertIsDisplayed()
        composeRule.onNodeWithTag("videos_filter_row").assertIsDisplayed()
        composeRule.onNodeWithTag("filter_chip_all_videos").assertIsDisplayed()
        composeRule.onNodeWithTag("filter_chip_recent").assertIsDisplayed()
        composeRule.onNodeWithTag("filter_chip_hd_&_4k").assertIsDisplayed()
        composeRule.onNodeWithTag("videos_toolbar_row").assertIsDisplayed()
        composeRule.onNodeWithTag("videos_play_all_button").assertIsDisplayed()
        composeRule.onNodeWithTag("sort_menu_trigger").assertIsDisplayed()

        composeRule.onNodeWithTag("videos_play_all_button").performClick()
        assertEquals(2, playedQueueSize)
    }

    @Test
    fun `videos screen switches between grid and list display modes from top toggle`() {
        val v1 = sampleVideo("v1", "Grid List Alpha", "Camera", "DCIM/Camera")
        val v2 = sampleVideo("v2", "Grid List Beta", "Movies", "Movies/")
        var selectedMode = VideoViewMode.GRID

        composeRule.setContent {
            val modeState = androidx.compose.runtime.remember {
                androidx.compose.runtime.mutableStateOf(VideoViewMode.GRID)
            }
            MediaXTheme {
                VideosScreenContent(
                    uiState = UiState.Success(
                        VideosUiData(
                            videos = listOf(v1, v2),
                            filter = VideoFilter.ALL,
                            sortOption = SortOption.DATE_ADDED,
                            sortDirection = SortDirection.DESCENDING,
                            viewMode = modeState.value
                        )
                    ),
                    permissionState = LibraryPermissionState.GRANTED,
                    contentBottomPadding = 0.dp,
                    onSearchClick = {},
                    onPlayVideo = { _, _ -> },
                    onMediaMoreClick = {},
                    onRequestMediaPermission = {},
                    onPickVideoViaPicker = {},
                    onSelectFilter = {},
                    onSetSort = { _, _ -> },
                    onRefreshAndScan = {},
                    onSetViewMode = { mode ->
                        selectedMode = mode
                        modeState.value = mode
                    }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("videos_view_mode_toggle").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithTag("videos_view_grid_button").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithTag("videos_view_list_button").fetchSemanticsNodes().size)
        val hdBounds = composeRule.onNodeWithTag("filter_chip_hd_&_4k").getBoundsInRoot()
        val toggleBounds = composeRule.onNodeWithTag("videos_view_mode_toggle").getBoundsInRoot()
        assertTrue(toggleBounds.left >= hdBounds.right)
        assertTrue(kotlin.math.abs((toggleBounds.top - hdBounds.top).value) < 20f)
        composeRule.onNodeWithTag("videos_grid").assertIsDisplayed()
        composeRule.onNodeWithTag("media_card_v1").assertIsDisplayed()

        composeRule.onNodeWithTag("videos_view_mode_toggle").performClick()
        composeRule.waitForIdle()

        assertEquals(VideoViewMode.LIST, selectedMode)
        composeRule.onNodeWithTag("videos_list").assertIsDisplayed()
        composeRule.onNodeWithTag("video_list_item_v1").assertIsDisplayed()
        composeRule.onNodeWithTag("video_list_more_v1").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithTag("videos_grid").fetchSemanticsNodes().size)

        composeRule.onNodeWithTag("videos_view_mode_toggle").performClick()
        composeRule.waitForIdle()

        assertEquals(VideoViewMode.GRID, selectedMode)
        composeRule.onNodeWithTag("videos_grid").assertIsDisplayed()
    }
}
