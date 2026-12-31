package com.playvo.player.data.repository

import com.playvo.player.data.local.PreferencesDataStore
import com.playvo.player.data.local.dao.MediaDao
import com.playvo.player.data.local.dao.PlaybackQueueDao
import com.playvo.player.data.local.entity.PlaybackQueueEntity
import com.playvo.player.domain.model.LastPlaybackMode
import com.playvo.player.domain.model.MediaItemModel
import com.playvo.player.domain.model.RepeatMode
import com.playvo.player.domain.model.RestoredPlaybackSession
import com.playvo.player.domain.repository.PlaybackRepository
import com.playvo.player.domain.repository.PlaylistRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PlaybackRepositoryImpl @Inject constructor(
    private val playbackQueueDao: PlaybackQueueDao,
    private val mediaDao: MediaDao,
    private val preferencesDataStore: PreferencesDataStore,
    private val playlistRepository: PlaylistRepository
) : PlaybackRepository {

    private val persistenceMutex = Mutex()

    override suspend fun savePlaybackSession(
        queue: List<MediaItemModel>,
        currentMediaId: String?,
        positionMs: Long,
        shuffleEnabled: Boolean,
        repeatMode: RepeatMode,
        playbackSpeed: Float,
        lastMode: LastPlaybackMode,
        externalSubtitlesByMediaId: Map<String, Pair<String, String?>>
    ) = withContext(Dispatchers.IO) {
        persistenceMutex.withLock {
            saveQueueInternal(queue, externalSubtitlesByMediaId)
            preferencesDataStore.savePlaybackSnapshot(
                currentMediaId = currentMediaId,
                positionMs = positionMs,
                shuffleEnabled = shuffleEnabled,
                repeatMode = repeatMode,
                playbackSpeed = playbackSpeed,
                lastMode = lastMode
            )
        }
    }

    override suspend fun saveQueue(
        queue: List<MediaItemModel>,
        externalSubtitlesByMediaId: Map<String, Pair<String, String?>>
    ) = withContext(Dispatchers.IO) {
        persistenceMutex.withLock {
            saveQueueInternal(queue, externalSubtitlesByMediaId)
        }
    }

    override suspend fun updateExternalSubtitle(
        mediaId: String,
        subtitleUri: String?,
        subtitleLabel: String?
    ) = withContext(Dispatchers.IO) {
        playbackQueueDao.updateExternalSubtitle(mediaId, subtitleUri, subtitleLabel)
    }

    override suspend fun restorePlaybackSession(): RestoredPlaybackSession? =
        withContext(Dispatchers.IO) {
            val snapshot = preferencesDataStore.playbackSnapshotFlow.first()
            val queueRows = playbackQueueDao.getQueueSnapshot()
            if (queueRows.isEmpty()) return@withContext null

            val mediaById = mediaDao.getByIds(queueRows.map { it.mediaId }).associateBy { it.id }
            val restoredQueue = queueRows.mapNotNull { row -> mediaById[row.mediaId]?.toDomain() }
            if (restoredQueue.isEmpty()) return@withContext null

            val subtitles = buildMap {
                queueRows.forEach { row ->
                    if (!row.externalSubtitleUri.isNullOrBlank()) {
                        put(row.mediaId, row.externalSubtitleUri to row.externalSubtitleLabel)
                    }
                }
            }

            val currentIdx = snapshot.currentMediaId
                ?.let { id -> restoredQueue.indexOfFirst { it.id == id } }
                ?.takeIf { it >= 0 }
                ?: 0

            val currentItem = restoredQueue.getOrNull(currentIdx) ?: return@withContext null

            RestoredPlaybackSession(
                currentItem = currentItem,
                queue = restoredQueue,
                currentIndex = currentIdx,
                positionMs = snapshot.positionMs,
                shuffleEnabled = snapshot.shuffleEnabled,
                repeatMode = snapshot.repeatMode,
                playbackSpeed = snapshot.playbackSpeed,
                lastMode = snapshot.lastMode,
                externalSubtitlesByMediaId = subtitles
            )
        }

    override suspend fun clearPlaybackSession() = withContext(Dispatchers.IO) {
        persistenceMutex.withLock {
            playbackQueueDao.clearQueue()
            preferencesDataStore.savePlaybackSnapshot(
                currentMediaId = null,
                positionMs = 0L,
                shuffleEnabled = false,
                repeatMode = RepeatMode.OFF,
                playbackSpeed = 1.0f,
                lastMode = LastPlaybackMode.NONE
            )
        }
    }

    override suspend fun saveQueueAsPlaylist(name: String, queue: List<MediaItemModel>): Long =
        withContext(Dispatchers.IO) {
            val playlistId = playlistRepository.createPlaylist(name.trim())
            queue.distinctBy { it.id }.forEach { item ->
                playlistRepository.addMediaToPlaylist(playlistId, item.id)
            }
            playlistId
        }

    private suspend fun saveQueueInternal(
        queue: List<MediaItemModel>,
        externalSubtitlesByMediaId: Map<String, Pair<String, String?>>
    ) {
        val entities = queue.mapIndexed { index, item ->
            val sub = externalSubtitlesByMediaId[item.id]
            PlaybackQueueEntity(
                positionIndex = index,
                mediaId = item.id,
                externalSubtitleUri = sub?.first,
                externalSubtitleLabel = sub?.second
            )
        }
        playbackQueueDao.replaceQueue(entities)
    }
}
