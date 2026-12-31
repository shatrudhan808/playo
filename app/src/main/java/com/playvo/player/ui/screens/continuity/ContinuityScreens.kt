package com.playvo.player.ui.screens.continuity

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.playvo.player.R
import com.playvo.player.domain.model.ConflictPolicy
import com.playvo.player.ui.components.EmptyState
import com.playvo.player.ui.components.MediaXTopBar
import com.playvo.player.ui.components.SectionHeader
import com.playvo.player.util.MediaFormatters

private tailrec fun Context?.unwrapActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.unwrapActivity()
    else -> null
}

@Composable
fun ContinuityDashboardScreen(
    onBackClick: () -> Unit,
    onOpenAuthorizedDevices: () -> Unit,
    onOpenSyncSettings: () -> Unit,
    onOpenConflictResolution: () -> Unit,
    onResumePlayAudio: () -> Unit,
    onResumePlayVideo: () -> Unit,
    viewModel: ContinuityViewModel = hiltViewModel()
) {
    BackHandler(onBack = onBackClick)

    val account by viewModel.accountState.collectAsStateWithLifecycle()
    val devices by viewModel.devices.collectAsStateWithLifecycle()
    val syncedRecords by viewModel.playbackSyncRecords.collectAsStateWithLifecycle()
    val openConflicts by viewModel.openConflicts.collectAsStateWithLifecycle()
    val pendingOps by viewModel.pendingOperations.collectAsStateWithLifecycle()
    val isSyncing by viewModel.isSyncing.collectAsStateWithLifecycle()
    val feedback by viewModel.feedback.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.tryAutoSignIn()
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
                .testTag("continuity_dashboard_screen")
        ) {
            MediaXTopBar(
                title = stringResource(R.string.continuity_dashboard_title),
                subtitle = if (account.isSignedIn) account.email.ifBlank { account.displayName } else "Sign in with Google for cross-device sync",
                showBackButton = true,
                onBackClick = onBackClick,
                actions = {
                    IconButton(
                        onClick = onOpenSyncSettings,
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("continuity_open_settings_button")
                    ) {
                        Icon(Icons.Rounded.Settings, contentDescription = "Sync Settings")
                    }
                }
            )

            key(account.uid ?: "signed_out") {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .widthIn(max = 700.dp)
                        .align(Alignment.CenterHorizontally),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f), RoundedCornerShape(20.dp)),
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Icon(Icons.Rounded.AccountCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(34.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (account.isSignedIn) account.displayName else "Google Account Required for Cloud Sync",
                                            style = MaterialTheme.typography.titleMedium
                                        )
                                        Text(
                                            text = if (account.isSignedIn) account.email else "Sync playback progress, playlists, and bookmarks across your signed-in devices.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                account.errorMessage?.let { err ->
                                    Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                                }
                                if (!account.isSignedIn) {
                                    Button(
                                        enabled = !account.isBusy,
                                        onClick = {
                                            context.unwrapActivity()?.let { viewModel.signInWithGoogle(it) }
                                        },
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("continuity_google_signin_button")
                                    ) {
                                        if (account.isBusy) {
                                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                                        } else {
                                            Text("Sign in with Google")
                                        }
                                    }
                                } else {
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                        Button(
                                            enabled = !isSyncing,
                                            onClick = viewModel::syncNow,
                                            shape = RoundedCornerShape(14.dp),
                                            modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("continuity_sync_now_button")
                                        ) {
                                            if (isSyncing) CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                                            else {
                                                Icon(Icons.Rounded.Sync, contentDescription = null)
                                                Spacer(Modifier.width(6.dp))
                                                Text("Sync Now")
                                            }
                                        }
                                        OutlinedButton(
                                            onClick = viewModel::signOut,
                                            shape = RoundedCornerShape(14.dp),
                                            modifier = Modifier.minimumInteractiveComponentSize().testTag("continuity_signout_button")
                                        ) {
                                            Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = "Sign out")
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (openConflicts.isNotEmpty()) {
                        item {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .border(1.dp, MaterialTheme.colorScheme.error, RoundedCornerShape(16.dp))
                                    .clickable(onClick = onOpenConflictResolution)
                                    .testTag("continuity_conflicts_banner"),
                                color = MaterialTheme.colorScheme.error.copy(alpha = 0.14f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(Icons.Rounded.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                                    Text(
                                        "${openConflicts.size} sync conflict(s) require your choice",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text("Resolve", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }

                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = onOpenAuthorizedDevices,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("continuity_devices_button")
                            ) {
                                Icon(Icons.Rounded.Devices, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Devices (${devices.size})")
                            }
                            OutlinedButton(
                                onClick = onOpenSyncSettings,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("continuity_settings_button")
                            ) {
                                Icon(Icons.Rounded.Settings, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Sync Rules")
                            }
                        }
                    }

                    if (pendingOps.isNotEmpty()) {
                        item {
                            Text(
                                "Offline Queue: ${pendingOps.size} operation(s) scheduled with exponential backoff.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }

                    item { SectionHeader(title = "Resume Across Devices") }

                    if (syncedRecords.isEmpty()) {
                        item {
                            EmptyState(
                                title = "No synced playback checkpoints yet",
                                message = "Play audio or video while signed in and tap Sync Now to continue across authorized devices.",
                                icon = Icons.Rounded.CloudSync
                            )
                        }
                    } else {
                        items(syncedRecords, key = { it.mediaFingerprint }) { rec ->
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                                    .clickable {
                                        viewModel.resumeFromSyncedRecord(rec.mediaFingerprint, onResumePlayVideo, onResumePlayAudio)
                                    }
                                    .minimumInteractiveComponentSize()
                                    .testTag("continuity_record_${rec.mediaFingerprint}"),
                                color = MaterialTheme.colorScheme.surface
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = "Resume ${rec.title}", tint = MaterialTheme.colorScheme.primary)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(rec.title, style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            "${rec.sourceDeviceName} • ${MediaFormatters.formatDuration(rec.positionMs)} / ${MediaFormatters.formatDuration(rec.durationMs)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (rec.matchedLocalMediaId != null) {
                                        Icon(Icons.Rounded.CheckCircle, contentDescription = "Matched locally", tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }

                    if (account.isSignedIn) {
                        item {
                            OutlinedButton(
                                onClick = { showDeleteConfirm = true },
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("continuity_delete_cloud_button")
                            ) {
                                Icon(Icons.Rounded.DeleteForever, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("Delete Account & Cloud Data")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete Account & Cloud Data?") },
            text = { Text("Permanently removes your registered devices, playback checkpoints, synced bookmarks, notes, conflicts, and deletes your Playo Google login. Local media and Private Vault files on this device are not deleted.") },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteConfirm = false
                    viewModel.deleteAccountData()
                }) { Text("Delete Account", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
fun AuthorizedDevicesScreen(
    onBackClick: () -> Unit,
    viewModel: ContinuityViewModel = hiltViewModel()
) {
    BackHandler(onBack = onBackClick)

    val devices by viewModel.devices.collectAsStateWithLifecycle()
    val feedback by viewModel.feedback.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var renameTarget by remember { mutableStateOf<Pair<String, String>?>(null) }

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
                .testTag("authorized_devices_screen")
        ) {
            MediaXTopBar(
                title = stringResource(R.string.authorized_devices_title),
                subtitle = "${devices.size} linked installation(s)",
                showBackButton = true,
                onBackClick = onBackClick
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
                if (devices.isEmpty()) {
                    item {
                        EmptyState(
                            title = "No registered devices yet",
                            message = "Sign in on the Continuity Dashboard to register this installation.",
                            icon = Icons.Rounded.Devices
                        )
                    }
                } else {
                    items(devices, key = { it.deviceId }) { dev ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                                .testTag("authorized_device_${dev.deviceId}"),
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(Icons.Rounded.Devices, contentDescription = dev.deviceName, tint = MaterialTheme.colorScheme.primary)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = dev.deviceName + if (dev.isCurrentDevice) " (This Device)" else "",
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        text = "${dev.platform} v${dev.appVersion} • ${dev.status}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (dev.status == "REVOKED") MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (dev.status == "ACTIVE") {
                                    IconButton(
                                        onClick = { renameTarget = dev.deviceId to dev.deviceName },
                                        modifier = Modifier.minimumInteractiveComponentSize().testTag("rename_device_${dev.deviceId}")
                                    ) {
                                        Icon(Icons.Rounded.Edit, contentDescription = "Rename device")
                                    }
                                    if (!dev.isCurrentDevice) {
                                        TextButton(
                                            onClick = { viewModel.revokeDevice(dev.deviceId) },
                                            modifier = Modifier.testTag("revoke_device_${dev.deviceId}")
                                        ) {
                                            Text("Revoke", color = MaterialTheme.colorScheme.error)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    renameTarget?.let { (id, initial) ->
        var text by remember { mutableStateOf(initial) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Rename Device") },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    label = { Text("Device Name") }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    renameTarget = null
                    viewModel.renameDevice(id, text)
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
fun SyncSettingsScreen(
    onBackClick: () -> Unit,
    viewModel: ContinuityViewModel = hiltViewModel()
) {
    BackHandler(onBack = onBackClick)
    val prefs by viewModel.continuityPrefs.collectAsStateWithLifecycle()

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .testTag("sync_settings_screen")
        ) {
            MediaXTopBar(
                title = stringResource(R.string.sync_settings_title),
                subtitle = "Opt-In Continuity Categories & Conflict Rules",
                showBackButton = true,
                onBackClick = onBackClick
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
                item {
                    SectionHeader(title = "Sync Categories")
                    Surface(
                        modifier = Modifier.fillMaxWidth().border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp)),
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface
                    ) {
                        Column {
                            SyncToggleRow("Playback Positions", "Sync cross-device video & audio resume checkpoints", prefs.syncPositions, "sync_toggle_positions") {
                                viewModel.updateSyncPrefs(syncPositions = it)
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            SyncToggleRow("Playlists", "Sync custom playlist definitions by metadata match", prefs.syncPlaylists, "sync_toggle_playlists") {
                                viewModel.updateSyncPrefs(syncPlaylists = it)
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            SyncToggleRow("Bookmarks", "Sync timeline bookmarks across devices", prefs.syncBookmarks, "sync_toggle_bookmarks") {
                                viewModel.updateSyncPrefs(syncBookmarks = it)
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            SyncToggleRow("Study Notes", "Sync Watch & Learn timestamped study notes", prefs.syncNotes, "sync_toggle_notes") {
                                viewModel.updateSyncPrefs(syncNotes = it)
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            SyncToggleRow("Playback Preferences", "Sync speed, subtitle & audio language defaults", prefs.syncPreferences, "sync_toggle_preferences") {
                                viewModel.updateSyncPrefs(syncPreferences = it)
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            SyncToggleRow("Wi-Fi Only Sync", "Wait for unmetered Wi-Fi before pushing offline changes", prefs.wifiOnly, "sync_toggle_wifi_only") {
                                viewModel.updateSyncPrefs(wifiOnly = it)
                            }
                        }
                    }
                }

                item {
                    SectionHeader(title = "Conflict Resolution Policy")
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ConflictPolicy.entries.forEach { policy ->
                            FilterChip(
                                selected = prefs.conflictPolicy == policy,
                                onClick = { viewModel.updateSyncPrefs(conflictPolicy = policy) },
                                label = { Text(policy.label) },
                                modifier = Modifier.fillMaxWidth().testTag("conflict_policy_${policy.name}")
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SyncToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange, modifier = Modifier.testTag(testTag))
    }
}

@Composable
fun SyncConflictResolutionScreen(
    onBackClick: () -> Unit,
    viewModel: ContinuityViewModel = hiltViewModel()
) {
    BackHandler(onBack = onBackClick)

    val conflicts by viewModel.openConflicts.collectAsStateWithLifecycle()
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
                .testTag("sync_conflict_resolution_screen")
        ) {
            MediaXTopBar(
                title = stringResource(R.string.sync_conflicts_title),
                subtitle = "${conflicts.size} unresolved divergence(s)",
                showBackButton = true,
                onBackClick = onBackClick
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
                if (conflicts.isEmpty()) {
                    item {
                        EmptyState(
                            title = "All sync conflicts resolved",
                            message = "Your playback checkpoints and synced library records are up to date across devices.",
                            icon = Icons.Rounded.CheckCircle
                        )
                    }
                } else {
                    items(conflicts, key = { it.id }) { conflict ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f), RoundedCornerShape(18.dp))
                                .testTag("conflict_card_${conflict.id}"),
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surface
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(conflict.mediaTitle, style = MaterialTheme.typography.titleMedium)
                                Text("Local: ${conflict.localSummary}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                                Text("Cloud: ${conflict.remoteSummary}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                    OutlinedButton(
                                        onClick = { viewModel.resolveConflict(conflict.id, useLocal = true) },
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("conflict_keep_local_${conflict.id}")
                                    ) {
                                        Text("Keep Local")
                                    }
                                    Button(
                                        onClick = { viewModel.resolveConflict(conflict.id, useLocal = false) },
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("conflict_use_cloud_${conflict.id}")
                                    ) {
                                        Text("Use Cloud")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
