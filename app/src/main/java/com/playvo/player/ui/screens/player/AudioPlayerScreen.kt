package com.playvo.player.ui.screens.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.playvo.player.R
import com.playvo.player.domain.model.MediaItemModel
import com.playvo.player.domain.model.MediaType
import com.playvo.player.domain.model.PlaybackState
import com.playvo.player.domain.model.RepeatMode
import com.playvo.player.ui.components.MediaArtworkThumb
import com.playvo.player.ui.components.PlaybackSlider
import com.playvo.player.ui.screens.dsp.EqualizerSheet
import com.playvo.player.ui.screens.lyrics.LyricsSheet
import com.playvo.player.ui.screens.timeline.SmartTimelineSheet
import com.playvo.player.util.MediaFormatters

@Composable
fun AudioPlayerScreen(
    onBackClick: () -> Unit,
    onAddToPlaylist: (MediaItemModel) -> Unit,
    onShowMediaInfo: (MediaItemModel) -> Unit,
    onOpenEqualizerScreen: () -> Unit = {},
    onOpenLyricsScreen: () -> Unit = {},
    onOpenCastPicker: (String?) -> Unit = {},
    viewModel: PlaybackViewModel = hiltViewModel()
) {
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val message by viewModel.playerMessage.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var showSleepTimerSheet by remember { mutableStateOf(false) }
    var showBookmarksSheet by remember { mutableStateOf(false) }
    var showEqualizerSheet by remember { mutableStateOf(false) }
    var showLyricsSheet by remember { mutableStateOf(false) }

    LaunchedEffect(message) {
        message?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.consumeMessage()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AudioPlayerContent(
            playbackState = playbackState,
            onBackClick = onBackClick,
            onTogglePlayPause = viewModel::togglePlayPause,
            onSkipNext = viewModel::skipNext,
            onSkipPrevious = viewModel::skipPrevious,
            onSeekTo = viewModel::seekTo,
            onToggleShuffle = viewModel::toggleShuffle,
            onCycleRepeat = viewModel::cycleRepeatMode,
            onSetSpeed = viewModel::setPlaybackSpeed,
            onToggleFavorite = viewModel::toggleFavorite,
            onAddToPlaylist = onAddToPlaylist,
            onShowMediaInfo = onShowMediaInfo,
            onPlayQueueItemAt = viewModel::playQueueItemAt,
            onMoveQueueItem = viewModel::moveQueueItem,
            onRemoveQueueItem = viewModel::removeFromQueue,
            onClearQueue = viewModel::clearQueue,
            onSaveQueueAsPlaylist = viewModel::saveQueueAsPlaylist,
            onOpenLyrics = { showLyricsSheet = true },
            onOpenEqualizer = { showEqualizerSheet = true },
            onOpenSleepTimer = { showSleepTimerSheet = true },
            onOpenBookmarks = { showBookmarksSheet = true },
            onOpenCastPicker = onOpenCastPicker,
            onRetry = viewModel::retryCurrentMedia
        )

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing)
        )
    }

    if (showSleepTimerSheet) {
        SleepTimerSheet(
            sleepTimer = playbackState.sleepTimer,
            remainingTrackMs = (playbackState.durationMs - playbackState.positionMs).coerceAtLeast(0L),
            onDismiss = { showSleepTimerSheet = false },
            onSetTimer = viewModel::setSleepTimer,
            onCancelTimer = viewModel::cancelSleepTimer
        )
    }

    if (showBookmarksSheet) {
        SmartTimelineSheet(onDismiss = { showBookmarksSheet = false })
    }

    if (showEqualizerSheet) {
        EqualizerSheet(onDismiss = { showEqualizerSheet = false })
    }

    if (showLyricsSheet) {
        LyricsSheet(onDismiss = { showLyricsSheet = false })
    }
}

