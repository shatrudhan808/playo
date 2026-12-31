@file:Suppress("DEPRECATION")

package com.playvo.player.player

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.Virtualizer
import androidx.media3.common.C
import com.playvo.player.domain.model.AudioEffectsState
import com.playvo.player.domain.model.EqualizerBandModel

/**
 * Manages real Android AudioEffect DSP instances (Equalizer, BassBoost, Virtualizer, LoudnessEnhancer)
 * bound strictly to the active ExoPlayer audioSessionId inside MediaXPlaybackService.
 */
class AudioEffectsController {

    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var virtualizer: Virtualizer? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null

    private var sessionId: Int = C.AUDIO_SESSION_ID_UNSET
    private var eqEnabled: Boolean = false
    private var activePresetName: String = "Flat"
    private var customBandLevels: MutableList<Int> = mutableListOf()
    private var bassStrength: Int = 0
    private var virtualizerStrength: Int = 0
    private var loudnessEnabled: Boolean = false
    private var loudnessGainMb: Int = 600

    fun attachToAudioSession(audioSessionId: Int) {
        if (audioSessionId == sessionId && equalizer != null) return
        release()
        sessionId = audioSessionId
        if (audioSessionId == C.AUDIO_SESSION_ID_UNSET || audioSessionId <= 0) {
            return
        }

        equalizer = runCatching { Equalizer(0, audioSessionId) }.getOrNull()
        bassBoost = runCatching { BassBoost(0, audioSessionId) }.getOrNull()
        virtualizer = runCatching { Virtualizer(0, audioSessionId) }.getOrNull()
        loudnessEnhancer = runCatching { LoudnessEnhancer(audioSessionId) }.getOrNull()

        applyAllSettings()
    }

    fun setEnabled(enabled: Boolean) {
        eqEnabled = enabled
        applyAllSettings()
    }

    fun setBandLevel(bandIndex: Int, levelMb: Int) {
        val eq = equalizer ?: return
        val numBands = runCatching { eq.numberOfBands.toInt() }.getOrDefault(0)
        if (bandIndex !in 0 until numBands) return
        val range = runCatching { eq.bandLevelRange }.getOrNull()
        val minMb = range?.getOrNull(0)?.toInt() ?: -1500
        val maxMb = range?.getOrNull(1)?.toInt() ?: 1500
        val clamped = levelMb.coerceIn(minMb, maxMb)

        ensureBandCacheSize(numBands)
        customBandLevels[bandIndex] = clamped
        activePresetName = "Custom"
        runCatching {
            eq.setBandLevel(bandIndex.toShort(), clamped.toShort())
            eq.enabled = eqEnabled
        }
    }

    fun applyBuiltInPreset(presetIndex: Int) {
        val eq = equalizer ?: return
        val presetCount = runCatching { eq.numberOfPresets.toInt() }.getOrDefault(0)
        if (presetIndex !in 0 until presetCount) return
        runCatching {
            eq.usePreset(presetIndex.toShort())
            activePresetName = eq.getPresetName(presetIndex.toShort()) ?: "Preset ${presetIndex + 1}"
            val numBands = eq.numberOfBands.toInt()
            customBandLevels = MutableList(numBands) { idx ->
                eq.getBandLevel(idx.toShort()).toInt()
            }
            eqEnabled = true
            eq.enabled = true
        }
    }

    fun applyCustomPreset(
        name: String,
        bandLevelsMb: List<Int>,
        bassBoostStrength: Int,
        virtualizerStrength: Int
    ) {
        activePresetName = name
        bassStrength = bassBoostStrength.coerceIn(0, 1000)
        this.virtualizerStrength = virtualizerStrength.coerceIn(0, 1000)
        val eq = equalizer
        if (eq != null) {
            val numBands = runCatching { eq.numberOfBands.toInt() }.getOrDefault(0)
            ensureBandCacheSize(numBands)
            for (i in 0 until numBands) {
                val target = bandLevelsMb.getOrElse(i) { customBandLevels.getOrElse(i) { 0 } }
                customBandLevels[i] = target
            }
        } else {
            customBandLevels = bandLevelsMb.toMutableList()
        }
        eqEnabled = true
        applyAllSettings()
    }

    fun setBassBoost(strength: Int) {
        bassStrength = strength.coerceIn(0, 1000)
        runCatching {
            bassBoost?.let { bb ->
                if (bb.strengthSupported) {
                    bb.setStrength(bassStrength.toShort())
                }
                bb.enabled = eqEnabled && bassStrength > 0
            }
        }
    }

    fun setVirtualizer(strength: Int) {
        virtualizerStrength = strength.coerceIn(0, 1000)
        runCatching {
            virtualizer?.let { vz ->
                if (vz.strengthSupported) {
                    vz.setStrength(virtualizerStrength.toShort())
                }
                vz.enabled = eqEnabled && virtualizerStrength > 0
            }
        }
    }

