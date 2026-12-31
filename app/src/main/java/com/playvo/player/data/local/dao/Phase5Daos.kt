package com.playvo.player.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.playvo.player.data.local.entity.DeviceRegistrationEntity
import com.playvo.player.data.local.entity.NetworkLocationEntity
import com.playvo.player.data.local.entity.NetworkServerEntity
import com.playvo.player.data.local.entity.NetworkStreamHistoryEntity
import com.playvo.player.data.local.entity.PlaybackSyncEntity
import com.playvo.player.data.local.entity.SyncConflictEntity
import com.playvo.player.data.local.entity.SyncOperationEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ConnectivityDao {

    @Query("SELECT * FROM network_servers ORDER BY lastConnectedAtMs DESC, name ASC")
    fun observeServers(): Flow<List<NetworkServerEntity>>

    @Query("SELECT * FROM network_servers WHERE id = :id LIMIT 1")
    suspend fun getServerById(id: String): NetworkServerEntity?

    @Query("SELECT COUNT(*) FROM network_servers")
    suspend fun countServers(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertServer(server: NetworkServerEntity)

    @Query("DELETE FROM network_servers WHERE id = :id")
    suspend fun deleteServer(id: String)

    @Query(
        "SELECT * FROM network_locations " +
            "WHERE (:serverId IS NULL OR serverId = :serverId) " +
            "ORDER BY isFavorite DESC, lastVisitedAtMs DESC"
    )
    fun observeLocations(serverId: String?): Flow<List<NetworkLocationEntity>>

    @Query(
        "SELECT * FROM network_locations " +
            "WHERE serverId = :serverId AND shareName = :shareName AND remotePath = :remotePath LIMIT 1"
    )
    suspend fun findLocation(serverId: String, shareName: String, remotePath: String): NetworkLocationEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLocation(location: NetworkLocationEntity): Long

    @Query("SELECT * FROM network_stream_history ORDER BY isFavorite DESC, lastPlayedAtMs DESC")
    fun observeStreams(): Flow<List<NetworkStreamHistoryEntity>>

    @Query("SELECT * FROM network_stream_history WHERE id = :id LIMIT 1")
    suspend fun getStreamById(id: String): NetworkStreamHistoryEntity?

    @Query("SELECT * FROM network_stream_history WHERE url = :url LIMIT 1")
    suspend fun getStreamByUrl(url: String): NetworkStreamHistoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertStream(stream: NetworkStreamHistoryEntity)

    @Query("DELETE FROM network_stream_history WHERE id = :id")
    suspend fun deleteStream(id: String)

    @Query("DELETE FROM network_stream_history WHERE isFavorite = 0")
    suspend fun clearNonFavoriteStreams()
}

@Dao
interface ContinuityDao {

    @Query("SELECT * FROM continuity_devices ORDER BY isCurrentDevice DESC, lastSeenAtMs DESC")
    fun observeDevices(): Flow<List<DeviceRegistrationEntity>>

    @Query("SELECT * FROM continuity_devices WHERE deviceId = :deviceId LIMIT 1")
    suspend fun getDeviceById(deviceId: String): DeviceRegistrationEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDevices(devices: List<DeviceRegistrationEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDevice(device: DeviceRegistrationEntity)

    @Query("DELETE FROM continuity_devices WHERE deviceId = :deviceId")
    suspend fun deleteDevice(deviceId: String)

    @Query("DELETE FROM continuity_devices")
    suspend fun clearDevices()

    @Query("SELECT * FROM playback_sync_cache ORDER BY updatedAtMs DESC")
    fun observePlaybackSyncRecords(): Flow<List<PlaybackSyncEntity>>

    @Query("SELECT * FROM playback_sync_cache WHERE mediaFingerprint = :fingerprint LIMIT 1")
    suspend fun getPlaybackSyncRecord(fingerprint: String): PlaybackSyncEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlaybackSyncRecord(record: PlaybackSyncEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlaybackSyncRecords(records: List<PlaybackSyncEntity>)

    @Query("DELETE FROM playback_sync_cache")
    suspend fun clearPlaybackSyncCache()

    @Query("SELECT * FROM sync_operations ORDER BY createdAtMs ASC")
    fun observePendingOperations(): Flow<List<SyncOperationEntity>>

    @Query("SELECT * FROM sync_operations WHERE nextAttemptAtMs <= :nowMs ORDER BY createdAtMs ASC LIMIT 40")
    suspend fun getDueOperations(nowMs: Long): List<SyncOperationEntity>

    @Query("SELECT COUNT(*) FROM sync_operations")
    suspend fun countPendingOperations(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun enqueueOperation(op: SyncOperationEntity): Long

    @Query(
        "UPDATE sync_operations SET retryCount = :retryCount, nextAttemptAtMs = :nextAttemptAtMs, lastError = :lastError " +
            "WHERE id = :id"
    )
    suspend fun updateOperationBackoff(id: Long, retryCount: Int, nextAttemptAtMs: Long, lastError: String)

    @Query("DELETE FROM sync_operations WHERE id = :id")
    suspend fun deleteOperation(id: Long)

    @Query("DELETE FROM sync_operations")
    suspend fun clearOperations()

    @Query("SELECT * FROM sync_conflicts WHERE status = 'OPEN' ORDER BY updatedAtMs DESC")
    fun observeOpenConflicts(): Flow<List<SyncConflictEntity>>

    @Query("SELECT COUNT(*) FROM sync_conflicts WHERE status = 'OPEN'")
    suspend fun countOpenConflicts(): Int

    @Query("SELECT * FROM sync_conflicts WHERE id = :conflictId LIMIT 1")
    suspend fun getConflict(conflictId: String): SyncConflictEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertConflicts(conflicts: List<SyncConflictEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertConflict(conflict: SyncConflictEntity)

    @Query("DELETE FROM sync_conflicts WHERE id = :conflictId")
    suspend fun deleteConflict(conflictId: String)

    @Query("DELETE FROM sync_conflicts")
    suspend fun clearConflicts()
}
