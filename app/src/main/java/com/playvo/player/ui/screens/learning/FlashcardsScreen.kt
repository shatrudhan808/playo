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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.playvo.player.ui.components.EmptyState
import com.playvo.player.ui.components.MediaXTopBar

@Composable
fun FlashcardsScreen(
    mediaId: String,
    onBackClick: () -> Unit,
    viewModel: WatchAndLearnViewModel = hiltViewModel()
) {
    val activeMedia by viewModel.activeMedia.collectAsStateWithLifecycle()
    val cards by viewModel.mediaFlashcards.collectAsStateWithLifecycle()
    val cloudConsent by viewModel.cloudConsentGranted.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val flippedState = remember { mutableStateMapOf<Long, Boolean>() }

    LaunchedEffect(mediaId) {
        viewModel.selectMedia(mediaId)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        MediaXTopBar(
            title = "Study Flashcards",
            subtitle = activeMedia?.title ?: "${cards.size} cards",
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
                onClick = { viewModel.generateFlashcards(mediaId, useCloudAi = false) },
                enabled = !isBusy,
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .testTag("flashcards_generate_local_btn")
            ) {
                Text("Generate Local")
            }
            if (cloudConsent) {
                OutlinedButton(
                    onClick = { viewModel.generateFlashcards(mediaId, useCloudAi = true) },
                    enabled = !isBusy,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("flashcards_generate_cloud_btn")
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Gemini Cards")
                }
            }
        }

        if (isBusy) {
            Box(modifier = Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }

        if (cards.isEmpty() && !isBusy) {
            EmptyState(
                title = "No Flashcards Yet",
                message = "Generate flashcards from your transcript, study notes, or media metadata and tap cards to flip.",
                icon = Icons.Rounded.Style,
                primaryActionLabel = "Generate Flashcards",
                onPrimaryAction = { viewModel.generateFlashcards(mediaId, useCloudAi = false) }
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(cards, key = { it.id }) { card ->
                    val isFlipped = flippedState[card.id] ?: false
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { flippedState[card.id] = !isFlipped }
                            .testTag("flashcard_item_${card.id}"),
                        colors = CardDefaults.cardColors(
                            containerColor = if (isFlipped) {
                                MaterialTheme.colorScheme.surfaceVariant
                            } else {
                                MaterialTheme.colorScheme.surface
                            }
                        ),
                        shape = RoundedCornerShape(18.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = if (isFlipped) "ANSWER (tap to flip)" else "PROMPT (tap to reveal)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = if (isFlipped) card.back else card.front,
                                    style = MaterialTheme.typography.titleMedium
                                )
                            }
                            IconButton(
                                onClick = { viewModel.toggleFlashcardMastered(card.id, !card.mastered) },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = if (card.mastered) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                    contentDescription = if (card.mastered) "Mastered" else "Mark mastered",
                                    tint = if (card.mastered) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
