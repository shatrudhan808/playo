package com.playvo.player.ui.screens.connectivity

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.playvo.player.R
import com.playvo.player.ui.components.EmptyState
import com.playvo.player.ui.components.MediaXTopBar
import com.playvo.player.ui.components.PlaybackSlider
import com.playvo.player.ui.components.SectionHeader

@Composable
fun DlnaDeviceBrowserScreen(
    mediaId: String?,
    onBackClick: () -> Unit,
    onOpenRemotePlayer: () -> Unit,
    viewModel: CastAndDlnaViewModel = hiltViewModel()
) {
    BackHandler(onBack = onBackClick)

    val devices by viewModel.dlnaDevices.collectAsStateWithLifecycle()
    val isScanning by viewModel.dlnaScanning.collectAsStateWithLifecycle()
    val errorMsg by viewModel.dlnaError.collectAsStateWithLifecycle()
    val consentGranted by viewModel.localDiscoveryConsentGranted.collectAsStateWithLifecycle()
    val targetMedia by viewModel.targetMedia.collectAsStateWithLifecycle()
    val isBusy by viewModel.isCastingActionBusy.collectAsStateWithLifecycle()
    val feedback by viewModel.feedback.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(mediaId, consentGranted) {
        viewModel.loadTargetMedia(mediaId)
        if (consentGranted && devices.isEmpty()) {
            viewModel.scanDlna()
        }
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
                .testTag("dlna_device_browser_screen")
        ) {
            MediaXTopBar(
                title = stringResource(R.string.dlna_browser_title),
                subtitle = targetMedia?.title ?: "UPnP AVTransport Renderers on Wi-Fi",
                showBackButton = true,
                onBackClick = onBackClick,
                actions = {
                    IconButton(
                        onClick = { viewModel.grantConsentAndScanDlna() },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("dlna_scan_button")
                    ) {
                        if (isScanning) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Scan DLNA renderers", tint = MaterialTheme.colorScheme.primary)
                        }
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
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (!consentGranted) {
                    item {
                        LocalDiscoveryConsentCard(onEnableDiscovery = viewModel::grantConsentAndScanDlna)
                    }
                }

                errorMsg?.let { err ->
                    item {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f), RoundedCornerShape(16.dp)),
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.error.copy(alpha = 0.12f)
                        ) {
                            Text(
                                text = err,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }
                }

                item {
                    SectionHeader(title = "Discovered DLNA / UPnP Renderers")
                }

                if (devices.isEmpty()) {
                    item {
                        EmptyState(
                            title = "No DLNA renderers found yet",
                            message = "Tap Scan to broadcast SSDP M-SEARCH across your local Wi-Fi subnet.",
                            icon = Icons.Rounded.Tv,
                            primaryActionLabel = "Scan Wi-Fi Network",
                            onPrimaryAction = { viewModel.grantConsentAndScanDlna() }
                        )
                    }
                } else {
                    items(devices, key = { it.udn }) { device ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
                                .clickable(enabled = !isBusy) {
                                    viewModel.selectDlnaAndPlay(device.udn, onOpenRemotePlayer)
                                }
                                .minimumInteractiveComponentSize()
                                .testTag("dlna_device_${device.udn}"),
                            color = MaterialTheme.colorScheme.surface
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(Icons.Rounded.Tv, contentDescription = device.friendlyName, tint = MaterialTheme.colorScheme.secondary)
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(device.friendlyName, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                                    Text(
                                        "${device.manufacturer} ${device.modelName} • ${device.hostAddress}".trim(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        listOfNotNull(
                                            "AVTransport",
                                            if (device.supportsSeek) "Seek" else null,
                                            if (device.supportsVolume) "Volume" else null
                                        ).joinToString(" • "),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Text("Connect", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DlnaRemotePlayerScreen(
    onBackClick: () -> Unit,
    viewModel: CastAndDlnaViewModel = hiltViewModel()
) {
    BackHandler(onBack = onBackClick)

    val status by viewModel.dlnaStatus.collectAsStateWithLifecycle()
    val feedback by viewModel.feedback.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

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
                .testTag("dlna_remote_player_screen"),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            MediaXTopBar(
                title = status.device?.friendlyName ?: stringResource(R.string.dlna_remote_title),
                subtitle = "UPnP Transport: ${status.transportState}",
                showBackButton = true,
                onBackClick = onBackClick,
                actions = {
                    IconButton(
                        onClick = viewModel::dlnaRefreshStatus,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("dlna_refresh_status_button")
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh renderer status", tint = MaterialTheme.colorScheme.secondary)
                    }
                }
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .widthIn(max = 560.dp)
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceEvenly
            ) {
                Box(
                    modifier = Modifier
                        .size(160.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .border(2.dp, MaterialTheme.colorScheme.secondary, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Tv, contentDescription = "DLNA Renderer", tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(72.dp))
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = status.currentTitle.ifBlank { "No active DLNA item" },
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = status.device?.hostAddress ?: "Disconnected",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    status.errorMessage?.let { err ->
                        Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                }

                PlaybackSlider(
                    positionMs = status.positionMs,
                    durationMs = status.durationMs,
                    onSeekTo = viewModel::dlnaSeekTo
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .clickable(onClick = viewModel::dlnaStop)
                            .testTag("dlna_stop_button"),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Stop, contentDescription = "Stop DLNA")
                        }
                    }

                    Surface(
                        modifier = Modifier
                            .size(68.dp)
                            .clip(CircleShape)
                            .clickable {
                                if (status.isPlaying) viewModel.dlnaPause() else viewModel.dlnaPlay()
                            }
                            .testTag("dlna_play_pause_button"),
                        color = MaterialTheme.colorScheme.primary
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (status.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (status.isPlaying) "Pause DLNA" else "Play DLNA",
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(36.dp)
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = "Renderer Volume", tint = MaterialTheme.colorScheme.secondary)
                    Slider(
                        value = status.volumePercent / 100f,
                        onValueChange = { viewModel.dlnaSetVolume((it * 100).toInt()) },
                        modifier = Modifier.weight(1f).testTag("dlna_volume_slider")
                    )
                    Text("${status.volumePercent}%", style = MaterialTheme.typography.labelMedium)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = viewModel::dlnaRefreshStatus,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("dlna_poll_button")
                    ) {
                        Text("Sync Position")
                    }
                    Button(
                        onClick = {
                            viewModel.dlnaDisconnect()
                            onBackClick()
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("dlna_disconnect_button")
                    ) {
                        Text("Disconnect")
                    }
                }
            }
        }
    }
}
