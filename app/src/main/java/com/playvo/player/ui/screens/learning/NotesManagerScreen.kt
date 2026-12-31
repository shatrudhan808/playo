package com.playvo.player.ui.screens.learning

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.playvo.player.domain.model.LearningNoteModel
import com.playvo.player.ui.components.EmptyState
import com.playvo.player.ui.components.MediaXTopBar
import com.playvo.player.util.TranscriptParser

@Composable
fun NotesManagerScreen(
    mediaIdFilter: String? = null,
    onBackClick: () -> Unit,
    onJumpToNoteMedia: (mediaId: String, timestampMs: Long) -> Unit,
    viewModel: WatchAndLearnViewModel = hiltViewModel()
) {
    val searchQuery by viewModel.noteSearchQuery.collectAsStateWithLifecycle()
    val allNotes by viewModel.allNotes.collectAsStateWithLifecycle()
    val exportedMarkdown by viewModel.exportedMarkdown.collectAsStateWithLifecycle()
    val clipboard = LocalClipboardManager.current

    var editingNote by remember { mutableStateOf<LearningNoteModel?>(null) }
    var showEditor by remember { mutableStateOf(false) }
    var draftTitle by remember { mutableStateOf("") }
    var draftContent by remember { mutableStateOf("") }
    var draftTags by remember { mutableStateOf("") }

    LaunchedEffect(mediaIdFilter) {
        if (!mediaIdFilter.isNullOrBlank()) viewModel.selectMedia(mediaIdFilter)
    }

    val visibleNotes = remember(allNotes, mediaIdFilter) {
        if (mediaIdFilter.isNullOrBlank()) allNotes
        else allNotes.filter { it.mediaId == mediaIdFilter }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            if (!mediaIdFilter.isNullOrBlank()) {
                FloatingActionButton(
                    onClick = {
                        editingNote = null
                        draftTitle = ""
                        draftContent = ""
                        draftTags = ""
                        showEditor = true
                    },
                    modifier = Modifier.testTag("notes_add_fab")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Add note")
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(MaterialTheme.colorScheme.background)
        ) {
            MediaXTopBar(
                title = "Study Notes Manager",
                subtitle = "${visibleNotes.size} note(s)",
                showBackButton = true,
                onBackClick = onBackClick,
                actions = {
                    IconButton(
                        onClick = { viewModel.exportNotes(mediaIdFilter) },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = "Export Markdown notes")
                    }
                }
            )

            OutlinedTextField(
                value = searchQuery,
                onValueChange = viewModel::setNoteSearchQuery,
                placeholder = { Text("Search notes & tags...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .testTag("notes_search_input")
            )

            if (visibleNotes.isEmpty()) {
                EmptyState(
                    title = "No Saved Study Notes",
                    message = "Capture timestamped study notes inside Watch & Learn to review or export them here.",
                    icon = Icons.Rounded.EditNote
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(visibleNotes, key = { it.id }) { note ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onJumpToNoteMedia(note.mediaId, note.timestampMs) },
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = "[${TranscriptParser.formatTimestamp(note.timestampMs)}] ${note.title}",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    if (note.mediaTitle.isNotBlank()) {
                                        Text(
                                            text = note.mediaTitle,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.secondary
                                        )
                                    }
                                    Text(note.content, style = MaterialTheme.typography.bodyMedium)
                                    if (note.tags.isNotEmpty()) {
                                        Text(
                                            text = note.tags.joinToString(" • "),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = {
                                        editingNote = note
                                        draftTitle = note.title
                                        draftContent = note.content
                                        draftTags = note.tags.joinToString(", ")
                                        showEditor = true
                                    }
                                ) {
                                    Icon(Icons.Rounded.Edit, contentDescription = "Edit note")
                                }
                                IconButton(onClick = { viewModel.deleteNote(note.id) }) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete note")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showEditor) {
        val targetMediaId = editingNote?.mediaId ?: mediaIdFilter.orEmpty()
        AlertDialog(
            onDismissRequest = { showEditor = false },
            title = { Text(if (editingNote == null) "New Note" else "Edit Note") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = draftTitle,
                        onValueChange = { draftTitle = it },
                        label = { Text("Title") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = draftContent,
                        onValueChange = { draftContent = it },
                        label = { Text("Content") },
                        minLines = 3
                    )
                    OutlinedTextField(
                        value = draftTags,
                        onValueChange = { draftTags = it },
                        label = { Text("Tags (comma separated)") },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.saveNote(
                            id = editingNote?.id ?: 0L,
                            mediaId = targetMediaId,
                            timestampMs = editingNote?.timestampMs ?: 0L,
                            title = draftTitle,
                            content = draftContent,
                            tagsInput = draftTags
                        )
                        showEditor = false
                    },
                    enabled = draftContent.isNotBlank() && targetMediaId.isNotBlank()
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showEditor = false }) { Text("Cancel") }
            }
        )
    }

    if (exportedMarkdown != null) {
        AlertDialog(
            onDismissRequest = viewModel::clearExportedMarkdown,
            title = { Text("Exported Markdown Notes") },
            text = {
                LazyColumn(modifier = Modifier.height(240.dp)) {
                    item { Text(exportedMarkdown ?: "", style = MaterialTheme.typography.bodySmall) }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        clipboard.setText(AnnotatedString(exportedMarkdown.orEmpty()))
                        viewModel.clearExportedMarkdown()
                    }
                ) { Text("Copy Markdown") }
            },
            dismissButton = {
                TextButton(onClick = viewModel::clearExportedMarkdown) { Text("Close") }
            }
        )
    }
}
