package com.playvo.player.ui.screens.ai

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Quiz
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.playvo.player.domain.model.AiProviderMode
import com.playvo.player.ui.components.ErrorState
import com.playvo.player.ui.components.MediaXTopBar
import com.playvo.player.util.TranscriptParser

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiSummaryScreen(
    mediaId: String,
    onBackClick: () -> Unit,
    onOpenWatchAndLearn: (mediaId: String, seekMs: Long) -> Unit,
    onOpenFlashcards: (mediaId: String) -> Unit,
    onOpenQuiz: (mediaId: String) -> Unit,
    viewModel: AiAssistantViewModel = hiltViewModel()
) {
    val isLoading by viewModel.summaryLoading.collectAsStateWithLifecycle()
    val summary by viewModel.summaryResult.collectAsStateWithLifecycle()
    val error by viewModel.summaryError.collectAsStateWithLifecycle()
    val consentGranted by viewModel.aiCloudConsentGranted.collectAsStateWithLifecycle()

    LaunchedEffect(mediaId) {
        if (mediaId.isNotBlank()) {
            viewModel.loadSummary(mediaId)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        MediaXTopBar(
            title = "Media Summary",
            subtitle = summary?.sourceLabel ?: "AI & Local Grounded Analysis",
            showBackButton = true,
            onBackClick = onBackClick,
            actions = {
                IconButton(
                    onClick = { viewModel.loadSummary(mediaId) },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Refresh summary")
                }
            }
        )

        when {
            isLoading -> {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    CircularProgressIndicator()
                    Spacer(modifier = Modifier.height(12.dp))
                    Text("Generating grounded summary...", style = MaterialTheme.typography.bodyMedium)
                }
            }
            error != null -> {
                ErrorState(
                    title = "Summary Unavailable",
                    message = error ?: "Unable to summarize media.",
                    onRetry = { viewModel.loadSummary(mediaId, AiProviderMode.LOCAL_DETERMINISTIC) }
                )
            }
            summary != null -> {
                val res = summary!!
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            shape = RoundedCornerShape(18.dp)
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = if (res.isCloudAiGenerated) "Cloud Gemini Summary" else "On-Device Deterministic Summary",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                }
                                Text(res.headline, style = MaterialTheme.typography.titleLarge)
                                Text(res.summary, style = MaterialTheme.typography.bodyMedium)
                                if (!res.isCloudAiGenerated && consentGranted) {
                                    OutlinedButton(
                                        onClick = { viewModel.loadSummary(mediaId, AiProviderMode.GEMINI_CLOUD) }
                                    ) { Text("Upgrade with Cloud Gemini") }
                                }
                            }
                        }
                    }

                    if (res.keyPoints.isNotEmpty()) {
                        item {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                                shape = RoundedCornerShape(16.dp)
                            ) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("Key Points", style = MaterialTheme.typography.titleMedium)
                                    res.keyPoints.forEach { pt ->
                                        Text("• $pt", style = MaterialTheme.typography.bodyMedium)
                                    }
                                }
                            }
                        }
                    }

                    if (res.keywords.isNotEmpty()) {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Topics & Keywords", style = MaterialTheme.typography.titleMedium)
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    (res.topics + res.keywords).distinct().forEach { kw ->
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = MaterialTheme.colorScheme.surfaceVariant
                                        ) {
                                            Text(
                                                text = kw,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (res.chapters.isNotEmpty()) {
                        item { Text("Chapters (Tap to Jump)", style = MaterialTheme.typography.titleMedium) }
                        items(res.chapters, key = { it.index }) { ch ->
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenWatchAndLearn(mediaId, ch.startMs) },
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Rounded.PlayCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(ch.title, style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            text = "${TranscriptParser.formatTimestamp(ch.startMs)} • ${ch.preview}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2
                                        )
                                    }
                                }
                            }
                        }
                    }

                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = { onOpenFlashcards(mediaId) },
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Rounded.Style, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Flashcards")
                            }
                            OutlinedButton(
                                onClick = { onOpenQuiz(mediaId) },
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Rounded.Quiz, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Quiz")
                            }
                        }
                    }
                }
            }
        }
    }
}
