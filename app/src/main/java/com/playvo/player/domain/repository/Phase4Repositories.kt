package com.playvo.player.domain.repository

import android.net.Uri
import com.playvo.player.domain.model.AiConversationModel
import com.playvo.player.domain.model.AiMediaContext
import com.playvo.player.domain.model.AiMessageModel
import com.playvo.player.domain.model.AiProviderMode
import com.playvo.player.domain.model.AiSummaryResult
import com.playvo.player.domain.model.ChapterMarkerModel
import com.playvo.player.domain.model.DuplicateScanState
import com.playvo.player.domain.model.FlashcardModel
import com.playvo.player.domain.model.LearningDashboardStats
import com.playvo.player.domain.model.LearningNoteModel
import com.playvo.player.domain.model.LearningSessionModel
import com.playvo.player.domain.model.MediaInsightCardModel
import com.playvo.player.domain.model.MediaItemModel
import com.playvo.player.domain.model.PersonalizationProfileModel
import com.playvo.player.domain.model.QuizModel
import com.playvo.player.domain.model.RecommendationItemModel
import com.playvo.player.domain.model.SearchScopeFilter
import com.playvo.player.domain.model.SmartDiscoveryCollectionType
import com.playvo.player.domain.model.SmartSearchHit
import com.playvo.player.domain.model.StorageAnalyticsModel
import com.playvo.player.domain.model.TranscriptModel
import com.playvo.player.domain.model.VaultImportProgress
import com.playvo.player.domain.model.VaultItemModel
import com.playvo.player.domain.model.VaultStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

interface VaultRepository {
    val vaultStatus: StateFlow<VaultStatus>
    val importProgress: StateFlow<VaultImportProgress>
    fun observeVaultItems(query: String = ""): Flow<List<VaultItemModel>>
    suspend fun getVaultItem(id: String): VaultItemModel?
    suspend fun setupVault(pin: String, recoveryPhrase: String): Result<Unit>
    suspend fun unlockWithPin(pin: String): Result<Unit>
    suspend fun unlockWithRecoveryPhrase(phrase: String, newPin: String? = null): Result<Unit>
    suspend fun markUnlockedFromBiometric()
    fun lockVault(manual: Boolean = true)
    suspend fun importFromSafUris(uris: List<Uri>, deleteOriginalAfterVerify: Boolean): Result<Int>
    fun cancelActiveImport()
    suspend fun renameVaultItem(id: String, newName: String)
    suspend fun deleteVaultItem(id: String)
    suspend fun decryptPreviewBytes(item: VaultItemModel): Result<ByteArray>
    suspend fun markAccessed(id: String)
}

interface TranscriptRepository {
    fun observeTranscript(mediaId: String): Flow<TranscriptModel?>
    suspend fun getTranscript(mediaId: String): TranscriptModel?
    suspend fun saveTranscript(mediaId: String, rawText: String, sourceLabel: String = "Manual"): TranscriptModel
    suspend fun importTranscriptFromUri(mediaId: String, uri: Uri): Result<TranscriptModel>
    suspend fun deleteTranscript(mediaId: String)
    fun extractChapters(transcript: TranscriptModel): List<ChapterMarkerModel>
}

interface LearningRepository {
    fun observeSessions(): Flow<List<LearningSessionModel>>
    fun observeDashboardStats(): Flow<LearningDashboardStats>
    fun observeNotesForMedia(mediaId: String): Flow<List<LearningNoteModel>>
    fun observeAllNotes(query: String = ""): Flow<List<LearningNoteModel>>
    fun observeFlashcardsForMedia(mediaId: String): Flow<List<FlashcardModel>>
    fun observeAllFlashcards(): Flow<List<FlashcardModel>>
    fun observeLatestQuiz(mediaId: String): Flow<QuizModel?>
    suspend fun recordLearningProgress(
        mediaId: String,
        watchedDeltaMs: Long,
        lastTimestampMs: Long,
        totalDurationMs: Long
    )
    suspend fun upsertNote(note: LearningNoteModel): Long
    suspend fun deleteNote(noteId: Long)
    suspend fun generateAndSaveFlashcards(mediaId: String, useCloudAi: Boolean): Result<List<FlashcardModel>>
    suspend fun toggleFlashcardMastered(cardId: Long, mastered: Boolean)
    suspend fun generateAndSaveQuiz(mediaId: String, useCloudAi: Boolean): Result<QuizModel>
    suspend fun saveQuizScore(quizId: Long, score: Int)
    suspend fun exportNotesAsMarkdown(mediaId: String? = null): String
}

interface AiChatRepository {
    fun observeConversations(): Flow<List<AiConversationModel>>
    fun observeMessages(conversationId: Long): Flow<List<AiMessageModel>>
    suspend fun createConversation(title: String, linkedMediaId: String?, mode: AiProviderMode): Long
    suspend fun renameConversation(conversationId: Long, title: String)
    suspend fun updateLinkedMedia(conversationId: Long, mediaId: String?)
    suspend fun deleteConversation(conversationId: Long)
    suspend fun clearAllConversations()
    suspend fun exportConversationText(conversationId: Long): String
    fun sendUserPromptStreaming(
        conversationId: Long,
        prompt: String,
        requestedMode: AiProviderMode,
        playbackPositionMs: Long
    ): Flow<AiStreamUpdate>
}

sealed interface AiStreamUpdate {
    data class Partial(val text: String, val sourceLabel: String) : AiStreamUpdate
    data class Completed(val message: AiMessageModel) : AiStreamUpdate
    data class Failed(val errorMessage: String, val requiresConsent: Boolean = false) : AiStreamUpdate
}

interface AiSummaryRepository {
    suspend fun buildMediaContext(mediaId: String?, playbackPositionMs: Long = 0L): AiMediaContext
    suspend fun generateSummary(
        mediaId: String,
        requestedMode: AiProviderMode,
        playbackPositionMs: Long = 0L
    ): Result<AiSummaryResult>
}

interface SmartDiscoveryRepository {
    fun observeCollection(type: SmartDiscoveryCollectionType): Flow<List<MediaItemModel>>
    fun observeCollectionCounts(): Flow<Map<SmartDiscoveryCollectionType, Int>>
    fun observeStorageAnalytics(): Flow<StorageAnalyticsModel>
    fun observeInsights(): Flow<List<MediaInsightCardModel>>
    fun smartSearch(query: String, scope: SearchScopeFilter): Flow<List<SmartSearchHit>>
    val duplicateScanState: StateFlow<DuplicateScanState>
    suspend fun scanForDuplicates()
    fun cancelDuplicateScan()
    suspend fun deleteDuplicateItem(item: MediaItemModel): Result<Unit>
}

interface PersonalizationRepository {
    fun observeProfiles(): Flow<List<PersonalizationProfileModel>>
    suspend fun ensureBuiltInProfilesSeeded()
    suspend fun activateProfile(profileId: Long)
    suspend fun saveCustomProfile(profile: PersonalizationProfileModel): Long
    suspend fun deleteCustomProfile(profileId: Long)
    fun observeRecommendations(limit: Int = 20): Flow<List<RecommendationItemModel>>
}
