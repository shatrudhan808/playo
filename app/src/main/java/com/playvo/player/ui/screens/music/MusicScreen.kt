package com.playvo.player.ui.screens.music

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.playvo.player.R
import com.playvo.player.domain.model.LibraryPermissionState
import com.playvo.player.domain.model.MediaItemModel
import com.playvo.player.domain.model.PlaylistModel
import com.playvo.player.domain.model.SmartPlaylistType
import com.playvo.player.domain.model.SortOption
import com.playvo.player.domain.model.UiState
import com.playvo.player.ui.components.AlbumCard
import com.playvo.player.ui.components.ArtistCard
import com.playvo.player.ui.components.EmptyState
import com.playvo.player.ui.components.ErrorState
import com.playvo.player.ui.components.FilterChip
import com.playvo.player.ui.components.GenreCard
import com.playvo.player.ui.components.LoadingSkeleton
import com.playvo.player.ui.components.MediaArtworkThumb
import com.playvo.player.ui.components.MediaXTopBar
import com.playvo.player.ui.components.PermissionState
import com.playvo.player.ui.components.SongListItem
import com.playvo.player.ui.components.SortMenu
import com.playvo.player.util.MediaFormatters

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MusicScreen(
    currentPlayingId: String?,
    onSearchClick: () -> Unit,
    onPlaySong: (MediaItemModel, List<MediaItemModel>) -> Unit,
    onShuffleSongs: (List<MediaItemModel>) -> Unit,
    onAlbumClick: (Long, String) -> Unit,
    onArtistClick: (String) -> Unit,
    onGenreClick: (String) -> Unit,
    onPlaylistClick: (Long, String) -> Unit,
    onSmartPlaylistClick: (SmartPlaylistType) -> Unit,
    onPlayBatch: (List<MediaItemModel>) -> Unit,
    onQueueBatch: (List<MediaItemModel>) -> Unit,
    onAddBatchToPlaylist: (List<MediaItemModel>) -> Unit,
    onMediaMoreClick: (MediaItemModel) -> Unit,
    onToggleFavorite: (MediaItemModel) -> Unit,
    onRequestMediaPermission: () -> Unit,
    onPickSafFiles: () -> Unit,
    contentBottomPadding: Dp,
    viewModel: MusicViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val permissionState by viewModel.permissionState.collectAsStateWithLifecycle()
    val selectedIds by viewModel.selectedMediaIds.collectAsStateWithLifecycle()

    LifecycleResumeEffect(Unit) {
        viewModel.onResume()
        onPauseOrDispose {}
    }

    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var pendingDeletePlaylist by remember { mutableStateOf<PlaylistModel?>(null) }
    var isRefreshing by remember { mutableStateOf(false) }
    val refreshScope = rememberCoroutineScope()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("music_screen"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        MediaXTopBar(
            title = stringResource(R.string.music_title),
            subtitle = (uiState as? UiState.Success)?.data?.let { "${it.songs.size} tracks • ${it.albums.size} albums" },
            onSearchClick = onSearchClick,
            actions = {
                if (selectedTab == MusicTab.PLAYLISTS) {
                    IconButton(
                        onClick = { showCreatePlaylistDialog = true },
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("music_create_playlist_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.action_create_playlist), tint = MaterialTheme.colorScheme.primary)
                    }
                } else if (selectedTab == MusicTab.SONGS) {
                    val songs = (uiState as? UiState.Success)?.data?.songs.orEmpty()
                    if (songs.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                if (selectedIds.isEmpty()) viewModel.toggleSelection(songs.first().id)
                                else viewModel.clearSelection()
                            },
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("music_toggle_select_mode")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Checklist,
                                contentDescription = "Multi-select tracks",
                                tint = if (selectedIds.isNotEmpty()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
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
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MusicTab.entries.forEach { tab ->
                    FilterChip(
                        label = tab.label,
                        selected = selectedTab == tab,
                        onClick = { viewModel.selectTab(tab) }
                    )
                }
            }

            PullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = {
                    if (!isRefreshing) {
                        isRefreshing = true
                        viewModel.refreshAndScan()
                        refreshScope.launch {
                            delay(600L)
                            isRefreshing = false
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
            when (val state = uiState) {
                is UiState.Loading -> LoadingSkeleton(itemCount = 6)
                is UiState.Error -> ErrorState(
                    title = stringResource(R.string.error_generic_title),
                    message = state.message,
                    onRetry = { viewModel.refreshAndScan() }
                )
                is UiState.Success -> {
                val data = state.data
                when (selectedTab) {
                    MusicTab.SONGS -> {
                        if (data.songs.isEmpty()) {
                            MusicEmptyOrPermission(permissionState, onRequestMediaPermission, onPickSafFiles) { viewModel.refreshAndScan() }
                        } else {
                            if (selectedIds.isNotEmpty()) {
                                val selectedItems = data.songs.filter { it.id in selectedIds }
                                MultiSelectActionBar(
                                    selectedCount = selectedIds.size,
                                    onSelectAll = { viewModel.selectAllSongs(data.songs) },
                                    onPlaySelected = {
                                        if (selectedItems.isNotEmpty()) onPlayBatch(selectedItems)
                                        viewModel.clearSelection()
                                    },
                                    onQueueSelected = {
                                        if (selectedItems.isNotEmpty()) onQueueBatch(selectedItems)
                                        viewModel.clearSelection()
                                    },
                                    onAddSelectedToPlaylist = {
                                        if (selectedItems.isNotEmpty()) onAddBatchToPlaylist(selectedItems)
                                        viewModel.clearSelection()
                                    },
                                    onFavoriteSelected = { viewModel.setFavoritesBatch(true) },
                                    onClearSelection = viewModel::clearSelection
                                )
                            } else {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .clip(RoundedCornerShape(14.dp))
                                            .clickable { onShuffleSongs(data.songs) }
                                            .testTag("music_shuffle_all_button"),
                                        color = MaterialTheme.colorScheme.primary
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(Icons.Rounded.Shuffle, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(18.dp))
                                            Text(stringResource(R.string.music_shuffle_all), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onPrimary)
                                        }
                                    }

                                    SortMenu(
                                        currentOption = data.sortOption,
                                        currentDirection = data.sortDirection,
                                        onSortSelected = { opt, dir -> viewModel.setSort(opt, dir) },
                                        options = SortOption.entries
                                    )
                                }
                            }

                            val inSelectMode = selectedIds.isNotEmpty()

                            LazyColumn(
                                modifier = Modifier.fillMaxSize().testTag("music_songs_list"),
                                contentPadding = PaddingValues(bottom = contentBottomPadding + 16.dp)
                            ) {
                                items(
                                    items = data.songs,
                                    key = { it.id }
                                ) { song ->
                                    val isSelected = song.id in selectedIds
                                    SongListItem(
                                        item = song,
                                        isCurrentlyPlaying = song.id == currentPlayingId,
                                        selectionMode = inSelectMode,
                                        isSelected = isSelected,
                                        onLongClick = {
                                            if (inSelectMode) viewModel.toggleSelection(song.id)
                                            else onMediaMoreClick(song)
                                        },
                                        onClick = {
                                            if (inSelectMode) viewModel.toggleSelection(song.id)
                                            else onPlaySong(song, data.songs)
                                        },
                                        onMoreClick = { onMediaMoreClick(song) },
                                        onFavoriteToggle = { onToggleFavorite(song) },
                                        modifier = Modifier.padding(horizontal = 4.dp)
                                    )
                                }
                            }
                        }
                    }

                    MusicTab.ALBUMS -> {
                        if (data.albums.isEmpty()) {
                            MusicEmptyOrPermission(permissionState, onRequestMediaPermission, onPickSafFiles) { viewModel.refreshAndScan() }
                        } else {
                            LazyVerticalGrid(
                                columns = GridCells.Adaptive(minSize = 156.dp),
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = contentBottomPadding + 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                items(data.albums, key = { "${it.id}_${it.title}" }) { album ->
                                    AlbumCard(album = album, onClick = { onAlbumClick(album.id, album.title) })
                                }
                            }
                        }
                    }

                    MusicTab.ARTISTS -> {
                        if (data.artists.isEmpty()) {
                            MusicEmptyOrPermission(permissionState, onRequestMediaPermission, onPickSafFiles) { viewModel.refreshAndScan() }
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = contentBottomPadding + 16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(data.artists, key = { it.name }) { artist ->
                                    ArtistCard(artist = artist, onClick = { onArtistClick(artist.name) })
                                }
                            }
                        }
                    }

                    MusicTab.GENRES -> {
                        if (data.genres.isEmpty()) {
                            EmptyState(
                                title = "No Genres Indexed",
                                message = "Audio files with genre metadata will appear grouped here after scanning.",
                                icon = Icons.Rounded.Category
                            )
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = contentBottomPadding + 16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(data.genres, key = { it.name }) { genre ->
                                    GenreCard(genre = genre, onClick = { onGenreClick(genre.name) })
                                }
                            }
                        }
                    }

                    MusicTab.PLAYLISTS -> {
                        if (data.playlists.isEmpty()) {
                            EmptyState(
                                title = "No Playlists Yet",
                                message = "Create custom playlists to organize mixes, workouts, or focus sessions.",
                                icon = Icons.AutoMirrored.Rounded.PlaylistPlay,
                                primaryActionLabel = stringResource(R.string.action_create_playlist),
                                onPrimaryAction = { showCreatePlaylistDialog = true }
                            )
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = contentBottomPadding + 16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(data.playlists, key = { it.id }) { playlist ->
                                    PlaylistRowCard(
                                        playlist = playlist,
                                        onClick = { onPlaylistClick(playlist.id, playlist.name) },
                                        onDeleteClick = { pendingDeletePlaylist = playlist }
                                    )
                                }
                            }
                        }
                    }

                    MusicTab.SMART -> {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = contentBottomPadding + 16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(SmartPlaylistType.entries, key = { it.name }) { smartType ->
                                SmartPlaylistCard(
                                    type = smartType,
                                    onClick = { onSmartPlaylistClick(smartType) }
                                )
                            }
                        }
                    }

                    MusicTab.FAVORITES -> {
                        if (data.favorites.isEmpty()) {
                            EmptyState(
                                title = "No Favorites Yet",
                                message = "Tap the heart icon on any song or video to pin it here for instant replay.",
                                icon = Icons.Rounded.Favorite
                            )
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(bottom = contentBottomPadding + 16.dp)
                            ) {
                                items(data.favorites, key = { it.id }) { item ->
                                    SongListItem(
                                        item = item,
                                        isCurrentlyPlaying = item.id == currentPlayingId,
                                        onClick = { onPlaySong(item, data.favorites) },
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
        }
    }

    if (showCreatePlaylistDialog) {
        CreatePlaylistDialog(
            onDismiss = { showCreatePlaylistDialog = false },
            onConfirm = { name ->
                viewModel.createPlaylist(name)
                showCreatePlaylistDialog = false
            }
        )
    }

    pendingDeletePlaylist?.let { playlist ->
        AlertDialog(
            onDismissRequest = { pendingDeletePlaylist = null },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Delete playlist?") },
            text = { Text("Remove \"${playlist.name}\"? Your audio and video files will remain on your device.") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deletePlaylist(playlist.id)
                        pendingDeletePlaylist = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("playlist_delete_confirm")
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeletePlaylist = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun MusicEmptyOrPermission(
    permissionState: LibraryPermissionState,
    onRequestMediaPermission: () -> Unit,
    onPickSafFiles: () -> Unit,
    onRescan: () -> Unit
) {
    if (permissionState == LibraryPermissionState.DENIED) {
        PermissionState(
            title = stringResource(R.string.permission_denied_title),
            message = stringResource(R.string.permission_denied_message),
            onGrantClick = onRequestMediaPermission,
            onPickFilesClick = onPickSafFiles
        )
    } else {
        EmptyState(
            title = stringResource(R.string.empty_library_title),
            message = stringResource(R.string.empty_library_message),
            primaryActionLabel = stringResource(R.string.home_rescan),
            onPrimaryAction = onRescan,
            secondaryActionLabel = stringResource(R.string.onboarding_cta_pick_files),
            onSecondaryAction = onPickSafFiles
        )
    }
}

@Composable
fun PlaylistRowCard(
    playlist: PlaylistModel,
    onClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag("playlist_card_${playlist.id}"),
        color = MaterialTheme.colorScheme.surface
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MediaArtworkThumb(
                artworkUri = playlist.coverUriString,
                mediaType = com.playvo.player.domain.model.MediaType.AUDIO,
                modifier = Modifier.size(52.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(playlist.name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val meta = if (playlist.totalDurationMs > 0L) {
                    "${playlist.itemCount} items • ${MediaFormatters.formatDuration(playlist.totalDurationMs)}"
                } else {
                    "${playlist.itemCount} items"
                }
                Text(meta, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(
                onClick = onDeleteClick,
                modifier = Modifier.minimumInteractiveComponentSize().testTag("playlist_delete_${playlist.id}")
            ) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete playlist", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
fun CreatePlaylistDialog(
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text(stringResource(R.string.action_create_playlist), style = MaterialTheme.typography.headlineSmall) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Playlist name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("playlist_name_input")
            )
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(name) },
                enabled = name.isNotBlank(),
                modifier = Modifier.testTag("playlist_create_confirm")
            ) { Text("Create") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
