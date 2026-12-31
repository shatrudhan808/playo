package com.playvo.player.ui.screens.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.playvo.player.domain.model.LibraryPermissionState
import com.playvo.player.domain.repository.MediaLibraryRepository
import com.playvo.player.domain.repository.PreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val mediaLibraryRepository: MediaLibraryRepository,
    private val preferencesRepository: PreferencesRepository
) : ViewModel() {

    private val _permissionState = MutableStateFlow(mediaLibraryRepository.checkPermissionState())
    val permissionState: StateFlow<LibraryPermissionState> = _permissionState.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    fun refreshPermissionState() {
        _permissionState.value = mediaLibraryRepository.checkPermissionState()
    }

    fun requiredMediaPermissions(): Array<String> =
        mediaLibraryRepository.requiredMediaPermissions()

    fun onPermissionsResult(onComplete: () -> Unit) {
        refreshPermissionState()
        viewModelScope.launch {
            _isScanning.value = true
            if (_permissionState.value != LibraryPermissionState.DENIED) {
                mediaLibraryRepository.scanLibrary()
            }
            preferencesRepository.setOnboardingCompleted(true)
            _isScanning.value = false
            onComplete()
        }
    }

    fun completeWithoutFullPermission(onComplete: () -> Unit) {
        viewModelScope.launch {
            preferencesRepository.setOnboardingCompleted(true)
            onComplete()
        }
    }
}
