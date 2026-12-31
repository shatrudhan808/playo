package com.playvo.player.ui.screens.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.SubtitlesOff
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.playvo.player.domain.model.DecoderInfo
import com.playvo.player.domain.model.MediaItemModel
import com.playvo.player.domain.model.MediaTrackInfo
import com.playvo.player.domain.model.SubtitleColorPreset
import com.playvo.player.domain.model.SubtitleEdgeStyle
import com.playvo.player.domain.model.SubtitleStyleConfig
import com.playvo.player.domain.model.UserPreferences
import com.playvo.player.domain.model.VideoGestureConfig
import com.playvo.player.ui.components.FilterChip
import com.playvo.player.util.MediaFormatters
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubtitleSelectionSheet(
    subtitleTracks: List<MediaTrackInfo>,
    externalSubtitleLabel: String?,
    subtitleStyle: SubtitleStyleConfig,
    onDismiss: () -> Unit,
    onSelectTrack: (Int?, Int?) -> Unit,
    onPickExternalSubtitle: () -> Unit,
    onClearExternalSubtitle: () -> Unit,
    onUpdateStyle: (SubtitleStyleConfig) -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 560.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .testTag("subtitle_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Subtitles, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.width(10.dp))
                Text("Subtitles & Styling", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurface)
            }

            val anySelected = subtitleTracks.any { it.isSelected }
            TrackOptionRow(
                title = "Off",
                subtitle = "Disable subtitle overlay",
                selected = !anySelected,
                icon = Icons.Rounded.SubtitlesOff,
                onClick = { onSelectTrack(null, null) },
                testTag = "subtitle_option_off"
            )

            subtitleTracks.forEachIndexed { idx, track ->
                TrackOptionRow(
                    title = track.label,
                    subtitle = if (track.isExternal) "External SAF subtitle" else (track.mimeType ?: "Embedded track"),
                    selected = track.isSelected,
                    icon = Icons.Rounded.Subtitles,
                    onClick = { onSelectTrack(track.groupIndex, track.trackIndex) },
                    testTag = "subtitle_option_$idx"
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onPickExternalSubtitle,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("subtitle_pick_external_button")
                ) {
                    Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (externalSubtitleLabel == null) "Load External (.srt/.vtt)" else "Replace ($externalSubtitleLabel)")
                }
                if (externalSubtitleLabel != null) {
                    IconButton(
                        onClick = onClearExternalSubtitle,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("subtitle_clear_external_button")
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Remove external subtitle", tint = MaterialTheme.colorScheme.error)
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Subtitle Delay (live delay buffer)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Subtitle Delay", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                    Text("+${subtitleStyle.delayMs} ms", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(0L, 250L, 500L, 1000L, 2000L, 5000L).forEach { delayOption ->
                        FilterChip(
                            label = if (delayOption == 0L) "Sync 0ms" else "+${delayOption}ms",
                            selected = subtitleStyle.delayMs == delayOption,
                            onClick = { onUpdateStyle(subtitleStyle.copy(delayMs = delayOption)) }
                        )
                    }
                }
            }

            // Text Color Presets
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Text Color", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SubtitleColorPreset.entries.forEach { colorPreset ->
                        FilterChip(
                            label = colorPreset.label,
                            selected = subtitleStyle.textColor == colorPreset,
                            onClick = { onUpdateStyle(subtitleStyle.copy(textColor = colorPreset)) }
                        )
                    }
                }
            }

            // Vertical Position
            Column {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Bottom Offset", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                    Text("${subtitleStyle.bottomPaddingPercent}%", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
                }
                Slider(
                    value = subtitleStyle.bottomPaddingPercent.toFloat(),
                    onValueChange = { onUpdateStyle(subtitleStyle.copy(bottomPaddingPercent = it.roundToInt())) },
                    valueRange = 4f..24f,
                    colors = SliderDefaults.colors(
                        thumbColor = MaterialTheme.colorScheme.primary,
                        activeTrackColor = MaterialTheme.colorScheme.primary
                    ),
                    modifier = Modifier.testTag("subtitle_position_slider")
                )
            }

            // Font Size
            Column {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Font Size", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                    Text("${subtitleStyle.fontSizeSp.roundToInt()} sp", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
                }
                Slider(
                    value = subtitleStyle.fontSizeSp,
                    onValueChange = { onUpdateStyle(subtitleStyle.copy(fontSizeSp = it)) },
                    valueRange = 14f..30f,
                    colors = SliderDefaults.colors(
                        thumbColor = MaterialTheme.colorScheme.primary,
                        activeTrackColor = MaterialTheme.colorScheme.primary
                    ),
                    modifier = Modifier.testTag("subtitle_size_slider")
                )
            }

            // Edge Style & Backdrop Opacity
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SubtitleEdgeStyle.entries.forEach { style ->
                    FilterChip(
                        label = style.label,
                        selected = subtitleStyle.edgeStyle == style,
                        onClick = { onUpdateStyle(subtitleStyle.copy(edgeStyle = style)) }
                    )
                }
            }

            Column {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Caption Backdrop", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                    Text("${(subtitleStyle.backgroundOpacity * 100).roundToInt()}%", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
                }
                Slider(
                    value = subtitleStyle.backgroundOpacity,
                    onValueChange = { onUpdateStyle(subtitleStyle.copy(backgroundOpacity = it)) },
                    valueRange = 0f..0.9f,
                    colors = SliderDefaults.colors(
                        thumbColor = MaterialTheme.colorScheme.primary,
                        activeTrackColor = MaterialTheme.colorScheme.primary
                    )
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DecoderInfoSheet(
    item: MediaItemModel?,
    decoderInfo: DecoderInfo?,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .testTag("decoder_info_sheet"),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.width(10.dp))
                Text("Video & Decoder Info", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurface)
            }
            if (item != null) {
                InfoRow("Title", item.title)
                InfoRow("Container", item.mimeType)
                InfoRow("File Size", MediaFormatters.formatFileSize(item.sizeBytes))
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            val info = decoderInfo ?: DecoderInfo()
            InfoRow("Resolution", info.resolution)
            InfoRow("Video Codec", info.videoCodec)
            InfoRow("Video MIME", info.videoMimeType)
            InfoRow("Frame Rate", if (info.frameRate > 0f) "${"%.2f".format(info.frameRate)} fps" else "-")
            InfoRow("Video Bitrate", if (info.videoBitrateBps > 0) "${info.videoBitrateBps / 1000} kbps" else "-")
            InfoRow("Audio Codec", info.audioCodec)
            InfoRow("Audio Format", if (info.audioChannels > 0) "${info.audioChannels}ch • ${info.audioSampleRateHz} Hz" else "-")
            InfoRow("Rendered Frames", info.renderedFrames.toString())
            InfoRow("Dropped Frames", info.droppedFrames.toString())
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerSettingsSheet(
    preferences: UserPreferences,
    onDismiss: () -> Unit,
    onSetSeekInterval: (Int) -> Unit,
    onSetBackgroundVideo: (Boolean) -> Unit,
    onSetResumeVideo: (Boolean) -> Unit,
    onSetAutoHideSec: (Int) -> Unit,
    onOpenGestureSettings: (() -> Unit)? = null
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 26.dp)
                .testTag("player_settings_sheet"),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Tune, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text("Player Settings", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurface)
                    Text("Seek behavior, overlay timing & playback", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f), RoundedCornerShape(16.dp)),
                color = MaterialTheme.colorScheme.surfaceContainerLow
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Seek Step Interval", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(5, 10, 15, 30).forEach { sec ->
                                FilterChip(
                                    label = "${sec}s",
                                    selected = preferences.seekIntervalSec == sec,
                                    onClick = { onSetSeekInterval(sec) }
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Controls Auto-Hide", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(3, 4, 6, 8).forEach { sec ->
                                FilterChip(
                                    label = "${sec}s",
                                    selected = preferences.controlsAutoHideSec == sec,
                                    onClick = { onSetAutoHideSec(sec) }
                                )
                            }
                        }
                    }
                }
            }

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f), RoundedCornerShape(16.dp)),
                color = MaterialTheme.colorScheme.surfaceContainerLow
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)) {
                    SheetToggleRow(
                        title = "Background video playback",
                        subtitle = "Keep audio playing when leaving the player",
                        checked = preferences.backgroundVideoPlayback,
                        onCheckedChange = onSetBackgroundVideo,
                        testTag = "sheet_background_video_toggle"
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                    SheetToggleRow(
                        title = "Resume video position",
                        subtitle = "Continue from your last saved timestamp",
                        checked = preferences.resumeVideoPosition,
                        onCheckedChange = onSetResumeVideo,
                        testTag = "sheet_resume_video_toggle"
                    )
                }
            }

            if (onOpenGestureSettings != null) {
                OutlinedButton(
                    onClick = onOpenGestureSettings,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("sheet_open_gesture_settings")
                ) {
                    Icon(Icons.Rounded.TouchApp, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Customize Touch Gestures")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GestureSettingsSheet(
    gestureConfig: VideoGestureConfig,
    onDismiss: () -> Unit,
    onUpdateConfig: (VideoGestureConfig) -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 540.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 26.dp)
                .testTag("gesture_settings_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.TouchApp, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text("Video Gestures", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurface)
                    Text("Customize touch interactions during playback", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f), RoundedCornerShape(16.dp)),
                color = MaterialTheme.colorScheme.surfaceContainerLow
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)) {
                    SheetToggleRow(
                        title = "Double-tap left/right seek",
                        subtitle = "Jump forward or backward by seek interval",
                        checked = gestureConfig.doubleTapSeekEnabled,
                        onCheckedChange = { onUpdateConfig(gestureConfig.copy(doubleTapSeekEnabled = it)) },
                        testTag = "gesture_double_tap_seek"
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                    SheetToggleRow(
                        title = "Double-tap center play/pause",
                        subtitle = "Toggle playback by tapping center region",
                        checked = gestureConfig.doubleTapPlayPauseEnabled,
                        onCheckedChange = { onUpdateConfig(gestureConfig.copy(doubleTapPlayPauseEnabled = it)) },
                        testTag = "gesture_double_tap_play_pause"
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                    SheetToggleRow(
                        title = "Horizontal swipe seek",
                        subtitle = "Scrub video timeline anywhere horizontally",
                        checked = gestureConfig.horizontalSwipeSeekEnabled,
                        onCheckedChange = { onUpdateConfig(gestureConfig.copy(horizontalSwipeSeekEnabled = it)) },
                        testTag = "gesture_horizontal_seek"
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                    SheetToggleRow(
                        title = "Left vertical swipe brightness",
                        subtitle = "Adjust screen brightness along left side",
                        checked = gestureConfig.verticalSwipeBrightnessEnabled,
                        onCheckedChange = { onUpdateConfig(gestureConfig.copy(verticalSwipeBrightnessEnabled = it)) },
                        testTag = "gesture_brightness"
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                    SheetToggleRow(
                        title = "Right vertical swipe volume",
                        subtitle = "Adjust media volume along right side",
                        checked = gestureConfig.verticalSwipeVolumeEnabled,
                        onCheckedChange = { onUpdateConfig(gestureConfig.copy(verticalSwipeVolumeEnabled = it)) },
                        testTag = "gesture_volume"
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                    SheetToggleRow(
                        title = "Pinch-to-zoom & pan",
                        subtitle = "Two-finger zoom up to 3x and drag pan",
                        checked = gestureConfig.pinchZoomEnabled,
                        onCheckedChange = { onUpdateConfig(gestureConfig.copy(pinchZoomEnabled = it)) },
                        testTag = "gesture_pinch_zoom"
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                    SheetToggleRow(
                        title = "Long-press 2x speed boost",
                        subtitle = "Temporarily boost speed while pressing video",
                        checked = gestureConfig.longPressSpeedBoostEnabled,
                        onCheckedChange = { onUpdateConfig(gestureConfig.copy(longPressSpeedBoostEnabled = it)) },
                        testTag = "gesture_long_press_boost"
                    )
                }
            }
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun SheetToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .minimumInteractiveComponentSize()
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                checkedTrackColor = MaterialTheme.colorScheme.primary
            )
        )
    }
}
