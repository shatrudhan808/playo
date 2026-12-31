package com.playvo.player.domain.model

enum class MediaType {
    AUDIO,
    VIDEO
}

data class MediaItemModel(
    val id: String,
    val mediaStoreId: Long,
    val uriString: String,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: Long,
    val folderName: String,
    val folderPath: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val mimeType: String,
    val dateAddedSec: Long,
    val width: Int = 0,
    val height: Int = 0,
    val bitrate: Int = 0,
    val artworkUriString: String? = null,
    val type: MediaType,
    val isFavorite: Boolean = false,
    val lastPositionMs: Long = 0L,
    val playCount: Int = 0,
    val isSafDocument: Boolean = false,
    val genre: String = "",
    val lastPlayedAtMs: Long = 0L,
    val isTrashed: Boolean = false,
    val trashedAtMs: Long = 0L
) {
    val displaySubtitle: String
        get() = when (type) {
            MediaType.AUDIO -> listOfNotNull(
                artist.takeIf { it.isNotBlank() },
                album.takeIf { it.isNotBlank() },
                genre.takeIf { it.isNotBlank() }
            ).joinToString(" • ").ifBlank { folderName }
            MediaType.VIDEO -> buildString {
                if (width > 0 && height > 0) {
                    append("${width}×${height}")
                }
                if (folderName.isNotBlank()) {
                    if (isNotEmpty()) append(" • ")
                    append(folderName)
                }
            }.ifBlank { mimeType }
        }

    val isHdOrHigher: Boolean
        get() = type == MediaType.VIDEO && (width >= 1280 || height >= 720)

    val resumeProgressFraction: Float
        get() = if (durationMs > 0L && lastPositionMs > 0L) {
            (lastPositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
}
