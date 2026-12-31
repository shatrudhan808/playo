package com.playvo.player.ui.screens.learning

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.playvo.player.ui.components.EmptyState
import com.playvo.player.ui.components.MediaXTopBar
import com.playvo.player.util.TranscriptParser

@Composable
fun TranscriptViewerScreen(
    mediaId: String,
    onBackClick: () -> Unit,
    onJumpToPlayer: (mediaId: String, timestampMs: Long) -> Unit,
    viewModel: WatchAndLearnViewModel = hiltViewModel()
) {
    val activeMedia by viewModel.activeMedia.collectAsStateWithLifecycle()
    val transcript by viewModel.transcript.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()

    var searchQuery by remember { mutableStateOf("") }
    var autoScroll by remember { mutableStateOf(true) }
    var showEditDialog by remember { mutableStateOf(false) }
    var draftText by remember { mutableStateOf("") }

    LaunchedEffect(mediaId) {
        viewModel.selectMedia(mediaId)
    }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.importTranscriptUri(mediaId, uri)
    }

    val lines = remember(transcript, searchQuery) {
        val all = transcript?.lines.orEmpty()
        if (searchQuery.isBlank()) all
        else all.filter { it.text.contains(searchQuery.trim(), ignoreCase = true) }
    }

    val currentPos = if (playbackState.currentItem?.id == mediaId) playbackState.positionMs else -1L
    val activeLineIndex = remember(lines, currentPos) {
        if (currentPos < 0L || lines.isEmpty()) -1
        else lines.indexOfLast { it.timestampMs <= currentPos }.coerceAtLeast(0)
    }

    val listState = rememberLazyListState()
    LaunchedEffect(activeLineIndex, autoScroll) {
        if (autoScroll && activeLineIndex >= 0 && activeLineIndex < lines.size) {
            listState.animateScrollToItem(activeLineIndex)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        MediaXTopBar(
            title = "Transcript Viewer",
            subtitle = activeMedia?.title ?: "SRT / VTT / LRC / Notes",
            showBackButton = true,
            onBackClick = onBackClick,
            actions = {
                IconButton(
                    onClick = { filePicker.launch(arrayOf("text/*", "application/x-subrip", "*/*")) },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Rounded.FileOpen, contentDescription = "Import transcript file")
                }
                IconButton(
                    onClick = {
                        draftText = transcript?.rawText.orEmpty()
                        showEditDialog = true
                    },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Rounded.EditNote, contentDescription = "Paste or edit transcript")
                }
                if (transcript != null) {
                    IconButton(
                        onClick = { viewModel.deleteTranscript(mediaId) },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete transcript")
                    }
                }
            }
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search transcript...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier
                    .weight(1f)
                    .testTag("transcript_search_input")
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Auto-scroll", style = MaterialTheme.typography.labelSmall)
                Switch(checked = autoScroll, onCheckedChange = { autoScroll = it })
            }
        }

        if (lines.isEmpty()) {
            EmptyState(
                title = "No Transcript Attached",
                message = "Import an .srt, .vtt, .lrc, or timestamped text file, or paste transcript text manually.",
                icon = Icons.Rounded.Description,
                primaryActionLabel = "Import Transcript File",
                onPrimaryAction = { filePicker.launch(arrayOf("text/*", "*/*")) },
                secondaryActionLabel = "Paste Transcript",
                onSecondaryAction = {
                    draftText = ""
                    showEditDialog = true
                }
            )
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(lines, key = { "${it.index}_${it.timestampMs}" }) { line ->
                    val isActive = line.index == activeLineIndex
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                viewModel.seekTo(line.timestampMs)
                                onJumpToPlayer(mediaId, line.timestampMs)
                            }
                            .testTag("transcript_line_${line.index}"),
                        colors = CardDefaults.cardColors(
                            containerColor = if (isActive) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                            } else {
                                MaterialTheme.colorScheme.surface
                            }
                        ),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Text(
                                text = TranscriptParser.formatTimestamp(line.timestampMs),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.width(56.dp)
                            )
                            Text(
                                text = line.text,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }
    }

    if (showEditDialog) {
        AlertDialog(
            onDismissRequest = { showEditDialog = false },
            title = { Text("Paste or Edit Transcript") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Supports SRT, VTT, LRC ([mm:ss]), or plain paragraphs.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = draftText,
                        onValueChange = { draftText = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(200.dp)
                            .testTag("transcript_paste_input"),
                        placeholder = { Text("[00:10] Introduction to the core topic...") }
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.saveTranscriptText(mediaId, draftText)
                        showEditDialog = false
                    },
                    modifier = Modifier.testTag("transcript_save_button")
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showEditDialog = false }) { Text("Cancel") }
            }
        )
    }
}
