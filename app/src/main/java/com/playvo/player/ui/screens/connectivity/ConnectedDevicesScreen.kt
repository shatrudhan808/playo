package com.playvo.player.ui.screens.connectivity

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Http
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.playvo.player.R
import com.playvo.player.domain.model.ConnectedDeviceUiModel
import com.playvo.player.domain.model.DeviceConnectionState
import com.playvo.player.domain.model.DeviceTransportType
import com.playvo.player.ui.components.EmptyState
import com.playvo.player.ui.components.MediaXTopBar
import com.playvo.player.ui.components.SectionHeader

@Composable
fun ConnectedDevicesScreen(
    onBackClick: () -> Unit,
    onOpenCastPicker: () -> Unit,
    onOpenCastSession: () -> Unit,
    onOpenDlnaBrowser: () -> Unit,
    onOpenDlnaPlayer: () -> Unit,
    onOpenAddNas: () -> Unit,
    onOpenNasDetails: (String) -> Unit,
    onOpenAddStream: () -> Unit,
    onOpenStreamHistory: () -> Unit,
    onOpenAndroidAuto: () -> Unit,
    onOpenContinuity: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    viewModel: ConnectedDevicesViewModel = hiltViewModel()
) {
    BackHandler(onBack = onBackClick)

    val devices by viewModel.connectedDevices.collectAsStateWithLifecycle()
    val consentGranted by viewModel.localDiscoveryConsentGranted.collectAsStateWithLifecycle()
    val castStatus by viewModel.castSessionStatus.collectAsStateWithLifecycle()
    val dlnaStatus by viewModel.dlnaPlaybackStatus.collectAsStateWithLifecycle()
    val isScanningDlna by viewModel.isScanningDlna.collectAsStateWithLifecycle()
    val feedback by viewModel.feedback.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    val hasNearbyPermission: () -> Boolean = {
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.NEARBY_WIFI_DEVICES) == PackageManager.PERMISSION_GRANTED
    }

    val nearbyPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) viewModel.grantLocalDiscoveryConsent() else viewModel.scanLocalDevices()
    }

    LaunchedEffect(feedback) {
        feedback?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.consumeFeedback()
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .testTag("connected_devices_screen")
        ) {
            MediaXTopBar(
                title = stringResource(R.string.connectivity_dashboard_title),
                subtitle = "${devices.size} discovered / configured targets",
                showBackButton = true,
                onBackClick = onBackClick,
                actions = {
                    IconButton(
                        onClick = onOpenDiagnostics,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("connected_devices_diagnostics_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.NetworkCheck,
                            contentDescription = "Connection diagnostics",
                            tint = MaterialTheme.colorScheme.secondary
                        )
                    }
                    IconButton(
                        onClick = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !consentGranted) {
                                nearbyPermissionLauncher.launch(Manifest.permission.NEARBY_WIFI_DEVICES)
                            } else {
                                viewModel.scanLocalDevices()
                            }
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("connected_devices_scan_button")
                    ) {
                        if (isScanningDlna) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Scan LAN devices",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .widthIn(max = 720.dp)
                    .align(Alignment.CenterHorizontally),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (!consentGranted) {
                    item {
                        LocalDiscoveryConsentCard(
                            onEnableDiscovery = {
                                if (hasNearbyPermission()) {
                                    viewModel.grantLocalDiscoveryConsent()
                                } else {
                                    nearbyPermissionLauncher.launch(Manifest.permission.NEARBY_WIFI_DEVICES)
                                }
                            }
                        )
                    }
                }

                if (castStatus.isCasting) {
                    item {
                        ActiveSessionBanner(
                            title = "Casting to ${castStatus.deviceName.ifBlank { "Receiver" }}",
                            subtitle = castStatus.activeMediaTitle.ifBlank { "Active Google Cast session" },
                            icon = Icons.Rounded.Cast,
                            onClick = onOpenCastSession,
                            testTag = "active_cast_banner"
                        )
                    }
                }

                if (dlnaStatus.device != null && dlnaStatus.transportState != "STOPPED") {
                    item {
                        ActiveSessionBanner(
                            title = "DLNA: ${dlnaStatus.device!!.friendlyName}",
                            subtitle = dlnaStatus.currentTitle.ifBlank { dlnaStatus.transportState },
                            icon = Icons.Rounded.Tv,
                            onClick = onOpenDlnaPlayer,
                            testTag = "active_dlna_banner"
                        )
                    }
                }

                item {
                    SectionHeader(title = "Ecosystem Quick Launch")
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(vertical = 4.dp)
                    ) {
                        item {
                            QuickProtocolTile("Chromecast", Icons.Rounded.Cast, onOpenCastPicker, "quick_cast")
                        }
                        item {
                            QuickProtocolTile("DLNA / UPnP", Icons.Rounded.Tv, onOpenDlnaBrowser, "quick_dlna")
                        }
                        item {
                            QuickProtocolTile("Add NAS", Icons.Rounded.Dns, onOpenAddNas, "quick_add_nas")
                        }
                        item {
                            QuickProtocolTile("Add Stream", Icons.Rounded.Http, onOpenAddStream, "quick_add_stream")
                        }
                        item {
                            QuickProtocolTile("Streams", Icons.Rounded.Router, onOpenStreamHistory, "quick_stream_history")
                        }
                        item {
                            QuickProtocolTile("Android Auto", Icons.Rounded.DirectionsCar, onOpenAndroidAuto, "quick_android_auto")
                        }
                        item {
                            QuickProtocolTile("Continuity", Icons.Rounded.CloudSync, onOpenContinuity, "quick_continuity")
                        }
                    }
                }

                item {
                    SectionHeader(title = "Discovered & Configured Targets")
                }

                if (devices.isEmpty()) {
                    item {
                        EmptyState(
                            title = "No external targets connected",
                            message = "Scan Wi-Fi for Chromecast & DLNA receivers, add an SMB NAS share, or sign in to Playo Continuity.",
                            icon = Icons.Rounded.Wifi,
                            primaryActionLabel = "Scan Local Network",
                            onPrimaryAction = { viewModel.grantLocalDiscoveryConsent() },
                            secondaryActionLabel = "Add SMB NAS Server",
                            onSecondaryAction = onOpenAddNas
                        )
                    }
                } else {
                    items(devices, key = { "${it.transport.name}_${it.id}" }) { device ->
                        ConnectedDeviceCard(
                            device = device,
                            onClick = {
                                when (device.transport) {
                                    DeviceTransportType.CHROMECAST ->
                                        if (device.isActiveSession) onOpenCastSession() else onOpenCastPicker()
                                    DeviceTransportType.DLNA -> onOpenDlnaBrowser()
                                    DeviceTransportType.SMB -> onOpenNasDetails(device.id)
                                    DeviceTransportType.NETWORK_STREAM -> onOpenStreamHistory()
                                    DeviceTransportType.MEDIAX_CONTINUITY -> onOpenContinuity()
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun LocalDiscoveryConsentCard(
    onEnableDiscovery: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f), RoundedCornerShape(20.dp))
            .testTag("lan_discovery_consent_card"),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Rounded.Wifi, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(
                    text = "Local Network Discovery Permission",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Text(
                text = "Playo only broadcasts SSDP and Cast discovery packets on your active Wi-Fi LAN after you opt in.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Button(
                onClick = onEnableDiscovery,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("grant_lan_discovery_button")
            ) {
                Text("Allow Local Network Discovery")
            }
        }
    }
}

@Composable
private fun ActiveSessionBanner(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .border(1.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(icon, contentDescription = title, tint = MaterialTheme.colorScheme.primary)
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text("Open", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun QuickProtocolTile(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        modifier = Modifier
            .width(116.dp)
            .clip(RoundedCornerShape(18.dp))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .minimumInteractiveComponentSize()
            .testTag(testTag),
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = label, tint = MaterialTheme.colorScheme.primary)
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ConnectedDeviceCard(
    device: ConnectedDeviceUiModel,
    onClick: () -> Unit
) {
    val icon = when (device.transport) {
        DeviceTransportType.CHROMECAST -> Icons.Rounded.Cast
        DeviceTransportType.DLNA -> Icons.Rounded.Tv
        DeviceTransportType.SMB -> Icons.Rounded.Dns
        DeviceTransportType.NETWORK_STREAM -> Icons.Rounded.Http
        DeviceTransportType.MEDIAX_CONTINUITY -> Icons.Rounded.CloudSync
    }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .minimumInteractiveComponentSize()
            .testTag("connected_device_card_${device.id}"),
        color = MaterialTheme.colorScheme.surface
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = device.transport.label, tint = MaterialTheme.colorScheme.secondary)
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = device.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${device.transport.label} • ${device.subtitle}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (device.capabilities.isNotEmpty()) {
                    Text(
                        text = device.capabilities.joinToString(" • "),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = when (device.state) {
                    DeviceConnectionState.CONNECTED -> MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                    DeviceConnectionState.ERROR -> MaterialTheme.colorScheme.error.copy(alpha = 0.18f)
                    else -> MaterialTheme.colorScheme.surfaceVariant
                }
            ) {
                Text(
                    text = device.state.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (device.state == DeviceConnectionState.ERROR) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
fun ConnectionDiagnosticsScreen(
    onBackClick: () -> Unit,
    viewModel: ConnectedDevicesViewModel = hiltViewModel()
) {
    BackHandler(onBack = onBackClick)
    val diag by viewModel.diagnostics.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        viewModel.refreshDiagnostics()
    }

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .testTag("connection_diagnostics_screen")
        ) {
            MediaXTopBar(
                title = stringResource(R.string.diagnostics_title),
                subtitle = "LAN, Proxy, Multicast & Sync Queue Health",
                showBackButton = true,
                onBackClick = onBackClick,
                actions = {
                    IconButton(
                        onClick = { viewModel.refreshDiagnostics() },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("diagnostics_refresh_button")
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh diagnostics", tint = MaterialTheme.colorScheme.primary)
                    }
                }
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .widthIn(max = 700.dp)
                    .align(Alignment.CenterHorizontally),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    DiagnosticRow("Active Network", if (diag.hasActiveNetwork) "Online" else "Offline")
                    DiagnosticRow("Wi-Fi / LAN Connected", if (diag.isWifiConnected) "Connected" else "Not on Wi-Fi")
                    DiagnosticRow("LAN IPv4 Address", diag.wifiIpAddress)
                    DiagnosticRow("SSDP Multicast Ready", if (diag.multicastSupported) "Supported" else "Unavailable")
                    DiagnosticRow("Local Cast HTTP Proxy", if (diag.localProxyRunning) "Listening on :${diag.localProxyPort}" else "Idle")
                    DiagnosticRow("Discovered Cast Routes", diag.castAvailableCount.toString())
                    DiagnosticRow("Discovered DLNA Renderers", diag.dlnaAvailableCount.toString())
                    DiagnosticRow("Saved SMB/NAS Servers", diag.smbServerCount.toString())
                    DiagnosticRow("Pending Continuity Queue", "${diag.pendingSyncCount} queued")
                    DiagnosticRow("Open Sync Conflicts", "${diag.openConflictCount} unresolved")
                }

                if (!diag.lastErrorSummary.isNullOrBlank()) {
                    item {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f), RoundedCornerShape(16.dp)),
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.error.copy(alpha = 0.12f)
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("Latest Diagnostic Note", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.error)
                                Text(diag.lastErrorSummary!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    }
                }

                item {
                    OutlinedButton(
                        onClick = { viewModel.scanLocalDevices() },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("diagnostics_rescan_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Run Live Cast & DLNA Probe")
                    }
                }
            }
        }
    }
}

@Composable
private fun DiagnosticRow(label: String, value: String) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp)),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}
