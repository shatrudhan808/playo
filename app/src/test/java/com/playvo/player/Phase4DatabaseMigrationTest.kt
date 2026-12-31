package com.playvo.player

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.playvo.player.data.local.MediaXDatabase
import com.playvo.player.data.local.entity.AiConversationEntity
import com.playvo.player.data.local.entity.AiMessageEntity
import com.playvo.player.data.local.entity.FlashcardEntity
import com.playvo.player.data.local.entity.LearningNoteEntity
import com.playvo.player.data.local.entity.LearningSessionEntity
import com.playvo.player.data.local.entity.PersonalizationProfileEntity
import com.playvo.player.data.local.entity.QuizEntity
import com.playvo.player.data.local.entity.QuizQuestionEntity
import com.playvo.player.data.local.entity.TranscriptEntity
import com.playvo.player.data.local.entity.VaultItemEntity
import com.playvo.player.domain.model.AiMessageRole
import com.playvo.player.domain.model.AiProviderMode
import com.playvo.player.domain.model.VaultMediaType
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
class Phase4DatabaseMigrationTest {

    private lateinit var context: Context
    private val dbName = "mediax_migration_3_4_test.db"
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
    fun `migration 3 to 4 preserves all v3 tables and initializes all 10 Phase 4 tables`() = runBlocking {
        val dbFile = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()

        val rawDb = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
        // Recreate exact v3 schema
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
                genre TEXT NOT NULL DEFAULT '',
                lastPlayedAtMs INTEGER NOT NULL DEFAULT 0,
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
                createdAtMs INTEGER NOT NULL,
                smartRule TEXT DEFAULT NULL,
                updatedAtMs INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        rawDb.execSQL(
            """
            CREATE TABLE IF NOT EXISTS playlist_media_cross_ref (
                playlistId INTEGER NOT NULL,
                mediaId TEXT NOT NULL,
                addedAtMs INTEGER NOT NULL,
                sortOrder INTEGER NOT NULL DEFAULT 0,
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

        rawDb.execSQL(
            """
            CREATE TABLE IF NOT EXISTS equalizer_presets (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                name TEXT NOT NULL,
                bandLevelsCsv TEXT NOT NULL,
                bassBoostStrength INTEGER NOT NULL,
                virtualizerStrength INTEGER NOT NULL,
                isBuiltIn INTEGER NOT NULL
            )
            """.trimIndent()
        )
        rawDb.execSQL(
            """
            CREATE TABLE IF NOT EXISTS playback_bookmarks (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                mediaId TEXT NOT NULL,
                timestampMs INTEGER NOT NULL,
                title TEXT NOT NULL,
                notes TEXT NOT NULL,
                createdAtMs INTEGER NOT NULL,
                FOREIGN KEY(mediaId) REFERENCES media_items(id) ON UPDATE NO ACTION ON DELETE CASCADE
            )
            """.trimIndent()
        )
        rawDb.execSQL("CREATE INDEX IF NOT EXISTS index_playback_bookmarks_mediaId ON playback_bookmarks(mediaId)")
        rawDb.execSQL("CREATE INDEX IF NOT EXISTS index_playback_bookmarks_timestampMs ON playback_bookmarks(timestampMs)")

        rawDb.execSQL(
            """
            CREATE TABLE IF NOT EXISTS playback_profiles (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                name TEXT NOT NULL,
                description TEXT NOT NULL,
                playbackSpeed REAL NOT NULL,
                subtitlesEnabled INTEGER NOT NULL,
                subtitleFontSizeSp REAL NOT NULL,
                preferredAudioLanguage TEXT NOT NULL,
                aspectRatioName TEXT NOT NULL,
                orientationLockLandscape INTEGER NOT NULL,
                resumeEnabled INTEGER NOT NULL,
                gesturesEnabled INTEGER NOT NULL,
                isBuiltIn INTEGER NOT NULL
            )
            """.trimIndent()
        )
        rawDb.execSQL(
            """
            CREATE TABLE IF NOT EXISTS lyrics_cache (
                mediaId TEXT NOT NULL,
                rawText TEXT NOT NULL,
                isSynced INTEGER NOT NULL,
                sourceLabel TEXT NOT NULL,
                updatedAtMs INTEGER NOT NULL,
                PRIMARY KEY(mediaId),
                FOREIGN KEY(mediaId) REFERENCES media_items(id) ON UPDATE NO ACTION ON DELETE CASCADE
            )
            """.trimIndent()
        )
        rawDb.execSQL("CREATE INDEX IF NOT EXISTS index_lyrics_cache_mediaId ON lyrics_cache(mediaId)")

        rawDb.execSQL(
            """
            CREATE TABLE IF NOT EXISTS music_statistics (
                mediaId TEXT NOT NULL,
                playCount INTEGER NOT NULL,
                totalListenMs INTEGER NOT NULL,
                lastPlayedAtMs INTEGER NOT NULL,
                skipCount INTEGER NOT NULL,
                PRIMARY KEY(mediaId),
                FOREIGN KEY(mediaId) REFERENCES media_items(id) ON UPDATE NO ACTION ON DELETE CASCADE
            )
            """.trimIndent()
        )
        rawDb.execSQL("CREATE INDEX IF NOT EXISTS index_music_statistics_mediaId ON music_statistics(mediaId)")

        rawDb.execSQL(
            """
            CREATE TABLE IF NOT EXISTS media_playback_settings (
                mediaId TEXT NOT NULL,
                playbackSpeed REAL,
                aspectRatioName TEXT,
                preferredAudioLang TEXT,
                preferredSubtitleLang TEXT,
                subtitleDelayMs INTEGER,
                zoomScale REAL NOT NULL,
                PRIMARY KEY(mediaId),
                FOREIGN KEY(mediaId) REFERENCES media_items(id) ON UPDATE NO ACTION ON DELETE CASCADE
            )
            """.trimIndent()
        )
        rawDb.execSQL("CREATE INDEX IF NOT EXISTS index_media_playback_settings_mediaId ON media_playback_settings(mediaId)")

        // Seed v3 data
        rawDb.execSQL(
            """
            INSERT INTO media_items VALUES (
                'v3_video_1', 301, 'content://media/301', 'Kotlin Coroutines Deep Dive', 'Dev Conf', 'Lectures', 91,
                'Lectures', '/Movies/Lectures', 1800000, 320000000, 'video/mp4', 1700000000, 1920, 1080, 6000000,
                NULL, 'VIDEO', 1, 125000, 3, 0, 'Education', 1700005000000
            )
            """.trimIndent()
        )
        rawDb.execSQL("INSERT INTO playlists (id, name, description, createdAtMs, smartRule, updatedAtMs) VALUES (1, 'Watch Later', 'Lectures', 1700001000000, NULL, 1700001000000)")
        rawDb.execSQL("INSERT INTO playlist_media_cross_ref (playlistId, mediaId, addedAtMs, sortOrder) VALUES (1, 'v3_video_1', 1700001000100, 0)")
        rawDb.execSQL("INSERT INTO playback_bookmarks (mediaId, timestampMs, title, notes, createdAtMs) VALUES ('v3_video_1', 60000, 'Structured Concurrency', 'Key slide', 1700002000000)")

        rawDb.version = 3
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

        // Verify v3 data survived intact
        val video = db.mediaDao().getById("v3_video_1")
        assertNotNull(video)
        assertEquals("Kotlin Coroutines Deep Dive", video!!.title)
        assertTrue(video.isFavorite)
        assertEquals(125_000L, video.lastPositionMs)
        assertEquals(1, db.playlistDao().observePlaylistsWithCounts().first().size)
        assertEquals(1, db.playbackBookmarkDao().observeBookmarksForMedia("v3_video_1").first().size)

        // Verify all 10 Phase 4 tables work cleanly on migrated database
        val aiDao = db.aiDao()
        val convId = aiDao.upsertConversation(
            AiConversationEntity(
                title = "Coroutines Q&A",
                linkedMediaId = "v3_video_1",
                providerMode = AiProviderMode.AUTO.name
            )
        )
        aiDao.insertMessage(
            AiMessageEntity(
                conversationId = convId,
                role = AiMessageRole.USER.name,
                content = "Summarize key takeaways",
                contextSourceLabel = "Metadata"
            )
        )
        assertEquals(1, aiDao.observeConversations().first().size)
        assertEquals(1, aiDao.observeMessages(convId).first().size)

        val learningDao = db.learningDao()
        learningDao.upsertTranscript(
            TranscriptEntity(
                mediaId = "v3_video_1",
                rawText = "[00:05.00] Structured concurrency guarantees child jobs complete.",
                sourceLabel = "Imported"
            )
        )
        assertNotNull(learningDao.getTranscript("v3_video_1"))

        learningDao.upsertSession(
            LearningSessionEntity(
                mediaId = "v3_video_1",
                watchedMs = 300_000L,
                completed = false,
                lastTimestampMs = 300_000L,
                dateDayEpoch = 20_000L
            )
        )
        assertEquals(1, learningDao.observeAllSessions().first().size)

        learningDao.upsertNote(
            LearningNoteEntity(
                mediaId = "v3_video_1",
                timestampMs = 60_000L,
                title = "Dispatcher.IO",
                content = "Use IO for blocking file/network reads.",
                tagsCsv = "coroutines,io"
            )
        )
        assertEquals(1, learningDao.observeNotesForMedia("v3_video_1").first().size)

        learningDao.insertFlashcards(
            listOf(
                FlashcardEntity(
                    mediaId = "v3_video_1",
                    front = "What is coroutineScope?",
                    back = "Suspends until all child coroutines finish."
                )
            )
        )
        assertEquals(1, learningDao.observeFlashcardsForMedia("v3_video_1").first().size)

        val quizId = learningDao.saveQuizWithQuestions(
            quiz = QuizEntity(
                mediaId = "v3_video_1",
                title = "Coroutines Quiz",
                isAiGenerated = false,
                lastScore = 0,
                totalQuestions = 1
            ),
            questions = listOf(
                QuizQuestionEntity(
                    quizId = 0L,
                    question = "Which builder returns a Deferred?",
                    optionsJson = "[\"launch\",\"async\"]",
                    correctIndex = 1,
                    explanation = "async returns Deferred<T>."
                )
            )
        )
        assertEquals(1, learningDao.getQuestionsForQuizSnapshot(quizId).size)

        val vaultDao = db.vaultDao()
        vaultDao.upsertItem(
            VaultItemEntity(
                id = "vault_1",
                displayName = "Private Clip.mp4",
                originalMimeType = "video/mp4",
                mediaType = VaultMediaType.VIDEO.name,
                sizeBytes = 1024L,
                durationMs = 5_000L,
                encryptedFilePath = "/tmp/vault_1.enc",
                sha256Hex = "abc123"
            )
        )
        assertEquals(1, vaultDao.observeAllItems().first().size)

        val profileDao = db.personalizationProfileDao()
        profileDao.upsertProfile(
            PersonalizationProfileEntity(
                name = "Focus Dark",
                isBuiltIn = false
            )
        )
        assertEquals(1, profileDao.observeProfiles().first().size)
    }
}
