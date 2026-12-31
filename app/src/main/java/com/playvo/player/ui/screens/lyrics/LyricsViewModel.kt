package com.playvo.player.ui.screens.lyrics

import android.content.Intent
import android.net.Uri
import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.playvo.player.domain.model.LyricsModel
import com.playvo.player.domain.model.MediaItemModel
import com.playvo.player.domain.model.PlaybackState
import com.playvo.player.domain.repository.LyricsRepository
import com.playvo.player.player.PlayerController
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class LyricsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val playerController: PlayerController,
    private val lyricsRepository: LyricsRepository
) : ViewModel() {

    val playbackState: StateFlow<PlaybackState> = playerController.playbackState

    val lyrics: StateFlow<LyricsModel?> = playbackState
        .map { it.currentItem?.id }
        .distinctUntilChanged()
        .flatMapLatest { mediaId ->
            if (mediaId == null) flowOf(null) else lyricsRepository.observeLyrics(mediaId)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    init {
        viewModelScope.launch {
            playbackState
                .map { it.currentItem }
                .distinctUntilChanged { a, b -> a?.id == b?.id }
                .collect { item ->
                    if (item != null) {
                        lyricsRepository.resolveLyrics(item)
                    }
                }
        }
    }

    fun seekToTimestamp(timestampMs: Long) {
        playerController.seekTo(timestampMs)
    }

    fun importLyricsUri(uri: Uri) {
        val currentId = playbackState.value.currentItem?.id ?: return
        try {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        } catch (_: SecurityException) {
            // Session URI read permission still valid
        }
        viewModelScope.launch {
            lyricsRepository.importLyricsFromUri(currentId, uri).fold(
                onSuccess = { _statusMessage.value = "Loaded ${it.lines.size} lyric line(s)" },
                onFailure = { _statusMessage.value = it.localizedMessage ?: "Unable to read lyrics file" }
            )
        }
    }

    fun saveManualLyrics(rawText: String) {
        val currentId = playbackState.value.currentItem?.id ?: return
        if (rawText.isBlank()) return
        viewModelScope.launch {
            val saved = lyricsRepository.saveLyricsText(currentId, rawText, "Manual")
            _statusMessage.value = "Saved ${saved.lines.size} lyric line(s)"
        }
    }

    fun clearLyrics() {
        val currentId = playbackState.value.currentItem?.id ?: return
        viewModelScope.launch {
            lyricsRepository.clearLyrics(currentId)
            _statusMessage.value = "Cleared cached lyrics"
        }
    }

    fun resolveForItem(item: MediaItemModel) {
        viewModelScope.launch { lyricsRepository.resolveLyrics(item) }
    }

    fun consumeMessage() {
        _statusMessage.value = null
    }
}
