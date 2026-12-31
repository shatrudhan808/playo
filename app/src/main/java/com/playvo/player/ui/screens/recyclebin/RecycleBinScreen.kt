package com.playvo.player.ui.screens.recyclebin

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.playvo.player.R
import com.playvo.player.domain.model.MediaItemModel
import com.playvo.player.domain.model.MediaType
import com.playvo.player.ui.components.EmptyState
import com.playvo.player.ui.components.FilterChip
import com.playvo.player.ui.components.MediaArtworkThumb
import com.playvo.player.ui.components.MediaXTopBar
import com.playvo.player.util.MediaFormatters

enum class RecycleBinFilter(val label: String) {
    ALL("All"),
    VIDEO("Videos"),
    AUDIO("Audio")
}

@Composable
fun RecycleBinScreen(
    items: List<MediaItemModel>,
    onBackClick: () -> Unit,
    onRestoreItem: (MediaItemModel) -> Unit,
    onDeletePermanently: (MediaItemModel) -> Unit,
    onEmptyRecycleBin: (List<MediaItemModel>) -> Unit,
    contentBottomPadding: Dp
) {
    RecycleBinContent(
        items = items,
        onBackClick = onBackClick,
        onRestoreItem = onRestoreItem,
        onDeletePermanently = onDeletePermanently,
        onEmptyRecycleBin = onEmptyRecycleBin,
        contentBottomPadding = contentBottomPadding
    )
}

