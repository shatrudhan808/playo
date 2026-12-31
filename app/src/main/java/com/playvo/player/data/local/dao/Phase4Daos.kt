package com.playvo.player.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.playvo.player.data.local.entity.AiConversationEntity
import com.playvo.player.data.local.entity.AiMessageEntity
import com.playvo.player.data.local.entity.FlashcardEntity
import com.playvo.player.data.local.entity.LearningNoteEntity
import com.playvo.player.data.local.entity.LearningSessionEntity
import com.playvo.player.data.local.entity.PersonalizationProfileEntity
import com.playvo.player.data.local.entity.QuizEntity
import com.playvo.player.data.local.entity.QuizQuestionEntity
import com.playvo.player.data.local.entity.TranscriptEntity
import com.playvo.player.data.local.entity.VaultItemEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface AiDao {
    @Query("SELECT * FROM ai_conversations ORDER BY updatedAtMs DESC")
    fun observeConversations(): Flow<List<AiConversationEntity>>

    @Query("SELECT * FROM ai_conversations WHERE id = :id LIMIT 1")
    suspend fun getConversation(id: Long): AiConversationEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertConversation(entity: AiConversationEntity): Long

    @Query("UPDATE ai_conversations SET title = :title, updatedAtMs = :updatedAtMs WHERE id = :id")
    suspend fun renameConversation(id: Long, title: String, updatedAtMs: Long = System.currentTimeMillis())

    @Query("UPDATE ai_conversations SET linkedMediaId = :mediaId, updatedAtMs = :updatedAtMs WHERE id = :id")
    suspend fun updateLinkedMedia(id: Long, mediaId: String?, updatedAtMs: Long = System.currentTimeMillis())

    @Query("UPDATE ai_conversations SET updatedAtMs = :updatedAtMs WHERE id = :id")
    suspend fun touchConversation(id: Long, updatedAtMs: Long = System.currentTimeMillis())

    @Query("DELETE FROM ai_conversations WHERE id = :id")
    suspend fun deleteConversation(id: Long)

    @Query("DELETE FROM ai_conversations")
    suspend fun clearAllConversations()

    @Query("SELECT * FROM ai_messages WHERE conversationId = :conversationId ORDER BY timestampMs ASC, id ASC")
    fun observeMessages(conversationId: Long): Flow<List<AiMessageEntity>>

    @Query("SELECT * FROM ai_messages WHERE conversationId = :conversationId ORDER BY timestampMs ASC, id ASC")
    suspend fun getMessagesSnapshot(conversationId: Long): List<AiMessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(entity: AiMessageEntity): Long

    @Query("DELETE FROM ai_messages WHERE conversationId = :conversationId")
    suspend fun clearMessagesForConversation(conversationId: Long)
}

@Dao
interface LearningDao {
    @Query("SELECT * FROM transcripts WHERE mediaId = :mediaId LIMIT 1")
    fun observeTranscript(mediaId: String): Flow<TranscriptEntity?>

    @Query("SELECT * FROM transcripts WHERE mediaId = :mediaId LIMIT 1")
    suspend fun getTranscript(mediaId: String): TranscriptEntity?

    @Query("SELECT * FROM transcripts")
    suspend fun getAllTranscriptsSnapshot(): List<TranscriptEntity>

    @Query("SELECT mediaId FROM transcripts")
    fun observeTranscriptMediaIds(): Flow<List<String>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTranscript(entity: TranscriptEntity)

    @Query("DELETE FROM transcripts WHERE mediaId = :mediaId")
    suspend fun deleteTranscript(mediaId: String)

    @Query("SELECT * FROM learning_sessions ORDER BY updatedAtMs DESC")
    fun observeAllSessions(): Flow<List<LearningSessionEntity>>

    @Query("SELECT * FROM learning_sessions WHERE mediaId = :mediaId LIMIT 1")
    suspend fun getSessionForMedia(mediaId: String): LearningSessionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSession(entity: LearningSessionEntity): Long

    @Query("SELECT * FROM learning_notes WHERE mediaId = :mediaId ORDER BY timestampMs ASC")
    fun observeNotesForMedia(mediaId: String): Flow<List<LearningNoteEntity>>

    @Query("SELECT * FROM learning_notes ORDER BY updatedAtMs DESC")
    fun observeAllNotes(): Flow<List<LearningNoteEntity>>

