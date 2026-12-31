package com.playvo.player.ui.screens.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.playvo.player.domain.model.LibraryPermissionState
import com.playvo.player.domain.model.UserPreferences
import com.playvo.player.domain.model.VideoAspectRatio
import com.playvo.player.domain.model.VideoGestureConfig
import com.playvo.player.domain.repository.MediaLibraryRepository
import com.playvo.player.domain.repository.PlaybackHistoryRepository
import com.playvo.player.domain.repository.PreferencesRepository
import android.content.Intent
import com.playvo.player.core.ops.DiagnosticsExporter
import com.playvo.player.player.PlayerController
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val preferencesRepository: PreferencesRepository,
    private val mediaLibraryRepository: MediaLibraryRepository,
    private val historyRepository: PlaybackHistoryRepository,
    private val playerController: PlayerController,
    private val diagnosticsExporter: DiagnosticsExporter
) : ViewModel() {

    val preferences: StateFlow<UserPreferences> = preferencesRepository.preferences
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = UserPreferences()
        )

    private val _permissionState = MutableStateFlow(mediaLibraryRepository.checkPermissionState())
    val permissionState: StateFlow<LibraryPermissionState> = _permissionState.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _feedbackMessage = MutableStateFlow<String?>(null)
    val feedbackMessage: StateFlow<String?> = _feedbackMessage.asStateFlow()

    fun refreshPermissions() {
        _permissionState.value = mediaLibraryRepository.checkPermissionState()
    }

    fun setAutoScanOnLaunch(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setAutoScanOnLaunch(enabled) }
    }

    fun setHideShortAudioClips(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setHideShortAudioClips(enabled)
            mediaLibraryRepository.scanLibrary()
        }
    }

    fun setHideVoiceNotesAndRecordings(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setHideVoiceNotesAndRecordings(enabled)
            mediaLibraryRepository.scanLibrary()
        }
    }

    fun setStopPlaybackOnTaskRemoved(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setStopPlaybackOnTaskRemoved(enabled)
        }
    }

    fun setResumeVideoPosition(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setResumeVideoPosition(enabled) }
    }

    fun setDefaultPlaybackSpeed(speed: Float) {
        viewModelScope.launch { preferencesRepository.setDefaultPlaybackSpeed(speed) }
    }

    fun setSeekIntervalSec(seconds: Int) {
        viewModelScope.launch { preferencesRepository.setSeekIntervalSec(seconds) }
    }

    fun setBackgroundVideoPlayback(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setBackgroundVideoPlayback(enabled) }
    }

    fun setDefaultAspectRatio(aspectRatio: VideoAspectRatio) {
        viewModelScope.launch { preferencesRepository.setDefaultAspectRatio(aspectRatio) }
    }

    fun setCrossfadeDurationSec(seconds: Int) {
        viewModelScope.launch { preferencesRepository.setCrossfadeDurationSec(seconds) }
    }

    fun setGaplessPlaybackEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setGaplessPlaybackEnabled(enabled) }
    }

    fun setLoudnessNormalization(enabled: Boolean, targetGainMb: Int = 600) {
        playerController.setLoudnessNormalization(enabled, targetGainMb)
    }

    fun setAutoPipEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setAutoPipEnabled(enabled) }
    }

    fun setGestureConfig(config: VideoGestureConfig) {
        viewModelScope.launch { preferencesRepository.setGestureConfig(config) }
    }

    fun scanNow() {
        refreshPermissions()
        viewModelScope.launch {
            _isScanning.value = true
            mediaLibraryRepository.scanLibrary().fold(
                onSuccess = { count -> _feedbackMessage.value = "Scan complete: $count items indexed" },
                onFailure = { _feedbackMessage.value = "Scan failed. Check media permissions." }
            )
            _isScanning.value = false
        }
    }

    fun scheduleBackgroundSync() {
        mediaLibraryRepository.scheduleBackgroundScan()
        _feedbackMessage.value = "Background library sync scheduled"
    }

    fun clearHistory() {
        viewModelScope.launch {
            historyRepository.clearHistory()
            _feedbackMessage.value = "Playback history cleared"
        }
    }

    fun restoreHiddenFolder(path: String) {
        viewModelScope.launch {
            preferencesRepository.removeExcludedFolderPath(path)
            _feedbackMessage.value = "Restored folder to library"
        }
    }

    fun clearHiddenFolders() {
        viewModelScope.launch {
            preferencesRepository.clearExcludedFolders()
            _feedbackMessage.value = "All hidden folders restored"
        }
    }

    fun buildDiagnosticsShareIntent(): Intent = diagnosticsExporter.createShareIntent()

    fun consumeFeedback() {
        _feedbackMessage.value = null
    }
}
