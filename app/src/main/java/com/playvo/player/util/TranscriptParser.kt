package com.playvo.player.util

import com.playvo.player.domain.model.ChapterMarkerModel
import com.playvo.player.domain.model.TranscriptLineModel
import java.util.Locale

object TranscriptParser {
    private val SRT_TIMESTAMP_REGEX =
        Regex("""(\d{1,2}):(\d{2}):(\d{2})[,.](\d{3})\s*-->\s*(\d{1,2}):(\d{2}):(\d{2})[,.](\d{3})""")
    private val VTT_SHORT_REGEX =
        Regex("""(\d{2}):(\d{2})\.(\d{3})\s*-->\s*(\d{2}):(\d{2})\.(\d{3})""")
    private val LRC_LINE_REGEX =
        Regex("""^\[(\d{1,2}):(\d{2})(?:[.:](\d{1,3}))?\]\s*(.*)$""")
    private val COLON_PREFIX_REGEX =
        Regex("""^(?:(\d{1,2}):)?(\d{1,2}):(\d{2})\s*[-|:]?\s+(.+)$""")

    private val STOP_WORDS = setOf(
        "the", "and", "for", "that", "this", "with", "from", "are", "was", "were",
        "have", "has", "had", "into", "about", "what", "when", "where", "which",
        "while", "your", "you", "they", "their", "there", "these", "those", "will",
        "would", "could", "should", "been", "being", "than", "then", "also", "just",
        "like", "more", "some", "very", "such", "only", "over", "each", "other",
        "video", "audio", "track", "file", "part", "section", "lesson"
    )

    fun parse(rawText: String, totalDurationMs: Long = 0L): List<TranscriptLineModel> {
        val normalized = rawText.replace("\r\n", "\n").trim()
        if (normalized.isEmpty()) return emptyList()

        val rawLines = normalized.lines()
        val parsed = mutableListOf<TranscriptLineModel>()

        // 1. Try SRT / VTT cue blocks first
        var i = 0
        var sawTimingBlocks = false
        while (i < rawLines.size) {
            val line = rawLines[i].trim()
            val srtMatch = SRT_TIMESTAMP_REGEX.find(line)
            val vttShortMatch = if (srtMatch == null) VTT_SHORT_REGEX.find(line) else null
            if (srtMatch != null || vttShortMatch != null) {
                sawTimingBlocks = true
                val startMs = if (srtMatch != null) {
                    val h = srtMatch.groupValues[1].toLong()
                    val m = srtMatch.groupValues[2].toLong()
                    val s = srtMatch.groupValues[3].toLong()
                    val ms = srtMatch.groupValues[4].toLong()
                    ((h * 3600L) + (m * 60L) + s) * 1000L + ms
                } else {
                    val m = vttShortMatch!!.groupValues[1].toLong()
                    val s = vttShortMatch.groupValues[2].toLong()
                    val ms = vttShortMatch.groupValues[3].toLong()
                    ((m * 60L) + s) * 1000L + ms
                }
                i++
                val textBuilder = StringBuilder()
                while (i < rawLines.size && rawLines[i].isNotBlank()) {
                    val clean = rawLines[i].trim().replace(Regex("<[^>]+>"), "")
                    if (clean.isNotEmpty()) {
                        if (textBuilder.isNotEmpty()) textBuilder.append(' ')
                        textBuilder.append(clean)
                    }
                    i++
                }
                val cueText = textBuilder.toString().trim()
                if (cueText.isNotEmpty()) {
                    parsed.add(TranscriptLineModel(index = parsed.size, timestampMs = startMs, text = cueText))
                }
            } else {
                i++
            }
        }
        if (sawTimingBlocks && parsed.isNotEmpty()) return parsed

        // 2. Try LRC or prefix timestamps ([mm:ss], mm:ss, hh:mm:ss)
        rawLines.forEach { raw ->
            val line = raw.trim()
            if (line.isEmpty() || line.equals("WEBVTT", ignoreCase = true)) return@forEach
            val lrc = LRC_LINE_REGEX.find(line)
            if (lrc != null) {
                val min = lrc.groupValues[1].toLongOrNull() ?: 0L
                val sec = lrc.groupValues[2].toLongOrNull() ?: 0L
                val fracRaw = lrc.groupValues[3]
                val ms = when (fracRaw.length) {
                    0 -> 0L
                    1 -> (fracRaw.toLongOrNull() ?: 0L) * 100L
                    2 -> (fracRaw.toLongOrNull() ?: 0L) * 10L
                    else -> fracRaw.take(3).toLongOrNull() ?: 0L
                }
                val text = lrc.groupValues[4].trim()
                if (text.isNotEmpty()) {
                    parsed.add(
                        TranscriptLineModel(
                            index = parsed.size,
                            timestampMs = (min * 60_000L) + (sec * 1_000L) + ms,
                            text = text
                        )
                    )
                }
                return@forEach
            }

            val colon = COLON_PREFIX_REGEX.find(line)
            if (colon != null) {
                val h = colon.groupValues[1].toLongOrNull() ?: 0L
                val m = colon.groupValues[2].toLongOrNull() ?: 0L
                val s = colon.groupValues[3].toLongOrNull() ?: 0L
                val text = colon.groupValues[4].trim()
                if (text.isNotEmpty()) {
                    parsed.add(
                        TranscriptLineModel(
                            index = parsed.size,
                            timestampMs = ((h * 3600L) + (m * 60L) + s) * 1000L,
                            text = text
                        )
                    )
                }
                return@forEach
            }
        }
        if (parsed.isNotEmpty()) return parsed

        // 3. Plain text fallback: distribute evenly across duration (or 8s per line)
        val nonEmpty = rawLines.map { it.trim() }.filter { it.isNotEmpty() }
        val stepMs = if (totalDurationMs > 0L && nonEmpty.isNotEmpty()) {
            (totalDurationMs / nonEmpty.size).coerceAtLeast(3_000L)
        } else {
            8_000L
        }
        return nonEmpty.mapIndexed { index, text ->
            TranscriptLineModel(
                index = index,
                timestampMs = index * stepMs,
                text = text
            )
        }
    }

