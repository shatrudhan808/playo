package com.playvo.player.util

import com.playvo.player.domain.model.LyricLine
import com.playvo.player.domain.model.LyricsModel

object LrcAndSubtitleParser {

    private val lrcTagRegex = Regex("""\[(\d{1,2}):(\d{2})(?:[.:](\d{1,3}))?]""")
    private val metadataTagRegex = Regex("""^\[[a-zA-Z]+:.*]$""")
    private val srtTimeRegex = Regex("""(\d{2}):(\d{2}):(\d{2}),(\d{3})\s*-->\s*(\d{2}):(\d{2}):(\d{2}),(\d{3})""")

    fun parseLyrics(
        mediaId: String,
        rawText: String,
        sourceLabel: String = "Local"
    ): LyricsModel {
        val cleaned = rawText.trim()
        if (cleaned.isEmpty()) {
            return LyricsModel(
                mediaId = mediaId,
                rawText = "",
                lines = emptyList(),
                isSynced = false,
                sourceLabel = sourceLabel
            )
        }

        val syncedLines = mutableListOf<LyricLine>()
        val plainLines = mutableListOf<LyricLine>()

        cleaned.lineSequence().forEach { rawLine ->
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) return@forEach

            val matches = lrcTagRegex.findAll(trimmed).toList()
            if (matches.isNotEmpty()) {
                val lyricContent = lrcTagRegex.replace(trimmed, "").trim()
                if (lyricContent.isNotEmpty()) {
                    matches.forEach { match ->
                        val min = match.groupValues[1].toLongOrNull() ?: 0L
                        val sec = match.groupValues[2].toLongOrNull() ?: 0L
                        val fracRaw = match.groupValues[3]
                        val millis = when (fracRaw.length) {
                            0 -> 0L
                            1 -> (fracRaw.toLongOrNull() ?: 0L) * 100L
                            2 -> (fracRaw.toLongOrNull() ?: 0L) * 10L
                            else -> (fracRaw.take(3).toLongOrNull() ?: 0L)
                        }
                        val totalMs = (min * 60_000L) + (sec * 1_000L) + millis
                        syncedLines += LyricLine(timestampMs = totalMs, text = lyricContent)
                    }
                }
            } else if (!metadataTagRegex.matches(trimmed)) {
                plainLines += LyricLine(timestampMs = null, text = trimmed)
            }
        }

        return if (syncedLines.isNotEmpty()) {
            LyricsModel(
                mediaId = mediaId,
                rawText = cleaned,
                lines = syncedLines.sortedBy { it.timestampMs ?: 0L },
                isSynced = true,
                sourceLabel = sourceLabel
            )
        } else {
            LyricsModel(
                mediaId = mediaId,
                rawText = cleaned,
                lines = plainLines,
                isSynced = false,
                sourceLabel = sourceLabel
            )
        }
    }

    fun findActiveLineIndex(lines: List<LyricLine>, positionMs: Long): Int {
        if (lines.isEmpty()) return -1
        var activeIdx = -1
        for (i in lines.indices) {
            val ts = lines[i].timestampMs ?: continue
            if (ts <= positionMs) {
                activeIdx = i
            } else {
                break
            }
        }
        return activeIdx
    }

    fun validateAndShiftSrt(rawSrt: String, offsetMs: Long): Result<String> {
        val text = rawSrt.trim()
        if (text.isEmpty()) {
            return Result.failure(IllegalArgumentException("Subtitle file is empty"))
        }
        val matches = srtTimeRegex.findAll(text).toList()
        if (matches.isEmpty()) {
            return Result.failure(IllegalArgumentException("No valid SRT cue timestamps found"))
        }
        val shifted = srtTimeRegex.replace(text) { m ->
            val startMs = toMillis(
                m.groupValues[1].toLong(),
                m.groupValues[2].toLong(),
                m.groupValues[3].toLong(),
                m.groupValues[4].toLong()
            ) + offsetMs
            val endMs = toMillis(
                m.groupValues[5].toLong(),
                m.groupValues[6].toLong(),
                m.groupValues[7].toLong(),
                m.groupValues[8].toLong()
            ) + offsetMs
            "${formatSrtTimestamp(startMs.coerceAtLeast(0L))} --> ${formatSrtTimestamp(endMs.coerceAtLeast(0L))}"
        }
        return Result.success(shifted)
    }

    private fun toMillis(h: Long, m: Long, s: Long, ms: Long): Long =
        (h * 3_600_000L) + (m * 60_000L) + (s * 1_000L) + ms

    private fun formatSrtTimestamp(totalMs: Long): String {
        val safe = totalMs.coerceAtLeast(0L)
        val hours = safe / 3_600_000L
        val minutes = (safe % 3_600_000L) / 60_000L
        val seconds = (safe % 60_000L) / 1_000L
        val millis = safe % 1_000L
        return "%02d:%02d:%02d,%03d".format(hours, minutes, seconds, millis)
    }
}
