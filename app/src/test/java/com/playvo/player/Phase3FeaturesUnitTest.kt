package com.playvo.player

import android.content.Context
import androidx.media3.common.C
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.playvo.player.data.local.MediaXDatabase
import com.playvo.player.data.local.PreferencesDataStore
import com.playvo.player.data.local.entity.MediaEntity
import com.playvo.player.data.mediastore.MediaStoreScanner
import com.playvo.player.data.repository.BookmarkRepositoryImpl
import com.playvo.player.data.repository.EqualizerRepositoryImpl
import com.playvo.player.data.repository.MediaLibraryRepositoryImpl
import com.playvo.player.data.repository.MusicStatsRepositoryImpl
import com.playvo.player.data.repository.PlaybackProfileRepositoryImpl
import com.playvo.player.data.repository.PlaylistRepositoryImpl
import com.playvo.player.domain.model.MediaType
import com.playvo.player.domain.model.PlaybackProfileModel
import com.playvo.player.domain.model.SmartPlaylistType
import com.playvo.player.domain.model.SortDirection
import com.playvo.player.domain.model.SortOption
import com.playvo.player.domain.model.SubtitleColorPreset
import com.playvo.player.domain.model.SubtitleEdgeStyle
import com.playvo.player.domain.model.VideoAspectRatio
import com.playvo.player.domain.model.VideoGestureConfig
import com.playvo.player.player.AudioEffectsController
import com.playvo.player.util.LrcAndSubtitleParser
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase3FeaturesUnitTest {

    private lateinit var context: Context
    private lateinit var database: MediaXDatabase
    private lateinit var prefsStore: PreferencesDataStore
    private lateinit var mediaRepo: MediaLibraryRepositoryImpl
    private lateinit var playlistRepo: PlaylistRepositoryImpl

    private fun makeAudio(
        id: String,
        title: String,
        artist: String,
        album: String,
        genre: String,
        durationMs: Long,
        sizeBytes: Long,
        dateAddedSec: Long,
        playCount: Int,
        lastPlayedAtMs: Long,
        isFavorite: Boolean
    ) = MediaEntity(
        id = id,
        mediaStoreId = id.hashCode().toLong(),
        uriString = "content://media/audio/$id",
        title = title,
        artist = artist,
        album = album,
        albumId = album.hashCode().toLong(),
        folderName = "Music",
        folderPath = "/Music",
        durationMs = durationMs,
        sizeBytes = sizeBytes,
        mimeType = "audio/mpeg",
        dateAddedSec = dateAddedSec,
        width = 0,
        height = 0,
        bitrate = 320_000,
        artworkUriString = null,
        type = MediaType.AUDIO.name,
        isFavorite = isFavorite,
        playCount = playCount,
        genre = genre,
        lastPlayedAtMs = lastPlayedAtMs
    )

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, MediaXDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        prefsStore = PreferencesDataStore(context)
        mediaRepo = MediaLibraryRepositoryImpl(
            context = context,
            mediaDao = database.mediaDao(),
            scanner = MediaStoreScanner(context),
            preferencesDataStore = prefsStore
        )
        playlistRepo = PlaylistRepositoryImpl(database.playlistDao())
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `lrc parser handles synced multi-timestamp and plain lyrics plus active line lookup`() {
        val rawLrc = """
            [ar:Synth Artist]
            [ti:Neon Echo]
            [00:15.50][00:45.00] Chorus drop
            [00:05.20] Opening verse
        """.trimIndent()

        val parsed = LrcAndSubtitleParser.parseLyrics("a1", rawLrc, "Local .lrc")
        assertTrue(parsed.isSynced)
        assertEquals(3, parsed.lines.size)
        assertEquals(listOf(5_200L, 15_500L, 45_000L), parsed.lines.map { it.timestampMs })
        assertEquals(-1, LrcAndSubtitleParser.findActiveLineIndex(parsed.lines, 1_000L))
        assertEquals(0, LrcAndSubtitleParser.findActiveLineIndex(parsed.lines, 5_200L))
        assertEquals(1, LrcAndSubtitleParser.findActiveLineIndex(parsed.lines, 22_000L))
        assertEquals(2, LrcAndSubtitleParser.findActiveLineIndex(parsed.lines, 50_000L))

        val plain = LrcAndSubtitleParser.parseLyrics("a2", "Line one\nLine two", "Plain")
        assertFalse(plain.isSynced)
        assertEquals(2, plain.lines.size)
        assertNull(plain.lines.first().timestampMs)
    }

    @Test
    fun `srt validator shifts timestamps and clamps negative shifts to zero`() {
        val srt = """
            1
            00:00:01,500 --> 00:00:04,000
            Hello MediaX
        """.trimIndent()

        val shiftedForward = LrcAndSubtitleParser.validateAndShiftSrt(srt, 2_250L).getOrThrow()
        assertTrue(shiftedForward.contains("00:00:03,750 --> 00:00:06,250"))

        val shiftedBack = LrcAndSubtitleParser.validateAndShiftSrt(srt, -3_000L).getOrThrow()
        assertTrue(shiftedBack.contains("00:00:00,000 --> 00:00:01,000"))

        val invalid = LrcAndSubtitleParser.validateAndShiftSrt("not a subtitle file", 500L)
        assertTrue(invalid.isFailure)
    }

    @Test
    fun `library repository computes genres smart playlists 6-way sorting and batch favorites`() = runBlocking {
        val tracks = listOf(
            makeAudio("1", "Alpha", "Zed", "BetaAlbum", "Synthwave", 300_000L, 9_000_000L, 100L, 8, 50_000L, true),
            makeAudio("2", "Charlie", "Aaron", "AlphaAlbum", "Synthwave", 150_000L, 4_000_000L, 300L, 0, 0L, false),
            makeAudio("3", "Bravo", "Mid", "GammaAlbum", "", 220_000L, 6_000_000L, 200L, 3, 25_000L, false)
        )
        database.mediaDao().upsertAll(tracks)

        // Genre grouping + uncategorized fallback
        val genres = mediaRepo.observeGenres().first()
        assertEquals(listOf("Synthwave", "Uncategorized"), genres.map { it.name })
        assertEquals(2, genres.first { it.name == "Synthwave" }.trackCount)
        assertEquals(listOf("Alpha", "Charlie"), mediaRepo.observeGenreTracks("Synthwave").first().map { it.title })

        // All 6 sort options
        assertEquals(listOf("Alpha", "Bravo", "Charlie"), mediaRepo.observeAudio(SortOption.TITLE, SortDirection.ASCENDING).first().map { it.title })
        assertEquals(listOf("Aaron", "Mid", "Zed"), mediaRepo.observeAudio(SortOption.ARTIST, SortDirection.ASCENDING).first().map { it.artist })
        assertEquals(listOf("AlphaAlbum", "BetaAlbum", "GammaAlbum"), mediaRepo.observeAudio(SortOption.ALBUM, SortDirection.ASCENDING).first().map { it.album })
        assertEquals(listOf("2", "3", "1"), mediaRepo.observeAudio(SortOption.DATE_ADDED, SortDirection.DESCENDING).first().map { it.id })
        assertEquals(listOf("2", "3", "1"), mediaRepo.observeAudio(SortOption.DURATION, SortDirection.ASCENDING).first().map { it.id })
        assertEquals(listOf("1", "3", "2"), mediaRepo.observeAudio(SortOption.SIZE, SortDirection.DESCENDING).first().map { it.id })

        // Smart playlists
        assertEquals(listOf("2", "3", "1"), mediaRepo.observeSmartPlaylist(SmartPlaylistType.RECENTLY_ADDED).first().map { it.id })
        assertEquals(listOf("1", "3"), mediaRepo.observeSmartPlaylist(SmartPlaylistType.MOST_PLAYED).first().map { it.id })
        assertEquals(listOf("1", "3"), mediaRepo.observeSmartPlaylist(SmartPlaylistType.RECENTLY_PLAYED).first().map { it.id })
        assertEquals(listOf("1"), mediaRepo.observeSmartPlaylist(SmartPlaylistType.FAVORITES).first().map { it.id })
        assertEquals(listOf("2"), mediaRepo.observeSmartPlaylist(SmartPlaylistType.NEVER_PLAYED).first().map { it.id })
        assertTrue(mediaRepo.observeSmartPlaylist(SmartPlaylistType.FREQUENT_ARTISTS).first().isNotEmpty())

        // Batch favorites
        mediaRepo.setFavoritesBatch(listOf("2", "3"), true)
        assertEquals(3, mediaRepo.observeSmartPlaylist(SmartPlaylistType.FAVORITES).first().size)
    }

    @Test
    fun `playlist rename and track reorder persist order and total duration`() = runBlocking {
        database.mediaDao().upsertAll(
            listOf(
                makeAudio("t1", "Track 1", "A", "Alb", "Pop", 120_000L, 1_000L, 10L, 0, 0L, false),
                makeAudio("t2", "Track 2", "A", "Alb", "Pop", 180_000L, 1_000L, 20L, 0, 0L, false)
            )
        )
        val playlistId = playlistRepo.createPlaylist("Initial Name")
        playlistRepo.addMediaListToPlaylist(playlistId, listOf("t1", "t2"))

        playlistRepo.renamePlaylist(playlistId, "Final Mix")
        playlistRepo.reorderPlaylistTrack(playlistId, 0, 1)

        val playlists = playlistRepo.observePlaylists().first()
        assertEquals("Final Mix", playlists.first().name)
        assertEquals(300_000L, playlists.first().totalDurationMs)
        assertEquals(listOf("t2", "t1"), playlistRepo.observePlaylistMedia(playlistId).first().map { it.id })
    }

    @Test
    fun `bookmarks profiles equalizer presets and music stats repositories work end to end`() = runBlocking {
        database.mediaDao().upsert(makeAudio("m1", "Song", "Art", "Alb", "Rock", 200_000L, 1_000L, 10L, 0, 0L, false))

        // Bookmarks
        val bookmarkRepo = BookmarkRepositoryImpl(database.playbackBookmarkDao())
        val bmId = bookmarkRepo.addBookmark("m1", 32_000L, "Guitar Solo", "Great tone")
        val savedBm = bookmarkRepo.observeBookmarksForMedia("m1").first().single()
        assertEquals("Guitar Solo", savedBm.title)
        bookmarkRepo.updateBookmark(savedBm.copy(title = "Extended Solo"))
        assertEquals("Extended Solo", bookmarkRepo.observeBookmarksForMedia("m1").first().single().title)
        bookmarkRepo.deleteBookmark(bmId)
        assertTrue(bookmarkRepo.observeBookmarksForMedia("m1").first().isEmpty())

        // Profiles built-in seeding + custom CRUD
        val profileRepo = PlaybackProfileRepositoryImpl(database.playbackProfileDao())
        profileRepo.ensureBuiltInProfiles()
        val builtIns = profileRepo.observeProfiles().first()
        assertEquals(5, builtIns.size)
        val customId = profileRepo.saveProfile(
            PlaybackProfileModel(name = "Podcast 1.75x", playbackSpeed = 1.75f, aspectRatio = VideoAspectRatio.CROP, isBuiltIn = false)
        )
        assertNotNull(profileRepo.getProfileById(customId))
        profileRepo.deleteCustomProfile(customId)
        assertEquals(5, profileRepo.observeProfiles().first().size)

        // Equalizer presets built-in seeding + custom CRUD
        val eqRepo = EqualizerRepositoryImpl(database.equalizerPresetDao())
        eqRepo.ensureBuiltInPresets()
        assertEquals(4, eqRepo.observePresets().first().size)
        val customEqId = eqRepo.saveCustomPreset("Studio Crisp", listOf(100, 0, 100, 300, 400), 250, 150)
        assertEquals(5, eqRepo.observePresets().first().size)
        eqRepo.deleteCustomPreset(customEqId)
        assertEquals(4, eqRepo.observePresets().first().size)

        // Music statistics
        val statsRepo = MusicStatsRepositoryImpl(database.musicStatisticsDao())
        statsRepo.recordListenDuration("m1", 45_000L)
        statsRepo.recordListenDuration("m1", 15_000L)
        statsRepo.recordSkip("m1")
        val stats = statsRepo.observeStats("m1").first()!!
        assertEquals(60_000L, stats.totalListenMs)
        assertEquals(1, stats.skipCount)
    }

    @Test
    fun `preferences datastore persists Phase 3 audio subtitle gesture and pip settings`() = runBlocking {
        prefsStore.setSubtitleStyle(
            fontSizeSp = 22f,
            edgeStyle = SubtitleEdgeStyle.DROP_SHADOW,
            backgroundOpacity = 0.6f,
            delayMs = 1_000L,
            textColor = SubtitleColorPreset.CYAN,
            bottomPaddingPercent = 14
        )
        val gestures = VideoGestureConfig(
            doubleTapSeekEnabled = false,
            doubleTapPlayPauseEnabled = true,
            horizontalSwipeSeekEnabled = true,
            verticalSwipeBrightnessEnabled = false,
            verticalSwipeVolumeEnabled = true,
            pinchZoomEnabled = true,
            longPressSpeedBoostEnabled = false,
            longPressBoostSpeed = 2.5f
        )
        prefsStore.setGestureConfig(gestures)
        prefsStore.setCrossfadeDurationSec(5)
        prefsStore.setGaplessPlaybackEnabled(false)
        prefsStore.setLoudnessNormalization(true, 900)
        prefsStore.setActiveProfileId(42L)
        prefsStore.setAutoPipEnabled(false)

        val prefs = prefsStore.preferencesFlow.first()
        assertEquals(SubtitleColorPreset.CYAN, prefs.subtitleTextColor)
        assertEquals(14, prefs.subtitleBottomPaddingPercent)
        assertEquals(gestures, prefs.gestureConfig)
        assertEquals(5, prefs.crossfadeDurationSec)
        assertFalse(prefs.gaplessPlaybackEnabled)
        assertTrue(prefs.loudnessNormalizationEnabled)
        assertEquals(900, prefs.loudnessTargetGainMb)
        assertEquals(42L, prefs.activeProfileId)
        assertFalse(prefs.autoPipEnabled)
    }

    @Test
    fun `audio effects controller reports unattached state safely without throwing`() {
        val fx = AudioEffectsController()
        fx.attachToAudioSession(C.AUDIO_SESSION_ID_UNSET)
        val unattached = fx.getState()
        assertFalse(unattached.isSupported)
        assertFalse(unattached.enabled)
        assertTrue(unattached.statusDetail.contains("Start audio or video playback"))

        fx.attachToAudioSession(0)
        assertFalse(fx.getState().isSupported)
        fx.setEnabled(true)
        fx.setBassBoost(500)
        fx.setVirtualizer(500)
        fx.setLoudnessNormalization(true, 600)
        fx.resetToDefaults()
        fx.release()
    }
}
