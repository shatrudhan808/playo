package com.playvo.player.ui.screens.learning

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Quiz
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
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
fun QuizScreen(
    mediaId: String,
    onBackClick: () -> Unit,
    onJumpToTimestamp: (mediaId: String, timestampMs: Long) -> Unit,
    viewModel: WatchAndLearnViewModel = hiltViewModel()
) {
    val activeMedia by viewModel.activeMedia.collectAsStateWithLifecycle()
    val quiz by viewModel.latestQuiz.collectAsStateWithLifecycle()
    val cloudConsent by viewModel.cloudConsentGranted.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()

    val selections = remember(quiz?.id) { mutableStateMapOf<Long, Int>() }
    var submitted by remember(quiz?.id) { mutableStateOf(false) }

    LaunchedEffect(mediaId) {
        viewModel.selectMedia(mediaId)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        MediaXTopBar(
            title = "Knowledge Quiz",
            subtitle = activeMedia?.title ?: "Practice Questions",
            showBackButton = true,
            onBackClick = onBackClick
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = {
                    submitted = false
                    selections.clear()
                    viewModel.generateQuiz(mediaId, useCloudAi = false)
                },
                enabled = !isBusy,
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .testTag("quiz_generate_local_btn")
            ) { Text("Local Quiz") }

            if (cloudConsent) {
                OutlinedButton(
                    onClick = {
                        submitted = false
                        selections.clear()
                        viewModel.generateQuiz(mediaId, useCloudAi = true)
                    },
                    enabled = !isBusy,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Gemini Quiz")
                }
            }
        }

        if (isBusy) {
            Box(modifier = Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }

        val activeQuiz = quiz
        if (activeQuiz == null && !isBusy) {
            EmptyState(
                title = "No Quiz Generated Yet",
                message = "Generate multiple-choice review questions from your transcript, notes, or metadata.",
                icon = Icons.Rounded.Quiz,
                primaryActionLabel = "Generate Quiz",
                onPrimaryAction = { viewModel.generateQuiz(mediaId, useCloudAi = false) }
            )
        } else if (activeQuiz != null) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Text(activeQuiz.title, style = MaterialTheme.typography.titleLarge)
                    if (submitted) {
                        val score = activeQuiz.questions.count { q -> selections[q.id] == q.correctIndex }
                        Text(
                            text = "Score: $score / ${activeQuiz.questions.size}",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                itemsIndexed(activeQuiz.questions, key = { _, q -> q.id }) { idx, q ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Q${idx + 1}. ${q.question}", style = MaterialTheme.typography.titleSmall)
                            q.options.forEachIndexed { optIdx, opt ->
                                val chosen = selections[q.id] == optIdx
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(enabled = !submitted) { selections[q.id] = optIdx }
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    RadioButton(
                                        selected = chosen,
                                        onClick = { if (!submitted) selections[q.id] = optIdx }
                                    )
                                    Text(
                                        text = opt,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = when {
                                            submitted && optIdx == q.correctIndex -> MaterialTheme.colorScheme.primary
                                            submitted && chosen && optIdx != q.correctIndex -> MaterialTheme.colorScheme.error
                                            else -> MaterialTheme.colorScheme.onSurface
                                        }
                                    )
                                }
                            }
                            if (submitted) {
                                Text(
                                    text = q.explanation,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                q.timestampMs?.let { ts ->
                                    TextButton(onClick = { onJumpToTimestamp(mediaId, ts) }) {
                                        Text("Jump to ${TranscriptParser.formatTimestamp(ts)}")
                                    }
                                }
                            }
                        }
                    }
                }

                if (!submitted && activeQuiz.questions.isNotEmpty()) {
                    item {
                        Button(
                            onClick = {
                                submitted = true
                                val score = activeQuiz.questions.count { q -> selections[q.id] == q.correctIndex }
                                viewModel.recordQuizScore(activeQuiz.id, score)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("quiz_submit_button")
                        ) { Text("Check Answers") }
                    }
                }
            }
        }
    }
}
