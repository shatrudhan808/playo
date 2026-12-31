package com.playvo.player.player

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.view.PixelCopy
import android.view.SurfaceView
import android.view.TextureView
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.coroutines.resume

object MediaScreenshotSaver {

    @OptIn(UnstableApi::class)
    suspend fun captureAndSaveFrame(
        context: Context,
        playerView: PlayerView?,
        mediaTitle: String
    ): Result<String> {
        val surface = playerView?.videoSurfaceView
            ?: return Result.failure(IllegalStateException("Video frame is not ready yet"))

        val bitmap = captureVideoSurfaceBitmap(surface)
            ?: return Result.failure(IllegalStateException("Could not capture current video frame"))

        return withContext(Dispatchers.IO) {
            try {
                val safeTitle = mediaTitle
                    .replace(Regex("[^A-Za-z0-9._-]"), "_")
                    .trim('_')
                    .take(36)
                    .ifBlank { "Playo" }
                val fileName = "${safeTitle}_${System.currentTimeMillis()}.png"

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val values = ContentValues().apply {
                        put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                        put(
                            MediaStore.Images.Media.RELATIVE_PATH,
                            "${Environment.DIRECTORY_PICTURES}/Playo"
                        )
                        put(MediaStore.Images.Media.IS_PENDING, 1)
                    }
                    val resolver = context.contentResolver
                    val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                        ?: return@withContext Result.failure(IllegalStateException("Unable to create image entry"))

                    val written = runCatching {
                        resolver.openOutputStream(uri)?.use { out ->
                            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                        } ?: false
                    }.getOrDefault(false)

                    if (!written) {
                        resolver.delete(uri, null, null)
                        return@withContext Result.failure(IllegalStateException("Failed to write screenshot"))
                    }

                    values.clear()
                    values.put(MediaStore.Images.Media.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                    Result.success("Saved screenshot to Pictures/Playo")
                } else {
                    val dir = File(
                        context.getExternalFilesDir(Environment.DIRECTORY_PICTURES),
                        "Playo"
                    )
                    if (!dir.exists()) dir.mkdirs()
                    val outFile = File(dir, fileName)
                    FileOutputStream(outFile).use { out ->
                        if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                            return@withContext Result.failure(IllegalStateException("Failed to encode screenshot"))
                        }
                    }
                    Result.success("Saved screenshot: ${outFile.name}")
                }
            } finally {
                if (!bitmap.isRecycled) {
                    bitmap.recycle()
                }
            }
        }
    }

    private suspend fun captureVideoSurfaceBitmap(videoSurface: android.view.View): Bitmap? =
        withContext(Dispatchers.Main.immediate) {
            when (videoSurface) {
                is TextureView -> {
                    if (videoSurface.width <= 0 || videoSurface.height <= 0) null
                    else videoSurface.bitmap
                }
                is SurfaceView -> {
                    val w = videoSurface.width
                    val h = videoSurface.height
                    if (w <= 0 || h <= 0 || videoSurface.holder.surface?.isValid != true) {
                        null
                    } else {
                        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                        val copyResult = suspendCancellableCoroutine { cont ->
                            runCatching {
                                PixelCopy.request(
                                    videoSurface,
                                    bmp,
                                    { result ->
                                        if (cont.isActive) cont.resume(result)
                                    },
                                    Handler(Looper.getMainLooper())
                                )
                            }.onFailure {
                                if (cont.isActive) cont.resume(PixelCopy.ERROR_UNKNOWN)
                            }
                        }
                        if (copyResult == PixelCopy.SUCCESS) {
                            bmp
                        } else {
                            if (!bmp.isRecycled) bmp.recycle()
                            null
                        }
                    }
                }
                else -> null
            }
        }
}
