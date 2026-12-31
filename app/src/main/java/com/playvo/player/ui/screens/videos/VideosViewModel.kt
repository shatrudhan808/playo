package com.playvo.player.ui.screens.videos

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.playvo.player.domain.model.LibraryPermissionState
import com.playvo.player.domain.model.MediaItemModel
import com.playvo.player.domain.model.SortDirection
import com.playvo.player.domain.model.SortOption
import com.playvo.player.domain.model.UiState
import com.playvo.player.domain.model.VideoViewMode
import com.playvo.player.domain.repository.MediaLibraryRepository
import com.playvo.player.domain.repository.PreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class VideoFilter {
    ALL,
    RECENT,
    HD
}

data class VideosUiData(
    val videos: List<MediaItemModel>,
    val filter: VideoFilter,
    val sortOption: SortOption,
    val sortDirection: SortDirection,
    val viewMode: VideoViewMode = VideoViewMode.GRID
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class VideosViewModel @Inject constructor(
    private val mediaLibraryRepository: MediaLibraryRepository,
    private val preferencesRepository: PreferencesRepository
) : ViewModel() {

    private val _selectedFilter = MutableStateFlow(VideoFilter.ALL)
    val selectedFilter: StateFlow<VideoFilter> = _selectedFilter.asStateFlow()

    private val _permissionState = MutableStateFlow(mediaLibraryRepository.checkPermissionState())
    val permissionState: StateFlow<LibraryPermissionState> = _permissionState.asStateFlow()

    private data class VideosQueryConfig(
        val sortOption: SortOption,
        val sortDirection: SortDirection,
        val filter: VideoFilter,
        val viewMode: VideoViewMode
    )

    val uiState: StateFlow<UiState<VideosUiData>> = combine(
        preferencesRepository.preferences,
        _selectedFilter
    ) { prefs, filter ->
        VideosQueryConfig(
            sortOption = prefs.videoSortOption,
            sortDirection = prefs.videoSortDirection,
            filter = filter,
            viewMode = prefs.videoViewMode
        )
    }
        .flatMapLatest { config ->
            mediaLibraryRepository.observeVideos(config.sortOption, config.sortDirection).mapToUi(
                filter = config.filter,
                sortOption = config.sortOption,
                sortDirection = config.sortDirection,
                viewMode = config.viewMode
            )
        }
        .catch { emit(UiState.Error(it.localizedMessage ?: "Failed to load videos", it)) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = UiState.Loading
        )

    private fun kotlinx.coroutines.flow.Flow<List<MediaItemModel>>.mapToUi(
        filter: VideoFilter,
        sortOption: SortOption,
        sortDirection: SortDirection,
        viewMode: VideoViewMode
    ): kotlinx.coroutines.flow.Flow<UiState<VideosUiData>> =
        kotlinx.coroutines.flow.flow {
            collect { list ->
                val filtered = when (filter) {
                    VideoFilter.ALL -> list
                    VideoFilter.RECENT -> list.sortedByDescending { it.dateAddedSec }.take(25)
                    VideoFilter.HD -> list.filter { it.isHdOrHigher }
                }
                emit(
                    UiState.Success(
                        VideosUiData(
                            videos = filtered,
                            filter = filter,
                            sortOption = sortOption,
                            sortDirection = sortDirection,
                            viewMode = viewMode
                        )
                    )
                )
            }
        }

    fun selectFilter(filter: VideoFilter) {
        _selectedFilter.value = filter
    }

    fun setViewMode(mode: VideoViewMode) {
        viewModelScope.launch {
            preferencesRepository.setVideoViewMode(mode)
        }
    }

    fun setSort(option: SortOption, direction: SortDirection) {
        viewModelScope.launch {
            preferencesRepository.setVideoSort(option, direction)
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
