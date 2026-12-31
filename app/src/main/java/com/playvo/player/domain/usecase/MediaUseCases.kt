package com.playvo.player.domain.usecase

import com.playvo.player.domain.model.HomeFeedModel
import com.playvo.player.domain.model.MediaItemModel
import com.playvo.player.domain.model.MediaType
import com.playvo.player.domain.model.VideoAppGroupModel
import com.playvo.player.domain.repository.MediaLibraryRepository
import com.playvo.player.domain.repository.PlaybackHistoryRepository
import com.playvo.player.domain.repository.PlaylistRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onStart
import javax.inject.Inject

class ScanMediaLibraryUseCase @Inject constructor(
    private val repository: MediaLibraryRepository
) {
    suspend operator fun invoke(): Result<Int> = repository.scanLibrary()
}

class SearchMediaUseCase @Inject constructor(
    private val repository: MediaLibraryRepository
) {
    operator fun invoke(query: String): Flow<List<MediaItemModel>> = repository.searchMedia(query)
}

class ToggleFavoriteUseCase @Inject constructor(
    private val repository: MediaLibraryRepository
) {
    suspend operator fun invoke(mediaId: String) = repository.toggleFavorite(mediaId)
}

object VideoAppClassifier {

    private data class AppRule(
        val id: String,
        val displayName: String,
        val priority: Int,
        val keywords: List<String>
    )

    private val appRules = listOf(
        AppRule("whatsapp", "WhatsApp Video", 1, listOf("whatsapp")),
        AppRule("instagram", "Instagram Video", 2, listOf("instagram")),
        AppRule("telegram", "Telegram Video", 3, listOf("telegram")),
        AppRule("facebook", "Facebook Video", 4, listOf("facebook", "fb_video")),
        AppRule("snapchat", "Snapchat Video", 5, listOf("snapchat")),
        AppRule("tiktok", "TikTok Video", 6, listOf("tiktok", "musical.ly")),
        AppRule("youtube", "YouTube Video", 7, listOf("youtube")),
        AppRule("messenger", "Messenger Video", 8, listOf("messenger")),
        AppRule("twitter", "X (Twitter) Video", 9, listOf("twitter")),
        AppRule("camera", "Camera Videos", 10, listOf("dcim/camera", "camera")),
        AppRule(
            "screen_recordings",
            "Screen Recordings",
            11,
            listOf("screenrecorder", "screen recorder", "screen recordings", "screenrecord", "screen_record")
        ),
        AppRule("downloads", "Downloaded Videos", 12, listOf("download", "downloads"))
    )

    fun classify(item: MediaItemModel): Pair<String, String> {
        val haystack = "${item.folderPath} ${item.folderName} ${item.uriString}".lowercase()
        for (rule in appRules) {
            if (rule.keywords.any { keyword -> haystack.contains(keyword) }) {
                return rule.id to rule.displayName
            }
        }
        val cleanFolder = item.folderName.trim().ifBlank { "Device Videos" }
        val fallbackId = cleanFolder
            .lowercase()
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .ifBlank { "device_videos" }
        return fallbackId to cleanFolder
    }

    fun groupVideos(videos: List<MediaItemModel>): List<VideoAppGroupModel> {
        if (videos.isEmpty()) return emptyList()
        val priorityById = appRules.associate { it.id to it.priority }
        return videos
            .groupBy { classify(it) }
            .map { (keyPair, groupedVideos) ->
                VideoAppGroupModel(
                    id = keyPair.first,
                    appName = keyPair.second,
                    videos = groupedVideos.sortedByDescending { it.dateAddedSec }
                )
            }
            .sortedWith(
                compareBy<VideoAppGroupModel> { priorityById[it.id] ?: Int.MAX_VALUE }
                    .thenByDescending { it.videos.size }
                    .thenBy { it.appName.lowercase() }
            )
    }
}

class GetHomeFeedUseCase @Inject constructor(
    private val mediaLibraryRepository: MediaLibraryRepository,
    private val playlistRepository: PlaylistRepository,
    private val historyRepository: PlaybackHistoryRepository
) {
    operator fun invoke(): Flow<HomeFeedModel> = combine(
        mediaLibraryRepository.observeAllMedia(),
        playlistRepository.observePlaylists(),
        historyRepository.observeHistory(),
        mediaLibraryRepository.observeRecycleBin().onStart { emit(emptyList()) }
    ) { allMedia, playlists, history, recycleBinItems ->
        val videos = allMedia.filter { it.type == MediaType.VIDEO }
        val audio = allMedia.filter { it.type == MediaType.AUDIO }
        val continueWatching = videos
            .filter { it.lastPositionMs > 2_000L && it.resumeProgressFraction < 0.96f }
            .take(8)
        val recentlyAdded = videos.sortedByDescending { it.dateAddedSec }.take(10)
        val videoAppGroups = VideoAppClassifier.groupVideos(videos)
        val favoriteItems = allMedia.filter { it.isFavorite }

        HomeFeedModel(
            continueWatching = continueWatching,
            recentlyAdded = recentlyAdded,
            recentAudio = emptyList(),
            videoAppGroups = videoAppGroups,
            favorites = favoriteItems.take(10),
            playlists = playlists.take(10),
            favoriteCount = favoriteItems.size,
            playlistCount = playlists.size,
            historyCount = history.size,
            recycleBinCount = recycleBinItems.size,
            totalAudioCount = audio.size,
            totalVideoCount = videos.size
        )
    }
}

class RecordPlaybackHistoryUseCase @Inject constructor(
    private val historyRepository: PlaybackHistoryRepository
) {
    suspend operator fun invoke(mediaId: String, positionMs: Long) =
        historyRepository.recordPlayback(mediaId, positionMs)
}

class SaveResumePositionUseCase @Inject constructor(
    private val mediaLibraryRepository: MediaLibraryRepository
) {
    suspend operator fun invoke(mediaId: String, positionMs: Long) =
        mediaLibraryRepository.saveResumePosition(mediaId, positionMs)
}
