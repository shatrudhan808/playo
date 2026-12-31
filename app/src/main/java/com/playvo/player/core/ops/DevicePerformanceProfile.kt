package com.playvo.player.core.ops

import android.app.ActivityManager
import android.content.Context

data class DevicePerformanceProfile(
    val isLowRamDevice: Boolean,
    val memoryClassMb: Int,
    val coilMemoryCachePercent: Double,
    val coilDiskCacheBytes: Long,
    val disableHeavyVisualEffects: Boolean
) {
    val tierLabel: String
        get() = when {
            isLowRamDevice || memoryClassMb <= 192 -> "LOW_RAM"
            memoryClassMb <= 384 -> "STANDARD"
            else -> "HIGH"
        }

    companion object {
        fun detect(context: Context): DevicePerformanceProfile {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val isLowRam = runCatching { am?.isLowRamDevice ?: false }.getOrDefault(false)
            val memClass = runCatching { am?.memoryClass ?: 256 }.getOrDefault(256)
            val constrained = isLowRam || memClass <= 192
            return DevicePerformanceProfile(
                isLowRamDevice = isLowRam,
                memoryClassMb = memClass,
                coilMemoryCachePercent = if (constrained) 0.12 else 0.22,
                coilDiskCacheBytes = if (constrained) 32L * 1024L * 1024L else 64L * 1024L * 1024L,
                disableHeavyVisualEffects = constrained
            )
        }
    }
}
