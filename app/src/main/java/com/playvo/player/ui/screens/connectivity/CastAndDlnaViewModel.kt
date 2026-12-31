package com.playvo.player.ui.screens.connectivity

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.playvo.player.domain.model.CastCompatibilityReport
import com.playvo.player.domain.model.MediaItemModel
import com.playvo.player.domain.repository.CastRepository
import com.playvo.player.domain.repository.DlnaRepository
import com.playvo.player.domain.repository.MediaLibraryRepository
import com.playvo.player.domain.repository.PreferencesRepository
import com.playvo.player.player.PlayerController
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class CastAndDlnaViewModel @Inject constructor(
    private val castRepository: CastRepository,
    private val dlnaRepository: DlnaRepository,
    private val mediaLibraryRepository: MediaLibraryRepository,
    private val preferencesRepository: PreferencesRepository,
    private val playerController: PlayerController
) : ViewModel() {

    val castRoutes = castRepository.routes
    val castSessionStatus = castRepository.sessionStatus
    val isProxyRunning = castRepository.isProxyRunning
    val proxyPort = castRepository.proxyPort

    val dlnaDevices = dlnaRepository.devices
    val dlnaScanning = dlnaRepository.isScanning
    val dlnaStatus = dlnaRepository.playbackStatus
    val dlnaError = dlnaRepository.lastDiscoveryError

    val localDiscoveryConsentGranted: StateFlow<Boolean> = preferencesRepository.preferences
        .map { it.localDiscoveryConsentGranted }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), false)

    val currentPlaybackState = playerController.playbackState

    private val _targetMedia = MutableStateFlow<MediaItemModel?>(null)
    val targetMedia: StateFlow<MediaItemModel?> = _targetMedia.asStateFlow()

    private val _compatibilityReport = MutableStateFlow<CastCompatibilityReport?>(null)
    val compatibilityReport: StateFlow<CastCompatibilityReport?> = _compatibilityReport.asStateFlow()

    private val _isCastingActionBusy = MutableStateFlow(false)
    val isCastingActionBusy: StateFlow<Boolean> = _isCastingActionBusy.asStateFlow()

    private val _feedback = MutableStateFlow<String?>(null)
    val feedback: StateFlow<String?> = _feedback.asStateFlow()

    fun loadTargetMedia(mediaId: String?) {
        viewModelScope.launch {
            val resolved = if (!mediaId.isNullOrBlank()) {
                mediaLibraryRepository.getMediaById(mediaId)
            } else {
                playerController.playbackState.value.currentItem
            }
            _targetMedia.value = resolved
            _compatibilityReport.value = resolved?.let { castRepository.checkCompatibility(it) }
        }
    }

    fun grantConsentAndScanCast() {
        viewModelScope.launch {
            preferencesRepository.setLocalDiscoveryConsentGranted(true)
            castRepository.startDiscovery()
        }
    }

    fun startCastDiscoveryIfConsented() {
        if (localDiscoveryConsentGranted.value) {
            castRepository.startDiscovery()
        }
    }

    fun stopCastDiscovery() {
        castRepository.stopDiscovery()
    }

    fun selectCastRouteAndPlay(routeId: String, onSessionReady: () -> Unit) {
        viewModelScope.launch {
            _isCastingActionBusy.value = true
            val connectRes = castRepository.connectToRoute(routeId)
            if (connectRes.isFailure) {
                _isCastingActionBusy.value = false
                _feedback.value = connectRes.exceptionOrNull()?.localizedMessage ?: "Failed to connect Cast receiver"
                return@launch
            }
            val item = _targetMedia.value ?: playerController.playbackState.value.currentItem
            if (item != null) {
                val queue = playerController.playbackState.value.queue.ifEmpty { listOf(item) }
                val startPos = if (playerController.playbackState.value.currentItem?.id == item.id) {
                    playerController.playbackState.value.positionMs
                } else {
                    item.lastPositionMs
                }
                playerController.pause()
                val castRes = castRepository.castMediaItem(item, queue, startPos)
                _isCastingActionBusy.value = false
                if (castRes.isSuccess) {
                    onSessionReady()
                } else {
                    _feedback.value = castRes.exceptionOrNull()?.localizedMessage ?: "Cast playback could not start"
                }
            } else {
                _isCastingActionBusy.value = false
                onSessionReady()
            }
        }
    }

    fun toggleCastPlayPause() = castRepository.togglePlayPause()
    fun seekCastTo(posMs: Long) = castRepository.seekTo(posMs)
    fun skipCastNext() = castRepository.skipNext()
    fun skipCastPrevious() = castRepository.skipPrevious()
    fun setCastVolume(volume: Float) = castRepository.setVolume(volume)
    fun toggleCastMute() = castRepository.toggleMute()

    fun stopCastingAndHandoffLocal() {
        val resumePos = castRepository.stopCastingAndHandoffLocal()
        val item = _targetMedia.value ?: playerController.playbackState.value.currentItem
        if (item != null) {
            val queue = playerController.playbackState.value.queue.ifEmpty { listOf(item) }
            playerController.playMedia(item.copy(lastPositionMs = resumePos), queue)
            playerController.seekTo(resumePos)
            _feedback.value = "Resumed playback locally"
        }
    }

    fun grantConsentAndScanDlna() {
        viewModelScope.launch {
            preferencesRepository.setLocalDiscoveryConsentGranted(true)
            scanDlna()
        }
    }

    fun scanDlna() {
        viewModelScope.launch {
            if (!localDiscoveryConsentGranted.value) {
                _feedback.value = "Grant local network discovery consent first."
                return@launch
            }
            val res = dlnaRepository.scanDevices()
            if (res.isFailure) {
                _feedback.value = res.exceptionOrNull()?.localizedMessage ?: "DLNA scan failed"
            }
        }
    }

    fun selectDlnaAndPlay(udn: String, onRemoteReady: () -> Unit) {
        viewModelScope.launch {
            _isCastingActionBusy.value = true
            val selectRes = dlnaRepository.selectDevice(udn)
            if (selectRes.isFailure) {
                _isCastingActionBusy.value = false
                _feedback.value = selectRes.exceptionOrNull()?.localizedMessage ?: "Failed to select DLNA device"
                return@launch
            }
            val item = _targetMedia.value ?: playerController.playbackState.value.currentItem
            if (item != null) {
                playerController.pause()
                val res = dlnaRepository.castMediaToDevice(udn, item)
                _isCastingActionBusy.value = false
                if (res.isSuccess) {
                    onRemoteReady()
                } else {
                    _feedback.value = res.exceptionOrNull()?.localizedMessage ?: "DLNA renderer rejected media"
                }
            } else {
                _isCastingActionBusy.value = false
                onRemoteReady()
            }
        }
    }

    fun dlnaPlay() = viewModelScope.launch {
        dlnaRepository.play().onFailure { _feedback.value = it.localizedMessage }
    }

    fun dlnaPause() = viewModelScope.launch {
        dlnaRepository.pause().onFailure { _feedback.value = it.localizedMessage }
    }

    fun dlnaStop() = viewModelScope.launch {
        dlnaRepository.stop().onFailure { _feedback.value = it.localizedMessage }
    }

    fun dlnaSeekTo(posMs: Long) = viewModelScope.launch {
        dlnaRepository.seekTo(posMs).onFailure { _feedback.value = it.localizedMessage }
    }

    fun dlnaSetVolume(percent: Int) = viewModelScope.launch {
        dlnaRepository.setVolumePercent(percent).onFailure { _feedback.value = it.localizedMessage }
    }

    fun dlnaRefreshStatus() = viewModelScope.launch {
        dlnaRepository.refreshStatus()
    }

    fun dlnaDisconnect() {
        dlnaRepository.disconnect()
    }

    fun consumeFeedback() {
        _feedback.value = null
    }
}
