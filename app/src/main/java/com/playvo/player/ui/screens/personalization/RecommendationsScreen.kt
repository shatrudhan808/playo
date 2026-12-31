package com.playvo.player.ui.screens.personalization

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.playvo.player.domain.model.MediaItemModel
import com.playvo.player.ui.components.EmptyState
import com.playvo.player.ui.components.MediaXTopBar

@Composable
fun RecommendationsScreen(
    onBackClick: () -> Unit,
    onPlayMedia: (MediaItemModel, List<MediaItemModel>) -> Unit,
    viewModel: PersonalizationViewModel = hiltViewModel()
) {
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val recs by viewModel.recommendations.collectAsStateWithLifecycle()
    val allItems = recs.map { it.mediaItem }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        MediaXTopBar(
            title = "Recommended For You",
            subtitle = "Transparent on-device ranking",
            showBackButton = true,
            onBackClick = onBackClick
        )

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Activity Ranking", style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = if (prefs.activityRecommendationsEnabled) "Enabled locally (Private Vault excluded)" else "Paused by your privacy setting",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = prefs.activityRecommendationsEnabled,
                    onCheckedChange = viewModel::setActivityRecommendationsEnabled
                )
            }
        }

        if (recs.isEmpty()) {
            EmptyState(
                title = if (prefs.activityRecommendationsEnabled) "No Recommendations Yet" else "Recommendations Paused",
                message = if (prefs.activityRecommendationsEnabled) {
                    "Play or bookmark videos and music to build personalized local suggestions."
                } else {
                    "Turn Activity Ranking back on above whenever you want explainable recommendations."
                },
                icon = Icons.Rounded.AutoAwesome
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(recs, key = { it.mediaItem.id }) { rec ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onPlayMedia(rec.mediaItem, allItems) },
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = rec.mediaItem.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Why: ${rec.explanation}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Icon(Icons.Rounded.PlayArrow, contentDescription = "Play recommendation")
                        }
                    }
                }
            }
        }
    }
}
