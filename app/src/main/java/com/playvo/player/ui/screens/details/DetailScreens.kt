package com.playvo.player.ui.screens.details

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.playvo.player.R
import com.playvo.player.domain.model.MediaItemModel
import com.playvo.player.domain.model.PlaylistModel
import com.playvo.player.ui.components.EmptyState
import com.playvo.player.ui.components.MediaXTopBar
import com.playvo.player.ui.components.SongListItem
import com.playvo.player.ui.screens.music.CreatePlaylistDialog
import com.playvo.player.ui.screens.music.PlaylistRowCard
import com.playvo.player.util.MediaFormatters

@Composable
fun MediaCollectionDetailScreen(
    title: String,
    subtitle: String,
    itemsFlow: kotlinx.coroutines.flow.Flow<List<MediaItemModel>>,
    currentPlayingId: String?,
    onBackClick: () -> Unit,
    onPlayMedia: (MediaItemModel, List<MediaItemModel>) -> Unit,
    onMediaMoreClick: (MediaItemModel) -> Unit,
    onToggleFavorite: (MediaItemModel) -> Unit,
    contentBottomPadding: Dp,
    playlistIdForRemoval: Long? = null,
    detailsViewModel: DetailsViewModel = hiltViewModel()
) {
    val items by itemsFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val playlists by detailsViewModel.playlists.collectAsStateWithLifecycle()
    val effectiveTitle = if (playlistIdForRemoval != null) {
        playlists.firstOrNull { it.id == playlistIdForRemoval }?.name ?: title
    } else title
    val totalDurationMs = remember(items) { items.sumOf { it.durationMs.coerceAtLeast(0L) } }
    var showRenameDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("collection_detail_screen"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        MediaXTopBar(
            title = effectiveTitle,
            subtitle = "$subtitle • ${items.size} items • ${MediaFormatters.formatDuration(totalDurationMs)}",
            showBackButton = true,
            onBackClick = onBackClick,
            actions = {
                if (playlistIdForRemoval != null) {
                    IconButton(
                        onClick = { showRenameDialog = true },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("playlist_rename_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = "Rename playlist",
                            tint = MaterialTheme.colorScheme.primary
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
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = { onPlayMedia(items.first(), items) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("detail_play_all_button")
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Play All")
                    }
                    OutlinedButton(
                        onClick = {
                            val shuffled = items.shuffled()
                            onPlayMedia(shuffled.first(), shuffled)
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("detail_shuffle_button")
                    ) {
                        Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Shuffle")
                    }
                }
            }

            if (items.isEmpty()) {
                EmptyState(
                    title = "Nothing Here Yet",
                    message = "No playable tracks or videos are currently inside this collection."
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = contentBottomPadding + 16.dp)
                ) {
                    itemsIndexed(items, key = { _, item -> item.id }) { index, media ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SongListItem(
                                item = media,
                                isCurrentlyPlaying = media.id == currentPlayingId,
                                onClick = { onPlayMedia(media, items) },
                                onMoreClick = { onMediaMoreClick(media) },
                                onLongClick = { onMediaMoreClick(media) },
                                onFavoriteToggle = if (playlistIdForRemoval == null) {
                                    { onToggleFavorite(media) }
                                } else {
                                    null
                                },
                                modifier = Modifier.weight(1f).padding(horizontal = 4.dp)
                            )
                            if (playlistIdForRemoval != null) {
                                var menuExpanded by remember { mutableStateOf(false) }
                                Box {
                                    IconButton(
                                        onClick = { menuExpanded = true },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("playlist_item_actions_$index")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Tune,
                                            contentDescription = "Reorder or remove track",
                                            tint = MaterialTheme.colorScheme.secondary
                                        )
                                    }
                                    DropdownMenu(
                                        expanded = menuExpanded,
                                        onDismissRequest = { menuExpanded = false },
                                        modifier = Modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text("Move up") },
                                            enabled = index > 0,
                                            leadingIcon = { Icon(Icons.Rounded.ArrowUpward, contentDescription = null) },
                                            onClick = {
                                                menuExpanded = false
                                                if (index > 0) detailsViewModel.reorderPlaylistTrack(playlistIdForRemoval, index, index - 1)
                                            },
                                            modifier = Modifier.testTag("playlist_move_up_$index")
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Move down") },
                                            enabled = index < items.lastIndex,
                                            leadingIcon = { Icon(Icons.Rounded.ArrowDownward, contentDescription = null) },
                                            onClick = {
                                                menuExpanded = false
                                                if (index < items.lastIndex) detailsViewModel.reorderPlaylistTrack(playlistIdForRemoval, index, index + 1)
                                            },
                                            modifier = Modifier.testTag("playlist_move_down_$index")
                                        )
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = "Remove from playlist",
                                                    color = MaterialTheme.colorScheme.error
                                                )
                                            },
                                            leadingIcon = {
                                                Icon(
                                                    Icons.Rounded.RemoveCircleOutline,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.error
                                                )
                                            },
                                            onClick = {
                                                menuExpanded = false
                                                detailsViewModel.removeFromPlaylist(playlistIdForRemoval, media.id)
                                            },
                                            modifier = Modifier.testTag("playlist_remove_$index")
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

    if (showRenameDialog && playlistIdForRemoval != null) {
        var newName by remember(effectiveTitle) { mutableStateOf(effectiveTitle) }
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Rename Playlist") },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text("Playlist name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("playlist_rename_input")
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newName.isNotBlank()) {
                            detailsViewModel.renamePlaylist(playlistIdForRemoval, newName)
                            showRenameDialog = false
                        }
                    },
                    enabled = newName.isNotBlank(),
                    modifier = Modifier.testTag("playlist_rename_confirm")
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showRenameDialog = false }) { Text("Cancel") } }
        )
    }
}

