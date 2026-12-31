package com.playvo.player.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.playvo.player.data.local.entity.EqualizerPresetEntity
import com.playvo.player.data.local.entity.LyricsEntity
import com.playvo.player.data.local.entity.MediaPlaybackSettingsEntity
import com.playvo.player.data.local.entity.MusicStatisticsEntity
import com.playvo.player.data.local.entity.PlaybackBookmarkEntity
import com.playvo.player.data.local.entity.PlaybackProfileEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface EqualizerPresetDao {
    @Query("SELECT * FROM equalizer_presets ORDER BY isBuiltIn DESC, id ASC")
    fun observeAllPresets(): Flow<List<EqualizerPresetEntity>>

    @Query("SELECT * FROM equalizer_presets ORDER BY isBuiltIn DESC, id ASC")
    suspend fun getAllSnapshot(): List<EqualizerPresetEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPreset(preset: EqualizerPresetEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(presets: List<EqualizerPresetEntity>)

    @Query("DELETE FROM equalizer_presets WHERE id = :presetId AND isBuiltIn = 0")
    suspend fun deleteCustomPreset(presetId: Long)
}

@Dao
interface PlaybackBookmarkDao {
    @Query("SELECT * FROM playback_bookmarks WHERE mediaId = :mediaId ORDER BY timestampMs ASC")
    fun observeBookmarksForMedia(mediaId: String): Flow<List<PlaybackBookmarkEntity>>

    @Query("SELECT * FROM playback_bookmarks ORDER BY createdAtMs DESC LIMIT 100")
    fun observeAllBookmarks(): Flow<List<PlaybackBookmarkEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBookmark(bookmark: PlaybackBookmarkEntity): Long

    @Update
    suspend fun updateBookmark(bookmark: PlaybackBookmarkEntity)

    @Query("DELETE FROM playback_bookmarks WHERE id = :bookmarkId")
    suspend fun deleteBookmark(bookmarkId: Long)
}

@Dao
interface PlaybackProfileDao {
    @Query("SELECT * FROM playback_profiles ORDER BY isBuiltIn DESC, id ASC")
    fun observeAllProfiles(): Flow<List<PlaybackProfileEntity>>

    @Query("SELECT * FROM playback_profiles ORDER BY isBuiltIn DESC, id ASC")
    suspend fun getAllSnapshot(): List<PlaybackProfileEntity>

    @Query("SELECT * FROM playback_profiles WHERE id = :profileId LIMIT 1")
    suspend fun getById(profileId: Long): PlaybackProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProfile(profile: PlaybackProfileEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(profiles: List<PlaybackProfileEntity>)

    @Query("DELETE FROM playback_profiles WHERE id = :profileId AND isBuiltIn = 0")
    suspend fun deleteCustomProfile(profileId: Long)
}

@Dao
interface LyricsDao {
    @Query("SELECT * FROM lyrics_cache WHERE mediaId = :mediaId LIMIT 1")
    fun observeLyrics(mediaId: String): Flow<LyricsEntity?>

    @Query("SELECT * FROM lyrics_cache WHERE mediaId = :mediaId LIMIT 1")
    suspend fun getLyrics(mediaId: String): LyricsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLyrics(entity: LyricsEntity)

    @Query("DELETE FROM lyrics_cache WHERE mediaId = :mediaId")
    suspend fun deleteLyrics(mediaId: String)
}

@Dao
interface MusicStatisticsDao {
    @Query("SELECT * FROM music_statistics WHERE mediaId = :mediaId LIMIT 1")
    fun observeStats(mediaId: String): Flow<MusicStatisticsEntity?>

    @Query("SELECT * FROM music_statistics ORDER BY playCount DESC, totalListenMs DESC LIMIT :limit")
    fun observeTopPlayedStats(limit: Int = 50): Flow<List<MusicStatisticsEntity>>

    @Query("SELECT * FROM music_statistics WHERE mediaId = :mediaId LIMIT 1")
    suspend fun getStats(mediaId: String): MusicStatisticsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertStats(entity: MusicStatisticsEntity)
}

@Dao
interface MediaPlaybackSettingsDao {
    @Query("SELECT * FROM media_playback_settings WHERE mediaId = :mediaId LIMIT 1")
    fun observeSettings(mediaId: String): Flow<MediaPlaybackSettingsEntity?>

    @Query("SELECT * FROM media_playback_settings WHERE mediaId = :mediaId LIMIT 1")
    suspend fun getSettings(mediaId: String): MediaPlaybackSettingsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSettings(entity: MediaPlaybackSettingsEntity)
}
