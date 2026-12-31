package com.playvo.player

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.playvo.player.data.local.MediaXDatabase
import com.playvo.player.data.local.entity.EqualizerPresetEntity
import com.playvo.player.data.local.entity.LyricsEntity
import com.playvo.player.data.local.entity.MediaPlaybackSettingsEntity
import com.playvo.player.data.local.entity.MusicStatisticsEntity
import com.playvo.player.data.local.entity.PlaybackBookmarkEntity
import com.playvo.player.data.local.entity.PlaybackProfileEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase3DatabaseMigrationTest {

    private lateinit var context: Context
    private val dbName = "mediax_migration_2_3_test.db"
    private var migratedDb: MediaXDatabase? = null

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.deleteDatabase(dbName)
    }

    @After
    fun tearDown() {
        migratedDb?.close()
        context.deleteDatabase(dbName)
    }

    @Test
    fun `migration 2 to 3 preserves v2 data and validates all Phase 3 tables`() = runBlocking {
        val dbFile = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()

        val rawDb = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
        rawDb.execSQL(
            """
            CREATE TABLE IF NOT EXISTS media_items (
                id TEXT NOT NULL,
                mediaStoreId INTEGER NOT NULL,
                uriString TEXT NOT NULL,
                title TEXT NOT NULL,
                artist TEXT NOT NULL,
                album TEXT NOT NULL,
                albumId INTEGER NOT NULL,
                folderName TEXT NOT NULL,
                folderPath TEXT NOT NULL,
                durationMs INTEGER NOT NULL,
                sizeBytes INTEGER NOT NULL,
                mimeType TEXT NOT NULL,
                dateAddedSec INTEGER NOT NULL,
                width INTEGER NOT NULL,
                height INTEGER NOT NULL,
                bitrate INTEGER NOT NULL,
                artworkUriString TEXT,
                type TEXT NOT NULL,
                isFavorite INTEGER NOT NULL,
                lastPositionMs INTEGER NOT NULL,
                playCount INTEGER NOT NULL,
                isSafDocument INTEGER NOT NULL,
                PRIMARY KEY(id)
            )
            """.trimIndent()
        )
        rawDb.execSQL("CREATE INDEX IF NOT EXISTS index_media_items_type ON media_items(type)")
        rawDb.execSQL("CREATE INDEX IF NOT EXISTS index_media_items_albumId ON media_items(albumId)")
        rawDb.execSQL("CREATE INDEX IF NOT EXISTS index_media_items_artist ON media_items(artist)")
        rawDb.execSQL("CREATE INDEX IF NOT EXISTS index_media_items_folderPath ON media_items(folderPath)")
        rawDb.execSQL("CREATE INDEX IF NOT EXISTS index_media_items_isFavorite ON media_items(isFavorite)")

        rawDb.execSQL(
            """
            CREATE TABLE IF NOT EXISTS playlists (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                name TEXT NOT NULL,
                description TEXT NOT NULL,
                createdAtMs INTEGER NOT NULL
            )
            """.trimIndent()
        )
        rawDb.execSQL(
            """
            CREATE TABLE IF NOT EXISTS playlist_media_cross_ref (
                playlistId INTEGER NOT NULL,
                mediaId TEXT NOT NULL,
                addedAtMs INTEGER NOT NULL,
                PRIMARY KEY(playlistId, mediaId),
                FOREIGN KEY(playlistId) REFERENCES playlists(id) ON UPDATE NO ACTION ON DELETE CASCADE,
                FOREIGN KEY(mediaId) REFERENCES media_items(id) ON UPDATE NO ACTION ON DELETE CASCADE
            )
            """.trimIndent()
        )
        rawDb.execSQL("CREATE INDEX IF NOT EXISTS index_playlist_media_cross_ref_playlistId ON playlist_media_cross_ref(playlistId)")
        rawDb.execSQL("CREATE INDEX IF NOT EXISTS index_playlist_media_cross_ref_mediaId ON playlist_media_cross_ref(mediaId)")

        rawDb.execSQL(
            """
            CREATE TABLE IF NOT EXISTS playback_history (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                mediaId TEXT NOT NULL,
                playedAtMs INTEGER NOT NULL,
                positionMs INTEGER NOT NULL,
                FOREIGN KEY(mediaId) REFERENCES media_items(id) ON UPDATE NO ACTION ON DELETE CASCADE
            )
            """.trimIndent()
        )
        rawDb.execSQL("CREATE INDEX IF NOT EXISTS index_playback_history_mediaId ON playback_history(mediaId)")
        rawDb.execSQL("CREATE INDEX IF NOT EXISTS index_playback_history_playedAtMs ON playback_history(playedAtMs)")

        rawDb.execSQL(
            """
            CREATE TABLE IF NOT EXISTS playback_queue (
                positionIndex INTEGER NOT NULL,
                mediaId TEXT NOT NULL,
                externalSubtitleUri TEXT,
                externalSubtitleLabel TEXT,
                PRIMARY KEY(positionIndex)
            )
            """.trimIndent()
        )
        rawDb.execSQL("CREATE INDEX IF NOT EXISTS index_playback_queue_mediaId ON playback_queue(mediaId)")

        // Seed v2 data
        rawDb.execSQL(
            """
            INSERT INTO media_items VALUES (
                'v2_audio_1', 101, 'content://media/101', 'Nightcall', 'Kavinsky', 'OutRun', 55,
                'Synth', '/Music/Synth', 258000, 7400000, 'audio/mpeg', 1700000000, 0, 0, 320000,
                NULL, 'AUDIO', 1, 12000, 4, 0
            )
            """.trimIndent()
        )
        rawDb.execSQL(
            """
            INSERT INTO media_items VALUES (
                'v2_audio_2', 102, 'content://media/102', 'Resonance', 'HOME', 'Odyssey', 56,
                'Synth', '/Music/Synth', 212000, 6200000, 'audio/mpeg', 1700000200, 0, 0, 320000,
                NULL, 'AUDIO', 0, 0, 1, 0
            )
            """.trimIndent()
        )
        rawDb.execSQL("INSERT INTO playlists (id, name, description, createdAtMs) VALUES (1, 'Drive Mix', 'Late night', 1700001000000)")
        rawDb.execSQL("INSERT INTO playlist_media_cross_ref (playlistId, mediaId, addedAtMs) VALUES (1, 'v2_audio_1', 1700001000100)")
        rawDb.execSQL("INSERT INTO playlist_media_cross_ref (playlistId, mediaId, addedAtMs) VALUES (1, 'v2_audio_2', 1700001000200)")
        rawDb.execSQL("INSERT INTO playback_history (mediaId, playedAtMs, positionMs) VALUES ('v2_audio_1', 1700001000300, 12000)")
        rawDb.execSQL("INSERT INTO playback_queue (positionIndex, mediaId, externalSubtitleUri, externalSubtitleLabel) VALUES (0, 'v2_audio_1', NULL, NULL)")

        rawDb.version = 2
        rawDb.close()

        val db = Room.databaseBuilder(context, MediaXDatabase::class.java, dbName)
            .addMigrations(
                MediaXDatabase.MIGRATION_2_3,
                MediaXDatabase.MIGRATION_3_4,
                MediaXDatabase.MIGRATION_4_5,
                MediaXDatabase.MIGRATION_5_6,
                MediaXDatabase.MIGRATION_6_7
            )
            .allowMainThreadQueries()
            .build()
        migratedDb = db

        // Verify v2 data survived migration intact with Phase 3 defaults
        val audio1 = db.mediaDao().getById("v2_audio_1")
        assertNotNull(audio1)
        assertEquals("Nightcall", audio1!!.title)
        assertTrue(audio1.isFavorite)
        assertEquals("", audio1.genre)
        assertEquals(0L, audio1.lastPlayedAtMs)

        val playlists = db.playlistDao().observePlaylistsWithCounts().first()
        assertEquals(1, playlists.size)
        assertEquals("Drive Mix", playlists.first().playlist.name)
        assertEquals(2, playlists.first().itemCount)
        assertEquals(470_000L, playlists.first().totalDurationMs)
        assertEquals(1700001000000L, playlists.first().playlist.updatedAtMs)

        // Verify playlist rename & track reordering on migrated schema
        db.playlistDao().renamePlaylist(1L, "Midnight Drive")
        db.playlistDao().reorderTrack(1L, 0, 1)
        val reordered = db.playlistDao().observeMediaForPlaylist(1L).first()
        assertEquals(listOf("v2_audio_2", "v2_audio_1"), reordered.map { it.id })
        assertEquals("Midnight Drive", db.playlistDao().observePlaylistsWithCounts().first().first().playlist.name)

        // Verify queue & history survived
        assertEquals(1, db.playbackQueueDao().getQueueSnapshot().size)
        assertEquals(1, db.historyDao().observeRecentHistory().first().size)

        // Verify all 6 new Phase 3 tables work cleanly on migrated database
        db.playbackBookmarkDao().upsertBookmark(
            PlaybackBookmarkEntity(mediaId = "v2_audio_1", timestampMs = 45_000L, title = "Chorus", notes = "Synth drop")
        )
        assertEquals(1, db.playbackBookmarkDao().observeBookmarksForMedia("v2_audio_1").first().size)

        db.playbackProfileDao().upsertProfile(PlaybackProfileEntity(name = "Night Cinema", playbackSpeed = 1.1f))
        assertEquals(1, db.playbackProfileDao().observeAllProfiles().first().size)

        db.equalizerPresetDao().upsertPreset(EqualizerPresetEntity(name = "Custom Warm", bandLevelsCsv = "200,100,0,-50,-100"))
        assertEquals(1, db.equalizerPresetDao().observeAllPresets().first().size)

        db.lyricsDao().upsertLyrics(LyricsEntity(mediaId = "v2_audio_1", rawText = "[00:10.00] I'm giving you a night call", isSynced = true))
        assertNotNull(db.lyricsDao().getLyrics("v2_audio_1"))

        db.musicStatisticsDao().upsertStats(MusicStatisticsEntity(mediaId = "v2_audio_1", playCount = 4, totalListenMs = 900_000L))
        assertEquals(4, db.musicStatisticsDao().getStats("v2_audio_1")?.playCount)

        db.mediaPlaybackSettingsDao().upsertSettings(MediaPlaybackSettingsEntity(mediaId = "v2_audio_1", playbackSpeed = 1.25f, zoomScale = 1.5f))
        assertEquals(1.25f, db.mediaPlaybackSettingsDao().getSettings("v2_audio_1")?.playbackSpeed ?: 0f, 0.01f)
    }
}
