package com.playvo.player.ui.screens.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.playvo.player.R

internal data class VideoControlMetrics(
    val isCompactLandscape: Boolean,
    val playPauseSize: Dp,
    val playPauseIconSize: Dp,
    val sideControlSize: Dp,
    val centerControlSpacing: Dp,
    val hudOffsetY: Dp,
    val barVerticalPadding: Dp
)

internal fun computeVideoControlMetrics(maxWidth: Dp, maxHeight: Dp): VideoControlMetrics {
    val isLandscape = maxWidth > maxHeight
    val isCompactLandscape = isLandscape && maxHeight < 460.dp
    val isWideTablet = maxWidth >= 720.dp && maxHeight >= 560.dp

    val playPauseSize = when {
        isWideTablet -> 80.dp
        isCompactLandscape -> 64.dp
        maxWidth < 380.dp -> 68.dp
        else -> 72.dp
    }
    val playPauseIconSize = when {
        isWideTablet -> 40.dp
        isCompactLandscape -> 32.dp
        else -> 36.dp
    }
    val sideControlSize = if (isWideTablet) 56.dp else 48.dp
    val centerControlSpacing = when {
        isWideTablet -> 40.dp
        isLandscape && maxWidth >= 640.dp -> 36.dp
        isLandscape -> 28.dp
        else -> 24.dp
    }
    val hudOffsetY = -(playPauseSize / 2 + if (isCompactLandscape) 34.dp else 40.dp)
    val barVerticalPadding = if (isCompactLandscape) 8.dp else 14.dp

    return VideoControlMetrics(
        isCompactLandscape = isCompactLandscape,
        playPauseSize = playPauseSize,
        playPauseIconSize = playPauseIconSize,
        sideControlSize = sideControlSize,
        centerControlSpacing = centerControlSpacing,
        hudOffsetY = hudOffsetY,
        barVerticalPadding = barVerticalPadding
    )
}

@Composable
internal fun VideoCenterControls(
    isPlaying: Boolean,
    metrics: VideoControlMetrics,
    onPrevious: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.testTag("video_player_center_controls"),
        horizontalArrangement = Arrangement.spacedBy(metrics.centerControlSpacing),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = onPrevious,
            modifier = Modifier
                .size(metrics.sideControlSize)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.65f))
                .testTag("video_player_prev")
        ) {
            Icon(
                imageVector = Icons.Rounded.SkipPrevious,
                contentDescription = "Previous video",
                tint = Color.White
            )
        }

        IconButton(
            onClick = onTogglePlayPause,
            modifier = Modifier
                .size(metrics.playPauseSize)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary)
                .testTag("video_player_play_pause")
        ) {
            Icon(
                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = stringResource(if (isPlaying) R.string.action_pause else R.string.action_play),
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(metrics.playPauseIconSize)
            )
        }

        IconButton(
            onClick = onNext,
            modifier = Modifier
                .size(metrics.sideControlSize)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.65f))
                .testTag("video_player_next")
        ) {
            Icon(
                imageVector = Icons.Rounded.SkipNext,
                contentDescription = "Next video",
                tint = Color.White
            )
        }
    }
}
