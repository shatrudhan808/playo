package com.playvo.player.ui.screens.discovery

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FindReplace
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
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
import com.playvo.player.domain.model.MediaItemModel
import com.playvo.player.ui.components.EmptyState
import com.playvo.player.ui.components.MediaXTopBar
import com.playvo.player.util.MediaFormatters

@Composable
fun DuplicateFinderScreen(
    onBackClick: () -> Unit,
    viewModel: SmartDiscoveryViewModel = hiltViewModel()
) {
    val scanState by viewModel.duplicateScanState.collectAsStateWithLifecycle()
    var confirmDeleteTarget by remember { mutableStateOf<MediaItemModel?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        MediaXTopBar(
            title = "Duplicate Finder",
            subtitle = "Size + Duration + SHA-256 Verified",
            showBackButton = true,
            onBackClick = onBackClick
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = viewModel::startDuplicateScan,
                    enabled = !scanState.isScanning,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("duplicate_scan_button")
                ) {
                    Icon(Icons.Rounded.FindReplace, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Scan for Duplicates")
                }
                if (scanState.isScanning) {
                    OutlinedButton(
                        onClick = viewModel::cancelDuplicateScan,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) { Text("Cancel") }
                }
            }

            if (scanState.isScanning) {
                LinearProgressIndicator(
                    progress = { scanState.progressFraction },
                    modifier = Modifier.fillMaxWidth()
                )
            }
            scanState.statusMessage?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
            }
        }

        if (scanState.groups.isEmpty() && !scanState.isScanning) {
            EmptyState(
                title = "No Duplicates Confirmed",
                message = "Tap Scan for Duplicates to verify candidate files using SHA-256 content hashes. Files are never auto-deleted.",
                icon = Icons.Rounded.ContentCopy
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(scanState.groups, key = { it.groupId }) { group ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "${group.items.size} Identical Copies • Reclaim ${MediaFormatters.formatFileSize(group.reclaimableBytes)}",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "SHA-256: ${group.sha256Hex.take(16)}...",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            group.items.forEachIndexed { idx, item ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (idx == 0) "${item.title} (Original / Newest)" else item.title,
                                            style = MaterialTheme.typography.bodyMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${item.folderName} • ${MediaFormatters.formatFileSize(item.sizeBytes)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(
                                        onClick = { confirmDeleteTarget = item },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("duplicate_delete_${item.id}")
                                    ) {
                                        Icon(
                                            Icons.Rounded.DeleteOutline,
                                            contentDescription = "Delete duplicate ${item.title}",
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (confirmDeleteTarget != null) {
        val target = confirmDeleteTarget!!
        AlertDialog(
            onDismissRequest = { confirmDeleteTarget = null },
            title = { Text("Delete Duplicate File?") },
            text = {
                Text("Confirm permanent deletion of \"${target.title}\" (${MediaFormatters.formatFileSize(target.sizeBytes)}) from ${target.folderName}?")
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.confirmDeleteDuplicate(target)
                        confirmDeleteTarget = null
                    },
                    modifier = Modifier.testTag("duplicate_confirm_delete_button")
                ) { Text("Delete Copy") }
            },
            dismissButton = {
                OutlinedButton(onClick = { confirmDeleteTarget = null }) { Text("Keep") }
            }
        )
    }
}
