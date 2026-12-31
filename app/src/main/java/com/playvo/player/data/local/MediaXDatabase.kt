package com.playvo.player.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.playvo.player.data.local.dao.AiDao
import com.playvo.player.data.local.dao.ConnectivityDao
import com.playvo.player.data.local.dao.ContinuityDao
import com.playvo.player.data.local.dao.EqualizerPresetDao
import com.playvo.player.data.local.dao.HistoryDao
import com.playvo.player.data.local.dao.LearningDao
import com.playvo.player.data.local.dao.LyricsDao
import com.playvo.player.data.local.dao.MediaDao
import com.playvo.player.data.local.dao.MediaPlaybackSettingsDao
import com.playvo.player.data.local.dao.MusicStatisticsDao
import com.playvo.player.data.local.dao.PersonalizationProfileDao
import com.playvo.player.data.local.dao.PlaybackBookmarkDao
import com.playvo.player.data.local.dao.PlaybackProfileDao
import com.playvo.player.data.local.dao.PlaybackQueueDao
import com.playvo.player.data.local.dao.PlaylistDao
import com.playvo.player.data.local.dao.VaultDao
import com.playvo.player.data.local.entity.AiConversationEntity
import com.playvo.player.data.local.entity.AiMessageEntity
import com.playvo.player.data.local.entity.DeviceRegistrationEntity
import com.playvo.player.data.local.entity.EqualizerPresetEntity
import com.playvo.player.data.local.entity.FlashcardEntity
import com.playvo.player.data.local.entity.HistoryEntity
import com.playvo.player.data.local.entity.LearningNoteEntity
import com.playvo.player.data.local.entity.LearningSessionEntity
import com.playvo.player.data.local.entity.LyricsEntity
import com.playvo.player.data.local.entity.MediaEntity
import com.playvo.player.data.local.entity.MediaFtsEntity
import com.playvo.player.data.local.entity.MediaPlaybackSettingsEntity
import com.playvo.player.data.local.entity.MusicStatisticsEntity
import com.playvo.player.data.local.entity.NetworkLocationEntity
import com.playvo.player.data.local.entity.NetworkServerEntity
import com.playvo.player.data.local.entity.NetworkStreamHistoryEntity
import com.playvo.player.data.local.entity.PersonalizationProfileEntity
import com.playvo.player.data.local.entity.PlaybackBookmarkEntity
import com.playvo.player.data.local.entity.PlaybackProfileEntity
import com.playvo.player.data.local.entity.PlaybackQueueEntity
import com.playvo.player.data.local.entity.PlaybackSyncEntity
import com.playvo.player.data.local.entity.PlaylistEntity
import com.playvo.player.data.local.entity.PlaylistMediaCrossRef
import com.playvo.player.data.local.entity.QuizEntity
import com.playvo.player.data.local.entity.QuizQuestionEntity
import com.playvo.player.data.local.entity.SyncConflictEntity
import com.playvo.player.data.local.entity.SyncOperationEntity
import com.playvo.player.data.local.entity.TranscriptEntity
import com.playvo.player.data.local.entity.VaultItemEntity

