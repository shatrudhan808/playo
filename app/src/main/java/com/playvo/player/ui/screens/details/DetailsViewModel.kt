package com.playvo.player.ui.screens.details

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.playvo.player.domain.model.HistoryEntryModel
import com.playvo.player.domain.model.MediaItemModel
import com.playvo.player.domain.model.PlaylistModel
import com.playvo.player.domain.model.SmartPlaylistType
import com.playvo.player.domain.repository.MediaLibraryRepository
import com.playvo.player.domain.repository.PlaybackHistoryRepository
import com.playvo.player.domain.repository.PlaylistRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class DetailsViewModel @Inject constructor(
    private val mediaLibraryRepository: MediaLibraryRepository,
    private val playlistRepository: PlaylistRepository,
    private val historyRepository: PlaybackHistoryRepository
) : ViewModel() {

    val favorites: StateFlow<List<MediaItemModel>> = mediaLibraryRepository.observeFavorites()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val playlists: StateFlow<List<PlaylistModel>> = playlistRepository.observePlaylists()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val history: StateFlow<List<HistoryEntryModel>> = historyRepository.observeHistory()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun albumTracks(albumId: Long): Flow<List<MediaItemModel>> =
        mediaLibraryRepository.observeAlbumTracks(albumId)

    fun artistTracks(artistName: String): Flow<List<MediaItemModel>> =
        mediaLibraryRepository.observeArtistTracks(artistName)

    fun genreTracks(genreName: String): Flow<List<MediaItemModel>> =
        mediaLibraryRepository.observeGenreTracks(genreName)

    fun folderMedia(folderPath: String): Flow<List<MediaItemModel>> =
        mediaLibraryRepository.observeFolderMedia(folderPath)

    fun smartPlaylistTracks(type: SmartPlaylistType): Flow<List<MediaItemModel>> =
        mediaLibraryRepository.observeSmartPlaylist(type)

    fun playlistMedia(playlistId: Long): Flow<List<MediaItemModel>> =
        playlistRepository.observePlaylistMedia(playlistId)

    fun createPlaylist(name: String) {
        if (name.isBlank()) return
        viewModelScope.launch { playlistRepository.createPlaylist(name.trim()) }
    }

    fun renamePlaylist(playlistId: Long, newName: String) {
        if (newName.isBlank()) return
        viewModelScope.launch { playlistRepository.renamePlaylist(playlistId, newName.trim()) }
    }

    fun reorderPlaylistTrack(playlistId: Long, fromIndex: Int, toIndex: Int) {
        viewModelScope.launch { playlistRepository.reorderPlaylistTrack(playlistId, fromIndex, toIndex) }
    }

    fun deletePlaylist(playlistId: Long) {
        viewModelScope.launch { playlistRepository.deletePlaylist(playlistId) }
    }

    fun removeFromPlaylist(playlistId: Long, mediaId: String) {
        viewModelScope.launch { playlistRepository.removeMediaFromPlaylist(playlistId, mediaId) }
    }

    fun clearHistory() {
        viewModelScope.launch { historyRepository.clearHistory() }
    }
}
