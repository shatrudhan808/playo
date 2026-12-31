package com.playvo.player.data.repository

import com.playvo.player.ai.AiMediaContextProvider
import com.playvo.player.ai.AiProviderException
import com.playvo.player.ai.FirebaseAiProvider
import com.playvo.player.ai.LocalDeterministicAiProvider
import com.playvo.player.data.local.dao.AiDao
import com.playvo.player.data.local.dao.HistoryDao
import com.playvo.player.data.local.dao.LearningDao
import com.playvo.player.data.local.dao.MediaDao
import com.playvo.player.data.local.dao.PlaybackBookmarkDao
import com.playvo.player.data.local.entity.AiConversationEntity
import com.playvo.player.data.local.entity.AiMessageEntity
import com.playvo.player.domain.model.AiConversationModel
import com.playvo.player.domain.model.AiMediaContext
import com.playvo.player.domain.model.AiMessageModel
import com.playvo.player.domain.model.AiMessageRole
import com.playvo.player.domain.model.AiProviderMode
import com.playvo.player.domain.model.AiSummaryResult
import com.playvo.player.domain.repository.AiChatRepository
import com.playvo.player.domain.repository.AiStreamUpdate
import com.playvo.player.domain.repository.AiSummaryRepository
import com.playvo.player.domain.repository.PreferencesRepository
import com.playvo.player.util.TranscriptParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AiMediaContextProviderImpl @Inject constructor(
    private val mediaDao: MediaDao,
    private val learningDao: LearningDao,
    private val bookmarkDao: PlaybackBookmarkDao,
    private val historyDao: HistoryDao
) : AiMediaContextProvider {
    // Strictly excludes Private Vault DAO/directory so encrypted private media never leaks into AI context.
    override suspend fun buildContext(mediaId: String?, playbackPositionMs: Long): AiMediaContext {
        val mediaItem = if (!mediaId.isNullOrBlank()) {
            mediaDao.getById(mediaId)?.toDomain()
        } else {
            null
        }
        val transcript = if (mediaItem != null) {
            learningDao.getTranscript(mediaItem.id)?.let {
                TranscriptParser.parse(it.rawText, mediaItem.durationMs)
            }.orEmpty()
        } else {
            emptyList()
        }
        val notes = if (mediaItem != null) {
            learningDao.observeNotesForMedia(mediaItem.id).first().map { it.toDomain(mediaItem.title) }
        } else {
            emptyList()
        }
        val bookmarks = if (mediaItem != null) {
            bookmarkDao.observeBookmarksForMedia(mediaItem.id).first().map { it.toDomain() }
        } else {
            emptyList()
        }
        val recentTitles = historyDao.observeRecentHistory().first()
            .take(6)
            .map { it.media.title }

        return AiMediaContext(
            mediaItem = mediaItem,
            playbackPositionMs = playbackPositionMs,
            transcriptLines = transcript,
            bookmarks = bookmarks,
            notes = notes,
            recentMediaTitles = recentTitles
        )
    }
}

