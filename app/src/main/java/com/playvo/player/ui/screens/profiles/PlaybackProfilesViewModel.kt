package com.playvo.player.ui.screens.profiles

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.playvo.player.domain.model.PlaybackProfileModel
import com.playvo.player.domain.model.UserPreferences
import com.playvo.player.domain.repository.PlaybackProfileRepository
import com.playvo.player.domain.repository.PreferencesRepository
import com.playvo.player.player.PlayerController
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class PlaybackProfilesViewModel @Inject constructor(
    private val profileRepository: PlaybackProfileRepository,
    private val preferencesRepository: PreferencesRepository,
    private val playerController: PlayerController
) : ViewModel() {

    val profiles: StateFlow<List<PlaybackProfileModel>> = profileRepository.observeProfiles()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val preferences: StateFlow<UserPreferences> = preferencesRepository.preferences
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UserPreferences())

    init {
        viewModelScope.launch { profileRepository.ensureBuiltInProfiles() }
    }

    fun applyProfile(profile: PlaybackProfileModel) {
        playerController.applyPlaybackProfile(profile)
    }

    fun saveProfile(profile: PlaybackProfileModel) {
        viewModelScope.launch { profileRepository.saveProfile(profile) }
    }

    fun deleteCustomProfile(profileId: Long) {
        viewModelScope.launch {
            if (preferences.value.activeProfileId == profileId) {
                preferencesRepository.setActiveProfileId(null)
            }
            profileRepository.deleteCustomProfile(profileId)
        }
    }
}
