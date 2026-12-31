package com.playvo.player.data.repository

import android.content.Context
import android.net.Uri
import com.playvo.player.ai.AiMediaContextProvider
import com.playvo.player.ai.FirebaseAiProvider
import com.playvo.player.ai.LocalDeterministicAiProvider
import com.playvo.player.data.local.dao.LearningDao
import com.playvo.player.data.local.dao.MediaDao
import com.playvo.player.data.local.dao.PlaybackBookmarkDao
import com.playvo.player.data.local.entity.FlashcardEntity
import com.playvo.player.data.local.entity.LearningNoteEntity
import com.playvo.player.data.local.entity.LearningSessionEntity
import com.playvo.player.data.local.entity.QuizEntity
import com.playvo.player.data.local.entity.QuizQuestionEntity
import com.playvo.player.data.local.entity.TranscriptEntity
import com.playvo.player.domain.model.ChapterMarkerModel
import com.playvo.player.domain.model.FlashcardModel
import com.playvo.player.domain.model.LearningDashboardStats
import com.playvo.player.domain.model.LearningNoteModel
import com.playvo.player.domain.model.LearningSessionModel
import com.playvo.player.domain.model.QuizModel
import com.playvo.player.domain.model.TranscriptModel
import com.playvo.player.domain.repository.LearningRepository
import com.playvo.player.domain.repository.PreferencesRepository
import com.playvo.player.domain.repository.TranscriptRepository
import com.playvo.player.util.TranscriptParser
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TranscriptRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val learningDao: LearningDao,
    private val mediaDao: MediaDao
) : TranscriptRepository {

    override fun observeTranscript(mediaId: String): Flow<TranscriptModel?> =
        learningDao.observeTranscript(mediaId).map { entity ->
            if (entity == null) null
            else {
                val duration = mediaDao.getById(mediaId)?.durationMs ?: 0L
                TranscriptModel(
                    mediaId = entity.mediaId,
                    rawText = entity.rawText,
                    lines = TranscriptParser.parse(entity.rawText, duration),
                    sourceLabel = entity.sourceLabel,
                    language = entity.language,
                    updatedAtMs = entity.updatedAtMs
                )
            }
        }

    override suspend fun getTranscript(mediaId: String): TranscriptModel? {
        val entity = learningDao.getTranscript(mediaId) ?: return null
        val duration = mediaDao.getById(mediaId)?.durationMs ?: 0L
        return TranscriptModel(
            mediaId = entity.mediaId,
            rawText = entity.rawText,
            lines = TranscriptParser.parse(entity.rawText, duration),
            sourceLabel = entity.sourceLabel,
            language = entity.language,
            updatedAtMs = entity.updatedAtMs
        )
    }

    override suspend fun saveTranscript(
        mediaId: String,
        rawText: String,
        sourceLabel: String
    ): TranscriptModel {
        val clean = rawText.trim()
        val now = System.currentTimeMillis()
        learningDao.upsertTranscript(
            TranscriptEntity(
                mediaId = mediaId,
                rawText = clean,
                sourceLabel = sourceLabel,
                updatedAtMs = now
            )
        )
        val duration = mediaDao.getById(mediaId)?.durationMs ?: 0L
        return TranscriptModel(
            mediaId = mediaId,
            rawText = clean,
            lines = TranscriptParser.parse(clean, duration),
            sourceLabel = sourceLabel,
            updatedAtMs = now
        )
    }

    override suspend fun importTranscriptFromUri(mediaId: String, uri: Uri): Result<TranscriptModel> =
        withContext(Dispatchers.IO) {
            runCatching {
                val text = context.contentResolver.openInputStream(uri)?.use { stream ->
                    readBoundedUtf8(stream, MAX_IMPORT_TEXT_BYTES)
                } ?: error("Unable to read transcript file.")
                require(text.isNotBlank()) { "Selected transcript file is empty." }
                saveTranscript(mediaId, text, sourceLabel = "Imported File")
            }
        }

    private fun readBoundedUtf8(stream: java.io.InputStream, maxBytes: Int): String {
        val buffer = ByteArray(8192)
        val out = java.io.ByteArrayOutputStream()
        var total = 0
        while (true) {
            val read = stream.read(buffer)
            if (read <= 0) break
            total += read
            require(total <= maxBytes) { "Transcript file exceeds maximum size of 2 MB." }
            out.write(buffer, 0, read)
        }
        return out.toString(Charsets.UTF_8.name())
    }

    companion object {
        private const val MAX_IMPORT_TEXT_BYTES = 2 * 1024 * 1024
    }

    override suspend fun deleteTranscript(mediaId: String) {
        learningDao.deleteTranscript(mediaId)
    }

    override fun extractChapters(transcript: TranscriptModel): List<ChapterMarkerModel> =
        TranscriptParser.extractChapters(transcript.lines)
}

