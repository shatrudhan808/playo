package com.playvo.player.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import com.playvo.player.domain.model.MediaTrackInfo

internal object PlayerTrackMapper {

    @OptIn(UnstableApi::class)
    fun extractTracks(tracks: Tracks): Pair<List<MediaTrackInfo>, List<MediaTrackInfo>> {
        val audio = mutableListOf<MediaTrackInfo>()
        val subtitles = mutableListOf<MediaTrackInfo>()
        tracks.groups.forEachIndexed { groupIdx, group ->
            if (group.type == C.TRACK_TYPE_AUDIO) {
                for (trackIdx in 0 until group.length) {
                    if (!group.isTrackSupported(trackIdx)) continue
                    val fmt = group.getTrackFormat(trackIdx)
                    val lang = fmt.language?.uppercase()?.takeIf { it != "UND" } ?: "Audio"
                    val chLabel = when (fmt.channelCount) {
                        1 -> "Mono"
                        2 -> "Stereo"
                        6 -> "5.1"
                        8 -> "7.1"
                        in 1..Int.MAX_VALUE -> "${fmt.channelCount}ch"
                        else -> ""
                    }
                    val label = listOfNotNull(
                        fmt.label,
                        lang,
                        chLabel.takeIf { it.isNotEmpty() }
                    ).distinct().joinToString(" • ")
                    audio += MediaTrackInfo(
                        groupIndex = groupIdx,
                        trackIndex = trackIdx,
                        trackId = fmt.id ?: "a_${groupIdx}_$trackIdx",
                        label = label.ifBlank { "Audio Track ${audio.size + 1}" },
                        language = fmt.language,
                        mimeType = fmt.sampleMimeType,
                        isSelected = group.isTrackSelected(trackIdx),
                        channelCount = fmt.channelCount.coerceAtLeast(0),
                        sampleRate = fmt.sampleRate.coerceAtLeast(0)
                    )
                }
            } else if (group.type == C.TRACK_TYPE_TEXT) {
                for (trackIdx in 0 until group.length) {
                    if (!group.isTrackSupported(trackIdx)) continue
                    val fmt = group.getTrackFormat(trackIdx)
                    val isExt = fmt.label?.contains("External", ignoreCase = true) == true ||
                        fmt.id?.contains("external", ignoreCase = true) == true
                    val lang = fmt.language?.uppercase()?.takeIf { it != "UND" }
                    val label = listOfNotNull(fmt.label, lang).distinct().joinToString(" • ")
                    subtitles += MediaTrackInfo(
                        groupIndex = groupIdx,
                        trackIndex = trackIdx,
                        trackId = fmt.id ?: "s_${groupIdx}_$trackIdx",
                        label = label.ifBlank { "Subtitle ${subtitles.size + 1}" },
                        language = fmt.language,
                        mimeType = fmt.sampleMimeType,
                        isSelected = group.isTrackSelected(trackIdx),
                        isExternal = isExt
                    )
                }
            }
        }
        return audio to subtitles
    }
}
