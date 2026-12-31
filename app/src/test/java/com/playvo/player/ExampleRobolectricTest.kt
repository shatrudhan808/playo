package com.playvo.player

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.playvo.player.data.local.MediaXDatabase
import com.playvo.player.data.local.PreferencesDataStore
import com.playvo.player.data.local.entity.HistoryEntity
import com.playvo.player.data.local.entity.MediaEntity
import com.playvo.player.data.local.entity.PlaylistEntity
import com.playvo.player.data.local.entity.PlaylistMediaCrossRef
import com.playvo.player.domain.model.MediaItemModel
import com.playvo.player.domain.model.MediaType
import com.playvo.player.domain.model.PlaybackState
import com.playvo.player.domain.model.SortDirection
import com.playvo.player.domain.model.SortOption
import com.playvo.player.ui.components.EmptyState
import com.playvo.player.ui.components.MediaXBottomBar
import com.playvo.player.ui.components.MiniPlayer
import com.playvo.player.ui.components.PermissionState
import com.playvo.player.ui.components.PrimaryNavItem
import com.playvo.player.ui.components.SearchBar
import com.playvo.player.ui.screens.player.classifyDeviceOrientationIsLandscape
import com.playvo.player.ui.screens.splash.MediaXSplashScreen
import com.playvo.player.ui.theme.MediaXColors
import com.playvo.player.ui.theme.MediaXTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var database: MediaXDatabase

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, MediaXDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `read Playvo app name from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Playo", appName)
    }

    @Test
    fun `verify obsidian acid lime design tokens`() {
        assertEquals(0xFF0B0C0EL, MediaXColors.Background.value.toLong() ushr 32)
        assertEquals(0xFF14161AL, MediaXColors.Surface.value.toLong() ushr 32)
        assertEquals(0xFF1C1F26L, MediaXColors.SurfaceVariant.value.toLong() ushr 32)
        assertEquals(0xFF252A34L, MediaXColors.ElevatedSurface.value.toLong() ushr 32)
        assertEquals(0xFFB8FF4AL, MediaXColors.PrimaryAccent.value.toLong() ushr 32)
        assertEquals(0xFF38BDF8L, MediaXColors.SecondaryAccent.value.toLong() ushr 32)
        assertEquals(0xFF9B6DFFL, MediaXColors.PrimaryPurple.value.toLong() ushr 32)
        assertEquals(0xFFC5A9FFL, MediaXColors.Lavender.value.toLong() ushr 32)
    }

    @Test
    fun `room media playlists favorites history and search persistence`() = runBlocking {
        val mediaDao = database.mediaDao()
        val playlistDao = database.playlistDao()
        val historyDao = database.historyDao()

        val song = MediaEntity(
            id = "audio_1",
            mediaStoreId = 1L,
            uriString = "content://media/external/audio/media/1",
            title = "Midnight Echoes",
            artist = "Nova Synth",
            album = "Neon Horizon",
            albumId = 10L,
            folderName = "Music",
            folderPath = "Music/",
            durationMs = 215_000L,
            sizeBytes = 6_500_000L,
            mimeType = "audio/mpeg",
            dateAddedSec = 1_700_000_000L,
            width = 0,
            height = 0,
            bitrate = 320_000,
            artworkUriString = null,
            type = MediaType.AUDIO.name
        )
        val video = MediaEntity(
            id = "video_2",
            mediaStoreId = 2L,
            uriString = "content://media/external/video/media/2",
            title = "Tokyo Night Drive",
            artist = "",
            album = "",
            albumId = 0L,
            folderName = "Movies",
            folderPath = "Movies/",
            durationMs = 420_000L,
            sizeBytes = 128_000_000L,
            mimeType = "video/mp4",
            dateAddedSec = 1_700_000_100L,
            width = 1920,
            height = 1080,
            bitrate = 8_000_000,
            artworkUriString = null,
            type = MediaType.VIDEO.name
        )
        mediaDao.upsertAll(listOf(song, video))
        mediaDao.setFavorite("audio_1", true)

        val favorites = mediaDao.observeFavorites().first()
        assertEquals(1, favorites.size)
        assertEquals("Midnight Echoes", favorites.first().title)

        val searchByArtist = mediaDao.searchMedia("Nova").first()
        assertEquals(1, searchByArtist.size)
        assertEquals("audio_1", searchByArtist.first().id)

        val searchByFolder = mediaDao.searchMedia("Movies").first()
        assertEquals(1, searchByFolder.size)
        assertEquals("video_2", searchByFolder.first().id)

        val playlistId = playlistDao.createPlaylist(PlaylistEntity(name = "Late Night"))
        playlistDao.addMediaToPlaylist(PlaylistMediaCrossRef(playlistId, "audio_1"))
        val playlistItems = playlistDao.observeMediaForPlaylist(playlistId).first()
        assertEquals(1, playlistItems.size)

        historyDao.insertHistory(HistoryEntity(mediaId = "audio_1", positionMs = 45_000L))
        val history = historyDao.observeRecentHistory().first()
        assertEquals(1, history.size)
        assertEquals(45_000L, history.first().positionMs)
    }

    @Test
    fun `datastore persists onboarding and sort preferences`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefsStore = PreferencesDataStore(context)

        prefsStore.setOnboardingCompleted(true)
        prefsStore.setDefaultPlaybackSpeed(1.25f)
        prefsStore.setSort(SortOption.TITLE, SortDirection.ASCENDING)

        val saved = prefsStore.preferencesFlow.first()
        assertTrue(saved.onboardingCompleted)
        assertEquals(1.25f, saved.defaultPlaybackSpeed, 0.001f)
        assertEquals(SortOption.TITLE, saved.sortOption)
        assertEquals(SortDirection.ASCENDING, saved.sortDirection)
    }

    @Test
    fun `splash screen renders Playvo branding`() {
        composeRule.setContent {
            MediaXTheme {
                MediaXSplashScreen()
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("splash_screen").assertIsDisplayed()
        composeRule.onNodeWithText("Playo").assertIsDisplayed()
        composeRule.onNodeWithText("Your Music & Video Studio").assertIsDisplayed()
    }

    @Test
    fun `bottom bar and mini player render in MediaXTheme`() {
        val activeSong = MediaItemModel(
            id = "audio_99",
            mediaStoreId = 99L,
            uriString = "content://media/external/audio/media/99",
            title = "Violet Pulse",
            artist = "Synthwave",
            album = "Afterglow",
            albumId = 2L,
            folderName = "Music",
            folderPath = "Music/",
            durationMs = 180_000L,
            sizeBytes = 5_000_000L,
            mimeType = "audio/mpeg",
            dateAddedSec = 100L,
            type = MediaType.AUDIO
        )

        var nextClicked = false
        var dismissed = false
        composeRule.setContent {
            MediaXTheme {
                androidx.compose.foundation.layout.Column {
                    MiniPlayer(
                        playbackState = PlaybackState(
                            currentItem = activeSong,
                            isPlaying = true,
                            positionMs = 60_000L,
                            durationMs = 180_000L
                        ),
                        onOpenPlayer = {},
                        onTogglePlayPause = {},
                        onSkipNext = { nextClicked = true },
                        onDismiss = { dismissed = true }
                    )
                    MediaXBottomBar(
                        selectedItem = PrimaryNavItem.HOME,
                        onItemSelected = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("mini_player").assertIsDisplayed()
        composeRule.onNodeWithTag("mini_player_play_pause").assertIsDisplayed()
        composeRule.onNodeWithTag("mini_player_next").assertIsDisplayed()
        composeRule.onNodeWithTag("mini_player_next").performClick()
        assertTrue(nextClicked)
        composeRule.onNodeWithText("Violet Pulse").assertIsDisplayed()
        composeRule.onNodeWithTag("mediax_bottom_bar").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_home").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_videos").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_music").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_folders").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_settings").assertIsDisplayed()

        composeRule.onNodeWithTag("mini_player").performTouchInput { swipeLeft() }
        composeRule.mainClock.advanceTimeBy(300)
        composeRule.waitForIdle()
        assertTrue(dismissed)
    }

    @Test
    fun `video orientation detector classifies portrait landscape and hysteresis deadzone`() {
        assertEquals(false, classifyDeviceOrientationIsLandscape(0))
        assertEquals(false, classifyDeviceOrientationIsLandscape(350))
        assertEquals(false, classifyDeviceOrientationIsLandscape(180))
        assertEquals(true, classifyDeviceOrientationIsLandscape(90))
        assertEquals(true, classifyDeviceOrientationIsLandscape(270))
        assertNull(classifyDeviceOrientationIsLandscape(45))
        assertNull(classifyDeviceOrientationIsLandscape(-1))
    }

    @Test
    fun `search bar and empty state render and respond to clicks`() {
        var cleared = false
        var primaryClicked = false
        composeRule.setContent {
            MediaXTheme {
                androidx.compose.foundation.layout.Column {
                    SearchBar(
                        query = "synth",
                        onQueryChange = { if (it.isEmpty()) cleared = true }
                    )
                    EmptyState(
                        title = "No Media Found Yet",
                        message = "Scan your device or open files directly.",
                        primaryActionLabel = "Scan Library",
                        onPrimaryAction = { primaryClicked = true }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("mediax_search_bar").assertIsDisplayed()
        composeRule.onNodeWithTag("search_clear_button").performClick()
        composeRule.onNodeWithTag("empty_state_primary_button").performClick()
        assertTrue(cleared)
        assertTrue(primaryClicked)
    }

    @Test
    fun `permission state renders actions`() {
        var grantClicked = false
        composeRule.setContent {
            MediaXTheme {
                PermissionState(
                    title = "Media Access Needed",
                    message = "Grant permission or open files directly.",
                    onGrantClick = { grantClicked = true },
                    onPickFilesClick = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("permission_grant_button").assertIsDisplayed()
        composeRule.onNodeWithTag("permission_pick_files_button").assertIsDisplayed()
        composeRule.onNodeWithTag("permission_grant_button").performClick()
        assertTrue(grantClicked)
    }
}
