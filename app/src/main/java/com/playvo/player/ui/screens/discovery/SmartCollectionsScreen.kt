package com.playvo.player.ui.screens.discovery

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.playvo.player.domain.model.MediaItemModel
import com.playvo.player.domain.model.SmartDiscoveryCollectionType
import com.playvo.player.ui.components.EmptyState
import com.playvo.player.ui.components.MediaXTopBar
import com.playvo.player.ui.components.SongListItem

@Composable
fun SmartCollectionsScreen(
    initialTypeName: String = "",
    onBackClick: () -> Unit,
    onPlayMedia: (MediaItemModel, List<MediaItemModel>) -> Unit,
    onMoreClick: (MediaItemModel) -> Unit,
    onToggleFavorite: (MediaItemModel) -> Unit,
    viewModel: SmartDiscoveryViewModel = hiltViewModel()
) {
    val selectedType by viewModel.selectedCollection.collectAsStateWithLifecycle()
    val counts by viewModel.collectionCounts.collectAsStateWithLifecycle()
    val items by viewModel.collectionItems.collectAsStateWithLifecycle()
    val insights by viewModel.insights.collectAsStateWithLifecycle()

    LaunchedEffect(initialTypeName) {
        if (initialTypeName.isNotBlank()) {
            runCatching { SmartDiscoveryCollectionType.valueOf(initialTypeName) }
                .getOrNull()
                ?.let { viewModel.selectCollection(it) }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        MediaXTopBar(
            title = "Smart Collections",
            subtitle = selectedType.subtitle,
            showBackButton = true,
            onBackClick = onBackClick
        )

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(SmartDiscoveryCollectionType.entries) { type ->
                val count = counts[type] ?: 0
                FilterChip(
                    selected = selectedType == type,
                    onClick = { viewModel.selectCollection(type) },
                    label = { Text("${type.title} ($count)") }
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (insights.isNotEmpty()) {
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = insights.first().title,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "${insights.first().badge} — ${insights.first().reason}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            if (items.isEmpty()) {
                item {
                    Spacer(modifier = Modifier.height(12.dp))
                    EmptyState(
                        title = "No Items in ${selectedType.title}",
                        message = "Index more media or build playback activity to populate this dynamic collection.",
                        icon = Icons.Rounded.AutoAwesome
                    )
                }
            } else {
                items(items, key = { it.id }) { item ->
                    SongListItem(
                        item = item,
                        isCurrentlyPlaying = false,
                        onClick = { onPlayMedia(item, items) },
                        onMoreClick = { onMoreClick(item) },
                        onLongClick = { onMoreClick(item) },
                        onFavoriteToggle = { onToggleFavorite(item) }
                    )
                }
            }
        }
    }
}
