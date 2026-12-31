package com.playvo.player.ai

import android.util.Log
import com.playvo.player.BuildConfig
import com.playvo.player.domain.model.AiMediaContext
import com.playvo.player.domain.model.AiMessageModel
import com.playvo.player.domain.model.AiMessageRole
import com.playvo.player.domain.model.AiSummaryResult
import com.playvo.player.domain.model.ChapterMarkerModel
import com.playvo.player.domain.model.FlashcardModel
import com.playvo.player.domain.model.QuizModel
import com.playvo.player.domain.model.QuizQuestionModel
import com.playvo.player.util.TranscriptParser
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
private data class GeminiSummaryPayload(
    val headline: String,
    val summary: String,
    val keyPoints: List<String> = emptyList(),
    val topics: List<String> = emptyList(),
    val keywords: List<String> = emptyList(),
    val studyQuestions: List<String> = emptyList()
)

@Serializable
private data class GeminiFlashcardItem(
    val front: String,
    val back: String
)

@Serializable
private data class GeminiFlashcardsPayload(
    val flashcards: List<GeminiFlashcardItem> = emptyList()
)

@Serializable
private data class GeminiQuizItem(
    val question: String,
    val options: List<String>,
    val correctIndex: Int,
    val explanation: String
)

@Serializable
private data class GeminiQuizPayload(
    val title: String,
    val questions: List<GeminiQuizItem> = emptyList()
)

