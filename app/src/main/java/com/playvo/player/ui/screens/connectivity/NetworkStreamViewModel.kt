package com.playvo.player.ui.screens.connectivity

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.Player
import com.playvo.player.domain.model.NetworkStreamModel
import com.playvo.player.domain.model.StreamProtocol
import com.playvo.player.domain.model.StreamValidationResult
import com.playvo.player.domain.repository.NetworkStreamRepository
import com.playvo.player.domain.repository.PreferencesRepository
import com.playvo.player.player.PlayerController
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class NetworkStreamViewModel @Inject constructor(
    private val streamRepository: NetworkStreamRepository,
    private val preferencesRepository: PreferencesRepository,
    private val playerController: PlayerController
) : ViewModel() {

    val streams: StateFlow<List<NetworkStreamModel>> = streamRepository.observeStreams()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    val playbackState = playerController.playbackState
    val player: StateFlow<Player?> = playerController.player

    private val _validation = MutableStateFlow(
        StreamValidationResult(
            isValid = false,
            normalizedUrl = "",
            sanitizedDisplayUrl = "",
            protocol = StreamProtocol.HTTPS
        )
    )
    val validation: StateFlow<StreamValidationResult> = _validation.asStateFlow()

    private val _activeStream = MutableStateFlow<NetworkStreamModel?>(null)
    val activeStream: StateFlow<NetworkStreamModel?> = _activeStream.asStateFlow()

    private val _feedback = MutableStateFlow<String?>(null)
    val feedback: StateFlow<String?> = _feedback.asStateFlow()

    fun validateUrl(url: String, allowHttp: Boolean) {
        _validation.value = streamRepository.validateStreamUrl(url, allowHttp)
    }

    fun addAndPlayStream(
        title: String,
        url: String,
        headersRaw: String,
        allowInsecureHttp: Boolean,
        onReadyToPlay: (String) -> Unit
    ) {
        viewModelScope.launch {
            if (allowInsecureHttp) {
                preferencesRepository.setAllowInsecureHttpStreams(true)
            }
            val res = streamRepository.addOrUpdateStream(title, url, headersRaw, allowInsecureHttp)
            res.onSuccess { model ->
                _activeStream.value = model
                val mediaItem = streamRepository.toPlayableMediaItem(model)
                playerController.playMedia(mediaItem, listOf(mediaItem))
                onReadyToPlay(model.id)
            }.onFailure { err ->
                _feedback.value = err.localizedMessage ?: "Invalid network stream URL"
            }
        }
    }

    fun openStreamById(streamId: String?) {
        if (streamId.isNullOrBlank()) return
        viewModelScope.launch {
            val all = streams.value.ifEmpty { streamRepository.observeStreams().first() }
            val match = all.firstOrNull { it.id == streamId }
            if (match != null) {
                _activeStream.value = match
                val currentId = playerController.playbackState.value.currentItem?.id
                if (currentId != match.id) {
                    val item = streamRepository.toPlayableMediaItem(match)
                    playerController.playMedia(item, listOf(item))
                    streamRepository.recordPlayed(match.id, match.lastPositionMs)
                }
            }
        }
    }

    fun toggleFavorite(streamId: String) {
        viewModelScope.launch {
            streamRepository.toggleFavorite(streamId)
        }
    }

    fun deleteStream(streamId: String) {
        viewModelScope.launch {
            streamRepository.deleteStream(streamId)
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            streamRepository.clearHistory()
            _feedback.value = "Cleared non-favorite stream history"
        }
    }

    fun togglePlayPause() = playerController.togglePlayPause()
    fun seekTo(posMs: Long) = playerController.seekTo(posMs)
    fun setSpeed(speed: Float) = playerController.setPlaybackSpeed(speed)
    fun retry() = playerController.retryCurrentMedia()

    fun consumeFeedback() {
        _feedback.value = null
    }
}
