package com.playvo.player.ai

import com.playvo.player.domain.model.AiMediaContext
import com.playvo.player.domain.model.AiMessageModel
import com.playvo.player.domain.model.AiSummaryResult
import com.playvo.player.domain.model.FlashcardModel
import com.playvo.player.domain.model.QuizModel
import com.playvo.player.domain.model.QuizQuestionModel
import com.playvo.player.util.TranscriptParser
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LocalDeterministicAiProvider @Inject constructor() : AiProvider {

    override val isCloudProvider: Boolean = false

    override fun streamChatReply(
        history: List<AiMessageModel>,
        prompt: String,
        context: AiMediaContext
    ): Flow<String> = flow {
        val reply = buildDeterministicReply(prompt, context)
        emit(reply)
    }

    override suspend fun generateSummary(context: AiMediaContext): AiSummaryResult {
        val media = context.mediaItem ?: error("No media selected for summary")
        val lines = context.transcriptLines
        val chapters = TranscriptParser.extractChapters(lines)
        val combinedText = buildString {
            lines.forEach { append(it.text).append(' ') }
            context.notes.forEach { append(it.title).append(' ').append(it.content).append(' ') }
        }
        val keywords = if (combinedText.isNotBlank()) {
            TranscriptParser.extractKeywords(combinedText, maxCount = 8)
        } else {
            listOf(media.genre.ifBlank { media.type.name }, media.folderName).filter { it.isNotBlank() }
        }

        val keyPoints = when {
            lines.isNotEmpty() -> {
                val sampleStep = maxOf(1, lines.size / 4)
                lines.filterIndexed { idx, _ -> idx % sampleStep == 0 }
                    .take(5)
                    .map { "[${TranscriptParser.formatTimestamp(it.timestampMs)}] ${it.text}" }
            }
            context.notes.isNotEmpty() -> {
                context.notes.take(5).map {
                    "[${TranscriptParser.formatTimestamp(it.timestampMs)}] ${it.title}: ${it.content}"
                }
            }
            else -> listOf(
                "Metadata only — no transcript or captions are attached to this media.",
                "Duration: ${TranscriptParser.formatTimestamp(media.durationMs)} • Format: ${media.mimeType}",
                "Location folder: ${media.folderName}"
            )
        }

        val summary = if (lines.isNotEmpty()) {
            val lead = lines.take(2).joinToString(" ") { it.text }
            val closing = if (lines.size > 2) lines.last().text else ""
            "On-device deterministic summary from ${lines.size} transcript lines and ${context.notes.size} notes: $lead ${if (closing.isNotBlank()) "Concludes with: $closing" else ""}".trim()
        } else {
            "On-device metadata summary (no transcript attached): \"${media.title}\" in ${media.folderName}, duration ${TranscriptParser.formatTimestamp(media.durationMs)}. Import an SRT/VTT/LRC or text transcript in Watch & Learn to unlock line-by-line analysis."
        }

        val topics = keywords.take(4).ifEmpty { listOf(media.type.name, "Media Metadata") }
        val questions = keywords.take(3).map { kw ->
            "Where in \"${media.title}\" is $kw explained, and how does it connect to your notes?"
        }.ifEmpty {
            listOf("What are the main timestamps you want to bookmark in \"${media.title}\"?")
        }

        return AiSummaryResult(
            mediaId = media.id,
            headline = "${media.title} — Local Summary",
            summary = summary,
            keyPoints = keyPoints,
            topics = topics,
            keywords = keywords,
            chapters = chapters,
            studyQuestions = questions,
            sourceLabel = "On-Device Deterministic (${context.summaryOfSources})",
            isCloudAiGenerated = false
        )
    }

    override suspend fun generateFlashcards(context: AiMediaContext, maxCards: Int): List<FlashcardModel> {
        val media = context.mediaItem ?: return emptyList()
        val cards = mutableListOf<FlashcardModel>()

        context.notes.forEach { note ->
            if (cards.size < maxCards) {
                cards.add(
                    FlashcardModel(
                        mediaId = media.id,
                        front = "Note @ ${TranscriptParser.formatTimestamp(note.timestampMs)}: ${note.title}",
                        back = note.content.ifBlank { note.title },
                        sourceTimestampMs = note.timestampMs,
                        isAiGenerated = false
                    )
                )
            }
        }

        context.transcriptLines.forEach { line ->
            if (cards.size >= maxCards) return@forEach
            val keywords = TranscriptParser.extractKeywords(line.text, maxCount = 1)
            val focus = keywords.firstOrNull()
            if (focus != null && line.text.length > 20) {
                val blanked = line.text.replace(Regex("\\b${Regex.escape(focus)}\\b", RegexOption.IGNORE_CASE), "_____")
                cards.add(
                    FlashcardModel(
                        mediaId = media.id,
                        front = "Complete @ ${TranscriptParser.formatTimestamp(line.timestampMs)}: $blanked",
                        back = "$focus — \"${line.text}\"",
                        sourceTimestampMs = line.timestampMs,
                        isAiGenerated = false
                    )
                )
            }
        }

        if (cards.isEmpty()) {
            cards.add(
                FlashcardModel(
                    mediaId = media.id,
                    front = "Media Metadata: ${media.title}",
                    back = "Type: ${media.type.name}, Duration: ${TranscriptParser.formatTimestamp(media.durationMs)}, Folder: ${media.folderName}",
                    sourceTimestampMs = 0L,
                    isAiGenerated = false
                )
            )
        }
        return cards.take(maxCards)
    }

    override suspend fun generateQuiz(context: AiMediaContext, maxQuestions: Int): QuizModel {
        val media = context.mediaItem ?: error("No media selected")
        val lines = context.transcriptLines.filter { it.text.length >= 18 }
        val poolKeywords = TranscriptParser.extractKeywords(
            lines.joinToString(" ") { it.text } + " " + context.notes.joinToString(" ") { "${it.title} ${it.content}" },
            maxCount = 12
        )

        val questions = mutableListOf<QuizQuestionModel>()
        val sampledLines = if (lines.size <= maxQuestions) lines else {
            val step = maxOf(1, lines.size / maxQuestions)
            lines.filterIndexed { index, _ -> index % step == 0 }.take(maxQuestions)
        }

        sampledLines.forEach { line ->
            val targetWord = TranscriptParser.extractKeywords(line.text, maxCount = 1).firstOrNull()
            if (targetWord != null) {
                val distractors = poolKeywords.filterNot { it.equals(targetWord, ignoreCase = true) }.take(3)
                if (distractors.size >= 2) {
                    val options = (listOf(targetWord) + distractors).distinct().take(4)
                    val cloze = line.text.replace(Regex("\\b${Regex.escape(targetWord)}\\b", RegexOption.IGNORE_CASE), "_____")
                    questions.add(
                        QuizQuestionModel(
                            question = "At ${TranscriptParser.formatTimestamp(line.timestampMs)}, which concept completes: \"$cloze\"?",
                            options = options,
                            correctIndex = 0,
                            explanation = "Transcript line at ${TranscriptParser.formatTimestamp(line.timestampMs)}: \"${line.text}\"",
                            timestampMs = line.timestampMs
                        )
                    )
                }
            }
        }

        if (questions.isEmpty()) {
            val durationStr = TranscriptParser.formatTimestamp(media.durationMs)
            questions.add(
                QuizQuestionModel(
                    question = "Which folder stores \"${media.title}\" ($durationStr) in your local Playo library?",
                    options = listOf(media.folderName, "Downloads", "Podcasts", "Root Storage").distinct().take(4),
                    correctIndex = 0,
                    explanation = "Indexed locally from folder ${media.folderName}.",
                    timestampMs = 0L
                )
            )
        }

        return QuizModel(
            mediaId = media.id,
            title = "${media.title} — On-Device Review Quiz",
            isAiGenerated = false,
            totalQuestions = questions.size,
            questions = questions
        )
    }

    private fun buildDeterministicReply(prompt: String, context: AiMediaContext): String {
        val lower = prompt.lowercase()
        val media = context.mediaItem

        if ("timestamp" in lower || "where" in lower || "mention" in lower || "find" in lower || "moment" in lower) {
            val queryTerms = TranscriptParser.extractKeywords(prompt, maxCount = 4)
            val hits = context.transcriptLines.filter { line ->
                val textLower = line.text.lowercase()
                queryTerms.any { term -> textLower.contains(term.lowercase()) }
            }.take(5)
            if (hits.isNotEmpty()) {
                return buildString {
                    appendLine("Matching transcript timestamps (On-Device Search):")
                    hits.forEach {
                        appendLine("• ${TranscriptParser.formatTimestamp(it.timestampMs)} — ${it.text}")
                    }
                }.trim()
            }
        }

        if ("note" in lower || "bookmark" in lower) {
            if (context.notes.isNotEmpty() || context.bookmarks.isNotEmpty()) {
                return buildString {
                    appendLine("Saved Study Notes & Bookmarks (${context.notes.size} notes, ${context.bookmarks.size} bookmarks):")
                    context.notes.take(5).forEach {
                        appendLine("• Note [${TranscriptParser.formatTimestamp(it.timestampMs)}] ${it.title}: ${it.content}")
                    }
                    context.bookmarks.take(5).forEach {
                        appendLine("• Bookmark [${TranscriptParser.formatTimestamp(it.timestampMs)}] ${it.title}")
                    }
                }.trim()
            }
        }

        if (media == null) {
            val recent = context.recentMediaTitles.take(5)
            return if (recent.isEmpty()) {
                "Local AI Assistant is ready. Select a video or audio track (or enable Gemini Cloud in Settings with explicit consent) to summarize, inspect transcripts, or locate timestamps."
            } else {
                "Local Library Overview: Recent items include ${recent.joinToString(", ")}. Link a media file above for transcript Q&A, timestamps, or study notes."
            }
        }

        val keywords = TranscriptParser.extractKeywords(
            context.transcriptLines.joinToString(" ") { it.text },
            maxCount = 6
        )
        return buildString {
            appendLine("[On-Device Deterministic Response — Context: ${context.summaryOfSources}]")
            appendLine("Media: ${media.title} (${TranscriptParser.formatTimestamp(media.durationMs)})")
            if (context.transcriptLines.isNotEmpty()) {
                appendLine("Transcript Key Terms: ${keywords.joinToString(", ")}")
                val nearPos = context.transcriptLines.minByOrNull {
                    kotlin.math.abs(it.timestampMs - context.playbackPositionMs)
                }
                if (nearPos != null) {
                    appendLine("Near Current Position (${TranscriptParser.formatTimestamp(nearPos.timestampMs)}): \"${nearPos.text}\"")
                }
                appendLine("\nTop Excerpts:")
                context.transcriptLines.take(3).forEach {
                    appendLine("• [${TranscriptParser.formatTimestamp(it.timestampMs)}] ${it.text}")
                }
            } else {
                appendLine("No transcript or captions are attached to this media yet, so dialogue cannot be quoted.")
                appendLine("Available Metadata: Artist=${media.artist}, Folder=${media.folderName}, Format=${media.mimeType}.")
            }
        }.trim()
    }
}