    @Query("SELECT * FROM learning_notes WHERE title LIKE '%' || :query || '%' OR content LIKE '%' || :query || '%' OR tagsCsv LIKE '%' || :query || '%' ORDER BY updatedAtMs DESC")
    fun searchNotes(query: String): Flow<List<LearningNoteEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertNote(entity: LearningNoteEntity): Long

    @Update
    suspend fun updateNote(entity: LearningNoteEntity)

    @Query("DELETE FROM learning_notes WHERE id = :noteId")
    suspend fun deleteNote(noteId: Long)

    @Query("SELECT * FROM flashcards WHERE mediaId = :mediaId ORDER BY id ASC")
    fun observeFlashcardsForMedia(mediaId: String): Flow<List<FlashcardEntity>>

    @Query("SELECT * FROM flashcards ORDER BY createdAtMs DESC")
    fun observeAllFlashcards(): Flow<List<FlashcardEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFlashcards(cards: List<FlashcardEntity>)

    @Query("UPDATE flashcards SET mastered = :mastered WHERE id = :cardId")
    suspend fun setFlashcardMastered(cardId: Long, mastered: Boolean)

    @Query("DELETE FROM flashcards WHERE mediaId = :mediaId")
    suspend fun deleteFlashcardsForMedia(mediaId: String)

    @Query("SELECT * FROM quizzes WHERE mediaId = :mediaId ORDER BY createdAtMs DESC LIMIT 1")
    fun observeLatestQuiz(mediaId: String): Flow<QuizEntity?>

    @Query("SELECT * FROM quiz_questions WHERE quizId = :quizId ORDER BY id ASC")
    fun observeQuestionsForQuiz(quizId: Long): Flow<List<QuizQuestionEntity>>

    @Query("SELECT * FROM quiz_questions WHERE quizId = :quizId ORDER BY id ASC")
    suspend fun getQuestionsForQuizSnapshot(quizId: Long): List<QuizQuestionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertQuiz(quiz: QuizEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertQuestions(questions: List<QuizQuestionEntity>)

    @Query("UPDATE quizzes SET lastScore = :score WHERE id = :quizId")
    suspend fun updateQuizScore(quizId: Long, score: Int)

    @Transaction
    suspend fun saveQuizWithQuestions(quiz: QuizEntity, questions: List<QuizQuestionEntity>): Long {
        val quizId = insertQuiz(quiz.copy(totalQuestions = questions.size))
        insertQuestions(questions.map { it.copy(quizId = quizId) })
        return quizId
    }
}

@Dao
interface VaultDao {
    @Query("SELECT * FROM vault_items ORDER BY importedAtMs DESC")
    fun observeAllItems(): Flow<List<VaultItemEntity>>

    @Query("SELECT * FROM vault_items WHERE displayName LIKE '%' || :query || '%' ORDER BY importedAtMs DESC")
    fun searchItems(query: String): Flow<List<VaultItemEntity>>

    @Query("SELECT * FROM vault_items WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): VaultItemEntity?

    @Query("SELECT * FROM vault_items")
    suspend fun getAllSnapshot(): List<VaultItemEntity>

    @Query("SELECT COALESCE(SUM(sizeBytes), 0) FROM vault_items")
    fun observeTotalBytes(): Flow<Long>

    @Query("SELECT COUNT(*) FROM vault_items")
    fun observeItemCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertItem(item: VaultItemEntity)

    @Query("UPDATE vault_items SET displayName = :newName WHERE id = :id")
    suspend fun renameItem(id: String, newName: String)

    @Query("UPDATE vault_items SET lastAccessedAtMs = :ts WHERE id = :id")
    suspend fun updateLastAccessed(id: String, ts: Long = System.currentTimeMillis())

    @Query("DELETE FROM vault_items WHERE id = :id")
    suspend fun deleteItem(id: String)
}

@Dao
interface PersonalizationProfileDao {
    @Query("SELECT * FROM personalization_profiles ORDER BY isBuiltIn DESC, id ASC")
    fun observeProfiles(): Flow<List<PersonalizationProfileEntity>>

    @Query("SELECT * FROM personalization_profiles ORDER BY isBuiltIn DESC, id ASC")
    suspend fun getAllSnapshot(): List<PersonalizationProfileEntity>

    @Query("SELECT * FROM personalization_profiles WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): PersonalizationProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProfile(profile: PersonalizationProfileEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(profiles: List<PersonalizationProfileEntity>)

    @Query("DELETE FROM personalization_profiles WHERE id = :id AND isBuiltIn = 0")
    suspend fun deleteCustomProfile(id: Long)
}
