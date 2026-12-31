package com.playvo.player.player

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.concurrent.futures.await
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.playvo.player.domain.model.AbRepeatState
import com.playvo.player.domain.model.AudioEffectsState
import com.playvo.player.domain.model.EqualizerPresetModel
import com.playvo.player.domain.model.LastPlaybackMode
import com.playvo.player.domain.model.MediaItemModel
import com.playvo.player.domain.model.MediaPlaybackSettingsModel
import com.playvo.player.domain.model.MediaType
import com.playvo.player.domain.model.PlaybackProfileModel
import com.playvo.player.domain.model.PlaybackState
import com.playvo.player.domain.model.RepeatMode
import com.playvo.player.domain.model.SleepTimerState
import com.playvo.player.domain.model.SubtitleStyleConfig
import com.playvo.player.domain.model.UserPreferences
import com.playvo.player.domain.model.VideoAspectRatio
import com.playvo.player.domain.repository.BookmarkRepository
import com.playvo.player.domain.repository.ContinuityRepository
import com.playvo.player.domain.repository.MediaLibraryRepository
import com.playvo.player.domain.repository.MediaPlaybackSettingsRepository
import com.playvo.player.domain.repository.MusicStatsRepository
import com.playvo.player.domain.repository.PlaybackHistoryRepository
import com.playvo.player.domain.repository.PlaybackRepository
import com.playvo.player.domain.repository.PreferencesRepository
import com.playvo.player.core.ops.AppTelemetry
import com.playvo.player.widget.PlayvoWidgetProvider
import dagger.Lazy
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class Media3PlayerController @Inject constructor(
    @ApplicationContext private val context: Context,
    private val mediaLibraryRepository: MediaLibraryRepository,
    private val historyRepository: PlaybackHistoryRepository,
    private val preferencesRepository: PreferencesRepository,
    private val playbackRepository: PlaybackRepository,
    private val mediaPlaybackSettingsRepository: MediaPlaybackSettingsRepository,
    private val musicStatsRepository: MusicStatsRepository,
    private val continuityRepository: Lazy<ContinuityRepository>,
    private val telemetry: AppTelemetry = AppTelemetry()
) : PlayerController {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _playbackState = MutableStateFlow(PlaybackState())
    override val playbackState: StateFlow<PlaybackState> = _playbackState.asStateFlow()

    private val _player = MutableStateFlow<Player?>(null)
    override val player: StateFlow<Player?> = _player.asStateFlow()

    private var controller: MediaController? = null
    private var progressTickerJob: Job? = null
    private var sleepCountdownJob: Job? = null
    private var queueItems: List<MediaItemModel> = emptyList()
    private val externalSubtitles = mutableMapOf<String, Pair<String, String?>>()
    private val manuallyClearedSubtitles = mutableSetOf<String>()
    private val queueSaveMutex = Mutex()
    private var latestPreferences: UserPreferences = UserPreferences()
    private var sessionRestoreAttempted = false
    private var hasConnectedSession = false
    private var preBoostSpeed: Float? = null
    private var lastSeekTargetMs: Long = -1L
    private var lastSeekDispatchElapsedMs: Long = 0L

    init {
        scope.launch {
            preferencesRepository.preferences.collect { prefs ->
                latestPreferences = prefs
                _playbackState.update { state ->
                    state.copy(
                        seekIntervalSec = prefs.seekIntervalSec,
                        aspectRatio = if (state.currentItem == null) prefs.defaultAspectRatio else state.aspectRatio,
                        subtitleStyle = SubtitleStyleConfig(
                            fontSizeSp = prefs.subtitleFontSizeSp,
                            edgeStyle = prefs.subtitleEdgeStyle,
                            backgroundOpacity = prefs.subtitleBackgroundOpacity,
                            delayMs = prefs.subtitleDelayMs,
                            textColor = prefs.subtitleTextColor,
                            bottomPaddingPercent = prefs.subtitleBottomPaddingPercent
                        ),
                        crossfadeDurationSec = prefs.crossfadeDurationSec,
                        gaplessEnabled = prefs.gaplessPlaybackEnabled
                    )
                }
            }
        }
    }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            syncFromController()
            if (isPlaying) {
                startProgressTicker()
                refreshDecoderInfo()
                refreshAudioEffects()
            } else {
                stopProgressTicker()
                persistSessionAndPosition()
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            syncFromController()
            if (playbackState == Player.STATE_READY) {
                refreshDecoderInfo()
                refreshAudioEffects()
            } else if (playbackState == Player.STATE_ENDED) {
                persistSessionAndPosition(completed = true)
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            preBoostSpeed = null
            lastSeekTargetMs = -1L
            _playbackState.update { it.copy(abRepeat = AbRepeatState()) }
            syncFromController()
            refreshDecoderInfo()
            val active = _playbackState.value.currentItem
            if (active != null) {
                scope.launch {
                    historyRepository.recordPlayback(active.id, controller?.currentPosition ?: 0L)
                }
                persistSessionAndPosition()
            }
        }

        override fun onTracksChanged(tracks: Tracks) {
            syncFromController()
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            syncFromController()
            persistSessionAndPosition()
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            syncFromController()
            persistSessionAndPosition()
        }

        override fun onPlaybackSuppressionReasonChanged(playbackSuppressionReason: Int) {
            syncFromController()
        }

        override fun onPlayerError(error: PlaybackException) {
            stopProgressTicker()
            val codeName = error.errorCodeName
            val detail = error.localizedMessage ?: "Unable to decode or open media"
            val currentItem = _playbackState.value.currentItem
            telemetry.recordPlaybackError(
                errorCodeName = codeName,
                mimeType = currentItem?.mimeType,
                isNetworkStream = currentItem?.uriString?.startsWith("http") == true ||
                    currentItem?.uriString?.startsWith("rtsp") == true ||
                    currentItem?.uriString?.startsWith("smb") == true
            )
            _playbackState.update {
                it.copy(
                    isPlaying = false,
                    isBuffering = false,
                    errorMessage = "$codeName: $detail"
                )
            }
            persistSessionAndPosition()
        }
    }

    private val controllerListener = object : MediaController.Listener {
        override fun onCustomCommand(
            controller: MediaController,
            command: SessionCommand,
            args: Bundle
        ): ListenableFuture<SessionResult> {
            if (command.customAction == MediaSessionCommands.ACTION_SESSION_DISMISSED) {
                scope.launch { handleExternalSessionDismissed() }
                return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
            }
            return super.onCustomCommand(controller, command, args)
        }

        override fun onDisconnected(disconnectedController: MediaController) {
            if (controller === disconnectedController) {
                disconnectedController.removeListener(playerListener)
                controller = null
                _player.value = null
                stopProgressTicker()
            }
        }
    }

    private fun connectedController(): MediaController? {
        val current = controller ?: return null
        if (!current.isConnected) {
            current.removeListener(playerListener)
            runCatching { current.release() }
            controller = null
            _player.value = null
            stopProgressTicker()
            return null
        }
        return current
    }

    private suspend fun ensureController(): MediaController {
        connectedController()?.let { return it }
        val sessionToken = SessionToken(
            context,
            ComponentName(context, MediaXPlaybackService::class.java)
        )
        val built = MediaController.Builder(context, sessionToken)
            .setListener(controllerListener)
            .buildAsync()
            .await()
        built.addListener(playerListener)
        controller = built
        hasConnectedSession = true
        _player.value = built
        refreshEffectsFromController(built)
        Media3CommandBridge.getSleepTimer(built)?.let { applySleepTimerSnapshot(it) }
        return built
    }

    private suspend fun resolveContextualQueue(item: MediaItemModel): List<MediaItemModel> {
        if (item.uriString.startsWith("smb://") || item.uriString.startsWith("http")) {
            return listOf(item)
        }
        val libraryList = runCatching {
            when (item.type) {
                MediaType.VIDEO -> mediaLibraryRepository.observeVideos(
                    latestPreferences.sortOption,
                    latestPreferences.sortDirection
                ).firstOrNull()
                MediaType.AUDIO -> mediaLibraryRepository.observeAudio(
                    latestPreferences.sortOption,
                    latestPreferences.sortDirection
                ).firstOrNull()
            }
        }.getOrNull().orEmpty()

        if (libraryList.isEmpty()) return listOf(item)
        return if (libraryList.any { it.id == item.id }) {
            libraryList
        } else {
            listOf(item) + libraryList
        }
    }

    override fun playMedia(item: MediaItemModel, queue: List<MediaItemModel>) {
        scope.launch {
            val activeController = runCatching { ensureController() }.getOrElse { err ->
                _playbackState.update {
                    it.copy(errorMessage = err.localizedMessage ?: "Unable to connect player")
                }
                return@launch
            }
            val prefs = preferencesRepository.preferences.first()
            latestPreferences = prefs
            preBoostSpeed = null
            lastSeekTargetMs = -1L

            val perMediaSettings = runCatching { mediaPlaybackSettingsRepository.getSettings(item.id) }.getOrNull()
            val startSpeed = perMediaSettings?.playbackSpeed ?: prefs.defaultPlaybackSpeed
            val startAspect = perMediaSettings?.aspectRatio ?: prefs.defaultAspectRatio

            val rawQueue = if (queue.size > 1) queue else resolveContextualQueue(item)
            val rawTargetIndex = rawQueue.indexOfFirst { it.id == item.id }.coerceAtLeast(0)
            val maxIpcQueue = 250
            val (effectiveQueue, targetIndex) = if (rawQueue.size > maxIpcQueue) {
                val half = maxIpcQueue / 2
                val start = (rawTargetIndex - half).coerceIn(0, rawQueue.size - maxIpcQueue)
                val end = (start + maxIpcQueue).coerceAtMost(rawQueue.size)
                rawQueue.subList(start, end).toList() to (rawTargetIndex - start)
            } else {
                rawQueue to rawTargetIndex
            }
            queueItems = effectiveQueue

            if (item.type == MediaType.VIDEO &&
                externalSubtitles[item.id] == null &&
                item.id !in manuallyClearedSubtitles
            ) {
                runCatching { SubtitleAutoMatcher.findMatchingSubtitle(context, item) }
                    .getOrNull()
                    ?.let { (subUri, subLabel) ->
                        externalSubtitles[item.id] = subUri.toString() to subLabel
                    }
            }

            val media3Items = effectiveQueue.map { qItem ->
                val sub = externalSubtitles[qItem.id]
                MediaItemConverter.toMedia3Item(qItem, sub?.first, sub?.second)
            }

            val startPosMs = if (
                item.type == MediaType.VIDEO &&
                prefs.resumeVideoPosition &&
                item.lastPositionMs in 2_000L until (item.durationMs - 5_000L).coerceAtLeast(2_000L)
            ) {
                item.lastPositionMs
            } else {
                0L
            }

            activeController.setMediaItems(media3Items, targetIndex, startPosMs)
            activeController.setPlaybackSpeed(startSpeed)
            activeController.prepare()
            activeController.play()

            val subForItem = externalSubtitles[item.id]
            _playbackState.update {
                it.copy(
                    currentItem = item,
                    queue = effectiveQueue,
                    currentIndex = targetIndex,
                    isPlaying = true,
                    positionMs = startPosMs,
                    durationMs = item.durationMs,
                    playbackSpeed = startSpeed,
                    aspectRatio = startAspect,
                    externalSubtitleUri = subForItem?.first,
                    externalSubtitleLabel = subForItem?.second,
                    abRepeat = AbRepeatState(),
                    errorMessage = null
                )
            }

            historyRepository.recordPlayback(item.id, startPosMs)
            persistSessionAndPosition()
        }
    }

    override fun playNext(item: MediaItemModel) {
        scope.launch {
            val activeController = connectedController()
            val hasRestoredQueue = activeController == null &&
                _playbackState.value.currentItem != null &&
                queueItems.isNotEmpty()
            if (hasRestoredQueue) {
                val restoredCurIdx = _playbackState.value.currentIndex.coerceIn(0, queueItems.lastIndex)
                val insertIndex = (restoredCurIdx + 1).coerceAtMost(queueItems.size)
                val updated = queueItems.toMutableList()
                val existingIdx = updated.indexOfFirst { it.id == item.id }
                val finalInsertIdx = if (existingIdx >= 0 && existingIdx != restoredCurIdx) {
                    updated.removeAt(existingIdx)
                    val adjusted = if (existingIdx < insertIndex) insertIndex - 1 else insertIndex
                    adjusted.coerceIn(0, updated.size)
                } else {
                    insertIndex
                }
                updated.add(finalInsertIdx, item)
                queueItems = updated
                val newCurIdx = updated.indexOfFirst { it.id == _playbackState.value.currentItem?.id }
                    .takeIf { it >= 0 } ?: restoredCurIdx
                _playbackState.update { it.copy(queue = updated, currentIndex = newCurIdx) }
                persistLatestQueue()
                return@launch
            }
            if (activeController == null || queueItems.isEmpty() || activeController.mediaItemCount == 0) {
                playMedia(item, resolveContextualQueue(item))
                return@launch
            }
            val currentIdx = activeController.currentMediaItemIndex.coerceIn(0, queueItems.lastIndex)
            val existingIdx = queueItems.indexOfFirst { it.id == item.id }
            val sub = externalSubtitles[item.id]
            val media3Item = MediaItemConverter.toMedia3Item(item, sub?.first, sub?.second)

            if (existingIdx >= 0 && existingIdx != currentIdx && existingIdx < activeController.mediaItemCount) {
                val targetIdx = if (existingIdx < currentIdx) currentIdx else (currentIdx + 1).coerceAtMost(queueItems.lastIndex)
                if (existingIdx != targetIdx) {
                    queueItems = queueItems.toMutableList().apply { add(targetIdx, removeAt(existingIdx)) }
                    activeController.moveMediaItem(existingIdx, targetIdx)
                }
            } else {
                val insertIndex = (currentIdx + 1).coerceAtMost(queueItems.size)
                queueItems = queueItems.toMutableList().apply { add(insertIndex, item) }
                activeController.addMediaItem(insertIndex, media3Item)
            }
            syncFromController()
            persistLatestQueue()
        }
    }

    override fun addToQueue(item: MediaItemModel) {
        scope.launch {
            val activeController = connectedController()
            val hasRestoredQueue = activeController == null &&
                _playbackState.value.currentItem != null &&
                queueItems.isNotEmpty()
            if (hasRestoredQueue) {
                queueItems = queueItems + item
                _playbackState.update { it.copy(queue = queueItems) }
                persistLatestQueue()
                return@launch
            }
            if (activeController == null || queueItems.isEmpty() || activeController.mediaItemCount == 0) {
                playMedia(item, resolveContextualQueue(item))
                return@launch
            }
            queueItems = queueItems + item
            val sub = externalSubtitles[item.id]
            activeController.addMediaItem(
                MediaItemConverter.toMedia3Item(item, sub?.first, sub?.second)
            )
            syncFromController()
            persistLatestQueue()
        }
    }

    override fun removeFromQueue(index: Int) {
        if (index !in queueItems.indices) return
        if (queueItems.size == 1) {
            clearQueue()
            return
        }
        val activeController = controller
        val prevIdx = _playbackState.value.currentIndex.coerceIn(0, queueItems.lastIndex)
        val updated = queueItems.toMutableList().apply { removeAt(index) }
        queueItems = updated
        if (activeController != null && index < activeController.mediaItemCount) {
            activeController.removeMediaItem(index)
            val adjustedIdx = when {
                index < prevIdx -> (prevIdx - 1).coerceAtLeast(0)
                index == prevIdx -> index.coerceAtMost(updated.lastIndex)
                else -> prevIdx
            }
            val newCurrent = updated.getOrNull(adjustedIdx)
            _playbackState.update {
                it.copy(
                    queue = updated,
                    currentIndex = adjustedIdx,
                    currentItem = newCurrent,
                    durationMs = newCurrent?.durationMs ?: 0L
                )
            }
            syncFromController()
        } else {
            val newIndex = when {
                index < prevIdx -> (prevIdx - 1).coerceAtLeast(0)
                index == prevIdx -> index.coerceAtMost(updated.lastIndex)
                else -> prevIdx
            }
            val newCurrent = updated.getOrNull(newIndex)
            _playbackState.update {
                it.copy(
                    queue = updated,
                    currentIndex = newIndex,
                    currentItem = newCurrent,
                    durationMs = newCurrent?.durationMs ?: 0L
                )
            }
        }
        scheduleQueueSave()
    }

    override fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        if (fromIndex !in queueItems.indices || toIndex !in queueItems.indices || fromIndex == toIndex) return
        val updated = queueItems.toMutableList().apply { add(toIndex, removeAt(fromIndex)) }
        queueItems = updated
        val activeController = controller
        if (activeController != null &&
            fromIndex < activeController.mediaItemCount &&
            toIndex < activeController.mediaItemCount
        ) {
            activeController.moveMediaItem(fromIndex, toIndex)
        } else {
            val currentId = _playbackState.value.currentItem?.id
            val newCurrentIdx = updated.indexOfFirst { it.id == currentId }.coerceAtLeast(0)
            _playbackState.update { it.copy(queue = updated, currentIndex = newCurrentIdx) }
        }
        syncFromController()
        scheduleQueueSave()
    }

    override fun playQueueItemAt(index: Int) {
        val target = queueItems.getOrNull(index) ?: return
        val activeController = controller
        if (activeController == null || activeController.mediaItemCount != queueItems.size) {
            playMedia(target, queueItems)
            return
        }
        lastSeekTargetMs = -1L
        activeController.seekTo(index, 0L)
        if (!activeController.isPlaying) {
            activeController.play()
        }
        syncFromController()
    }

    override fun clearQueue() {
        stopPlayback()
    }

    override fun togglePlayPause() {
        val activeController = connectedController()
        if (activeController == null ||
            (activeController.mediaItemCount == 0 && _playbackState.value.currentItem != null)
        ) {
            val restored = _playbackState.value.currentItem ?: return
            resumeRestoredState(restored, toggleActiveSession = true)
            return
        }
        if (activeController.isPlaying) activeController.pause() else activeController.play()
    }

    override fun pause() {
        val activeController = connectedController()
        if (activeController != null) {
            activeController.pause()
        } else {
            _playbackState.update { it.copy(isPlaying = false) }
        }
    }

    override fun play() {
        val activeController = connectedController()
        if (activeController == null || activeController.mediaItemCount == 0) {
            _playbackState.value.currentItem?.let { resumeRestoredState(it, toggleActiveSession = false) }
            return
        }
        if (activeController.playbackState == Player.STATE_IDLE ||
            activeController.playbackState == Player.STATE_ENDED
        ) {
            activeController.prepare()
        }
        activeController.play()
    }

    private fun resumeRestoredState(item: MediaItemModel, toggleActiveSession: Boolean = false) {
        scope.launch {
            val activeController = runCatching { ensureController() }.getOrElse { return@launch }
            if (activeController.mediaItemCount > 0) {
                if (queueItems.isEmpty()) {
                    queueItems = _playbackState.value.queue.ifEmpty { listOf(item) }
                }
                if (toggleActiveSession && activeController.isPlaying) {
                    activeController.pause()
                } else {
                    if (activeController.playbackState == Player.STATE_IDLE ||
                        activeController.playbackState == Player.STATE_ENDED
                    ) {
                        activeController.prepare()
                    }
                    activeController.play()
                }
                syncFromController()
                return@launch
            }
            val state = _playbackState.value
            val effectiveQueue = state.queue.ifEmpty { listOf(item) }
            queueItems = effectiveQueue
            val idx = effectiveQueue.indexOfFirst { it.id == item.id }.coerceAtLeast(0)
            val media3Items = effectiveQueue.map { qItem ->
                val sub = externalSubtitles[qItem.id]
                MediaItemConverter.toMedia3Item(qItem, sub?.first, sub?.second)
            }
            activeController.setMediaItems(media3Items, idx, state.positionMs)
            activeController.shuffleModeEnabled = state.shuffleEnabled
            activeController.repeatMode = when (state.repeatMode) {
                RepeatMode.ONE -> Player.REPEAT_MODE_ONE
                RepeatMode.ALL -> Player.REPEAT_MODE_ALL
                RepeatMode.OFF -> Player.REPEAT_MODE_OFF
            }
            activeController.setPlaybackSpeed(state.playbackSpeed)
            activeController.prepare()
            activeController.play()
        }
    }

    override fun seekTo(positionMs: Long) {
        val activeController = connectedController()
        if (activeController == null) {
            val maxDur = _playbackState.value.durationMs.takeIf { it > 0L } ?: Long.MAX_VALUE
            val clamped = positionMs.coerceIn(0L, maxDur)
            lastSeekTargetMs = clamped
            lastSeekDispatchElapsedMs = SystemClock.elapsedRealtime()
            _playbackState.update { it.copy(positionMs = clamped) }
            persistSessionAndPosition()
            return
        }
        val maxDur = activeController.duration.takeIf { it > 0L }
            ?: _playbackState.value.durationMs.takeIf { it > 0L }
            ?: Long.MAX_VALUE
        val clamped = positionMs.coerceIn(0L, maxDur)
        lastSeekTargetMs = clamped
        lastSeekDispatchElapsedMs = SystemClock.elapsedRealtime()
        activeController.seekTo(clamped)
        _playbackState.update { it.copy(positionMs = clamped) }
    }

    override fun seekRelative(deltaMs: Long) {
        val activeController = connectedController()
        val now = SystemClock.elapsedRealtime()
        val basePos = if (lastSeekTargetMs >= 0L && now - lastSeekDispatchElapsedMs < 1_050L) {
            lastSeekTargetMs
        } else {
            activeController?.currentPosition ?: _playbackState.value.positionMs
        }
        seekTo((basePos + deltaMs).coerceAtLeast(0L))
    }

    override fun seekByInterval(forward: Boolean) {
        val stepMs = latestPreferences.seekIntervalSec.toLong() * 1_000L
        seekRelative(if (forward) stepMs else -stepMs)
    }

    override fun skipNext() {
        val activeController = connectedController()
        val cur = _playbackState.value.currentItem
        if (activeController == null || activeController.mediaItemCount == 0) {
            val item = cur ?: return
            scope.launch {
                val effectiveQueue = if (queueItems.size > 1) queueItems else resolveContextualQueue(item)
                if (effectiveQueue.size <= 1) return@launch
                val curIdx = effectiveQueue.indexOfFirst { it.id == item.id }
                    .takeIf { it >= 0 }
                    ?: _playbackState.value.currentIndex.coerceIn(0, effectiveQueue.lastIndex)
                val nextIdx = (curIdx + 1) % effectiveQueue.size
                playMedia(effectiveQueue[nextIdx].copy(lastPositionMs = 0L), effectiveQueue)
            }
            return
        }
        val dur = _playbackState.value.durationMs
        if (cur != null && dur > 10_000L && activeController.currentPosition < dur / 2L) {
            scope.launch { musicStatsRepository.recordSkip(cur.id) }
        }
        when {
            activeController.hasNextMediaItem() -> {
                activeController.seekToNextMediaItem()
                if (activeController.playbackState == Player.STATE_IDLE ||
                    activeController.playbackState == Player.STATE_ENDED
                ) {
                    activeController.prepare()
                }
                if (!activeController.isPlaying) activeController.play()
                syncFromController()
            }
            activeController.mediaItemCount > 1 -> {
                activeController.seekTo(0, 0L)
                if (activeController.playbackState == Player.STATE_IDLE ||
                    activeController.playbackState == Player.STATE_ENDED
                ) {
                    activeController.prepare()
                }
                if (!activeController.isPlaying) activeController.play()
                syncFromController()
            }
            cur != null -> {
                scope.launch {
                    val expanded = resolveContextualQueue(cur)
                    if (expanded.size > 1) {
                        val curIdx = expanded.indexOfFirst { it.id == cur.id }.coerceAtLeast(0)
                        val nextIdx = (curIdx + 1) % expanded.size
                        playMedia(expanded[nextIdx].copy(lastPositionMs = 0L), expanded)
                    }
                }
            }
        }
    }

    override fun skipPrevious() {
        val activeController = connectedController()
        val cur = _playbackState.value.currentItem
        if (activeController == null || activeController.mediaItemCount == 0) {
            val item = cur ?: return
            if (item.type != MediaType.VIDEO && _playbackState.value.positionMs > 4_000L) {
                _playbackState.update { it.copy(positionMs = 0L) }
                return
            }
            scope.launch {
                val effectiveQueue = if (queueItems.size > 1) queueItems else resolveContextualQueue(item)
                if (effectiveQueue.size <= 1) return@launch
                val curIdx = effectiveQueue.indexOfFirst { it.id == item.id }
                    .takeIf { it >= 0 }
                    ?: _playbackState.value.currentIndex.coerceIn(0, effectiveQueue.lastIndex)
                val prevIdx = if (curIdx > 0) curIdx - 1 else effectiveQueue.lastIndex
                playMedia(effectiveQueue[prevIdx].copy(lastPositionMs = 0L), effectiveQueue)
            }
            return
        }
        when {
            cur?.type != MediaType.VIDEO && activeController.currentPosition > 4_000L -> {
                activeController.seekTo(0L)
                if (!activeController.isPlaying) activeController.play()
                syncFromController()
            }
            activeController.hasPreviousMediaItem() -> {
                activeController.seekToPreviousMediaItem()
                if (activeController.playbackState == Player.STATE_IDLE ||
                    activeController.playbackState == Player.STATE_ENDED
                ) {
                    activeController.prepare()
                }
                if (!activeController.isPlaying) activeController.play()
                syncFromController()
            }
            activeController.mediaItemCount > 1 -> {
                activeController.seekTo(activeController.mediaItemCount - 1, 0L)
                if (activeController.playbackState == Player.STATE_IDLE ||
                    activeController.playbackState == Player.STATE_ENDED
                ) {
                    activeController.prepare()
                }
                if (!activeController.isPlaying) activeController.play()
                syncFromController()
            }
            cur != null -> {
                scope.launch {
                    val expanded = resolveContextualQueue(cur)
                    if (expanded.size > 1) {
                        val curIdx = expanded.indexOfFirst { it.id == cur.id }.coerceAtLeast(0)
                        val prevIdx = if (curIdx > 0) curIdx - 1 else expanded.lastIndex
                        playMedia(expanded[prevIdx].copy(lastPositionMs = 0L), expanded)
                    } else {
                        activeController.seekTo(0L)
                    }
                }
            }
        }
    }

    override fun toggleShuffle() {
        val activeController = controller
        if (activeController == null) {
            _playbackState.update { it.copy(shuffleEnabled = !it.shuffleEnabled) }
            return
        }
        activeController.shuffleModeEnabled = !activeController.shuffleModeEnabled
        syncFromController()
    }

    override fun cycleRepeatMode() {
        val activeController = controller
        if (activeController == null) {
            val next = when (_playbackState.value.repeatMode) {
                RepeatMode.OFF -> RepeatMode.ALL
                RepeatMode.ALL -> RepeatMode.ONE
                RepeatMode.ONE -> RepeatMode.OFF
            }
            _playbackState.update { it.copy(repeatMode = next) }
            return
        }
        activeController.repeatMode = when (activeController.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
        syncFromController()
    }

    override fun setPlaybackSpeed(speed: Float) {
        preBoostSpeed = null
        val clamped = speed.coerceIn(0.25f, 3.0f)
        controller?.setPlaybackSpeed(clamped)
        _playbackState.update { it.copy(playbackSpeed = clamped) }
        _playbackState.value.currentItem?.let { item ->
            scope.launch {
                val existing = mediaPlaybackSettingsRepository.getSettings(item.id)
                    ?: MediaPlaybackSettingsModel(mediaId = item.id)
                mediaPlaybackSettingsRepository.saveSettings(existing.copy(playbackSpeed = clamped))
            }
        }
        persistSessionAndPosition()
    }

    override fun setTemporarySpeedBoost(active: Boolean, boostSpeed: Float) {
        if (active) {
            if (preBoostSpeed == null) {
                preBoostSpeed = _playbackState.value.playbackSpeed
            }
            val boosted = boostSpeed.coerceIn(0.25f, 3.0f)
            controller?.setPlaybackSpeed(boosted)
            _playbackState.update { it.copy(playbackSpeed = boosted) }
        } else {
            val restored = preBoostSpeed ?: return
            preBoostSpeed = null
            controller?.setPlaybackSpeed(restored)
            _playbackState.update { it.copy(playbackSpeed = restored) }
        }
    }

    override fun setAspectRatio(aspectRatio: VideoAspectRatio) {
        _playbackState.update { it.copy(aspectRatio = aspectRatio) }
        scope.launch {
            preferencesRepository.setDefaultAspectRatio(aspectRatio)
            _playbackState.value.currentItem?.let { item ->
                val existing = mediaPlaybackSettingsRepository.getSettings(item.id)
                    ?: MediaPlaybackSettingsModel(mediaId = item.id)
                mediaPlaybackSettingsRepository.saveSettings(existing.copy(aspectRatio = aspectRatio))
            }
        }
    }

    override fun selectAudioTrack(groupIndex: Int, trackIndex: Int) {
        val activeController = controller ?: return
        val group = activeController.currentTracks.groups.getOrNull(groupIndex) ?: return
        val params = activeController.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)
            .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, trackIndex))
            .build()
        activeController.trackSelectionParameters = params
        syncFromController()
    }

    override fun selectSubtitleTrack(groupIndex: Int?, trackIndex: Int?) {
        val activeController = controller ?: return
        val builder = activeController.trackSelectionParameters.buildUpon()
        if (groupIndex == null || trackIndex == null) {
            builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                .clearOverridesOfType(C.TRACK_TYPE_TEXT)
        } else {
            val group = activeController.currentTracks.groups.getOrNull(groupIndex) ?: return
            builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, trackIndex))
        }
        activeController.trackSelectionParameters = builder.build()
        syncFromController()
    }

    override fun attachExternalSubtitle(uri: Uri, displayName: String) {
        val current = _playbackState.value.currentItem ?: return
        val uriString = uri.toString()
        manuallyClearedSubtitles.remove(current.id)
        externalSubtitles[current.id] = uriString to displayName
        _playbackState.update {
            it.copy(externalSubtitleUri = uriString, externalSubtitleLabel = displayName)
        }
        scope.launch {
            playbackRepository.updateExternalSubtitle(current.id, uriString, displayName)
            val activeController = controller ?: return@launch
            val idx = activeController.currentMediaItemIndex
            if (idx in queueItems.indices) {
                val resumePos = activeController.currentPosition
                val wasPlaying = activeController.playWhenReady
                activeController.replaceMediaItem(
                    idx,
                    MediaItemConverter.toMedia3Item(current, uriString, displayName)
                )
                activeController.trackSelectionParameters = activeController.trackSelectionParameters
                    .buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                    .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                    .build()
                activeController.seekTo(idx, resumePos)
                activeController.playWhenReady = wasPlaying
            }
        }
    }

    override fun clearExternalSubtitle() {
        val current = _playbackState.value.currentItem ?: return
        manuallyClearedSubtitles.add(current.id)
        externalSubtitles.remove(current.id)
        _playbackState.update {
            it.copy(externalSubtitleUri = null, externalSubtitleLabel = null)
        }
        scope.launch {
            playbackRepository.updateExternalSubtitle(current.id, null, null)
            val activeController = controller ?: return@launch
            val idx = activeController.currentMediaItemIndex
            if (idx in queueItems.indices) {
                val resumePos = activeController.currentPosition
                val wasPlaying = activeController.playWhenReady
                activeController.replaceMediaItem(idx, MediaItemConverter.toMedia3Item(current))
                activeController.seekTo(idx, resumePos)
                activeController.playWhenReady = wasPlaying
            }
        }
    }

    override fun updateSubtitleStyle(style: SubtitleStyleConfig) {
        _playbackState.update { it.copy(subtitleStyle = style) }
        scope.launch {
            preferencesRepository.setSubtitleStyle(
                fontSizeSp = style.fontSizeSp,
                edgeStyle = style.edgeStyle,
                backgroundOpacity = style.backgroundOpacity,
                delayMs = style.delayMs,
                textColor = style.textColor,
                bottomPaddingPercent = style.bottomPaddingPercent
            )
        }
    }

    override fun setAbRepeatPointA() {
        val pos = controller?.currentPosition ?: _playbackState.value.positionMs
        _playbackState.update { state ->
            state.copy(
                abRepeat = AbRepeatState(
                    pointAMs = pos,
                    pointBMs = state.abRepeat.pointBMs?.takeIf { it > pos }
                )
            )
        }
    }

    override fun setAbRepeatPointB() {
        val pos = controller?.currentPosition ?: _playbackState.value.positionMs
        _playbackState.update { state ->
            val currentA = state.abRepeat.pointAMs ?: 0L
            if (pos > currentA) state.copy(abRepeat = AbRepeatState(currentA, pos)) else state
        }
    }

    override fun clearAbRepeat() {
        _playbackState.update { it.copy(abRepeat = AbRepeatState()) }
    }

    override fun stepFrame(forward: Boolean) {
        val activeController = controller ?: return
        scope.launch {
            Media3CommandBridge.stepFrame(activeController, forward)
            syncFromController()
        }
    }

    override fun refreshDecoderInfo() {
        val activeController = controller ?: return
        scope.launch {
            Media3CommandBridge.fetchDecoderInfo(activeController)?.let { info ->
                _playbackState.update { it.copy(decoderInfo = info) }
            }
        }
    }

    override fun refreshAudioEffects() {
        val activeController = controller ?: return
        scope.launch { refreshEffectsFromController(activeController) }
    }

    override fun setEqualizerEnabled(enabled: Boolean) {
        dispatchEffects { Media3CommandBridge.setEqEnabled(it, enabled) }
    }

    override fun setEqualizerBandLevel(bandIndex: Int, levelMb: Int) {
        dispatchEffects { Media3CommandBridge.setEqBand(it, bandIndex, levelMb) }
    }

    override fun selectBuiltInEqualizerPreset(presetIndex: Int) {
        dispatchEffects { Media3CommandBridge.applyBuiltInPreset(it, presetIndex) }
    }

    override fun applyCustomEqualizerPreset(preset: EqualizerPresetModel) {
        dispatchEffects { Media3CommandBridge.applyCustomPreset(it, preset) }
    }

    override fun setBassBoostStrength(strength: Int) {
        dispatchEffects { Media3CommandBridge.setBassBoost(it, strength) }
    }

    override fun setVirtualizerStrength(strength: Int) {
        dispatchEffects { Media3CommandBridge.setVirtualizer(it, strength) }
    }

    override fun setLoudnessNormalization(enabled: Boolean, targetGainMb: Int) {
        scope.launch {
            preferencesRepository.setLoudnessNormalization(enabled, targetGainMb)
            val activeController = controller ?: ensureControllerOrNull()
            val updated = activeController?.let {
                Media3CommandBridge.setLoudnessNorm(it, enabled, targetGainMb)
            }
            _playbackState.update {
                it.copy(
                    audioEffects = updated ?: it.audioEffects.copy(
                        loudnessEnabled = enabled,
                        loudnessTargetGainMb = targetGainMb
                    )
                )
            }
        }
    }

    override fun setTransientVolumeBoost(gainMb: Int) {
        val clampedGain = gainMb.coerceIn(0, 1500)
        scope.launch {
            val activeController = controller ?: ensureControllerOrNull() ?: return@launch
            val updated = Media3CommandBridge.setLoudnessNorm(
                activeController,
                enabled = clampedGain > 0,
                targetGainMb = clampedGain
            )
            _playbackState.update {
                it.copy(
                    audioEffects = updated ?: it.audioEffects.copy(
                        loudnessEnabled = clampedGain > 0,
                        loudnessTargetGainMb = clampedGain
                    )
                )
            }
        }
    }

    override fun resetAudioEffects() {
        scope.launch {
            preferencesRepository.setLoudnessNormalization(false, 600)
            val activeController = controller ?: ensureControllerOrNull() ?: return@launch
            Media3CommandBridge.resetAudioEffects(activeController)?.let { state ->
                _playbackState.update { it.copy(audioEffects = state) }
            }
        }
    }

    override fun setSleepTimer(durationMs: Long, modeLabel: String) {
        scope.launch {
            val timer = SleepTimerState(
                isActive = durationMs > 0L,
                remainingMs = durationMs.coerceAtLeast(0L),
                modeLabel = modeLabel
            )
            applySleepTimerSnapshot(timer)
            val activeController = controller ?: ensureControllerOrNull() ?: return@launch
            Media3CommandBridge.setSleepTimer(activeController, durationMs, modeLabel)?.let {
                applySleepTimerSnapshot(it)
            }
        }
    }

    override fun cancelSleepTimer() {
        setSleepTimer(0L, "")
    }

    override fun setPipActive(active: Boolean) {
        _playbackState.update { it.copy(isPipActive = active) }
    }

    override fun applyPlaybackProfile(profile: PlaybackProfileModel) {
        setPlaybackSpeed(profile.playbackSpeed)
        setAspectRatio(profile.aspectRatio)
        val newStyle = _playbackState.value.subtitleStyle.copy(fontSizeSp = profile.subtitleFontSizeSp)
        updateSubtitleStyle(newStyle)
        if (!profile.subtitlesEnabled) {
            selectSubtitleTrack(null, null)
        }
        scope.launch {
            preferencesRepository.setResumeVideoPosition(profile.resumeEnabled)
            preferencesRepository.setActiveProfileId(profile.id)
            val currentGestures = latestPreferences.gestureConfig
            preferencesRepository.setGestureConfig(
                currentGestures.copy(
                    horizontalSwipeSeekEnabled = profile.gesturesEnabled,
                    verticalSwipeBrightnessEnabled = profile.gesturesEnabled,
                    verticalSwipeVolumeEnabled = profile.gesturesEnabled,
                    pinchZoomEnabled = profile.gesturesEnabled
                )
            )
        }
        _playbackState.update { it.copy(activeProfileName = profile.name) }
    }

    override fun jumpToBookmark(timestampMs: Long) {
        seekTo(timestampMs)
    }

    override fun onAppBackgrounded() {
        onAppBackgrounded(allowVideoPause = true)
    }

    override fun onAppBackgrounded(allowVideoPause: Boolean) {
        val state = _playbackState.value
        val activeItem = state.currentItem
        if (allowVideoPause &&
            activeItem != null &&
            activeItem.type == MediaType.VIDEO &&
            state.isPlaying &&
            !state.isPipActive &&
            !latestPreferences.backgroundVideoPlayback
        ) {
            pause()
        } else {
            persistSessionAndPosition()
        }
    }

    override fun onAppForegrounded() {
        val activeController = connectedController()
        if (activeController != null) {
            if (hasConnectedSession && activeController.mediaItemCount == 0 && _playbackState.value.currentItem != null) {
                handleExternalSessionDismissed()
                return
            }
            syncFromController()
            if (activeController.isPlaying && progressTickerJob?.isActive != true) {
                startProgressTicker()
            }
        } else if (hasConnectedSession && _playbackState.value.currentItem != null) {
            scope.launch {
                val reconnected = ensureControllerOrNull() ?: return@launch
                if (reconnected.mediaItemCount > 0) {
                    if (queueItems.isEmpty()) {
                        queueItems = _playbackState.value.queue
                    }
                    syncFromController()
                    if (reconnected.isPlaying && progressTickerJob?.isActive != true) {
                        startProgressTicker()
                    }
                } else {
                    handleExternalSessionDismissed()
                }
            }
        }
    }

    override fun restoreLastSessionIfIdle() {
        if (sessionRestoreAttempted || _playbackState.value.currentItem != null) return
        sessionRestoreAttempted = true
        scope.launch {
            val restored = playbackRepository.restorePlaybackSession() ?: return@launch
            if (_playbackState.value.currentItem != null) return@launch
            queueItems = restored.queue
            externalSubtitles.clear()
            externalSubtitles.putAll(restored.externalSubtitlesByMediaId)
            val current = restored.currentItem ?: return@launch
            val sub = externalSubtitles[current.id]
            _playbackState.update { state ->
                state.copy(
                    currentItem = current,
                    queue = restored.queue,
                    currentIndex = restored.currentIndex,
                    isPlaying = false,
                    positionMs = restored.positionMs,
                    durationMs = current.durationMs,
                    playbackSpeed = restored.playbackSpeed,
                    shuffleEnabled = restored.shuffleEnabled,
                    repeatMode = restored.repeatMode,
                    externalSubtitleUri = sub?.first,
                    externalSubtitleLabel = sub?.second
                )
            }
            PlayvoWidgetProvider.saveAndUpdateAll(
                context = context,
                title = current.title,
                subtitle = current.displaySubtitle,
                isPlaying = false,
                hasActiveMedia = true
            )
        }
    }

    override fun retryCurrentMedia() {
        val current = _playbackState.value.currentItem ?: return
        val resumePos = _playbackState.value.positionMs
        clearError()
        val activeController = controller
        if (activeController != null) {
            activeController.prepare()
            activeController.seekTo(resumePos)
            activeController.play()
        } else {
            playMedia(current.copy(lastPositionMs = resumePos), queueItems.ifEmpty { listOf(current) })
        }
    }

    private fun handleExternalSessionDismissed() {
        val current = _playbackState.value.currentItem
        if (current == null && !hasConnectedSession) return
        val pos = (controller?.currentPosition ?: _playbackState.value.positionMs).coerceAtLeast(0L)
        stopProgressTicker()
        sleepCountdownJob?.cancel()
        preBoostSpeed = null
        hasConnectedSession = false
        queueItems = emptyList()
        externalSubtitles.clear()
        _playbackState.value = defaultIdlePlaybackState()
        PlayvoWidgetProvider.saveAndUpdateAll(context, null, null, isPlaying = false, hasActiveMedia = false)
        scope.launch {
            if (current != null) {
                mediaLibraryRepository.saveResumePosition(current.id, pos)
            }
            playbackRepository.clearPlaybackSession()
        }
    }

    private fun defaultIdlePlaybackState(): PlaybackState = PlaybackState(
        seekIntervalSec = latestPreferences.seekIntervalSec,
        aspectRatio = latestPreferences.defaultAspectRatio,
        subtitleStyle = SubtitleStyleConfig(
            fontSizeSp = latestPreferences.subtitleFontSizeSp,
            edgeStyle = latestPreferences.subtitleEdgeStyle,
            backgroundOpacity = latestPreferences.subtitleBackgroundOpacity,
            delayMs = latestPreferences.subtitleDelayMs,
            textColor = latestPreferences.subtitleTextColor,
            bottomPaddingPercent = latestPreferences.subtitleBottomPaddingPercent
        ),
        crossfadeDurationSec = latestPreferences.crossfadeDurationSec,
        gaplessEnabled = latestPreferences.gaplessPlaybackEnabled
    )

    override fun stopPlayback() {
        persistSessionAndPosition()
        stopProgressTicker()
        sleepCountdownJob?.cancel()
        preBoostSpeed = null
        lastSeekTargetMs = -1L
        controller?.stop()
        controller?.clearMediaItems()
        hasConnectedSession = false
        queueItems = emptyList()
        externalSubtitles.clear()
        _playbackState.value = defaultIdlePlaybackState()
        PlayvoWidgetProvider.saveAndUpdateAll(context, null, null, isPlaying = false, hasActiveMedia = false)
        scope.launch { playbackRepository.clearPlaybackSession() }
    }

    override fun clearError() {
        _playbackState.update { it.copy(errorMessage = null) }
    }

    private suspend fun ensureControllerOrNull(): MediaController? =
        runCatching { ensureController() }.getOrNull()

    private fun dispatchEffects(call: suspend (MediaController) -> AudioEffectsState?) {
        scope.launch {
            val activeController = controller ?: ensureControllerOrNull() ?: return@launch
            call(activeController)?.let { updated ->
                _playbackState.update { it.copy(audioEffects = updated) }
            }
        }
    }

    private suspend fun refreshEffectsFromController(activeController: MediaController) {
        Media3CommandBridge.fetchAudioEffects(activeController)?.let { state ->
            _playbackState.update { it.copy(audioEffects = state) }
        }
    }

    private fun applySleepTimerSnapshot(timer: SleepTimerState) {
        sleepCountdownJob?.cancel()
        _playbackState.update { it.copy(sleepTimer = timer) }
        if (!timer.isActive || timer.remainingMs <= 0L) return
        sleepCountdownJob = scope.launch {
            var remaining = timer.remainingMs
            while (isActive && remaining > 0L) {
                delay(1_000L)
                remaining = (remaining - 1_000L).coerceAtLeast(0L)
                _playbackState.update { state ->
                    state.copy(
                        sleepTimer = if (remaining > 0L) {
                            SleepTimerState(true, remaining, timer.modeLabel)
                        } else {
                            SleepTimerState()
                        }
                    )
                }
            }
        }
    }

    private fun startProgressTicker() {
        progressTickerJob?.cancel()
        progressTickerJob = scope.launch {
            var ticks = 0
            while (isActive) {
                val activeController = controller
                val ab = _playbackState.value.abRepeat
                if (activeController != null && ab.isActive) {
                    val pos = activeController.currentPosition
                    val pointB = ab.pointBMs
                    val pointA = ab.pointAMs
                    if (pointA != null && pointB != null && pos >= pointB) {
                        activeController.seekTo(pointA)
                    }
                }
                syncFromController()
                ticks++
                if (ticks % 20 == 0) persistSessionAndPosition()
                delay(250L)
            }
        }
    }

    private fun stopProgressTicker() {
        progressTickerJob?.cancel()
        progressTickerJob = null
    }

    private fun scheduleQueueSave() {
        scope.launch {
            persistLatestQueue()
        }
    }

    private suspend fun persistLatestQueue() {
        queueSaveMutex.withLock {
            playbackRepository.saveQueue(queueItems.toList(), externalSubtitles.toMap())
        }
    }

    private fun persistSessionAndPosition(completed: Boolean = false) {
        scope.launch {
            val state = _playbackState.value
            val current = state.currentItem ?: return@launch
            val pos = if (completed) 0L else (controller?.currentPosition ?: state.positionMs).coerceAtLeast(0L)
            val lastMode = when (current.type) {
                MediaType.VIDEO -> LastPlaybackMode.VIDEO
                MediaType.AUDIO -> LastPlaybackMode.AUDIO
            }
            mediaLibraryRepository.saveResumePosition(current.id, pos)
            queueSaveMutex.withLock {
                playbackRepository.savePlaybackSession(
                    queue = queueItems.toList(),
                    currentMediaId = current.id,
                    positionMs = pos,
                    shuffleEnabled = state.shuffleEnabled,
                    repeatMode = state.repeatMode,
                    playbackSpeed = preBoostSpeed ?: state.playbackSpeed,
                    lastMode = lastMode,
                    externalSubtitlesByMediaId = externalSubtitles.toMap()
                )
            }
            if (completed || !state.isPlaying) {
                runCatching {
                    continuityRepository.get().queuePlaybackPositionSync(current, pos, completed)
                }
            }
        }
    }

    @OptIn(UnstableApi::class)
    private fun syncFromController() {
        val activeController = controller ?: return
        val idx = activeController.currentMediaItemIndex
        val currentMediaId = activeController.currentMediaItem?.mediaId
        val matchedItem = queueItems.getOrNull(idx)?.takeIf { it.id == currentMediaId }
            ?: queueItems.firstOrNull { it.id == currentMediaId }
            ?: queueItems.getOrNull(idx)
        val repeat = when (activeController.repeatMode) {
            Player.REPEAT_MODE_ONE -> RepeatMode.ONE
            Player.REPEAT_MODE_ALL -> RepeatMode.ALL
            else -> RepeatMode.OFF
        }
        val duration = activeController.duration.takeIf { it > 0L } ?: matchedItem?.durationMs ?: 0L
        val (audioTracks, subtitleTracks) = PlayerTrackMapper.extractTracks(activeController.currentTracks)
        val suppressionText = when (activeController.playbackSuppressionReason) {
            Player.PLAYBACK_SUPPRESSION_REASON_TRANSIENT_AUDIO_FOCUS_LOSS -> "Paused for audio focus"
            Player.PLAYBACK_SUPPRESSION_REASON_UNSUITABLE_AUDIO_OUTPUT -> "Audio output unavailable"
            else -> null
        }
        val extSub = matchedItem?.let { externalSubtitles[it.id] }
        _playbackState.update { prev ->
            prev.copy(
                currentItem = matchedItem ?: prev.currentItem.takeIf { activeController.mediaItemCount > 0 },
                queue = queueItems,
                currentIndex = idx,
                isPlaying = activeController.isPlaying,
                isBuffering = activeController.playbackState == Player.STATE_BUFFERING,
                positionMs = activeController.currentPosition.coerceAtLeast(0L),
                durationMs = duration,
                playbackSpeed = activeController.playbackParameters.speed,
                shuffleEnabled = activeController.shuffleModeEnabled,
                repeatMode = repeat,
                audioTracks = audioTracks,
                subtitleTracks = subtitleTracks,
                externalSubtitleUri = extSub?.first,
                externalSubtitleLabel = extSub?.second,
                playbackSuppressionText = suppressionText
            )
        }
    }
}
