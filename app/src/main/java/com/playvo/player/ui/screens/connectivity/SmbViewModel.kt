package com.playvo.player.ui.screens.connectivity

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.playvo.player.domain.model.NetworkLocationModel
import com.playvo.player.domain.model.NetworkServerModel
import com.playvo.player.domain.model.SmbAuthType
import com.playvo.player.domain.model.SmbEntryModel
import com.playvo.player.domain.repository.SmbRepository
import com.playvo.player.player.PlayerController
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SmbViewModel @Inject constructor(
    private val smbRepository: SmbRepository,
    private val playerController: PlayerController
) : ViewModel() {

    val servers: StateFlow<List<NetworkServerModel>> = smbRepository.observeServers()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    val allLocations: StateFlow<List<NetworkLocationModel>> = smbRepository.observeLocations(null)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    private val _selectedServer = MutableStateFlow<NetworkServerModel?>(null)
    val selectedServer: StateFlow<NetworkServerModel?> = _selectedServer.asStateFlow()

    private val _shares = MutableStateFlow<List<String>>(emptyList())
    val shares: StateFlow<List<String>> = _shares.asStateFlow()

    private val _entries = MutableStateFlow<List<SmbEntryModel>>(emptyList())
    val entries: StateFlow<List<SmbEntryModel>> = _entries.asStateFlow()

    private val _currentShare = MutableStateFlow("")
    val currentShare: StateFlow<String> = _currentShare.asStateFlow()

    private val _currentPath = MutableStateFlow("")
    val currentPath: StateFlow<String> = _currentPath.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _testResultMessage = MutableStateFlow<String?>(null)
    val testResultMessage: StateFlow<String?> = _testResultMessage.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    fun loadServer(serverId: String?) {
        if (serverId.isNullOrBlank()) {
            _selectedServer.value = null
            return
        }
        viewModelScope.launch {
            _selectedServer.value = smbRepository.getServer(serverId)
        }
    }

    fun testConnection(
        host: String,
        port: Int,
        shareName: String,
        domain: String,
        username: String,
        password: String,
        authType: SmbAuthType
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            _errorMessage.value = null
            _testResultMessage.value = null
            val res = smbRepository.testConnection(host, port, shareName, domain, username, password, authType)
            _isBusy.value = false
            res.onSuccess { list ->
                _testResultMessage.value = "Connected via SMB2/SMB3 (${list.size} entry/share verified)."
            }.onFailure { err ->
                _errorMessage.value = err.localizedMessage ?: "SMB connection failed"
            }
        }
    }

    fun saveServer(
        id: String?,
        name: String,
        host: String,
        port: Int,
        shareName: String,
        domain: String,
        username: String,
        password: String?,
        authType: SmbAuthType,
        onSaved: (String) -> Unit
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            _errorMessage.value = null
            val res = smbRepository.saveServer(id, name, host, port, shareName, domain, username, password, authType)
            _isBusy.value = false
            res.onSuccess { saved ->
                _selectedServer.value = saved
                onSaved(saved.id)
            }.onFailure { err ->
                _errorMessage.value = err.localizedMessage ?: "Failed to save NAS server"
            }
        }
    }

    fun deleteServer(serverId: String, onDeleted: () -> Unit) {
        viewModelScope.launch {
            smbRepository.deleteServer(serverId)
            onDeleted()
        }
    }

    fun loadShares(serverId: String) {
        viewModelScope.launch {
            _isBusy.value = true
            _errorMessage.value = null
            _selectedServer.value = smbRepository.getServer(serverId)
            val res = smbRepository.listShares(serverId)
            _isBusy.value = false
            res.onSuccess { _shares.value = it }
                .onFailure { _errorMessage.value = it.localizedMessage ?: "Unable to query shares" }
        }
    }

    fun openDirectory(serverId: String, shareName: String, remotePath: String) {
        viewModelScope.launch {
            _isBusy.value = true
            _errorMessage.value = null
            _selectedServer.value = smbRepository.getServer(serverId)
            val resolvedShare = shareName.ifBlank { _selectedServer.value?.shareName.orEmpty() }
            if (resolvedShare.isBlank()) {
                _isBusy.value = false
                _errorMessage.value = "Specify or select a share name to browse."
                return@launch
            }
            _currentShare.value = resolvedShare
            _currentPath.value = remotePath
            val res = smbRepository.listDirectory(serverId, resolvedShare, remotePath)
            _isBusy.value = false
            res.onSuccess { list ->
                _entries.value = list
                val label = remotePath.substringAfterLast('/', resolvedShare).ifBlank { resolvedShare }
                smbRepository.recordVisitedLocation(serverId, resolvedShare, remotePath, label)
            }.onFailure { err ->
                _errorMessage.value = err.localizedMessage ?: "Unable to read SMB directory"
            }
        }
    }

    fun toggleFavoriteLocation(serverId: String, shareName: String, remotePath: String) {
        viewModelScope.launch {
            val label = remotePath.substringAfterLast('/', shareName).ifBlank { shareName }
            smbRepository.toggleFavoriteLocation(serverId, shareName, remotePath, label)
            _testResultMessage.value = "Updated favorite NAS folder"
        }
    }

    fun playEntry(serverId: String, shareName: String, entry: SmbEntryModel, onStarted: (Boolean) -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = smbRepository.buildPlaybackMediaItem(serverId, shareName, entry)
            _isBusy.value = false
            res.onSuccess { mediaItem ->
                playerController.playMedia(mediaItem, listOf(mediaItem))
                onStarted(mediaItem.type == com.playvo.player.domain.model.MediaType.VIDEO)
            }.onFailure { err ->
                _errorMessage.value = err.localizedMessage ?: "Unable to stream SMB file"
            }
        }
    }

    fun consumeMessages() {
        _errorMessage.value = null
        _testResultMessage.value = null
    }
}
