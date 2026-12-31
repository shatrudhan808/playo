package com.playvo.player.player

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.os.Build
import android.os.Bundle
import android.os.Process
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import androidx.annotation.OptIn
import androidx.compose.ui.graphics.toArgb
import androidx.concurrent.futures.CallbackToFutureAdapter
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.Metadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.extractor.metadata.id3.CommentFrame
import androidx.media3.extractor.metadata.id3.TextInformationFrame
import androidx.media3.extractor.metadata.vorbis.VorbisComment
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaNotification
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionError
import androidx.media3.session.SessionResult
import com.playvo.player.MainActivity
import com.playvo.player.connectivity.DelegatingMedia3DataSourceFactory
import com.playvo.player.domain.model.DecoderInfo
import com.playvo.player.domain.model.SleepTimerState
import com.playvo.player.domain.model.ThemeAccentPreset
import com.playvo.player.domain.model.ThemePersonalizationConfig
import com.playvo.player.domain.repository.LyricsRepository
import com.playvo.player.domain.repository.MediaLibraryRepository
import com.playvo.player.domain.repository.MusicStatsRepository
import com.playvo.player.domain.repository.PlaybackRepository
import com.playvo.player.domain.repository.PreferencesRepository
import com.playvo.player.R
import com.playvo.player.player.MediaSessionCommands.toBundle
import com.playvo.player.ui.theme.MediaXColors
import com.playvo.player.widget.PlayvoWidgetProvider
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

@AndroidEntryPoint
class MediaXPlaybackService : MediaLibraryService() {

    @Inject lateinit var playbackRepository: PlaybackRepository
    @Inject lateinit var mediaLibraryRepository: MediaLibraryRepository
    @Inject lateinit var preferencesRepository: PreferencesRepository
    @Inject lateinit var lyricsRepository: LyricsRepository
    @Inject lateinit var musicStatsRepository: MusicStatsRepository
    @Inject lateinit var androidAutoLibrary: AndroidAutoLibrary
    @OptIn(UnstableApi::class)
    @Inject lateinit var delegatingDataSourceFactory: DelegatingMedia3DataSourceFactory

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var exoPlayer: ExoPlayer? = null
    private var mediaLibrarySession: MediaLibrarySession? = null
    private val audioEffectsController = AudioEffectsController()

    private var sleepTimerJob: Job? = null
    private var sleepRemainingMs: Long = 0L
    private var sleepModeLabel: String = ""

    private var crossfadeJob: Job? = null
    private var fadeInJob: Job? = null
    private var crossfadeDurationSec: Int = 0
    private var statsTickCounter: Int = 0
    private var lastNotificationId: Int = DEFAULT_MEDIA_NOTIFICATION_ID
    @Volatile
    private var notificationAccentArgb: Int = MediaXColors.PrimaryAccent.toArgb()
    @Volatile
    private var stopPlaybackOnTaskRemoved: Boolean = true
    private var isClosingSession: Boolean = false

