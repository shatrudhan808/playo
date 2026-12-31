package com.playvo.player.util

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.playvo.player.BuildConfig
import com.playvo.player.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.File

object AppShareHelper {

    private const val SHARED_APP_DIR = "shared_app"
    private const val APK_MIME_TYPE = "application/vnd.android.package-archive"

    fun buildShareInviteMessage(context: Context): String {
        val packageName = context.packageName
        return "Try Playo v${BuildConfig.VERSION_NAME} — a fast, dark-theme video & music player with gesture controls, equalizer, and offline playback.\nhttps://play.google.com/store/apps/details?id=$packageName"
    }

    fun buildShareLinkIntent(context: Context): Intent {
        return Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, context.getString(R.string.app_name))
            putExtra(Intent.EXTRA_TEXT, buildShareInviteMessage(context))
        }
    }

    fun hasSplitApks(context: Context): Boolean {
        val info = context.applicationInfo ?: return false
        return !info.splitPublicSourceDirs.isNullOrEmpty() || !info.splitSourceDirs.isNullOrEmpty()
    }

    suspend fun prepareAppApkFile(context: Context): File? = withContext(Dispatchers.IO) {
        if (hasSplitApks(context)) {
            return@withContext null
        }
        val sourcePath = context.applicationInfo?.publicSourceDir
            ?: context.applicationInfo?.sourceDir
            ?: return@withContext null
        val sourceFile = File(sourcePath)
        if (!sourceFile.exists() || !sourceFile.canRead() || sourceFile.length() <= 0L) {
            return@withContext null
        }
        val shareDir = File(context.cacheDir, SHARED_APP_DIR).apply { mkdirs() }
        shareDir.listFiles()?.forEach { old ->
            if (old.isFile && old.name.endsWith(".apk")) {
                old.delete()
            }
        }
        val targetFile = File(shareDir, "Playo-v${BuildConfig.VERSION_NAME}.apk")
        val buffer = ByteArray(64 * 1024)
        sourceFile.inputStream().use { input ->
            targetFile.outputStream().use { output ->
                while (true) {
                    if (!currentCoroutineContext().isActive) {
                        targetFile.delete()
                        return@withContext null
                    }
                    val read = input.read(buffer)
                    if (read <= 0) break
                    output.write(buffer, 0, read)
                }
            }
        }
        targetFile.takeIf { it.exists() && it.length() > 0L }
    }

    fun buildShareApkIntent(context: Context, apkFile: File): Intent {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        return Intent(Intent.ACTION_SEND).apply {
            type = APK_MIME_TYPE
            putExtra(Intent.EXTRA_SUBJECT, "Playo v${BuildConfig.VERSION_NAME}")
            putExtra(
                Intent.EXTRA_TEXT,
                "Install Playo v${BuildConfig.VERSION_NAME} media player."
            )
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newRawUri(apkFile.name, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    fun shareAppInvite(
        context: Context,
        onError: (String) -> Unit
    ) {
        val chooser = Intent.createChooser(
            buildShareLinkIntent(context),
            context.getString(R.string.share_app_chooser_title)
        )
        runCatching {
            context.startActivity(chooser)
        }.onFailure {
            onError(context.getString(R.string.share_app_no_receiver))
        }
    }

    suspend fun shareAppApk(
        context: Context,
        onError: (String) -> Unit
    ) {
        if (hasSplitApks(context)) {
            onError("This install uses Play Store split bundles. Sharing the invite link instead so recipients get a working installer.")
            shareAppInvite(context, onError)
            return
        }
        val apkFile = runCatching { prepareAppApkFile(context) }.getOrNull()
        if (apkFile == null) {
            onError(context.getString(R.string.share_app_apk_unavailable))
            return
        }
        val sendIntent = runCatching { buildShareApkIntent(context, apkFile) }.getOrNull()
        if (sendIntent == null) {
            onError(context.getString(R.string.share_app_apk_unavailable))
            return
        }
        val chooser = Intent.createChooser(
            sendIntent,
            context.getString(R.string.share_app_apk_chooser_title)
        ).apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching {
            context.startActivity(chooser)
        }.onFailure {
            onError(context.getString(R.string.share_app_no_receiver))
        }
    }

    fun copyInviteToClipboard(context: Context): String {
        val message = buildShareInviteMessage(context)
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText(context.getString(R.string.app_name), message))
        return message
    }
}
