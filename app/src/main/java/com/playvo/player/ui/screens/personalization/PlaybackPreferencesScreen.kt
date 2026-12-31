package com.playvo.player.ui.screens.personalization

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.playvo.player.domain.model.VideoAspectRatio
import com.playvo.player.ui.components.MediaXTopBar

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlaybackPreferencesScreen(
    onBackClick: () -> Unit,
    viewModel: PersonalizationViewModel = hiltViewModel()
) {
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        MediaXTopBar(
            title = "Playback Preferences",
            subtitle = "Speed, Languages, Aspect Ratio & Behavior",
            showBackButton = true,
            onBackClick = onBackClick
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text("Default Video Speed", style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { speed ->
                    FilterChip(
                        selected = prefs.defaultPlaybackSpeed == speed,
                        onClick = { viewModel.setDefaultPlaybackSpeed(speed) },
                        label = { Text("${speed}x") }
                    )
                }
            }

            Text("Seek Interval", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(5, 10, 15, 30).forEach { sec ->
                    FilterChip(
                        selected = prefs.seekIntervalSec == sec,
                        onClick = { viewModel.setSeekIntervalSec(sec) },
                        label = { Text("${sec}s") }
                    )
                }
            }

            Text("Default Video Aspect Ratio", style = MaterialTheme.typography.titleMedium)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(VideoAspectRatio.FIT, VideoAspectRatio.FILL, VideoAspectRatio.CROP, VideoAspectRatio.RATIO_16_9).forEach { ratio ->
                    FilterChip(
                        selected = prefs.defaultAspectRatio == ratio,
                        onClick = { viewModel.setDefaultAspectRatio(ratio) },
                        label = { Text(ratio.label) }
                    )
                }
            }

            OutlinedTextField(
                value = prefs.preferredAudioLanguage,
                onValueChange = viewModel::setPreferredAudioLanguage,
                label = { Text("Preferred Audio Language Code (e.g. en, es, ja)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = prefs.preferredSubtitleLanguage,
                onValueChange = viewModel::setPreferredSubtitleLanguage,
                label = { Text("Preferred Subtitle Language Code (e.g. en)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Auto-play Next Item", style = MaterialTheme.typography.titleSmall)
                Switch(checked = prefs.autoNextEnabled, onCheckedChange = viewModel::setAutoNextEnabled)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Background Video Audio", style = MaterialTheme.typography.titleSmall)
                Switch(checked = prefs.backgroundVideoPlayback, onCheckedChange = viewModel::setBackgroundVideoPlayback)
            }
        }
    }
}