    companion object {
        const val ACTION_CLOSE_MEDIA_PLAYER = "com.playvo.player.action.CLOSE_MEDIA_PLAYER"
        const val ACTION_WIDGET_PLAY_PAUSE = "com.playvo.player.action.WIDGET_PLAY_PAUSE"
        const val ACTION_WIDGET_NEXT = "com.playvo.player.action.WIDGET_NEXT"
        const val ACTION_WIDGET_PREVIOUS = "com.playvo.player.action.WIDGET_PREVIOUS"
        private const val EXTRA_INTERNAL_AUTH_NONCE = "com.playvo.player.extra.INTERNAL_AUTH_NONCE"
        private const val AUTH_PREFS_NAME = "playvo_service_auth"
        private const val KEY_AUTH_NONCE = "nonce"
        private const val CLOSE_PLAYER_REQUEST_CODE = 9401
        private const val DEFAULT_MEDIA_NOTIFICATION_ID = 1001
        private const val PLAYBACK_CHANNEL_ID = "playvo_media_playback"
        private const val WIDGET_CHANNEL_ID = "playvo_playback_widget"
        private val TRUSTED_MEDIA_PACKAGES = setOf(
            "android",
            "com.android.systemui",
            "com.android.bluetooth",
            "com.android.car.media",
            "com.google.android.projection.gearhead",
            "com.google.android.googlequicksearchbox",
            "com.google.android.wearable.app"
        )

        fun getOrCreateInternalAuthNonce(context: Context): String {
            val prefs = context.getSharedPreferences(AUTH_PREFS_NAME, Context.MODE_PRIVATE)
            val existing = prefs.getString(KEY_AUTH_NONCE, null)
            if (!existing.isNullOrBlank()) return existing
            val bytes = ByteArray(24).also { SecureRandom().nextBytes(it) }
            val generated = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
            prefs.edit().putString(KEY_AUTH_NONCE, generated).apply()
            return generated
        }

        fun attachInternalAuthNonce(context: Context, intent: Intent): Intent {
            return intent.putExtra(EXTRA_INTERNAL_AUTH_NONCE, getOrCreateInternalAuthNonce(context))
        }

        private fun verifyInternalAuthNonce(context: Context, intent: Intent?): Boolean {
            val provided = intent?.getStringExtra(EXTRA_INTERNAL_AUTH_NONCE) ?: return false
            val expected = getOrCreateInternalAuthNonce(context)
            return MessageDigest.isEqual(
                provided.toByteArray(Charsets.UTF_8),
                expected.toByteArray(Charsets.UTF_8)
            )
        }

        internal fun resolveNotificationColorArgb(
            context: Context,
            config: ThemePersonalizationConfig
        ): Int {
            if (config.useDynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val dynamicAccent = runCatching {
                    ContextCompat.getColor(context, android.R.color.system_accent1_200)
                }.getOrNull()
                if (dynamicAccent != null && dynamicAccent != 0) {
                    return dynamicAccent
                }
            }
            return when (config.accentPreset) {
                ThemeAccentPreset.ACID_LIME -> MediaXColors.PrimaryAccent.toArgb()
                ThemeAccentPreset.SIGNATURE_PURPLE -> MediaXColors.PrimaryPurple.toArgb()
                ThemeAccentPreset.CUSTOM -> config.customAccentArgb.toInt()
                else -> config.accentPreset.primaryArgb.toInt()
            }
        }
    }

    @OptIn(UnstableApi::class)
    private val sessionCallback = object : MediaLibrarySession.Callback {

        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo
        ): MediaSession.ConnectionResult {
            if (!isTrustedMediaController(session, controller)) {
                return MediaSession.ConnectionResult.reject()
            }
            val commandsBuilder = MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS.buildUpon()
            if (controller.packageName == packageName) {
                commandsBuilder
                    .add(MediaSessionCommands.COMMAND_GET_DECODER_INFO)
                    .add(MediaSessionCommands.COMMAND_FRAME_STEP)
                    .add(MediaSessionCommands.COMMAND_GET_AUDIO_EFFECTS)
                    .add(MediaSessionCommands.COMMAND_SET_EQ_ENABLED)
                    .add(MediaSessionCommands.COMMAND_SET_EQ_BAND)
                    .add(MediaSessionCommands.COMMAND_APPLY_BUILTIN_PRESET)
                    .add(MediaSessionCommands.COMMAND_APPLY_CUSTOM_PRESET)
                    .add(MediaSessionCommands.COMMAND_SET_BASS_BOOST)
                    .add(MediaSessionCommands.COMMAND_SET_VIRTUALIZER)
                    .add(MediaSessionCommands.COMMAND_SET_LOUDNESS_NORM)
                    .add(MediaSessionCommands.COMMAND_RESET_AUDIO_EFFECTS)
                    .add(MediaSessionCommands.COMMAND_SET_SLEEP_TIMER)
                    .add(MediaSessionCommands.COMMAND_GET_SLEEP_TIMER)
            }
            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(commandsBuilder.build())
                .build()
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle
        ): ListenableFuture<SessionResult> {
            if (controller.packageName != packageName) {
                return Futures.immediateFuture(SessionResult(SessionError.ERROR_PERMISSION_DENIED))
            }
            return when (customCommand.customAction) {
                MediaSessionCommands.ACTION_GET_DECODER_INFO ->
                    Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS, readDecoderInfo().toBundle()))

                MediaSessionCommands.ACTION_FRAME_STEP -> {
                    performFrameStep(args.getBoolean(MediaSessionCommands.ARG_FORWARD, true))
                    Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }

                MediaSessionCommands.ACTION_GET_AUDIO_EFFECTS ->
                    Futures.immediateFuture(
                        SessionResult(SessionResult.RESULT_SUCCESS, audioEffectsController.getState().toBundle())
                    )

