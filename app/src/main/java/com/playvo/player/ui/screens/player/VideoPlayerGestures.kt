package com.playvo.player.ui.screens.player

import android.app.Activity
import android.media.AudioManager
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.testTag
import com.playvo.player.domain.model.VideoGestureConfig
import com.playvo.player.util.MediaFormatters
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

private const val TAP_SEEK_BURST_WINDOW_MS = 1_000L

private fun classifyTapZone(x: Float, width: Float): Int = when {
    x < width * 0.40f -> -1
    x > width * 0.60f -> 1
    else -> 0
}

private suspend fun AwaitPointerEventScope.awaitTapRelease(
    down: PointerInputChange,
    touchSlop: Float
): PointerInputChange? {
    val startPos = down.position
    while (true) {
        val event = awaitPointerEvent()
        if (event.changes.count { it.pressed } > 1) {
            return null
        }
        val change = event.changes.firstOrNull { it.id == down.id } ?: return null
        if (!change.pressed) {
            return if (change.isConsumed) null else change
        }
        if (change.isConsumed) {
            return null
        }
        val dx = change.position.x - startPos.x
        val dy = change.position.y - startPos.y
        if (abs(dx) > touchSlop || abs(dy) > touchSlop) {
            return null
        }
    }
}

@Composable
fun VideoPlayerGestureLayer(
    isLocked: Boolean,
    gestureConfig: VideoGestureConfig,
    seekIntervalSec: Int,
    currentPositionMs: Long,
    durationMs: Long,
    totalWidthPx: Float,
    totalHeightPx: Float,
    activity: Activity?,
    audioManager: AudioManager,
    brightnessLevel: Float,
    zoomScale: Float,
    volumeBoostGainMb: Int = 0,
    onVolumeBoostGainChange: (Int) -> Unit = {},
    onBrightnessChange: (Float) -> Unit,
    onVolumeHud: (String) -> Unit,
    onBrightnessHud: (String) -> Unit,
    onSeekFeedback: (String) -> Unit,
    onSpeedBoostChange: (Boolean) -> Unit,
    onZoomPanChange: (scale: Float, offsetX: Float, offsetY: Float) -> Unit,
    onSingleTap: () -> Unit,
    onSeekByInterval: (forward: Boolean) -> Unit,
    onSeekTo: (Long) -> Unit,
    onTogglePlayPause: () -> Unit
) {
    val latestIsLocked by rememberUpdatedState(isLocked)
    val latestGestureConfig by rememberUpdatedState(gestureConfig)
    val latestSeekIntervalSec by rememberUpdatedState(seekIntervalSec)
    val latestPositionMs by rememberUpdatedState(currentPositionMs)
    val latestDurationMs by rememberUpdatedState(durationMs)
    val latestWidthPx by rememberUpdatedState(totalWidthPx)
    val latestHeightPx by rememberUpdatedState(totalHeightPx)
    val latestActivity by rememberUpdatedState(activity)
    val latestBrightness by rememberUpdatedState(brightnessLevel)
    val latestZoomScale by rememberUpdatedState(zoomScale)
    val latestVolumeBoostGainMb by rememberUpdatedState(volumeBoostGainMb)

    val latestOnVolumeBoostGainChange by rememberUpdatedState(onVolumeBoostGainChange)
    val latestOnBrightnessChange by rememberUpdatedState(onBrightnessChange)
    val latestOnVolumeHud by rememberUpdatedState(onVolumeHud)
    val latestOnBrightnessHud by rememberUpdatedState(onBrightnessHud)
    val latestOnSeekFeedback by rememberUpdatedState(onSeekFeedback)
    val latestOnSpeedBoostChange by rememberUpdatedState(onSpeedBoostChange)
    val latestOnZoomPanChange by rememberUpdatedState(onZoomPanChange)
    val latestOnSingleTap by rememberUpdatedState(onSingleTap)
    val latestOnSeekByInterval by rememberUpdatedState(onSeekByInterval)
    val latestOnSeekTo by rememberUpdatedState(onSeekTo)
    val latestOnTogglePlayPause by rememberUpdatedState(onTogglePlayPause)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .testTag("video_player_gesture_layer")
            .pointerInput(Unit) {
                var lastBurstZone = 0
                var lastBurstSec = 0
                var burstExpireUptimeMs = 0L

                awaitEachGesture {
                    val firstDown = awaitFirstDown(requireUnconsumed = false)
                    val touchSlop = viewConfiguration.touchSlop.coerceAtLeast(8f)
                    val width = size.width.toFloat().takeIf { it > 1f } ?: latestWidthPx.coerceAtLeast(1f)
                    val firstZone = classifyTapZone(firstDown.position.x, width)
                    val isLockedNow = latestIsLocked
                    val configNow = latestGestureConfig
                    val interval = latestSeekIntervalSec

                    var triggeredLongPress = false
                    val firstUp = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                        awaitTapRelease(firstDown, touchSlop)
                    }
                    if (firstUp == null) {
                        // Either still held down (long press) or cancelled by drag/pinch
                        val stillPressed = currentEvent.changes.any { it.id == firstDown.id && it.pressed }
                        val dx = currentEvent.changes.firstOrNull { it.id == firstDown.id }
                            ?.let { it.position.x - firstDown.position.x } ?: 0f
                        val dy = currentEvent.changes.firstOrNull { it.id == firstDown.id }
                            ?.let { it.position.y - firstDown.position.y } ?: 0f
                        if (stillPressed && abs(dx) <= touchSlop && abs(dy) <= touchSlop &&
                            !isLockedNow && configNow.longPressSpeedBoostEnabled
                        ) {
                            triggeredLongPress = true
                            latestOnSpeedBoostChange(true)
                            waitForUpOrCancellation()
                            latestOnSpeedBoostChange(false)
                        }
                        if (triggeredLongPress || !stillPressed) {
                            lastBurstZone = 0
                            lastBurstSec = 0
                            burstExpireUptimeMs = 0L
                        }
                        return@awaitEachGesture
                    }

                    // Active tap-seek burst: every additional tap on the same side adds +interval / -interval immediately
                    val inActiveBurst = !isLockedNow &&
                        configNow.doubleTapSeekEnabled &&
                        firstZone != 0 &&
                        firstZone == lastBurstZone &&
                        firstDown.uptimeMillis <= burstExpireUptimeMs

                    if (inActiveBurst) {
                        lastBurstSec += interval
                        burstExpireUptimeMs = firstUp.uptimeMillis + TAP_SEEK_BURST_WINDOW_MS
                        val sign = if (firstZone > 0) "+" else "-"
                        latestOnSeekByInterval(firstZone > 0)
                        latestOnSeekFeedback("$sign${lastBurstSec}s")
                        return@awaitEachGesture
                    }

                    // Not in a burst for this zone: wait for a second tap within doubleTapTimeoutMillis
                    val secondDown = withTimeoutOrNull(viewConfiguration.doubleTapTimeoutMillis) {
                        awaitFirstDown(requireUnconsumed = false)
                    }

                    if (secondDown == null) {
                        lastBurstZone = 0
                        lastBurstSec = 0
                        burstExpireUptimeMs = 0L
                        latestOnSingleTap()
                        return@awaitEachGesture
                    }

                    val secondUp = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                        awaitTapRelease(secondDown, touchSlop)
                    }
                    if (secondUp == null) {
                        return@awaitEachGesture
                    }

                    if (isLockedNow) {
                        latestOnSingleTap()
                        return@awaitEachGesture
                    }

                    val secondZone = classifyTapZone(secondDown.position.x, width)
                    when {
                        configNow.doubleTapSeekEnabled && secondZone == -1 -> {
                            lastBurstZone = -1
                            lastBurstSec = interval
                            burstExpireUptimeMs = secondUp.uptimeMillis + TAP_SEEK_BURST_WINDOW_MS
                            latestOnSeekByInterval(false)
                            latestOnSeekFeedback("-${interval}s")
                        }
                        configNow.doubleTapSeekEnabled && secondZone == 1 -> {
                            lastBurstZone = 1
                            lastBurstSec = interval
                            burstExpireUptimeMs = secondUp.uptimeMillis + TAP_SEEK_BURST_WINDOW_MS
                            latestOnSeekByInterval(true)
                            latestOnSeekFeedback("+${interval}s")
                        }
                        configNow.doubleTapPlayPauseEnabled -> {
                            lastBurstZone = 0
                            lastBurstSec = 0
                            burstExpireUptimeMs = 0L
                            latestOnTogglePlayPause()
                        }
                        else -> {
                            latestOnSingleTap()
                        }
                    }
                }
            }
            .pointerInput(audioManager) {
                awaitEachGesture {
                    val firstDown = awaitFirstDown(requireUnconsumed = false)
                    val startX = firstDown.position.x
                    var totalDx = 0f
                    var totalDy = 0f
                    var dragMode = 0 // 0=undecided, 1=horizontalSeek, 2=leftBrightness, 3=rightVolume, 4=pinchZoom
                    var dragStartPosMs = latestPositionMs
                    var accumulatedSeekMs = 0f
                    var localBrightness = latestBrightness
                    var localVolumePercent = 0f
                    var lastSentBoostMb = latestVolumeBoostGainMb
                    val touchSlop = viewConfiguration.touchSlop.coerceAtLeast(8f)

                    fun applyVolumeSwipe(dy: Float, viewportHeight: Float) {
                        val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                        localVolumePercent = (localVolumePercent + (-dy / (viewportHeight * 0.65f)) * 200f)
                            .coerceIn(0f, 200f)
                        val displayPercent = localVolumePercent.roundToInt().coerceIn(0, 200)
                        if (displayPercent <= 100) {
                            val targetVol = ((displayPercent / 100f) * maxVol).roundToInt().coerceIn(0, maxVol)
                            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetVol, 0)
                            if (lastSentBoostMb != 0) {
                                lastSentBoostMb = 0
                                latestOnVolumeBoostGainChange(0)
                            }
                        } else {
                            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, maxVol, 0)
                            val normalizedBoost = ((displayPercent - 100) / 100.0).coerceIn(0.0, 1.0)
                            val targetBoostMb = (Math.pow(normalizedBoost, 0.75) * 1200.0)
                                .roundToInt()
                                .coerceIn(0, 1200)
                            if (targetBoostMb != lastSentBoostMb) {
                                lastSentBoostMb = targetBoostMb
                                latestOnVolumeBoostGainChange(targetBoostMb)
                            }
                        }
                        latestOnVolumeHud("$displayPercent%")
                    }

                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val activeChanges = event.changes.filter { it.pressed }
                            if (activeChanges.isEmpty()) {
                                break
                            }

                            if (latestIsLocked) {
                                continue
                            }

                            val config = latestGestureConfig
                            val width = size.width.toFloat().takeIf { it > 1f } ?: latestWidthPx.coerceAtLeast(1f)
                            val height = size.height.toFloat().takeIf { it > 1f } ?: latestHeightPx.coerceAtLeast(1f)

                            if (activeChanges.size >= 2) {
                                if (config.pinchZoomEnabled) {
                                    dragMode = 4
                                    val zoom = event.calculateZoom()
                                    val pan = event.calculatePan()
                                    if (zoom != 1f || latestZoomScale > 1.01f) {
                                        latestOnZoomPanChange(zoom, pan.x, pan.y)
                                    }
                                    event.changes.forEach { it.consume() }
                                }
                                continue
                            }

                            val primaryChange = activeChanges.firstOrNull { it.id == firstDown.id }
                                ?: activeChanges.first()
                            val delta = primaryChange.positionChange()
                            if (delta.x == 0f && delta.y == 0f) {
                                continue
                            }

                            if (dragMode == 4) {
                                if (config.pinchZoomEnabled && latestZoomScale > 1.01f) {
                                    latestOnZoomPanChange(1f, delta.x, delta.y)
                                    primaryChange.consume()
                                }
                                continue
                            }

                            if (dragMode == 0) {
                                totalDx += delta.x
                                totalDy += delta.y
                                val absX = abs(totalDx)
                                val absY = abs(totalDy)
                                if (absX < touchSlop && absY < touchSlop) {
                                    continue
                                }
                                dragMode = if (absX > absY * 1.15f) {
                                    if (config.horizontalSwipeSeekEnabled) {
                                        dragStartPosMs = latestPositionMs
                                        accumulatedSeekMs = 0f
                                        1
                                    } else {
                                        0
                                    }
                                } else {
                                    when {
                                        startX < width * 0.5f && config.verticalSwipeBrightnessEnabled -> {
                                            localBrightness = latestBrightness
                                            2
                                        }
                                        startX >= width * 0.5f && config.verticalSwipeVolumeEnabled -> {
                                            val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                                            val curVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).coerceIn(0, maxVol)
                                            lastSentBoostMb = latestVolumeBoostGainMb
                                            localVolumePercent = if (curVol >= maxVol && lastSentBoostMb > 0) {
                                                100f + (lastSentBoostMb.coerceIn(0, 1500) / 1500f) * 100f
                                            } else {
                                                (curVol.toFloat() / maxVol) * 100f
                                            }
                                            3
                                        }
                                        else -> 0
                                    }
                                }
                                if (dragMode == 0) {
                                    continue
                                }
                                // Apply initial movement beyond slop immediately
                                val initialDx = if (dragMode == 1) totalDx else delta.x
                                val initialDy = if (dragMode == 2 || dragMode == 3) totalDy else delta.y
                                when (dragMode) {
                                    1 -> {
                                        val effectiveDuration = latestDurationMs.takeIf { it > 0L } ?: 120_000L
                                        val fullSpanMs = effectiveDuration.coerceIn(30_000L, 180_000L)
                                        accumulatedSeekMs = (initialDx / width) * fullSpanMs
                                        val maxTarget = latestDurationMs.takeIf { it > 0L } ?: Long.MAX_VALUE
                                        val target = (dragStartPosMs + accumulatedSeekMs.roundToLong())
                                            .coerceIn(0L, maxTarget)
                                        val deltaSec = (accumulatedSeekMs / 1_000f).roundToInt()
                                        val sign = if (deltaSec >= 0) "+" else ""
                                        latestOnSeekFeedback("$sign${deltaSec}s (${MediaFormatters.formatDuration(target)})")
                                    }
                                    2 -> {
                                        val deltaFraction = -initialDy / (height * 0.7f)
                                        localBrightness = (localBrightness + deltaFraction).coerceIn(0.05f, 1f)
                                        latestOnBrightnessChange(localBrightness)
                                        latestActivity?.window?.let { w ->
                                            val lp = w.attributes
                                            lp.screenBrightness = localBrightness
                                            w.attributes = lp
                                        }
                                        latestOnBrightnessHud("${(localBrightness * 100).roundToInt()}%")
                                    }
                                    3 -> applyVolumeSwipe(initialDy, height)
                                }
                                primaryChange.consume()
                                continue
                            }

                            when (dragMode) {
                                1 -> {
                                    val effectiveDuration = latestDurationMs.takeIf { it > 0L } ?: 120_000L
                                    val fullSpanMs = effectiveDuration.coerceIn(30_000L, 180_000L)
                                    accumulatedSeekMs += (delta.x / width) * fullSpanMs
                                    val maxTarget = latestDurationMs.takeIf { it > 0L } ?: Long.MAX_VALUE
                                    val target = (dragStartPosMs + accumulatedSeekMs.roundToLong())
                                        .coerceIn(0L, maxTarget)
                                    val deltaSec = (accumulatedSeekMs / 1_000f).roundToInt()
                                    val sign = if (deltaSec >= 0) "+" else ""
                                    latestOnSeekFeedback("$sign${deltaSec}s (${MediaFormatters.formatDuration(target)})")
                                    primaryChange.consume()
                                }
                                2 -> {
                                    val deltaFraction = -delta.y / (height * 0.7f)
                                    localBrightness = (localBrightness + deltaFraction).coerceIn(0.05f, 1f)
                                    latestOnBrightnessChange(localBrightness)
                                    latestActivity?.window?.let { w ->
                                        val lp = w.attributes
                                        lp.screenBrightness = localBrightness
                                        w.attributes = lp
                                    }
                                    latestOnBrightnessHud("${(localBrightness * 100).roundToInt()}%")
                                    primaryChange.consume()
                                }
                                3 -> {
                                    applyVolumeSwipe(delta.y, height)
                                    primaryChange.consume()
                                }
                            }
                        }
                    } finally {
                        latestOnSpeedBoostChange(false)
                        if (dragMode == 1 && abs(accumulatedSeekMs) > 100f) {
                            val maxTarget = latestDurationMs.takeIf { it > 0L } ?: Long.MAX_VALUE
                            val target = (dragStartPosMs + accumulatedSeekMs.roundToLong())
                                .coerceIn(0L, maxTarget)
                            latestOnSeekTo(target)
                        }
                    }
                }
            }
    )
}

