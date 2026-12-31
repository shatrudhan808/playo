package com.playvo.player.ui.screens.vault

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.playvo.player.domain.model.VaultImportProgress
import com.playvo.player.domain.model.VaultItemModel
import com.playvo.player.domain.model.VaultMediaType
import com.playvo.player.domain.model.VaultStatus
import com.playvo.player.domain.repository.PreferencesRepository
import com.playvo.player.domain.repository.VaultRepository
import com.playvo.player.vault.VaultCryptoEngine
import com.playvo.player.vault.VaultMediaDataSource
import com.playvo.player.vault.VaultSessionManager
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class VaultViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val vaultRepository: VaultRepository,
    private val preferencesRepository: PreferencesRepository,
    private val cryptoEngine: VaultCryptoEngine,
    private val sessionManager: VaultSessionManager
) : ViewModel() {

    val vaultStatus: StateFlow<VaultStatus> = vaultRepository.vaultStatus
    val importProgress: StateFlow<VaultImportProgress> = vaultRepository.importProgress

    val autoLockMinutes: StateFlow<Int> = preferencesRepository.preferences
        .map { it.vaultAutoLockMinutes }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 1)

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    val vaultItems: StateFlow<List<VaultItemModel>> = _searchQuery
        .flatMapLatest { q -> vaultRepository.observeVaultItems(q) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _activeVaultItem = MutableStateFlow<VaultItemModel?>(null)
    val activeVaultItem: StateFlow<VaultItemModel?> = _activeVaultItem.asStateFlow()

    private val _decryptedImageBitmap = MutableStateFlow<Bitmap?>(null)
    val decryptedImageBitmap: StateFlow<Bitmap?> = _decryptedImageBitmap.asStateFlow()

    private var vaultExoPlayer: ExoPlayer? = null
    private val _playerState = MutableStateFlow<ExoPlayer?>(null)
    val vaultPlayer: StateFlow<ExoPlayer?> = _playerState.asStateFlow()

    init {
        viewModelScope.launch {
            vaultStatus.collect { status ->
                if (!status.isUnlocked) {
                    releaseVaultMediaPlayer()
                    _activeVaultItem.value = null
                }
            }
        }
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setupVault(pin: String, recoveryPhrase: String, onSuccess: () -> Unit) {
        viewModelScope.launch {
            _errorMessage.value = null
            vaultRepository.setupVault(pin, recoveryPhrase).fold(
                onSuccess = {
                    _statusMessage.value = "Encrypted Private Vault initialized"
                    onSuccess()
                },
                onFailure = { _errorMessage.value = it.localizedMessage ?: "Setup failed" }
            )
        }
    }

    fun unlockWithPin(pin: String, onSuccess: () -> Unit) {
        viewModelScope.launch {
            _errorMessage.value = null
            vaultRepository.unlockWithPin(pin).fold(
                onSuccess = { onSuccess() },
                onFailure = { _errorMessage.value = it.localizedMessage ?: "Incorrect PIN" }
            )
        }
    }

    fun unlockWithRecovery(phrase: String, newPin: String?, onSuccess: () -> Unit) {
        viewModelScope.launch {
            _errorMessage.value = null
            vaultRepository.unlockWithRecoveryPhrase(phrase, newPin).fold(
                onSuccess = {
                    _statusMessage.value = "Vault unlocked via recovery phrase"
                    onSuccess()
                },
                onFailure = { _errorMessage.value = it.localizedMessage ?: "Recovery failed" }
            )
        }
    }

    fun markBiometricSuccess(onSuccess: () -> Unit) {
        viewModelScope.launch {
            _errorMessage.value = null
            runCatching {
                vaultRepository.markUnlockedFromBiometric()
            }.onSuccess {
                onSuccess()
            }.onFailure { err ->
                _errorMessage.value = err.localizedMessage ?: "Vault unlock failed"
            }
        }
    }

    fun setAuthError(message: String) {
        _errorMessage.value = message
    }

    fun lockVault() {
        releaseVaultMediaPlayer()
        vaultRepository.lockVault(manual = true)
    }

    fun setAutoLockMinutes(minutes: Int) {
        viewModelScope.launch {
            preferencesRepository.setVaultAutoLockMinutes(minutes)
        }
    }

    fun importFiles(uris: List<Uri>, deleteOriginals: Boolean) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _errorMessage.value = null
            vaultRepository.importFromSafUris(uris, deleteOriginals).fold(
                onSuccess = { count -> _statusMessage.value = "Encrypted $count file(s) into Vault" },
                onFailure = { _errorMessage.value = it.localizedMessage ?: "Import failed" }
            )
        }
    }

    fun cancelImport() {
        vaultRepository.cancelActiveImport()
    }

    fun renameItem(id: String, newName: String) {
        viewModelScope.launch {
            runCatching { vaultRepository.renameVaultItem(id, newName) }
                .onFailure { _errorMessage.value = it.localizedMessage ?: "Rename failed" }
        }
    }

    fun deleteItem(id: String) {
        viewModelScope.launch {
            runCatching { vaultRepository.deleteVaultItem(id) }
                .onSuccess { _statusMessage.value = "Removed and erased encrypted item" }
                .onFailure { _errorMessage.value = it.localizedMessage ?: "Delete failed" }
        }
    }

    private fun replaceDecryptedBitmap(next: Bitmap?) {
        val previous = _decryptedImageBitmap.value
        _decryptedImageBitmap.value = next
        if (previous != null && previous !== next && !previous.isRecycled) {
            previous.recycle()
        }
    }

    @androidx.annotation.OptIn(UnstableApi::class)
    fun openVaultMedia(itemId: String) {
        viewModelScope.launch {
            if (!sessionManager.isUnlockedNow()) {
                _errorMessage.value = "Vault is locked"
                return@launch
            }
            val item = vaultRepository.getVaultItem(itemId)
            if (item == null) {
                _errorMessage.value = "Vault item not found"
                return@launch
            }
            _activeVaultItem.value = item
            vaultRepository.markAccessed(item.id)

            if (item.mediaType == VaultMediaType.IMAGE) {
                releaseVaultMediaPlayer()
                vaultRepository.decryptPreviewBytes(item).fold(
                    onSuccess = { bytes ->
                        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                        bytes.fill(0)
                        replaceDecryptedBitmap(bmp)
                    },
                    onFailure = { _errorMessage.value = it.localizedMessage ?: "Failed to decrypt image" }
                )
            } else {
                replaceDecryptedBitmap(null)
                val itemMap = mapOf(item.id to item.encryptedFilePath)
                val dataSourceFactory = VaultMediaDataSource.Factory(
                    cryptoEngine = cryptoEngine,
                    sessionManager = sessionManager,
                    resolveEncryptedFilePath = { id -> itemMap[id] }
                )
                val player = vaultExoPlayer ?: ExoPlayer.Builder(appContext)
                    .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
                    .build()
                    .also {
                        vaultExoPlayer = it
                        _playerState.value = it
                    }
                player.setMediaItem(MediaItem.fromUri(VaultMediaDataSource.uriForItem(item.id)))
                player.prepare()
                player.playWhenReady = true
            }
        }
    }

    fun releaseVaultMediaPlayer() {
        vaultExoPlayer?.release()
        vaultExoPlayer = null
        _playerState.value = null
        replaceDecryptedBitmap(null)
    }

    fun clearError() {
        _errorMessage.value = null
    }

    fun consumeStatusMessage() {
        _statusMessage.value = null
    }

    override fun onCleared() {
        releaseVaultMediaPlayer()
        super.onCleared()
    }
}
