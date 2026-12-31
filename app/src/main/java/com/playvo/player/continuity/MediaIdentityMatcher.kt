package com.playvo.player.continuity

import com.playvo.player.domain.model.MediaItemModel
import com.playvo.player.domain.model.MediaType
import java.security.MessageDigest
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

@Singleton
class MediaIdentityMatcher @Inject constructor() {

    /**
     * Private Vault media must never leave the device or enter Continuity metadata sync.
     */
    fun isEligibleForContinuity(item: MediaItemModel): Boolean {
        if (item.uriString.startsWith("vault://", ignoreCase = true)) return false
        if (item.id.startsWith("vault", ignoreCase = true)) return false
        if (item.folderName.equals("Private Vault", ignoreCase = true)) return false
        if (item.title.isBlank()) return false
        return true
    }

    fun computeFingerprint(item: MediaItemModel): String {
        val normTitle = normalizeToken(item.title)
        val normArtist = normalizeToken(item.artist)
        val normAlbum = normalizeToken(item.album)
        val durationBucketSec = ((item.durationMs.coerceAtLeast(0L)) / 2_000L) * 2L
        val canonical = "${item.type.name}|$normTitle|$normArtist|$normAlbum|$durationBucketSec"
        return sha256Fingerprint(canonical)
    }

    fun findBestLocalMatch(
        fingerprint: String,
        title: String,
        artist: String,
        album: String,
        durationMs: Long,
        localLibrary: List<MediaItemModel>
    ): MediaItemModel? {
        val eligible = localLibrary.filter { isEligibleForContinuity(it) }
        eligible.firstOrNull { computeFingerprint(it) == fingerprint }?.let { return it }

        val targetTitle = normalizeToken(title)
        if (targetTitle.isBlank()) return null
        val targetArtist = normalizeToken(artist)
        val targetAlbum = normalizeToken(album)

        return eligible
            .filter { normalizeToken(it.title) == targetTitle }
            .maxByOrNull { candidate ->
                var score = 100
                if (targetArtist.isNotBlank() && normalizeToken(candidate.artist) == targetArtist) score += 40
                if (targetAlbum.isNotBlank() && normalizeToken(candidate.album) == targetAlbum) score += 20
                val deltaMs = abs(candidate.durationMs - durationMs)
                if (durationMs > 0L && candidate.durationMs > 0L && deltaMs <= 3_000L) score += 30
                score
            }
    }

    fun normalizeToken(raw: String): String =
        raw.lowercase(Locale.US)
            .replace(Regex("\\.(mp4|mkv|avi|mov|mp3|flac|aac|m4a|wav|ogg|opus)$"), "")
            .replace(Regex("[^a-z0-9]+"), " ")
            .trim()

    fun sha256Fingerprint(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        val hex = digest.take(12).joinToString("") { "%02x".format(it) }
        return "fp_$hex"
    }

    fun safeMediaTypeName(type: MediaType): String = when (type) {
        MediaType.AUDIO -> "AUDIO"
        MediaType.VIDEO -> "VIDEO"
    }
}
