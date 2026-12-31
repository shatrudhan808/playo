package com.playvo.player.ui.screens.ai

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.playvo.player.domain.model.AiConversationModel
import com.playvo.player.domain.model.AiMessageModel
import com.playvo.player.domain.model.AiProviderMode
import com.playvo.player.domain.model.AiSummaryResult
import com.playvo.player.domain.model.MediaItemModel
import com.playvo.player.domain.repository.AiChatRepository
import com.playvo.player.domain.repository.AiStreamUpdate
import com.playvo.player.domain.repository.AiSummaryRepository
import com.playvo.player.domain.repository.MediaLibraryRepository
import com.playvo.player.domain.repository.PreferencesRepository
import com.playvo.player.player.PlayerController
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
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
class AiAssistantViewModel @Inject constructor(
    private val aiChatRepository: AiChatRepository,
    private val aiSummaryRepository: AiSummaryRepository,
    private val mediaLibraryRepository: MediaLibraryRepository,
    private val preferencesRepository: PreferencesRepository,
    private val playerController: PlayerController
) : ViewModel() {

    val conversations: StateFlow<List<AiConversationModel>> =
        aiChatRepository.observeConversations()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val allMedia: StateFlow<List<MediaItemModel>> =
        mediaLibraryRepository.observeAllMedia()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val aiCloudConsentGranted: StateFlow<Boolean> = preferencesRepository.preferences
        .map { it.aiCloudConsentGranted }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val preferredMode: StateFlow<AiProviderMode> = preferencesRepository.preferences
        .map { it.aiPreferredMode }
        .stateIn(viewModelScope, SharingStarted.Eagerly, AiProviderMode.AUTO)

    private val activeConversationId = MutableStateFlow(0L)

    val activeMessages: StateFlow<List<AiMessageModel>> = activeConversationId
        .flatMapLatest { id ->
            if (id <= 0L) flowOf(emptyList()) else aiChatRepository.observeMessages(id)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _streamingPartial = MutableStateFlow<String?>(null)
    val streamingPartial: StateFlow<String?> = _streamingPartial.asStateFlow()

    private val _streamingSourceLabel = MutableStateFlow<String?>(null)
    val streamingSourceLabel: StateFlow<String?> = _streamingSourceLabel.asStateFlow()

    private val _isSending = MutableStateFlow(false)
    val isSending: StateFlow<Boolean> = _isSending.asStateFlow()

    private val _showConsentDialog = MutableStateFlow(false)
    val showConsentDialog: StateFlow<Boolean> = _showConsentDialog.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _exportedText = MutableStateFlow<String?>(null)
    val exportedText: StateFlow<String?> = _exportedText.asStateFlow()

    private val _summaryLoading = MutableStateFlow(false)
    val summaryLoading: StateFlow<Boolean> = _summaryLoading.asStateFlow()

    private val _summaryResult = MutableStateFlow<AiSummaryResult?>(null)
    val summaryResult: StateFlow<AiSummaryResult?> = _summaryResult.asStateFlow()

    private val _summaryError = MutableStateFlow<String?>(null)
    val summaryError: StateFlow<String?> = _summaryError.asStateFlow()

    private var pendingPromptAfterConsent: String? = null
    private var streamJob: Job? = null

    fun selectOrCreateConversation(conversationId: Long, linkedMediaId: String?, onReady: (Long) -> Unit = {}) {
        viewModelScope.launch {
            if (conversationId > 0L) {
                activeConversationId.value = conversationId
                onReady(conversationId)
            } else {
                val mediaTitle = linkedMediaId?.let { mediaLibraryRepository.getMediaById(it)?.title }
                val title = if (mediaTitle != null) "Notes: $mediaTitle" else "Playo Assistant Chat"
                val id = aiChatRepository.createConversation(
                    title = title,
                    linkedMediaId = linkedMediaId,
                    mode = preferredMode.value
                )
                activeConversationId.value = id
                onReady(id)
            }
        }
    }

    fun startNewConversation(linkedMediaId: String? = null, onCreated: (Long) -> Unit) {
        viewModelScope.launch {
            val mediaTitle = linkedMediaId?.let { mediaLibraryRepository.getMediaById(it)?.title }
            val title = if (mediaTitle != null) "Chat: ${mediaTitle.take(28)}" else "New AI Session"
            val id = aiChatRepository.createConversation(
                title = title,
                linkedMediaId = linkedMediaId,
                mode = preferredMode.value
            )
            activeConversationId.value = id
            onCreated(id)
        }
    }

    fun renameConversation(id: Long, newTitle: String) {
        viewModelScope.launch { aiChatRepository.renameConversation(id, newTitle) }
    }

    fun updateLinkedMedia(id: Long, mediaId: String?) {
        viewModelScope.launch { aiChatRepository.updateLinkedMedia(id, mediaId) }
    }

    fun deleteConversation(id: Long) {
        viewModelScope.launch {
            aiChatRepository.deleteConversation(id)
            if (activeConversationId.value == id) activeConversationId.value = 0L
        }
    }

    fun clearAllConversations() {
        viewModelScope.launch {
            aiChatRepository.clearAllConversations()
            activeConversationId.value = 0L
        }
    }

    fun setPreferredMode(mode: AiProviderMode) {
        viewModelScope.launch { preferencesRepository.setAiPreferredMode(mode) }
    }

    fun grantCloudConsentAndResume() {
        viewModelScope.launch {
            preferencesRepository.setAiCloudConsentGranted(true)
            _showConsentDialog.value = false
            val retry = pendingPromptAfterConsent
            pendingPromptAfterConsent = null
            if (!retry.isNullOrBlank()) {
                val convId = activeConversationId.value
                if (convId > 0L) {
                    executePrompt(
                        conversationId = convId,
                        prompt = retry,
                        mode = AiProviderMode.GEMINI_CLOUD
                    )
                }
            }
        }
    }

    fun dismissConsentDialogUseLocal() {
        viewModelScope.launch {
            preferencesRepository.setAiPreferredMode(AiProviderMode.LOCAL_DETERMINISTIC)
            _showConsentDialog.value = false
            val retry = pendingPromptAfterConsent
            pendingPromptAfterConsent = null
            if (!retry.isNullOrBlank()) {
                val convId = activeConversationId.value
                if (convId > 0L) {
                    executePrompt(
                        conversationId = convId,
                        prompt = retry,
                        mode = AiProviderMode.LOCAL_DETERMINISTIC
                    )
                }
            }
        }
    }

    fun dismissConsentDialog() {
        _showConsentDialog.value = false
        pendingPromptAfterConsent = null
    }

    fun sendPrompt(prompt: String) {
        val convId = activeConversationId.value
        if (convId <= 0L) return
        val mode = preferredMode.value
        if (mode == AiProviderMode.GEMINI_CLOUD && !aiCloudConsentGranted.value) {
            pendingPromptAfterConsent = prompt
            _showConsentDialog.value = true
            return
        }
        executePrompt(conversationId = convId, prompt = prompt, mode = mode)
    }

    private fun executePrompt(
        conversationId: Long,
        prompt: String,
        mode: AiProviderMode
    ) {
        streamJob?.cancel()
        streamJob = viewModelScope.launch {
            _isSending.value = true
            _errorMessage.value = null
            _streamingPartial.value = ""
            val playbackPos = playerController.playbackState.value.positionMs
            aiChatRepository.sendUserPromptStreaming(
                conversationId = conversationId,
                prompt = prompt,
                requestedMode = mode,
                playbackPositionMs = playbackPos
            ).collect { update ->
                when (update) {
                    is AiStreamUpdate.Partial -> {
                        _streamingPartial.value = update.text
                        _streamingSourceLabel.value = update.sourceLabel
                    }
                    is AiStreamUpdate.Completed -> {
                        _streamingPartial.value = null
                        _streamingSourceLabel.value = null
                        _isSending.value = false
                    }
                    is AiStreamUpdate.Failed -> {
                        _streamingPartial.value = null
                        _streamingSourceLabel.value = null
                        _isSending.value = false
                        if (update.requiresConsent) {
                            pendingPromptAfterConsent = prompt
                            _showConsentDialog.value = true
                        } else {
                            _errorMessage.value = update.errorMessage
                        }
                    }
                }
            }
            _isSending.value = false
        }
    }

    fun exportActiveConversation() {
        val convId = activeConversationId.value
        if (convId <= 0L) return
        viewModelScope.launch {
            _exportedText.value = aiChatRepository.exportConversationText(convId)
        }
    }

    fun clearExportedText() {
        _exportedText.value = null
    }

    fun clearError() {
        _errorMessage.value = null
    }

    fun loadSummary(mediaId: String, modeOverride: AiProviderMode? = null) {
        if (mediaId.isBlank()) return
        val effectiveMode = modeOverride ?: preferredMode.value
        viewModelScope.launch {
            _summaryLoading.value = true
            _summaryError.value = null
            aiSummaryRepository.generateSummary(
                mediaId = mediaId,
                requestedMode = effectiveMode,
                playbackPositionMs = playerController.playbackState.value.positionMs
            ).fold(
                onSuccess = { _summaryResult.value = it },
                onFailure = { _summaryError.value = it.localizedMessage ?: "Summary failed" }
            )
            _summaryLoading.value = false
        }
    }
}