@Database(
    entities = [
        MediaEntity::class,
        PlaylistEntity::class,
        PlaylistMediaCrossRef::class,
        HistoryEntity::class,
        PlaybackQueueEntity::class,
        EqualizerPresetEntity::class,
        PlaybackBookmarkEntity::class,
        PlaybackProfileEntity::class,
        LyricsEntity::class,
        MusicStatisticsEntity::class,
        MediaPlaybackSettingsEntity::class,
        // Phase 4
        AiConversationEntity::class,
        AiMessageEntity::class,
        TranscriptEntity::class,
        LearningSessionEntity::class,
        LearningNoteEntity::class,
        FlashcardEntity::class,
        QuizEntity::class,
        QuizQuestionEntity::class,
        VaultItemEntity::class,
        PersonalizationProfileEntity::class,
        // Phase 5
        NetworkServerEntity::class,
        NetworkLocationEntity::class,
        NetworkStreamHistoryEntity::class,
        DeviceRegistrationEntity::class,
        PlaybackSyncEntity::class,
        SyncOperationEntity::class,
        SyncConflictEntity::class,
        MediaFtsEntity::class
    ],
    version = MediaXDatabase.SCHEMA_VERSION,
    exportSchema = true
)
abstract class MediaXDatabase : RoomDatabase() {
    abstract fun mediaDao(): MediaDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun historyDao(): HistoryDao
    abstract fun playbackQueueDao(): PlaybackQueueDao
    abstract fun equalizerPresetDao(): EqualizerPresetDao
    abstract fun playbackBookmarkDao(): PlaybackBookmarkDao
    abstract fun playbackProfileDao(): PlaybackProfileDao
    abstract fun lyricsDao(): LyricsDao
    abstract fun musicStatisticsDao(): MusicStatisticsDao
    abstract fun mediaPlaybackSettingsDao(): MediaPlaybackSettingsDao

    // Phase 4 DAOs
    abstract fun aiDao(): AiDao
    abstract fun learningDao(): LearningDao
    abstract fun vaultDao(): VaultDao
    abstract fun personalizationProfileDao(): PersonalizationProfileDao

    // Phase 5 DAOs
    abstract fun connectivityDao(): ConnectivityDao
    abstract fun continuityDao(): ContinuityDao

