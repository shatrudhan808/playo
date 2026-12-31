package com.playvo.player.ui.screens.folders

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.playvo.player.domain.model.FolderModel
import com.playvo.player.domain.model.LibraryPermissionState
import com.playvo.player.domain.model.UiState
import com.playvo.player.domain.repository.MediaLibraryRepository
import com.playvo.player.domain.repository.PreferencesRepository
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
class FoldersViewModel @Inject constructor(
    private val mediaLibraryRepository: MediaLibraryRepository,
    private val preferencesRepository: PreferencesRepository
) : ViewModel() {

    val uiState: StateFlow<UiState<List<FolderModel>>> = mediaLibraryRepository.observeFolders()
        .map<List<FolderModel>, UiState<List<FolderModel>>> { UiState.Success(it) }
        .catch { emit(UiState.Error(it.localizedMessage ?: "Failed to load folders", it)) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = UiState.Loading
        )

    private val _permissionState = MutableStateFlow(mediaLibraryRepository.checkPermissionState())
    val permissionState: StateFlow<LibraryPermissionState> = _permissionState.asStateFlow()

    fun hideFolder(folderPath: String) {
        viewModelScope.launch {
            preferencesRepository.addExcludedFolderPath(folderPath)
        }
    }

    fun restoreFolder(folderPath: String) {
        viewModelScope.launch {
            preferencesRepository.removeExcludedFolderPath(folderPath)
        }
    }

    fun refreshAndScan() {
        _permissionState.value = mediaLibraryRepository.checkPermissionState()
        viewModelScope.launch {
            mediaLibraryRepository.scanLibrary()
        }
    }

    fun onResume() {
        val latest = mediaLibraryRepository.checkPermissionState()
        val prev = _permissionState.value
        _permissionState.value = latest
        if (prev == LibraryPermissionState.DENIED && latest != LibraryPermissionState.DENIED) {
            refreshAndScan()
        }
    }
}
