package com.playvo.player.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.playvo.player.domain.model.NetworkLocationModel
import com.playvo.player.domain.model.NetworkServerModel
import com.playvo.player.domain.model.NetworkStreamModel
import com.playvo.player.domain.model.SmbAuthType
import com.playvo.player.domain.model.StreamProtocol

@Entity(
    tableName = "network_servers",
    indices = [Index("host")]
)
data class NetworkServerEntity(
    @PrimaryKey val id: String,
    val name: String,
    val host: String,
    val port: Int,
    val shareName: String,
    val domain: String,
    val username: String,
    val authType: String,
    val encryptedSecretBase64: String,
    val lastConnectedAtMs: Long = 0L,
    val lastStatusMessage: String = "",
    val createdAtMs: Long = System.currentTimeMillis()
) {
    fun toDomain(): NetworkServerModel = NetworkServerModel(
        id = id,
        name = name,
        host = host,
        port = port,
        shareName = shareName,
        domain = domain,
        username = username,
        authType = enumValues<SmbAuthType>().firstOrNull { it.name == authType } ?: SmbAuthType.CREDENTIALS,
        hasStoredCredentials = encryptedSecretBase64.isNotBlank(),
        lastConnectedAtMs = lastConnectedAtMs,
        lastStatusMessage = lastStatusMessage
    )
}

@Entity(
    tableName = "network_locations",
    foreignKeys = [
        ForeignKey(
            entity = NetworkServerEntity::class,
            parentColumns = ["id"],
            childColumns = ["serverId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("serverId"), Index("isFavorite")]
)
data class NetworkLocationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val serverId: String,
    val shareName: String,
    val remotePath: String,
    val label: String,
    val isFavorite: Boolean = false,
    val lastVisitedAtMs: Long = System.currentTimeMillis()
) {
    fun toDomain(): NetworkLocationModel = NetworkLocationModel(
        id = id,
        serverId = serverId,
        shareName = shareName,
        remotePath = remotePath,
        label = label,
        isFavorite = isFavorite,
        lastVisitedAtMs = lastVisitedAtMs
    )
}

@Entity(
    tableName = "network_stream_history",
    indices = [Index("lastPlayedAtMs"), Index("isFavorite")]
)
data class NetworkStreamHistoryEntity(
    @PrimaryKey val id: String,
    val title: String,
    val url: String,
    val protocol: String,
    val customHeadersSummary: String = "",
    val encryptedHeadersBase64: String = "",
    val allowInsecureHttp: Boolean = false,
    val isFavorite: Boolean = false,
    val lastPlayedAtMs: Long = System.currentTimeMillis(),
    val lastPositionMs: Long = 0L,
    val playCount: Int = 0
) {
    fun toDomain(): NetworkStreamModel = NetworkStreamModel(
        id = id,
        title = title,
        url = url,
        protocol = enumValues<StreamProtocol>().firstOrNull { it.name == protocol } ?: StreamProtocol.HTTPS,
        customHeadersSummary = customHeadersSummary,
        allowInsecureHttp = allowInsecureHttp,
        isFavorite = isFavorite,
        lastPlayedAtMs = lastPlayedAtMs,
        lastPositionMs = lastPositionMs,
        playCount = playCount
    )
}

@Entity(tableName = "continuity_devices")
data class DeviceRegistrationEntity(
    @PrimaryKey val deviceId: String,
    val deviceName: String,
    val platform: String = "ANDROID",
    val appVersion: String = "1.0",
    val capabilitiesCsv: String = "",
    val status: String = "ACTIVE",
    val lastSeenAtMs: Long = System.currentTimeMillis(),
    val isCurrentDevice: Boolean = false
)

@Entity(
    tableName = "playback_sync_cache",
    indices = [Index("updatedAtMs"), Index("matchedLocalMediaId")]
)
data class PlaybackSyncEntity(
    @PrimaryKey val mediaFingerprint: String,
    val title: String,
    val artist: String,
    val album: String,
    val mediaType: String,
    val durationMs: Long,
    val positionMs: Long,
    val completed: Boolean,
    val sourceDeviceId: String,
    val sourceDeviceName: String,
    val syncVersion: Int,
    val updatedAtMs: Long,
    val matchedLocalMediaId: String? = null
)

@Entity(
    tableName = "sync_operations",
    indices = [Index("nextAttemptAtMs")]
)
data class SyncOperationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val entityType: String,
    val entityKey: String,
    val payloadJson: String,
    val operation: String,
    val retryCount: Int = 0,
    val nextAttemptAtMs: Long = System.currentTimeMillis(),
    val lastError: String = "",
    val createdAtMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "sync_conflicts",
    indices = [Index("status"), Index("updatedAtMs")]
)
data class SyncConflictEntity(
    @PrimaryKey val id: String,
    val entityType: String,
    val entityKey: String,
    val mediaTitle: String,
    val localSummary: String,
    val remoteSummary: String,
    val localPositionMs: Long,
    val remotePositionMs: Long,
    val status: String = "OPEN",
    val sourceDeviceId: String,
    val updatedAtMs: Long
)
