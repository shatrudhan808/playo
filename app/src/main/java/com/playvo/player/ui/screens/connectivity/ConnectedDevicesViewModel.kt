package com.playvo.player.ui.screens.connectivity

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.playvo.player.domain.model.AndroidAutoSettings
import com.playvo.player.domain.model.ConnectedDeviceUiModel
import com.playvo.player.domain.model.DeviceConnectionState
import com.playvo.player.domain.model.DeviceTransportType
import com.playvo.player.domain.model.NetworkDiagnosticsSnapshot
import com.playvo.player.domain.repository.CastRepository
import com.playvo.player.domain.repository.ContinuityRepository
import com.playvo.player.domain.repository.DlnaRepository
import com.playvo.player.domain.repository.NetworkStreamRepository
import com.playvo.player.domain.repository.PreferencesRepository
import com.playvo.player.domain.repository.SmbRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ConnectedDevicesViewModel @Inject constructor(
    private val castRepository: CastRepository,
    private val dlnaRepository: DlnaRepository,
    private val smbRepository: SmbRepository,
    private val networkStreamRepository: NetworkStreamRepository,
    private val continuityRepository: ContinuityRepository,
    private val preferencesRepository: PreferencesRepository
) : ViewModel() {

    val localDiscoveryConsentGranted: StateFlow<Boolean> = preferencesRepository.preferences
        .map { it.localDiscoveryConsentGranted }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), false)

    val androidAutoSettings: StateFlow<AndroidAutoSettings> = preferencesRepository.preferences
        .map { it.androidAutoSettings }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), AndroidAutoSettings())

    val castSessionStatus = castRepository.sessionStatus
    val dlnaPlaybackStatus = dlnaRepository.playbackStatus
    val isScanningDlna = dlnaRepository.isScanning
    val continuityAccount = continuityRepository.accountState

    private val _diagnostics = MutableStateFlow(NetworkDiagnosticsSnapshot())
    val diagnostics: StateFlow<NetworkDiagnosticsSnapshot> = _diagnostics.asStateFlow()

    private val _feedback = MutableStateFlow<String?>(null)
    val feedback: StateFlow<String?> = _feedback.asStateFlow()

    val connectedDevices: StateFlow<List<ConnectedDeviceUiModel>> = combine(
        castRepository.routes,
        dlnaRepository.devices,
        smbRepository.observeServers(),
        networkStreamRepository.observeStreams(),
        continuityRepository.observeDevices()
    ) { castRoutes, dlnaDevices, smbServers, streams, contDevices ->
        buildList {
            castRoutes.forEach { route ->
                add(
                    ConnectedDeviceUiModel(
                        id = route.routeId,
                        name = route.name,
                        subtitle = route.description,
                        transport = DeviceTransportType.CHROMECAST,
                        state = when {
                            route.isConnected -> DeviceConnectionState.CONNECTED
                            route.isConnecting -> DeviceConnectionState.CONNECTING
                            else -> DeviceConnectionState.AVAILABLE
                        },
                        capabilities = listOfNotNull(
                            "Google Cast",
                            if (route.supportsVideo) "Video" else "Audio"
                        ),
                        isActiveSession = route.isConnected
                    )
                )
            }
            dlnaDevices.forEach { dev ->
                add(
                    ConnectedDeviceUiModel(
                        id = dev.udn,
                        name = dev.friendlyName,
                        subtitle = "${dev.manufacturer} ${dev.modelName}".trim(),
                        transport = DeviceTransportType.DLNA,
                        state = if (dev.isReachable) DeviceConnectionState.AVAILABLE else DeviceConnectionState.UNAVAILABLE,
                        hostAddress = dev.hostAddress,
                        capabilities = buildList {
                            add("UPnP AVTransport")
                            if (dev.supportsSeek) add("Seek")
                            if (dev.supportsVolume) add("Volume")
                        },
                        lastSeenMs = dev.lastSeenMs
                    )
                )
            }
            smbServers.forEach { srv ->
                add(
                    ConnectedDeviceUiModel(
                        id = srv.id,
                        name = srv.name,
                        subtitle = "${srv.host}:${srv.port} (${srv.shareName.ifBlank { "All Shares" }})",
                        transport = DeviceTransportType.SMB,
                        state = if (srv.lastConnectedAtMs > 0L) DeviceConnectionState.AVAILABLE else DeviceConnectionState.DISCOVERING,
                        hostAddress = srv.host,
                        port = srv.port,
                        capabilities = listOf(srv.minSmbProtocol, srv.maxSmbProtocol, srv.authType.label),
                        lastSeenMs = srv.lastConnectedAtMs
                    )
                )
            }
            streams.take(3).forEach { stream ->
                add(
                    ConnectedDeviceUiModel(
                        id = stream.id,
                        name = stream.title,
                        subtitle = "${stream.protocol.label} • ${stream.url}",
                        transport = DeviceTransportType.NETWORK_STREAM,
                        state = DeviceConnectionState.AVAILABLE,
                        capabilities = listOf(stream.protocol.label),
                        lastSeenMs = stream.lastPlayedAtMs
                    )
                )
            }
            contDevices.forEach { dev ->
                add(
                    ConnectedDeviceUiModel(
                        id = dev.deviceId,
                        name = dev.deviceName,
                        subtitle = if (dev.isCurrentDevice) "This device (${dev.status})" else "${dev.platform} • ${dev.status}",
                        transport = DeviceTransportType.MEDIAX_CONTINUITY,
                        state = if (dev.status == "ACTIVE") DeviceConnectionState.CONNECTED else DeviceConnectionState.UNAVAILABLE,
                        capabilities = dev.capabilities,
                        lastSeenMs = dev.lastSeenMs,
                        isActiveSession = dev.isCurrentDevice
                    )
                )
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    init {
        refreshDiagnostics()
    }

    fun grantLocalDiscoveryConsent() {
        viewModelScope.launch {
            preferencesRepository.setLocalDiscoveryConsentGranted(true)
            scanLocalDevices()
        }
    }

    fun revokeLocalDiscoveryConsent() {
        viewModelScope.launch {
            castRepository.stopDiscovery()
            dlnaRepository.disconnect()
            preferencesRepository.setLocalDiscoveryConsentGranted(false)
            _feedback.value = "Local network discovery paused"
        }
    }

    fun scanLocalDevices() {
        viewModelScope.launch {
            if (!localDiscoveryConsentGranted.value) {
                _feedback.value = "Enable local network discovery consent first."
                return@launch
            }
            castRepository.startDiscovery()
            val dlnaRes = dlnaRepository.scanDevices()
            if (dlnaRes.isFailure) {
                _feedback.value = dlnaRes.exceptionOrNull()?.localizedMessage ?: "DLNA scan completed with warnings."
            }
            refreshDiagnostics()
        }
    }

    fun refreshDiagnostics() {
        viewModelScope.launch {
            _diagnostics.value = continuityRepository.getDiagnosticsSnapshot()
        }
    }

    fun updateAndroidAutoSettings(transform: (AndroidAutoSettings) -> AndroidAutoSettings) {
        viewModelScope.launch {
            val next = transform(androidAutoSettings.value)
            preferencesRepository.updateAndroidAutoSettings(next)
            _feedback.value = "Android Auto settings updated"
        }
    }

    fun consumeFeedback() {
        _feedback.value = null
    }

    override fun onCleared() {
        castRepository.stopDiscovery()
        super.onCleared()
    }
}
