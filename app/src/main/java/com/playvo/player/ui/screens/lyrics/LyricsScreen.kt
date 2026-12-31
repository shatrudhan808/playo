package com.playvo.player.ui.screens.lyrics

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.playvo.player.R
import com.playvo.player.domain.model.LyricsModel
import com.playvo.player.ui.components.EmptyState
import com.playvo.player.ui.components.MediaXTopBar
import com.playvo.player.util.LrcAndSubtitleParser
import com.playvo.player.util.MediaFormatters

@Composable
fun LyricsScreen(
    onBackClick: () -> Unit,
    viewModel: LyricsViewModel = hiltViewModel()
) {
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val lyrics by viewModel.lyrics.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.importLyricsUri(uri)
    }

    LaunchedEffect(statusMessage) {
        statusMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.consumeMessage()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("lyrics_screen")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            MediaXTopBar(
                title = stringResource(R.string.lyrics_title),
                subtitle = playbackState.currentItem?.title ?: "No active track",
                showBackButton = true,
                onBackClick = onBackClick,
                actions = {
                    IconButton(
                        onClick = { filePicker.launch(arrayOf("text/plain", "application/octet-stream", "*/*")) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("lyrics_import_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FolderOpen,
                            contentDescription = stringResource(R.string.lyrics_import),
                            tint = MaterialTheme.colorScheme.secondary
                        )
                    }
                    if (lyrics != null) {
                        IconButton(
                            onClick = viewModel::clearLyrics,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("lyrics_clear_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "Clear lyrics",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            )

            LyricsContent(
                lyrics = lyrics,
                positionMs = playbackState.positionMs,
                onSeekToTimestamp = viewModel::seekToTimestamp,
                onPickFile = { filePicker.launch(arrayOf("text/plain", "*/*")) },
                onSaveManualLyrics = viewModel::saveManualLyrics,
                modifier = Modifier.weight(1f)
            )
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LyricsSheet(
    onDismiss: () -> Unit,
    viewModel: LyricsViewModel = hiltViewModel()
) {
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val lyrics by viewModel.lyrics.collectAsStateWithLifecycle()

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.importLyricsUri(uri)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 340.dp, max = 560.dp)
                .padding(bottom = 16.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.lyrics_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                IconButton(
                    onClick = { filePicker.launch(arrayOf("text/plain", "*/*")) },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FolderOpen,
                        contentDescription = stringResource(R.string.lyrics_import),
                        tint = MaterialTheme.colorScheme.secondary
                    )
                }
            }
            LyricsContent(
                lyrics = lyrics,
                positionMs = playbackState.positionMs,
                onSeekToTimestamp = viewModel::seekToTimestamp,
                onPickFile = { filePicker.launch(arrayOf("text/plain", "*/*")) },
                onSaveManualLyrics = viewModel::saveManualLyrics,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
fun LyricsContent(
    lyrics: LyricsModel?,
    positionMs: Long,
    onSeekToTimestamp: (Long) -> Unit,
    onPickFile: () -> Unit,
    onSaveManualLyrics: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var showEditDialog by remember { mutableStateOf(false) }
    var autoSyncEnabled by remember { mutableStateOf(true) }
    val listState = rememberLazyListState()

    val activeIndex = remember(lyrics, positionMs) {
        if (lyrics != null && lyrics.isSynced) {
            LrcAndSubtitleParser.findActiveLineIndex(lyrics.lines, positionMs)
        } else {
            -1
        }
    }

    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress && lyrics?.isSynced == true) {
            autoSyncEnabled = false
        }
    }

    LaunchedEffect(activeIndex, autoSyncEnabled) {
        if (autoSyncEnabled && activeIndex >= 0) {
            runCatching { listState.animateScrollToItem(activeIndex.coerceAtLeast(0)) }
        }
    }

    Box(modifier = modifier.fillMaxWidth().testTag("lyrics_content")) {
        if (lyrics == null || lyrics.lines.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                EmptyState(
                    title = "No Lyrics Found",
                    message = "Load a local .lrc or .txt lyrics file, or paste lyrics manually to sync with playback.",
                    icon = Icons.Rounded.Lyrics,
                    primaryActionLabel = stringResource(R.string.lyrics_import),
                    onPrimaryAction = onPickFile,
                    secondaryActionLabel = stringResource(R.string.lyrics_paste),
                    onSecondaryAction = { showEditDialog = true }
                )
            }
        } else {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            text = "${lyrics.sourceLabel} • ${if (lyrics.isSynced) "Synced LRC" else "Plain Text"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    OutlinedButton(
                        onClick = { showEditDialog = true },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("lyrics_edit_button")
                    ) {
                        Icon(Icons.Rounded.EditNote, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Edit")
                    }
                }

                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    itemsIndexed(lyrics.lines, key = { idx, line -> "l_${idx}_${line.timestampMs}" }) { index, line ->
                        val isActive = index == activeIndex
                        val clickableModifier = if (line.timestampMs != null) {
                            Modifier.clickable {
                                autoSyncEnabled = true
                                onSeekToTimestamp(line.timestampMs)
                            }
                        } else {
                            Modifier
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .then(clickableModifier)
                                .background(
                                    if (isActive) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                                    else MaterialTheme.colorScheme.background.copy(alpha = 0f)
                                )
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                                .testTag("lyric_line_$index"),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            if (line.timestampMs != null && isActive) {
                                Text(
                                    text = MediaFormatters.formatDuration(line.timestampMs),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Text(
                                text = line.text,
                                style = if (isActive) MaterialTheme.typography.titleLarge else MaterialTheme.typography.bodyLarge,
                                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                                color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }

            if (lyrics.isSynced && !autoSyncEnabled) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 16.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .clickable { autoSyncEnabled = true }
                        .minimumInteractiveComponentSize()
                        .testTag("lyrics_resume_sync_button"),
                    color = MaterialTheme.colorScheme.primary
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Sync,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = stringResource(R.string.lyrics_resume_sync),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                }
            }
        }
    }

    if (showEditDialog) {
        var rawText by remember(lyrics) { mutableStateOf(lyrics?.rawText ?: "") }
        AlertDialog(
            onDismissRequest = { showEditDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text(stringResource(R.string.lyrics_paste)) },
            text = {
                OutlinedTextField(
                    value = rawText,
                    onValueChange = { rawText = it },
                    label = { Text("Supports [mm:ss.xx] LRC or plain text") },
                    minLines = 5,
                    maxLines = 10,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("lyrics_paste_input")
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (rawText.isNotBlank()) {
                            onSaveManualLyrics(rawText)
                            showEditDialog = false
                        }
                    },
                    enabled = rawText.isNotBlank(),
                    modifier = Modifier.testTag("lyrics_paste_save")
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}
