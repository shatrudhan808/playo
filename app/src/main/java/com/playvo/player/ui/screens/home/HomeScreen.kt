package com.playvo.player.ui.screens.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.playvo.player.R
import com.playvo.player.domain.model.HomeFeedModel
import com.playvo.player.domain.model.LibraryPermissionState
import com.playvo.player.domain.model.MediaItemModel
import com.playvo.player.domain.model.PlaylistModel
import com.playvo.player.domain.model.UiState
import com.playvo.player.ui.components.EmptyState
import com.playvo.player.ui.components.ErrorState
import com.playvo.player.ui.components.FilterChip
import com.playvo.player.ui.components.LoadingSkeleton
import com.playvo.player.ui.components.MediaCard
import com.playvo.player.ui.components.MediaXTopBar
import com.playvo.player.ui.components.PermissionState
import com.playvo.player.ui.components.SectionHeader
import com.playvo.player.ui.components.ShareAppBottomSheet

@Composable
fun HomeScreen(
    currentPlayingId: String?,
    onSearchClick: () -> Unit,
    onOpenFavorites: () -> Unit,
    onOpenPlaylists: () -> Unit,
    onOpenPlaylist: (Long, String) -> Unit = { _, _ -> onOpenPlaylists() },
    onOpenHistory: () -> Unit,
    onOpenRecycleBin: () -> Unit = {},
    onOpenVideos: () -> Unit,
    onOpenMusic: () -> Unit,
    onOpenVault: (() -> Unit)? = null,
    onOpenAiAssistant: (() -> Unit)? = null,
    onOpenSmartDiscovery: (() -> Unit)? = null,
    onOpenConnectedDevices: (() -> Unit)? = null,
    onPlayMedia: (MediaItemModel, List<MediaItemModel>) -> Unit,
    onMediaMoreClick: (MediaItemModel) -> Unit,
    onToggleFavorite: (MediaItemModel) -> Unit,
    onRequestMediaPermission: () -> Unit,
    onPickSafFiles: () -> Unit,
    onShowMessage: (String) -> Unit = {},
    contentBottomPadding: Dp,
    viewModel: HomeViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val permissionState by viewModel.permissionState.collectAsStateWithLifecycle()
    val isScanning by viewModel.isScanning.collectAsStateWithLifecycle()

    LifecycleResumeEffect(Unit) {
        viewModel.onResume()
        onPauseOrDispose {}
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("home_screen")
    ) {
        MediaXTopBar(
            title = stringResource(R.string.app_name),
            subtitle = stringResource(R.string.home_greeting),
            leadingBrandLogo = true,
            onSearchClick = onSearchClick,
            actions = {
                IconButton(
                    onClick = onPickSafFiles,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("home_open_saf_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FolderOpen,
                        contentDescription = stringResource(R.string.onboarding_cta_pick_files),
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
            }
        )

        if (isScanning) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )
        }

        when (val state = uiState) {
            is UiState.Loading -> LoadingSkeleton(itemCount = 6)
            is UiState.Error -> ErrorState(
                title = stringResource(R.string.error_generic_title),
                message = state.message,
                onRetry = { viewModel.refreshPermissionAndScan() }
            )
            is UiState.Success -> {
                HomeFeedContent(
                    feed = state.data,
                    permissionState = permissionState,
                    currentPlayingId = currentPlayingId,
                    isRefreshing = isScanning,
                    onOpenFavorites = onOpenFavorites,
                    onOpenPlaylists = onOpenPlaylists,
                    onOpenPlaylist = onOpenPlaylist,
                    onOpenHistory = onOpenHistory,
                    onOpenRecycleBin = onOpenRecycleBin,
                    onOpenVideos = onOpenVideos,
                    onOpenMusic = onOpenMusic,
                    onOpenVault = onOpenVault,
                    onOpenAiAssistant = onOpenAiAssistant,
                    onOpenSmartDiscovery = onOpenSmartDiscovery,
                    onOpenConnectedDevices = onOpenConnectedDevices,
                    onPlayMedia = onPlayMedia,
                    onMediaMoreClick = onMediaMoreClick,
                    onToggleFavorite = onToggleFavorite,
                    onRequestMediaPermission = onRequestMediaPermission,
                    onPickSafFiles = onPickSafFiles,
                    onRescan = { viewModel.refreshPermissionAndScan() },
                    contentBottomPadding = contentBottomPadding
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HomeFeedContent(
    feed: HomeFeedModel,
    permissionState: LibraryPermissionState,
    currentPlayingId: String?,
    onOpenFavorites: () -> Unit,
    onOpenPlaylists: () -> Unit,
    onOpenPlaylist: (Long, String) -> Unit,
    onOpenHistory: () -> Unit,
    onOpenVideos: () -> Unit,
    onOpenMusic: () -> Unit,
    onPlayMedia: (MediaItemModel, List<MediaItemModel>) -> Unit,
    onMediaMoreClick: (MediaItemModel) -> Unit,
    onToggleFavorite: (MediaItemModel) -> Unit,
    onRequestMediaPermission: () -> Unit,
    onPickSafFiles: () -> Unit,
    onRescan: () -> Unit,
    contentBottomPadding: Dp,
    onOpenRecycleBin: () -> Unit = {},
    isRefreshing: Boolean = false,
    onOpenVault: (() -> Unit)? = null,
    onOpenAiAssistant: (() -> Unit)? = null,
    onOpenSmartDiscovery: (() -> Unit)? = null,
    onOpenConnectedDevices: (() -> Unit)? = null
) {
    val hasFavorites = feed.favoriteCount > 0 || feed.favorites.isNotEmpty()
    val hasPlaylists = feed.playlistCount > 0 || feed.playlists.isNotEmpty()
    val hasHistory = feed.historyCount > 0
    val hasRecycleBin = feed.recycleBinCount > 0
    val hasAnyShortcut = hasFavorites || hasPlaylists || hasHistory || hasRecycleBin

    var selectedVideoAppId by rememberSaveable { mutableStateOf<String?>(null) }
    val activeVideoAppId = selectedVideoAppId?.takeIf { id ->
        feed.videoAppGroups.any { it.id == id }
    }
    val visibleVideoAppGroups = remember(feed.videoAppGroups, activeVideoAppId) {
        if (activeVideoAppId == null) {
            feed.videoAppGroups
        } else {
            feed.videoAppGroups.filter { it.id == activeVideoAppId }
        }
    }

    val hasAnyMedia = feed.recentlyAdded.isNotEmpty() ||
        feed.videoAppGroups.isNotEmpty() ||
        feed.continueWatching.isNotEmpty() ||
        feed.favorites.isNotEmpty() ||
        feed.playlists.isNotEmpty() ||
        feed.totalAudioCount > 0 ||
        feed.totalVideoCount > 0

    var pullRefreshing by remember { mutableStateOf(false) }
    val refreshScope = rememberCoroutineScope()

    PullToRefreshBox(
        isRefreshing = isRefreshing || pullRefreshing,
        onRefresh = {
            if (!pullRefreshing) {
                pullRefreshing = true
                onRescan()
                refreshScope.launch {
                    delay(600L)
                    pullRefreshing = false
                }
            }
        },
        modifier = Modifier.fillMaxSize()
    ) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("home_feed_list"),
        contentPadding = PaddingValues(bottom = contentBottomPadding + 20.dp)
    ) {
        if (permissionState == LibraryPermissionState.PARTIAL) {
            item(key = "partial_media_banner") {
                PartialMediaAccessBanner(onGrantFullAccess = onRequestMediaPermission)
            }
        }

        item {
            val resumeCandidate = feed.continueWatching.firstOrNull() ?: feed.recentlyAdded.firstOrNull()
            HomeHeroCard(
                totalAudio = feed.totalAudioCount,
                totalVideo = feed.totalVideoCount,
                resumeItem = resumeCandidate,
                onResumeClick = {
                    if (resumeCandidate != null) {
                        val queue = if (feed.continueWatching.contains(resumeCandidate)) feed.continueWatching else feed.recentlyAdded
                        onPlayMedia(resumeCandidate, queue)
                    }
                },
                onPickSafFiles = onPickSafFiles,
                onRescan = onRescan
            )
        }

        val hasQuickTools = onOpenVault != null || onOpenAiAssistant != null || onOpenSmartDiscovery != null || onOpenConnectedDevices != null
        if (hasQuickTools) {
            item(key = "home_tools_strip") {
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("home_tools_row"),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (onOpenVault != null) {
                        item(key = "tool_vault") {
                            HomeToolPill(
                                icon = Icons.Rounded.Lock,
                                label = "Vault",
                                onClick = onOpenVault,
                                testTag = "home_tool_vault"
                            )
                        }
                    }
                    if (onOpenAiAssistant != null) {
                        item(key = "tool_ai") {
                            HomeToolPill(
                                icon = Icons.Rounded.AutoAwesome,
                                label = "AI Assist",
                                onClick = onOpenAiAssistant,
                                testTag = "home_tool_ai"
                            )
                        }
                    }
                    if (onOpenSmartDiscovery != null) {
                        item(key = "tool_discover") {
                            HomeToolPill(
                                icon = Icons.Rounded.Explore,
                                label = "Discover",
                                onClick = onOpenSmartDiscovery,
                                testTag = "home_tool_discover"
                            )
                        }
                    }
                    if (onOpenConnectedDevices != null) {
                        item(key = "tool_cast") {
                            HomeToolPill(
                                icon = Icons.Rounded.Cast,
                                label = "Cast",
                                onClick = onOpenConnectedDevices,
                                testTag = "home_tool_devices"
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
            }
        }

        if (hasAnyShortcut) {
            item {
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("home_quick_collections_row"),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (hasFavorites) {
                        item(key = "shortcut_favorites") {
                            CollectionShortcutPill(
                                icon = Icons.Rounded.Favorite,
                                title = stringResource(R.string.home_favorites),
                                count = maxOf(feed.favoriteCount, feed.favorites.size),
                                onClick = onOpenFavorites,
                                testTag = "home_chip_favorites"
                            )
                        }
                    }
                    if (hasPlaylists) {
                        item(key = "shortcut_playlists") {
                            CollectionShortcutPill(
                                icon = Icons.AutoMirrored.Rounded.PlaylistPlay,
                                title = stringResource(R.string.home_playlists),
                                count = maxOf(feed.playlistCount, feed.playlists.size),
                                onClick = onOpenPlaylists,
                                testTag = "home_chip_playlists"
                            )
                        }
                    }
                    if (hasHistory) {
                        item(key = "shortcut_history") {
                            CollectionShortcutPill(
                                icon = Icons.Rounded.History,
                                title = stringResource(R.string.home_history),
                                count = feed.historyCount,
                                onClick = onOpenHistory,
                                testTag = "home_chip_history"
                            )
                        }
                    }
                    if (hasRecycleBin) {
                        item(key = "shortcut_recycle_bin") {
                            CollectionShortcutPill(
                                icon = Icons.Rounded.DeleteOutline,
                                title = stringResource(R.string.recycle_bin_title),
                                count = feed.recycleBinCount,
                                onClick = onOpenRecycleBin,
                                testTag = "home_chip_recycle_bin",
                                isMutedDanger = true
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
            }
        }

        if (permissionState == LibraryPermissionState.DENIED && !hasAnyMedia) {
            item {
                PermissionState(
                    title = stringResource(R.string.permission_denied_title),
                    message = stringResource(R.string.permission_denied_message),
                    onGrantClick = onRequestMediaPermission,
                    onPickFilesClick = onPickSafFiles
                )
            }
        } else if (!hasAnyMedia) {
            item {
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

        if (feed.continueWatching.isNotEmpty()) {
            item {
                SectionHeader(
                    title = stringResource(R.string.home_continue_watching),
                    actionLabel = stringResource(R.string.nav_videos),
                    onActionClick = onOpenVideos
                )
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(feed.continueWatching, key = { "cw_${it.id}" }) { video ->
                        MediaCard(
                            item = video,
                            onClick = { onPlayMedia(video, feed.continueWatching) },
                            onMoreClick = { onMediaMoreClick(video) },
                            onLongClick = { onMediaMoreClick(video) },
                            showResumeProgress = true,
                            modifier = Modifier.width(232.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
        }

        if (hasFavorites && feed.favorites.isNotEmpty()) {
            item {
                SectionHeader(
                    title = stringResource(R.string.home_favorites),
                    actionLabel = "See all",
                    onActionClick = onOpenFavorites,
                    modifier = Modifier.testTag("home_favorites_section")
                )
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(feed.favorites, key = { "fav_${it.id}" }) { favorite ->
                        MediaCard(
                            item = favorite,
                            onClick = { onPlayMedia(favorite, feed.favorites) },
                            onMoreClick = { onMediaMoreClick(favorite) },
                            onLongClick = { onMediaMoreClick(favorite) },
                            modifier = Modifier.width(204.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
        }

        if (hasPlaylists && feed.playlists.isNotEmpty()) {
            item {
                SectionHeader(
                    title = stringResource(R.string.home_playlists),
                    actionLabel = "See all",
                    onActionClick = onOpenPlaylists,
                    modifier = Modifier.testTag("home_playlists_section")
                )
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(feed.playlists, key = { "pl_${it.id}" }) { playlist ->
                        HomePlaylistCard(
                            playlist = playlist,
                            onClick = { onOpenPlaylist(playlist.id, playlist.name) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
        }

        if (feed.recentlyAdded.isNotEmpty()) {
            item {
                SectionHeader(
                    title = stringResource(R.string.home_recently_added),
                    actionLabel = stringResource(R.string.nav_videos),
                    onActionClick = onOpenVideos
                )
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(feed.recentlyAdded, key = { "recent_${it.id}" }) { media ->
                        MediaCard(
                            item = media,
                            onClick = { onPlayMedia(media, feed.recentlyAdded) },
                            onMoreClick = { onMediaMoreClick(media) },
                            onLongClick = { onMediaMoreClick(media) },
                            modifier = Modifier.width(204.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
        }

        if (feed.videoAppGroups.isNotEmpty()) {
            item(key = "videos_by_app_header") {
                SectionHeader(
                    title = stringResource(R.string.home_videos_by_app),
                    actionLabel = stringResource(R.string.nav_videos),
                    onActionClick = onOpenVideos,
                    modifier = Modifier.testTag("home_videos_by_app_section")
                )
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("home_video_app_chips"),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val allCount = maxOf(
                        feed.totalVideoCount,
                        feed.videoAppGroups.sumOf { it.videos.size }
                    )
                    item(key = "app_chip_all") {
                        FilterChip(
                            label = "All ($allCount)",
                            selected = activeVideoAppId == null,
                            onClick = { selectedVideoAppId = null },
                            modifier = Modifier.testTag("home_video_app_chip_all")
                        )
                    }
                    items(feed.videoAppGroups, key = { "app_chip_${it.id}" }) { group ->
                        FilterChip(
                            label = "${group.appName} (${group.videos.size})",
                            selected = activeVideoAppId == group.id,
                            onClick = {
                                selectedVideoAppId = if (activeVideoAppId == group.id) null else group.id
                            },
                            modifier = Modifier.testTag("home_video_app_chip_${group.id}")
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }

            items(visibleVideoAppGroups, key = { "vapp_${it.id}" }) { group ->
                Column(modifier = Modifier.fillMaxWidth()) {
                    SectionHeader(
                        title = group.appName,
                        actionLabel = "${group.videos.size}",
                        onActionClick = {
                            selectedVideoAppId = if (activeVideoAppId == group.id) null else group.id
                        },
                        modifier = Modifier.testTag("home_video_app_heading_${group.id}")
                    )
                    LazyRow(
                        modifier = Modifier.testTag("home_video_app_row_${group.id}"),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(group.videos, key = { "vapp_${group.id}_${it.id}" }) { video ->
                            MediaCard(
                                item = video,
                                onClick = { onPlayMedia(video, group.videos) },
                                onMoreClick = { onMediaMoreClick(video) },
                                onLongClick = { onMediaMoreClick(video) },
                                showResumeProgress = true,
                                modifier = Modifier.width(216.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                }
            }
        }
    }
    }
}

@Composable
private fun PartialMediaAccessBanner(
    onGrantFullAccess: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 8.dp)
            .border(
                1.dp,
                MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f),
                RoundedCornerShape(16.dp)
            )
            .testTag("home_partial_access_banner"),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Limited media access",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Grant full access to see all videos and songs on this device.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            TextButton(
                onClick = onGrantFullAccess,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("home_partial_access_grant_button")
            ) {
                Text("Allow all")
            }
        }
    }
}

@Composable
private fun HomeToolPill(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(12.dp))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
        color = MaterialTheme.colorScheme.surface
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun HomeHeroCard(
    totalAudio: Int,
    totalVideo: Int,
    resumeItem: MediaItemModel?,
    onResumeClick: () -> Unit,
    onPickSafFiles: () -> Unit,
    onRescan: () -> Unit
) {
    val hasMedia = totalAudio > 0 || totalVideo > 0
    val resumeFraction = resumeItem?.let { item ->
        if (item.durationMs > 0L && item.lastPositionMs > 0L) {
            (item.lastPositionMs.toFloat() / item.durationMs.toFloat()).coerceIn(0f, 1f)
        } else null
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .heightIn(min = 148.dp)
            .clip(RoundedCornerShape(24.dp))
            .border(
                1.dp,
                MaterialTheme.colorScheme.primary.copy(alpha = 0.24f),
                RoundedCornerShape(24.dp)
            )
            .testTag("home_hero_card")
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_mediax_hero_wave),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.matchParentSize()
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            MaterialTheme.colorScheme.background.copy(alpha = 0.94f),
                            MaterialTheme.colorScheme.background.copy(alpha = 0.56f)
                        )
                    )
                )
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 148.dp)
                .padding(18.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            if (resumeItem != null) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = if (resumeFraction != null) "Resume Playback" else "Ready to Play",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = resumeItem.title,
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "$totalAudio tracks • $totalVideo videos",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (resumeFraction != null) {
                        Spacer(modifier = Modifier.height(4.dp))
                        LinearProgressIndicator(
                            progress = { resumeFraction },
                            modifier = Modifier
                                .fillMaxWidth(0.75f)
                                .height(3.dp)
                                .clip(RoundedCornerShape(2.dp)),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.outlineVariant
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    HeroActionButton(
                        label = if (resumeFraction != null) "Resume" else "Play Now",
                        icon = Icons.Rounded.PlayArrow,
                        primary = true,
                        onClick = onResumeClick,
                        testTag = "home_hero_primary_action"
                    )
                    HeroActionButton(
                        label = "Pick File",
                        icon = Icons.Rounded.FolderOpen,
                        primary = false,
                        onClick = onPickSafFiles,
                        testTag = "home_hero_secondary_action"
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Media Library",
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = if (hasMedia) {
                            "$totalAudio tracks • $totalVideo videos"
                        } else {
                            "Scan device storage or pick a local file to play"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    HeroActionButton(
                        label = stringResource(R.string.home_rescan),
                        icon = Icons.Rounded.Refresh,
                        primary = true,
                        onClick = onRescan,
                        testTag = "home_hero_primary_action"
                    )
                    HeroActionButton(
                        label = "Pick File",
                        icon = Icons.Rounded.FolderOpen,
                        primary = false,
                        onClick = onPickSafFiles,
                        testTag = "home_hero_secondary_action"
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroActionButton(
    label: String,
    icon: ImageVector,
    primary: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
        color = if (primary) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.9f)
        }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (primary) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(17.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (primary) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun CollectionShortcutPill(
    icon: ImageVector,
    title: String,
    count: Int,
    onClick: () -> Unit,
    testTag: String,
    isMutedDanger: Boolean = false
) {
    val accentColor = if (isMutedDanger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    Surface(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(16.dp))
            .border(1.dp, if (isMutedDanger) accentColor.copy(alpha = 0.35f) else MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
        color = MaterialTheme.colorScheme.surface
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(accentColor.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = accentColor,
                    modifier = Modifier.size(17.dp)
                )
            }
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "$count",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun HomePlaylistCard(
    playlist: PlaylistModel,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .width(176.dp)
            .clip(RoundedCornerShape(18.dp))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag("home_playlist_card_${playlist.id}"),
        color = MaterialTheme.colorScheme.surface
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.28f),
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            )
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (!playlist.coverUriString.isNullOrBlank()) {
                    AsyncImage(
                        model = playlist.coverUriString,
                        contentDescription = playlist.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.PlaylistPlay,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = playlist.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = if (playlist.itemCount == 1) "1 item" else "${playlist.itemCount} items",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
            Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
