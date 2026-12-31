package com.playvo.player.core.ops

import android.util.Log
import com.playvo.player.BuildConfig
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedDeque
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Privacy-safe telemetry sink backed by structured logs and a bounded in-memory ring buffer.
 * Designed so Firebase Crashlytics / Analytics / Performance bridges can attach via [attachSink]
 * in production builds without coupling feature code to specific vendor SDKs.
 */
interface TelemetrySink {
    fun onEvent(name: String, params: Map<String, String>)
    fun onNonFatal(tag: String, errorType: String, message: String)
    fun onCustomKey(key: String, value: String)
}

data class TelemetryRecord(
    val timestampMs: Long,
    val level: String,
    val tag: String,
    val detail: String
)

@Singleton
class AppTelemetry @Inject constructor() {

    private val ringBuffer = ConcurrentLinkedDeque<TelemetryRecord>()
    private val bufferSize = AtomicInteger(0)
    private val customKeys = ConcurrentHashMap<String, String>()

    @Volatile
    private var externalSink: TelemetrySink? = null

    fun attachSink(sink: TelemetrySink?) {
        externalSink = sink
    }

    fun setCustomKey(key: String, value: String) {
        val safeKey = key.take(48)
        val safeVal = sanitize(value).take(120)
        customKeys[safeKey] = safeVal
        externalSink?.onCustomKey(safeKey, safeVal)
    }

    fun logEvent(name: String, params: Map<String, String> = emptyMap()) {
        val safeName = name.take(48)
        val safeParams = params.entries.take(10).associate { (k, v) ->
            k.take(40) to sanitize(v).take(100)
        }
        appendRecord(
            level = "INFO",
            tag = safeName,
            detail = if (safeParams.isEmpty()) "ok" else safeParams.entries.joinToString(",") { "${it.key}=${it.value}" }
        )
        if (BuildConfig.DEBUG) {
            Log.d(TAG, "event=$safeName params=$safeParams")
        }
        externalSink?.onEvent(safeName, safeParams)
    }

    fun recordNonFatal(tag: String, throwable: Throwable, context: String = "") {
        val safeTag = tag.take(40)
        val errorType = throwable.javaClass.simpleName.ifBlank { "Error" }
        val safeMessage = buildString {
            append(errorType)
            if (context.isNotBlank()) {
                append(": ")
                append(sanitize(context).take(80))
            }
            val raw = throwable.message?.let { sanitize(it).take(100) }.orEmpty()
            if (raw.isNotBlank()) {
                append(" (")
                append(raw)
                append(")")
            }
        }
        appendRecord(level = "WARN", tag = safeTag, detail = safeMessage)
        Log.w(TAG, "[$safeTag] $safeMessage")
        externalSink?.onNonFatal(safeTag, errorType, safeMessage)
    }

    fun recordPlaybackError(errorCodeName: String, mimeType: String?, isNetworkStream: Boolean) {
        logEvent(
            name = "playback_error",
            params = mapOf(
                "code" to errorCodeName,
                "mime" to (mimeType?.take(48) ?: "unknown"),
                "network" to isNetworkStream.toString()
            )
        )
    }

    fun recordMetric(name: String, durationMs: Long, extra: Map<String, String> = emptyMap()) {
        val params = extra.toMutableMap().apply {
            put("duration_ms", durationMs.coerceAtLeast(0L).toString())
        }
        logEvent(name, params)
    }

    fun snapshotRecords(limit: Int = MAX_RECORDS): List<TelemetryRecord> =
        ringBuffer.toList().takeLast(limit.coerceIn(1, MAX_RECORDS))

    fun snapshotCustomKeys(): Map<String, String> = customKeys.toMap()

    fun formatRecordsForDiagnostics(): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        val records = snapshotRecords(40)
        if (records.isEmpty()) return "  (no recent telemetry events)"
        return records.joinToString("\n") { rec ->
            "  [${fmt.format(Date(rec.timestampMs))}] ${rec.level}/${rec.tag}: ${rec.detail}"
        }
    }

    private fun appendRecord(level: String, tag: String, detail: String) {
        ringBuffer.addLast(
            TelemetryRecord(
                timestampMs = System.currentTimeMillis(),
                level = level,
                tag = tag,
                detail = detail
            )
        )
        var currentSize = bufferSize.incrementAndGet()
        while (currentSize > MAX_RECORDS) {
            if (ringBuffer.pollFirst() != null) {
                currentSize = bufferSize.decrementAndGet()
            } else {
                bufferSize.decrementAndGet()
                break
            }
        }
    }

    private fun sanitize(input: String): String {
        // Strip potential local file paths, emails, query tokens, and bearer credentials.
        return input
            .replace(Regex("content://[^\\s,;]+"), "content://<redacted>")
            .replace(Regex("file://[^\\s,;]+"), "file://<redacted>")
            .replace(Regex("/(storage|data|sdcard|mnt)/[^\\s,;]+"), "/<path>")
            .replace(Regex("https?://[^\\s?]+\\?[^\\s]+"), "https://<url>")
            .replace(Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}"), "<email>")
            .replace(Regex("(?i)(bearer|token|key|secret|password)=?\\s*[A-Za-z0-9._\\-]{8,}"), "$1=<redacted>")
    }

    companion object {
        private const val TAG = "PlayoTelemetry"
        private const val MAX_RECORDS = 80
    }
}
