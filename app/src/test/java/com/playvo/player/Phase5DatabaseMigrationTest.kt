package com.playvo.player

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.playvo.player.data.local.MediaXDatabase
import com.playvo.player.data.local.entity.DeviceRegistrationEntity
import com.playvo.player.data.local.entity.NetworkLocationEntity
import com.playvo.player.data.local.entity.NetworkServerEntity
import com.playvo.player.data.local.entity.NetworkStreamHistoryEntity
import com.playvo.player.data.local.entity.PlaybackSyncEntity
import com.playvo.player.data.local.entity.SyncConflictEntity
import com.playvo.player.data.local.entity.SyncOperationEntity
import com.playvo.player.domain.model.MediaType
import com.playvo.player.domain.model.SmbAuthType
import com.playvo.player.domain.model.StreamProtocol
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
class Phase5DatabaseMigrationTest {

    private lateinit var context: Context
    private val dbName = "mediax_migration_4_5_test.db"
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
    fun `migration 4 to 5 preserves v4 data and initializes all 7 Phase 5 tables`() = runBlocking {
        val dbFile = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()

        val rawDb = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
        createV4Schema(rawDb)

        // Seed Phase 1-4 data
        rawDb.execSQL(
            """
            INSERT INTO media_items VALUES (
                'v4_audio_1', 401, 'content://media/401', 'Midnight Skyline', 'Synth Wave', 'Neon', 77,
                'Music', '/Music/Synth', 210000, 8400000, 'audio/mpeg', 1710000000, 0, 0, 320000,
                NULL, 'AUDIO', 1, 95000, 7, 0, 'Electronic', 1710009000000
            )
            """.trimIndent()
        )
        rawDb.execSQL(
            """
            INSERT INTO vault_items VALUES (
                'vault_keep_1', 'Private Memo.mp4', 'video/mp4', 'VIDEO', 2048, 12000,
                '/data/user/0/com.playvo.player/files/vault_keep_1.enc', 'deadbeef', 1710001000000, 1710002000000
            )
            """.trimIndent()
        )
        rawDb.version = 4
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

        // Verify v4 records survived intact
        val preservedAudio = db.mediaDao().getById("v4_audio_1")
        assertNotNull(preservedAudio)
        assertEquals("Midnight Skyline", preservedAudio!!.title)
        assertTrue(preservedAudio.isFavorite)
        assertEquals(95_000L, preservedAudio.lastPositionMs)
        assertEquals(false, preservedAudio.isTrashed)
        assertEquals(0L, preservedAudio.trashedAtMs)
        assertNotNull(db.vaultDao().getById("vault_keep_1"))

        // Verify all 7 Phase 5 tables operate cleanly
        val connDao = db.connectivityDao()
        connDao.upsertServer(
            NetworkServerEntity(
                id = "srv_nas_1",
                name = "Home Synology",
                host = "192.168.1.25",
                port = 445,
                shareName = "Media",
                domain = "",
                username = "mediauser",
                authType = SmbAuthType.CREDENTIALS.name,
                encryptedSecretBase64 = "sealed_b64"
            )
        )
        assertEquals(1, connDao.countServers())
        assertEquals("Home Synology", connDao.getServerById("srv_nas_1")?.name)

        connDao.upsertLocation(
            NetworkLocationEntity(
                serverId = "srv_nas_1",
                shareName = "Media",
                remotePath = "Movies/SciFi",
                label = "SciFi",
                isFavorite = true
            )
        )
        assertEquals(1, connDao.observeLocations("srv_nas_1").first().size)

        connDao.upsertStream(
            NetworkStreamHistoryEntity(
                id = "stream_1",
                title = "Sample HLS",
                url = "https://cdn.example.com/live/master.m3u8",
                protocol = StreamProtocol.HLS.name,
                customHeadersSummary = "Authorization: [protected]"
            )
        )
        assertEquals(1, connDao.observeStreams().first().size)

        val contDao = db.continuityDao()
        contDao.upsertDevice(
            DeviceRegistrationEntity(
                deviceId = "dev_pixel",
                deviceName = "Pixel 9 Pro",
                platform = "ANDROID",
                capabilitiesCsv = "cast,dlna,smb",
                status = "ACTIVE",
                isCurrentDevice = true
            )
        )
        assertEquals("Pixel 9 Pro", contDao.getDeviceById("dev_pixel")?.deviceName)

        contDao.upsertPlaybackSyncRecord(
            PlaybackSyncEntity(
                mediaFingerprint = "fp_1234567890ab",
                title = "Midnight Skyline",
                artist = "Synth Wave",
                album = "Neon",
                mediaType = MediaType.AUDIO.name,
                durationMs = 210_000L,
                positionMs = 110_000L,
                completed = false,
                sourceDeviceId = "dev_pixel",
                sourceDeviceName = "Pixel 9 Pro",
                syncVersion = 2,
                updatedAtMs = 1710010000000L,
                matchedLocalMediaId = "v4_audio_1"
            )
        )
        assertEquals(1, contDao.observePlaybackSyncRecords().first().size)

        val opId = contDao.enqueueOperation(
            SyncOperationEntity(
                entityType = "PLAYBACK",
                entityKey = "fp_1234567890ab",
                payloadJson = "{}",
                operation = "UPSERT"
            )
        )
        assertTrue(opId > 0L)
        assertEquals(1, contDao.countPendingOperations())

        contDao.upsertConflict(
            SyncConflictEntity(
                id = "conf_1",
                entityType = "PLAYBACK",
                entityKey = "fp_1234567890ab",
                mediaTitle = "Midnight Skyline",
                localSummary = "01:35",
                remoteSummary = "02:10 on Tablet",
                localPositionMs = 95_000L,
                remotePositionMs = 130_000L,
                status = "OPEN",
                sourceDeviceId = "dev_tablet",
                updatedAtMs = 1710011000000L
            )
        )
        assertEquals(1, contDao.countOpenConflicts())
    }

