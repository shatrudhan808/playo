package com.playvo.player.domain.model

enum class DeviceTransportType(val label: String) {
    CHROMECAST("Chromecast"),
    DLNA("DLNA / UPnP"),
    SMB("SMB / NAS"),
    NETWORK_STREAM("Network Stream"),
    MEDIAX_CONTINUITY("Playo Continuity")
}

enum class DeviceConnectionState(val label: String) {
    DISCOVERING("Discovering"),
    AVAILABLE("Available"),
    CONNECTING("Connecting"),
    CONNECTED("Connected"),
    ERROR("Error"),
    UNAVAILABLE("Unavailable")
}

data class ConnectedDeviceUiModel(
    val id: String,
    val name: String,
    val subtitle: String,
    val transport: DeviceTransportType,
    val state: DeviceConnectionState,
    val hostAddress: String = "",
    val port: Int = 0,
    val capabilities: List<String> = emptyList(),
    val lastSeenMs: Long = 0L,
    val isActiveSession: Boolean = false
)

enum class CastCompatibilityStatus {
    COMPATIBLE,
    REQUIRES_LOCAL_PROXY,
    UNSUPPORTED_FORMAT,
    BLOCKED_PRIVATE_VAULT
}

data class CastCompatibilityReport(
    val status: CastCompatibilityStatus,
    val reason: String,
    val resolvedMimeType: String,
    val supportsVideo: Boolean
)

data class CastRouteInfo(
    val routeId: String,
    val name: String,
    val description: String,
    val isConnected: Boolean,
    val isConnecting: Boolean,
    val supportsVideo: Boolean = true
)

data class CastSessionStatus(
    val isCasting: Boolean = false,
    val deviceName: String = "",
    val routeId: String = "",
    val activeMediaId: String? = null,
    val activeMediaTitle: String = "",
    val activeMediaSubtitle: String = "",
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val volume: Float = 1f,
    val isMuted: Boolean = false,
    val compatibilityNote: String? = null,
    val errorMessage: String? = null
)

data class DlnaDeviceModel(
    val udn: String,
    val friendlyName: String,
    val manufacturer: String,
    val modelName: String,
    val locationUrl: String,
    val avTransportControlUrl: String,
    val renderingControlUrl: String?,
    val hostAddress: String,
    val isReachable: Boolean = true,
    val supportsSeek: Boolean = true,
    val supportsVolume: Boolean = true,
    val lastSeenMs: Long = System.currentTimeMillis()
)

data class DlnaPlaybackStatus(
    val device: DlnaDeviceModel? = null,
    val currentTitle: String = "",
    val currentUri: String = "",
    val isPlaying: Boolean = false,
    val transportState: String = "STOPPED",
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val volumePercent: Int = 50,
    val isMuted: Boolean = false,
    val errorMessage: String? = null
)

enum class SmbAuthType(val label: String) {
    GUEST("Guest"),
    CREDENTIALS("Username & Password")
}

data class NetworkServerModel(
    val id: String,
    val name: String,
    val host: String,
    val port: Int = 445,
    val shareName: String = "",
    val domain: String = "",
    val username: String = "",
    val authType: SmbAuthType = SmbAuthType.CREDENTIALS,
    val minSmbProtocol: String = "SMB 2.0.2",
    val maxSmbProtocol: String = "SMB 3.1.1",
    val hasStoredCredentials: Boolean = false,
    val lastConnectedAtMs: Long = 0L,
    val lastStatusMessage: String = ""
)

data class SmbEntryModel(
    val serverId: String,
    val shareName: String,
    val path: String,
    val name: String,
    val isDirectory: Boolean,
    val sizeBytes: Long = 0L,
    val modifiedAtMs: Long = 0L,
    val mimeType: String = "",
    val isMediaFile: Boolean = false
)

data class NetworkLocationModel(
    val id: Long = 0L,
    val serverId: String,
    val shareName: String,
    val remotePath: String,
    val label: String,
    val isFavorite: Boolean = false,
    val lastVisitedAtMs: Long = 0L
)

enum class StreamProtocol(val label: String) {
    HTTPS("HTTPS"),
    HTTP("HTTP"),
    HLS("HLS (.m3u8)"),
    DASH("DASH (.mpd)"),
    RTSP("RTSP")
}

