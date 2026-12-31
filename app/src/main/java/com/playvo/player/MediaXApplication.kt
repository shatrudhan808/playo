package com.playvo.player

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.VideoFrameDecoder
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.playvo.player.core.ops.AppTelemetry
import com.playvo.player.core.ops.DevicePerformanceProfile
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class MediaXApplication : Application(), Configuration.Provider, ImageLoaderFactory {

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    @Inject
    lateinit var telemetry: AppTelemetry

    lateinit var performanceProfile: DevicePerformanceProfile
        private set

    override fun onCreate() {
        super.onCreate()
        performanceProfile = DevicePerformanceProfile.detect(this)
        telemetry.setCustomKey("perf_tier", performanceProfile.tierLabel)
        telemetry.setCustomKey("mem_class_mb", performanceProfile.memoryClassMb.toString())
        telemetry.logEvent("app_start", mapOf("tier" to performanceProfile.tierLabel))
    }

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    override fun newImageLoader(): ImageLoader {
        val profile = if (::performanceProfile.isInitialized) {
            performanceProfile
        } else {
            DevicePerformanceProfile.detect(this)
        }
        return ImageLoader.Builder(this)
            .components {
                add(VideoFrameDecoder.Factory())
            }
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(profile.coilMemoryCachePercent)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("coil_media_cache"))
                    .maxSizeBytes(profile.coilDiskCacheBytes)
                    .build()
            }
            .respectCacheHeaders(false)
            .crossfade(if (profile.disableHeavyVisualEffects) 0 else 150)
            .build()
    }
}
