package com.playvo.player.ui.screens.settings

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.FolderOff
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Http
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.playvo.player.BuildConfig
import com.playvo.player.R
import com.playvo.player.domain.model.LibraryPermissionState
import com.playvo.player.domain.model.UserPreferences
import com.playvo.player.domain.model.VideoAspectRatio
import com.playvo.player.domain.model.VideoGestureConfig
import com.playvo.player.ui.components.FilterChip
import com.playvo.player.ui.components.MediaXTopBar
import com.playvo.player.ui.components.PlayoLogoMark
import com.playvo.player.ui.components.SectionHeader
import com.playvo.player.ui.components.ShareAppBottomSheet
import com.playvo.player.ui.screens.player.GestureSettingsSheet

@Composable
fun SettingsScreen(
    onRequestMediaPermission: () -> Unit,
    onShowMessage: (String) -> Unit,
    onOpenEqualizer: () -> Unit = {},
    onOpenProfiles: () -> Unit = {},
    onOpenThemeCustomization: () -> Unit = {},
    onOpenConnectedDevices: () -> Unit = {},
    onOpenAddNas: () -> Unit = {},
    onOpenStreamHistory: () -> Unit = {},
    onOpenAndroidAuto: () -> Unit = {},
    onOpenContinuity: () -> Unit = {},
    onOpenSyncSettings: () -> Unit = {},
    onOpenDiagnostics: () -> Unit = {},
    onOpenRecycleBin: () -> Unit = {},
    recycleBinCount: Int = 0,
    contentBottomPadding: Dp,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val permissionState by viewModel.permissionState.collectAsStateWithLifecycle()
    val isScanning by viewModel.isScanning.collectAsStateWithLifecycle()
    val feedback by viewModel.feedbackMessage.collectAsStateWithLifecycle()
    val context = LocalContext.current

    LifecycleResumeEffect(Unit) {
        viewModel.refreshPermissions()
        onPauseOrDispose {}
    }

    LaunchedEffect(feedback) {
        feedback?.let {
            onShowMessage(it)
            viewModel.consumeFeedback()
        }
    }

    SettingsContent(
        prefs = prefs,
        permissionState = permissionState,
        isScanning = isScanning,
        contentBottomPadding = contentBottomPadding,
        onShowMessage = onShowMessage,
        onRequestMediaPermission = onRequestMediaPermission,
        onOpenAppPermissions = {
            context.startActivity(
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", context.packageName, null)
                )
            )
        },
        onOpenEqualizer = onOpenEqualizer,
        onOpenProfiles = onOpenProfiles,
        onOpenThemeCustomization = onOpenThemeCustomization,
        onOpenConnectedDevices = onOpenConnectedDevices,
        onOpenAddNas = onOpenAddNas,
        onOpenStreamHistory = onOpenStreamHistory,
        onOpenAndroidAuto = onOpenAndroidAuto,
        onOpenContinuity = onOpenContinuity,
        onOpenSyncSettings = onOpenSyncSettings,
        onOpenDiagnostics = onOpenDiagnostics,
        onOpenRecycleBin = onOpenRecycleBin,
        recycleBinCount = recycleBinCount,
        onSetAutoScanOnLaunch = viewModel::setAutoScanOnLaunch,
        onSetHideShortAudioClips = viewModel::setHideShortAudioClips,
        onSetHideVoiceNotesAndRecordings = viewModel::setHideVoiceNotesAndRecordings,
        onSetStopPlaybackOnTaskRemoved = viewModel::setStopPlaybackOnTaskRemoved,
        onScanNow = viewModel::scanNow,
        onScheduleBackgroundSync = viewModel::scheduleBackgroundSync,
        onSetResumeVideoPosition = viewModel::setResumeVideoPosition,
        onSetAutoPipEnabled = viewModel::setAutoPipEnabled,
        onSetBackgroundVideoPlayback = viewModel::setBackgroundVideoPlayback,
        onSetGaplessPlaybackEnabled = viewModel::setGaplessPlaybackEnabled,
        onSetLoudnessNormalization = viewModel::setLoudnessNormalization,
        onSetCrossfadeDurationSec = viewModel::setCrossfadeDurationSec,
        onSetDefaultPlaybackSpeed = viewModel::setDefaultPlaybackSpeed,
        onSetSeekIntervalSec = viewModel::setSeekIntervalSec,
        onSetDefaultAspectRatio = viewModel::setDefaultAspectRatio,
        onSetGestureConfig = viewModel::setGestureConfig,
        onClearHistory = viewModel::clearHistory,
        onRestoreHiddenFolder = viewModel::restoreHiddenFolder,
        onClearHiddenFolders = viewModel::clearHiddenFolders,
        onExportDiagnostics = {
            runCatching {
                context.startActivity(
                    Intent.createChooser(
                        viewModel.buildDiagnosticsShareIntent(),
                        "Share Playo Diagnostic Report"
                    )
                )
            }.onFailure {
                onShowMessage("Unable to open share sheet for diagnostics.")
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SettingsContent(
    prefs: UserPreferences,
    permissionState: LibraryPermissionState,
    isScanning: Boolean,
    contentBottomPadding: Dp,
    onRequestMediaPermission: () -> Unit,
    onOpenAppPermissions: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenProfiles: () -> Unit,
    onOpenThemeCustomization: () -> Unit,
    onOpenConnectedDevices: () -> Unit,
    onOpenAddNas: () -> Unit,
    onOpenStreamHistory: () -> Unit,
    onOpenAndroidAuto: () -> Unit,
    onOpenContinuity: () -> Unit,
    onOpenSyncSettings: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onSetAutoScanOnLaunch: (Boolean) -> Unit,
    onSetHideShortAudioClips: (Boolean) -> Unit,
    onScanNow: () -> Unit,
    onScheduleBackgroundSync: () -> Unit,
    onSetResumeVideoPosition: (Boolean) -> Unit,
    onSetAutoPipEnabled: (Boolean) -> Unit,
    onSetBackgroundVideoPlayback: (Boolean) -> Unit,
    onSetGaplessPlaybackEnabled: (Boolean) -> Unit,
    onSetLoudnessNormalization: (Boolean, Int) -> Unit,
    onSetCrossfadeDurationSec: (Int) -> Unit,
    onSetDefaultPlaybackSpeed: (Float) -> Unit,
    onSetSeekIntervalSec: (Int) -> Unit,
    onSetDefaultAspectRatio: (VideoAspectRatio) -> Unit,
    onSetGestureConfig: (VideoGestureConfig) -> Unit,
    onClearHistory: () -> Unit,
    onRestoreHiddenFolder: (String) -> Unit = {},
    onClearHiddenFolders: () -> Unit = {},
    onOpenRecycleBin: () -> Unit = {},
    recycleBinCount: Int = 0,
    onShowMessage: (String) -> Unit = {},
    onSetStopPlaybackOnTaskRemoved: (Boolean) -> Unit = {},
    onSetHideVoiceNotesAndRecordings: (Boolean) -> Unit = {},
    onExportDiagnostics: () -> Unit = {}
) {
    var showGestureSheet by remember { mutableStateOf(false) }
    var showClearHistoryDialog by remember { mutableStateOf(false) }
    var showHiddenFoldersSheet by remember { mutableStateOf(false) }
    var showShareAppSheet by remember { mutableStateOf(false) }
    var showPrivacyDialog by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("All") }
    val normalizedQuery = searchQuery.trim().lowercase()
    val categories = remember { listOf("All", "Playback", "Appearance", "Library", "Devices", "Privacy") }

    fun matchesSection(category: String, keywords: String): Boolean {
        val catOk = selectedCategory == "All" || selectedCategory == category
        val queryOk = normalizedQuery.isBlank() || keywords.contains(normalizedQuery)
        return catOk && queryOk
    }

    val showTools = matchesSection("Playback", "audio player tools equalizer bass boost presets profiles movie lecture music touch gestures")
    val showPlayback = matchesSection("Playback", "playback engine resume video picture in picture pip background swipe away gapless loudness normalization crossfade speed seek step aspect ratio")
    val showAppearance = matchesSection("Appearance", "appearance theme display dark light system accent palette density text scale font")
    val showLibrary = matchesSection("Library", "library scanning auto scan short audio clips voice notes call recordings ringtones schedule background sync")
    val showStorage = matchesSection("Library", "recycle bin deleted hidden folders clear playback history")
    val showDevices = matchesSection("Devices", "connected devices sync chromecast dlna nas smb storage network streams hls dash rtsp android auto continuity google sign in conflict diagnostics wifi")
    val showPermissions = matchesSection("Privacy", "permissions access media library storage")
    val showAbout = matchesSection("Privacy", "about playo share app apk privacy data deletion")
    val hasAnyVisible = showTools || showPlayback || showAppearance || showLibrary || showStorage || showDevices || showPermissions || showAbout

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("settings_screen")
    ) {
        MediaXTopBar(
            title = stringResource(R.string.settings_title),
            subtitle = "Playback, library & connected devices"
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 720.dp)
                .align(Alignment.CenterHorizontally)
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search settings…") },
                singleLine = true,
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(
                            onClick = { searchQuery = "" },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Clear search",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_search_input")
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                categories.forEach { cat ->
                    FilterChip(
                        label = cat,
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = cat },
                        testTag = "settings_category_${cat.lowercase()}"
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .widthIn(max = 720.dp)
                .align(Alignment.CenterHorizontally)
                .testTag("settings_list"),
            contentPadding = PaddingValues(top = 6.dp, bottom = contentBottomPadding + 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (!hasAnyVisible) {
                item(key = "settings_empty_search") {
                    Text(
                        text = "No matching settings found for \"$searchQuery\".",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 28.dp)
                    )
                }
            }
            if (showTools) {
            item {
                SectionHeader(title = "Audio & Player Tools")
                SettingsCard {
                    SettingsNavRow(
                        title = stringResource(R.string.equalizer_title),
                        subtitle = "Equalizer bands, bass boost & presets",
                        icon = Icons.Rounded.Equalizer,
                        onClick = onOpenEqualizer,
                        testTag = "settings_open_equalizer"
                    )
                    SettingsDivider()
                    SettingsNavRow(
                        title = stringResource(R.string.profiles_title),
                        subtitle = "Movie, lecture, music & custom presets",
                        icon = Icons.Rounded.Tune,
                        onClick = onOpenProfiles,
                        testTag = "settings_open_profiles"
                    )
                    SettingsDivider()
                    SettingsNavRow(
                        title = "Touch Gestures",
                        subtitle = "Double-tap seek, swipe controls & pinch zoom",
                        icon = Icons.Rounded.TouchApp,
                        onClick = { showGestureSheet = true },
                        testTag = "settings_open_gestures"
                    )
                }
            }
            }

            if (showPlayback) {
            item {
                SectionHeader(title = stringResource(R.string.settings_section_playback))
                SettingsCard {
                    ToggleSettingRow(
                        title = stringResource(R.string.settings_resume_video),
                        subtitle = stringResource(R.string.settings_resume_video_desc),
                        checked = prefs.resumeVideoPosition,
                        onCheckedChange = onSetResumeVideoPosition,
                        testTag = "setting_resume_video"
                    )
                    SettingsDivider()
                    ToggleSettingRow(
                        title = "Auto Picture-in-Picture",
                        subtitle = "Keep video floating when switching apps",
                        checked = prefs.autoPipEnabled,
                        onCheckedChange = onSetAutoPipEnabled,
                        testTag = "setting_auto_pip"
                    )
                    SettingsDivider()
                    ToggleSettingRow(
                        title = "Background video playback",
                        subtitle = "Continue playing audio when leaving the player",
                        checked = prefs.backgroundVideoPlayback,
                        onCheckedChange = onSetBackgroundVideoPlayback,
                        testTag = "setting_background_video"
                    )
                    SettingsDivider()
                    ToggleSettingRow(
                        title = "Stop playback when app is swiped away",
                        subtitle = "Turn off to keep music playing after removing Playo from Recents",
                        checked = prefs.stopPlaybackOnTaskRemoved,
                        onCheckedChange = onSetStopPlaybackOnTaskRemoved,
                        testTag = "setting_stop_on_swipe"
                    )
                    SettingsDivider()
                    ToggleSettingRow(
                        title = "Gapless playback",
                        subtitle = "Transition cleanly between tracks with no pause",
                        checked = prefs.gaplessPlaybackEnabled,
                        onCheckedChange = onSetGaplessPlaybackEnabled,
                        testTag = "setting_gapless"
                    )
                    SettingsDivider()
                    ToggleSettingRow(
                        title = "Loudness normalization",
                        subtitle = "Maintain consistent volume levels across tracks",
                        checked = prefs.loudnessNormalizationEnabled,
                        onCheckedChange = { onSetLoudnessNormalization(it, prefs.loudnessTargetGainMb) },
                        testTag = "setting_loudness_norm"
                    )
                    SettingsDivider()
                    ChipSettingRow(
                        title = "Audio crossfade",
                        subtitle = "Smooth fade duration between consecutive tracks"
                    ) {
                        listOf(0, 2, 5, 8, 12).forEach { sec ->
                            FilterChip(
                                label = if (sec == 0) "Off" else "${sec}s",
                                selected = prefs.crossfadeDurationSec == sec,
                                onClick = { onSetCrossfadeDurationSec(sec) }
                            )
                        }
                    }
                    SettingsDivider()
                    ChipSettingRow(
                        title = stringResource(R.string.settings_default_speed),
                        subtitle = "Starting speed for new audio and video playback"
                    ) {
                        listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { speed ->
                            FilterChip(
                                label = "${speed}x",
                                selected = prefs.defaultPlaybackSpeed == speed,
                                onClick = { onSetDefaultPlaybackSpeed(speed) }
                            )
                        }
                    }
                    SettingsDivider()
                    ChipSettingRow(
                        title = "Seek step interval",
                        subtitle = "Jump distance for skip and double-tap gestures"
                    ) {
                        listOf(5, 10, 15, 30).forEach { sec ->
                            FilterChip(
                                label = "${sec}s",
                                selected = prefs.seekIntervalSec == sec,
                                onClick = { onSetSeekIntervalSec(sec) }
                            )
                        }
                    }
                    SettingsDivider()
                    ChipSettingRow(
                        title = "Default video aspect ratio",
                        subtitle = "Initial framing when opening a video"
                    ) {
                        VideoAspectRatio.entries.forEach { ratio ->
                            FilterChip(
                                label = ratio.label,
                                selected = prefs.defaultAspectRatio == ratio,
                                onClick = { onSetDefaultAspectRatio(ratio) }
                            )
                        }
                    }
                }
            }
            }

            if (showAppearance) {
            item {
                SectionHeader(title = "Appearance")
                SettingsCard {
                    SettingsNavRow(
                        title = "Theme & Display",
                        subtitle = "Dark/Light mode, accent palette, density & text scale",
                        icon = Icons.Rounded.Palette,
                        onClick = onOpenThemeCustomization,
                        testTag = "settings_open_theme"
                    )
                }
            }
            }

            if (showLibrary) {
            item {
                SectionHeader(title = stringResource(R.string.settings_section_library))
                SettingsCard {
                    ToggleSettingRow(
                        title = stringResource(R.string.settings_auto_scan),
                        subtitle = stringResource(R.string.settings_auto_scan_desc),
                        checked = prefs.autoScanOnLaunch,
                        onCheckedChange = onSetAutoScanOnLaunch,
                        testTag = "setting_auto_scan"
                    )
                    SettingsDivider()
                    ToggleSettingRow(
                        title = stringResource(R.string.settings_min_audio_duration),
                        subtitle = stringResource(R.string.settings_min_audio_duration_desc),
                        checked = prefs.hideShortAudioClips,
                        onCheckedChange = onSetHideShortAudioClips,
                        testTag = "setting_hide_short_audio"
                    )
                    SettingsDivider()
                    ToggleSettingRow(
                        title = "Hide voice notes & call recordings",
                        subtitle = "Skip WhatsApp voice notes, recordings, ringtones, and alarms",
                        checked = prefs.hideVoiceNotesAndRecordings,
                        onCheckedChange = onSetHideVoiceNotesAndRecordings,
                        testTag = "setting_hide_voice_notes"
                    )
                    SettingsDivider()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onScanNow,
                            enabled = !isScanning,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("settings_scan_now_button")
                        ) {
                            if (isScanning) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(stringResource(R.string.settings_rescan_now))
                            }
                        }
                        OutlinedButton(
                            onClick = onScheduleBackgroundSync,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("settings_schedule_sync_button")
                        ) {
                            Icon(Icons.Rounded.Schedule, contentDescription = "Schedule background scan", modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
            }

            if (showStorage) {
            item {
                SettingsCard {
                    SettingsNavRow(
                        title = stringResource(R.string.recycle_bin_title),
                        subtitle = if (recycleBinCount == 0) {
                            "No deleted videos or audio"
                        } else {
                            "$recycleBinCount item(s) in Recycle Bin"
                        },
                        icon = Icons.Rounded.DeleteOutline,
                        onClick = onOpenRecycleBin,
                        testTag = "settings_open_recycle_bin"
                    )
                    SettingsDivider()
                    SettingsNavRow(
                        title = stringResource(R.string.settings_hidden_folders),
                        subtitle = if (prefs.excludedFolderPaths.isEmpty()) {
                            "No folders hidden from library"
                        } else {
                            "${prefs.excludedFolderPaths.size} folder(s) hidden"
                        },
                        icon = Icons.Rounded.VisibilityOff,
                        onClick = { showHiddenFoldersSheet = true },
                        testTag = "settings_hidden_folders"
                    )
                    SettingsDivider()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showClearHistoryDialog = true }
                            .minimumInteractiveComponentSize()
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                            .testTag("settings_clear_history"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.error.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteSweep,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.settings_clear_history),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.error
                            )
                            Text(
                                text = "Remove all recently played items from history",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
            }

            if (showDevices) {
            item {
                SectionHeader(title = "Connected Devices & Sync")
                SettingsCard {
                    SettingsNavRow(
                        title = "Connected Devices",
                        subtitle = "Chromecast, DLNA renderers & active sessions",
                        icon = Icons.Rounded.Router,
                        onClick = onOpenConnectedDevices,
                        testTag = "settings_open_connected_devices"
                    )
                    SettingsDivider()
                    SettingsNavRow(
                        title = "SMB / NAS Storage",
                        subtitle = "Browse shared media folders on your local network",
                        icon = Icons.Rounded.Dns,
                        onClick = onOpenAddNas,
                        testTag = "settings_open_nas_smb"
                    )
                    SettingsDivider()
                    SettingsNavRow(
                        title = "Network Streams",
                        subtitle = "HLS, DASH, RTSP & direct stream URLs",
                        icon = Icons.Rounded.Http,
                        onClick = onOpenStreamHistory,
                        testTag = "settings_open_network_streams"
                    )
                    SettingsDivider()
                    SettingsNavRow(
                        title = "Android Auto",
                        subtitle = "Car browsing categories & queue preferences",
                        icon = Icons.Rounded.DirectionsCar,
                        onClick = onOpenAndroidAuto,
                        testTag = "settings_open_android_auto"
                    )
                    SettingsDivider()
                    SettingsNavRow(
                        title = "Cross-Device Continuity",
                        subtitle = "Google Sign-In sync & playback handoff",
                        icon = Icons.Rounded.CloudSync,
                        onClick = onOpenContinuity,
                        testTag = "settings_open_continuity"
                    )
                    SettingsDivider()
                    SettingsNavRow(
                        title = "Sync Settings",
                        subtitle = "Wi-Fi-only policy & conflict resolution",
                        icon = Icons.Rounded.Sync,
                        onClick = onOpenSyncSettings,
                        testTag = "settings_open_sync_settings"
                    )
                    SettingsDivider()
                    SettingsNavRow(
                        title = "Connection Diagnostics",
                        subtitle = "Wi-Fi status, local discovery & cast stream check",
                        icon = Icons.Rounded.NetworkCheck,
                        onClick = onOpenDiagnostics,
                        testTag = "settings_open_diagnostics"
                    )
                }
            }
            }

            if (showPermissions) {
            item {
                SectionHeader(title = stringResource(R.string.settings_section_permissions))
                SettingsCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Security,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = stringResource(R.string.settings_storage_permission),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = when (permissionState) {
                                        LibraryPermissionState.GRANTED -> "Full audio & video access granted"
                                        LibraryPermissionState.PARTIAL -> "Partial media access granted"
                                        LibraryPermissionState.DENIED -> "Permission needed for library scan"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        if (permissionState != LibraryPermissionState.GRANTED) {
                            OutlinedButton(
                                onClick = onRequestMediaPermission,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) { Text("Grant") }
                        } else {
                            OutlinedButton(
                                onClick = onOpenAppPermissions,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) { Text("System") }
                        }
                    }
                }
            }
            }

            if (showAbout) {
            item {
                SectionHeader(title = stringResource(R.string.settings_about))
                SettingsCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PlayoLogoMark(
                            size = 44.dp,
                            cornerRadius = 13.dp,
                            modifier = Modifier.testTag("settings_about_brand_logo")
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Playo v${BuildConfig.VERSION_NAME}",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Modern audio & video player",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    SettingsDivider()
                    SettingsNavRow(
                        title = stringResource(R.string.share_app_title),
                        subtitle = stringResource(R.string.share_app_subtitle),
                        icon = Icons.Rounded.Share,
                        onClick = { showShareAppSheet = true },
                        testTag = "settings_share_app"
                    )
                    SettingsDivider()
                    SettingsNavRow(
                        title = stringResource(R.string.settings_privacy_data_title),
                        subtitle = stringResource(R.string.settings_privacy_data_subtitle),
                        icon = Icons.Rounded.Security,
                        onClick = { showPrivacyDialog = true },
                        testTag = "settings_privacy_data"
                    )
                    SettingsDivider()
                    SettingsNavRow(
                        title = "Export diagnostic report",
                        subtitle = "Share privacy-scrubbed device & error info",
                        icon = Icons.Rounded.BugReport,
                        onClick = onExportDiagnostics,
                        testTag = "settings_export_diagnostics"
                    )
                }
            }
            }
        }
    }

    if (showPrivacyDialog) {
        AlertDialog(
            onDismissRequest = { showPrivacyDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            icon = {
                Icon(
                    imageVector = Icons.Rounded.Security,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = { Text(stringResource(R.string.settings_privacy_data_title)) },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = "• Local-first media: Your videos, music, playlists, and Private Vault files stay on your device. Vault items are encrypted with hardware-backed keys and excluded from cloud backups, Cast, Android Auto, MediaStore, and AI.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "• Optional cloud sync: Cross-Device Continuity uses Google Sign-In and Cloud Firestore only when you opt in to sync playback history and authorized devices.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "• Optional AI features: Prompts you send in AI Assistant or Watch & Learn are processed through Firebase AI Logic with App Check protection. Local media files are never uploaded.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "• Account & data deletion: You can permanently delete your Playo Google login and synced cloud data anytime in Cross-Device Continuity → Delete Account & Cloud Data.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showPrivacyDialog = false
                        onOpenContinuity()
                    },
                    modifier = Modifier.testTag("privacy_dialog_open_continuity")
                ) {
                    Text("Open Continuity")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showPrivacyDialog = false },
                    modifier = Modifier.testTag("privacy_dialog_close")
                ) {
                    Text("Close")
                }
            }
        )
    }

    if (showShareAppSheet) {
        ShareAppBottomSheet(
            onDismiss = { showShareAppSheet = false },
            onShowMessage = onShowMessage
        )
    }

    if (showGestureSheet) {
        GestureSettingsSheet(
            gestureConfig = prefs.gestureConfig,
            onDismiss = { showGestureSheet = false },
            onUpdateConfig = onSetGestureConfig
        )
    }

    if (showClearHistoryDialog) {
        AlertDialog(
            onDismissRequest = { showClearHistoryDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Clear playback history?") },
            text = { Text("This removes your playback history list. Your media files and playlists will not be affected.") },
            confirmButton = {
                Button(
                    onClick = {
                        onClearHistory()
                        showClearHistoryDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text("Clear")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearHistoryDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showHiddenFoldersSheet) {
        val hiddenList = prefs.excludedFolderPaths.sorted()
        val hiddenSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showHiddenFoldersSheet = false },
            sheetState = hiddenSheetState,
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp)
                    .testTag("hidden_folders_sheet"),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.settings_hidden_folders),
                        style = MaterialTheme.typography.titleLarge
                    )
                    if (hiddenList.size > 1) {
                        TextButton(
                            onClick = {
                                onClearHiddenFolders()
                                showHiddenFoldersSheet = false
                            },
                            modifier = Modifier.testTag("restore_all_folders_button")
                        ) {
                            Text("Restore All")
                        }
                    }
                }
                if (hiddenList.isEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FolderOff,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "No hidden folders. Tap the hide icon on any folder in Folders to exclude it.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    hiddenList.forEach { folderPath ->
                        val displayName = folderPath.substringAfterLast('/', folderPath).ifBlank { folderPath }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = displayName,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = folderPath,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                TextButton(
                                    onClick = { onRestoreHiddenFolder(folderPath) },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("restore_folder_$displayName")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Restore,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Restore")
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
private fun SettingsDivider() {
    HorizontalDivider(
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f),
        modifier = Modifier.padding(horizontal = 16.dp)
    )
}

@Composable
private fun SettingsCard(content: @Composable () -> Unit) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(20.dp))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f), RoundedCornerShape(20.dp)),
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(modifier = Modifier.fillMaxWidth()) { content() }
    }
}

@Composable
private fun SettingsNavRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .minimumInteractiveComponentSize()
            .padding(horizontal = 16.dp, vertical = 13.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
            Spacer(modifier = Modifier.height(1.dp))
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ChipSettingRow(
    title: String,
    subtitle: String,
    chips: @Composable () -> Unit
) {
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 13.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
        Spacer(modifier = Modifier.height(2.dp))
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            chips()
        }
    }
}

@Composable
private fun ToggleSettingRow(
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
            .padding(horizontal = 16.dp, vertical = 13.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
            Spacer(modifier = Modifier.height(2.dp))
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                checkedTrackColor = MaterialTheme.colorScheme.primary,
                uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                uncheckedTrackColor = MaterialTheme.colorScheme.surfaceContainerHigh
            )
        )
    }
}
