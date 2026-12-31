package com.playvo.player.ui.screens.player

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.Player
import com.playvo.player.domain.model.MediaItemModel
import com.playvo.player.domain.model.PlaybackBookmarkModel
import com.playvo.player.domain.model.PlaybackProfileModel
import com.playvo.player.domain.model.PlaybackState
import com.playvo.player.domain.model.SubtitleStyleConfig
import com.playvo.player.domain.model.UserPreferences
import com.playvo.player.domain.model.VideoAspectRatio
import com.playvo.player.domain.model.VideoGestureConfig
import com.playvo.player.domain.repository.BookmarkRepository
import com.playvo.player.domain.repository.MediaLibraryRepository
import com.playvo.player.domain.repository.PlaybackProfileRepository
import com.playvo.player.domain.repository.PlaybackRepository
import com.playvo.player.domain.repository.PreferencesRepository
import com.playvo.player.player.PlayerController
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class PlaybackViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val playerController: PlayerController,
    private val mediaLibraryRepository: MediaLibraryRepository,
    private val playbackRepository: PlaybackRepository,
    private val preferencesRepository: PreferencesRepository,
    private val bookmarkRepository: BookmarkRepository,
    private val profileRepository: PlaybackProfileRepository
) : ViewModel() {

    val playbackState: StateFlow<PlaybackState> = playerController.playbackState
    val player: StateFlow<Player?> = playerController.player

    val preferences: StateFlow<UserPreferences> = preferencesRepository.preferences
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = UserPreferences()
        )

    val bookmarks: StateFlow<List<PlaybackBookmarkModel>> = playbackState
        .map { it.currentItem?.id }
        .distinctUntilChanged()
        .flatMapLatest { mediaId ->
            if (mediaId == null) flowOf(emptyList())
            else bookmarkRepository.observeBookmarksForMedia(mediaId)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val profiles: StateFlow<List<PlaybackProfileModel>> = profileRepository.observeProfiles()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _playerMessage = MutableStateFlow<String?>(null)
    val playerMessage: StateFlow<String?> = _playerMessage.asStateFlow()

    init {
        viewModelScope.launch { profileRepository.ensureBuiltInProfiles() }
    }

    fun togglePlayPause() = playerController.togglePlayPause()
    fun seekTo(positionMs: Long) = playerController.seekTo(positionMs)
    fun seekRelative(deltaMs: Long) = playerController.seekRelative(deltaMs)
    fun seekByInterval(forward: Boolean) = playerController.seekByInterval(forward)
    fun skipNext() = playerController.skipNext()
    fun skipPrevious() = playerController.skipPrevious()
    fun toggleShuffle() = playerController.toggleShuffle()
    fun cycleRepeatMode() = playerController.cycleRepeatMode()
    fun setPlaybackSpeed(speed: Float) = playerController.setPlaybackSpeed(speed)
    fun setTemporarySpeedBoost(active: Boolean, boostSpeed: Float = 2.0f) =
        playerController.setTemporarySpeedBoost(active, boostSpeed)

    fun setVolumeBoostGainMb(gainMb: Int) {
        val clampedGain = gainMb.coerceIn(0, 1200)
        playerController.setTransientVolumeBoost(clampedGain)
    }

    fun setAspectRatio(aspectRatio: VideoAspectRatio) = playerController.setAspectRatio(aspectRatio)

    fun selectAudioTrack(groupIndex: Int, trackIndex: Int) =
        playerController.selectAudioTrack(groupIndex, trackIndex)

    fun selectSubtitleTrack(groupIndex: Int?, trackIndex: Int?) =
        playerController.selectSubtitleTrack(groupIndex, trackIndex)

    fun attachExternalSubtitle(uri: Uri) {
        try {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        } catch (_: SecurityException) {
            // Session URI permission remains active
        }
        val displayName = resolveDisplayName(uri) ?: "External Subtitle.srt"
        playerController.attachExternalSubtitle(uri, displayName)
        _playerMessage.value = "Loaded subtitle: $displayName"
    }

    fun clearExternalSubtitle() {
        playerController.clearExternalSubtitle()
        _playerMessage.value = "Cleared external subtitle"
    }

    fun updateSubtitleStyle(style: SubtitleStyleConfig) =
        playerController.updateSubtitleStyle(style)

    fun setAbRepeatPointA() = playerController.setAbRepeatPointA()
    fun setAbRepeatPointB() = playerController.setAbRepeatPointB()
    fun clearAbRepeat() = playerController.clearAbRepeat()
    fun stepFrame(forward: Boolean) = playerController.stepFrame(forward)
    fun refreshDecoderInfo() = playerController.refreshDecoderInfo()
    fun retryCurrentMedia() = playerController.retryCurrentMedia()
    fun clearError() = playerController.clearError()

    fun removeFromQueue(index: Int) = playerController.removeFromQueue(index)
    fun moveQueueItem(fromIndex: Int, toIndex: Int) = playerController.moveQueueItem(fromIndex, toIndex)
    fun playQueueItemAt(index: Int) = playerController.playQueueItemAt(index)
    fun clearQueue() {
        playerController.clearQueue()
        _playerMessage.value = "Playback queue cleared"
    }

    fun setSleepTimer(durationMs: Long, modeLabel: String) {
        playerController.setSleepTimer(durationMs, modeLabel)
        _playerMessage.value = if (durationMs > 0L) "Sleep timer set: $modeLabel" else "Sleep timer cancelled"
    }

    fun cancelSleepTimer() {
        playerController.cancelSleepTimer()
        _playerMessage.value = "Sleep timer cancelled"
    }

    fun setPipActive(active: Boolean) = playerController.setPipActive(active)

    fun applyProfile(profile: PlaybackProfileModel) {
        playerController.applyPlaybackProfile(profile)
        _playerMessage.value = "Applied profile: ${profile.name}"
    }

    fun addBookmarkAtCurrentPosition(title: String = "", notes: String = "") {
        val state = playbackState.value
        val item = state.currentItem ?: return
        viewModelScope.launch {
            val effectiveTitle = title.ifBlank { "Bookmark" }
            bookmarkRepository.addBookmark(item.id, state.positionMs, effectiveTitle, notes)
            _playerMessage.value = "Bookmark saved"
        }
    }

    fun jumpToBookmark(timestampMs: Long) = playerController.jumpToBookmark(timestampMs)

    fun saveQueueAsPlaylist(name: String) {
        val trimmed = name.trim()
        val queue = playbackState.value.queue
        if (trimmed.isBlank() || queue.isEmpty()) return
        viewModelScope.launch {
            playbackRepository.saveQueueAsPlaylist(trimmed, queue)
            _playerMessage.value = "Saved ${queue.size} item(s) to \"$trimmed\""
        }
    }

    fun toggleFavorite(item: MediaItemModel) {
        viewModelScope.launch { mediaLibraryRepository.toggleFavorite(item.id) }
    }

    fun setSeekIntervalSec(seconds: Int) {
        viewModelScope.launch { preferencesRepository.setSeekIntervalSec(seconds) }
    }

    fun setBackgroundVideoPlayback(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setBackgroundVideoPlayback(enabled) }
    }

    fun setResumeVideoPosition(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setResumeVideoPosition(enabled) }
    }

    fun setControlsAutoHideSec(seconds: Int) {
        viewModelScope.launch { preferencesRepository.setControlsAutoHideSec(seconds) }
    }

    fun setGestureConfig(config: VideoGestureConfig) {
        viewModelScope.launch { preferencesRepository.setGestureConfig(config) }
    }

    fun setAutoPipEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setAutoPipEnabled(enabled) }
    }

    fun postMessage(message: String) {
        _playerMessage.value = message
    }

    fun consumeMessage() {
        _playerMessage.value = null
    }

    private fun resolveDisplayName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) cursor.getString(idx) else null
                    } else null
                }
        }.getOrNull() ?: uri.lastPathSegment
    }
}
