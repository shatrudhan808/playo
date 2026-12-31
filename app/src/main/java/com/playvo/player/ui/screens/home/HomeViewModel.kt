package com.playvo.player.ui.screens.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.playvo.player.domain.model.HomeFeedModel
import com.playvo.player.domain.model.LibraryPermissionState
import com.playvo.player.domain.model.UiState
import com.playvo.player.domain.repository.MediaLibraryRepository
import com.playvo.player.domain.usecase.GetHomeFeedUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class HomeViewModel @Inject constructor(
    getHomeFeedUseCase: GetHomeFeedUseCase,
    private val mediaLibraryRepository: MediaLibraryRepository
) : ViewModel() {

    val uiState: StateFlow<UiState<HomeFeedModel>> = getHomeFeedUseCase()
        .map<HomeFeedModel, UiState<HomeFeedModel>> { UiState.Success(it) }
        .catch { emit(UiState.Error(it.localizedMessage ?: "Failed to load home library", it)) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = UiState.Loading
        )

    private val _permissionState = MutableStateFlow(mediaLibraryRepository.checkPermissionState())
    val permissionState: StateFlow<LibraryPermissionState> = _permissionState.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    fun refreshPermissionAndScan() {
        _permissionState.value = mediaLibraryRepository.checkPermissionState()
        viewModelScope.launch {
            _isScanning.value = true
            mediaLibraryRepository.scanLibrary()
            _isScanning.value = false
        }
    }

    fun onResume() {
        val latest = mediaLibraryRepository.checkPermissionState()
        val prev = _permissionState.value
        _permissionState.value = latest
        if (prev == LibraryPermissionState.DENIED && latest != LibraryPermissionState.DENIED) {
            refreshPermissionAndScan()
        }
    }
}
