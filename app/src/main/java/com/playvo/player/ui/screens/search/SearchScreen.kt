package com.playvo.player.ui.screens.search

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.playvo.player.R
import com.playvo.player.domain.model.MediaItemModel
import com.playvo.player.domain.model.MediaType
import com.playvo.player.ui.components.EmptyState
import com.playvo.player.ui.components.FilterChip
import com.playvo.player.ui.components.MediaXTopBar
import com.playvo.player.ui.components.SearchBar
import com.playvo.player.ui.components.SongListItem
import com.playvo.player.ui.components.VideoListItem

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(
    currentPlayingId: String?,
    onBackClick: () -> Unit,
    onPlayMedia: (MediaItemModel, List<MediaItemModel>) -> Unit,
    onMediaMoreClick: (MediaItemModel) -> Unit,
    onToggleFavorite: (MediaItemModel) -> Unit,
    contentBottomPadding: Dp,
    viewModel: SearchViewModel = hiltViewModel()
) {
    val query by viewModel.query.collectAsStateWithLifecycle()
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    val results by viewModel.results.collectAsStateWithLifecycle()
    val recentSearches by viewModel.recentSearches.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("search_screen")
    ) {
        MediaXTopBar(
            title = stringResource(R.string.action_search),
            showBackButton = true,
            onBackClick = onBackClick
        )

        Column(
            modifier = Modifier
                .widthIn(max = 840.dp)
                .fillMaxWidth()
                .weight(1f)
                .align(Alignment.CenterHorizontally)
        ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
            SearchBar(
                query = query,
                onQueryChange = viewModel::updateQuery,
                onSearchSubmit = { viewModel.commitSearch() }
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SearchFilter.entries.forEach { option ->
                    FilterChip(
                        label = option.label,
                        selected = filter == option,
                        onClick = { viewModel.selectFilter(option) }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        when {
            query.isBlank() && recentSearches.isNotEmpty() -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .testTag("search_recent_section")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Recent searches",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        TextButton(
                            onClick = viewModel::clearRecentSearches,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("search_clear_recent_button")
                        ) {
                            Text("Clear")
                        }
                    }
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        recentSearches.forEach { term ->
                            FilterChip(
                                label = term,
                                selected = false,
                                onClick = {
                                    viewModel.updateQuery(term)
                                    viewModel.commitSearch(term)
                                },
                                leadingIcon = Icons.Rounded.History
                            )
                        }
                    }
                }
            }
            query.isBlank() -> {
                EmptyState(
                    title = "Find Any Track or Video",
                    message = "Search across song titles, artists, albums, video names, and storage folders.",
                    icon = Icons.Rounded.Search
                )
            }
            results.isEmpty() -> {
                EmptyState(
                    title = stringResource(R.string.empty_search_title),
                    message = stringResource(R.string.empty_search_message),
                    icon = Icons.Rounded.Search
                )
            }
            else -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = contentBottomPadding + 16.dp)
                ) {
                    items(results, key = { it.id }) { item ->
                        if (item.type == MediaType.VIDEO) {
                            VideoListItem(
                                item = item,
                                onClick = {
                                    viewModel.commitSearch()
                                    onPlayMedia(item, results)
                                },
                                onMoreClick = { onMediaMoreClick(item) },
                                onLongClick = { onMediaMoreClick(item) },
                                showResumeProgress = true,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                            )
                        } else {
                            SongListItem(
                                item = item,
                                isCurrentlyPlaying = item.id == currentPlayingId,
                                onClick = {
                                    viewModel.commitSearch()
                                    onPlayMedia(item, results)
                                },
                                onMoreClick = { onMediaMoreClick(item) },
                                onLongClick = { onMediaMoreClick(item) },
                                onFavoriteToggle = { onToggleFavorite(item) },
                                modifier = Modifier.padding(horizontal = 4.dp)
                            )
                        }
                    }
                }
            }
        }
        }
    }
}
