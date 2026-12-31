package com.playvo.player

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.media3.common.MimeTypes
import com.playvo.player.domain.model.AudioEffectsState
import com.playvo.player.domain.model.EqualizerBandModel
import com.playvo.player.domain.model.EqualizerPresetModel
import com.playvo.player.domain.model.LyricLine
import com.playvo.player.domain.model.LyricsModel
import com.playvo.player.domain.model.MediaItemModel
import com.playvo.player.domain.model.MediaTrackInfo
import com.playvo.player.domain.model.MediaType
import com.playvo.player.domain.model.PlaybackBookmarkModel
import com.playvo.player.domain.model.PlaybackProfileModel
import com.playvo.player.domain.model.SleepTimerState
import com.playvo.player.domain.model.SubtitleColorPreset
import com.playvo.player.domain.model.SubtitleStyleConfig
import com.playvo.player.domain.model.VideoAspectRatio
import com.playvo.player.ui.screens.dsp.EqualizerContent
import com.playvo.player.ui.screens.lyrics.LyricsContent
import com.playvo.player.ui.screens.music.MultiSelectActionBar
import com.playvo.player.ui.screens.player.PlaybackQueueSheet
import com.playvo.player.ui.screens.player.SleepTimerSheet
import com.playvo.player.ui.screens.player.SubtitleSelectionSheet
import com.playvo.player.ui.screens.profiles.PlaybackProfilesContent
import com.playvo.player.ui.screens.timeline.SmartTimelineSheetContent
import com.playvo.player.ui.theme.MediaXTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
class Phase3UiRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val track1 = MediaItemModel(
        id = "a1",
        mediaStoreId = 1L,
        uriString = "content://media/1",
        title = "Midnight Purple",
        artist = "MediaX Synth",
        album = "Phase Three",
        albumId = 1L,
        folderName = "Music",
        folderPath = "/Music",
        durationMs = 200_000L,
        sizeBytes = 5_000_000L,
        mimeType = "audio/mpeg",
        dateAddedSec = 1000L,
        type = MediaType.AUDIO,
        genre = "Synthwave"
    )

    private val track2 = track1.copy(
        id = "a2",
        mediaStoreId = 2L,
        title = "Neon Velocity"
    )

    @Test
    fun `equalizer content renders DSP controls presets and triggers reset`() {
        var resetClicked = false
        var selectedBuiltIn = -1
        var selectedCustomId = -1L

        composeRule.setContent {
            MediaXTheme {
                EqualizerContent(
                    effects = AudioEffectsState(
                        isSupported = true,
                        enabled = true,
                        bands = listOf(
                            EqualizerBandModel(0, 60, -1500, 1500, 300),
                            EqualizerBandModel(1, 230, -1500, 1500, 100),
                            EqualizerBandModel(2, 910, -1500, 1500, 0)
                        ),
                        builtInPresets = listOf("Normal", "Classical", "Rock"),
                        activePresetName = "Normal",
                        bassBoostSupported = true,
                        bassBoostStrength = 400,
                        virtualizerSupported = true,
                        virtualizerStrength = 250,
                        loudnessSupported = true,
                        loudnessEnabled = true,
                        loudnessTargetGainMb = 600,
                        statusDetail = "Active on audio session #7 (3 bands)"
                    ),
                    savedPresets = listOf(
                        EqualizerPresetModel(id = 99L, name = "Custom Purple", bandLevelsMb = listOf(400, 200, 100), isBuiltIn = false)
                    ),
                    onToggleEnabled = {},
                    onBandLevelChange = { _, _ -> },
                    onSelectBuiltInPreset = { selectedBuiltIn = it },
                    onApplySavedPreset = { selectedCustomId = it.id },
                    onSaveCustomPreset = {},
                    onDeleteCustomPreset = {},
                    onBassBoostChange = {},
                    onVirtualizerChange = {},
                    onLoudnessChange = { _, _ -> },
                    onResetDefaults = { resetClicked = true }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("equalizer_content").assertIsDisplayed()
        composeRule.onNodeWithTag("equalizer_master_switch").assertIsDisplayed()
        composeRule.onNodeWithText("Rock").performClick()
        composeRule.onNodeWithText("Custom Purple").performClick()
        composeRule.onNodeWithTag("eq_reset_defaults_button").performClick()

        assertEquals(2, selectedBuiltIn)
        assertEquals(99L, selectedCustomId)
        assertTrue(resetClicked)
    }

    @Test
    fun `lyrics content highlights synced line and seeks on tap`() {
        var seekTimestamp = -1L
        val model = LyricsModel(
            mediaId = "a1",
            rawText = "[00:05.00] First line\n[00:15.00] Second line",
            lines = listOf(
                LyricLine(5_000L, "First line"),
                LyricLine(15_000L, "Second line")
            ),
            isSynced = true,
            sourceLabel = "Local .lrc"
        )

        composeRule.setContent {
            MediaXTheme {
                LyricsContent(
                    lyrics = model,
                    positionMs = 6_500L,
                    onSeekToTimestamp = { seekTimestamp = it },
                    onPickFile = {},
                    onSaveManualLyrics = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("lyrics_content").assertIsDisplayed()
        composeRule.onNodeWithText("Second line").performClick()
        assertEquals(15_000L, seekTimestamp)
    }

    @Test
    fun `smart timeline bookmarks sheet lists bookmarks jumps and deletes`() {
        var jumpedTs = -1L
        var deletedId = -1L
        val bookmarks = listOf(
            PlaybackBookmarkModel(id = 10L, mediaId = "a1", timestampMs = 30_000L, title = "Intro Solo", notes = "Clean guitar"),
            PlaybackBookmarkModel(id = 11L, mediaId = "a1", timestampMs = 95_000L, title = "Climax", notes = "")
        )

        composeRule.setContent {
            MediaXTheme {
                SmartTimelineSheetContent(
                    currentPositionMs = 45_000L,
                    bookmarks = bookmarks,
                    onAddBookmark = { _, _ -> },
                    onUpdateBookmark = {},
                    onDeleteBookmark = { deletedId = it },
                    onJumpToBookmark = { jumpedTs = it }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("smart_timeline_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("bookmark_item_11").performClick()
        composeRule.onNodeWithTag("bookmark_delete_10").performClick()

        assertEquals(95_000L, jumpedTs)
        assertEquals(10L, deletedId)
    }

    @Test
    fun `playback profiles content shows active badge applies and deletes custom profile`() {
        var appliedId = -1L
        var deletedId = -1L
        val profiles = listOf(
            PlaybackProfileModel(id = 1L, name = "Movie Mode", playbackSpeed = 1.0f, isBuiltIn = true),
            PlaybackProfileModel(id = 2L, name = "Custom Study", playbackSpeed = 1.75f, aspectRatio = VideoAspectRatio.ZOOM, isBuiltIn = false)
        )

        composeRule.setContent {
            MediaXTheme {
                PlaybackProfilesContent(
                    profiles = profiles,
                    activeProfileId = 1L,
                    onApplyProfile = { appliedId = it.id },
                    onDeleteCustomProfile = { deletedId = it }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("playback_profiles_list").assertIsDisplayed()
        composeRule.onNodeWithText("Active").assertIsDisplayed()
        composeRule.onNodeWithTag("profile_card_2").performClick()
        composeRule.onNodeWithTag("profile_delete_2").performClick()

        assertEquals(2L, appliedId)
        assertEquals(2L, deletedId)
    }

    @Test
    fun `sleep timer sheet sets preset duration and cancels active countdown`() {
        var timerDuration = -1L
        var timerLabel = ""
        var cancelled = false

        composeRule.setContent {
            MediaXTheme {
                SleepTimerSheet(
                    sleepTimer = SleepTimerState(isActive = true, remainingMs = 180_000L, modeLabel = "15 min"),
                    remainingTrackMs = 90_000L,
                    onDismiss = {},
                    onSetTimer = { d, l ->
                        timerDuration = d
                        timerLabel = l
                    },
                    onCancelTimer = { cancelled = true }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("sleep_timer_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("sleep_timer_countdown_text").assertIsDisplayed()
        composeRule.onNodeWithText("30 min").performClick()
        assertEquals(1_800_000L, timerDuration)
        assertEquals("30 min", timerLabel)

        composeRule.onNodeWithTag("sleep_timer_cancel_button").performClick()
        assertTrue(cancelled)
    }

    @Test
    fun `subtitle selection sheet updates text color preset and displays vertical offset slider`() {
        var latestStyle = SubtitleStyleConfig()

        composeRule.setContent {
            MediaXTheme {
                SubtitleSelectionSheet(
                    subtitleTracks = listOf(
                        MediaTrackInfo(0, 0, "s0", "English • SRT", "en", MimeTypes.APPLICATION_SUBRIP, true)
                    ),
                    externalSubtitleLabel = null,
                    subtitleStyle = latestStyle,
                    onDismiss = {},
                    onSelectTrack = { _, _ -> },
                    onPickExternalSubtitle = {},
                    onClearExternalSubtitle = {},
                    onUpdateStyle = { latestStyle = it }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("subtitle_position_slider").assertIsDisplayed()
        composeRule.onNodeWithText("Yellow").performClick()
        assertEquals(SubtitleColorPreset.YELLOW, latestStyle.textColor)
    }

    @Test
    fun `playback queue sheet clear button opens confirmation dialog and confirms`() {
        var cleared = false

        composeRule.setContent {
            MediaXTheme {
                PlaybackQueueSheet(
                    queue = listOf(track1, track2),
                    currentIndex = 0,
                    onDismiss = {},
                    onPlayAt = {},
                    onMoveItem = { _, _ -> },
                    onRemoveItem = {},
                    onSaveAsPlaylist = {},
                    onClearQueue = { cleared = true }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("queue_clear_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("queue_clear_confirm_button").performClick()

        assertTrue(cleared)
    }

    @Test
    fun `multi select action bar triggers all batch callbacks`() {
        var selectedAll = false
        var played = false
        var queued = false
        var addedPlaylist = false
        var favorited = false
        var cleared = false

        composeRule.setContent {
            MediaXTheme {
                MultiSelectActionBar(
                    selectedCount = 3,
                    onSelectAll = { selectedAll = true },
                    onPlaySelected = { played = true },
                    onQueueSelected = { queued = true },
                    onAddSelectedToPlaylist = { addedPlaylist = true },
                    onFavoriteSelected = { favorited = true },
                    onClearSelection = { cleared = true }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("3 selected").assertIsDisplayed()
        composeRule.onNodeWithTag("multi_select_all").performClick()
        composeRule.onNodeWithTag("multi_select_play").performClick()
        composeRule.onNodeWithTag("multi_select_queue").performClick()
        composeRule.onNodeWithTag("multi_select_playlist").performClick()
        composeRule.onNodeWithTag("multi_select_favorite").performClick()
        composeRule.onNodeWithTag("multi_select_clear").performClick()

        assertTrue(selectedAll)
        assertTrue(played)
        assertTrue(queued)
        assertTrue(addedPlaylist)
        assertTrue(favorited)
        assertTrue(cleared)
    }
}