@Singleton
class FirebaseAiProvider @Inject constructor(
    private val usageGuard: AiUsageGuard
) : AiProvider {

    constructor() : this(
        AiUsageGuard(
            com.playvo.player.core.ops.RemoteFeatureFlags(),
            com.playvo.player.core.ops.AppTelemetry()
        )
    )

    override val isCloudProvider: Boolean = true

    private val jsonParser = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val systemPromptContent: Content by lazy {
        content(role = "system") {
            text(
                """
                You are Playo AI Media Assistant inside an offline-capable Android media player.
                STRICT GROUNDING RULES:
                1. Answer strictly using the provided media metadata, transcript lines, user notes, bookmarks, and recent playback history.
                2. NEVER invent visual scenes, spoken quotes, timestamps, or facts that are not in the provided context.
                3. If no transcript or notes are available for a video, clearly tell the user you only have file metadata (title, duration, folder, codec/format) and cannot verify spoken content without a transcript.
                4. Never claim access to Private Vault items.
                5. Keep responses concise, structured, and helpful.
                """.trimIndent()
            )
        }
    }

    private val chatPrimaryModel: GenerativeModel by lazy {
        createTextModel(PRIMARY_MODEL, ThinkingLevel.LOW)
    }

    private val chatFallbackModel: GenerativeModel by lazy {
        createTextModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL)
    }

    private val summarySchema = Schema.obj(
        properties = mapOf(
            "headline" to Schema.string("Short crisp headline summarizing the media"),
            "summary" to Schema.string("Grounded summary paragraph clearly distinguishing metadata vs transcript facts"),
            "keyPoints" to Schema.array(Schema.string(), "3 to 6 concise key takeaways"),
            "topics" to Schema.array(Schema.string(), "2 to 5 high-level topics"),
            "keywords" to Schema.array(Schema.string(), "4 to 8 important keywords"),
            "studyQuestions" to Schema.array(Schema.string(), "2 to 4 review questions grounded in context")
        )
    )

    private val flashcardsSchema = Schema.obj(
        properties = mapOf(
            "flashcards" to Schema.array(
                Schema.obj(
                    properties = mapOf(
                        "front" to Schema.string("Clear prompt or question on the card front"),
                        "back" to Schema.string("Concise factual answer grounded in context")
                    )
                ),
                "4 to 8 study flashcards"
            )
        )
    )

    private val quizSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string("Short quiz title"),
            "questions" to Schema.array(
                Schema.obj(
                    properties = mapOf(
                        "question" to Schema.string("Multiple-choice question"),
                        "options" to Schema.array(Schema.string(), "Exactly 4 answer choices"),
                        "correctIndex" to Schema.integer("0-based index of the correct option (0..3)"),
                        "explanation" to Schema.string("Brief explanation citing the context")
                    )
                ),
                "3 to 5 multiple-choice questions"
            )
        )
    )

    private fun createTextModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = systemPromptContent
        )

    private fun createJsonModel(modelName: String, level: ThinkingLevel, schema: Schema): GenerativeModel =
        Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = schema
                maxOutputTokens = 8192
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = systemPromptContent
        )

    private val summaryPrimaryModel by lazy { createJsonModel(PRIMARY_MODEL, ThinkingLevel.LOW, summarySchema) }
    private val summaryFallbackModel by lazy { createJsonModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, summarySchema) }

    private val flashcardsPrimaryModel by lazy { createJsonModel(PRIMARY_MODEL, ThinkingLevel.LOW, flashcardsSchema) }
    private val flashcardsFallbackModel by lazy { createJsonModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, flashcardsSchema) }

    private val quizPrimaryModel by lazy { createJsonModel(PRIMARY_MODEL, ThinkingLevel.LOW, quizSchema) }
    private val quizFallbackModel by lazy { createJsonModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, quizSchema) }

    override fun streamChatReply(
        history: List<AiMessageModel>,
        prompt: String,
        context: AiMediaContext
    ): Flow<String> = flow {
        usageGuard.ensureAllowed("chat")
        val chatHistory = history.takeLast(12).map { msg ->
            content(role = if (msg.role == AiMessageRole.USER) "user" else "model") {
                text(msg.content)
            }
        }
        val fullPrompt = buildPromptWithContext(prompt, context)

        val accumulated = StringBuilder()
        var emittedFromPrimary = false
        try {
            withTimeout(PRIMARY_TIMEOUT_MS) {
                val chat = chatPrimaryModel.startChat(history = chatHistory)
                chat.sendMessageStream(fullPrompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        emittedFromPrimary = true
                        accumulated.append(delta)
                        emit(accumulated.toString())
                    }
                }
            }
            if (accumulated.isNotEmpty()) return@flow
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            if (emittedFromPrimary) {
                throw AiProviderException("Response timed out mid-stream. Try again.", isTransient = true, cause = e)
            }
            if (BuildConfig.DEBUG) {
                Log.w(TAG, "Primary chat timed out, failing over to $FALLBACK_MODEL", e)
            } else {
                Log.w(TAG, "Primary chat timed out, failing over to $FALLBACK_MODEL")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e) || emittedFromPrimary) {
                throw mapAiException(e)
            }
            if (BuildConfig.DEBUG) {
                Log.w(TAG, "Primary chat transient error, failing over to $FALLBACK_MODEL", e)
            } else {
                Log.w(TAG, "Primary chat transient error (${e.javaClass.simpleName}), failing over")
            }
        }

        // Fallback attempt
        val fallbackAccumulated = StringBuilder()
        try {
            withTimeout(FALLBACK_TIMEOUT_MS) {
                val chat = chatFallbackModel.startChat(history = chatHistory)
                chat.sendMessageStream(fullPrompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        fallbackAccumulated.append(delta)
                        emit(fallbackAccumulated.toString())
                    }
                }
            }
            if (fallbackAccumulated.isBlank()) {
                throw AiProviderException("Gemini returned an empty response.")
            }
        } catch (e: CancellationException) {
            if (e is TimeoutCancellationException) {
                throw AiProviderException("Gemini response timed out. Please retry.", isTransient = true, cause = e)
            }
            throw e
        } catch (e: Exception) {
            throw mapAiException(e)
        }
    }

    override suspend fun generateSummary(context: AiMediaContext): AiSummaryResult {
        val media = context.mediaItem ?: throw AiProviderException("No media item selected for summary.")
        val prompt = buildPromptWithContext(
            "Generate a structured study summary, key points, topics, keywords, and study questions for this media.",
            context
        )
        val jsonText = usageGuard.getCached("summary", prompt) ?: run {
            usageGuard.ensureAllowed("summary")
            runStreamingJsonWithFailover(summaryPrimaryModel, summaryFallbackModel, prompt).also {
                usageGuard.putCached("summary", prompt, it)
            }
        }
        val payload = jsonParser.decodeFromString<GeminiSummaryPayload>(jsonText)
        val chapters: List<ChapterMarkerModel> = TranscriptParser.extractChapters(context.transcriptLines)
        return AiSummaryResult(
            mediaId = media.id,
            headline = payload.headline.ifBlank { media.title },
            summary = payload.summary,
            keyPoints = payload.keyPoints,
            topics = payload.topics,
            keywords = payload.keywords,
            chapters = chapters,
            studyQuestions = payload.studyQuestions,
            sourceLabel = "Gemini Cloud AI (${context.summaryOfSources})",
            isCloudAiGenerated = true
        )
    }

    override suspend fun generateFlashcards(context: AiMediaContext, maxCards: Int): List<FlashcardModel> {
        val media = context.mediaItem ?: throw AiProviderException("Select a media item first.")
        val prompt = buildPromptWithContext(
            "Create $maxCards grounded study flashcards from this media context. Do not invent facts absent from context.",
            context
        )
        val jsonText = usageGuard.getCached("flashcards_$maxCards", prompt) ?: run {
            usageGuard.ensureAllowed("flashcards")
            runStreamingJsonWithFailover(flashcardsPrimaryModel, flashcardsFallbackModel, prompt).also {
                usageGuard.putCached("flashcards_$maxCards", prompt, it)
            }
        }
        val payload = jsonParser.decodeFromString<GeminiFlashcardsPayload>(jsonText)
        return payload.flashcards.take(maxCards).map { card ->
            FlashcardModel(
                mediaId = media.id,
                front = card.front,
                back = card.back,
                isAiGenerated = true
            )
        }
    }

    override suspend fun generateQuiz(context: AiMediaContext, maxQuestions: Int): QuizModel {
        val media = context.mediaItem ?: throw AiProviderException("Select a media item first.")
        val prompt = buildPromptWithContext(
            "Create $maxQuestions multiple-choice questions (4 options each) grounded strictly in this media context.",
            context
        )
        val jsonText = usageGuard.getCached("quiz_$maxQuestions", prompt) ?: run {
            usageGuard.ensureAllowed("quiz")
            runStreamingJsonWithFailover(quizPrimaryModel, quizFallbackModel, prompt).also {
                usageGuard.putCached("quiz_$maxQuestions", prompt, it)
            }
        }
        val payload = jsonParser.decodeFromString<GeminiQuizPayload>(jsonText)
        val questions = payload.questions.take(maxQuestions).map { q ->
            val safeOptions = if (q.options.size >= 2) q.options.take(4) else listOf("True", "False")
            QuizQuestionModel(
                question = q.question,
                options = safeOptions,
                correctIndex = q.correctIndex.coerceIn(0, safeOptions.lastIndex),
                explanation = q.explanation
            )
        }
        return QuizModel(
            mediaId = media.id,
            title = payload.title.ifBlank { "${media.title} Quiz" },
            isAiGenerated = true,
            totalQuestions = questions.size,
            questions = questions
        )
    }

    private suspend fun runStreamingJsonWithFailover(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        prompt: String
    ): String {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) {
                val sb = StringBuilder()
                primary.generateContentStream(prompt).collect { chunk ->
                    chunk.text?.let { sb.append(it) }
                }
                sb.toString().ifBlank { throw AiProviderException("Empty structured response") }
            }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            if (BuildConfig.DEBUG) {
                Log.w(TAG, "Primary structured JSON timed out, falling back", e)
            } else {
                Log.w(TAG, "Primary structured JSON timed out, falling back")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw mapAiException(e)
            if (BuildConfig.DEBUG) {
                Log.w(TAG, "Primary structured JSON transient error, falling back", e)
            } else {
                Log.w(TAG, "Primary structured JSON transient error (${e.javaClass.simpleName}), falling back")
            }
        }

        return try {
            withTimeout(FALLBACK_TIMEOUT_MS) {
                val sb = StringBuilder()
                fallback.generateContentStream(prompt).collect { chunk ->
                    chunk.text?.let { sb.append(it) }
                }
                sb.toString().ifBlank { throw AiProviderException("Fallback returned empty structured response") }
            }
        } catch (e: CancellationException) {
            if (e is TimeoutCancellationException) {
                throw AiProviderException("Gemini request timed out. Try again.", isTransient = true, cause = e)
            }
            throw e
        } catch (e: Exception) {
            throw mapAiException(e)
        }
    }

    private fun buildPromptWithContext(userPrompt: String, context: AiMediaContext): String {
        val sb = StringBuilder()
        sb.appendLine("### MEDIA CONTEXT")
        sb.appendLine("Context Sources Available: ${context.summaryOfSources}")
        context.mediaItem?.let { m ->
            sb.appendLine("Title: ${m.title}")
            sb.appendLine("Type: ${m.type.name}")
            sb.appendLine("Duration: ${TranscriptParser.formatTimestamp(m.durationMs)}")
            sb.appendLine("Artist/Author: ${m.artist}")
            sb.appendLine("Album: ${m.album}")
            sb.appendLine("Genre: ${m.genre}")
            sb.appendLine("Folder: ${m.folderName}")
            sb.appendLine("MIME: ${m.mimeType}")
            sb.appendLine("Current Playback Position: ${TranscriptParser.formatTimestamp(context.playbackPositionMs)}")
        }
        if (context.transcriptLines.isNotEmpty()) {
            sb.appendLine("\nTranscript Excerpt:")
            context.transcriptLines.take(80).forEach { line ->
                sb.appendLine("[${TranscriptParser.formatTimestamp(line.timestampMs)}] ${line.text}")
            }
        } else {
            sb.appendLine("\nTranscript: NOT AVAILABLE. Do NOT fabricate dialogue or video events.")
        }
        if (context.notes.isNotEmpty()) {
            sb.appendLine("\nUser Notes:")
            context.notes.take(20).forEach { note ->
                sb.appendLine("- [${TranscriptParser.formatTimestamp(note.timestampMs)}] ${note.title}: ${note.content}")
            }
        }
        if (context.bookmarks.isNotEmpty()) {
            sb.appendLine("\nBookmarks:")
            context.bookmarks.take(20).forEach { bm ->
                sb.appendLine("- [${TranscriptParser.formatTimestamp(bm.timestampMs)}] ${bm.title} ${bm.notes}")
            }
        }
        if (context.recentMediaTitles.isNotEmpty()) {
            sb.appendLine("\nRecent Playback Titles: ${context.recentMediaTitles.joinToString(", ")}")
        }
        sb.appendLine("\n### USER REQUEST")
        sb.appendLine(userPrompt)
        return sb.toString()
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_REGEX.containsMatchIn(message) ||
                TRANSIENT_PHRASES.any { it in message }
        }
        return false
    }

    private fun mapAiException(e: Exception): AiProviderException {
        if (e is AiProviderException) return e
        val msg = e.message.orEmpty()
        val lower = msg.lowercase()
        val isAppCheckOrAuth = "app check" in lower || "403" in lower || "401" in lower
        if (BuildConfig.DEBUG) {
            Log.e(TAG, "Firebase AI inference failed: $msg", e)
        } else {
            Log.e(TAG, "Firebase AI inference failed (${e.javaClass.simpleName})")
        }
        val friendly = when {
            isAppCheckOrAuth ->
                "Cloud AI authorization (App Check 403) failed on this build. Check Firebase App Check registration or switch to Local Deterministic mode."
            "quota" in lower || "429" in lower ->
                "Gemini quota limit reached right now. Please retry shortly or use Local Deterministic mode."
            BuildConfig.DEBUG -> e.localizedMessage ?: "Cloud AI request failed."
            else -> "Cloud AI request failed. Please try again or switch to Local Deterministic mode."
        }
        return AiProviderException(
            message = friendly,
            isAppCheckOrAuthError = isAppCheckOrAuth,
            isTransient = isTransientAiFailure(e),
            cause = e
        )
    }

    companion object {
        private const val TAG = "FirebaseAiProvider"
        private const val PRIMARY_MODEL = "gemini-4-hydrogen"
        private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
        private const val PRIMARY_TIMEOUT_MS = 25_000L
        private const val FALLBACK_TIMEOUT_MS = 35_000L
        private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
        private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
        private val TRANSIENT_PHRASES = listOf(
            "unavailable", "overloaded", "high demand", "resource exhausted",
            "resource_exhausted", "quota", "rate limit", "too many requests", "deadline exceeded"
        )
    }
}
