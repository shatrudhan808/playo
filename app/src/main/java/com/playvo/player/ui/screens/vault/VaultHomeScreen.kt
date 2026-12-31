package com.playvo.player.ui.screens.vault

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.playvo.player.domain.model.VaultItemModel
import com.playvo.player.domain.model.VaultMediaType
import com.playvo.player.ui.components.EmptyState
import com.playvo.player.ui.components.MediaXTopBar
import com.playvo.player.util.MediaFormatters
import com.playvo.player.vault.ProtectVaultScreenEffect

@Composable
fun VaultHomeScreen(
    onBackClick: () -> Unit,
    onLockedRedirect: () -> Unit,
    onOpenVaultMedia: (vaultItemId: String) -> Unit,
    viewModel: VaultViewModel = hiltViewModel()
) {
    ProtectVaultScreenEffect()

    val status by viewModel.vaultStatus.collectAsStateWithLifecycle()
    val items by viewModel.vaultItems.collectAsStateWithLifecycle()
    val query by viewModel.searchQuery.collectAsStateWithLifecycle()
    val importProgress by viewModel.importProgress.collectAsStateWithLifecycle()
    val autoLockMinutes by viewModel.autoLockMinutes.collectAsStateWithLifecycle()
    val errorMessage by viewModel.errorMessage.collectAsStateWithLifecycle()

    LaunchedEffect(status.isUnlocked) {
        if (!status.isUnlocked) {
            onLockedRedirect()
        }
    }

    var deleteOriginalsOnImport by remember { mutableStateOf(false) }
    var renamingItem by remember { mutableStateOf<VaultItemModel?>(null) }
    var renameDraft by remember { mutableStateOf("") }
    var deletingItem by remember { mutableStateOf<VaultItemModel?>(null) }

    val safImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.importFiles(uris, deleteOriginalsOnImport)
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            FloatingActionButton(
                onClick = { safImportLauncher.launch(arrayOf("video/*", "audio/*", "image/*")) },
                modifier = Modifier.testTag("vault_import_fab")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Encrypt & import media")
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(MaterialTheme.colorScheme.background)
        ) {
            MediaXTopBar(
                title = "Private Vault",
                subtitle = "${status.itemCount} encrypted • ${MediaFormatters.formatFileSize(status.totalEncryptedBytes)}",
                showBackButton = true,
                onBackClick = onBackClick,
                actions = {
                    IconButton(
                        onClick = {
                            viewModel.lockVault()
                            onLockedRedirect()
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("vault_lock_now_button")
                    ) {
                        Icon(Icons.Rounded.Lock, contentDescription = "Lock vault")
                    }
                }
            )

            if (importProgress.inProgress) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(importProgress.statusMessage, style = MaterialTheme.typography.bodySmall)
                        LinearProgressIndicator(
                            progress = { importProgress.fraction },
                            modifier = Modifier.fillMaxWidth()
                        )
                        TextButton(onClick = viewModel::cancelImport) { Text("Cancel Import") }
                    }
                }
            }

            if (errorMessage != null) {
                Text(
                    text = errorMessage!!,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(
                    checked = deleteOriginalsOnImport,
                    onCheckedChange = { deleteOriginalsOnImport = it }
                )
                Text(
                    text = "Move mode (delete original after verified SHA-256 encryption)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                item { Text("Auto-lock:", style = MaterialTheme.typography.labelMedium) }
                items(
                    listOf(0 to "Immediate", 1 to "1m", 5 to "5m", 15 to "15m", -1 to "Never")
                ) { (mins, label) ->
                    FilterChip(
                        selected = autoLockMinutes == mins,
                        onClick = { viewModel.setAutoLockMinutes(mins) },
                        label = { Text(label) }
                    )
                }
            }

            OutlinedTextField(
                value = query,
                onValueChange = viewModel::setSearchQuery,
                placeholder = { Text("Search encrypted items...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .testTag("vault_search_input")
            )

            if (items.isEmpty()) {
                EmptyState(
                    title = "Vault is Empty",
                    message = "Tap + to encrypt videos, audio, or photos into hardware-protected private storage.",
                    icon = Icons.Rounded.Lock,
                    primaryActionLabel = "Import & Encrypt Media",
                    onPrimaryAction = { safImportLauncher.launch(arrayOf("video/*", "audio/*", "image/*")) }
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(items, key = { it.id }) { item ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenVaultMedia(item.id) }
                                .testTag("vault_item_${item.id}"),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = when (item.mediaType) {
                                        VaultMediaType.VIDEO -> Icons.Rounded.VideoFile
                                        VaultMediaType.AUDIO -> Icons.Rounded.AudioFile
                                        VaultMediaType.IMAGE -> Icons.Rounded.Image
                                    },
                                    contentDescription = item.mediaType.name,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.displayName,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${item.mediaType.name} • ${MediaFormatters.formatFileSize(item.sizeBytes)} • Encrypted",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        renamingItem = item
                                        renameDraft = item.displayName
                                    }
                                ) {
                                    Icon(Icons.Rounded.Edit, contentDescription = "Rename encrypted item")
                                }
                                IconButton(onClick = { deletingItem = item }) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete from vault")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (renamingItem != null) {
        AlertDialog(
            onDismissRequest = { renamingItem = null },
            title = { Text("Rename Vault Item") },
            text = {
                OutlinedTextField(
                    value = renameDraft,
                    onValueChange = { renameDraft = it },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        renamingItem?.let { viewModel.renameItem(it.id, renameDraft) }
                        renamingItem = null
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { renamingItem = null }) { Text("Cancel") }
            }
        )
    }

    if (deletingItem != null) {
        AlertDialog(
            onDismissRequest = { deletingItem = null },
            title = { Text("Permanently Erase Encrypted File?") },
            text = { Text("This deletes the encrypted copy of \"${deletingItem?.displayName}\" from your Vault.") },
            confirmButton = {
                Button(
                    onClick = {
                        deletingItem?.let { viewModel.deleteItem(it.id) }
                        deletingItem = null
                    }
                ) { Text("Delete") }
            },
            dismissButton = {
                OutlinedButton(onClick = { deletingItem = null }) { Text("Cancel") }
            }
        )
    }
}
