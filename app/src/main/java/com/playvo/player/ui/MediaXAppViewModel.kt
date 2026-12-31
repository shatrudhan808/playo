package com.playvo.player.ui

import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.Player
import com.playvo.player.domain.model.LibraryPermissionState
import com.playvo.player.domain.model.MediaItemModel
import com.playvo.player.domain.model.MediaType
import com.playvo.player.domain.model.PlaybackState
import com.playvo.player.domain.model.PlaylistModel
import com.playvo.player.domain.model.ThemePersonalizationConfig
import com.playvo.player.domain.model.UserPreferences
import com.playvo.player.domain.model.VaultStatus
import com.playvo.player.domain.repository.MediaLibraryRepository
import com.playvo.player.domain.repository.PersonalizationRepository
import com.playvo.player.domain.repository.PlaylistRepository
import com.playvo.player.domain.repository.PreferencesRepository
import com.playvo.player.player.PlayerController
import com.playvo.player.vault.VaultSessionManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class MediaXAppViewModel @Inject constructor(
    private val playerController: PlayerController,
    private val mediaLibraryRepository: MediaLibraryRepository,
    private val playlistRepository: PlaylistRepository,
    private val preferencesRepository: PreferencesRepository,
    private val personalizationRepository: PersonalizationRepository,
    private val vaultSessionManager: VaultSessionManager
) : ViewModel() {

    val playbackState: StateFlow<PlaybackState> = playerController.playbackState
    val player: StateFlow<Player?> = playerController.player
    val vaultStatus: StateFlow<VaultStatus> = vaultSessionManager.status

    val onboardingCompleted: StateFlow<Boolean?> = preferencesRepository.preferences
        .map<UserPreferences, Boolean?> { it.onboardingCompleted }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val themeConfig: StateFlow<ThemePersonalizationConfig> = preferencesRepository.preferences
        .map { it.themeConfig }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ThemePersonalizationConfig())

    val playlists: StateFlow<List<PlaylistModel>> = playlistRepository.observePlaylists()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val recycleBinItems: StateFlow<List<MediaItemModel>> = mediaLibraryRepository.observeRecycleBin()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _contextMenuTarget = MutableStateFlow<MediaItemModel?>(null)
    val contextMenuTarget: StateFlow<MediaItemModel?> = _contextMenuTarget.asStateFlow()

    private val _infoSheetTarget = MutableStateFlow<MediaItemModel?>(null)
    val infoSheetTarget: StateFlow<MediaItemModel?> = _infoSheetTarget.asStateFlow()

    private val _playlistPickerTargets = MutableStateFlow<List<MediaItemModel>>(emptyList())
    val playlistPickerTargets: StateFlow<List<MediaItemModel>> = _playlistPickerTargets.asStateFlow()

    private val _statusBannerMessage = MutableStateFlow<String?>(null)
    val statusBannerMessage: StateFlow<String?> = _statusBannerMessage.asStateFlow()

    private val _pendingExternalNavigation = MutableStateFlow<MediaType?>(null)
    val pendingExternalNavigation: StateFlow<MediaType?> = _pendingExternalNavigation.asStateFlow()

    private data class DismissedPlaybackSnapshot(
        val item: MediaItemModel,
        val queue: List<MediaItemModel>,
        val positionMs: Long
    )

    private var lastDismissedSnapshot: DismissedPlaybackSnapshot? = null

    init {
        playerController.restoreLastSessionIfIdle()
        viewModelScope.launch {
            personalizationRepository.ensureBuiltInProfilesSeeded()
            val prefs = preferencesRepository.preferences.first()
            if (prefs.autoScanOnLaunch &&
                mediaLibraryRepository.checkPermissionState() != LibraryPermissionState.DENIED
            ) {
                mediaLibraryRepository.scanLibrary()
            }
        }
    }

    fun playMedia(item: MediaItemModel, queue: List<MediaItemModel> = listOf(item)) {
        playerController.playMedia(item, queue)
    }

    fun playNext(item: MediaItemModel) {
        playerController.playNext(item)
        _statusBannerMessage.value = "Playing next: ${item.title}"
    }

    fun addToQueue(item: MediaItemModel) {
        playerController.addToQueue(item)
        _statusBannerMessage.value = "Added to queue: ${item.title}"
    }

    fun addBatchToQueue(items: List<MediaItemModel>) {
        if (items.isEmpty()) return
        items.forEach { playerController.addToQueue(it) }
        _statusBannerMessage.value = "Added ${items.size} track(s) to queue"
    }

    fun togglePlayPause() = playerController.togglePlayPause()
    fun skipNext() = playerController.skipNext()
    fun skipPrevious() = playerController.skipPrevious()
    fun seekTo(positionMs: Long) = playerController.seekTo(positionMs)
    fun seekRelative(deltaMs: Long) = playerController.seekRelative(deltaMs)
    fun toggleShuffle() = playerController.toggleShuffle()
    fun cycleRepeatMode() = playerController.cycleRepeatMode()
    fun setPlaybackSpeed(speed: Float) = playerController.setPlaybackSpeed(speed)
    fun stopPlayback() = playerController.stopPlayback()
    fun dismissMiniPlayerWithUndo(): String? {
        val current = playbackState.value
        val item = current.currentItem ?: return null
        lastDismissedSnapshot = DismissedPlaybackSnapshot(
            item = item,
            queue = current.queue.ifEmpty { listOf(item) },
            positionMs = current.positionMs
        )
        playerController.stopPlayback()
        return item.title
    }
    fun undoDismissMiniPlayer() {
        val snap = lastDismissedSnapshot ?: return
        lastDismissedSnapshot = null
        playerController.playMedia(snap.item, snap.queue)
        if (snap.positionMs > 0L) {
            playerController.seekTo(snap.positionMs)
        }
    }
    fun clearPlaybackError() = playerController.clearError()

    fun onAppBackgrounded(isVideoScreenVisible: Boolean = true) {
        playerController.onAppBackgrounded(allowVideoPause = isVideoScreenVisible)
        vaultSessionManager.onAppBackgrounded()
    }

    fun onAppForegrounded() {
        playerController.onAppForegrounded()
    }

    fun toggleFavorite(item: MediaItemModel) {
        viewModelScope.launch { mediaLibraryRepository.toggleFavorite(item.id) }
    }

    fun openContextMenu(item: MediaItemModel) {
        _contextMenuTarget.value = item
    }

    fun dismissContextMenu() {
        _contextMenuTarget.value = null
    }

    fun openMediaInfo(item: MediaItemModel) {
        _infoSheetTarget.value = item
    }

    fun dismissMediaInfo() {
        _infoSheetTarget.value = null
    }

    fun openPlaylistPicker(item: MediaItemModel) {
        _playlistPickerTargets.value = listOf(item)
    }

    fun openPlaylistPickerForBatch(items: List<MediaItemModel>) {
        _playlistPickerTargets.value = items
    }

    fun dismissPlaylistPicker() {
        _playlistPickerTargets.value = emptyList()
    }

    fun addMediaListToPlaylist(playlistId: Long, mediaItems: List<MediaItemModel>) {
        if (mediaItems.isEmpty()) return
        viewModelScope.launch {
            playlistRepository.addMediaListToPlaylist(playlistId, mediaItems.map { it.id })
            _playlistPickerTargets.value = emptyList()
            _statusBannerMessage.value = "Added ${mediaItems.size} item(s) to playlist"
        }
    }

    fun createPlaylistAndAddBatch(name: String, mediaItems: List<MediaItemModel>) {
        val trimmed = name.trim()
        if (trimmed.isBlank()) return
        viewModelScope.launch {
            val playlistId = playlistRepository.createPlaylist(trimmed)
            if (mediaItems.isNotEmpty()) {
                playlistRepository.addMediaListToPlaylist(playlistId, mediaItems.map { it.id })
                _playlistPickerTargets.value = emptyList()
            }
            _statusBannerMessage.value = "Created playlist \"$trimmed\""
        }
    }

    fun importSafUris(uris: List<Uri>, autoPlayFirst: Boolean = true) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val imported = mediaLibraryRepository.importSafUris(uris)
            if (imported.isNotEmpty()) {
                _statusBannerMessage.value = "Imported ${imported.size} media item(s)"
                if (autoPlayFirst) playerController.playMedia(imported.first(), imported)
            } else {
                _statusBannerMessage.value = "Could not read selected file"
            }
        }
    }

    fun rescanLibrary() {
        viewModelScope.launch {
            mediaLibraryRepository.scanLibrary().fold(
                onSuccess = { count -> _statusBannerMessage.value = "Indexed $count media items" },
                onFailure = { _statusBannerMessage.value = "Library scan failed" }
            )
        }
    }

    fun handleExternalViewIntent(intent: Intent?) {
        if (intent?.action != Intent.ACTION_VIEW) return
        val uri = intent.data
            ?: intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
            ?: return
        val explicitMime = intent.type
        viewModelScope.launch {
            val resolved = mediaLibraryRepository.importExternalUri(uri, explicitMime)
            if (resolved != null) {
                playerController.playMedia(resolved, listOf(resolved))
                _pendingExternalNavigation.value = resolved.type
            } else {
                _statusBannerMessage.value = "Unable to open selected media"
            }
        }
    }

    fun requestOpenActivePlayer() {
        viewModelScope.launch {
            val active = playbackState.value.currentItem
            if (active != null) {
                _pendingExternalNavigation.value = active.type
                return@launch
            }
            val restored = kotlinx.coroutines.withTimeoutOrNull(600L) {
                playbackState.map { it.currentItem }.first { it != null }
            }
            if (restored != null) {
                _pendingExternalNavigation.value = restored.type
            }
        }
    }

    fun consumePendingExternalNavigation() {
        _pendingExternalNavigation.value = null
    }

    fun moveToRecycleBin(item: MediaItemModel) {
        viewModelScope.launch {
            mediaLibraryRepository.moveToRecycleBin(item.id)
            removeItemsFromPlaybackQueue(setOf(item.id))
            _statusBannerMessage.value = "Moved \"${item.title}\" to Recycle Bin"
        }
    }

    fun restoreFromRecycleBin(item: MediaItemModel) {
        viewModelScope.launch {
            mediaLibraryRepository.restoreFromRecycleBin(item.id)
            _statusBannerMessage.value = "Restored \"${item.title}\""
        }
    }

    fun onMediaDeletedFromDevice(item: MediaItemModel, removedFromDevice: Boolean = true) {
        onMediaBatchDeletedFromDevice(listOf(item), removedFromDevice)
    }

    fun onMediaBatchDeletedFromDevice(items: List<MediaItemModel>, removedFromDevice: Boolean = true) {
        if (items.isEmpty()) return
        viewModelScope.launch {
            items.forEach { mediaLibraryRepository.deleteMediaRecord(it.id) }
            removeItemsFromPlaybackQueue(items.mapTo(mutableSetOf()) { it.id })
            _statusBannerMessage.value = when {
                items.size == 1 && removedFromDevice -> "Deleted \"${items.first().title}\""
                items.size == 1 -> "Removed \"${items.first().title}\" from Playo"
                removedFromDevice -> "Deleted ${items.size} items permanently"
                else -> "Removed ${items.size} items from Playo"
            }
        }
    }

    private fun removeItemsFromPlaybackQueue(itemIds: Set<String>) {
        val state = playbackState.value
        val remainingCount = state.queue.count { it.id !in itemIds }
        if (remainingCount == 0 && state.currentItem?.id in itemIds) {
            playerController.stopPlayback()
            return
        }
        state.queue.indices.reversed().forEach { idx ->
            if (state.queue[idx].id in itemIds) {
                playerController.removeFromQueue(idx)
            }
        }
    }

    fun showStatusMessage(message: String) {
        _statusBannerMessage.value = message
    }

    fun consumeStatusMessage() { _statusBannerMessage.value = null }
    fun requiredMediaPermissions(): Array<String> = mediaLibraryRepository.requiredMediaPermissions()
}
