package com.playvo.player.domain.repository

import android.app.Activity
import com.playvo.player.domain.model.CastCompatibilityReport
import com.playvo.player.domain.model.CastRouteInfo
import com.playvo.player.domain.model.CastSessionStatus
import com.playvo.player.domain.model.ConflictPolicy
import com.playvo.player.domain.model.ContinuityAccountState
import com.playvo.player.domain.model.ContinuityDeviceModel
import com.playvo.player.domain.model.ContinuityPrefsModel
import com.playvo.player.domain.model.DlnaDeviceModel
import com.playvo.player.domain.model.DlnaPlaybackStatus
import com.playvo.player.domain.model.MediaItemModel
import com.playvo.player.domain.model.NetworkDiagnosticsSnapshot
import com.playvo.player.domain.model.NetworkLocationModel
import com.playvo.player.domain.model.NetworkServerModel
import com.playvo.player.domain.model.NetworkStreamModel
import com.playvo.player.domain.model.PendingSyncOperationModel
import com.playvo.player.domain.model.PlaybackSyncSummary
import com.playvo.player.domain.model.SmbAuthType
import com.playvo.player.domain.model.SmbEntryModel
import com.playvo.player.domain.model.StreamValidationResult
import com.playvo.player.domain.model.SyncConflictModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

interface CastRepository {
    val routes: StateFlow<List<CastRouteInfo>>
    val sessionStatus: StateFlow<CastSessionStatus>
    val isProxyRunning: StateFlow<Boolean>
    val proxyPort: StateFlow<Int>

    fun startDiscovery()
    fun stopDiscovery()
    fun connectToRoute(routeId: String): Result<Unit>
    fun disconnectCast()
    fun checkCompatibility(item: MediaItemModel): CastCompatibilityReport
    suspend fun castMediaItem(item: MediaItemModel, queue: List<MediaItemModel> = listOf(item), startPositionMs: Long = 0L): Result<Unit>
    fun togglePlayPause()
    fun seekTo(positionMs: Long)
    fun skipNext()
    fun skipPrevious()
    fun setVolume(volume: Float)
    fun toggleMute()
    fun stopCastingAndHandoffLocal(): Long
}

interface DlnaRepository {
    val devices: StateFlow<List<DlnaDeviceModel>>
    val isScanning: StateFlow<Boolean>
    val playbackStatus: StateFlow<DlnaPlaybackStatus>
    val lastDiscoveryError: StateFlow<String?>

    suspend fun scanDevices(timeoutMs: Long = 3_500L): Result<List<DlnaDeviceModel>>
    suspend fun selectDevice(udn: String): Result<DlnaDeviceModel>
    suspend fun castMediaToDevice(udn: String, item: MediaItemModel): Result<Unit>
    suspend fun play(): Result<Unit>
    suspend fun pause(): Result<Unit>
    suspend fun stop(): Result<Unit>
    suspend fun seekTo(positionMs: Long): Result<Unit>
    suspend fun setVolumePercent(volume: Int): Result<Unit>
    suspend fun refreshStatus(): Result<DlnaPlaybackStatus>
    fun disconnect()
}

interface SmbRepository {
    fun observeServers(): Flow<List<NetworkServerModel>>
    fun observeLocations(serverId: String? = null): Flow<List<NetworkLocationModel>>
    suspend fun getServer(serverId: String): NetworkServerModel?
    suspend fun testConnection(
        host: String,
        port: Int,
        shareName: String,
        domain: String,
        username: String,
        password: String,
        authType: SmbAuthType
    ): Result<List<String>>

    suspend fun saveServer(
        id: String?,
        name: String,
        host: String,
        port: Int,
        shareName: String,
        domain: String,
        username: String,
        password: String?,
        authType: SmbAuthType
    ): Result<NetworkServerModel>

    suspend fun deleteServer(serverId: String)
    suspend fun listShares(serverId: String): Result<List<String>>
    suspend fun listDirectory(serverId: String, shareName: String, remotePath: String): Result<List<SmbEntryModel>>
    suspend fun toggleFavoriteLocation(serverId: String, shareName: String, remotePath: String, label: String)
    suspend fun recordVisitedLocation(serverId: String, shareName: String, remotePath: String, label: String)
    suspend fun buildPlaybackMediaItem(serverId: String, shareName: String, entry: SmbEntryModel): Result<MediaItemModel>
}

interface NetworkStreamRepository {
    fun observeStreams(): Flow<List<NetworkStreamModel>>
    fun validateStreamUrl(rawUrl: String, allowInsecureHttp: Boolean): StreamValidationResult
    suspend fun addOrUpdateStream(
        title: String,
        rawUrl: String,
        headersRaw: String,
        allowInsecureHttp: Boolean
    ): Result<NetworkStreamModel>

    suspend fun toggleFavorite(streamId: String)
    suspend fun deleteStream(streamId: String)
    suspend fun clearHistory()
    suspend fun recordPlayed(streamId: String, positionMs: Long)
    fun toPlayableMediaItem(stream: NetworkStreamModel): MediaItemModel
    suspend fun resolveHeadersForUri(uriString: String): Map<String, String>
}

interface ContinuityRepository {
    val accountState: StateFlow<ContinuityAccountState>
    fun observeDevices(): Flow<List<ContinuityDeviceModel>>
    fun observePlaybackSyncRecords(): Flow<List<PlaybackSyncSummary>>
    fun observeOpenConflicts(): Flow<List<SyncConflictModel>>
    fun observePendingOperations(): Flow<List<PendingSyncOperationModel>>
    fun observeContinuityPrefs(): Flow<ContinuityPrefsModel>

    suspend fun tryAutoSignIn(): Result<ContinuityAccountState>
    suspend fun signInWithGoogle(activity: Activity): Result<ContinuityAccountState>
    suspend fun signOut()
    suspend fun deleteAccountData(): Result<Unit>

    suspend fun registerOrHeartbeatCurrentDevice(customName: String? = null): Result<ContinuityDeviceModel>
    suspend fun renameDevice(deviceId: String, newName: String): Result<Unit>
    suspend fun revokeDevice(deviceId: String): Result<Unit>

    suspend fun syncNow(): Result<Int>
    suspend fun queuePlaybackPositionSync(item: MediaItemModel, positionMs: Long, completed: Boolean)
    suspend fun updateContinuityPrefs(
        syncPositions: Boolean? = null,
        syncPlaylists: Boolean? = null,
        syncBookmarks: Boolean? = null,
        syncNotes: Boolean? = null,
        syncPreferences: Boolean? = null,
        conflictPolicy: ConflictPolicy? = null,
        wifiOnly: Boolean? = null
    ): Result<Unit>

    suspend fun resolveConflict(conflictId: String, useLocal: Boolean): Result<Unit>
    suspend fun resumeFromSyncedRecord(fingerprint: String): Result<MediaItemModel>
    suspend fun getDiagnosticsSnapshot(): NetworkDiagnosticsSnapshot
}
