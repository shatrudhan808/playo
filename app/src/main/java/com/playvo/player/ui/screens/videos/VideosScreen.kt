package com.playvo.player.ui.screens.videos

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Hd
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.playvo.player.R
import com.playvo.player.domain.model.LibraryPermissionState
import com.playvo.player.domain.model.MediaItemModel
import com.playvo.player.domain.model.SortOption
import com.playvo.player.domain.model.UiState
import com.playvo.player.domain.model.VideoViewMode
import com.playvo.player.ui.components.EmptyState
import com.playvo.player.ui.components.ErrorState
import com.playvo.player.ui.components.FilterChip
import com.playvo.player.ui.components.LoadingSkeleton
import com.playvo.player.ui.components.MediaCard
import com.playvo.player.ui.components.MediaXTopBar
import com.playvo.player.ui.components.PermissionState
import com.playvo.player.ui.components.SortMenu
import com.playvo.player.ui.components.VideoListItem

@Composable
fun VideosScreen(
    onSearchClick: () -> Unit,
    onPlayVideo: (MediaItemModel, List<MediaItemModel>) -> Unit,
    onMediaMoreClick: (MediaItemModel) -> Unit,
    onRequestMediaPermission: () -> Unit,
    onPickVideoViaPicker: () -> Unit,
    contentBottomPadding: Dp,
    viewModel: VideosViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val permissionState by viewModel.permissionState.collectAsStateWithLifecycle()

    LifecycleResumeEffect(Unit) {
        viewModel.onResume()
        onPauseOrDispose {}
    }

    VideosScreenContent(
        uiState = uiState,
        permissionState = permissionState,
        contentBottomPadding = contentBottomPadding,
        onSearchClick = onSearchClick,
        onPlayVideo = onPlayVideo,
        onMediaMoreClick = onMediaMoreClick,
        onRequestMediaPermission = onRequestMediaPermission,
        onPickVideoViaPicker = onPickVideoViaPicker,
        onSelectFilter = viewModel::selectFilter,
        onSetSort = viewModel::setSort,
        onSetViewMode = viewModel::setViewMode,
        onRefreshAndScan = viewModel::refreshAndScan
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun VideosScreenContent(
    uiState: UiState<VideosUiData>,
    permissionState: LibraryPermissionState,
    contentBottomPadding: Dp,
    onSearchClick: () -> Unit,
    onPlayVideo: (MediaItemModel, List<MediaItemModel>) -> Unit,
    onMediaMoreClick: (MediaItemModel) -> Unit,
    onRequestMediaPermission: () -> Unit,
    onPickVideoViaPicker: () -> Unit,
    onSelectFilter: (VideoFilter) -> Unit,
    onSetSort: (SortOption, com.playvo.player.domain.model.SortDirection) -> Unit,
    onRefreshAndScan: () -> Unit,
    onSetViewMode: (VideoViewMode) -> Unit = {}
) {
    val currentViewMode = (uiState as? UiState.Success)?.data?.viewMode ?: VideoViewMode.GRID
    var isRefreshing by remember { mutableStateOf(false) }
    val refreshScope = rememberCoroutineScope()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("videos_screen")
    ) {
        MediaXTopBar(
            title = stringResource(R.string.videos_title),
            subtitle = (uiState as? UiState.Success)?.data?.let { "${it.videos.size} videos" },
            onSearchClick = onSearchClick,
            actions = {
                val successVideos = (uiState as? UiState.Success)?.data?.videos.orEmpty()
                if (successVideos.isNotEmpty()) {
                    IconButton(
                        onClick = { onPlayVideo(successVideos.first(), successVideos) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("videos_play_all_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = "Play All",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                IconButton(
                    onClick = onPickVideoViaPicker,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("videos_pick_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.VideoLibrary,
                        contentDescription = stringResource(R.string.videos_pick_saf),
                        tint = MaterialTheme.colorScheme.secondary
                    )
                }
            }
        )

        when (val state = uiState) {
            is UiState.Loading -> LoadingSkeleton(itemCount = 5)
            is UiState.Error -> ErrorState(
                title = stringResource(R.string.error_generic_title),
                message = state.message,
                onRetry = onRefreshAndScan
            )
            is UiState.Success -> {
                val data = state.data
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .testTag("videos_toolbar_row"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(rememberScrollState())
                            .testTag("videos_filter_row"),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilterChip(
                            label = stringResource(R.string.videos_all),
                            selected = data.filter == VideoFilter.ALL,
                            onClick = { onSelectFilter(VideoFilter.ALL) }
                        )
                        FilterChip(
                            label = stringResource(R.string.videos_recent),
                            selected = data.filter == VideoFilter.RECENT,
                            onClick = { onSelectFilter(VideoFilter.RECENT) }
                        )
                        FilterChip(
                            label = stringResource(R.string.videos_hd),
                            selected = data.filter == VideoFilter.HD,
                            onClick = { onSelectFilter(VideoFilter.HD) },
                            leadingIcon = Icons.Rounded.Hd
                        )
                    }

                    VideoViewModeToggle(
                        viewMode = currentViewMode,
                        onSelectViewMode = onSetViewMode
                    )

                    if (data.videos.isNotEmpty()) {
                        SortMenu(
                            currentOption = data.sortOption,
                            currentDirection = data.sortDirection,
                            onSortSelected = onSetSort,
                            options = listOf(
                                SortOption.DATE_ADDED,
                                SortOption.TITLE,
                                SortOption.DURATION,
                                SortOption.SIZE
                            )
                        )
                    }
                }

                PullToRefreshBox(
                    isRefreshing = isRefreshing,
                    onRefresh = {
                        if (!isRefreshing) {
                            isRefreshing = true
                            onRefreshAndScan()
                            refreshScope.launch {
                                delay(600L)
                                isRefreshing = false
                            }
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                ) {
                    if (data.videos.isEmpty()) {
                        if (permissionState == LibraryPermissionState.DENIED) {
                            PermissionState(
                                title = stringResource(R.string.permission_denied_title),
                                message = stringResource(R.string.permission_denied_message),
                                onGrantClick = onRequestMediaPermission,
                                onPickFilesClick = onPickVideoViaPicker
                            )
                        } else {
                            EmptyState(
                                title = stringResource(R.string.empty_library_title),
                                message = stringResource(R.string.empty_library_message),
                                primaryActionLabel = stringResource(R.string.videos_pick_saf),
                                onPrimaryAction = onPickVideoViaPicker,
                                secondaryActionLabel = stringResource(R.string.home_rescan),
                                onSecondaryAction = onRefreshAndScan
                            )
                        }
                    } else {
                        if (data.viewMode == VideoViewMode.LIST) {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .testTag("videos_list"),
                                contentPadding = PaddingValues(
                                    start = 16.dp,
                                    end = 16.dp,
                                    top = 8.dp,
                                    bottom = contentBottomPadding + 16.dp
                                ),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(
                                    items = data.videos,
                                    key = { it.id },
                                    contentType = { "video_list_item" }
                                ) { video ->
                                    VideoListItem(
                                        item = video,
                                        onClick = { onPlayVideo(video, data.videos) },
                                        onMoreClick = { onMediaMoreClick(video) },
                                        onLongClick = { onMediaMoreClick(video) },
                                        showResumeProgress = true
                                    )
                                }
                            }
                        } else {
                            LazyVerticalGrid(
                                columns = GridCells.Adaptive(minSize = 180.dp),
                                modifier = Modifier
                                    .fillMaxSize()
                                    .testTag("videos_grid"),
                                contentPadding = PaddingValues(
                                    start = 16.dp,
                                    end = 16.dp,
                                    top = 8.dp,
                                    bottom = contentBottomPadding + 16.dp
                                ),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                items(
                                    items = data.videos,
                                    key = { it.id },
                                    contentType = { "video_grid_card" }
                                ) { video ->
                                    MediaCard(
                                        item = video,
                                        onClick = { onPlayVideo(video, data.videos) },
                                        onMoreClick = { onMediaMoreClick(video) },
                                        onLongClick = { onMediaMoreClick(video) },
                                        showResumeProgress = true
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

@Composable
private fun VideoViewModeToggle(
    viewMode: VideoViewMode,
    onSelectViewMode: (VideoViewMode) -> Unit
) {
    val isGrid = viewMode == VideoViewMode.GRID
    val nextMode = if (isGrid) VideoViewMode.LIST else VideoViewMode.GRID
    val icon = if (isGrid) Icons.Rounded.GridView else Icons.AutoMirrored.Rounded.ViewList
    val modeText = if (isGrid) "Grid" else "List"

    FilterChip(
        label = modeText,
        selected = false,
        onClick = { onSelectViewMode(nextMode) },
        leadingIcon = icon,
        testTag = "videos_view_mode_toggle"
    )
}