@Singleton
class AiChatRepositoryImpl @Inject constructor(
    private val aiDao: AiDao,
    private val mediaDao: MediaDao,
    private val contextProvider: AiMediaContextProvider,
    private val firebaseAiProvider: FirebaseAiProvider,
    private val localAiProvider: LocalDeterministicAiProvider,
    private val preferencesRepository: PreferencesRepository
) : AiChatRepository {

    override fun observeConversations(): Flow<List<AiConversationModel>> =
        combine(
            aiDao.observeConversations(),
            mediaDao.observeAllMedia()
        ) { conversations, media ->
            val mediaTitles = media.associate { it.id to it.title }
            conversations.map { entity ->
                entity.toDomain(linkedTitle = entity.linkedMediaId?.let { mediaTitles[it] })
            }
        }

    override fun observeMessages(conversationId: Long): Flow<List<AiMessageModel>> =
        aiDao.observeMessages(conversationId).map { list -> list.map { it.toDomain() } }

    override suspend fun createConversation(
        title: String,
        linkedMediaId: String?,
        mode: AiProviderMode
    ): Long {
        val cleanTitle = title.trim().ifBlank { "Playo AI Session" }
        return aiDao.upsertConversation(
            AiConversationEntity(
                title = cleanTitle,
                linkedMediaId = linkedMediaId,
                providerMode = mode.name
            )
        )
    }

    override suspend fun renameConversation(conversationId: Long, title: String) {
        val clean = title.trim()
        if (clean.isNotEmpty()) {
            aiDao.renameConversation(conversationId, clean)
        }
    }

    override suspend fun updateLinkedMedia(conversationId: Long, mediaId: String?) {
        aiDao.updateLinkedMedia(conversationId, mediaId)
    }

    override suspend fun deleteConversation(conversationId: Long) {
        aiDao.deleteConversation(conversationId)
    }

    override suspend fun clearAllConversations() {
        aiDao.clearAllConversations()
    }

    override suspend fun exportConversationText(conversationId: Long): String {
        val conv = aiDao.getConversation(conversationId)
        val messages = aiDao.getMessagesSnapshot(conversationId)
        return buildString {
            appendLine("# ${conv?.title ?: "Playo AI Conversation"}")
            appendLine()
            messages.forEach { msg ->
                appendLine("[${msg.role}] (${msg.contextSourceLabel})")
                appendLine(msg.content)
                appendLine()
            }
        }.trim()
    }

    override fun sendUserPromptStreaming(
        conversationId: Long,
        prompt: String,
        requestedMode: AiProviderMode,
        playbackPositionMs: Long
    ): Flow<AiStreamUpdate> = flow {
        val trimmed = prompt.trim()
        if (trimmed.isEmpty()) {
            emit(AiStreamUpdate.Failed("Please enter a prompt first."))
            return@flow
        }

        val prefs = preferencesRepository.preferences.first()
        val useCloud: Boolean = when (requestedMode) {
            AiProviderMode.GEMINI_CLOUD -> {
                if (!prefs.aiCloudConsentGranted) {
                    emit(
                        AiStreamUpdate.Failed(
                            errorMessage = "Cloud AI consent is required before sending media metadata or transcripts to Gemini.",
                            requiresConsent = true
                        )
                    )
                    return@flow
                }
                true
            }
            AiProviderMode.LOCAL_DETERMINISTIC -> false
            AiProviderMode.AUTO -> prefs.aiCloudConsentGranted
        }

        val conversation = aiDao.getConversation(conversationId)
        val priorHistory = aiDao.getMessagesSnapshot(conversationId).map { it.toDomain() }
        val context = contextProvider.buildContext(conversation?.linkedMediaId, playbackPositionMs)
        val sourceLabel = if (useCloud) {
            "Gemini Cloud (${context.summaryOfSources})"
        } else {
            "On-Device Local (${context.summaryOfSources})"
        }

        // Persist user prompt immediately
        aiDao.insertMessage(
            AiMessageEntity(
                conversationId = conversationId,
                role = AiMessageRole.USER.name,
                content = trimmed,
                contextSourceLabel = context.summaryOfSources
            )
        )
        aiDao.touchConversation(conversationId)

        val provider = if (useCloud) firebaseAiProvider else localAiProvider
        var latestReply = ""
        try {
            provider.streamChatReply(priorHistory, trimmed, context).collect { partial ->
                latestReply = partial
                emit(AiStreamUpdate.Partial(partial, sourceLabel))
            }
            if (latestReply.isBlank()) {
                throw AiProviderException("AI provider returned an empty reply.")
            }
            val msgEntity = AiMessageEntity(
                conversationId = conversationId,
                role = AiMessageRole.ASSISTANT.name,
                content = latestReply,
                contextSourceLabel = sourceLabel,
                isError = false
            )
            val savedId = aiDao.insertMessage(msgEntity)
            aiDao.touchConversation(conversationId)
            emit(AiStreamUpdate.Completed(msgEntity.copy(id = savedId).toDomain()))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val errorText = e.localizedMessage ?: "AI request failed."
            aiDao.insertMessage(
                AiMessageEntity(
                    conversationId = conversationId,
                    role = AiMessageRole.ASSISTANT.name,
                    content = errorText,
                    contextSourceLabel = sourceLabel,
                    isError = true
                )
            )
            emit(AiStreamUpdate.Failed(errorText))
        }
    }
}

@Singleton
class AiSummaryRepositoryImpl @Inject constructor(
    private val contextProvider: AiMediaContextProvider,
    private val firebaseAiProvider: FirebaseAiProvider,
    private val localAiProvider: LocalDeterministicAiProvider,
    private val preferencesRepository: PreferencesRepository
) : AiSummaryRepository {

    override suspend fun buildMediaContext(mediaId: String?, playbackPositionMs: Long): AiMediaContext =
        contextProvider.buildContext(mediaId, playbackPositionMs)

    override suspend fun generateSummary(
        mediaId: String,
        requestedMode: AiProviderMode,
        playbackPositionMs: Long
    ): Result<AiSummaryResult> = runCatching {
        val prefs = preferencesRepository.preferences.first()
        val useCloud = when (requestedMode) {
            AiProviderMode.GEMINI_CLOUD -> {
                if (!prefs.aiCloudConsentGranted) {
                    error("Cloud AI consent is required to summarize with Gemini.")
                }
                true
            }
            AiProviderMode.LOCAL_DETERMINISTIC -> false
            AiProviderMode.AUTO -> prefs.aiCloudConsentGranted
        }
        val context = contextProvider.buildContext(mediaId, playbackPositionMs)
        val provider = if (useCloud) firebaseAiProvider else localAiProvider
        provider.generateSummary(context)
    }
}