    companion object {
        const val SCHEMA_VERSION = 7

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Defensive upgrade path for legacy v1 installs before v2 queue/history tables.
                db.execSQL(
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
                db.execSQL("CREATE INDEX IF NOT EXISTS index_playback_queue_mediaId ON playback_queue(mediaId)")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE media_items ADD COLUMN genre TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE media_items ADD COLUMN lastPlayedAtMs INTEGER NOT NULL DEFAULT 0")

                db.execSQL("ALTER TABLE playlists ADD COLUMN smartRule TEXT DEFAULT NULL")
                db.execSQL("ALTER TABLE playlists ADD COLUMN updatedAtMs INTEGER NOT NULL DEFAULT 0")
                db.execSQL("UPDATE playlists SET updatedAtMs = createdAtMs WHERE updatedAtMs = 0")

                db.execSQL("ALTER TABLE playlist_media_cross_ref ADD COLUMN sortOrder INTEGER NOT NULL DEFAULT 0")

                db.execSQL(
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

                db.execSQL(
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
                db.execSQL("CREATE INDEX IF NOT EXISTS index_playback_bookmarks_mediaId ON playback_bookmarks(mediaId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_playback_bookmarks_timestampMs ON playback_bookmarks(timestampMs)")

                db.execSQL(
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

                db.execSQL(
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
                db.execSQL("CREATE INDEX IF NOT EXISTS index_lyrics_cache_mediaId ON lyrics_cache(mediaId)")

                db.execSQL(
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
                db.execSQL("CREATE INDEX IF NOT EXISTS index_music_statistics_mediaId ON music_statistics(mediaId)")

                db.execSQL(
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
                db.execSQL("CREATE INDEX IF NOT EXISTS index_media_playback_settings_mediaId ON media_playback_settings(mediaId)")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS ai_conversations (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        title TEXT NOT NULL,
                        linkedMediaId TEXT,
                        providerMode TEXT NOT NULL,
                        createdAtMs INTEGER NOT NULL,
                        updatedAtMs INTEGER NOT NULL,
                        FOREIGN KEY(linkedMediaId) REFERENCES media_items(id) ON UPDATE NO ACTION ON DELETE SET NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_ai_conversations_linkedMediaId ON ai_conversations(linkedMediaId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_ai_conversations_updatedAtMs ON ai_conversations(updatedAtMs)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS ai_messages (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        conversationId INTEGER NOT NULL,
                        role TEXT NOT NULL,
                        content TEXT NOT NULL,
                        contextSourceLabel TEXT NOT NULL,
                        isError INTEGER NOT NULL,
                        timestampMs INTEGER NOT NULL,
                        FOREIGN KEY(conversationId) REFERENCES ai_conversations(id) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_ai_messages_conversationId ON ai_messages(conversationId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_ai_messages_timestampMs ON ai_messages(timestampMs)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS transcripts (
                        mediaId TEXT NOT NULL,
                        rawText TEXT NOT NULL,
                        sourceLabel TEXT NOT NULL,
                        language TEXT NOT NULL,
                        updatedAtMs INTEGER NOT NULL,
                        PRIMARY KEY(mediaId),
                        FOREIGN KEY(mediaId) REFERENCES media_items(id) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_transcripts_mediaId ON transcripts(mediaId)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS learning_sessions (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        mediaId TEXT NOT NULL,
                        watchedMs INTEGER NOT NULL,
                        completed INTEGER NOT NULL,
                        lastTimestampMs INTEGER NOT NULL,
                        dateDayEpoch INTEGER NOT NULL,
                        updatedAtMs INTEGER NOT NULL,
                        FOREIGN KEY(mediaId) REFERENCES media_items(id) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_learning_sessions_mediaId ON learning_sessions(mediaId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_learning_sessions_dateDayEpoch ON learning_sessions(dateDayEpoch)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_learning_sessions_updatedAtMs ON learning_sessions(updatedAtMs)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS learning_notes (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        mediaId TEXT NOT NULL,
                        timestampMs INTEGER NOT NULL,
                        title TEXT NOT NULL,
                        content TEXT NOT NULL,
                        tagsCsv TEXT NOT NULL,
                        createdAtMs INTEGER NOT NULL,
                        updatedAtMs INTEGER NOT NULL,
                        FOREIGN KEY(mediaId) REFERENCES media_items(id) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_learning_notes_mediaId ON learning_notes(mediaId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_learning_notes_timestampMs ON learning_notes(timestampMs)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS flashcards (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        mediaId TEXT NOT NULL,
                        front TEXT NOT NULL,
                        back TEXT NOT NULL,
                        sourceTimestampMs INTEGER,
                        isAiGenerated INTEGER NOT NULL,
                        mastered INTEGER NOT NULL,
                        createdAtMs INTEGER NOT NULL,
                        FOREIGN KEY(mediaId) REFERENCES media_items(id) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_flashcards_mediaId ON flashcards(mediaId)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS quizzes (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        mediaId TEXT NOT NULL,
                        title TEXT NOT NULL,
                        isAiGenerated INTEGER NOT NULL,
                        lastScore INTEGER NOT NULL,
                        totalQuestions INTEGER NOT NULL,
                        createdAtMs INTEGER NOT NULL,
                        FOREIGN KEY(mediaId) REFERENCES media_items(id) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_quizzes_mediaId ON quizzes(mediaId)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS quiz_questions (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        quizId INTEGER NOT NULL,
                        question TEXT NOT NULL,
                        optionsJson TEXT NOT NULL,
                        correctIndex INTEGER NOT NULL,
                        explanation TEXT NOT NULL,
                        timestampMs INTEGER,
                        FOREIGN KEY(quizId) REFERENCES quizzes(id) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_quiz_questions_quizId ON quiz_questions(quizId)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS vault_items (
                        id TEXT NOT NULL,
                        displayName TEXT NOT NULL,
                        originalMimeType TEXT NOT NULL,
                        mediaType TEXT NOT NULL,
                        sizeBytes INTEGER NOT NULL,
                        durationMs INTEGER NOT NULL,
                        encryptedFilePath TEXT NOT NULL,
                        sha256Hex TEXT NOT NULL,
                        importedAtMs INTEGER NOT NULL,
                        lastAccessedAtMs INTEGER NOT NULL,
                        PRIMARY KEY(id)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_vault_items_mediaType ON vault_items(mediaType)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_vault_items_importedAtMs ON vault_items(importedAtMs)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS personalization_profiles (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        name TEXT NOT NULL,
                        accentPresetName TEXT NOT NULL,
                        customAccentArgb INTEGER NOT NULL,
                        useDynamicColor INTEGER NOT NULL,
                        densityMode TEXT NOT NULL,
                        fontScaleMultiplier REAL NOT NULL,
                        reducedMotion INTEGER NOT NULL,
                        defaultVideoSpeed REAL NOT NULL,
                        defaultAspectRatioName TEXT NOT NULL,
                        autoNextEnabled INTEGER NOT NULL,
                        seekIntervalSec INTEGER NOT NULL,
                        subtitleLanguage TEXT NOT NULL,
                        preferredAudioLanguage TEXT NOT NULL,
                        isBuiltIn INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS network_servers (
                        id TEXT NOT NULL,
                        name TEXT NOT NULL,
                        host TEXT NOT NULL,
                        port INTEGER NOT NULL,
                        shareName TEXT NOT NULL,
                        domain TEXT NOT NULL,
                        username TEXT NOT NULL,
                        authType TEXT NOT NULL,
                        encryptedSecretBase64 TEXT NOT NULL,
                        lastConnectedAtMs INTEGER NOT NULL,
                        lastStatusMessage TEXT NOT NULL,
                        createdAtMs INTEGER NOT NULL,
                        PRIMARY KEY(id)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_network_servers_host ON network_servers(host)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS network_locations (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        serverId TEXT NOT NULL,
                        shareName TEXT NOT NULL,
                        remotePath TEXT NOT NULL,
                        label TEXT NOT NULL,
                        isFavorite INTEGER NOT NULL,
                        lastVisitedAtMs INTEGER NOT NULL,
                        FOREIGN KEY(serverId) REFERENCES network_servers(id) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_network_locations_serverId ON network_locations(serverId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_network_locations_isFavorite ON network_locations(isFavorite)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS network_stream_history (
                        id TEXT NOT NULL,
                        title TEXT NOT NULL,
                        url TEXT NOT NULL,
                        protocol TEXT NOT NULL,
                        customHeadersSummary TEXT NOT NULL,
                        encryptedHeadersBase64 TEXT NOT NULL,
                        allowInsecureHttp INTEGER NOT NULL,
                        isFavorite INTEGER NOT NULL,
                        lastPlayedAtMs INTEGER NOT NULL,
                        lastPositionMs INTEGER NOT NULL,
                        playCount INTEGER NOT NULL,
                        PRIMARY KEY(id)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_network_stream_history_lastPlayedAtMs ON network_stream_history(lastPlayedAtMs)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_network_stream_history_isFavorite ON network_stream_history(isFavorite)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS continuity_devices (
                        deviceId TEXT NOT NULL,
                        deviceName TEXT NOT NULL,
                        platform TEXT NOT NULL,
                        appVersion TEXT NOT NULL,
                        capabilitiesCsv TEXT NOT NULL,
                        status TEXT NOT NULL,
                        lastSeenAtMs INTEGER NOT NULL,
                        isCurrentDevice INTEGER NOT NULL,
                        PRIMARY KEY(deviceId)
                    )
                    """.trimIndent()
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS playback_sync_cache (
                        mediaFingerprint TEXT NOT NULL,
                        title TEXT NOT NULL,
                        artist TEXT NOT NULL,
                        album TEXT NOT NULL,
                        mediaType TEXT NOT NULL,
                        durationMs INTEGER NOT NULL,
                        positionMs INTEGER NOT NULL,
                        completed INTEGER NOT NULL,
                        sourceDeviceId TEXT NOT NULL,
                        sourceDeviceName TEXT NOT NULL,
                        syncVersion INTEGER NOT NULL,
                        updatedAtMs INTEGER NOT NULL,
                        matchedLocalMediaId TEXT,
                        PRIMARY KEY(mediaFingerprint)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_playback_sync_cache_updatedAtMs ON playback_sync_cache(updatedAtMs)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_playback_sync_cache_matchedLocalMediaId ON playback_sync_cache(matchedLocalMediaId)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS sync_operations (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        entityType TEXT NOT NULL,
                        entityKey TEXT NOT NULL,
                        payloadJson TEXT NOT NULL,
                        operation TEXT NOT NULL,
                        retryCount INTEGER NOT NULL,
                        nextAttemptAtMs INTEGER NOT NULL,
                        lastError TEXT NOT NULL,
                        createdAtMs INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_sync_operations_nextAttemptAtMs ON sync_operations(nextAttemptAtMs)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS sync_conflicts (
                        id TEXT NOT NULL,
                        entityType TEXT NOT NULL,
                        entityKey TEXT NOT NULL,
                        mediaTitle TEXT NOT NULL,
                        localSummary TEXT NOT NULL,
                        remoteSummary TEXT NOT NULL,
                        localPositionMs INTEGER NOT NULL,
                        remotePositionMs INTEGER NOT NULL,
                        status TEXT NOT NULL,
                        sourceDeviceId TEXT NOT NULL,
                        updatedAtMs INTEGER NOT NULL,
                        PRIMARY KEY(id)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_sync_conflicts_status ON sync_conflicts(status)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_sync_conflicts_updatedAtMs ON sync_conflicts(updatedAtMs)")
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE media_items ADD COLUMN isTrashed INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE media_items ADD COLUMN trashedAtMs INTEGER NOT NULL DEFAULT 0")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_media_items_isTrashed ON media_items(isTrashed)")
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE INDEX IF NOT EXISTS index_media_items_type_isTrashed_title ON media_items(type, isTrashed, title)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_media_items_type_isTrashed_dateAddedSec ON media_items(type, isTrashed, dateAddedSec)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_media_items_uriString ON media_items(uriString)")

                db.execSQL(
                    "CREATE VIRTUAL TABLE IF NOT EXISTS `media_items_fts` USING FTS4(" +
                        "`title` TEXT NOT NULL, `artist` TEXT NOT NULL, `album` TEXT NOT NULL, " +
                        "`genre` TEXT NOT NULL, `folderName` TEXT NOT NULL, content=`media_items`)"
                )
                db.execSQL("INSERT INTO `media_items_fts`(`media_items_fts`) VALUES('rebuild')")
                db.execSQL(
                    "CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_media_items_fts_BEFORE_UPDATE " +
                        "BEFORE UPDATE ON `media_items` BEGIN " +
                        "DELETE FROM `media_items_fts` WHERE `docid`=OLD.`rowid`; END"
                )
                db.execSQL(
                    "CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_media_items_fts_BEFORE_DELETE " +
                        "BEFORE DELETE ON `media_items` BEGIN " +
                        "DELETE FROM `media_items_fts` WHERE `docid`=OLD.`rowid`; END"
                )
                db.execSQL(
                    "CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_media_items_fts_AFTER_UPDATE " +
                        "AFTER UPDATE ON `media_items` BEGIN " +
                        "INSERT INTO `media_items_fts`(`docid`, `title`, `artist`, `album`, `genre`, `folderName`) " +
                        "VALUES (NEW.`rowid`, NEW.`title`, NEW.`artist`, NEW.`album`, NEW.`genre`, NEW.`folderName`); END"
                )
                db.execSQL(
                    "CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_media_items_fts_AFTER_INSERT " +
                        "AFTER INSERT ON `media_items` BEGIN " +
                        "INSERT INTO `media_items_fts`(`docid`, `title`, `artist`, `album`, `genre`, `folderName`) " +
                        "VALUES (NEW.`rowid`, NEW.`title`, NEW.`artist`, NEW.`album`, NEW.`genre`, NEW.`folderName`); END"
                )
            }
        }
    }
}