    private fun createV4Schema(rawDb: SQLiteDatabase) {
        rawDb.execSQL(
            """
            CREATE TABLE IF NOT EXISTS media_items (
                id TEXT NOT NULL, mediaStoreId INTEGER NOT NULL, uriString TEXT NOT NULL,
                title TEXT NOT NULL, artist TEXT NOT NULL, album TEXT NOT NULL, albumId INTEGER NOT NULL,
                folderName TEXT NOT NULL, folderPath TEXT NOT NULL, durationMs INTEGER NOT NULL,
                sizeBytes INTEGER NOT NULL, mimeType TEXT NOT NULL, dateAddedSec INTEGER NOT NULL,
                width INTEGER NOT NULL, height INTEGER NOT NULL, bitrate INTEGER NOT NULL,
                artworkUriString TEXT, type TEXT NOT NULL, isFavorite INTEGER NOT NULL,
                lastPositionMs INTEGER NOT NULL, playCount INTEGER NOT NULL, isSafDocument INTEGER NOT NULL,
                genre TEXT NOT NULL DEFAULT '', lastPlayedAtMs INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(id)
            )
            """.trimIndent()
        )
        rawDb.execSQL("CREATE INDEX IF NOT EXISTS index_media_items_type ON media_items(type)")
        rawDb.execSQL("CREATE INDEX IF NOT EXISTS index_media_items_albumId ON media_items(albumId)")
        rawDb.execSQL("CREATE INDEX IF NOT EXISTS index_media_items_artist ON media_items(artist)")
        rawDb.execSQL("CREATE INDEX IF NOT EXISTS index_media_items_folderPath ON media_items(folderPath)")
        rawDb.execSQL("CREATE INDEX IF NOT EXISTS index_media_items_isFavorite ON media_items(isFavorite)")
        rawDb.execSQL("CREATE TABLE IF NOT EXISTS playlists (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, description TEXT NOT NULL, createdAtMs INTEGER NOT NULL, smartRule TEXT DEFAULT NULL, updatedAtMs INTEGER NOT NULL DEFAULT 0)")
        rawDb.execSQL("CREATE TABLE IF NOT EXISTS playlist_media_cross_ref (playlistId INTEGER NOT NULL, mediaId TEXT NOT NULL, addedAtMs INTEGER NOT NULL, sortOrder INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(playlistId, mediaId), FOREIGN KEY(playlistId) REFERENCES playlists(id) ON UPDATE NO ACTION ON DELETE CASCADE, FOREIGN KEY(mediaId) REFERENCES media_items(id) ON UPDATE NO ACTION ON DELETE CASCADE)")
        rawDb.execSQL("CREATE INDEX IF NOT EXISTS index_playlist_media_cross_ref_playlistId ON playlist_media_cross_ref(playlistId)")
        rawDb.execSQL("CREATE INDEX IF NOT EXISTS index_playlist_media_cross_ref_mediaId ON playlist_media_cross_ref(mediaId)")
        rawDb.execSQL("CREATE TABLE IF NOT EXISTS playback_history (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, mediaId TEXT NOT NULL, playedAtMs INTEGER NOT NULL, positionMs INTEGER NOT NULL, FOREIGN KEY(mediaId) REFERENCES media_items(id) ON UPDATE NO ACTION ON DELETE CASCADE)")
        rawDb.execSQL("CREATE INDEX IF NOT EXISTS index_playback_history_mediaId ON playback_history(mediaId)")
        rawDb.execSQL("CREATE INDEX IF NOT EXISTS index_playback_history_playedAtMs ON playback_history(playedAtMs)")
        rawDb.execSQL("CREATE TABLE IF NOT EXISTS playback_queue (positionIndex INTEGER NOT NULL, mediaId TEXT NOT NULL, externalSubtitleUri TEXT, externalSubtitleLabel TEXT, PRIMARY KEY(positionIndex))")
        rawDb.execSQL("CREATE INDEX IF NOT EXISTS index_playback_queue_mediaId ON playback_queue(mediaId)")
        rawDb.execSQL("CREATE TABLE IF NOT EXISTS equalizer_presets (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, bandLevelsCsv TEXT NOT NULL, bassBoostStrength INTEGER NOT NULL, virtualizerStrength INTEGER NOT NULL, isBuiltIn INTEGER NOT NULL)")
        rawDb.execSQL("CREATE TABLE IF NOT EXISTS playback_bookmarks (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, mediaId TEXT NOT NULL, timestampMs INTEGER NOT NULL, title TEXT NOT NULL, notes TEXT NOT NULL, createdAtMs INTEGER NOT NULL, FOREIGN KEY(mediaId) REFERENCES media_items(id) ON UPDATE NO ACTION ON DELETE CASCADE)")
        rawDb.execSQL("CREATE INDEX IF NOT EXISTS index_playback_bookmarks_mediaId ON playback_bookmarks(mediaId)")
        rawDb.execSQL("CREATE INDEX IF NOT EXISTS index_playback_bookmarks_timestampMs ON playback_bookmarks(timestampMs)")
        rawDb.execSQL("CREATE TABLE IF NOT EXISTS playback_profiles (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, description TEXT NOT NULL, playbackSpeed REAL NOT NULL, subtitlesEnabled INTEGER NOT NULL, subtitleFontSizeSp REAL NOT NULL, preferredAudioLanguage TEXT NOT NULL, aspectRatioName TEXT NOT NULL, orientationLockLandscape INTEGER NOT NULL, resumeEnabled INTEGER NOT NULL, gesturesEnabled INTEGER NOT NULL, isBuiltIn INTEGER NOT NULL)")
        rawDb.execSQL("CREATE TABLE IF NOT EXISTS lyrics_cache (mediaId TEXT NOT NULL, rawText TEXT NOT NULL, isSynced INTEGER NOT NULL, sourceLabel TEXT NOT NULL, updatedAtMs INTEGER NOT NULL, PRIMARY KEY(mediaId), FOREIGN KEY(mediaId) REFERENCES media_items(id) ON UPDATE NO ACTION ON DELETE CASCADE)")
        rawDb.execSQL("CREATE INDEX IF NOT EXISTS index_lyrics_cache_mediaId ON lyrics_cache(mediaId)")
        rawDb.execSQL("CREATE TABLE IF NOT EXISTS music_statistics (mediaId TEXT NOT NULL, playCount INTEGER NOT NULL, totalListenMs INTEGER NOT NULL, lastPlayedAtMs INTEGER NOT NULL, skipCount INTEGER NOT NULL, PRIMARY KEY(mediaId), FOREIGN KEY(mediaId) REFERENCES media_items(id) ON UPDATE NO ACTION ON DELETE CASCADE)")
        rawDb.execSQL("CREATE INDEX IF NOT EXISTS index_music_statistics_mediaId ON music_statistics(mediaId)")
        rawDb.execSQL("CREATE TABLE IF NOT EXISTS media_playback_settings (mediaId TEXT NOT NULL, playbackSpeed REAL, aspectRatioName TEXT, preferredAudioLang TEXT, preferredSubtitleLang TEXT, subtitleDelayMs INTEGER, zoomScale REAL NOT NULL, PRIMARY KEY(mediaId), FOREIGN KEY(mediaId) REFERENCES media_items(id) ON UPDATE NO ACTION ON DELETE CASCADE)")
        rawDb.execSQL("CREATE INDEX IF NOT EXISTS index_media_playback_settings_mediaId ON media_playback_settings(mediaId)")
        rawDb.execSQL("CREATE TABLE IF NOT EXISTS ai_conversations (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, title TEXT NOT NULL, linkedMediaId TEXT, providerMode TEXT NOT NULL, createdAtMs INTEGER NOT NULL, updatedAtMs INTEGER NOT NULL, FOREIGN KEY(linkedMediaId) REFERENCES media_items(id) ON UPDATE NO ACTION ON DELETE SET NULL)")
        rawDb.execSQL("CREATE INDEX IF NOT EXISTS index_ai_conversations_linkedMediaId ON ai_conversations(linkedMediaId)")
        rawDb.execSQL("CREATE INDEX IF NOT EXISTS index_ai_conversations_updatedAtMs ON ai_conversations(updatedAtMs)")
        rawDb.execSQL("CREATE TABLE IF NOT EXISTS ai_messages (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, conversationId INTEGER NOT NULL, role TEXT NOT NULL, content TEXT NOT NULL, contextSourceLabel TEXT NOT NULL, isError INTEGER NOT NULL, timestampMs INTEGER NOT NULL, FOREIGN KEY(conversationId) REFERENCES ai_conversations(id) ON UPDATE NO ACTION ON DELETE CASCADE)")
        rawDb.execSQL("CREATE INDEX IF NOT EXISTS index_ai_messages_conversationId ON ai_messages(conversationId)")
        rawDb.execSQL("CREATE INDEX IF NOT EXISTS index_ai_messages_timestampMs ON ai_messages(timestampMs)")
        rawDb.execSQL("CREATE TABLE IF NOT EXISTS transcripts (mediaId TEXT NOT NULL, rawText TEXT NOT NULL, sourceLabel TEXT NOT NULL, language TEXT NOT NULL, updatedAtMs INTEGER NOT NULL, PRIMARY KEY(mediaId), FOREIGN KEY(mediaId) REFERENCES media_items(id) ON UPDATE NO ACTION ON DELETE CASCADE)")
        rawDb.execSQL("CREATE INDEX IF NOT EXISTS index_transcripts_mediaId ON transcripts(mediaId)")
        rawDb.execSQL("CREATE TABLE IF NOT EXISTS learning_sessions (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, mediaId TEXT NOT NULL, watchedMs INTEGER NOT NULL, completed INTEGER NOT NULL, lastTimestampMs INTEGER NOT NULL, dateDayEpoch INTEGER NOT NULL, updatedAtMs INTEGER NOT NULL, FOREIGN KEY(mediaId) REFERENCES media_items(id) ON UPDATE NO ACTION ON DELETE CASCADE)")
        rawDb.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_learning_sessions_mediaId ON learning_sessions(mediaId)")
        rawDb.execSQL("CREATE INDEX IF NOT EXISTS index_learning_sessions_dateDayEpoch ON learning_sessions(dateDayEpoch)")
        rawDb.execSQL("CREATE INDEX IF NOT EXISTS index_learning_sessions_updatedAtMs ON learning_sessions(updatedAtMs)")
        rawDb.execSQL("CREATE TABLE IF NOT EXISTS learning_notes (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, mediaId TEXT NOT NULL, timestampMs INTEGER NOT NULL, title TEXT NOT NULL, content TEXT NOT NULL, tagsCsv TEXT NOT NULL, createdAtMs INTEGER NOT NULL, updatedAtMs INTEGER NOT NULL, FOREIGN KEY(mediaId) REFERENCES media_items(id) ON UPDATE NO ACTION ON DELETE CASCADE)")
        rawDb.execSQL("CREATE INDEX IF NOT EXISTS index_learning_notes_mediaId ON learning_notes(mediaId)")
        rawDb.execSQL("CREATE INDEX IF NOT EXISTS index_learning_notes_timestampMs ON learning_notes(timestampMs)")
        rawDb.execSQL("CREATE TABLE IF NOT EXISTS flashcards (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, mediaId TEXT NOT NULL, front TEXT NOT NULL, back TEXT NOT NULL, sourceTimestampMs INTEGER, isAiGenerated INTEGER NOT NULL, mastered INTEGER NOT NULL, createdAtMs INTEGER NOT NULL, FOREIGN KEY(mediaId) REFERENCES media_items(id) ON UPDATE NO ACTION ON DELETE CASCADE)")
        rawDb.execSQL("CREATE INDEX IF NOT EXISTS index_flashcards_mediaId ON flashcards(mediaId)")
        rawDb.execSQL("CREATE TABLE IF NOT EXISTS quizzes (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, mediaId TEXT NOT NULL, title TEXT NOT NULL, isAiGenerated INTEGER NOT NULL, lastScore INTEGER NOT NULL, totalQuestions INTEGER NOT NULL, createdAtMs INTEGER NOT NULL, FOREIGN KEY(mediaId) REFERENCES media_items(id) ON UPDATE NO ACTION ON DELETE CASCADE)")
        rawDb.execSQL("CREATE INDEX IF NOT EXISTS index_quizzes_mediaId ON quizzes(mediaId)")
        rawDb.execSQL("CREATE TABLE IF NOT EXISTS quiz_questions (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, quizId INTEGER NOT NULL, question TEXT NOT NULL, optionsJson TEXT NOT NULL, correctIndex INTEGER NOT NULL, explanation TEXT NOT NULL, timestampMs INTEGER, FOREIGN KEY(quizId) REFERENCES quizzes(id) ON UPDATE NO ACTION ON DELETE CASCADE)")
        rawDb.execSQL("CREATE INDEX IF NOT EXISTS index_quiz_questions_quizId ON quiz_questions(quizId)")
        rawDb.execSQL("CREATE TABLE IF NOT EXISTS vault_items (id TEXT NOT NULL, displayName TEXT NOT NULL, originalMimeType TEXT NOT NULL, mediaType TEXT NOT NULL, sizeBytes INTEGER NOT NULL, durationMs INTEGER NOT NULL, encryptedFilePath TEXT NOT NULL, sha256Hex TEXT NOT NULL, importedAtMs INTEGER NOT NULL, lastAccessedAtMs INTEGER NOT NULL, PRIMARY KEY(id))")
        rawDb.execSQL("CREATE INDEX IF NOT EXISTS index_vault_items_mediaType ON vault_items(mediaType)")
        rawDb.execSQL("CREATE INDEX IF NOT EXISTS index_vault_items_importedAtMs ON vault_items(importedAtMs)")
        rawDb.execSQL("CREATE TABLE IF NOT EXISTS personalization_profiles (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, accentPresetName TEXT NOT NULL, customAccentArgb INTEGER NOT NULL, useDynamicColor INTEGER NOT NULL, densityMode TEXT NOT NULL, fontScaleMultiplier REAL NOT NULL, reducedMotion INTEGER NOT NULL, defaultVideoSpeed REAL NOT NULL, defaultAspectRatioName TEXT NOT NULL, autoNextEnabled INTEGER NOT NULL, seekIntervalSec INTEGER NOT NULL, subtitleLanguage TEXT NOT NULL, preferredAudioLanguage TEXT NOT NULL, isBuiltIn INTEGER NOT NULL)")
    }
}
