package com.playvo.player.ai

import com.playvo.player.core.ops.AppTelemetry
import com.playvo.player.core.ops.RemoteFeatureFlags
import java.security.MessageDigest
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Protects cloud AI spend and reliability at scale with:
 * 1. Remote kill-switch check ([RemoteFeatureFlags.current.aiCloudEnabled])
 * 2. Daily per-device soft quota ([RemoteFeatureFlags.current.aiDailyQuota])
 * 3. Bounded in-memory SHA-256 prompt-hash response cache (24h TTL)
 */
@Singleton
class AiUsageGuard @Inject constructor(
    private val featureFlags: RemoteFeatureFlags,
    private val telemetry: AppTelemetry
) {
    private data class CacheEntry(val payload: String, val storedAtMs: Long)

    private val lock = Any()
    private var quotaDayEpoch: Long = LocalDate.now().toEpochDay()
    private var dailyCount: Int = 0
    private val responseCache = ConcurrentHashMap<String, CacheEntry>()

    fun ensureAllowed(operation: String) {
        val flags = featureFlags.current
        if (!flags.aiCloudEnabled) {
            telemetry.logEvent("ai_blocked_killswitch", mapOf("op" to operation))
            throw AiProviderException("Cloud AI is temporarily paused. Switch to offline mode to continue.")
        }
        synchronized(lock) {
            val today = LocalDate.now().toEpochDay()
            if (today != quotaDayEpoch) {
                quotaDayEpoch = today
                dailyCount = 0
            }
            if (dailyCount >= flags.aiDailyQuota) {
                telemetry.logEvent("ai_quota_reached", mapOf("op" to operation, "limit" to flags.aiDailyQuota.toString()))
                throw AiProviderException(
                    "Daily AI limit reached (${flags.aiDailyQuota}/day). Try again tomorrow or use offline summaries."
                )
            }
            dailyCount++
        }
    }

    fun getCached(operation: String, prompt: String): String? {
        val key = cacheKey(operation, prompt)
        val entry = responseCache[key] ?: return null
        if (System.currentTimeMillis() - entry.storedAtMs > CACHE_TTL_MS) {
            responseCache.remove(key)
            return null
        }
        telemetry.logEvent("ai_cache_hit", mapOf("op" to operation))
        return entry.payload
    }

    fun putCached(operation: String, prompt: String, response: String) {
        if (response.isBlank()) return
        if (responseCache.size >= MAX_CACHE_ENTRIES) {
            val oldest = responseCache.entries.minByOrNull { it.value.storedAtMs }?.key
            if (oldest != null) responseCache.remove(oldest)
        }
        responseCache[cacheKey(operation, prompt)] = CacheEntry(response, System.currentTimeMillis())
    }

    fun remainingToday(): Int = synchronized(lock) {
        val today = LocalDate.now().toEpochDay()
        val used = if (today == quotaDayEpoch) dailyCount else 0
        (featureFlags.current.aiDailyQuota - used).coerceAtLeast(0)
    }

    private fun cacheKey(operation: String, prompt: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("$operation|$prompt".toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    companion object {
        private const val CACHE_TTL_MS = 24L * 60L * 60L * 1000L
        private const val MAX_CACHE_ENTRIES = 64
    }
}
