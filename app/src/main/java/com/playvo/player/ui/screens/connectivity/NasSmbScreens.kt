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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.playvo.player.R
import com.playvo.player.domain.model.SmbAuthType
import com.playvo.player.ui.components.EmptyState
import com.playvo.player.ui.components.MediaXTopBar
import com.playvo.player.ui.components.SectionHeader
import com.playvo.player.util.MediaFormatters

@Composable
fun AddNasServerScreen(
    serverId: String?,
    onBackClick: () -> Unit,
    onSaved: (String) -> Unit,
    viewModel: SmbViewModel = hiltViewModel()
) {
    BackHandler(onBack = onBackClick)

    val existing by viewModel.selectedServer.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val testMsg by viewModel.testResultMessage.collectAsStateWithLifecycle()
    val errorMsg by viewModel.errorMessage.collectAsStateWithLifecycle()

    var name by rememberSaveable { mutableStateOf("") }
    var host by rememberSaveable { mutableStateOf("") }
    var portText by rememberSaveable { mutableStateOf("445") }
    var shareName by rememberSaveable { mutableStateOf("") }
    var domain by rememberSaveable { mutableStateOf("") }
    var username by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var authType by rememberSaveable { mutableStateOf(SmbAuthType.CREDENTIALS) }
    var populatedForId by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(serverId) {
        viewModel.loadServer(serverId)
    }
    LaunchedEffect(existing) {
        val srv = existing
        if (srv != null && populatedForId != srv.id) {
            populatedForId = srv.id
            name = srv.name
            host = srv.host
            portText = srv.port.toString()
            shareName = srv.shareName
            domain = srv.domain
            username = srv.username
            authType = srv.authType
        }
    }

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .testTag("add_nas_server_screen")
        ) {
            MediaXTopBar(
                title = if (serverId == null) stringResource(R.string.add_nas_title) else "Edit SMB / NAS Server",
                subtitle = "SMB 2.0.2 – 3.1.1 • Keystore AES-GCM Encrypted",
                showBackButton = true,
                onBackClick = onBackClick
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .widthIn(max = 680.dp)
                    .align(Alignment.CenterHorizontally),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f), RoundedCornerShape(16.dp)),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Rounded.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text(
                                "SMB1 is strictly disabled. Passwords are encrypted with Android Keystore AES-256-GCM before local storage.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                item {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Server Nickname") },
                        placeholder = { Text("Home Synology NAS") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("nas_name_input")
                    )
                }

                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = host,
                            onValueChange = { host = it },
                            label = { Text("Host / IP Address") },
                            placeholder = { Text("192.168.1.50 or nas.local") },
                            singleLine = true,
                            modifier = Modifier.weight(2.2f).testTag("nas_host_input")
                        )
                        OutlinedTextField(
                            value = portText,
                            onValueChange = { portText = it.filter { ch -> ch.isDigit() } },
                            label = { Text("Port") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("nas_port_input")
                        )
                    }
                }

                item {
                    OutlinedTextField(
                        value = shareName,
                        onValueChange = { shareName = it },
                        label = { Text("Share Name") },
                        placeholder = { Text("media (required for SMB2/3 tree connect)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("nas_share_input")
                    )
                }

                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SmbAuthType.entries.forEach { mode ->
                            FilterChip(
                                selected = authType == mode,
                                onClick = { authType = mode },
                                label = { Text(mode.label) },
                                modifier = Modifier.testTag("nas_auth_${mode.name}")
                            )
                        }
                    }
                }

                if (authType == SmbAuthType.CREDENTIALS) {
                    item {
                        OutlinedTextField(
                            value = domain,
                            onValueChange = { domain = it },
                            label = { Text("Workgroup / Domain (Optional)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("nas_domain_input")
                        )
                    }
                    item {
                        OutlinedTextField(
                            value = username,
                            onValueChange = { username = it },
                            label = { Text("Username") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("nas_username_input")
                        )
                    }
                    item {
                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it },
                            label = { Text(if (existing?.hasStoredCredentials == true) "Password (leave blank to keep stored)" else "Password") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("nas_password_input")
                        )
                    }
                }

                testMsg?.let { msg ->
                    item {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                            modifier = Modifier.fillMaxWidth().testTag("nas_test_success")
                        ) {
                            Text(msg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(12.dp))
                        }
                    }
                }

                errorMsg?.let { err ->
                    item {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.error.copy(alpha = 0.16f),
                            modifier = Modifier.fillMaxWidth().testTag("nas_error_banner")
                        ) {
                            Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(12.dp))
                        }
                    }
                }

                item {
                    val port = portText.toIntOrNull() ?: 445
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedButton(
                            enabled = !isBusy && host.isNotBlank() && shareName.isNotBlank(),
                            onClick = {
                                viewModel.testConnection(host, port, shareName, domain, username, password, authType)
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("nas_test_button")
                        ) {
                            if (isBusy) CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            else Text("Test SMB2/3")
                        }
                        Button(
                            enabled = !isBusy && host.isNotBlank() && shareName.isNotBlank(),
                            onClick = {
                                viewModel.saveServer(
                                    id = serverId,
                                    name = name,
                                    host = host,
                                    port = port,
                                    shareName = shareName,
                                    domain = domain,
                                    username = username,
                                    password = password.ifBlank { null },
                                    authType = authType,
                                    onSaved = onSaved
                                )
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("nas_save_button")
                        ) {
                            Text("Save Server")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun NasServerDetailsScreen(
    serverId: String,
    onBackClick: () -> Unit,
    onEditServer: (String) -> Unit,
    onBrowseShare: (serverId: String, shareName: String, path: String) -> Unit,
    viewModel: SmbViewModel = hiltViewModel()
) {
    BackHandler(onBack = onBackClick)

    val server by viewModel.selectedServer.collectAsStateWithLifecycle()
    val shares by viewModel.shares.collectAsStateWithLifecycle()
    val allLocations by viewModel.allLocations.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val errorMsg by viewModel.errorMessage.collectAsStateWithLifecycle()

    LaunchedEffect(serverId) {
        viewModel.loadShares(serverId)
    }

    val serverLocations = allLocations.filter { it.serverId == serverId }

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .testTag("nas_server_details_screen")
        ) {
            MediaXTopBar(
                title = server?.name ?: stringResource(R.string.nas_details_title),
                subtitle = server?.let { "${it.host}:${it.port} • ${it.minSmbProtocol}–${it.maxSmbProtocol}" },
                showBackButton = true,
                onBackClick = onBackClick,
                actions = {
                    IconButton(
                        onClick = { onEditServer(serverId) },
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("nas_edit_button")
                    ) {
                        Icon(Icons.Rounded.Edit, contentDescription = "Edit NAS Server")
                    }
                    IconButton(
                        onClick = { viewModel.deleteServer(serverId, onBackClick) },
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("nas_delete_button")
                    ) {
                        Icon(Icons.Rounded.Delete, contentDescription = "Delete NAS Server", tint = MaterialTheme.colorScheme.error)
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
                server?.let { srv ->
                    item {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp)),
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surface
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(Icons.Rounded.Dns, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Text("${srv.host}:${srv.port}", style = MaterialTheme.typography.titleMedium)
                                }
                                Text("Auth: ${srv.authType.label} (${srv.username.ifBlank { "Guest" }})", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("Status: ${srv.lastStatusMessage.ifBlank { "Saved" }}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
                                Spacer(Modifier.height(4.dp))
                                Button(
                                    onClick = { onBrowseShare(srv.id, srv.shareName, "") },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("nas_browse_root_button")
                                ) {
                                    Icon(Icons.Rounded.FolderOpen, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text("Browse Share '${srv.shareName.ifBlank { "Default" }}'")
                                }
                            }
                        }
                    }
                }

                errorMsg?.let { err ->
                    item {
                        Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                }

                if (shares.isNotEmpty()) {
                    item { SectionHeader(title = "Configured Shares") }
                    items(shares, key = { it }) { share ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                                .clickable { onBrowseShare(serverId, share, "") }
                                .minimumInteractiveComponentSize()
                                .testTag("nas_share_row_$share"),
                            color = MaterialTheme.colorScheme.surface
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(Icons.Rounded.Folder, contentDescription = share, tint = MaterialTheme.colorScheme.primary)
                                Text(share, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                                if (isBusy) CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            }
                        }
                    }
                }

                if (serverLocations.isNotEmpty()) {
                    item { SectionHeader(title = "Favorite & Recent Locations") }
                    items(serverLocations, key = { it.id }) { loc ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                                .clickable { onBrowseShare(loc.serverId, loc.shareName, loc.remotePath) }
                                .minimumInteractiveComponentSize()
                                .testTag("nas_location_${loc.id}"),
                            color = MaterialTheme.colorScheme.surface
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = if (loc.isFavorite) Icons.Rounded.Bookmark else Icons.Rounded.FolderOpen,
                                    contentDescription = loc.label,
                                    tint = MaterialTheme.colorScheme.secondary
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(loc.label, style = MaterialTheme.typography.titleSmall)
                                    Text("${loc.shareName}/${loc.remotePath}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SmbFileBrowserScreen(
    serverId: String,
    shareName: String,
    remotePath: String,
    onBackClick: () -> Unit,
    onOpenSubdirectory: (serverId: String, shareName: String, path: String) -> Unit,
    onPlayStarted: (isVideo: Boolean) -> Unit,
    viewModel: SmbViewModel = hiltViewModel()
) {
    BackHandler(onBack = onBackClick)

    val entries by viewModel.entries.collectAsStateWithLifecycle()
    val currentShare by viewModel.currentShare.collectAsStateWithLifecycle()
    val currentPath by viewModel.currentPath.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val errorMsg by viewModel.errorMessage.collectAsStateWithLifecycle()
    val testMsg by viewModel.testResultMessage.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(serverId, shareName, remotePath) {
        viewModel.openDirectory(serverId, shareName, remotePath)
    }
    LaunchedEffect(testMsg, errorMsg) {
        val msg = testMsg ?: errorMsg
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeMessages()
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
                .testTag("smb_file_browser_screen")
        ) {
            MediaXTopBar(
                title = currentPath.substringAfterLast('/').ifBlank { currentShare.ifBlank { stringResource(R.string.smb_browser_title) } },
                subtitle = "/${currentShare}/${currentPath}".replace("//", "/"),
                showBackButton = true,
                onBackClick = onBackClick,
                actions = {
                    IconButton(
                        onClick = { viewModel.toggleFavoriteLocation(serverId, currentShare, currentPath) },
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("smb_bookmark_location_button")
                    ) {
                        Icon(Icons.Rounded.Bookmark, contentDescription = "Bookmark NAS folder", tint = MaterialTheme.colorScheme.secondary)
                    }
                    IconButton(
                        onClick = { viewModel.openDirectory(serverId, currentShare, currentPath) },
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("smb_refresh_button")
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh SMB folder", tint = MaterialTheme.colorScheme.primary)
                    }
                }
            )

            if (isBusy) {
                Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .widthIn(max = 720.dp)
                    .align(Alignment.CenterHorizontally),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (entries.isEmpty() && !isBusy) {
                    item {
                        EmptyState(
                            title = "No readable items in this SMB path",
                            message = "Ensure the folder contains supported video or audio files and your SMB2/SMB3 permissions allow listing.",
                            icon = Icons.Rounded.FolderOpen
                        )
                    }
                } else {
                    items(entries, key = { "${it.isDirectory}_${it.path}" }) { entry ->
                        val icon = when {
                            entry.isDirectory -> Icons.Rounded.Folder
                            entry.mimeType.startsWith("video/") -> Icons.Rounded.VideoFile
                            else -> Icons.Rounded.MusicNote
                        }
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                                .clickable {
                                    if (entry.isDirectory) {
                                        onOpenSubdirectory(serverId, currentShare, entry.path)
                                    } else {
                                        viewModel.playEntry(serverId, currentShare, entry, onPlayStarted)
                                    }
                                }
                                .minimumInteractiveComponentSize()
                                .testTag("smb_entry_${entry.name}"),
                            color = MaterialTheme.colorScheme.surface
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = entry.name,
                                    tint = if (entry.isDirectory) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(entry.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    val meta = if (entry.isDirectory) "Folder" else MediaFormatters.formatFileSize(entry.sizeBytes)
                                    Text(meta, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (!entry.isDirectory) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = "Stream SMB file", tint = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