@Composable
fun AudioPlayerContent(
    playbackState: PlaybackState,
    onBackClick: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onSetSpeed: (Float) -> Unit,
    onToggleFavorite: (MediaItemModel) -> Unit,
    onAddToPlaylist: (MediaItemModel) -> Unit,
    onShowMediaInfo: (MediaItemModel) -> Unit,
    onPlayQueueItemAt: (Int) -> Unit,
    onMoveQueueItem: (Int, Int) -> Unit,
    onRemoveQueueItem: (Int) -> Unit,
    onSaveQueueAsPlaylist: (String) -> Unit,
    onRetry: () -> Unit,
    onClearQueue: (() -> Unit)? = null,
    onOpenLyrics: () -> Unit = {},
    onOpenEqualizer: () -> Unit = {},
    onOpenSleepTimer: () -> Unit = {},
    onOpenBookmarks: () -> Unit = {},
    onOpenCastPicker: (String?) -> Unit = {}
) {
    val current = playbackState.currentItem
    var showQueueSheet by remember { mutableStateOf(false) }
    var showSpeedSheet by remember { mutableStateOf(false) }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.48f),
                        MaterialTheme.colorScheme.surface,
                        MaterialTheme.colorScheme.background
                    )
                )
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .pointerInput(Unit) {
                var totalDragY = 0f
                detectVerticalDragGestures(
                    onDragStart = { totalDragY = 0f },
                    onVerticalDrag = { _, dragAmount ->
                        totalDragY += dragAmount
                    },
                    onDragEnd = {
                        if (totalDragY > 140f) {
                            onBackClick()
                        }
                        totalDragY = 0f
                    }
                )
            }
            .testTag("audio_player_screen"),
        contentAlignment = Alignment.Center
    ) {
        val isCompactLandscape = maxWidth > maxHeight && maxHeight < 520.dp
        if (current == null) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "No Active Audio",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(modifier = Modifier.height(12.dp))
                Surface(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(onClick = onBackClick),
                    color = MaterialTheme.colorScheme.primary
                ) {
                    Text(
                        text = "Return to Library",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
                    )
                }
            }
        } else {
            val repeatLabel = when (playbackState.repeatMode) {
                RepeatMode.OFF -> "Repeat off"
                RepeatMode.ALL -> "Repeat all"
                RepeatMode.ONE -> "Repeat one"
            }
            val shuffleLabel = if (playbackState.shuffleEnabled) "Shuffle on" else "Shuffle off"

            if (isCompactLandscape) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 20.dp, vertical = 6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        IconButton(
                            onClick = onBackClick,
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("audio_player_back")
                        ) {
                            Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = stringResource(R.string.action_back), tint = MaterialTheme.colorScheme.onBackground, modifier = Modifier.size(30.dp))
                        }
                        Text(stringResource(R.string.player_now_playing), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { onOpenCastPicker(current.id) },
                                modifier = Modifier.minimumInteractiveComponentSize().testTag("player_cast_button")
                            ) {
                                Icon(Icons.Rounded.Cast, contentDescription = "Cast to device", tint = MaterialTheme.colorScheme.onBackground)
                            }
                            IconButton(
                                onClick = { onShowMediaInfo(current) },
                                modifier = Modifier.minimumInteractiveComponentSize().testTag("audio_player_info")
                            ) {
                                Icon(Icons.Rounded.Info, contentDescription = stringResource(R.string.action_media_info), tint = MaterialTheme.colorScheme.onBackground)
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxSize().weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(24.dp)
                    ) {
                        Box(
                            modifier = Modifier.fillMaxHeight().padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            MediaArtworkThumb(
                                artworkUri = current.artworkUriString,
                                mediaType = MediaType.AUDIO,
                                cornerRadius = 22.dp,
                                modifier = Modifier
                                    .widthIn(max = 220.dp)
                                    .aspectRatio(1f, matchHeightConstraintsFirst = true)
                                    .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f), RoundedCornerShape(22.dp))
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.Center
                        ) {
                            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(current.title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        text = current.displaySubtitle.ifBlank { stringResource(R.string.player_unknown_artist) },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(
                                    onClick = { onToggleFavorite(current) },
                                    modifier = Modifier.minimumInteractiveComponentSize().testTag("audio_player_favorite")
                                ) {
                                    Icon(
                                        imageVector = if (current.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                        contentDescription = stringResource(R.string.action_favorite),
                                        tint = if (current.isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(
                                    onClick = { onAddToPlaylist(current) },
                                    modifier = Modifier.minimumInteractiveComponentSize().testTag("audio_player_add_playlist")
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, contentDescription = stringResource(R.string.action_add_playlist), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            PlaybackSlider(
                                positionMs = playbackState.positionMs,
                                durationMs = playbackState.durationMs,
                                onSeekTo = onSeekTo
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                IconButton(onClick = onToggleShuffle, modifier = Modifier.minimumInteractiveComponentSize().testTag("audio_player_shuffle")) {
                                    Icon(Icons.Rounded.Shuffle, contentDescription = shuffleLabel, tint = if (playbackState.shuffleEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                IconButton(onClick = onSkipPrevious, modifier = Modifier.size(48.dp).testTag("audio_player_prev")) {
                                    Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous", tint = MaterialTheme.colorScheme.onBackground, modifier = Modifier.size(30.dp))
                                }
                                Surface(
                                    onClick = onTogglePlayPause,
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .size(58.dp)
                                        .semantics { role = Role.Button }
                                        .testTag("audio_player_play_pause")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = if (playbackState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                            contentDescription = stringResource(if (playbackState.isPlaying) R.string.action_pause else R.string.action_play),
                                            tint = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.size(32.dp)
                                        )
                                    }
                                }
                                IconButton(onClick = onSkipNext, modifier = Modifier.size(48.dp).testTag("audio_player_next")) {
                                    Icon(Icons.Rounded.SkipNext, contentDescription = "Next", tint = MaterialTheme.colorScheme.onBackground, modifier = Modifier.size(30.dp))
                                }
                                IconButton(onClick = onCycleRepeat, modifier = Modifier.minimumInteractiveComponentSize().testTag("audio_player_repeat")) {
                                    Icon(
                                        imageVector = if (playbackState.repeatMode == RepeatMode.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                                        contentDescription = repeatLabel,
                                        tint = if (playbackState.repeatMode != RepeatMode.OFF) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AudioActionChip(label = "${playbackState.playbackSpeed}x", icon = Icons.Rounded.Speed, onClick = { showSpeedSheet = true }, testTag = "audio_player_speed")
                                AudioActionChip(label = stringResource(R.string.player_lyrics), icon = Icons.Rounded.Lyrics, onClick = onOpenLyrics, testTag = "audio_player_lyrics")
                                AudioActionChip(label = "EQ", icon = Icons.Rounded.Equalizer, highlighted = playbackState.audioEffects.enabled, onClick = onOpenEqualizer, testTag = "audio_player_equalizer")
                                AudioActionChip(label = if (playbackState.sleepTimer.isActive) MediaFormatters.formatDuration(playbackState.sleepTimer.remainingMs) else "Sleep", icon = Icons.Rounded.Bedtime, highlighted = playbackState.sleepTimer.isActive, onClick = onOpenSleepTimer, testTag = "audio_player_sleep_timer")
                                AudioActionChip(label = "Bookmarks", icon = Icons.Rounded.Bookmarks, onClick = onOpenBookmarks, testTag = "audio_player_bookmarks")
                            }
                        }
                    }
                }
            } else {
            Column(
                modifier = Modifier
                    .widthIn(max = 520.dp)
                    .fillMaxSize()
                    .padding(horizontal = 24.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Top Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(
                        onClick = onBackClick,
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("audio_player_back")
                    ) {
                        Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = stringResource(R.string.action_back), tint = MaterialTheme.colorScheme.onBackground, modifier = Modifier.size(30.dp))
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(stringResource(R.string.player_now_playing), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
                        playbackState.playbackSuppressionText?.let { supText ->
                            Text(supText, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { onOpenCastPicker(current.id) },
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("player_cast_button")
                        ) {
                            Icon(Icons.Rounded.Cast, contentDescription = "Cast to device", tint = MaterialTheme.colorScheme.onBackground)
                        }
                        IconButton(
                            onClick = { onShowMediaInfo(current) },
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("audio_player_info")
                        ) {
                            Icon(Icons.Rounded.Info, contentDescription = stringResource(R.string.action_media_info), tint = MaterialTheme.colorScheme.onBackground)
                        }
                    }
                }

                // Artwork Stage
                Box(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    MediaArtworkThumb(
                        artworkUri = current.artworkUriString,
                        mediaType = MediaType.AUDIO,
                        cornerRadius = 28.dp,
                        modifier = Modifier
                            .widthIn(max = 260.dp)
                            .aspectRatio(1f, matchHeightConstraintsFirst = true)
                            .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f), RoundedCornerShape(28.dp))
                    )
                }

                // Title & Controls
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(current.title, style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = current.displaySubtitle.ifBlank { stringResource(R.string.player_unknown_artist) },
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = { onToggleFavorite(current) },
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("audio_player_favorite")
                        ) {
                            Icon(
                                imageVector = if (current.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                contentDescription = stringResource(R.string.action_favorite),
                                tint = if (current.isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = { onAddToPlaylist(current) },
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("audio_player_add_playlist")
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, contentDescription = stringResource(R.string.action_add_playlist), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    PlaybackSlider(
                        positionMs = playbackState.positionMs,
                        durationMs = playbackState.durationMs,
                        onSeekTo = onSeekTo
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        IconButton(onClick = onToggleShuffle, modifier = Modifier.minimumInteractiveComponentSize().testTag("audio_player_shuffle")) {
                            Icon(Icons.Rounded.Shuffle, contentDescription = shuffleLabel, tint = if (playbackState.shuffleEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = onSkipPrevious, modifier = Modifier.size(54.dp).testTag("audio_player_prev")) {
                            Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous", tint = MaterialTheme.colorScheme.onBackground, modifier = Modifier.size(34.dp))
                        }
                        Surface(
                            onClick = onTogglePlayPause,
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .size(72.dp)
                                .semantics { role = Role.Button }
                                .testTag("audio_player_play_pause")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (playbackState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = stringResource(if (playbackState.isPlaying) R.string.action_pause else R.string.action_play),
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(36.dp)
                                )
                            }
                        }
                        IconButton(onClick = onSkipNext, modifier = Modifier.size(54.dp).testTag("audio_player_next")) {
                            Icon(Icons.Rounded.SkipNext, contentDescription = "Next", tint = MaterialTheme.colorScheme.onBackground, modifier = Modifier.size(34.dp))
                        }
                        IconButton(onClick = onCycleRepeat, modifier = Modifier.minimumInteractiveComponentSize().testTag("audio_player_repeat")) {
                            Icon(
                                imageVector = if (playbackState.repeatMode == RepeatMode.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                                contentDescription = repeatLabel,
                                tint = if (playbackState.repeatMode != RepeatMode.OFF) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Phase 3 Audio Action Strip: Speed, Lyrics, Equalizer, Sleep Timer, Bookmarks, Queue
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AudioActionChip(
                            label = "${playbackState.playbackSpeed}x",
                            icon = Icons.Rounded.Speed,
                            onClick = { showSpeedSheet = true },
                            testTag = "audio_player_speed"
                        )
                        AudioActionChip(
                            label = stringResource(R.string.player_lyrics),
                            icon = Icons.Rounded.Lyrics,
                            onClick = onOpenLyrics,
                            testTag = "audio_player_lyrics"
                        )
                        AudioActionChip(
                            label = "EQ",
                            icon = Icons.Rounded.Equalizer,
                            highlighted = playbackState.audioEffects.enabled,
                            onClick = onOpenEqualizer,
                            testTag = "audio_player_equalizer"
                        )
                        AudioActionChip(
                            label = if (playbackState.sleepTimer.isActive) MediaFormatters.formatDuration(playbackState.sleepTimer.remainingMs) else "Sleep",
                            icon = Icons.Rounded.Bedtime,
                            highlighted = playbackState.sleepTimer.isActive,
                            onClick = onOpenSleepTimer,
                            testTag = "audio_player_sleep_timer"
                        )
                        AudioActionChip(
                            label = "Bookmarks",
                            icon = Icons.Rounded.Bookmarks,
                            onClick = onOpenBookmarks,
                            testTag = "audio_player_bookmarks"
                        )
                        AudioActionChip(
                            label = "Queue (${playbackState.queue.size})",
                            icon = Icons.AutoMirrored.Rounded.QueueMusic,
                            onClick = { showQueueSheet = true },
                            testTag = "audio_player_queue_button"
                        )
                    }

                    if (!playbackState.errorMessage.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = playbackState.errorMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = onRetry) { Text("Retry") }
                        }
                    }
                }
            }
            }
        }
    }

    if (showQueueSheet) {
        PlaybackQueueSheet(
            queue = playbackState.queue,
            currentIndex = playbackState.currentIndex,
            onDismiss = { showQueueSheet = false },
            onPlayAt = { onPlayQueueItemAt(it); showQueueSheet = false },
            onMoveItem = onMoveQueueItem,
            onRemoveItem = onRemoveQueueItem,
            onSaveAsPlaylist = onSaveQueueAsPlaylist,
            onClearQueue = onClearQueue
        )
    }

    if (showSpeedSheet) {
        PlaybackSpeedSheet(
            currentSpeed = playbackState.playbackSpeed,
            onDismiss = { showSpeedSheet = false },
            onSelectSpeed = onSetSpeed
        )
    }
}

@Composable
private fun AudioActionChip(
    label: String,
    icon: ImageVector,
    highlighted: Boolean = false,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
        color = if (highlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (highlighted) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (highlighted) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
