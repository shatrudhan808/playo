package com.playvo.player.ui.screens.personalization

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.playvo.player.domain.model.PersonalizationProfileModel
import com.playvo.player.domain.model.RecommendationItemModel
import com.playvo.player.domain.model.ThemePersonalizationConfig
import com.playvo.player.domain.model.UserPreferences
import com.playvo.player.domain.model.VideoAspectRatio
import com.playvo.player.domain.repository.PersonalizationRepository
import com.playvo.player.domain.repository.PreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject

@HiltViewModel
class PersonalizationViewModel @Inject constructor(
    private val personalizationRepository: PersonalizationRepository,
    private val preferencesRepository: PreferencesRepository
) : ViewModel() {

    private val themeMutex = Mutex()

    val preferences: StateFlow<UserPreferences> = preferencesRepository.preferences
        .stateIn(viewModelScope, SharingStarted.Eagerly, UserPreferences())

    val profiles: StateFlow<List<PersonalizationProfileModel>> = personalizationRepository.observeProfiles()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val recommendations: StateFlow<List<RecommendationItemModel>> = personalizationRepository.observeRecommendations()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        viewModelScope.launch {
            personalizationRepository.ensureBuiltInProfilesSeeded()
        }
    }

    fun activateProfile(profileId: Long) {
        viewModelScope.launch { personalizationRepository.activateProfile(profileId) }
    }

    fun saveCustomProfileFromCurrent(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        val prefs = preferences.value
        viewModelScope.launch {
            val id = personalizationRepository.saveCustomProfile(
                PersonalizationProfileModel(
                    name = trimmed,
                    accentPreset = prefs.themeAccentPreset,
                    customAccentArgb = prefs.customAccentArgb,
                    useDynamicColor = prefs.useDynamicColor,
                    densityMode = prefs.uiDensityMode,
                    fontScaleMultiplier = prefs.fontScaleMultiplier,
                    reducedMotion = prefs.reducedMotion,
                    defaultVideoSpeed = prefs.defaultPlaybackSpeed,
                    defaultAspectRatio = prefs.defaultAspectRatio,
                    autoNextEnabled = prefs.autoNextEnabled,
                    seekIntervalSec = prefs.seekIntervalSec,
                    subtitleLanguage = prefs.preferredSubtitleLanguage,
                    preferredAudioLanguage = prefs.preferredAudioLanguage,
                    isBuiltIn = false
                )
            )
            preferencesRepository.setActivePersonalizationProfileId(id)
        }
    }

    fun deleteCustomProfile(profileId: Long) {
        viewModelScope.launch { personalizationRepository.deleteCustomProfile(profileId) }
    }

    fun updateThemeConfig(config: ThemePersonalizationConfig) {
        viewModelScope.launch {
            themeMutex.withLock {
                preferencesRepository.applyThemePersonalization(config)
            }
        }
    }

    fun transformThemeConfig(transform: (ThemePersonalizationConfig) -> ThemePersonalizationConfig) {
        viewModelScope.launch {
            themeMutex.withLock {
                val latest = preferencesRepository.preferences.first().themeConfig
                preferencesRepository.applyThemePersonalization(transform(latest))
            }
        }
    }

    fun setActivityRecommendationsEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setActivityRecommendationsEnabled(enabled) }
    }

    fun setDefaultPlaybackSpeed(speed: Float) {
        viewModelScope.launch { preferencesRepository.setDefaultPlaybackSpeed(speed) }
    }

    fun setDefaultAspectRatio(ratio: VideoAspectRatio) {
        viewModelScope.launch { preferencesRepository.setDefaultAspectRatio(ratio) }
    }

    fun setSeekIntervalSec(seconds: Int) {
        viewModelScope.launch { preferencesRepository.setSeekIntervalSec(seconds) }
    }

    fun setAutoNextEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setAutoNextEnabled(enabled) }
    }

    fun setBackgroundVideoPlayback(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setBackgroundVideoPlayback(enabled) }
    }

    fun setPreferredAudioLanguage(lang: String) {
        viewModelScope.launch { preferencesRepository.setPreferredAudioLanguage(lang) }
    }

    fun setPreferredSubtitleLanguage(lang: String) {
        viewModelScope.launch { preferencesRepository.setPreferredSubtitleLanguage(lang) }
    }
}