@Composable
fun PlaylistsScreen(
    onBackClick: () -> Unit,
    onPlaylistClick: (Long, String) -> Unit,
    contentBottomPadding: Dp,
    viewModel: DetailsViewModel = hiltViewModel()
) {
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    var showCreateDialog by remember { mutableStateOf(false) }
    var pendingDeletePlaylist by remember { mutableStateOf<PlaylistModel?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("playlists_screen"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        MediaXTopBar(
            title = stringResource(R.string.home_playlists),
            subtitle = "${playlists.size} playlists",
            showBackButton = true,
            onBackClick = onBackClick,
            actions = {
                IconButton(
                    onClick = { showCreateDialog = true },
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("playlists_add_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.action_create_playlist), tint = MaterialTheme.colorScheme.primary)
                }
            }
        )

        Column(
            modifier = Modifier
                .widthIn(max = 840.dp)
                .fillMaxWidth()
                .weight(1f)
        ) {
            if (playlists.isEmpty()) {
                EmptyState(
                    title = "No Playlists Created",
                    message = "Tap + to create a playlist for your favorite audio tracks and videos.",
                    icon = Icons.AutoMirrored.Rounded.PlaylistPlay,
                    primaryActionLabel = stringResource(R.string.action_create_playlist),
                    onPrimaryAction = { showCreateDialog = true }
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = contentBottomPadding + 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(playlists, key = { it.id }) { playlist ->
                        PlaylistRowCard(
                            playlist = playlist,
                            onClick = { onPlaylistClick(playlist.id, playlist.name) },
                            onDeleteClick = { pendingDeletePlaylist = playlist }
                        )
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreatePlaylistDialog(
            onDismiss = { showCreateDialog = false },
            onConfirm = { name -> viewModel.createPlaylist(name); showCreateDialog = false }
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
fun FavoritesScreen(
    currentPlayingId: String?,
    onBackClick: () -> Unit,
    onPlayMedia: (MediaItemModel, List<MediaItemModel>) -> Unit,
    onMediaMoreClick: (MediaItemModel) -> Unit,
    onToggleFavorite: (MediaItemModel) -> Unit,
    contentBottomPadding: Dp,
    viewModel: DetailsViewModel = hiltViewModel()
) {
    val favorites by viewModel.favorites.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("favorites_screen"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        MediaXTopBar(title = stringResource(R.string.home_favorites), subtitle = "${favorites.size} items", showBackButton = true, onBackClick = onBackClick)
        Column(
            modifier = Modifier
                .widthIn(max = 840.dp)
                .fillMaxWidth()
                .weight(1f)
        ) {
            if (favorites.isEmpty()) {
                EmptyState(
                    title = "No Favorites Yet",
                    message = "Favorite any song or video from the library or player to keep it close.",
                    icon = Icons.Rounded.Favorite
                )
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = { onPlayMedia(favorites.first(), favorites) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("favorites_play_all_button")
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Play All")
                    }
                    OutlinedButton(
                        onClick = {
                            val shuffled = favorites.shuffled()
                            onPlayMedia(shuffled.first(), shuffled)
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("favorites_shuffle_button")
                    ) {
                        Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Shuffle")
                    }
                }
                LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = contentBottomPadding + 16.dp)) {
                    items(favorites, key = { it.id }) { item ->
                        SongListItem(
                            item = item,
                            isCurrentlyPlaying = item.id == currentPlayingId,
                            onClick = { onPlayMedia(item, favorites) },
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

@Composable
fun HistoryScreen(
    currentPlayingId: String?,
    onBackClick: () -> Unit,
    onPlayMedia: (MediaItemModel, List<MediaItemModel>) -> Unit,
    onMediaMoreClick: (MediaItemModel) -> Unit,
    onToggleFavorite: (MediaItemModel) -> Unit,
    contentBottomPadding: Dp,
    viewModel: DetailsViewModel = hiltViewModel()
) {
    val history by viewModel.history.collectAsStateWithLifecycle()
    var showClearConfirm by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("history_screen"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        MediaXTopBar(
            title = stringResource(R.string.home_history),
            subtitle = "${history.size} recent plays",
            showBackButton = true,
            onBackClick = onBackClick,
            actions = {
                if (history.isNotEmpty()) {
                    IconButton(
                        onClick = { showClearConfirm = true },
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("history_clear_button")
                    ) {
                        Icon(Icons.Rounded.DeleteSweep, contentDescription = stringResource(R.string.settings_clear_history), tint = MaterialTheme.colorScheme.error)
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
            if (history.isEmpty()) {
                EmptyState(title = "No Playback History", message = "Recently played songs and videos will appear here automatically.", icon = Icons.Rounded.History)
            } else {
                val mediaList = remember(history) { history.map { it.mediaItem } }
                LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = contentBottomPadding + 16.dp)) {
                    items(history, key = { it.historyId }) { entry ->
                        SongListItem(
                            item = entry.mediaItem,
                            isCurrentlyPlaying = entry.mediaItem.id == currentPlayingId,
                            onClick = { onPlayMedia(entry.mediaItem, mediaList) },
                            onMoreClick = { onMediaMoreClick(entry.mediaItem) },
                            onLongClick = { onMediaMoreClick(entry.mediaItem) },
                            onFavoriteToggle = { onToggleFavorite(entry.mediaItem) },
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                    }
                }
            }
        }
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Clear playback history?") },
            text = { Text("This removes your playback history list. Your media files and playlists will not be affected.") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.clearHistory()
                        showClearConfirm = false
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("history_clear_confirm")
                ) { Text("Clear") }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) { Text("Cancel") }
            }
        )
    }
}