                MediaSessionCommands.ACTION_SET_EQ_ENABLED -> {
                    audioEffectsController.setEnabled(args.getBoolean(MediaSessionCommands.ARG_ENABLED, false))
                    Futures.immediateFuture(
                        SessionResult(SessionResult.RESULT_SUCCESS, audioEffectsController.getState().toBundle())
                    )
                }

                MediaSessionCommands.ACTION_SET_EQ_BAND -> {
                    audioEffectsController.setBandLevel(
                        args.getInt(MediaSessionCommands.ARG_BAND_INDEX, 0),
                        args.getInt(MediaSessionCommands.ARG_LEVEL_MB, 0)
                    )
                    Futures.immediateFuture(
                        SessionResult(SessionResult.RESULT_SUCCESS, audioEffectsController.getState().toBundle())
                    )
                }

                MediaSessionCommands.ACTION_APPLY_BUILTIN_PRESET -> {
                    audioEffectsController.applyBuiltInPreset(args.getInt(MediaSessionCommands.ARG_PRESET_INDEX, 0))
                    Futures.immediateFuture(
                        SessionResult(SessionResult.RESULT_SUCCESS, audioEffectsController.getState().toBundle())
                    )
                }

                MediaSessionCommands.ACTION_APPLY_CUSTOM_PRESET -> {
                    val name = args.getString(MediaSessionCommands.ARG_PRESET_NAME, "Custom")
                    val bands = args.getIntArray(MediaSessionCommands.ARG_BAND_LEVELS)?.toList() ?: emptyList()
                    val bass = args.getInt(MediaSessionCommands.ARG_BASS_STRENGTH, 0)
                    val virt = args.getInt(MediaSessionCommands.ARG_VIRTUALIZER_STRENGTH, 0)
                    audioEffectsController.applyCustomPreset(name, bands, bass, virt)
                    Futures.immediateFuture(
                        SessionResult(SessionResult.RESULT_SUCCESS, audioEffectsController.getState().toBundle())
                    )
                }

                MediaSessionCommands.ACTION_SET_BASS_BOOST -> {
                    audioEffectsController.setBassBoost(args.getInt(MediaSessionCommands.ARG_STRENGTH, 0))
                    Futures.immediateFuture(
                        SessionResult(SessionResult.RESULT_SUCCESS, audioEffectsController.getState().toBundle())
                    )
                }

                MediaSessionCommands.ACTION_SET_VIRTUALIZER -> {
                    audioEffectsController.setVirtualizer(args.getInt(MediaSessionCommands.ARG_STRENGTH, 0))
                    Futures.immediateFuture(
                        SessionResult(SessionResult.RESULT_SUCCESS, audioEffectsController.getState().toBundle())
                    )
                }

                MediaSessionCommands.ACTION_SET_LOUDNESS_NORM -> {
                    audioEffectsController.setLoudnessNormalization(
                        args.getBoolean(MediaSessionCommands.ARG_ENABLED, false),
                        args.getInt(MediaSessionCommands.ARG_GAIN_MB, 600)
                    )
                    Futures.immediateFuture(
                        SessionResult(SessionResult.RESULT_SUCCESS, audioEffectsController.getState().toBundle())
                    )
                }

                MediaSessionCommands.ACTION_RESET_AUDIO_EFFECTS -> {
                    audioEffectsController.resetToDefaults()
                    Futures.immediateFuture(
                        SessionResult(SessionResult.RESULT_SUCCESS, audioEffectsController.getState().toBundle())
                    )
                }

                MediaSessionCommands.ACTION_SET_SLEEP_TIMER -> {
                    val durationMs = args.getLong(MediaSessionCommands.ARG_DURATION_MS, 0L)
                    val label = args.getString(MediaSessionCommands.ARG_MODE_LABEL, "")
                    configureSleepTimer(durationMs, label)
                    Futures.immediateFuture(
                        SessionResult(SessionResult.RESULT_SUCCESS, currentSleepState().toBundle())
                    )
                }

                MediaSessionCommands.ACTION_GET_SLEEP_TIMER ->
                    Futures.immediateFuture(
                        SessionResult(SessionResult.RESULT_SUCCESS, currentSleepState().toBundle())
                    )

