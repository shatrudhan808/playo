package com.playvo.player.core.ops

import android.content.Context
import android.content.Intent
import android.os.Build
import com.playvo.player.BuildConfig
import com.playvo.player.data.local.MediaXDatabase
import dagger.hilt.android.qualifiers.ApplicationContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Builds a privacy-scrubbed diagnostic summary suitable for support tickets or bug reports.
 * Contains NO file paths, media titles, emails, tokens, or account IDs.
 */
@Singleton
class DiagnosticsExporter @Inject constructor(
    @ApplicationContext private val context: Context,
    private val telemetry: AppTelemetry,
    private val featureFlags: RemoteFeatureFlags
) {
    fun buildReport(): String {
        val profile = DevicePerformanceProfile.detect(context)
        val flags = featureFlags.current
        val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss z", Locale.US).format(Date())
        val runtime = Runtime.getRuntime()
        val usedHeapMb = (runtime.totalMemory() - runtime.freeMemory()) / (1024L * 1024L)
        val maxHeapMb = runtime.maxMemory() / (1024L * 1024L)

        return buildString {
            appendLine("Playo Diagnostic Report")
            appendLine("=======================")
            appendLine("Generated: $timestamp")
            appendLine("App: ${BuildConfig.APPLICATION_ID} v${BuildConfig.VERSION_NAME} (code ${BuildConfig.VERSION_CODE})")
            appendLine("Build Type: ${if (BuildConfig.DEBUG) "debug" else "release"}")
            appendLine("Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}")
            appendLine("Performance Tier: ${profile.tierLabel} (lowRam=${profile.isLowRamDevice}, memClass=${profile.memoryClassMb}MB)")
            appendLine("JVM Heap: ${usedHeapMb}MB / ${maxHeapMb}MB")
            appendLine("DB Schema Version: ${MediaXDatabase.SCHEMA_VERSION}")
            appendLine("Feature Flags: ai=${flags.aiCloudEnabled} (quota=${flags.aiDailyQuota}/d), sync=${flags.continuitySyncEnabled}, cast=${flags.castEnabled}, stream=${flags.networkStreamingEnabled}")
            val customKeys = telemetry.snapshotCustomKeys()
            if (customKeys.isNotEmpty()) {
                appendLine()
                appendLine("State Snapshot:")
                customKeys.forEach { (k, v) -> appendLine("  $k=$v") }
            }
            appendLine()
            appendLine("Recent Sanitized Events:")
            appendLine(telemetry.formatRecordsForDiagnostics())
        }
    }

    fun createShareIntent(): Intent {
        val report = buildReport()
        return Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Playo Diagnostic Report v${BuildConfig.VERSION_NAME}")
            putExtra(Intent.EXTRA_TEXT, report)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }
}