data class StreamValidationResult(
    val isValid: Boolean,
    val normalizedUrl: String,
    val sanitizedDisplayUrl: String,
    val protocol: StreamProtocol,
    val warnings: List<String> = emptyList(),
    val requiresHttpOptIn: Boolean = false,
    val errorMessage: String? = null
)

data class NetworkStreamModel(
    val id: String,
    val title: String,
    val url: String,
    val protocol: StreamProtocol,
    val customHeadersSummary: String = "",
    val allowInsecureHttp: Boolean = false,
    val isFavorite: Boolean = false,
    val lastPlayedAtMs: Long = 0L,
    val lastPositionMs: Long = 0L,
    val playCount: Int = 0
)

data class AndroidAutoSettings(
    val enabled: Boolean = true,
    val browseTreeShowRecent: Boolean = true,
    val browseTreeShowFavorites: Boolean = true,
    val browseTreeShowPlaylists: Boolean = true,
    val showArtworkInCar: Boolean = true,
    val resumeOnConnect: Boolean = true,
    val voiceSearchEnabled: Boolean = true
)

enum class ConflictPolicy(val label: String) {
    ASK_USER("Ask Before Overwriting"),
    KEEP_LATEST("Keep Most Recent"),
    PREFER_LOCAL("Prefer This Device"),
    PREFER_CLOUD("Prefer Cloud Copy")
}

enum class SyncConflictStatus {
    OPEN,
    RESOLVED_LOCAL,
    RESOLVED_REMOTE,
    MERGED
}

enum class SyncEntityType(val label: String) {
    PLAYBACK("Playback Position"),
    PLAYLIST("Playlist"),
    BOOKMARK("Bookmark"),
    NOTE("Study Note")
}

data class ContinuityAccountState(
    val isSignedIn: Boolean = false,
    val uid: String? = null,
    val displayName: String = "",
    val email: String = "",
    val photoUrl: String? = null,
    val isBusy: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

data class ContinuityDeviceModel(
    val deviceId: String,
    val deviceName: String,
    val platform: String = "ANDROID",
    val appVersion: String = "1.0",
    val capabilities: List<String> = emptyList(),
    val status: String = "ACTIVE",
    val lastSeenMs: Long = 0L,
    val isCurrentDevice: Boolean = false
)

data class ContinuityPrefsModel(
    val syncPositions: Boolean = true,
    val syncPlaylists: Boolean = true,
    val syncBookmarks: Boolean = true,
    val syncNotes: Boolean = false,
    val syncPreferences: Boolean = true,
    val conflictPolicy: ConflictPolicy = ConflictPolicy.ASK_USER,
    val wifiOnly: Boolean = true,
    val lastSyncedAtMs: Long = 0L
)

data class SyncConflictModel(
    val id: String,
    val entityType: SyncEntityType,
    val entityKey: String,
    val mediaTitle: String,
    val localSummary: String,
    val remoteSummary: String,
    val localPositionMs: Long,
    val remotePositionMs: Long,
    val status: SyncConflictStatus,
    val sourceDeviceId: String,
    val updatedAtMs: Long
)

data class PendingSyncOperationModel(
    val id: Long,
    val entityType: SyncEntityType,
    val entityKey: String,
    val operation: String,
    val retryCount: Int,
    val lastError: String,
    val createdAtMs: Long
)

data class PlaybackSyncSummary(
    val mediaFingerprint: String,
    val title: String,
    val artist: String,
    val mediaType: MediaType,
    val positionMs: Long,
    val durationMs: Long,
    val completed: Boolean,
    val sourceDeviceName: String,
    val updatedAtMs: Long,
    val matchedLocalMediaId: String? = null
)

data class NetworkDiagnosticsSnapshot(
    val hasActiveNetwork: Boolean = false,
    val isWifiConnected: Boolean = false,
    val wifiIpAddress: String = "Unavailable",
    val multicastSupported: Boolean = false,
    val localProxyRunning: Boolean = false,
    val localProxyPort: Int = 0,
    val castAvailableCount: Int = 0,
    val dlnaAvailableCount: Int = 0,
    val smbServerCount: Int = 0,
    val pendingSyncCount: Int = 0,
    val openConflictCount: Int = 0,
    val lastErrorSummary: String? = null,
    val checkedAtMs: Long = System.currentTimeMillis()
)
