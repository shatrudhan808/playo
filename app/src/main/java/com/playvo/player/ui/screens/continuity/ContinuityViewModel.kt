package com.playvo.player.ui.screens.continuity

import android.app.Activity
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.playvo.player.domain.model.ConflictPolicy
import com.playvo.player.domain.model.ContinuityPrefsModel
import com.playvo.player.domain.repository.ContinuityRepository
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
class ContinuityViewModel @Inject constructor(
    private val continuityRepository: ContinuityRepository,
    private val playerController: PlayerController
) : ViewModel() {

    val accountState = continuityRepository.accountState

    val devices = continuityRepository.observeDevices()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    val playbackSyncRecords = continuityRepository.observePlaybackSyncRecords()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    val openConflicts = continuityRepository.observeOpenConflicts()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    val pendingOperations = continuityRepository.observePendingOperations()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    val continuityPrefs: StateFlow<ContinuityPrefsModel> = continuityRepository.observeContinuityPrefs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), ContinuityPrefsModel())

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _feedback = MutableStateFlow<String?>(null)
    val feedback: StateFlow<String?> = _feedback.asStateFlow()

    fun tryAutoSignIn() {
        viewModelScope.launch {
            continuityRepository.tryAutoSignIn()
        }
    }

    fun signInWithGoogle(activity: Activity) {
        viewModelScope.launch {
            continuityRepository.signInWithGoogle(activity).onFailure { err ->
                _feedback.value = err.localizedMessage ?: "Sign-in did not complete"
            }
        }
    }

    fun signOut() {
        viewModelScope.launch {
            continuityRepository.signOut()
            _feedback.value = "Signed out from Continuity"
        }
    }

    fun deleteAccountData() {
        viewModelScope.launch {
            _isSyncing.value = true
            val res = continuityRepository.deleteAccountData()
            _isSyncing.value = false
            res.onSuccess {
                _feedback.value = "Cloud continuity data deleted"
            }.onFailure { err ->
                _feedback.value = err.localizedMessage ?: "Unable to delete cloud data"
            }
        }
    }

    fun syncNow() {
        viewModelScope.launch {
            _isSyncing.value = true
            val res = continuityRepository.syncNow()
            _isSyncing.value = false
            res.onSuccess { count ->
                _feedback.value = "Continuity sync complete ($count items reconciled)"
            }.onFailure { err ->
                _feedback.value = err.localizedMessage ?: "Sync deferred to offline queue"
            }
        }
    }

    fun renameDevice(deviceId: String, newName: String) {
        viewModelScope.launch {
            continuityRepository.renameDevice(deviceId, newName)
                .onSuccess { _feedback.value = "Device renamed" }
                .onFailure { _feedback.value = it.localizedMessage }
        }
    }

    fun revokeDevice(deviceId: String) {
        viewModelScope.launch {
            continuityRepository.revokeDevice(deviceId)
                .onSuccess { _feedback.value = "Device access revoked" }
                .onFailure { _feedback.value = it.localizedMessage }
        }
    }

    fun updateSyncPrefs(
        syncPositions: Boolean? = null,
        syncPlaylists: Boolean? = null,
        syncBookmarks: Boolean? = null,
        syncNotes: Boolean? = null,
        syncPreferences: Boolean? = null,
        conflictPolicy: ConflictPolicy? = null,
        wifiOnly: Boolean? = null
    ) {
        viewModelScope.launch {
            continuityRepository.updateContinuityPrefs(
                syncPositions = syncPositions,
                syncPlaylists = syncPlaylists,
                syncBookmarks = syncBookmarks,
                syncNotes = syncNotes,
                syncPreferences = syncPreferences,
                conflictPolicy = conflictPolicy,
                wifiOnly = wifiOnly
            ).onFailure { _feedback.value = it.localizedMessage }
        }
    }

    fun resolveConflict(conflictId: String, useLocal: Boolean) {
        viewModelScope.launch {
            continuityRepository.resolveConflict(conflictId, useLocal)
                .onSuccess {
                    _feedback.value = if (useLocal) "Kept this device's progress" else "Applied cloud progress"
                }
                .onFailure { _feedback.value = it.localizedMessage }
        }
    }

    fun resumeFromSyncedRecord(fingerprint: String, onPlayVideo: () -> Unit, onPlayAudio: () -> Unit) {
        viewModelScope.launch {
            val res = continuityRepository.resumeFromSyncedRecord(fingerprint)
            res.onSuccess { item ->
                playerController.playMedia(item, listOf(item))
                playerController.seekTo(item.lastPositionMs)
                if (item.type == com.playvo.player.domain.model.MediaType.VIDEO) onPlayVideo() else onPlayAudio()
            }.onFailure { err ->
                _feedback.value = err.localizedMessage ?: "File not available locally"
            }
        }
    }

    fun consumeFeedback() {
        _feedback.value = null
    }
}
