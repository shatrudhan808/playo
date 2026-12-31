package com.playvo.player.ui.screens.timeline

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.playvo.player.domain.model.PlaybackBookmarkModel
import com.playvo.player.domain.model.PlaybackState
import com.playvo.player.domain.repository.BookmarkRepository
import com.playvo.player.player.PlayerController
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class SmartTimelineViewModel @Inject constructor(
    private val playerController: PlayerController,
    private val bookmarkRepository: BookmarkRepository
) : ViewModel() {

    val playbackState: StateFlow<PlaybackState> = playerController.playbackState

    val bookmarks: StateFlow<List<PlaybackBookmarkModel>> = playbackState
        .map { it.currentItem?.id }
        .distinctUntilChanged()
        .flatMapLatest { mediaId ->
            if (mediaId == null) flowOf(emptyList())
            else bookmarkRepository.observeBookmarksForMedia(mediaId)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun addBookmarkAtCurrentPosition(title: String, notes: String) {
        val state = playbackState.value
        val item = state.currentItem ?: return
        viewModelScope.launch {
            bookmarkRepository.addBookmark(
                mediaId = item.id,
                timestampMs = state.positionMs,
                title = title,
                notes = notes
            )
        }
    }

    fun updateBookmark(bookmark: PlaybackBookmarkModel) {
        viewModelScope.launch { bookmarkRepository.updateBookmark(bookmark) }
    }

    fun deleteBookmark(bookmarkId: Long) {
        viewModelScope.launch { bookmarkRepository.deleteBookmark(bookmarkId) }
    }

    fun jumpToBookmark(timestampMs: Long) {
        playerController.jumpToBookmark(timestampMs)
    }
}
