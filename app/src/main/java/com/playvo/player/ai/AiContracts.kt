package com.playvo.player.ai

import com.playvo.player.domain.model.AiMediaContext
import com.playvo.player.domain.model.AiMessageModel
import com.playvo.player.domain.model.AiSummaryResult
import com.playvo.player.domain.model.FlashcardModel
import com.playvo.player.domain.model.QuizModel
import kotlinx.coroutines.flow.Flow

interface AiMediaContextProvider {
    suspend fun buildContext(mediaId: String?, playbackPositionMs: Long = 0L): AiMediaContext
}

interface AiProvider {
    val isCloudProvider: Boolean

    fun streamChatReply(
        history: List<AiMessageModel>,
        prompt: String,
        context: AiMediaContext
    ): Flow<String>

    suspend fun generateSummary(context: AiMediaContext): AiSummaryResult

    suspend fun generateFlashcards(context: AiMediaContext, maxCards: Int = 6): List<FlashcardModel>

    suspend fun generateQuiz(context: AiMediaContext, maxQuestions: Int = 4): QuizModel
}

class AiProviderException(
    message: String,
    val isAppCheckOrAuthError: Boolean = false,
    val isTransient: Boolean = false,
    cause: Throwable? = null
) : Exception(message, cause)
