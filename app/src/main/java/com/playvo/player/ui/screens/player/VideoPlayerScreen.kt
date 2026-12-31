package com.playvo.player.ui.screens.player

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Color as AndroidColor
import android.graphics.Rect
import android.media.AudioManager
import android.os.Build
import android.provider.Settings
import android.util.TypedValue
import android.view.OrientationEventListener
import android.view.ViewGroup
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.BrightnessHigh
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toAndroidRectF
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.toRect
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import androidx.media3.ui.SubtitleView
import com.playvo.player.R
import com.playvo.player.domain.model.SubtitleEdgeStyle
import com.playvo.player.domain.model.VideoAspectRatio
import com.playvo.player.player.MediaScreenshotSaver
import com.playvo.player.ui.components.PlaybackSlider
import com.playvo.player.ui.theme.LocalReducedMotion
import com.playvo.player.util.MediaFormatters
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private enum class ActiveVideoSheet {
    NONE, SUBTITLES, AUDIO_TRACKS, SPEED, ASPECT_RATIO,
    DECODER_INFO, SETTINGS, GESTURES, SLEEP_TIMER
}

@OptIn(UnstableApi::class)
@Composable
fun VideoPlayerScreen(
    onBackClick: () -> Unit,
    onOpenCastPicker: (mediaId: String?) -> Unit = {},
    onSwitchToAudioOnly: () -> Unit = {},
    viewModel: PlaybackViewModel = hiltViewModel()
) {
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val player by viewModel.player.collectAsStateWithLifecycle()
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val message by viewModel.playerMessage.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val configuration = LocalConfiguration.current
    val isConfigLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val audioManager = remember(context) { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val isInPipMode = rememberIsInPipMode()

    LaunchedEffect(isInPipMode) {
        viewModel.setPipActive(isInPipMode)
    }

    val current = playbackState.currentItem
    var controlsVisible by remember { mutableStateOf(true) }
    var isScrubbing by remember { mutableStateOf(false) }
    var isLocked by remember { mutableStateOf(false) }
    var manualOrientationOverride by remember { mutableStateOf<Boolean?>(null) }
    var detectedSensorLandscape by remember { mutableStateOf<Boolean?>(null) }
    val isLandscapeFullscreen = manualOrientationOverride ?: detectedSensorLandscape ?: isConfigLandscape
    var activeSheet by remember { mutableStateOf(ActiveVideoSheet.NONE) }
    var playerViewRef by remember { mutableStateOf<PlayerView?>(null) }
    var delayedSubtitleViewRef by remember { mutableStateOf<SubtitleView?>(null) }
    var videoBoundsRect by remember { mutableStateOf<Rect?>(null) }

    var gestureHudText by remember { mutableStateOf<String?>(null) }
    var gestureIsBrightness by remember { mutableStateOf(false) }
    var seekFeedbackText by remember { mutableStateOf<String?>(null) }
    var isSpeedBoostActive by remember { mutableStateOf(false) }
    var zoomScale by remember { mutableFloatStateOf(1f) }
    var panX by remember { mutableFloatStateOf(0f) }
    var panY by remember { mutableFloatStateOf(0f) }

    var brightnessLevel by remember {
        val windowBrightness = activity?.window?.attributes?.screenBrightness?.takeIf { it in 0f..1f }
        val systemBrightness = runCatching {
            val raw = Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS)
            (raw / 255f).coerceIn(0.05f, 1f)
        }.getOrNull()
        mutableFloatStateOf(windowBrightness ?: systemBrightness ?: 0.5f)
    }
    var volumeBoostGainMb by remember { mutableIntStateOf(0) }
    LaunchedEffect(playbackState.audioEffects.loudnessEnabled, playbackState.audioEffects.loudnessTargetGainMb) {
        volumeBoostGainMb = if (playbackState.audioEffects.loudnessEnabled) {
            playbackState.audioEffects.loudnessTargetGainMb
        } else {
            0
        }
    }

    val externalSubtitlePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) viewModel.attachExternalSubtitle(uri) }

    PipBroadcastAndAutoEnterHandler(
        activity = activity,
        shouldAutoEnterPip = preferences.autoPipEnabled && playbackState.isPlaying && !isLocked,
        isPlaying = playbackState.isPlaying,
        videoWidth = current?.width ?: 1920,
        videoHeight = current?.height ?: 1080,
        sourceBounds = videoBoundsRect,
        onTogglePlayPause = viewModel::togglePlayPause,
        onSkipNext = viewModel::skipNext,
        onSkipPrevious = viewModel::skipPrevious
    )

    DisposableEffect(activity) {
        activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val window = activity?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose {
            playerViewRef?.player = null
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            controller?.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    DisposableEffect(context, activity, isLocked, isInPipMode) {
        val orientationListener = object : OrientationEventListener(context) {
            override fun onOrientationChanged(orientation: Int) {
                if (isLocked || isInPipMode) return
                val systemAutoRotateEnabled = runCatching {
                    Settings.System.getInt(
                        context.contentResolver,
                        Settings.System.ACCELEROMETER_ROTATION,
                        0
                    ) == 1
                }.getOrDefault(false)
                if (!systemAutoRotateEnabled && manualOrientationOverride == null) return
                val detected = classifyDeviceOrientationIsLandscape(orientation) ?: return
                if (detectedSensorLandscape != detected) {
                    detectedSensorLandscape = detected
                    if (manualOrientationOverride != null && manualOrientationOverride == detected) {
                        manualOrientationOverride = null
                    }
                }
            }
        }
        if (orientationListener.canDetectOrientation()) {
            orientationListener.enable()
        }
        onDispose {
            orientationListener.disable()
        }
    }

    LaunchedEffect(manualOrientationOverride, detectedSensorLandscape, isLocked, isInPipMode, activity) {
        activity?.requestedOrientation = when {
            isInPipMode -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            isLocked -> ActivityInfo.SCREEN_ORIENTATION_LOCKED
            manualOrientationOverride == true -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            manualOrientationOverride == false -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
            detectedSensorLandscape == true -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            detectedSensorLandscape == false -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
            else -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    LaunchedEffect(message) {
        message?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.consumeMessage()
        }
    }

    LaunchedEffect(controlsVisible, playbackState.isPlaying, activeSheet, isLocked, isScrubbing, preferences.controlsAutoHideSec) {
        if (controlsVisible && playbackState.isPlaying && activeSheet == ActiveVideoSheet.NONE && !isLocked && !isScrubbing) {
            delay(preferences.controlsAutoHideSec * 1000L)
            controlsVisible = false
        }
    }

    LaunchedEffect(gestureHudText) {
        if (gestureHudText != null) {
            delay(900L)
            gestureHudText = null
        }
    }

    LaunchedEffect(seekFeedbackText) {
        if (seekFeedbackText != null) {
            delay(800L)
            seekFeedbackText = null
        }
    }

    val delayMs = playbackState.subtitleStyle.delayMs
    DisposableEffect(player, delayMs) {
        if (player == null || delayMs <= 0L) {
            delayedSubtitleViewRef?.setCues(emptyList())
            onDispose {}
        } else {
            val handler = android.os.Handler(android.os.Looper.getMainLooper())
            val listener = object : Player.Listener {
                override fun onCues(cueGroup: CueGroup) {
                    val cues = cueGroup.cues
                    handler.postDelayed({ delayedSubtitleViewRef?.setCues(cues) }, delayMs)
                }
            }
            player?.addListener(listener)
            onDispose {
                handler.removeCallbacksAndMessages(null)
                player?.removeListener(listener)
            }
        }
    }

    val subtitleStyle = playbackState.subtitleStyle
    LaunchedEffect(playerViewRef, delayedSubtitleViewRef, subtitleStyle) {
        val edgeType = when (subtitleStyle.edgeStyle) {
            SubtitleEdgeStyle.NONE -> CaptionStyleCompat.EDGE_TYPE_NONE
            SubtitleEdgeStyle.DROP_SHADOW -> CaptionStyleCompat.EDGE_TYPE_DROP_SHADOW
            SubtitleEdgeStyle.OUTLINE -> CaptionStyleCompat.EDGE_TYPE_OUTLINE
        }
        val bgAlpha = (subtitleStyle.backgroundOpacity * 255).roundToInt().coerceIn(0, 255)
        val captionStyle = CaptionStyleCompat(
            subtitleStyle.textColor.argb,
            AndroidColor.argb(bgAlpha, 16, 13, 24),
            AndroidColor.TRANSPARENT,
            edgeType,
            AndroidColor.BLACK,
            null
        )
        val bottomFraction = (subtitleStyle.bottomPaddingPercent / 100f).coerceIn(0.02f, 0.30f)
        playerViewRef?.subtitleView?.let { sv ->
            sv.setStyle(captionStyle)
            sv.setFixedTextSize(TypedValue.COMPLEX_UNIT_SP, subtitleStyle.fontSizeSp)
            sv.setBottomPaddingFraction(bottomFraction)
            sv.visibility = if (subtitleStyle.delayMs > 0L) android.view.View.GONE else android.view.View.VISIBLE
        }
        delayedSubtitleViewRef?.let { sv ->
            sv.setStyle(captionStyle)
            sv.setFixedTextSize(TypedValue.COMPLEX_UNIT_SP, subtitleStyle.fontSizeSp)
            sv.setBottomPaddingFraction(bottomFraction)
        }
    }

    val exitVideoPlayer = {
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        onBackClick()
    }

    BackHandler {
        if (activeSheet != ActiveVideoSheet.NONE) {
            activeSheet = ActiveVideoSheet.NONE
        } else {
            exitVideoPlayer()
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .testTag("video_player_screen")
    ) {
        val totalWidthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val totalHeightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        val containerRatio = totalWidthPx / totalHeightPx
        val controlMetrics = computeVideoControlMetrics(maxWidth, maxHeight)
        val isNarrowPortrait = maxWidth < 460.dp

        val videoViewportModifier = when (playbackState.aspectRatio) {
            VideoAspectRatio.RATIO_16_9 -> {
                val targetRatio = 16f / 9f
                val fitMod = if (containerRatio > targetRatio) Modifier.fillMaxHeight() else Modifier.fillMaxWidth()
                Modifier.align(Alignment.Center).then(fitMod).aspectRatio(targetRatio)
            }
            VideoAspectRatio.RATIO_4_3 -> {
                val targetRatio = 4f / 3f
                val fitMod = if (containerRatio > targetRatio) Modifier.fillMaxHeight() else Modifier.fillMaxWidth()
                Modifier.align(Alignment.Center).then(fitMod).aspectRatio(targetRatio)
            }
            else -> Modifier.fillMaxSize()
        }

        Box(
            modifier = videoViewportModifier
                .onGloballyPositioned { coords ->
                    videoBoundsRect = coords.boundsInWindow().toAndroidRectF().toRect()
                }
                .graphicsLayer(
                    scaleX = zoomScale,
                    scaleY = zoomScale,
                    translationX = panX,
                    translationY = panY
                )
        ) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        this.player = player
                        playerViewRef = this
                    }
                },
                update = { view ->
                    if (view.player !== player) view.player = player
                    view.resizeMode = when (playbackState.aspectRatio) {
                        VideoAspectRatio.FIT, VideoAspectRatio.ORIGINAL -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                        VideoAspectRatio.FILL, VideoAspectRatio.STRETCH,
                        VideoAspectRatio.RATIO_16_9, VideoAspectRatio.RATIO_4_3 -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                        VideoAspectRatio.CROP, VideoAspectRatio.ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    }
                },
                modifier = Modifier.fillMaxSize()
            )

            if (subtitleStyle.delayMs > 0L) {
                AndroidView(
                    factory = { ctx ->
                        SubtitleView(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            delayedSubtitleViewRef = this
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        if (!isInPipMode) {
            VideoPlayerGestureLayer(
                isLocked = isLocked,
                gestureConfig = preferences.gestureConfig,
                seekIntervalSec = playbackState.seekIntervalSec,
                currentPositionMs = playbackState.positionMs,
                durationMs = playbackState.durationMs,
                totalWidthPx = totalWidthPx,
                totalHeightPx = totalHeightPx,
                activity = activity,
                audioManager = audioManager,
                brightnessLevel = brightnessLevel,
                zoomScale = zoomScale,
                volumeBoostGainMb = volumeBoostGainMb,
                onVolumeBoostGainChange = { boostMb ->
                    volumeBoostGainMb = boostMb
                    viewModel.setVolumeBoostGainMb(boostMb)
                },
                onBrightnessChange = { brightnessLevel = it },
                onVolumeHud = { gestureIsBrightness = false; gestureHudText = it },
                onBrightnessHud = { gestureIsBrightness = true; gestureHudText = it },
                onSeekFeedback = { seekFeedbackText = it },
                onSpeedBoostChange = { boost ->
                    if (isSpeedBoostActive != boost) {
                        isSpeedBoostActive = boost
                        viewModel.setTemporarySpeedBoost(boost, preferences.gestureConfig.longPressBoostSpeed)
                    }
                },
                onZoomPanChange = { zoomFactor, dx, dy ->
                    val nextZoom = (zoomScale * zoomFactor).coerceIn(1f, 3f)
                    zoomScale = nextZoom
                    if (nextZoom <= 1.02f) {
                        zoomScale = 1f; panX = 0f; panY = 0f
                    } else {
                        val maxPanX = (totalWidthPx * (nextZoom - 1f)) / 2f
                        val maxPanY = (totalHeightPx * (nextZoom - 1f)) / 2f
                        panX = (panX + dx).coerceIn(-maxPanX, maxPanX)
                        panY = (panY + dy).coerceIn(-maxPanY, maxPanY)
                    }
                },
                onSingleTap = { controlsVisible = !controlsVisible },
                onSeekByInterval = viewModel::seekByInterval,
                onSeekTo = viewModel::seekTo,
                onTogglePlayPause = viewModel::togglePlayPause
            )
        }

        if (playbackState.isBuffering && playbackState.errorMessage == null && (!controlsVisible || isLocked || isInPipMode)) {
            CircularProgressIndicator(modifier = Modifier.align(Alignment.Center), color = MaterialTheme.colorScheme.primary)
        }

        if (!isInPipMode && isSpeedBoostActive) {
            Surface(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 48.dp)
                    .testTag("video_speed_boost_badge"),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.primary
            ) {
                Text(
                    text = "${preferences.gestureConfig.longPressBoostSpeed}x Speed Boost",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }
        }

        if (!isInPipMode && (gestureHudText != null || seekFeedbackText != null)) {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .offset(y = controlMetrics.hudOffsetY),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val activeSeekFeedback = seekFeedbackText
                if (activeSeekFeedback != null) {
                    Surface(
                        modifier = Modifier.testTag("video_seek_feedback"),
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f)
                    ) {
                        Text(
                            text = activeSeekFeedback,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                    }
                } else gestureHudText?.let { hud ->
                    Surface(
                        modifier = Modifier.testTag("video_gesture_hud"),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = if (gestureIsBrightness) Icons.Rounded.BrightnessHigh else Icons.AutoMirrored.Rounded.VolumeUp,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(hud, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
            }
        }

        if (!isInPipMode && isLocked && controlsVisible) {
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(bottom = 24.dp)
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(20.dp))
                    .clickable { isLocked = false }
                    .testTag("video_player_unlock"),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.LockOpen, contentDescription = "Unlock screen", tint = MaterialTheme.colorScheme.primary)
                    Text("Controls Locked • Tap to Unlock", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
                }
            }
        }

        val reducedMotion = LocalReducedMotion.current
        AnimatedVisibility(
            visible = !isInPipMode && controlsVisible && !isLocked,
            enter = fadeIn(animationSpec = tween(durationMillis = if (reducedMotion) 0 else 220)),
            exit = fadeOut(animationSpec = tween(durationMillis = if (reducedMotion) 0 else 180)),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.background.copy(alpha = 0.82f),
                                Color.Transparent,
                                MaterialTheme.colorScheme.background.copy(alpha = 0.88f)
                            )
                        )
                    )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .windowInsetsPadding(
                            WindowInsets.safeDrawing.only(
                                WindowInsetsSides.Top + WindowInsetsSides.Horizontal
                            )
                        )
                        .padding(horizontal = 14.dp, vertical = controlMetrics.barVerticalPadding),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = exitVideoPlayer, modifier = Modifier.minimumInteractiveComponentSize().testTag("video_player_back")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.action_back), tint = Color.White)
                    }
                    Column(modifier = Modifier.weight(1f).padding(horizontal = 6.dp)) {
                        Text(
                            text = current?.title ?: "Video Player",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val statusSub = playbackState.playbackSuppressionText
                            ?: playbackState.activeProfileName?.let { "Profile: $it" }
                            ?: if (playbackState.abRepeat.isActive) {
                                "A-B: ${MediaFormatters.formatDuration(playbackState.abRepeat.pointAMs ?: 0L)}-${MediaFormatters.formatDuration(playbackState.abRepeat.pointBMs ?: 0L)}"
                            } else null
                        if (statusSub != null) {
                            Text(statusSub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                        }
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !isNarrowPortrait) {
                        IconButton(
                            onClick = {
                                enterPictureInPictureNow(
                                    activity = activity,
                                    isPlaying = playbackState.isPlaying,
                                    videoWidth = current?.width ?: 1920,
                                    videoHeight = current?.height ?: 1080,
                                    sourceBounds = videoBoundsRect
                                )
                            },
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("video_player_pip")
                        ) {
                            Icon(Icons.Rounded.PictureInPictureAlt, contentDescription = stringResource(R.string.player_pip), tint = Color.White)
                        }
                    }
                    if (current != null) {
                        IconButton(
                            onClick = { onOpenCastPicker(current.id) },
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("player_cast_button")
                        ) {
                            Icon(Icons.Rounded.Cast, contentDescription = "Cast to device", tint = Color.White)
                        }
                    }
                    IconButton(
                        onClick = { manualOrientationOverride = !isLandscapeFullscreen },
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("video_player_rotate")
                    ) {
                        Icon(
                            imageVector = if (isLandscapeFullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.ScreenRotation,
                            contentDescription = "Toggle orientation fullscreen",
                            tint = Color.White
                        )
                    }
                    IconButton(
                        onClick = { isLocked = true },
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("video_player_lock")
                    ) {
                        Icon(Icons.Rounded.Lock, contentDescription = "Lock controls", tint = Color.White)
                    }
                    IconButton(
                        onClick = { activeSheet = ActiveVideoSheet.SETTINGS },
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("video_player_settings")
                    ) {
                        Icon(Icons.Rounded.Tune, contentDescription = "Player settings", tint = Color.White)
                    }
                }

                // Centered directly in the unpadded full-bleed viewport so notches,
                // punch-holes, and navigation bars never shift play/pause off-center.
                VideoCenterControls(
                    isPlaying = playbackState.isPlaying,
                    metrics = controlMetrics,
                    onPrevious = viewModel::skipPrevious,
                    onTogglePlayPause = viewModel::togglePlayPause,
                    onNext = viewModel::skipNext,
                    modifier = Modifier.align(Alignment.Center)
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .windowInsetsPadding(
                            WindowInsets.safeDrawing.only(
                                WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal
                            )
                        )
                        .padding(horizontal = 14.dp, vertical = controlMetrics.barVerticalPadding),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    PlaybackSlider(
                        positionMs = playbackState.positionMs,
                        durationMs = playbackState.durationMs,
                        onSeekTo = viewModel::seekTo,
                        onScrubbingChange = { isScrubbing = it },
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .testTag("video_player_bottom_controls"),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        VideoControlPill("${playbackState.playbackSpeed}x", Icons.Rounded.Speed, onClick = { activeSheet = ActiveVideoSheet.SPEED }, testTag = "video_player_speed")
                        VideoControlPill(playbackState.aspectRatio.label, Icons.Rounded.AspectRatio, onClick = { activeSheet = ActiveVideoSheet.ASPECT_RATIO }, testTag = "video_player_aspect")
                        VideoControlPill("Subtitles", Icons.Rounded.Subtitles, onClick = { activeSheet = ActiveVideoSheet.SUBTITLES }, testTag = "video_player_subtitles")
                        VideoControlPill("Audio", Icons.Rounded.Audiotrack, onClick = { activeSheet = ActiveVideoSheet.AUDIO_TRACKS }, testTag = "video_player_audio")
                        VideoControlPill(
                            label = if (playbackState.sleepTimer.isActive) MediaFormatters.formatDuration(playbackState.sleepTimer.remainingMs) else "Sleep",
                            icon = Icons.Rounded.Bedtime,
                            highlighted = playbackState.sleepTimer.isActive,
                            onClick = { activeSheet = ActiveVideoSheet.SLEEP_TIMER },
                            testTag = "video_player_sleep"
                        )
                        val ab = playbackState.abRepeat
                        VideoControlPill(
                            label = when {
                                ab.isActive -> "A-B On"
                                ab.pointAMs != null -> "Set B"
                                else -> "A-B"
                            },
                            icon = Icons.Rounded.Repeat,
                            highlighted = ab.pointAMs != null,
                            onClick = {
                                when {
                                    ab.pointAMs == null -> viewModel.setAbRepeatPointA()
                                    ab.pointBMs == null -> viewModel.setAbRepeatPointB()
                                    else -> viewModel.clearAbRepeat()
                                }
                            },
                            testTag = "video_player_ab_repeat"
                        )
                        VideoControlPill(
                            label = stringResource(R.string.player_screenshot),
                            icon = Icons.Rounded.CameraAlt,
                            onClick = {
                                val title = current?.title ?: "Playo"
                                coroutineScope.launch {
                                    MediaScreenshotSaver.captureAndSaveFrame(context, playerViewRef, title)
                                        .onSuccess { viewModel.postMessage(it) }
                                        .onFailure { err -> viewModel.postMessage(err.localizedMessage ?: "Unable to capture frame") }
                                }
                            },
                            testTag = "video_player_screenshot"
                        )
                        VideoControlPill(
                            label = stringResource(R.string.player_audio_only),
                            icon = Icons.Rounded.Headphones,
                            onClick = {
                                activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                                onSwitchToAudioOnly()
                            },
                            testTag = "video_player_audio_only"
                        )
                        VideoControlPill(
                            label = "Info",
                            icon = Icons.Rounded.Info,
                            onClick = { viewModel.refreshDecoderInfo(); activeSheet = ActiveVideoSheet.DECODER_INFO },
                            testTag = "video_player_info"
                        )
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && isNarrowPortrait) {
                            VideoControlPill(
                                label = "PiP",
                                icon = Icons.Rounded.PictureInPictureAlt,
                                onClick = {
                                    enterPictureInPictureNow(
                                        activity = activity,
                                        isPlaying = playbackState.isPlaying,
                                        videoWidth = current?.width ?: 1920,
                                        videoHeight = current?.height ?: 1080,
                                        sourceBounds = videoBoundsRect
                                    )
                                },
                                testTag = "video_player_pip"
                            )
                        }
                        VideoControlPill(
                            label = if (isLandscapeFullscreen) "Exit Full" else "Fullscreen",
                            icon = if (isLandscapeFullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                            onClick = { manualOrientationOverride = !isLandscapeFullscreen },
                            testTag = "video_player_fullscreen"
                        )
                    }
                }
            }
        }

        if (!isInPipMode) {
            playbackState.errorMessage?.let { errorMsg ->
                Surface(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(24.dp)
                        .testTag("video_error_banner"),
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f)
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(32.dp)
                        )
                        Text(
                            errorMsg,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(onClick = viewModel::clearError) { Text("Dismiss") }
                            Button(onClick = viewModel::retryCurrentMedia) { Text("Retry") }
                        }
                    }
                }
            }

            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.safeDrawing)
            )
        }
    }

    if (!isInPipMode) {
        when (activeSheet) {
            ActiveVideoSheet.SUBTITLES -> SubtitleSelectionSheet(
                subtitleTracks = playbackState.subtitleTracks,
                externalSubtitleLabel = playbackState.externalSubtitleLabel,
                subtitleStyle = playbackState.subtitleStyle,
                onDismiss = { activeSheet = ActiveVideoSheet.NONE },
                onSelectTrack = viewModel::selectSubtitleTrack,
                onPickExternalSubtitle = { externalSubtitlePicker.launch(arrayOf("application/x-subrip", "text/vtt", "text/plain", "*/*")) },
                onClearExternalSubtitle = viewModel::clearExternalSubtitle,
                onUpdateStyle = viewModel::updateSubtitleStyle
            )
            ActiveVideoSheet.AUDIO_TRACKS -> AudioTrackSelectionSheet(
                audioTracks = playbackState.audioTracks,
                onDismiss = { activeSheet = ActiveVideoSheet.NONE },
                onSelectTrack = viewModel::selectAudioTrack
            )
            ActiveVideoSheet.SPEED -> PlaybackSpeedSheet(
                currentSpeed = playbackState.playbackSpeed,
                onDismiss = { activeSheet = ActiveVideoSheet.NONE },
                onSelectSpeed = viewModel::setPlaybackSpeed
            )
            ActiveVideoSheet.ASPECT_RATIO -> AspectRatioSheet(
                currentRatio = playbackState.aspectRatio,
                onDismiss = { activeSheet = ActiveVideoSheet.NONE },
                onSelectRatio = viewModel::setAspectRatio
            )
            ActiveVideoSheet.DECODER_INFO -> DecoderInfoSheet(
                item = playbackState.currentItem,
                decoderInfo = playbackState.decoderInfo,
                onDismiss = { activeSheet = ActiveVideoSheet.NONE }
            )
            ActiveVideoSheet.SETTINGS -> PlayerSettingsSheet(
                preferences = preferences,
                onDismiss = { activeSheet = ActiveVideoSheet.NONE },
                onSetSeekInterval = viewModel::setSeekIntervalSec,
                onSetBackgroundVideo = viewModel::setBackgroundVideoPlayback,
                onSetResumeVideo = viewModel::setResumeVideoPosition,
                onSetAutoHideSec = viewModel::setControlsAutoHideSec,
                onOpenGestureSettings = { activeSheet = ActiveVideoSheet.GESTURES }
            )
            ActiveVideoSheet.GESTURES -> GestureSettingsSheet(
                gestureConfig = preferences.gestureConfig,
                onDismiss = { activeSheet = ActiveVideoSheet.NONE },
                onUpdateConfig = viewModel::setGestureConfig
            )
            ActiveVideoSheet.SLEEP_TIMER -> SleepTimerSheet(
                sleepTimer = playbackState.sleepTimer,
                remainingTrackMs = (playbackState.durationMs - playbackState.positionMs).coerceAtLeast(0L),
                onDismiss = { activeSheet = ActiveVideoSheet.NONE },
                onSetTimer = viewModel::setSleepTimer,
                onCancelTimer = viewModel::cancelSleepTimer
            )
            ActiveVideoSheet.NONE -> Unit
        }
    }
}

@Composable
private fun VideoControlPill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    highlighted: Boolean = false,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
        color = if (highlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface.copy(alpha = 0.78f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = if (highlighted) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(16.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (highlighted) MaterialTheme.colorScheme.onPrimary else Color.White
            )
        }
    }
}

internal fun classifyDeviceOrientationIsLandscape(degrees: Int): Boolean? {
    if (degrees == OrientationEventListener.ORIENTATION_UNKNOWN) return null
    val normalized = ((degrees % 360) + 360) % 360
    return when {
        normalized in 60..120 || normalized in 240..300 -> true
        normalized <= 30 || normalized >= 330 || normalized in 150..210 -> false
        else -> null
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
