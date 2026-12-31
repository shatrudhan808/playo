package com.playvo.player.ui.screens.discovery

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.playvo.player.ui.components.MediaXTopBar
import com.playvo.player.util.MediaFormatters

@Composable
fun StorageAnalyzerScreen(
    onBackClick: () -> Unit,
    onOpenDuplicateFinder: () -> Unit,
    viewModel: SmartDiscoveryViewModel = hiltViewModel()
) {
    val analytics by viewModel.storageAnalytics.collectAsStateWithLifecycle()

    val videoColor = MaterialTheme.colorScheme.primary
    val audioColor = MaterialTheme.colorScheme.secondary
    val vaultColor = Color(0xFFFF6B8B)
    val totalAll = (analytics.totalIndexedBytes + analytics.vaultBytes).coerceAtLeast(1L)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        MediaXTopBar(
            title = "Storage Analyzer",
            subtitle = "${analytics.totalItemCount} indexed item(s)",
            showBackButton = true,
            onBackClick = onBackClick
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(18.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "Total Media Footprint: ${MediaFormatters.formatFileSize(analytics.totalIndexedBytes + analytics.vaultBytes)}",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(22.dp)
                                .clip(RoundedCornerShape(11.dp))
                        ) {
                            val vWidth = size.width * (analytics.videoBytes.toFloat() / totalAll.toFloat())
                            val aWidth = size.width * (analytics.audioBytes.toFloat() / totalAll.toFloat())
                            val vaultWidth = size.width * (analytics.vaultBytes.toFloat() / totalAll.toFloat())
                            drawRect(color = videoColor, topLeft = Offset.Zero, size = Size(vWidth, size.height))
                            drawRect(color = audioColor, topLeft = Offset(vWidth, 0f), size = Size(aWidth, size.height))
                            drawRect(color = vaultColor, topLeft = Offset(vWidth + aWidth, 0f), size = Size(vaultWidth, size.height))
                        }

                        LegendRow(color = videoColor, label = "Videos", bytes = analytics.videoBytes)
                        LegendRow(color = audioColor, label = "Music & Audio", bytes = analytics.audioBytes)
                        LegendRow(color = vaultColor, label = "Private Vault (Encrypted)", bytes = analytics.vaultBytes)
                        if (analytics.duplicateBytes > 0L) {
                            Text(
                                text = "Detected Reclaimable Duplicates: ${MediaFormatters.formatFileSize(analytics.duplicateBytes)}",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Button(
                            onClick = onOpenDuplicateFinder,
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Review & Clean Duplicates")
                        }
                    }
                }
            }

            if (analytics.folderBreakdown.isNotEmpty()) {
                item { Text("Folder Breakdown", style = MaterialTheme.typography.titleMedium) }
                items(analytics.folderBreakdown, key = { it.folderPath }) { folder ->
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(folder.folderName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${folder.itemCount} items", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(
                                text = MediaFormatters.formatFileSize(folder.totalBytes),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            if (analytics.largestFiles.isNotEmpty()) {
                item { Text("Largest Files", style = MaterialTheme.typography.titleMedium) }
                items(analytics.largestFiles.take(10), key = { it.id }) { file ->
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(file.title, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${file.type.name} • ${file.folderName}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(
                                text = MediaFormatters.formatFileSize(file.sizeBytes),
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LegendRow(color: Color, label: String, bytes: Long) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(color))
        Spacer(modifier = Modifier.width(8.dp))
        Text(label, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
        Text(MediaFormatters.formatFileSize(bytes), style = MaterialTheme.typography.labelMedium)
    }
}
