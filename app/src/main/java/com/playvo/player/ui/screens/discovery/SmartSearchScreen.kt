package com.playvo.player.ui.screens.discovery

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.playvo.player.domain.model.MediaItemModel
import com.playvo.player.domain.model.SearchScopeFilter
import com.playvo.player.ui.components.EmptyState
import com.playvo.player.ui.components.MediaXTopBar

@Composable
fun SmartSearchScreen(
    onBackClick: () -> Unit,
    onPlayMedia: (MediaItemModel, List<MediaItemModel>) -> Unit,
    onOpenWatchAndLearnAtTimestamp: (mediaId: String, timestampMs: Long) -> Unit,
    onAskAiAssistant: (query: String) -> Unit,
    viewModel: SmartDiscoveryViewModel = hiltViewModel()
) {
    val query by viewModel.searchQuery.collectAsStateWithLifecycle()
    val scope by viewModel.searchScope.collectAsStateWithLifecycle()
    val hits by viewModel.searchHits.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        MediaXTopBar(
            title = "Smart Search",
            subtitle = "Metadata, Transcripts & Study Notes",
            showBackButton = true,
            onBackClick = onBackClick,
            actions = {
                IconButton(
                    onClick = { onAskAiAssistant(query) },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = "Ask AI Assistant")
                }
            }
        )

        OutlinedTextField(
            value = query,
            onValueChange = viewModel::setSearchQuery,
            placeholder = { Text("Search titles, artists, folders, transcripts, notes...") },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .testTag("smart_search_input")
        )

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(SearchScopeFilter.entries) { filter ->
                FilterChip(
                    selected = scope == filter,
                    onClick = { viewModel.setSearchScope(filter) },
                    label = { Text(filter.label) }
                )
            }
        }

        if (hits.isEmpty()) {
            EmptyState(
                title = "No Matches Found",
                message = "Try another keyword or switch scope chips (e.g., Notes & Captions).",
                icon = Icons.Rounded.Search
            )
        } else {
            val allMatchedItems = hits.map { it.mediaItem }
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(hits, key = { "${it.mediaItem.id}_${it.matchReason}" }) { hit ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                val ts = hit.matchedTimestampMs
                                if (ts != null) {
                                    onOpenWatchAndLearnAtTimestamp(hit.mediaItem.id, ts)
                                } else {
                                    onPlayMedia(hit.mediaItem, allMatchedItems)
                                }
                            },
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = hit.mediaItem.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = hit.matchReason,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Icon(Icons.Rounded.PlayArrow, contentDescription = "Open match")
                        }
                    }
                }
            }
        }
    }
}
