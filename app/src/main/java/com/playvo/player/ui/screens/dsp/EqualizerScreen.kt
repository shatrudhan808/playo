package com.playvo.player.ui.screens.dsp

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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.playvo.player.R
import com.playvo.player.domain.model.AudioEffectsState
import com.playvo.player.domain.model.EqualizerPresetModel
import com.playvo.player.ui.components.FilterChip
import com.playvo.player.ui.components.MediaXTopBar
import kotlin.math.roundToInt

@Composable
fun EqualizerScreen(
    onBackClick: () -> Unit,
    viewModel: EqualizerViewModel = hiltViewModel()
) {
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val savedPresets by viewModel.savedPresets.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("equalizer_screen")
    ) {
        MediaXTopBar(
            title = stringResource(R.string.equalizer_title),
            subtitle = playbackState.currentItem?.title ?: "Audio Engine",
            showBackButton = true,
            onBackClick = onBackClick,
            actions = {
                IconButton(
                    onClick = viewModel::resetDefaults,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("equalizer_reset_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.RestartAlt,
                        contentDescription = stringResource(R.string.equalizer_reset),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        )

        EqualizerContent(
            effects = playbackState.audioEffects,
            savedPresets = savedPresets,
            onToggleEnabled = viewModel::setEqualizerEnabled,
            onBandLevelChange = viewModel::setBandLevel,
            onSelectBuiltInPreset = viewModel::selectBuiltInPreset,
            onApplySavedPreset = viewModel::applySavedPreset,
            onSaveCustomPreset = viewModel::saveCustomPreset,
            onDeleteCustomPreset = viewModel::deleteCustomPreset,
            onBassBoostChange = viewModel::setBassBoost,
            onVirtualizerChange = viewModel::setVirtualizer,
            onLoudnessChange = viewModel::setLoudnessNormalization,
            onResetDefaults = viewModel::resetDefaults
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EqualizerSheet(
    onDismiss: () -> Unit,
    viewModel: EqualizerViewModel = hiltViewModel()
) {
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val savedPresets by viewModel.savedPresets.collectAsStateWithLifecycle()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Equalizer,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.equalizer_title),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                TextButton(onClick = viewModel::resetDefaults) {
                    Text(stringResource(R.string.equalizer_reset))
                }
            }
            EqualizerContent(
                effects = playbackState.audioEffects,
                savedPresets = savedPresets,
                onToggleEnabled = viewModel::setEqualizerEnabled,
                onBandLevelChange = viewModel::setBandLevel,
                onSelectBuiltInPreset = viewModel::selectBuiltInPreset,
                onApplySavedPreset = viewModel::applySavedPreset,
                onSaveCustomPreset = viewModel::saveCustomPreset,
                onDeleteCustomPreset = viewModel::deleteCustomPreset,
                onBassBoostChange = viewModel::setBassBoost,
                onVirtualizerChange = viewModel::setVirtualizer,
                onLoudnessChange = viewModel::setLoudnessNormalization,
                onResetDefaults = viewModel::resetDefaults,
                modifier = Modifier.weight(1f, fill = false)
            )
        }
    }
}

@Composable
fun EqualizerContent(
    effects: AudioEffectsState,
    savedPresets: List<EqualizerPresetModel>,
    onToggleEnabled: (Boolean) -> Unit,
    onBandLevelChange: (Int, Int) -> Unit,
    onSelectBuiltInPreset: (Int) -> Unit,
    onApplySavedPreset: (EqualizerPresetModel) -> Unit,
    onSaveCustomPreset: (String) -> Unit,
    onDeleteCustomPreset: (Long) -> Unit,
    onBassBoostChange: (Int) -> Unit,
    onVirtualizerChange: (Int) -> Unit,
    onLoudnessChange: (Boolean, Int) -> Unit,
    onResetDefaults: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showSaveDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier
            .fillMaxWidth()
            .testTag("equalizer_content"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp)),
                color = MaterialTheme.colorScheme.surface
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = "Master Equalizer",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = effects.statusDetail.ifBlank {
                                if (effects.isSupported) "Hardware DSP connected (${effects.activePresetName})"
                                else "Start playback to attach hardware audio session DSP"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (effects.isSupported) {
                                MaterialTheme.colorScheme.secondary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                    Switch(
                        checked = effects.enabled,
                        onCheckedChange = onToggleEnabled,
                        enabled = effects.isSupported,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                            checkedTrackColor = MaterialTheme.colorScheme.primary
                        ),
                        modifier = Modifier.testTag("equalizer_master_switch")
                    )
                }
            }
        }

        // Presets Strip
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Presets",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    OutlinedButton(
                        onClick = { showSaveDialog = true },
                        enabled = effects.bands.isNotEmpty(),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("equalizer_save_preset_button")
                    ) {
                        Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.equalizer_save_preset))
                    }
                }

                if (effects.builtInPresets.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        effects.builtInPresets.forEachIndexed { idx, name ->
                            FilterChip(
                                label = name,
                                selected = effects.activePresetName == name,
                                onClick = { onSelectBuiltInPreset(idx) }
                            )
                        }
                    }
                }

                if (savedPresets.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        savedPresets.forEach { preset ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                FilterChip(
                                    label = preset.name,
                                    selected = effects.activePresetName == preset.name,
                                    onClick = { onApplySavedPreset(preset) }
                                )
                                if (!preset.isBuiltIn) {
                                    IconButton(
                                        onClick = { onDeleteCustomPreset(preset.id) },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = "Delete preset",
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Frequency Bands
        item {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp)),
                color = MaterialTheme.colorScheme.surface
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Frequency Bands",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (effects.bands.isEmpty()) {
                        Text(
                            text = "No hardware equalizer bands reported for the current session.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        effects.bands.forEach { band ->
                            val freqLabel = if (band.centerFreqHz >= 1000) {
                                "${"%.1f".format(band.centerFreqHz / 1000f)} kHz"
                            } else {
                                "${band.centerFreqHz} Hz"
                            }
                            val dbText = "${"%+.1f".format(band.currentLevelMb / 100f)} dB"
                            Column {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = freqLabel,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = dbText,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Slider(
                                    value = band.currentLevelMb.toFloat(),
                                    onValueChange = { onBandLevelChange(band.index, it.roundToInt()) },
                                    valueRange = band.minLevelMb.toFloat()..band.maxLevelMb.toFloat(),
                                    enabled = effects.isSupported && effects.enabled,
                                    colors = SliderDefaults.colors(
                                        thumbColor = MaterialTheme.colorScheme.primary,
                                        activeTrackColor = MaterialTheme.colorScheme.primary
                                    ),
                                    modifier = Modifier.testTag("eq_band_slider_${band.index}")
                                )
                            }
                        }
                    }
                }
            }
        }

        // Spatial & Dynamics (BassBoost, Virtualizer, Loudness)
        item {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp)),
                color = MaterialTheme.colorScheme.surface
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Dynamics & Spatial DSP",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    EffectSliderRow(
                        label = "Bass Boost",
                        valueText = if (effects.bassBoostSupported) "${effects.bassBoostStrength / 10}%" else "Unsupported",
                        value = effects.bassBoostStrength.toFloat(),
                        valueRange = 0f..1000f,
                        enabled = effects.bassBoostSupported,
                        onValueChange = { onBassBoostChange(it.roundToInt()) },
                        testTag = "eq_bass_boost_slider"
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    EffectSliderRow(
                        label = "Virtualizer / Surround",
                        valueText = if (effects.virtualizerSupported) "${effects.virtualizerStrength / 10}%" else "Unsupported",
                        value = effects.virtualizerStrength.toFloat(),
                        valueRange = 0f..1000f,
                        enabled = effects.virtualizerSupported,
                        onValueChange = { onVirtualizerChange(it.roundToInt()) },
                        testTag = "eq_virtualizer_slider"
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Loudness Normalization",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (effects.loudnessSupported) {
                                    "Target gain: +${"%.1f".format(effects.loudnessTargetGainMb / 100f)} dB"
                                } else {
                                    "LoudnessEnhancer unavailable on this device/session"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = effects.loudnessEnabled,
                            onCheckedChange = { enabled ->
                                onLoudnessChange(enabled, effects.loudnessTargetGainMb)
                            },
                            enabled = effects.loudnessSupported,
                            modifier = Modifier.testTag("eq_loudness_switch")
                        )
                    }

                    if (effects.loudnessSupported && effects.loudnessEnabled) {
                        Slider(
                            value = effects.loudnessTargetGainMb.toFloat(),
                            onValueChange = { onLoudnessChange(true, it.roundToInt()) },
                            valueRange = 0f..1500f,
                            colors = SliderDefaults.colors(
                                thumbColor = MaterialTheme.colorScheme.primary,
                                activeTrackColor = MaterialTheme.colorScheme.primary
                            )
                        )
                    }
                }
            }
        }

        item {
            OutlinedButton(
                onClick = onResetDefaults,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("eq_reset_defaults_button")
            ) {
                Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.equalizer_reset))
            }
        }
    }

    if (showSaveDialog) {
        var presetName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Save Equalizer Preset") },
            text = {
                OutlinedTextField(
                    value = presetName,
                    onValueChange = { presetName = it },
                    label = { Text("Preset name") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("eq_save_preset_input")
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (presetName.isNotBlank()) {
                            onSaveCustomPreset(presetName)
                            showSaveDialog = false
                        }
                    },
                    enabled = presetName.isNotBlank(),
                    modifier = Modifier.testTag("eq_save_preset_confirm")
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSaveDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun EffectSliderRow(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    enabled: Boolean,
    onValueChange: (Float) -> Unit,
    testTag: String
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelLarge,
                color = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            enabled = enabled,
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary
            ),
            modifier = Modifier.testTag(testTag)
        )
    }
}
