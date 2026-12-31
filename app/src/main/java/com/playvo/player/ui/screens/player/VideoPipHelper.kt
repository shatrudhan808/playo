package com.playvo.player.ui.screens.player

import android.app.Activity
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Rect
import android.graphics.drawable.Icon
import android.os.Build
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.PictureInPictureModeChangedInfo
import androidx.core.content.ContextCompat
import androidx.core.util.Consumer

private const val ACTION_PIP_CONTROL = "com.playvo.player.PIP_CONTROL"
private const val EXTRA_PIP_COMMAND = "pip_command"
private const val CMD_TOGGLE = 1
private const val CMD_NEXT = 2
private const val CMD_PREV = 3

@Composable
fun rememberIsInPipMode(): Boolean {
    val context = LocalContext.current
    val componentActivity = remember(context) { context as? ComponentActivity }
    var isInPipMode by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                componentActivity?.isInPictureInPictureMode == true
            } else false
        )
    }

    DisposableEffect(componentActivity) {
        if (componentActivity == null) return@DisposableEffect onDispose {}
        val listener = Consumer<PictureInPictureModeChangedInfo> { info ->
            isInPipMode = info.isInPictureInPictureMode
        }
        componentActivity.addOnPictureInPictureModeChangedListener(listener)
        onDispose { componentActivity.removeOnPictureInPictureModeChangedListener(listener) }
    }

    return isInPipMode
}

@Composable
fun PipBroadcastAndAutoEnterHandler(
    activity: Activity?,
    shouldAutoEnterPip: Boolean,
    isPlaying: Boolean,
    videoWidth: Int,
    videoHeight: Int,
    sourceBounds: Rect?,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit
) {
    val toggleState by rememberUpdatedState(onTogglePlayPause)
    val nextState by rememberUpdatedState(onSkipNext)
    val prevState by rememberUpdatedState(onSkipPrevious)

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && activity != null) {
        DisposableEffect(activity) {
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(context: Context?, intent: Intent?) {
                    if (intent?.action != ACTION_PIP_CONTROL) return
                    when (intent.getIntExtra(EXTRA_PIP_COMMAND, 0)) {
                        CMD_TOGGLE -> toggleState()
                        CMD_NEXT -> nextState()
                        CMD_PREV -> prevState()
                    }
                }
            }
            ContextCompat.registerReceiver(
                activity,
                receiver,
                IntentFilter(ACTION_PIP_CONTROL),
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            onDispose { runCatching { activity.unregisterReceiver(receiver) } }
        }

        // API 31+ auto-enter PiP param sync
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            DisposableEffect(activity, shouldAutoEnterPip, isPlaying, videoWidth, videoHeight, sourceBounds) {
                val params = buildPipParams(
                    context = activity,
                    isPlaying = isPlaying,
                    videoWidth = videoWidth,
                    videoHeight = videoHeight,
                    sourceBounds = sourceBounds,
                    autoEnter = shouldAutoEnterPip
                )
                runCatching { activity.setPictureInPictureParams(params) }
                onDispose {}
            }
        } else {
            val componentActivity = activity as? ComponentActivity
            DisposableEffect(componentActivity, shouldAutoEnterPip, isPlaying, videoWidth, videoHeight, sourceBounds) {
                if (componentActivity == null || !shouldAutoEnterPip) return@DisposableEffect onDispose {}
                val leaveListener = Runnable {
                    enterPictureInPictureNow(activity, isPlaying, videoWidth, videoHeight, sourceBounds)
                }
                componentActivity.addOnUserLeaveHintListener(leaveListener)
                onDispose { componentActivity.removeOnUserLeaveHintListener(leaveListener) }
            }
        }
    }
}

fun enterPictureInPictureNow(
    activity: Activity?,
    isPlaying: Boolean,
    videoWidth: Int,
    videoHeight: Int,
    sourceBounds: Rect?
): Boolean {
    if (activity == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
    val params = buildPipParams(
        context = activity,
        isPlaying = isPlaying,
        videoWidth = videoWidth,
        videoHeight = videoHeight,
        sourceBounds = sourceBounds,
        autoEnter = false
    )
    return runCatching {
        activity.enterPictureInPictureMode(params)
    }.getOrDefault(false)
}

@RequiresApi(Build.VERSION_CODES.O)
private fun buildPipParams(
    context: Context,
    isPlaying: Boolean,
    videoWidth: Int,
    videoHeight: Int,
    sourceBounds: Rect?,
    autoEnter: Boolean
): PictureInPictureParams {
    val ratio = if (videoWidth > 0 && videoHeight > 0) {
        val raw = videoWidth.toFloat() / videoHeight.toFloat()
        if (raw in 0.42f..2.38f) Rational(videoWidth, videoHeight) else Rational(16, 9)
    } else {
        Rational(16, 9)
    }

    val actions = listOf(
        createPipAction(context, android.R.drawable.ic_media_previous, "Previous", CMD_PREV),
        createPipAction(
            context,
            if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
            if (isPlaying) "Pause" else "Play",
            CMD_TOGGLE
        ),
        createPipAction(context, android.R.drawable.ic_media_next, "Next", CMD_NEXT)
    )

    val builder = PictureInPictureParams.Builder()
        .setAspectRatio(ratio)
        .setActions(actions)

    if (sourceBounds != null && !sourceBounds.isEmpty) {
        builder.setSourceRectHint(sourceBounds)
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        builder.setAutoEnterEnabled(autoEnter)
    }
    return builder.build()
}

@RequiresApi(Build.VERSION_CODES.O)
private fun createPipAction(
    context: Context,
    iconRes: Int,
    title: String,
    command: Int
): RemoteAction {
    val intent = Intent(ACTION_PIP_CONTROL)
        .setPackage(context.packageName)
        .putExtra(EXTRA_PIP_COMMAND, command)
    val pendingIntent = PendingIntent.getBroadcast(
        context,
        command,
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
    return RemoteAction(
        Icon.createWithResource(context, iconRes),
        title,
        title,
        pendingIntent
    )
}