@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class LearningRepositoryImpl @Inject constructor(
    private val learningDao: LearningDao,
    private val mediaDao: MediaDao,
    private val bookmarkDao: PlaybackBookmarkDao,
    private val contextProvider: AiMediaContextProvider,
    private val firebaseAiProvider: FirebaseAiProvider,
    private val localAiProvider: LocalDeterministicAiProvider,
    private val preferencesRepository: PreferencesRepository
) : LearningRepository {

    override fun observeSessions(): Flow<List<LearningSessionModel>> =
        combine(
            learningDao.observeAllSessions(),
            mediaDao.observeAllMedia()
        ) { sessions, media ->
            val mediaMap = media.associateBy { it.id }
            sessions.map { s ->
                val item = mediaMap[s.mediaId]
                s.toDomain(
                    mediaTitle = item?.title ?: "Media",
                    durationMs = item?.durationMs ?: 0L
                )
            }
        }

    override fun observeDashboardStats(): Flow<LearningDashboardStats> =
        combine(
            observeSessions(),
            learningDao.observeAllNotes(),
            bookmarkDao.observeAllBookmarks()
        ) { sessions, notes, bookmarks ->
            val totalMs = sessions.sumOf { it.watchedMs }
            val completed = sessions.count { it.completed }
            val inProgress = sessions.count { !it.completed && it.watchedMs > 0L }
            val streak = calculateStreakDays(sessions.map { it.dateDayEpoch }.distinct())
            LearningDashboardStats(
                totalLearningMs = totalMs,
                videosCompleted = completed,
                videosInProgress = inProgress,
                savedNotesCount = notes.size,
                bookmarksCount = bookmarks.size,
                activeStreakDays = streak,
                recentSessions = sessions.take(10)
            )
        }

    override fun observeNotesForMedia(mediaId: String): Flow<List<LearningNoteModel>> =
        combine(
            learningDao.observeNotesForMedia(mediaId),
            mediaDao.observeAllMedia()
        ) { notes, media ->
            val title = media.firstOrNull { it.id == mediaId }?.title.orEmpty()
            notes.map { it.toDomain(title) }
        }

    override fun observeAllNotes(query: String): Flow<List<LearningNoteModel>> {
        val source = if (query.isBlank()) {
            learningDao.observeAllNotes()
        } else {
            learningDao.searchNotes(query.trim())
        }
        return combine(source, mediaDao.observeAllMedia()) { notes, media ->
            val titles = media.associate { it.id to it.title }
            notes.map { it.toDomain(titles[it.mediaId].orEmpty()) }
        }
    }

    override fun observeFlashcardsForMedia(mediaId: String): Flow<List<FlashcardModel>> =
        learningDao.observeFlashcardsForMedia(mediaId).map { list -> list.map { it.toDomain() } }

    override fun observeAllFlashcards(): Flow<List<FlashcardModel>> =
        learningDao.observeAllFlashcards().map { list -> list.map { it.toDomain() } }

    override fun observeLatestQuiz(mediaId: String): Flow<QuizModel?> =
        learningDao.observeLatestQuiz(mediaId).flatMapLatest { quiz ->
            if (quiz == null) {
                flowOf(null)
            } else {
                learningDao.observeQuestionsForQuiz(quiz.id).map { qs ->
                    quiz.toDomain(qs.map { it.toDomain() })
                }
            }
        }

    override suspend fun recordLearningProgress(
        mediaId: String,
        watchedDeltaMs: Long,
        lastTimestampMs: Long,
        totalDurationMs: Long
    ) {
        if (mediaId.isBlank()) return
        val existing = learningDao.getSessionForMedia(mediaId)
        val now = System.currentTimeMillis()
        val todayEpoch = TimeUnit.MILLISECONDS.toDays(now)
        val newWatched = ((existing?.watchedMs ?: 0L) + watchedDeltaMs.coerceAtLeast(0L))
        val isCompleted = existing?.completed == true ||
            (totalDurationMs > 0L && lastTimestampMs >= (totalDurationMs * 0.90).toLong())

        learningDao.upsertSession(
            LearningSessionEntity(
                id = existing?.id ?: 0L,
                mediaId = mediaId,
                watchedMs = newWatched,
                completed = isCompleted,
                lastTimestampMs = lastTimestampMs.coerceAtLeast(0L),
                dateDayEpoch = todayEpoch,
                updatedAtMs = now
            )
        )
    }

    override suspend fun upsertNote(note: LearningNoteModel): Long {
        val now = System.currentTimeMillis()
        val entity = LearningNoteEntity(
            id = note.id,
            mediaId = note.mediaId,
            timestampMs = note.timestampMs.coerceAtLeast(0L),
            title = note.title.trim().ifBlank { "Timestamp Note" },
            content = note.content.trim(),
            tagsCsv = note.tags.joinToString(",") { it.trim() }.trim(','),
            createdAtMs = if (note.id == 0L) now else note.createdAtMs,
            updatedAtMs = now
        )
        return learningDao.upsertNote(entity)
    }

    override suspend fun deleteNote(noteId: Long) {
        learningDao.deleteNote(noteId)
    }

    override suspend fun generateAndSaveFlashcards(
        mediaId: String,
        useCloudAi: Boolean
    ): Result<List<FlashcardModel>> = runCatching {
        val prefs = preferencesRepository.preferences.first()
        if (useCloudAi && !prefs.aiCloudConsentGranted) {
            error("Cloud AI consent is required to generate Gemini flashcards.")
        }
        val context = contextProvider.buildContext(mediaId)
        val provider = if (useCloudAi) firebaseAiProvider else localAiProvider
        val cards = provider.generateFlashcards(context, maxCards = 6)
        learningDao.deleteFlashcardsForMedia(mediaId)
        learningDao.insertFlashcards(
            cards.map {
                FlashcardEntity(
                    mediaId = mediaId,
                    front = it.front,
                    back = it.back,
                    sourceTimestampMs = it.sourceTimestampMs,
                    isAiGenerated = it.isAiGenerated,
                    mastered = false
                )
            }
        )
        learningDao.observeFlashcardsForMedia(mediaId).first().map { it.toDomain() }
    }

    override suspend fun toggleFlashcardMastered(cardId: Long, mastered: Boolean) {
        learningDao.setFlashcardMastered(cardId, mastered)
    }

    override suspend fun generateAndSaveQuiz(mediaId: String, useCloudAi: Boolean): Result<QuizModel> =
        runCatching {
            val prefs = preferencesRepository.preferences.first()
            if (useCloudAi && !prefs.aiCloudConsentGranted) {
                error("Cloud AI consent is required to generate Gemini quizzes.")
            }
            val context = contextProvider.buildContext(mediaId)
            val provider = if (useCloudAi) firebaseAiProvider else localAiProvider
            val quiz = provider.generateQuiz(context, maxQuestions = 4)
            val quizId = learningDao.saveQuizWithQuestions(
                quiz = QuizEntity(
                    mediaId = mediaId,
                    title = quiz.title,
                    isAiGenerated = quiz.isAiGenerated,
                    lastScore = 0,
                    totalQuestions = quiz.questions.size
                ),
                questions = quiz.questions.map { QuizQuestionEntity.fromDomain(0L, it) }
            )
            val savedQuestions = learningDao.getQuestionsForQuizSnapshot(quizId).map { it.toDomain() }
            quiz.copy(id = quizId, questions = savedQuestions)
        }

    override suspend fun saveQuizScore(quizId: Long, score: Int) {
        learningDao.updateQuizScore(quizId, score.coerceAtLeast(0))
    }

    override suspend fun exportNotesAsMarkdown(mediaId: String?): String {
        val notes = if (mediaId.isNullOrBlank()) {
            learningDao.observeAllNotes().first()
        } else {
            learningDao.observeNotesForMedia(mediaId).first()
        }
        val mediaTitles = mediaDao.getAllSnapshot().associate { it.id to it.title }
        return buildString {
            appendLine("# Playo Study Notes")
            appendLine()
            if (notes.isEmpty()) {
                appendLine("_No saved notes._")
            } else {
                notes.forEach { note ->
                    val title = mediaTitles[note.mediaId] ?: note.mediaId
                    val ts = TranscriptParser.formatTimestamp(note.timestampMs)
                    appendLine("## [$ts] ${note.title} — $title")
                    if (note.tagsCsv.isNotBlank()) {
                        appendLine("Tags: ${note.tagsCsv}")
                    }
                    appendLine(note.content)
                    appendLine()
                }
            }
        }.trim()
    }

    companion object {
        fun calculateStreakDays(activeDayEpochs: List<Long>, nowMs: Long = System.currentTimeMillis()): Int {
            if (activeDayEpochs.isEmpty()) return 0
            val uniqueDesc = activeDayEpochs.distinct().sortedDescending()
            val today = TimeUnit.MILLISECONDS.toDays(nowMs)
            // Streak must include today or yesterday to be currently active
            if (uniqueDesc.first() < today - 1L) return 0
            var streak = 1
            var expectedPrev = uniqueDesc.first() - 1L
            for (i in 1 until uniqueDesc.size) {
                if (uniqueDesc[i] == expectedPrev) {
                    streak++
                    expectedPrev--
                } else {
                    break
                }
            }
            return streak
        }
    }
}
