package com.playvo.player.ui.screens.ai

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddComment
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Summarize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.playvo.player.R
import com.playvo.player.domain.model.AiConversationModel
import com.playvo.player.domain.model.AiProviderMode
import com.playvo.player.ui.components.EmptyState
import com.playvo.player.ui.components.MediaXTopBar

@Composable
fun AiAssistantHomeScreen(
    onBackClick: () -> Unit,
    onOpenChat: (conversationId: Long, mediaId: String?) -> Unit,
    onOpenSummary: (mediaId: String) -> Unit,
    viewModel: AiAssistantViewModel = hiltViewModel()
) {
    val conversations by viewModel.conversations.collectAsStateWithLifecycle()
    val allMedia by viewModel.allMedia.collectAsStateWithLifecycle()
    val cloudConsent by viewModel.aiCloudConsentGranted.collectAsStateWithLifecycle()
    val preferredMode by viewModel.preferredMode.collectAsStateWithLifecycle()

    var renamingTarget by remember { mutableStateOf<AiConversationModel?>(null) }
    var renameText by remember { mutableStateOf("") }
    var showMediaPickerForSummary by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        MediaXTopBar(
            title = stringResource(R.string.ai_assistant_title),
            subtitle = "Grounded Media Intelligence",
            showBackButton = true,
            onBackClick = onBackClick,
            actions = {
                if (conversations.isNotEmpty()) {
                    IconButton(
                        onClick = viewModel::clearAllConversations,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("ai_clear_all_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Clear all chats"
                        )
                    }
                }
            }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("AI Engine & Privacy", style = MaterialTheme.typography.titleMedium)
                        }
                        Text(
                            text = "Private Vault items are strictly excluded. Cloud Gemini only runs with your explicit consent.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Cloud Gemini Consent", style = MaterialTheme.typography.labelLarge)
                                Text(
                                    text = if (cloudConsent) "Enabled (Gemini 4 Hydrogen + fallback)" else "Off (Local Deterministic only)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = cloudConsent,
                                onCheckedChange = { granted ->
                                    if (granted) viewModel.grantCloudConsentAndResume()
                                    else viewModel.dismissConsentDialogUseLocal()
                                },
                                modifier = Modifier.testTag("ai_consent_switch")
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AiProviderMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = preferredMode == mode,
                                    onClick = { viewModel.setPreferredMode(mode) },
                                    label = {
                                        Text(
                                            when (mode) {
                                                AiProviderMode.AUTO -> "Auto"
                                                AiProviderMode.GEMINI_CLOUD -> "Cloud"
                                                AiProviderMode.LOCAL_DETERMINISTIC -> "Local"
                                            }
                                        )
                                    }
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = {
                                    viewModel.startNewConversation(null) { id ->
                                        onOpenChat(id, null)
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("ai_new_chat_button")
                            ) {
                                Icon(Icons.Rounded.AddComment, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("New Chat")
                            }
                            OutlinedButton(
                                onClick = { showMediaPickerForSummary = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("ai_summarize_media_button")
                            ) {
                                Icon(Icons.Rounded.Summarize, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Summarize")
                            }
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Conversations (${conversations.size})",
                        style = MaterialTheme.typography.titleMedium
                    )
                }
            }

            if (conversations.isEmpty()) {
                item {
                    EmptyState(
                        title = "No AI chats yet",
                        message = "Start a conversation to ask about timestamps, summarize videos, or organize study notes.",
                        icon = Icons.Rounded.Forum,
                        primaryActionLabel = "Start First Chat",
                        onPrimaryAction = {
                            viewModel.startNewConversation(null) { id ->
                                onOpenChat(id, null)
                            }
                        }
                    )
                }
            } else {
                items(conversations, key = { it.id }) { conv ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenChat(conv.id, conv.linkedMediaId) }
                            .testTag("ai_conversation_${conv.id}"),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.Forum, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = conv.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = conv.linkedMediaTitle ?: "General Library Context",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = {
                                    renamingTarget = conv
                                    renameText = conv.title
                                },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Rounded.Edit, contentDescription = "Rename chat")
                            }
                            IconButton(
                                onClick = { viewModel.deleteConversation(conv.id) },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete chat")
                            }
                        }
                    }
                }
            }
        }
    }

    if (renamingTarget != null) {
        AlertDialog(
            onDismissRequest = { renamingTarget = null },
            title = { Text("Rename Conversation") },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    label = { Text("Title") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        renamingTarget?.let { viewModel.renameConversation(it.id, renameText) }
                        renamingTarget = null
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { renamingTarget = null }) { Text("Cancel") }
            }
        )
    }

    if (showMediaPickerForSummary) {
        AlertDialog(
            onDismissRequest = { showMediaPickerForSummary = false },
            title = { Text("Select Media to Summarize") },
            text = {
                if (allMedia.isEmpty()) {
                    Text("Index media first in Library before generating summaries.")
                } else {
                    LazyColumn(modifier = Modifier.height(280.dp)) {
                        items(allMedia.take(25), key = { it.id }) { item ->
                            TextButton(
                                onClick = {
                                    showMediaPickerForSummary = false
                                    onOpenSummary(item.id)
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "${item.title} (${item.type.name})",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showMediaPickerForSummary = false }) { Text("Close") }
            }
        )
    }
}