    fun setLoudnessNormalization(enabled: Boolean, targetGainMb: Int) {
        loudnessEnabled = enabled
        loudnessGainMb = targetGainMb.coerceIn(0, 1500)
        runCatching {
            loudnessEnhancer?.let { le ->
                le.setTargetGain(if (loudnessEnabled) loudnessGainMb else 0)
                le.enabled = loudnessEnabled
            }
        }
    }

    fun resetToDefaults() {
        eqEnabled = false
        activePresetName = "Flat"
        bassStrength = 0
        virtualizerStrength = 0
        customBandLevels = customBandLevels.map { 0 }.toMutableList()
        applyAllSettings()
    }

    fun getState(): AudioEffectsState {
        val eq = equalizer
        val bands = if (eq != null) {
            val numBands = runCatching { eq.numberOfBands.toInt() }.getOrDefault(0)
            val range = runCatching { eq.bandLevelRange }.getOrNull()
            val minMb = range?.getOrNull(0)?.toInt() ?: -1500
            val maxMb = range?.getOrNull(1)?.toInt() ?: 1500
            (0 until numBands).map { idx ->
                val freqMilliHz = runCatching { eq.getCenterFreq(idx.toShort()) }.getOrDefault(0)
                val level = runCatching { eq.getBandLevel(idx.toShort()).toInt() }
                    .getOrDefault(customBandLevels.getOrElse(idx) { 0 })
                EqualizerBandModel(
                    index = idx,
                    centerFreqHz = freqMilliHz / 1000,
                    minLevelMb = minMb,
                    maxLevelMb = maxMb,
                    currentLevelMb = level
                )
            }
        } else {
            emptyList()
        }

        val presetNames = if (eq != null) {
            val count = runCatching { eq.numberOfPresets.toInt() }.getOrDefault(0)
            (0 until count).mapNotNull { idx ->
                runCatching { eq.getPresetName(idx.toShort()) }.getOrNull()
            }
        } else {
            emptyList()
        }

        val bassSupported = runCatching { bassBoost?.strengthSupported == true }.getOrDefault(false)
        val virtSupported = runCatching { virtualizer?.strengthSupported == true }.getOrDefault(false)
        val loudSupported = loudnessEnhancer != null

        val status = when {
            sessionId == C.AUDIO_SESSION_ID_UNSET || sessionId <= 0 ->
                "Start audio or video playback to attach device DSP"
            eq == null ->
                "Hardware Equalizer is unavailable on this audio output"
            else ->
                "Active on audio session #$sessionId (${bands.size} bands)"
        }

        return AudioEffectsState(
            isSupported = eq != null,
            enabled = eqEnabled && eq != null,
            bands = bands,
            builtInPresets = presetNames,
            activePresetName = activePresetName,
            bassBoostSupported = bassSupported,
            bassBoostStrength = bassStrength,
            virtualizerSupported = virtSupported,
            virtualizerStrength = virtualizerStrength,
            loudnessSupported = loudSupported,
            loudnessEnabled = loudnessEnabled && loudSupported,
            loudnessTargetGainMb = loudnessGainMb,
            statusDetail = status
        )
    }

    fun release() {
        runCatching { equalizer?.release() }
        runCatching { bassBoost?.release() }
        runCatching { virtualizer?.release() }
        runCatching { loudnessEnhancer?.release() }
        equalizer = null
        bassBoost = null
        virtualizer = null
        loudnessEnhancer = null
        sessionId = C.AUDIO_SESSION_ID_UNSET
    }

    private fun applyAllSettings() {
        runCatching {
            equalizer?.let { eq ->
                val numBands = eq.numberOfBands.toInt()
                val range = eq.bandLevelRange
                val minMb = range[0].toInt()
                val maxMb = range[1].toInt()
                if (customBandLevels.size == numBands) {
                    for (i in 0 until numBands) {
                        eq.setBandLevel(i.toShort(), customBandLevels[i].coerceIn(minMb, maxMb).toShort())
                    }
                }
                eq.enabled = eqEnabled
            }
        }
        runCatching {
            bassBoost?.let { bb ->
                if (bb.strengthSupported) {
                    bb.setStrength(bassStrength.toShort())
                }
                bb.enabled = eqEnabled && bassStrength > 0
            }
        }
        runCatching {
            virtualizer?.let { vz ->
                if (vz.strengthSupported) {
                    vz.setStrength(virtualizerStrength.toShort())
                }
                vz.enabled = eqEnabled && virtualizerStrength > 0
            }
        }
        runCatching {
            loudnessEnhancer?.let { le ->
                le.setTargetGain(if (loudnessEnabled) loudnessGainMb else 0)
                le.enabled = loudnessEnabled
            }
        }
    }

    private fun ensureBandCacheSize(numBands: Int) {
        if (customBandLevels.size != numBands) {
            customBandLevels = MutableList(numBands) { idx ->
                customBandLevels.getOrElse(idx) { 0 }
            }
        }
    }
}
