package com.playvo.player.ui.screens.dsp

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.playvo.player.domain.model.EqualizerPresetModel
import com.playvo.player.domain.model.PlaybackState
import com.playvo.player.domain.repository.EqualizerRepository
import com.playvo.player.player.PlayerController
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class EqualizerViewModel @Inject constructor(
    private val playerController: PlayerController,
    private val equalizerRepository: EqualizerRepository
) : ViewModel() {

    val playbackState: StateFlow<PlaybackState> = playerController.playbackState

    val savedPresets: StateFlow<List<EqualizerPresetModel>> = equalizerRepository.observePresets()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        viewModelScope.launch { equalizerRepository.ensureBuiltInPresets() }
        playerController.refreshAudioEffects()
    }

    fun refreshEffects() = playerController.refreshAudioEffects()

    fun setEqualizerEnabled(enabled: Boolean) = playerController.setEqualizerEnabled(enabled)

    fun setBandLevel(bandIndex: Int, levelMb: Int) =
        playerController.setEqualizerBandLevel(bandIndex, levelMb)

    fun selectBuiltInPreset(index: Int) = playerController.selectBuiltInEqualizerPreset(index)

    fun applySavedPreset(preset: EqualizerPresetModel) =
        playerController.applyCustomEqualizerPreset(preset)

    fun setBassBoost(strength: Int) = playerController.setBassBoostStrength(strength)

    fun setVirtualizer(strength: Int) = playerController.setVirtualizerStrength(strength)

    fun setLoudnessNormalization(enabled: Boolean, targetGainMb: Int) =
        playerController.setLoudnessNormalization(enabled, targetGainMb)

    fun saveCustomPreset(name: String) {
        val clean = name.trim()
        val fx = playbackState.value.audioEffects
        if (clean.isBlank()) return
        viewModelScope.launch {
            equalizerRepository.saveCustomPreset(
                name = clean,
                bandLevelsMb = fx.bands.map { it.currentLevelMb },
                bassBoostStrength = fx.bassBoostStrength,
                virtualizerStrength = fx.virtualizerStrength
            )
        }
    }

    fun deleteCustomPreset(presetId: Long) {
        viewModelScope.launch {
            equalizerRepository.deleteCustomPreset(presetId)
        }
    }

    fun resetDefaults() = playerController.resetAudioEffects()
}
