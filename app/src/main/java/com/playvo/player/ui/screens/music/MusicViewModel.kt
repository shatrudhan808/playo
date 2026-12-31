package com.playvo.player.ui.screens.music

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.playvo.player.domain.model.AlbumModel
import com.playvo.player.domain.model.ArtistModel
import com.playvo.player.domain.model.GenreModel
import com.playvo.player.domain.model.LibraryPermissionState
import com.playvo.player.domain.model.MediaItemModel
import com.playvo.player.domain.model.PlaylistModel
import com.playvo.player.domain.model.SortDirection
import com.playvo.player.domain.model.SortOption
import com.playvo.player.domain.model.UiState
import com.playvo.player.domain.repository.MediaLibraryRepository
import com.playvo.player.domain.repository.PlaylistRepository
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
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class MusicTab(val label: String) {
    SONGS("Songs"),
    ALBUMS("Albums"),
    ARTISTS("Artists"),
    GENRES("Genres"),
    PLAYLISTS("Playlists"),
    SMART("Smart Mix"),
    FAVORITES("Favorites")
}

data class MusicUiData(
    val songs: List<MediaItemModel>,
    val albums: List<AlbumModel>,
    val artists: List<ArtistModel>,
    val genres: List<GenreModel>,
    val playlists: List<PlaylistModel>,
    val favorites: List<MediaItemModel>,
    val sortOption: SortOption,
    val sortDirection: SortDirection
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class MusicViewModel @Inject constructor(
    private val mediaLibraryRepository: MediaLibraryRepository,
    private val playlistRepository: PlaylistRepository,
    private val preferencesRepository: PreferencesRepository
) : ViewModel() {

    private val _selectedTab = MutableStateFlow(MusicTab.SONGS)
    val selectedTab: StateFlow<MusicTab> = _selectedTab.asStateFlow()

    private val _permissionState = MutableStateFlow(mediaLibraryRepository.checkPermissionState())
    val permissionState: StateFlow<LibraryPermissionState> = _permissionState.asStateFlow()

    private val _selectedMediaIds = MutableStateFlow<Set<String>>(emptySet())
    val selectedMediaIds: StateFlow<Set<String>> = _selectedMediaIds.asStateFlow()

    val uiState: StateFlow<UiState<MusicUiData>> = preferencesRepository.preferences
        .flatMapLatest { prefs ->
            combine(
                mediaLibraryRepository.observeAudio(prefs.sortOption, prefs.sortDirection),
                mediaLibraryRepository.observeAlbums(),
                mediaLibraryRepository.observeArtists(),
                mediaLibraryRepository.observeGenres(),
                playlistRepository.observePlaylists(),
                mediaLibraryRepository.observeFavorites()
            ) { values ->
                @Suppress("UNCHECKED_CAST")
                val songs = values[0] as List<MediaItemModel>
                @Suppress("UNCHECKED_CAST")
                val albums = values[1] as List<AlbumModel>
                @Suppress("UNCHECKED_CAST")
                val artists = values[2] as List<ArtistModel>
                @Suppress("UNCHECKED_CAST")
                val genres = values[3] as List<GenreModel>
                @Suppress("UNCHECKED_CAST")
                val playlists = values[4] as List<PlaylistModel>
                @Suppress("UNCHECKED_CAST")
                val favorites = values[5] as List<MediaItemModel>
                UiState.Success(
                    MusicUiData(
                        songs = songs,
                        albums = albums,
                        artists = artists,
                        genres = genres,
                        playlists = playlists,
                        favorites = favorites,
                        sortOption = prefs.sortOption,
                        sortDirection = prefs.sortDirection
                    )
                ) as UiState<MusicUiData>
            }
        }
        .catch { emit(UiState.Error(it.localizedMessage ?: "Failed to load music library", it)) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = UiState.Loading
        )

    fun selectTab(tab: MusicTab) {
        _selectedTab.value = tab
        if (tab != MusicTab.SONGS) clearSelection()
    }

    fun toggleSelection(mediaId: String) {
        _selectedMediaIds.update { set ->
            if (mediaId in set) set - mediaId else set + mediaId
        }
    }

    fun selectAllSongs(songs: List<MediaItemModel>) {
        _selectedMediaIds.value = songs.map { it.id }.toSet()
    }

    fun clearSelection() {
        _selectedMediaIds.value = emptySet()
    }

    fun setFavoritesBatch(favorite: Boolean) {
        val ids = _selectedMediaIds.value.toList()
        if (ids.isEmpty()) return
        viewModelScope.launch {
            mediaLibraryRepository.setFavoritesBatch(ids, favorite)
            clearSelection()
        }
    }

    fun setSort(option: SortOption, direction: SortDirection) {
        viewModelScope.launch { preferencesRepository.setSort(option, direction) }
    }

    fun createPlaylist(name: String, description: String = "") {
        val clean = name.trim()
        if (clean.isBlank()) return
        viewModelScope.launch { playlistRepository.createPlaylist(clean, description) }
    }

    fun deletePlaylist(playlistId: Long) {
        viewModelScope.launch { playlistRepository.deletePlaylist(playlistId) }
    }

    fun refreshAndScan() {
        _permissionState.value = mediaLibraryRepository.checkPermissionState()
        viewModelScope.launch { mediaLibraryRepository.scanLibrary() }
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
