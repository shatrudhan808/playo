package com.playvo.player.ui.screens.connectivity

import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Http
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import com.playvo.player.R
import com.playvo.player.ui.components.EmptyState
import com.playvo.player.ui.components.MediaXTopBar
import com.playvo.player.ui.components.PlaybackSlider
import com.playvo.player.ui.components.SectionHeader

@OptIn(UnstableApi::class)
@Composable
fun NetworkMediaPlayerScreen(
    streamId: String?,
    onBackClick: () -> Unit,
    onOpenAddStream: () -> Unit,
    onOpenHistory: () -> Unit,
    viewModel: NetworkStreamViewModel = hiltViewModel()
) {
    BackHandler(onBack = onBackClick)

    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val activePlayer by viewModel.player.collectAsStateWithLifecycle()
    val activeStream by viewModel.activeStream.collectAsStateWithLifecycle()

    LaunchedEffect(streamId) {
        viewModel.openStreamById(streamId)
    }

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .testTag("network_media_player_screen")
        ) {
            MediaXTopBar(
                title = activeStream?.title ?: playbackState.currentItem?.title ?: stringResource(R.string.network_player_title),
                subtitle = activeStream?.protocol?.label ?: playbackState.currentItem?.artist ?: "HLS / DASH / RTSP / HTTP",
                showBackButton = true,
                onBackClick = onBackClick,
                actions = {
                    IconButton(
                        onClick = onOpenHistory,
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("network_player_history_button")
                    ) {
                        Icon(Icons.Rounded.History, contentDescription = "Stream history")
                    }
                    IconButton(
                        onClick = onOpenAddStream,
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("network_player_add_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Open another URL", tint = MaterialTheme.colorScheme.primary)
                    }
                }
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                if (activePlayer != null) {
                    AndroidView(
                        factory = { ctx ->
                            PlayerView(ctx).apply {
                                useController = false
                                player = activePlayer
                            }
                        },
                        update = { view ->
                            if (view.player !== activePlayer) view.player = activePlayer
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }
                if (playbackState.isBuffering) {
                    CircularProgressIndicator()
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .widthIn(max = 680.dp)
                    .align(Alignment.CenterHorizontally)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                playbackState.errorMessage?.let { err ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, modifier = Modifier.weight(1f))
                            IconButton(onClick = viewModel::retry) {
                                Icon(Icons.Rounded.Refresh, contentDescription = "Retry stream", tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }

                PlaybackSlider(
                    positionMs = playbackState.positionMs,
                    durationMs = playbackState.durationMs,
                    onSeekTo = viewModel::seekTo
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = viewModel::togglePlayPause,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("network_player_play_pause")
                    ) {
                        Icon(if (playbackState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(if (playbackState.isPlaying) "Pause" else "Play")
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(1.0f, 1.25f, 1.5f).forEach { spd ->
                            FilterChip(
                                selected = playbackState.playbackSpeed == spd,
                                onClick = { viewModel.setSpeed(spd) },
                                label = { Text("${spd}x") }
                            )
                        }
                    }
                }

                activeStream?.let { stream ->
                    if (stream.customHeadersSummary.isNotBlank()) {
                        Text(
                            "Protected Headers: ${stream.customHeadersSummary}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun AddNetworkStreamScreen(
    prefillUrl: String,
    onBackClick: () -> Unit,
    onOpenPlayer: (streamId: String) -> Unit,
    viewModel: NetworkStreamViewModel = hiltViewModel()
) {
    BackHandler(onBack = onBackClick)

    val validation by viewModel.validation.collectAsStateWithLifecycle()
    val feedback by viewModel.feedback.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var title by rememberSaveable { mutableStateOf("") }
    var url by rememberSaveable { mutableStateOf(prefillUrl) }
    var headers by rememberSaveable { mutableStateOf("") }
    var allowHttp by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(url, allowHttp) {
        viewModel.validateUrl(url, allowHttp)
    }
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
                .testTag("add_network_stream_screen")
        ) {
            MediaXTopBar(
                title = stringResource(R.string.add_stream_title),
                subtitle = "HTTPS, HLS (.m3u8), DASH (.mpd), RTSP & Opt-In HTTP",
                showBackButton = true,
                onBackClick = onBackClick
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .widthIn(max = 680.dp)
                    .align(Alignment.CenterHorizontally),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    OutlinedTextField(
                        value = url,
                        onValueChange = { url = it },
                        label = { Text("Stream URL") },
                        placeholder = { Text("https://example.com/live/master.m3u8") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("stream_url_input")
                    )
                }

                item {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Display Title (Optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("stream_title_input")
                    )
                }

                item {
                    OutlinedTextField(
                        value = headers,
                        onValueChange = { headers = it },
                        label = { Text("Custom HTTP Headers (Optional, Keystore encrypted)") },
                        placeholder = { Text("Authorization: Bearer ...\nUser-Agent: Playo") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth().testTag("stream_headers_input")
                    )
                }

                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { allowHttp = !allowHttp }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = allowHttp,
                                onCheckedChange = { allowHttp = it },
                                modifier = Modifier.testTag("stream_allow_http_checkbox")
                            )
                            Column(modifier = Modifier.padding(start = 6.dp)) {
                                Text("Allow unencrypted HTTP stream", style = MaterialTheme.typography.titleSmall)
                                Text("Required for plain http:// LAN or legacy streams (HTTPS preferred)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }

                if (url.isNotBlank()) {
                    item {
                        val isError = !validation.isValid
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (isError) MaterialTheme.colorScheme.error.copy(alpha = 0.14f)
                            else MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                            modifier = Modifier.fillMaxWidth().testTag("stream_validation_card")
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = if (isError) (validation.errorMessage ?: "Invalid URL") else "Valid ${validation.protocol.label} Stream",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                                )
                                validation.warnings.forEach { warn ->
                                    Text(warn, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }

                item {
                    Button(
                        enabled = validation.isValid,
                        onClick = {
                            viewModel.addAndPlayStream(title, url, headers, allowHttp, onOpenPlayer)
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("stream_play_button")
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Open & Stream Media")
                    }
                }
            }
        }
    }
}

@Composable
fun NetworkStreamHistoryScreen(
    onBackClick: () -> Unit,
    onAddStream: () -> Unit,
    onPlayStream: (streamId: String) -> Unit,
    viewModel: NetworkStreamViewModel = hiltViewModel()
) {
    BackHandler(onBack = onBackClick)

    val streams by viewModel.streams.collectAsStateWithLifecycle()

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .testTag("network_stream_history_screen")
        ) {
            MediaXTopBar(
                title = stringResource(R.string.stream_history_title),
                subtitle = "${streams.size} saved & recent network URLs",
                showBackButton = true,
                onBackClick = onBackClick,
                actions = {
                    if (streams.isNotEmpty()) {
                        IconButton(
                            onClick = viewModel::clearHistory,
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("stream_history_clear_button")
                        ) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Clear non-favorite stream history", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                    IconButton(
                        onClick = onAddStream,
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("stream_history_add_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Add network stream", tint = MaterialTheme.colorScheme.primary)
                    }
                }
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .widthIn(max = 700.dp)
                    .align(Alignment.CenterHorizontally),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (streams.isEmpty()) {
                    item {
                        EmptyState(
                            title = "No saved network streams",
                            message = "Open HTTPS, HLS, DASH, or RTSP URLs with SSRF protection and Keystore-sealed custom headers.",
                            icon = Icons.Rounded.Http,
                            primaryActionLabel = "Add Stream URL",
                            onPrimaryAction = onAddStream
                        )
                    }
                } else {
                    item { SectionHeader(title = "Recent & Bookmarked Streams") }
                    items(streams, key = { it.id }) { stream ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                                .clickable { onPlayStream(stream.id) }
                                .minimumInteractiveComponentSize()
                                .testTag("stream_history_item_${stream.id}"),
                            color = MaterialTheme.colorScheme.surface
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(Icons.Rounded.Http, contentDescription = stream.protocol.label, tint = MaterialTheme.colorScheme.primary)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(stream.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${stream.protocol.label} • ${stream.url}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                IconButton(
                                    onClick = { viewModel.toggleFavorite(stream.id) },
                                    modifier = Modifier.minimumInteractiveComponentSize().testTag("stream_fav_${stream.id}")
                                ) {
                                    Icon(
                                        imageVector = if (stream.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                        contentDescription = "Favorite stream",
                                        tint = if (stream.isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(
                                    onClick = { viewModel.deleteStream(stream.id) },
                                    modifier = Modifier.minimumInteractiveComponentSize().testTag("stream_delete_${stream.id}")
                                ) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Delete stream", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
