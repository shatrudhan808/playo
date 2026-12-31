package com.playvo.player.ui.screens.learning

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.Player
import com.playvo.player.domain.model.ChapterMarkerModel
import com.playvo.player.domain.model.FlashcardModel
import com.playvo.player.domain.model.LearningDashboardStats
import com.playvo.player.domain.model.LearningNoteModel
import com.playvo.player.domain.model.MediaItemModel
import com.playvo.player.domain.model.PlaybackBookmarkModel
import com.playvo.player.domain.model.PlaybackState
import com.playvo.player.domain.model.QuizModel
import com.playvo.player.domain.model.TranscriptModel
import com.playvo.player.domain.repository.BookmarkRepository
import com.playvo.player.domain.repository.LearningRepository
import com.playvo.player.domain.repository.MediaLibraryRepository
import com.playvo.player.domain.repository.PreferencesRepository
import com.playvo.player.domain.repository.TranscriptRepository
import com.playvo.player.player.PlayerController
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class WatchAndLearnViewModel @Inject constructor(
    private val mediaLibraryRepository: MediaLibraryRepository,
    private val transcriptRepository: TranscriptRepository,
    private val learningRepository: LearningRepository,
    private val bookmarkRepository: BookmarkRepository,
    private val preferencesRepository: PreferencesRepository,
    private val playerController: PlayerController
) : ViewModel() {

    private val selectedMediaId = MutableStateFlow("")

    val playbackState: StateFlow<PlaybackState> = playerController.playbackState
    val player: StateFlow<Player?> = playerController.player

    val cloudConsentGranted: StateFlow<Boolean> = preferencesRepository.preferences
        .map { it.aiCloudConsentGranted }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val activeMedia: StateFlow<MediaItemModel?> = selectedMediaId
        .flatMapLatest { id ->
            if (id.isBlank()) flowOf(null)
            else mediaLibraryRepository.observeAllMedia().map { list -> list.firstOrNull { it.id == id } }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val transcript: StateFlow<TranscriptModel?> = selectedMediaId
        .flatMapLatest { id -> if (id.isBlank()) flowOf(null) else transcriptRepository.observeTranscript(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val chapters: StateFlow<List<ChapterMarkerModel>> = transcript
        .map { t -> if (t == null) emptyList() else transcriptRepository.extractChapters(t) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val mediaNotes: StateFlow<List<LearningNoteModel>> = selectedMediaId
        .flatMapLatest { id -> if (id.isBlank()) flowOf(emptyList()) else learningRepository.observeNotesForMedia(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _noteSearchQuery = MutableStateFlow("")
    val noteSearchQuery: StateFlow<String> = _noteSearchQuery.asStateFlow()

    val allNotes: StateFlow<List<LearningNoteModel>> = _noteSearchQuery
        .flatMapLatest { query -> learningRepository.observeAllNotes(query) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val mediaBookmarks: StateFlow<List<PlaybackBookmarkModel>> = selectedMediaId
        .flatMapLatest { id -> if (id.isBlank()) flowOf(emptyList()) else bookmarkRepository.observeBookmarksForMedia(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val mediaFlashcards: StateFlow<List<FlashcardModel>> = selectedMediaId
        .flatMapLatest { id -> if (id.isBlank()) flowOf(emptyList()) else learningRepository.observeFlashcardsForMedia(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val latestQuiz: StateFlow<QuizModel?> = selectedMediaId
        .flatMapLatest { id -> if (id.isBlank()) flowOf(null) else learningRepository.observeLatestQuiz(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val dashboardStats: StateFlow<LearningDashboardStats> = learningRepository.observeDashboardStats()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LearningDashboardStats())

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _exportedMarkdown = MutableStateFlow<String?>(null)
    val exportedMarkdown: StateFlow<String?> = _exportedMarkdown.asStateFlow()

    init {
        viewModelScope.launch {
            while (true) {
                delay(5_000L)
                val targetId = selectedMediaId.value
                val state = playerController.playbackState.value
                if (targetId.isNotBlank() && state.currentItem?.id == targetId && state.isPlaying) {
                    learningRepository.recordLearningProgress(
                        mediaId = targetId,
                        watchedDeltaMs = 5_000L,
                        lastTimestampMs = state.positionMs,
                        totalDurationMs = state.durationMs
                    )
                }
            }
        }
    }

    fun selectMedia(mediaId: String, autoPlayIfDifferent: Boolean = false, initialSeekMs: Long = 0L) {
        if (mediaId.isBlank()) return
        selectedMediaId.value = mediaId
        viewModelScope.launch {
            val item = mediaLibraryRepository.getMediaById(mediaId) ?: return@launch
            if (autoPlayIfDifferent && playerController.playbackState.value.currentItem?.id != mediaId) {
                playerController.playMedia(item, listOf(item))
                if (initialSeekMs > 0L) {
                    playerController.seekTo(initialSeekMs)
                }
            } else if (initialSeekMs > 0L && playerController.playbackState.value.currentItem?.id == mediaId) {
                playerController.seekTo(initialSeekMs)
            }
            learningRepository.recordLearningProgress(
                mediaId = mediaId,
                watchedDeltaMs = 0L,
                lastTimestampMs = initialSeekMs,
                totalDurationMs = item.durationMs
            )
        }
    }

    fun seekTo(ms: Long) {
        playerController.seekTo(ms.coerceAtLeast(0L))
    }

    fun togglePlayPause() = playerController.togglePlayPause()

    fun setPlaybackSpeed(speed: Float) = playerController.setPlaybackSpeed(speed)

    fun saveTranscriptText(mediaId: String, rawText: String) {
        if (rawText.isBlank()) return
        viewModelScope.launch {
            transcriptRepository.saveTranscript(mediaId, rawText, "Manual Entry")
            _statusMessage.value = "Transcript saved"
        }
    }

    fun importTranscriptUri(mediaId: String, uri: Uri) {
        viewModelScope.launch {
            transcriptRepository.importTranscriptFromUri(mediaId, uri).fold(
                onSuccess = { _statusMessage.value = "Imported ${it.lines.size} transcript line(s)" },
                onFailure = { _statusMessage.value = it.localizedMessage ?: "Failed to import transcript" }
            )
        }
    }

    fun deleteTranscript(mediaId: String) {
        viewModelScope.launch {
            transcriptRepository.deleteTranscript(mediaId)
            _statusMessage.value = "Transcript removed"
        }
    }

    fun saveNote(
        id: Long = 0L,
        mediaId: String,
        timestampMs: Long,
        title: String,
        content: String,
        tagsInput: String
    ) {
        val targetId = mediaId.ifBlank { selectedMediaId.value }
        if (targetId.isBlank() || content.isBlank()) return
        val tags = tagsInput.split(',').map { it.trim() }.filter { it.isNotEmpty() }
        viewModelScope.launch {
            learningRepository.upsertNote(
                LearningNoteModel(
                    id = id,
                    mediaId = targetId,
                    timestampMs = timestampMs,
                    title = title.ifBlank { "Study Note" },
                    content = content,
                    tags = tags
                )
            )
            _statusMessage.value = "Note saved"
        }
    }

    fun deleteNote(noteId: Long) {
        viewModelScope.launch {
            learningRepository.deleteNote(noteId)
            _statusMessage.value = "Note deleted"
        }
    }

    fun addBookmarkAtCurrentPosition(title: String) {
        val id = selectedMediaId.value.ifBlank { return }
        val pos = playerController.playbackState.value.positionMs
        viewModelScope.launch {
            bookmarkRepository.addBookmark(id, pos, title.ifBlank { "Learning Bookmark" }, "")
            _statusMessage.value = "Bookmark saved"
        }
    }

    fun deleteBookmark(bookmarkId: Long) {
        viewModelScope.launch { bookmarkRepository.deleteBookmark(bookmarkId) }
    }

    fun setNoteSearchQuery(query: String) {
        _noteSearchQuery.value = query
    }

    fun exportNotes(mediaId: String?) {
        viewModelScope.launch {
            _exportedMarkdown.value = learningRepository.exportNotesAsMarkdown(mediaId)
        }
    }

    fun clearExportedMarkdown() {
        _exportedMarkdown.value = null
    }

    fun generateFlashcards(mediaId: String, useCloudAi: Boolean) {
        viewModelScope.launch {
            _isBusy.value = true
            learningRepository.generateAndSaveFlashcards(mediaId, useCloudAi).fold(
                onSuccess = { _statusMessage.value = "Generated ${it.size} flashcards" },
                onFailure = { _statusMessage.value = it.localizedMessage ?: "Flashcard generation failed" }
            )
            _isBusy.value = false
        }
    }

    fun toggleFlashcardMastered(cardId: Long, mastered: Boolean) {
        viewModelScope.launch { learningRepository.toggleFlashcardMastered(cardId, mastered) }
    }

    fun generateQuiz(mediaId: String, useCloudAi: Boolean) {
        viewModelScope.launch {
            _isBusy.value = true
            learningRepository.generateAndSaveQuiz(mediaId, useCloudAi).fold(
                onSuccess = { _statusMessage.value = "Generated quiz with ${it.questions.size} questions" },
                onFailure = { _statusMessage.value = it.localizedMessage ?: "Quiz generation failed" }
            )
            _isBusy.value = false
        }
    }

    fun recordQuizScore(quizId: Long, score: Int) {
        viewModelScope.launch { learningRepository.saveQuizScore(quizId, score) }
    }

    fun consumeMessage() {
        _statusMessage.value = null
    }
}