    fun extractKeywords(text: String, maxCount: Int = 8): List<String> {
        val counts = linkedMapOf<String, Int>()
        Regex("""[A-Za-z][A-Za-z0-9'-]{3,}""").findAll(text).forEach { match ->
            val word = match.value.lowercase(Locale.US)
            if (word !in STOP_WORDS) {
                counts[word] = (counts[word] ?: 0) + 1
            }
        }
        return counts.entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .take(maxCount)
            .map { entry -> entry.key.replaceFirstChar { it.titlecase(Locale.US) } }
    }

    fun extractChapters(lines: List<TranscriptLineModel>): List<ChapterMarkerModel> {
        if (lines.isEmpty()) return emptyList()
        if (lines.size <= 4) {
            return lines.mapIndexed { idx, line ->
                ChapterMarkerModel(
                    index = idx + 1,
                    title = buildChapterTitle(line.text, idx + 1),
                    startMs = line.timestampMs,
                    preview = line.text
                )
            }
        }
        val chapterCount = minOf(6, maxOf(3, lines.size / 4))
        val step = (lines.size.toFloat() / chapterCount.toFloat()).coerceAtLeast(1f)
        val chapters = mutableListOf<ChapterMarkerModel>()
        for (c in 0 until chapterCount) {
            val idx = (c * step).toInt().coerceIn(0, lines.lastIndex)
            val line = lines[idx]
            chapters.add(
                ChapterMarkerModel(
                    index = c + 1,
                    title = buildChapterTitle(line.text, c + 1),
                    startMs = line.timestampMs,
                    preview = line.text
                )
            )
        }
        return chapters.distinctBy { it.startMs }
    }

    private fun buildChapterTitle(lineText: String, number: Int): String {
        val words = lineText.trim().split(Regex("""\s+""")).filter { it.isNotBlank() }
        val snippet = words.take(5).joinToString(" ").trimEnd('.', ',', ';', ':')
        return if (snippet.isNotBlank()) "Part $number: $snippet" else "Chapter $number"
    }

    fun formatTimestamp(ms: Long): String {
        val totalSec = (ms / 1000L).coerceAtLeast(0L)
        val h = totalSec / 3600L
        val m = (totalSec % 3600L) / 60L
        val s = totalSec % 60L
        return if (h > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", h, m, s)
        } else {
            String.format(Locale.US, "%02d:%02d", m, s)
        }
    }
}