                else -> super.onCustomCommand(session, controller, customCommand, args)
            }
        }

        override fun onGetLibraryRoot(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<MediaItem>> {
            if (!isTrustedMediaController(session, browser)) {
                return Futures.immediateFuture(LibraryResult.ofError(SessionError.ERROR_PERMISSION_DENIED))
            }
            val isRecent = params?.isRecent == true
            val root = androidAutoLibrary.getRootItem(isRecent)
            return Futures.immediateFuture(LibraryResult.ofItem(root, params))
        }

        override fun onGetChildren(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
            if (!isTrustedMediaController(session, browser)) {
                return Futures.immediateFuture(LibraryResult.ofError(SessionError.ERROR_PERMISSION_DENIED))
            }
            return CallbackToFutureAdapter.getFuture { completer ->
                serviceScope.launch {
                    val items = runCatching {
                        androidAutoLibrary.getChildren(parentId, page, pageSize)
                    }.getOrDefault(emptyList())
                    completer.set(LibraryResult.ofItemList(ImmutableList.copyOf(items), params))
                }
                "MediaXPlaybackService.onGetChildren:$parentId"
            }
        }

        override fun onGetItem(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            mediaId: String
        ): ListenableFuture<LibraryResult<MediaItem>> {
            if (!isTrustedMediaController(session, browser)) {
                return Futures.immediateFuture(LibraryResult.ofError(SessionError.ERROR_PERMISSION_DENIED))
            }
            return CallbackToFutureAdapter.getFuture { completer ->
                serviceScope.launch {
                    val item = runCatching { androidAutoLibrary.getItem(mediaId) }.getOrNull()
                    if (item != null) {
                        completer.set(LibraryResult.ofItem(item, null))
                    } else {
                        completer.set(LibraryResult.ofError(SessionError.ERROR_BAD_VALUE))
                    }
                }
                "MediaXPlaybackService.onGetItem:$mediaId"
            }
        }

        override fun onSearch(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<Void>> {
            if (!isTrustedMediaController(session, browser)) {
                return Futures.immediateFuture(LibraryResult.ofError(SessionError.ERROR_PERMISSION_DENIED))
            }
            return CallbackToFutureAdapter.getFuture { completer ->
                serviceScope.launch {
                    val count = runCatching { androidAutoLibrary.search(query, 0, 50).size }.getOrDefault(0)
                    session.notifySearchResultChanged(browser, query, count, params)
                    completer.set(LibraryResult.ofVoid(params))
                }
                "MediaXPlaybackService.onSearch"
            }
        }

        override fun onGetSearchResult(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
            if (!isTrustedMediaController(session, browser)) {
                return Futures.immediateFuture(LibraryResult.ofError(SessionError.ERROR_PERMISSION_DENIED))
            }
            return CallbackToFutureAdapter.getFuture { completer ->
                serviceScope.launch {
                    val items = runCatching {
                        androidAutoLibrary.search(query, page, pageSize)
                    }.getOrDefault(emptyList())
                    completer.set(LibraryResult.ofItemList(ImmutableList.copyOf(items), params))
                }
                "MediaXPlaybackService.onGetSearchResult"
            }
        }

        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>
        ): ListenableFuture<MutableList<MediaItem>> {
            if (!isTrustedMediaController(mediaSession, controller)) {
                return Futures.immediateFuture(mutableListOf())
            }
            return CallbackToFutureAdapter.getFuture { completer ->
                serviceScope.launch {
                    val resolved = runCatching {
                        androidAutoLibrary.resolvePlayableItems(mediaItems)
                    }.getOrDefault(emptyList())
                    completer.set(resolved.toMutableList())
                }
                "MediaXPlaybackService.onAddMediaItems"
            }
        }

        override fun onPlaybackResumption(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
            if (!isTrustedMediaController(mediaSession, controller)) {
                return Futures.immediateFailedFuture(SecurityException("Untrusted media controller"))
            }
            return CallbackToFutureAdapter.getFuture { completer ->
                serviceScope.launch {
                    val restored = runCatching {
                        playbackRepository.restorePlaybackSession()
                    }.getOrNull()

                    if (restored == null || restored.queue.isEmpty()) {
                        completer.setException(IllegalStateException("No saved playback session"))
                    } else {
                        val items = restored.queue.map { item ->
                            val sub = restored.externalSubtitlesByMediaId[item.id]
                            MediaItemConverter.toMedia3Item(item, sub?.first, sub?.second)
                        }
                        completer.set(
                            MediaSession.MediaItemsWithStartPosition(
                                items,
                                restored.currentIndex,
                                restored.positionMs
                            )
                        )
                    }
                }
                "MediaXPlaybackService.onPlaybackResumption"
            }
        }
    }

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val trackSelector = DefaultTrackSelector(this)
        val mediaSourceFactory = DefaultMediaSourceFactory(delegatingDataSourceFactory)
        val player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(mediaSourceFactory)
            .setTrackSelector(trackSelector)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()
        exoPlayer = player

        player.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                audioEffectsController.attachToAudioSession(audioSessionId)
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                syncWidgetFromPlayer()
                if (isPlaying) {
                    startTransitionAndStatsLoop()
                } else {
                    crossfadeJob?.cancel()
                    fadeInJob?.cancel()
                    statsTickCounter = 0
                    player.volume = 1.0f
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                syncWidgetFromPlayer()
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                statsTickCounter = 0
                fadeInJob?.cancel()
                syncWidgetFromPlayer()
                if (crossfadeDurationSec > 0 && reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
                    fadeInJob = serviceScope.launch {
                        val fadeInSteps = (crossfadeDurationSec * 4).coerceIn(4, 24)
                        for (i in 1..fadeInSteps) {
                            if (!isActive || isClosingSession || exoPlayer?.isPlaying != true) break
                            exoPlayer?.volume = (0.25f + (0.75f * i / fadeInSteps)).coerceIn(0.25f, 1f)
                            delay(100L)
                        }
                        exoPlayer?.volume = 1f
                    }
                } else {
                    exoPlayer?.volume = 1f
                }
            }

            override fun onMetadata(metadata: Metadata) {
                val activeId = player.currentMediaItem?.mediaId ?: return
                extractEmbeddedLyrics(metadata)?.let { rawLyrics ->
                    serviceScope.launch {
                        lyricsRepository.saveLyricsText(activeId, rawLyrics, "Embedded Metadata")
                    }
                }
            }
        })

        serviceScope.launch {
            preferencesRepository.preferences.collect { prefs ->
                crossfadeDurationSec = prefs.crossfadeDurationSec
                stopPlaybackOnTaskRemoved = prefs.stopPlaybackOnTaskRemoved
                audioEffectsController.setLoudnessNormalization(
                    enabled = prefs.loudnessNormalizationEnabled,
                    targetGainMb = prefs.loudnessTargetGainMb
                )
                val nextAccent = resolveNotificationColorArgb(this@MediaXPlaybackService, prefs.themeConfig)
                val accentChanged = notificationAccentArgb != nextAccent
                notificationAccentArgb = nextAccent
                if (accentChanged && (exoPlayer?.mediaItemCount ?: 0) > 0) {
                    runCatching {
                        mediaLibrarySession?.setCustomLayout(ImmutableList.of())
                    }
                }
            }
        }

        val baseNotificationProvider = DefaultMediaNotificationProvider.Builder(this)
            .setChannelId(PLAYBACK_CHANNEL_ID)
            .setChannelName(R.string.notification_channel_playback)
            .build()
            .apply {
                setSmallIcon(R.drawable.ic_notification_playvo)
            }
        setMediaNotificationProvider(object : MediaNotification.Provider {
            override fun createNotification(
                mediaSession: MediaSession,
                customLayout: ImmutableList<CommandButton>,
                actionFactory: MediaNotification.ActionFactory,
                onNotificationChangedCallback: MediaNotification.Provider.Callback
            ): MediaNotification {
                val mediaNotification = baseNotificationProvider.createNotification(
                    mediaSession,
                    customLayout,
                    actionFactory,
                    onNotificationChangedCallback
                )
                lastNotificationId = mediaNotification.notificationId
                mediaNotification.notification.color = notificationAccentArgb
                mediaNotification.notification.deleteIntent = createClosePlayerPendingIntent()
                return mediaNotification
            }

            override fun handleCustomCommand(
                session: MediaSession,
                action: String,
                extras: Bundle
            ): Boolean = baseNotificationProvider.handleCustomCommand(session, action, extras)
        })

        val sessionActivityIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val sessionActivityPendingIntent = PendingIntent.getActivity(
            this,
            0,
            sessionActivityIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val sessionPlayer = object : ForwardingPlayer(player) {
            override fun stop() {
                closeSessionAndStopService(notifyControllers = true)
            }
        }

        mediaLibrarySession = MediaLibrarySession.Builder(this, sessionPlayer, sessionCallback)
            .setSessionActivity(sessionActivityPendingIntent)
            .build()
    }

    @OptIn(UnstableApi::class)
    private fun isTrustedMediaController(
        session: MediaSession,
        controller: MediaSession.ControllerInfo
    ): Boolean {
        if (controller.packageName == packageName || controller.uid == Process.myUid()) return true
        if (controller.uid == Process.SYSTEM_UID) return true
        if (session.isMediaNotificationController(controller)) return true
        if (session.isAutoCompanionController(controller)) return true
        if (session.isAutomotiveController(controller)) return true
        if (controller.packageName in TRUSTED_MEDIA_PACKAGES) {
            val isSystemApp = runCatching {
                val appInfo = packageManager.getApplicationInfo(controller.packageName, 0)
                (appInfo.flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)) != 0
            }.getOrDefault(false)
            if (isSystemApp) return true
        }
        return false
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_CLOSE_MEDIA_PLAYER -> {
                if (verifyInternalAuthNonce(this, intent)) {
                    closeSessionAndStopService(notifyControllers = true)
                }
                return START_NOT_STICKY
            }
            ACTION_WIDGET_PLAY_PAUSE,
            ACTION_WIDGET_NEXT,
            ACTION_WIDGET_PREVIOUS -> {
                if (verifyInternalAuthNonce(this, intent)) {
                    ensureWidgetForegroundStarted()
                    handleWidgetControlAction(intent.action!!)
                }
                return START_NOT_STICKY
            }
        }
        return super.onStartCommand(intent, flags, startId)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? =
        mediaLibrarySession

    override fun onTaskRemoved(rootIntent: Intent?) {
        if (stopPlaybackOnTaskRemoved) {
            closeSessionAndStopService(notifyControllers = true)
        } else {
            val player = exoPlayer
            if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
                closeSessionAndStopService(notifyControllers = true)
            }
        }
    }

    private fun createClosePlayerPendingIntent(): PendingIntent {
        val closeIntent = attachInternalAuthNonce(
            this,
            Intent(this, MediaXPlaybackService::class.java).apply {
                action = ACTION_CLOSE_MEDIA_PLAYER
            }
        )
        return PendingIntent.getService(
            this,
            CLOSE_PLAYER_REQUEST_CODE,
            closeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    internal fun closeSessionAndStopService(notifyControllers: Boolean = true) {
        if (isClosingSession) return
        isClosingSession = true
        try {
            crossfadeJob?.cancel()
            fadeInJob?.cancel()
            sleepTimerJob?.cancel()
            sleepRemainingMs = 0L
            sleepModeLabel = ""

            val snapshotMediaId = exoPlayer?.currentMediaItem?.mediaId?.takeIf { it.isNotBlank() }
            val snapshotPositionMs = exoPlayer?.currentPosition?.coerceAtLeast(0L) ?: 0L

            val session = mediaLibrarySession
            if (notifyControllers && session != null) {
                session.connectedControllers
                    .filter { it.packageName == packageName }
                    .forEach { controller ->
                        session.sendCustomCommand(
                            controller,
                            MediaSessionCommands.COMMAND_SESSION_DISMISSED,
                            Bundle.EMPTY
                        )
                    }
            }

            exoPlayer?.let { player ->
                player.playWhenReady = false
                player.volume = 1f
                player.stop()
                player.clearMediaItems()
            }

            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            (getSystemService(NOTIFICATION_SERVICE) as? NotificationManager)
                ?.cancel(lastNotificationId)
            PlayvoWidgetProvider.saveAndUpdateAll(
                context = this,
                title = null,
                subtitle = null,
                isPlaying = false,
                hasActiveMedia = false
            )
            if (snapshotMediaId != null) {
                serviceScope.launch {
                    withContext(NonCancellable + Dispatchers.IO) {
                        runCatching {
                            mediaLibraryRepository.saveResumePosition(snapshotMediaId, snapshotPositionMs)
                        }
                    }
                    stopSelf()
                }
            } else {
                stopSelf()
            }
        } finally {
            isClosingSession = false
        }
    }

    private fun syncWidgetFromPlayer() {
        val player = exoPlayer ?: return
        val current = player.currentMediaItem
        val hasItem = player.mediaItemCount > 0 && current != null
        val title = current?.mediaMetadata?.title?.toString()
        val subtitle = current?.mediaMetadata?.artist?.toString()
            ?: current?.mediaMetadata?.albumTitle?.toString()
        PlayvoWidgetProvider.saveAndUpdateAll(
            context = this,
            title = title,
            subtitle = subtitle,
            isPlaying = player.isPlaying,
            hasActiveMedia = hasItem
        )
    }

    private fun ensureWidgetForegroundStarted() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NOTIFICATION_SERVICE) as? NotificationManager
            if (nm?.getNotificationChannel(WIDGET_CHANNEL_ID) == null) {
                nm?.createNotificationChannel(
                    NotificationChannel(
                        WIDGET_CHANNEL_ID,
                        "Playback Controls",
                        NotificationManager.IMPORTANCE_LOW
                    ).apply {
                        lightColor = notificationAccentArgb
                    }
                )
            }
        }
        val notification: Notification = NotificationCompat.Builder(this, WIDGET_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_playvo)
            .setColor(notificationAccentArgb)
            .setContentTitle(getString(R.string.app_name))
            .setContentText("Playback controls ready")
            .setSilent(true)
            .build()
        try {
            startForeground(lastNotificationId, notification)
        } catch (_: Throwable) {
            // ForegroundServiceStartNotAllowedException on Android 12+ background launches
        }
    }

    private fun handleWidgetControlAction(action: String) {
        val player = exoPlayer ?: return
        if (player.mediaItemCount > 0) {
            when (action) {
                ACTION_WIDGET_PLAY_PAUSE -> if (player.isPlaying) player.pause() else player.play()
                ACTION_WIDGET_NEXT -> if (player.hasNextMediaItem()) player.seekToNextMediaItem() else player.seekTo(0L)
                ACTION_WIDGET_PREVIOUS -> if (player.hasPreviousMediaItem()) player.seekToPreviousMediaItem() else player.seekTo(0L)
            }
            syncWidgetFromPlayer()
            return
        }

        serviceScope.launch {
            val restored = runCatching { playbackRepository.restorePlaybackSession() }.getOrNull()
            if (restored == null || restored.queue.isEmpty()) {
                ServiceCompat.stopForeground(this@MediaXPlaybackService, ServiceCompat.STOP_FOREGROUND_REMOVE)
                stopSelf()
                return@launch
            }
            val items = restored.queue.map { item ->
                val sub = restored.externalSubtitlesByMediaId[item.id]
                MediaItemConverter.toMedia3Item(item, sub?.first, sub?.second)
            }
            val targetIdx = when (action) {
                ACTION_WIDGET_NEXT -> (restored.currentIndex + 1).coerceAtMost(items.lastIndex)
                ACTION_WIDGET_PREVIOUS -> (restored.currentIndex - 1).coerceAtLeast(0)
                else -> restored.currentIndex.coerceIn(0, items.lastIndex)
            }
            val startPos = if (action == ACTION_WIDGET_PLAY_PAUSE) restored.positionMs else 0L
            player.setMediaItems(items, targetIdx, startPos)
            player.setPlaybackSpeed(restored.playbackSpeed)
            player.prepare()
            player.play()
            syncWidgetFromPlayer()
        }
    }

    override fun onDestroy() {
        sleepTimerJob?.cancel()
        crossfadeJob?.cancel()
        fadeInJob?.cancel()
        audioEffectsController.release()
        serviceScope.cancel()
        mediaLibrarySession?.run {
            player.release()
            release()
            mediaLibrarySession = null
        }
        exoPlayer = null
        super.onDestroy()
    }

    private fun startTransitionAndStatsLoop() {
        crossfadeJob?.cancel()
        crossfadeJob = serviceScope.launch {
            while (isActive) {
                val player = exoPlayer ?: break
                if (player.isPlaying) {
                    val dur = player.duration
                    val pos = player.currentPosition
                    if (crossfadeDurationSec > 0 && dur > 0L && player.hasNextMediaItem()) {
                        val fadeMs = crossfadeDurationSec * 1_000L
                        val remaining = dur - pos
                        if (remaining in 1..fadeMs) {
                            player.volume = (remaining.toFloat() / fadeMs).coerceIn(0.15f, 1f)
                        }
                    }
                    statsTickCounter++
                    if (statsTickCounter % 20 == 0) {
                        player.currentMediaItem?.mediaId?.let { id ->
                            musicStatsRepository.recordListenDuration(id, 5_000L)
                        }
                    }
                }
                delay(250L)
            }
        }
    }

    private fun configureSleepTimer(durationMs: Long, label: String) {
        sleepTimerJob?.cancel()
        if (durationMs <= 0L) {
            sleepRemainingMs = 0L
            sleepModeLabel = ""
            return
        }
        sleepRemainingMs = durationMs
        sleepModeLabel = label.ifBlank { "${durationMs / 60_000L}m" }
        sleepTimerJob = serviceScope.launch {
            while (isActive && sleepRemainingMs > 0L) {
                delay(1_000L)
                sleepRemainingMs = (sleepRemainingMs - 1_000L).coerceAtLeast(0L)
            }
            if (isActive && sleepRemainingMs == 0L) {
                val player = exoPlayer
                if (player != null && player.isPlaying) {
                    for (step in 5 downTo 1) {
                        player.volume = step / 5f
                        delay(150L)
                    }
                    player.pause()
                    player.volume = 1f
                }
                sleepModeLabel = ""
            }
        }
    }

    private fun currentSleepState(): SleepTimerState = SleepTimerState(
        isActive = sleepRemainingMs > 0L,
        remainingMs = sleepRemainingMs,
        modeLabel = sleepModeLabel
    )

    @OptIn(UnstableApi::class)
    private fun extractEmbeddedLyrics(metadata: Metadata): String? {
        for (i in 0 until metadata.length()) {
            when (val entry = metadata.get(i)) {
                is CommentFrame -> {
                    if (entry.description.contains("lyric", ignoreCase = true) && entry.text.isNotBlank()) {
                        return entry.text
                    }
                }
                is TextInformationFrame -> {
                    if ((entry.id.equals("USLT", ignoreCase = true) ||
                            entry.description.orEmpty().contains("lyric", ignoreCase = true)) &&
                        entry.values.isNotEmpty()
                    ) {
                        val joined = entry.values.joinToString("\n")
                        if (joined.isNotBlank()) return joined
                    }
                }
                is VorbisComment -> {
                    if (entry.key.equals("LYRICS", ignoreCase = true) ||
                        entry.key.equals("UNSYNCEDLYRICS", ignoreCase = true)
                    ) {
                        if (entry.value.isNotBlank()) return entry.value
                    }
                }
            }
        }
        return null
    }

    @OptIn(UnstableApi::class)
    private fun readDecoderInfo(): DecoderInfo {
        val player = exoPlayer ?: return DecoderInfo()
        val vf = player.videoFormat
        val af = player.audioFormat
        val counters = player.videoDecoderCounters
        val resolution = if (vf != null && vf.width > 0 && vf.height > 0) {
            "${vf.width} x ${vf.height}"
        } else {
            val size = player.videoSize
            if (size.width > 0 && size.height > 0) "${size.width} x ${size.height}" else "-"
        }
        return DecoderInfo(
            videoCodec = vf?.codecs ?: vf?.sampleMimeType ?: "Unavailable",
            videoMimeType = vf?.sampleMimeType ?: "-",
            resolution = resolution,
            frameRate = vf?.frameRate?.takeIf { it > 0f } ?: 0f,
            videoBitrateBps = vf?.bitrate?.takeIf { it > 0 } ?: 0,
            audioCodec = af?.codecs ?: af?.sampleMimeType ?: "Unavailable",
            audioMimeType = af?.sampleMimeType ?: "-",
            audioChannels = af?.channelCount?.takeIf { it > 0 } ?: 0,
            audioSampleRateHz = af?.sampleRate?.takeIf { it > 0 } ?: 0,
            audioBitrateBps = af?.bitrate?.takeIf { it > 0 } ?: 0,
            droppedFrames = counters?.droppedBufferCount ?: 0,
            renderedFrames = counters?.renderedOutputBufferCount ?: 0
        )
    }

    @OptIn(UnstableApi::class)
    private fun performFrameStep(forward: Boolean) {
        val player = exoPlayer ?: return
        if (player.isPlaying) {
            player.pause()
        }
        val fps = player.videoFormat?.frameRate?.takeIf { it > 0f } ?: 30f
        val frameMs = (1000f / fps).toLong().coerceIn(16L, 100L)
        val duration = player.duration.takeIf { it > 0L } ?: Long.MAX_VALUE
        val target = if (forward) {
            (player.currentPosition + frameMs).coerceAtMost(duration)
        } else {
            (player.currentPosition - frameMs).coerceAtLeast(0L)
        }
        player.seekTo(target)
    }
}