@Composable
internal fun RecycleBinContent(
    items: List<MediaItemModel>,
    onBackClick: () -> Unit,
    onRestoreItem: (MediaItemModel) -> Unit,
    onDeletePermanently: (MediaItemModel) -> Unit,
    onEmptyRecycleBin: (List<MediaItemModel>) -> Unit,
    contentBottomPadding: Dp
) {
    var selectedFilter by remember { mutableStateOf(RecycleBinFilter.ALL) }
    var showEmptyConfirm by remember { mutableStateOf(false) }
    var showCleanExpiredConfirm by remember { mutableStateOf(false) }
    val nowMs = remember(items) { System.currentTimeMillis() }

    val expiredItems = remember(items, nowMs) {
        items.filter { item -> isRecycleBinItemExpired(item.trashedAtMs, nowMs) }
    }
    val filteredItems = remember(items, selectedFilter) {
        when (selectedFilter) {
            RecycleBinFilter.ALL -> items
            RecycleBinFilter.VIDEO -> items.filter { it.type == MediaType.VIDEO }
            RecycleBinFilter.AUDIO -> items.filter { it.type == MediaType.AUDIO }
        }
    }
    val totalSize = remember(items) { items.sumOf { it.sizeBytes.coerceAtLeast(0L) } }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("recycle_bin_screen"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        MediaXTopBar(
            title = stringResource(R.string.recycle_bin_title),
            subtitle = if (items.isEmpty()) {
                "0 deleted items"
            } else {
                "${items.size} items • ${MediaFormatters.formatFileSize(totalSize)}"
            },
            showBackButton = true,
            onBackClick = onBackClick,
            actions = {
                if (items.isNotEmpty()) {
                    IconButton(
                        onClick = { items.forEach(onRestoreItem) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("recycle_bin_restore_all_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Restore,
                            contentDescription = "Restore all items",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(
                        onClick = { showEmptyConfirm = true },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("recycle_bin_empty_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteSweep,
                            contentDescription = stringResource(R.string.recycle_bin_empty),
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        )

        Column(
            modifier = Modifier
                .widthIn(max = 840.dp)
                .fillMaxWidth()
                .weight(1f)
        ) {
            if (items.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .testTag("recycle_bin_filter_row"),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        label = "${RecycleBinFilter.ALL.label} (${items.size})",
                        selected = selectedFilter == RecycleBinFilter.ALL,
                        onClick = { selectedFilter = RecycleBinFilter.ALL },
                        modifier = Modifier.testTag("recycle_filter_all")
                    )
                    FilterChip(
                        label = "${RecycleBinFilter.VIDEO.label} (${items.count { it.type == MediaType.VIDEO }})",
                        selected = selectedFilter == RecycleBinFilter.VIDEO,
                        onClick = { selectedFilter = RecycleBinFilter.VIDEO },
                        modifier = Modifier.testTag("recycle_filter_video")
                    )
                    FilterChip(
                        label = "${RecycleBinFilter.AUDIO.label} (${items.count { it.type == MediaType.AUDIO }})",
                        selected = selectedFilter == RecycleBinFilter.AUDIO,
                        onClick = { selectedFilter = RecycleBinFilter.AUDIO },
                        modifier = Modifier.testTag("recycle_filter_audio")
                    )
                    if (expiredItems.isNotEmpty()) {
                        FilterChip(
                            label = "Clean expired (${expiredItems.size})",
                            selected = true,
                            onClick = { showCleanExpiredConfirm = true },
                            leadingIcon = Icons.Rounded.DeleteSweep,
                            modifier = Modifier.testTag("recycle_clean_expired_chip")
                        )
                    }
                }
            }

            if (filteredItems.isEmpty()) {
                EmptyState(
                    title = if (items.isEmpty()) "Recycle Bin is Empty" else "No Matching Deleted Items",
                    message = if (items.isEmpty()) {
                        "Long-press any video or audio file and choose Move to Recycle Bin to keep it here before deleting permanently."
                    } else {
                        "Switch filters to view other videos or audio files in your Recycle Bin."
                    },
                    icon = Icons.Rounded.DeleteOutline
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("recycle_bin_list"),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 8.dp,
                        bottom = contentBottomPadding + 20.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filteredItems, key = { it.id }) { item ->
                        RecycleBinItemRow(
                            item = item,
                            nowMs = nowMs,
                            onRestore = { onRestoreItem(item) },
                            onDeletePermanently = { onDeletePermanently(item) }
                        )
                    }
                }
            }
        }
    }

    if (showEmptyConfirm) {
        AlertDialog(
            onDismissRequest = { showEmptyConfirm = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text(stringResource(R.string.recycle_bin_empty)) },
            text = {
                Text("Permanently delete all ${items.size} item(s) in the Recycle Bin from your device?")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showEmptyConfirm = false
                        onEmptyRecycleBin(items)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("recycle_confirm_empty_button")
                ) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { showEmptyConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }
    if (showCleanExpiredConfirm && expiredItems.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { showCleanExpiredConfirm = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Clean expired items") },
            text = {
                Text("Permanently delete ${expiredItems.size} item(s) that have been in the Recycle Bin for over $RECYCLE_BIN_RETENTION_DAYS days?")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showCleanExpiredConfirm = false
                        onEmptyRecycleBin(expiredItems)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("recycle_confirm_clean_expired_button")
                ) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { showCleanExpiredConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

private const val RECYCLE_BIN_RETENTION_DAYS = 30L
private const val MILLIS_PER_DAY = 86_400_000L

private fun recycleBinDaysRemaining(trashedAtMs: Long, nowMs: Long): Int? {
    if (trashedAtMs <= 0L) return null
    val ageDays = ((nowMs - trashedAtMs).coerceAtLeast(0L)) / MILLIS_PER_DAY
    return (RECYCLE_BIN_RETENTION_DAYS - ageDays).toInt().coerceAtLeast(0)
}

private fun isRecycleBinItemExpired(trashedAtMs: Long, nowMs: Long): Boolean {
    if (trashedAtMs <= 0L) return false
    return (nowMs - trashedAtMs) >= RECYCLE_BIN_RETENTION_DAYS * MILLIS_PER_DAY
}

@Composable
private fun RecycleBinItemRow(
    item: MediaItemModel,
    nowMs: Long,
    onRestore: () -> Unit,
    onDeletePermanently: () -> Unit
) {
    val daysRemaining = remember(item.trashedAtMs, nowMs) {
        recycleBinDaysRemaining(item.trashedAtMs, nowMs)
    }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
            .testTag("recycle_item_${item.id}"),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box {
                MediaArtworkThumb(
                    artworkUri = item.artworkUriString
                        ?: item.uriString.takeIf { item.type == MediaType.VIDEO },
                    mediaType = item.type,
                    modifier = Modifier.size(56.dp),
                    cornerRadius = 12.dp
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                val typeLabel = if (item.type == MediaType.VIDEO) "VIDEO" else "AUDIO"
                val retentionLabel = when (daysRemaining) {
                    null -> ""
                    0 -> " • Expired"
                    else -> " • ${daysRemaining}d left"
                }
                Text(
                    text = "$typeLabel • ${MediaFormatters.formatDuration(item.durationMs)} • ${MediaFormatters.formatFileSize(item.sizeBytes)}$retentionLabel",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (daysRemaining == 0) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = onRestore,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("recycle_restore_${item.id}")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Restore,
                    contentDescription = stringResource(R.string.action_restore),
                    tint = MaterialTheme.colorScheme.primary
                )
            }
            IconButton(
                onClick = onDeletePermanently,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("recycle_delete_${item.id}")
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteForever,
                    contentDescription = stringResource(R.string.action_delete_permanently),
                    tint = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}
