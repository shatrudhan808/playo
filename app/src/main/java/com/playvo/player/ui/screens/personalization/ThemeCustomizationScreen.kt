package com.playvo.player.ui.screens.personalization

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.playvo.player.domain.model.AppThemeMode
import com.playvo.player.domain.model.ThemeAccentPreset
import com.playvo.player.domain.model.ThemePersonalizationConfig
import com.playvo.player.domain.model.UiDensityMode
import com.playvo.player.ui.components.MediaXTopBar

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ThemeCustomizationScreen(
    onBackClick: () -> Unit,
    viewModel: PersonalizationViewModel = hiltViewModel()
) {
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val config = prefs.themeConfig

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        MediaXTopBar(
            title = "Theme & Appearance",
            subtitle = "Theme mode, accents, density & accessibility",
            showBackButton = true,
            onBackClick = onBackClick
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .widthIn(max = 680.dp)
                .align(Alignment.CenterHorizontally)
                .verticalScroll(rememberScrollState())
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Palette, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Live Preview", style = MaterialTheme.typography.titleMedium)
                    }
                    Text(
                        text = "Playo adapts buttons, mini-player highlights, density spacing, and font scaling across every screen.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(onClick = {}) { Text("Sample Primary Action") }
                }
            }

            Text("Theme Mode", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AppThemeMode.entries.forEach { mode ->
                    FilterChip(
                        selected = config.themeMode == mode,
                        onClick = { viewModel.transformThemeConfig { it.copy(themeMode = mode) } },
                        label = { Text(mode.label) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("theme_mode_${mode.name}")
                    )
                }
            }

            Text("Accent Preset", style = MaterialTheme.typography.titleMedium)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ThemeAccentPreset.entries.filter { it != ThemeAccentPreset.CUSTOM }.forEach { preset ->
                    val selected = config.accentPreset == preset && !config.useDynamicColor
                    Card(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                viewModel.transformThemeConfig {
                                    it.copy(accentPreset = preset, useDynamicColor = false)
                                }
                            }
                            .border(
                                width = if (selected) 2.dp else 1.dp,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                shape = RoundedCornerShape(12.dp)
                            )
                            .testTag("theme_preset_${preset.name}"),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(16.dp)
                                    .clip(CircleShape)
                                    .background(Color(preset.primaryArgb.toInt()))
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(preset.label, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Android Dynamic Color", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "Use Material You wallpaper palette on Android 12+",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = config.useDynamicColor,
                        onCheckedChange = { enabled ->
                            viewModel.transformThemeConfig { it.copy(useDynamicColor = enabled) }
                        }
                    )
                }
            }

            Text("UI Density", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                UiDensityMode.entries.forEach { mode ->
                    FilterChip(
                        selected = config.densityMode == mode,
                        onClick = { viewModel.transformThemeConfig { it.copy(densityMode = mode) } },
                        label = { Text(mode.label) },
                        modifier = Modifier.testTag("theme_density_${mode.name}")
                    )
                }
            }

            Column {
                Text(
                    text = "Typography Scale: ${"%.2f".format(config.fontScaleMultiplier)}x",
                    style = MaterialTheme.typography.titleSmall
                )
                Slider(
                    value = config.fontScaleMultiplier,
                    onValueChange = { scale ->
                        viewModel.transformThemeConfig { it.copy(fontScaleMultiplier = scale) }
                    },
                    valueRange = 0.90f..1.25f,
                    steps = 6
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Reduced Motion", style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = "Minimize animated transitions across lists and players",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = config.reducedMotion,
                    onCheckedChange = { reduced ->
                        viewModel.transformThemeConfig { it.copy(reducedMotion = reduced) }
                    },
                    modifier = Modifier.testTag("theme_reduced_motion_switch")
                )
            }

            Button(
                onClick = { viewModel.updateThemeConfig(ThemePersonalizationConfig()) },
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
            ) {
                Text("Reset to Playo Default (Acid Lime)")
            }
        }
    }
}
