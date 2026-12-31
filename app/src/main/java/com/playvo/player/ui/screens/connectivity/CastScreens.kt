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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.CastConnected
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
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
import androidx.compose.runtime.DisposableEffect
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
import com.playvo.player.domain.model.CastCompatibilityStatus
import com.playvo.player.ui.components.EmptyState
import com.playvo.player.ui.components.MediaXTopBar
import com.playvo.player.ui.components.PlaybackSlider
import com.playvo.player.ui.components.SectionHeader

@Composable
fun CastDevicePickerScreen(
    mediaId: String?,
    onBackClick: () -> Unit,
    onOpenCastSession: () -> Unit,
    onOpenDlnaPicker: (String?) -> Unit,
    viewModel: CastAndDlnaViewModel = hiltViewModel()
) {
    BackHandler(onBack = onBackClick)

    val routes by viewModel.castRoutes.collectAsStateWithLifecycle()
    val consentGranted by viewModel.localDiscoveryConsentGranted.collectAsStateWithLifecycle()
    val compatReport by viewModel.compatibilityReport.collectAsStateWithLifecycle()
    val targetMedia by viewModel.targetMedia.collectAsStateWithLifecycle()
    val isBusy by viewModel.isCastingActionBusy.collectAsStateWithLifecycle()
    val feedback by viewModel.feedback.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(mediaId, consentGranted) {
        viewModel.loadTargetMedia(mediaId)
        viewModel.startCastDiscoveryIfConsented()
    }
    DisposableEffect(Unit) {
        onDispose { viewModel.stopCastDiscovery() }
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
                .testTag("cast_device_picker_screen")
        ) {
            MediaXTopBar(
                title = stringResource(R.string.cast_picker_title),
                subtitle = targetMedia?.title ?: "Select a Chromecast receiver",
                showBackButton = true,
                onBackClick = onBackClick,
                actions = {
                    IconButton(
                        onClick = { viewModel.grantConsentAndScanCast() },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("cast_picker_refresh_button")
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Scan Cast receivers", tint = MaterialTheme.colorScheme.primary)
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
                        LocalDiscoveryConsentCard(onEnableDiscovery = viewModel::grantConsentAndScanCast)
                    }
                }

                compatReport?.let { report ->
                    item {
                        val isBlocked = report.status == CastCompatibilityStatus.BLOCKED_PRIVATE_VAULT ||
                            report.status == CastCompatibilityStatus.UNSUPPORTED_FORMAT
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(
                                    1.dp,
                                    if (isBlocked) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outlineVariant,
                                    RoundedCornerShape(16.dp)
                                ),
                            shape = RoundedCornerShape(16.dp),
                            color = if (isBlocked) MaterialTheme.colorScheme.error.copy(alpha = 0.14f)
                            else MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "Compatibility: ${report.resolvedMimeType}",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (isBlocked) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = report.reason,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                item {
                    SectionHeader(title = "Google Cast Receivers")
                }

                if (routes.isEmpty()) {
                    item {
                        EmptyState(
                            title = "Searching for Cast devices",
                            message = "Ensure your phone and Chromecast / Google TV receiver are on the same Wi-Fi network.",
                            icon = Icons.Rounded.Cast,
                            primaryActionLabel = "Scan Again",
                            onPrimaryAction = { viewModel.grantConsentAndScanCast() },
                            secondaryActionLabel = "Try DLNA / UPnP Devices",
                            onSecondaryAction = { onOpenDlnaPicker(mediaId) }
                        )
                    }
                } else {
                    items(routes, key = { it.routeId }) { route ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
                                .clickable(enabled = !isBusy) {
                                    viewModel.selectCastRouteAndPlay(route.routeId, onOpenCastSession)
                                }
                                .minimumInteractiveComponentSize()
                                .testTag("cast_route_${route.routeId}"),
                            color = MaterialTheme.colorScheme.surface
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = if (route.isConnected) Icons.Rounded.CastConnected else Icons.Rounded.Cast,
                                    contentDescription = route.name,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(route.name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                                    Text(route.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (isBusy || route.isConnecting) {
                                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                } else {
                                    Text(
                                        text = if (route.isConnected) "Connected" else "Cast",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }

                item {
                    OutlinedButton(
                        onClick = { onOpenDlnaPicker(mediaId) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("switch_to_dlna_button")
                    ) {
                        Icon(Icons.Rounded.Tv, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Browse DLNA / Smart TV Renderers")
                    }
                }
            }
        }
    }
}

@Composable
fun CastSessionPlayerScreen(
    onBackClick: () -> Unit,
    onOpenDevicePicker: () -> Unit,
    viewModel: CastAndDlnaViewModel = hiltViewModel()
) {
    BackHandler(onBack = onBackClick)

    val status by viewModel.castSessionStatus.collectAsStateWithLifecycle()
    val isProxyRunning by viewModel.isProxyRunning.collectAsStateWithLifecycle()
    val proxyPort by viewModel.proxyPort.collectAsStateWithLifecycle()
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
                .testTag("cast_session_player_screen"),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            MediaXTopBar(
                title = status.deviceName.ifBlank { stringResource(R.string.cast_session_title) },
                subtitle = if (isProxyRunning) "LAN HTTP Range Proxy :$proxyPort" else "Google Cast Session",
                showBackButton = true,
                onBackClick = onBackClick,
                actions = {
                    IconButton(
                        onClick = onOpenDevicePicker,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("cast_session_switch_device")
                    ) {
                        Icon(Icons.Rounded.CastConnected, contentDescription = "Switch receiver", tint = MaterialTheme.colorScheme.primary)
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
                        .size(168.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .border(2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CastConnected,
                        contentDescription = "Casting active",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(72.dp)
                    )
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = status.activeMediaTitle.ifBlank { "Ready to cast media" },
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = status.activeMediaSubtitle.ifBlank { status.compatibilityNote.orEmpty() },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    status.errorMessage?.let { err ->
                        Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                }

                PlaybackSlider(
                    positionMs = status.positionMs,
                    durationMs = status.durationMs,
                    onSeekTo = viewModel::seekCastTo
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = viewModel::skipCastPrevious,
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("cast_prev_button")
                    ) {
                        Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous", modifier = Modifier.size(34.dp))
                    }
                    Surface(
                        modifier = Modifier
                            .size(68.dp)
                            .clip(CircleShape)
                            .clickable(onClick = viewModel::toggleCastPlayPause)
                            .testTag("cast_play_pause_button"),
                        color = MaterialTheme.colorScheme.primary
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (status.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (status.isPlaying) "Pause Cast" else "Play Cast",
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(36.dp)
                            )
                        }
                    }
                    IconButton(
                        onClick = viewModel::skipCastNext,
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("cast_next_button")
                    ) {
                        Icon(Icons.Rounded.SkipNext, contentDescription = "Next", modifier = Modifier.size(34.dp))
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(
                        onClick = viewModel::toggleCastMute,
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("cast_mute_button")
                    ) {
                        Icon(
                            imageVector = if (status.isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                            contentDescription = "Mute Cast receiver"
                        )
                    }
                    Slider(
                        value = status.volume,
                        onValueChange = viewModel::setCastVolume,
                        modifier = Modifier.weight(1f).testTag("cast_volume_slider")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            viewModel.stopCastingAndHandoffLocal()
                            onBackClick()
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("cast_handoff_local_button")
                    ) {
                        Icon(Icons.Rounded.PhoneAndroid, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Play on Phone")
                    }
                    Button(
                        onClick = {
                            viewModel.stopCastingAndHandoffLocal()
                            onBackClick()
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("cast_disconnect_button")
                    ) {
                        Text("Disconnect")
                    }
                }
            }
        }
    }
}
