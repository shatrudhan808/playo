package com.playvo.player.ui.screens.connectivity

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.playvo.player.R
import com.playvo.player.ui.components.MediaXTopBar
import com.playvo.player.ui.components.SectionHeader

@Composable
fun AndroidAutoSettingsScreen(
    onBackClick: () -> Unit,
    viewModel: ConnectedDevicesViewModel = hiltViewModel()
) {
    BackHandler(onBack = onBackClick)

    val settings by viewModel.androidAutoSettings.collectAsStateWithLifecycle()
    val feedback by viewModel.feedback.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(feedback) {
        feedback?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.consumeFeedback()
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .testTag("android_auto_settings_screen")
        ) {
            MediaXTopBar(
                title = stringResource(R.string.android_auto_settings_title),
                subtitle = "MediaLibraryService Car Browse Tree & Safety Rules",
                showBackButton = true,
                onBackClick = onBackClick
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .widthIn(max = 700.dp)
                    .align(Alignment.CenterHorizontally),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f), RoundedCornerShape(18.dp)),
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Icon(Icons.Rounded.DirectionsCar, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Text("Driver Safety & Privacy Guarantees", style = MaterialTheme.typography.titleMedium)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Rounded.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                                Text(
                                    "Video items are strictly excluded from Android Auto browse and search results for driver safety.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                item {
                    SectionHeader(title = "Car Head-Unit Integration")
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp)),
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface
                    ) {
                        Column {
                            AutoToggleRow(
                                title = "Enable Android Auto Browse Tree",
                                subtitle = "Expose safe audio catalog to MediaBrowser head units",
                                checked = settings.enabled,
                                onCheckedChange = { checked -> viewModel.updateAndroidAutoSettings { it.copy(enabled = checked) } },
                                testTag = "auto_toggle_enabled"
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            AutoToggleRow(
                                title = "Show Recently Played Node",
                                subtitle = "Include recent audio tracks at the top of the root menu",
                                checked = settings.browseTreeShowRecent,
                                onCheckedChange = { checked -> viewModel.updateAndroidAutoSettings { it.copy(browseTreeShowRecent = checked) } },
                                testTag = "auto_toggle_recent"
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            AutoToggleRow(
                                title = "Show Favorites Node",
                                subtitle = "Expose liked songs folder in Android Auto",
                                checked = settings.browseTreeShowFavorites,
                                onCheckedChange = { checked -> viewModel.updateAndroidAutoSettings { it.copy(browseTreeShowFavorites = checked) } },
                                testTag = "auto_toggle_favorites"
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            AutoToggleRow(
                                title = "Show Playlists Node",
                                subtitle = "Expose audio playlists for quick in-car queue selection",
                                checked = settings.browseTreeShowPlaylists,
                                onCheckedChange = { checked -> viewModel.updateAndroidAutoSettings { it.copy(browseTreeShowPlaylists = checked) } },
                                testTag = "auto_toggle_playlists"
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            AutoToggleRow(
                                title = "Show Album Artwork in Car",
                                subtitle = "Provide track & album artwork metadata over MediaLibrarySession",
                                checked = settings.showArtworkInCar,
                                onCheckedChange = { checked -> viewModel.updateAndroidAutoSettings { it.copy(showArtworkInCar = checked) } },
                                testTag = "auto_toggle_artwork"
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            AutoToggleRow(
                                title = "Voice & Head-Unit Search",
                                subtitle = "Allow Google Assistant & car dashboard audio search",
                                checked = settings.voiceSearchEnabled,
                                onCheckedChange = { checked -> viewModel.updateAndroidAutoSettings { it.copy(voiceSearchEnabled = checked) } },
                                testTag = "auto_toggle_voice_search"
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            AutoToggleRow(
                                title = "Playback Resumption on Connect",
                                subtitle = "Restore last audio queue via MediaLibraryService resumption",
                                checked = settings.resumeOnConnect,
                                onCheckedChange = { checked -> viewModel.updateAndroidAutoSettings { it.copy(resumeOnConnect = checked) } },
                                testTag = "auto_toggle_resume"
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AutoToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}
