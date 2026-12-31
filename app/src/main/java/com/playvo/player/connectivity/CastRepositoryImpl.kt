package com.playvo.player.connectivity

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.cast.CastPlayer
import androidx.media3.cast.SessionAvailabilityListener
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.mediarouter.media.MediaControlIntent
import androidx.mediarouter.media.MediaRouteSelector
import androidx.mediarouter.media.MediaRouter
import com.playvo.player.domain.model.CastCompatibilityReport
import com.playvo.player.domain.model.CastCompatibilityStatus
import com.playvo.player.domain.model.CastRouteInfo
import com.playvo.player.domain.model.CastSessionStatus
import com.playvo.player.domain.model.MediaItemModel
import com.playvo.player.domain.repository.CastRepository
import com.google.android.gms.cast.CastMediaControlIntent
import com.google.android.gms.cast.framework.CastContext
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

@OptIn(UnstableApi::class)
@Singleton
class CastRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val compatibilityChecker: CastCompatibilityChecker,
    private val castHttpServer: CastHttpMediaServer
) : CastRepository {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _routes = MutableStateFlow<List<CastRouteInfo>>(emptyList())
    override val routes: StateFlow<List<CastRouteInfo>> = _routes.asStateFlow()

    private val _sessionStatus = MutableStateFlow(CastSessionStatus())
    override val sessionStatus: StateFlow<CastSessionStatus> = _sessionStatus.asStateFlow()

    override val isProxyRunning: StateFlow<Boolean> = castHttpServer.isRunning
    override val proxyPort: StateFlow<Int> = castHttpServer.port

    private var castContext: CastContext? = null
    private var castPlayer: CastPlayer? = null
    private var mediaRouter: MediaRouter? = null
    private var discoveryCallbackRegistered = false
    private var pollerJob: Job? = null

    private val routeSelector: MediaRouteSelector by lazy {
        MediaRouteSelector.Builder()
            .addControlCategory(CastMediaControlIntent.categoryForCast(CastMediaControlIntent.DEFAULT_MEDIA_RECEIVER_APPLICATION_ID))
            .addControlCategory(MediaControlIntent.CATEGORY_REMOTE_PLAYBACK)
            .build()
    }

    private val routerCallback = object : MediaRouter.Callback() {
        override fun onRouteAdded(router: MediaRouter, route: MediaRouter.RouteInfo) = refreshRoutes(router)
        override fun onRouteRemoved(router: MediaRouter, route: MediaRouter.RouteInfo) = refreshRoutes(router)
        override fun onRouteChanged(router: MediaRouter, route: MediaRouter.RouteInfo) = refreshRoutes(router)
        override fun onRouteSelected(router: MediaRouter, route: MediaRouter.RouteInfo, reason: Int) {
            refreshRoutes(router)
            _sessionStatus.update {
                it.copy(
                    isCasting = true,
                    deviceName = route.name,
                    routeId = route.id,
                    errorMessage = null
                )
            }
        }

        override fun onRouteUnselected(router: MediaRouter, route: MediaRouter.RouteInfo, reason: Int) {
            refreshRoutes(router)
            castHttpServer.stop()
            _sessionStatus.update { CastSessionStatus() }
        }
    }

    private fun ensureInitialized() {
        if (mediaRouter == null) {
            runCatching {
                mediaRouter = MediaRouter.getInstance(context)
            }
        }
        if (castContext == null) {
            runCatching {
                val ctx = CastContext.getSharedInstance(context)
                castContext = ctx
                val player = CastPlayer(ctx)
                player.setSessionAvailabilityListener(object : SessionAvailabilityListener {
                    override fun onCastSessionAvailable() {
                        val name = runCatching {
                            ctx.sessionManager.currentCastSession?.castDevice?.friendlyName
                        }.getOrNull().orEmpty()
                        _sessionStatus.update {
                            it.copy(
                                isCasting = true,
                                deviceName = name.ifBlank { it.deviceName },
                                errorMessage = null
                            )
                        }
                        startPositionPolling()
                    }

                    override fun onCastSessionUnavailable() {
                        stopPositionPolling()
                        castHttpServer.stop()
                        _sessionStatus.value = CastSessionStatus()
                    }
                })
                player.addListener(object : Player.Listener {
                    override fun onIsPlayingChanged(isPlaying: Boolean) = syncFromCastPlayer()
                    override fun onPlaybackStateChanged(playbackState: Int) = syncFromCastPlayer()
                    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) = syncFromCastPlayer()
                    override fun onPlayerError(error: PlaybackException) {
                        _sessionStatus.update {
                            it.copy(
                                errorMessage = error.localizedMessage ?: "Cast receiver playback error",
                                isBuffering = false
                            )
                        }
                    }
                })
                castPlayer = player
            }.onFailure { err ->
                _sessionStatus.update {
                    it.copy(
                        errorMessage = "Google Cast unavailable on this device/build (${err.javaClass.simpleName})."
                    )
                }
            }
        }
    }

    override fun startDiscovery() {
        ensureInitialized()
        val router = mediaRouter ?: return
        if (!discoveryCallbackRegistered) {
            router.addCallback(routeSelector, routerCallback, MediaRouter.CALLBACK_FLAG_REQUEST_DISCOVERY)
            discoveryCallbackRegistered = true
        }
        refreshRoutes(router)
    }

    override fun stopDiscovery() {
        val router = mediaRouter ?: return
        if (discoveryCallbackRegistered) {
            router.removeCallback(routerCallback)
            discoveryCallbackRegistered = false
        }
    }

    override fun connectToRoute(routeId: String): Result<Unit> {
        ensureInitialized()
        val router = mediaRouter ?: return Result.failure(IllegalStateException("MediaRouter unavailable"))
        val route = router.routes.firstOrNull { it.id == routeId }
            ?: return Result.failure(IllegalArgumentException("Cast route no longer available"))
        return runCatching {
            router.selectRoute(route)
            _sessionStatus.update {
                it.copy(
                    isCasting = true,
                    deviceName = route.name,
                    routeId = route.id,
                    errorMessage = null
                )
            }
        }
    }

    override fun disconnectCast() {
        stopPositionPolling()
        runCatching { castPlayer?.stop() }
        runCatching { castPlayer?.clearMediaItems() }
        runCatching {
            castContext?.sessionManager?.endCurrentSession(true)
        }
        runCatching {
            val router = mediaRouter
            if (router != null) {
                router.selectRoute(router.defaultRoute)
            }
        }
        castHttpServer.stop()
        _sessionStatus.value = CastSessionStatus()
    }

    override fun checkCompatibility(item: MediaItemModel): CastCompatibilityReport =
        compatibilityChecker.evaluate(item)

    override suspend fun castMediaItem(
        item: MediaItemModel,
        queue: List<MediaItemModel>,
        startPositionMs: Long
    ): Result<Unit> {
        val report = checkCompatibility(item)
        if (report.status == CastCompatibilityStatus.BLOCKED_PRIVATE_VAULT ||
            report.status == CastCompatibilityStatus.UNSUPPORTED_FORMAT
        ) {
            return Result.failure(IllegalStateException(report.reason))
        }

        ensureInitialized()
        val cp = castPlayer ?: return Result.failure(
            IllegalStateException("CastPlayer not ready. Ensure Play Services Cast is active and select a receiver.")
        )

        val effectiveQueue = if (queue.isEmpty()) listOf(item) else queue
        val mediaItems = mutableListOf<MediaItem>()
        for (qItem in effectiveQueue) {
            val qReport = compatibilityChecker.evaluate(qItem)
            if (qReport.status == CastCompatibilityStatus.BLOCKED_PRIVATE_VAULT) {
                return Result.failure(SecurityException(qReport.reason))
            }
            if (qReport.status == CastCompatibilityStatus.UNSUPPORTED_FORMAT) {
                continue
            }
            val resolvedUri = if (qReport.status == CastCompatibilityStatus.REQUIRES_LOCAL_PROXY) {
                castHttpServer.registerMedia(qItem, qReport.resolvedMimeType).getOrElse { err ->
                    return Result.failure(err)
                }
            } else {
                qItem.uriString
            }

            val metaBuilder = MediaMetadata.Builder()
                .setTitle(qItem.title)
                .setArtist(qItem.artist.ifBlank { null })
                .setAlbumTitle(qItem.album.ifBlank { null })
            mediaItems += MediaItem.Builder()
                .setMediaId(qItem.id)
                .setUri(Uri.parse(resolvedUri))
                .setMimeType(qReport.resolvedMimeType)
                .setMediaMetadata(metaBuilder.build())
                .build()
        }

        if (mediaItems.isEmpty()) {
            return Result.failure(IllegalStateException("No cast-compatible items in queue."))
        }
        val startIndex = mediaItems.indexOfFirst { it.mediaId == item.id }.coerceAtLeast(0)
        return runCatching {
            cp.setMediaItems(mediaItems, startIndex, startPositionMs.coerceAtLeast(0L))
            cp.prepare()
            cp.play()
            _sessionStatus.update {
                it.copy(
                    isCasting = true,
                    activeMediaId = item.id,
                    activeMediaTitle = item.title,
                    activeMediaSubtitle = item.displaySubtitle,
                    durationMs = item.durationMs,
                    positionMs = startPositionMs,
                    isPlaying = true,
                    compatibilityNote = report.reason,
                    errorMessage = null
                )
            }
            startPositionPolling()
        }
    }

    override fun togglePlayPause() {
        val cp = castPlayer ?: return
        if (cp.isPlaying) cp.pause() else cp.play()
        syncFromCastPlayer()
    }

    override fun seekTo(positionMs: Long) {
        val cp = castPlayer ?: return
        cp.seekTo(positionMs.coerceAtLeast(0L))
        syncFromCastPlayer()
    }

    override fun skipNext() {
        val cp = castPlayer ?: return
        if (cp.hasNextMediaItem()) cp.seekToNextMediaItem()
        syncFromCastPlayer()
    }

    override fun skipPrevious() {
        val cp = castPlayer ?: return
        if (cp.hasPreviousMediaItem()) cp.seekToPreviousMediaItem()
        syncFromCastPlayer()
    }

    override fun setVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        runCatching {
            castContext?.sessionManager?.currentCastSession?.volume = clamped.toDouble()
            castPlayer?.volume = clamped
        }
        _sessionStatus.update { it.copy(volume = clamped, isMuted = clamped == 0f) }
    }

    override fun toggleMute() {
        val currentMuted = _sessionStatus.value.isMuted
        val nextMute = !currentMuted
        runCatching {
            castContext?.sessionManager?.currentCastSession?.isMute = nextMute
        }
        _sessionStatus.update { it.copy(isMuted = nextMute) }
    }

    override fun stopCastingAndHandoffLocal(): Long {
        val lastPos = castPlayer?.currentPosition ?: _sessionStatus.value.positionMs
        disconnectCast()
        return lastPos.coerceAtLeast(0L)
    }

    private fun refreshRoutes(router: MediaRouter) {
        val selectedId = router.selectedRoute.id
        val discovered = router.routes
            .filter { !it.isDefault && !it.isBluetooth }
            .map { route ->
                CastRouteInfo(
                    routeId = route.id,
                    name = route.name,
                    description = route.description.orEmpty().ifBlank { "Google Cast Receiver" },
                    isConnected = route.id == selectedId && route.connectionState == MediaRouter.RouteInfo.CONNECTION_STATE_CONNECTED,
                    isConnecting = route.connectionState == MediaRouter.RouteInfo.CONNECTION_STATE_CONNECTING,
                    supportsVideo = route.supportsControlCategory(MediaControlIntent.CATEGORY_REMOTE_PLAYBACK)
                )
            }
        _routes.value = discovered
    }

    private fun startPositionPolling() {
        pollerJob?.cancel()
        pollerJob = scope.launch {
            while (isActive) {
                syncFromCastPlayer()
                delay(1_000L)
            }
        }
    }

    private fun stopPositionPolling() {
        pollerJob?.cancel()
        pollerJob = null
    }

    private fun syncFromCastPlayer() {
        val cp = castPlayer ?: return
        val session = runCatching { castContext?.sessionManager?.currentCastSession }.getOrNull()
        val remoteTitle = cp.currentMediaItem?.mediaMetadata?.title?.toString()
        val remoteArtist = cp.currentMediaItem?.mediaMetadata?.artist?.toString()
        _sessionStatus.update { prev ->
            prev.copy(
                isCasting = cp.isCastSessionAvailable || prev.isCasting,
                deviceName = session?.castDevice?.friendlyName ?: prev.deviceName,
                activeMediaId = cp.currentMediaItem?.mediaId ?: prev.activeMediaId,
                activeMediaTitle = remoteTitle ?: prev.activeMediaTitle,
                activeMediaSubtitle = remoteArtist ?: prev.activeMediaSubtitle,
                positionMs = cp.currentPosition.coerceAtLeast(0L),
                durationMs = cp.duration.takeIf { it > 0L } ?: prev.durationMs,
                isPlaying = cp.isPlaying,
                isBuffering = cp.playbackState == Player.STATE_BUFFERING,
                volume = session?.volume?.toFloat()?.coerceIn(0f, 1f) ?: prev.volume,
                isMuted = session?.isMute ?: prev.isMuted
            )
        }
    }
}
