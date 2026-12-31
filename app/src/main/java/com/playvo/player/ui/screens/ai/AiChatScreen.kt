package com.playvo.player.ui.screens.ai

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.playvo.player.domain.model.AiMessageRole
import com.playvo.player.ui.components.EmptyState
import com.playvo.player.ui.components.MediaXTopBar

@Composable
fun AiChatScreen(
    conversationId: Long,
    initialMediaId: String?,
    onBackClick: () -> Unit,
    onOpenSummary: (String) -> Unit,
    viewModel: AiAssistantViewModel = hiltViewModel()
) {
    val conversations by viewModel.conversations.collectAsStateWithLifecycle()
    val messages by viewModel.activeMessages.collectAsStateWithLifecycle()
    val allMedia by viewModel.allMedia.collectAsStateWithLifecycle()
    val streamingPartial by viewModel.streamingPartial.collectAsStateWithLifecycle()
    val streamingSource by viewModel.streamingSourceLabel.collectAsStateWithLifecycle()
    val isSending by viewModel.isSending.collectAsStateWithLifecycle()
    val showConsent by viewModel.showConsentDialog.collectAsStateWithLifecycle()
    val errorMessage by viewModel.errorMessage.collectAsStateWithLifecycle()
    val exportedText by viewModel.exportedText.collectAsStateWithLifecycle()

    var activeConvId by remember { mutableStateOf(conversationId) }
    var inputPrompt by remember { mutableStateOf("") }
    var showMediaLinkDialog by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current

    LaunchedEffect(conversationId, initialMediaId) {
        viewModel.selectOrCreateConversation(conversationId, initialMediaId) { resolved ->
            activeConvId = resolved
        }
    }

    val voiceLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
            if (!spoken.isNullOrBlank()) {
                inputPrompt = spoken
            }
        }
    }

    val activeConversation = conversations.firstOrNull { it.id == activeConvId }
    val suggestions = listOf(
        "Summarize this media",
        "Find key timestamps",
        "List my notes & bookmarks",
        "Explain the main concepts"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .imePadding()
    ) {
        MediaXTopBar(
            title = activeConversation?.title ?: "AI Media Chat",
            subtitle = activeConversation?.linkedMediaTitle ?: "Tap link icon to attach media context",
            showBackButton = true,
            onBackClick = onBackClick,
            actions = {
                IconButton(
                    onClick = { showMediaLinkDialog = true },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Rounded.Link, contentDescription = "Link media")
                }
                IconButton(
                    onClick = viewModel::exportActiveConversation,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = "Export chat")
                }
            }
        )

        if (errorMessage != null) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.error.copy(alpha = 0.16f))
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = errorMessage ?: "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = viewModel::clearError) { Text("Dismiss") }
                }
            }
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(suggestions) { suggestion ->
                AssistChip(
                    onClick = {
                        inputPrompt = suggestion
                        viewModel.sendPrompt(suggestion)
                        inputPrompt = ""
                    },
                    label = { Text(suggestion) }
                )
            }
            activeConversation?.linkedMediaId?.let { linkedId ->
                item {
                    AssistChip(
                        onClick = { onOpenSummary(linkedId) },
                        label = { Text("Open AI Summary") }
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (messages.isEmpty() && streamingPartial == null) {
                item {
                    EmptyState(
                        title = "Ask Playo Assistant",
                        message = "Ask about the current video, find transcript timestamps, review notes, or generate study help.",
                        icon = Icons.Rounded.AutoAwesome
                    )
                }
            }

            items(messages, key = { it.id }) { msg ->
                val isUser = msg.role == AiMessageRole.USER
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = if (isUser) Alignment.End else Alignment.Start
                ) {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = when {
                                msg.isError -> MaterialTheme.colorScheme.error.copy(alpha = 0.18f)
                                isUser -> MaterialTheme.colorScheme.primary.copy(alpha = 0.24f)
                                else -> MaterialTheme.colorScheme.surfaceVariant
                            }
                        ),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = msg.contextSourceLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = msg.content,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            if (streamingPartial != null) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = streamingSource ?: "Generating...",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                            if (streamingPartial!!.isNotBlank()) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(text = streamingPartial!!, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }
        }

        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 4.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                            putExtra(RecognizerIntent.EXTRA_PROMPT, "Ask Playo Assistant")
                        }
                        runCatching { voiceLauncher.launch(intent) }
                    },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Rounded.Mic, contentDescription = "Voice prompt")
                }

                OutlinedTextField(
                    value = inputPrompt,
                    onValueChange = { inputPrompt = it },
                    placeholder = { Text("Ask about media, timestamps, notes...") },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("ai_chat_input"),
                    maxLines = 3
                )

                IconButton(
                    onClick = {
                        val p = inputPrompt
                        inputPrompt = ""
                        viewModel.sendPrompt(p)
                    },
                    enabled = inputPrompt.isNotBlank() && !isSending,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("ai_chat_send_button")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send prompt")
                }
            }
        }
    }

    if (showConsent) {
        AlertDialog(
            onDismissRequest = viewModel::dismissConsentDialog,
            title = { Text("Allow Cloud Gemini AI?") },
            text = {
                Text(
                    "Sending prompts with Cloud AI sends only the linked media's title, metadata, transcript, and notes to Gemini. Private Vault files are NEVER sent. You can also continue offline using On-Device Local mode."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = viewModel::grantCloudConsentAndResume,
                    modifier = Modifier.testTag("ai_consent_confirm_button")
                ) { Text("Allow Cloud Gemini") }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = viewModel::dismissConsentDialogUseLocal,
                    modifier = Modifier.testTag("ai_consent_local_button")
                ) { Text("Use Local Only") }
            }
        )
    }

    if (showMediaLinkDialog) {
        AlertDialog(
            onDismissRequest = { showMediaLinkDialog = false },
            title = { Text("Attach Media Context") },
            text = {
                LazyColumn(modifier = Modifier.height(260.dp)) {
                    item {
                        TextButton(
                            onClick = {
                                viewModel.updateLinkedMedia(activeConvId, null)
                                showMediaLinkDialog = false
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("None (General Library)") }
                    }
                    items(allMedia.take(25), key = { it.id }) { item ->
                        TextButton(
                            onClick = {
                                viewModel.updateLinkedMedia(activeConvId, item.id)
                                showMediaLinkDialog = false
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = item.title,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showMediaLinkDialog = false }) { Text("Close") }
            }
        )
    }

    if (exportedText != null) {
        AlertDialog(
            onDismissRequest = viewModel::clearExportedText,
            title = { Text("Exported Conversation") },
            text = {
                LazyColumn(modifier = Modifier.height(240.dp)) {
                    item {
                        Text(text = exportedText ?: "", style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        clipboard.setText(AnnotatedString(exportedText.orEmpty()))
                        viewModel.clearExportedText()
                    }
                ) { Text("Copy") }
            },
            dismissButton = {
                TextButton(onClick = viewModel::clearExportedText) { Text("Close") }
            }
        )
    }
}
