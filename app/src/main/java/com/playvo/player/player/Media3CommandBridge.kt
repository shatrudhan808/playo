package com.playvo.player.player

import android.os.Bundle
import androidx.concurrent.futures.await
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.playvo.player.domain.model.AudioEffectsState
import com.playvo.player.domain.model.DecoderInfo
import com.playvo.player.domain.model.EqualizerPresetModel
import com.playvo.player.domain.model.SleepTimerState

internal object Media3CommandBridge {

    suspend fun fetchDecoderInfo(controller: MediaController): DecoderInfo? {
        val res = send(controller, MediaSessionCommands.COMMAND_GET_DECODER_INFO, Bundle.EMPTY) ?: return null
        return if (res.resultCode == SessionResult.RESULT_SUCCESS) {
            MediaSessionCommands.decoderInfoFromBundle(res.extras)
        } else null
    }

    suspend fun stepFrame(controller: MediaController, forward: Boolean) {
        val args = Bundle().apply { putBoolean(MediaSessionCommands.ARG_FORWARD, forward) }
        send(controller, MediaSessionCommands.COMMAND_FRAME_STEP, args)
    }

    suspend fun fetchAudioEffects(controller: MediaController): AudioEffectsState? =
        sendForEffects(controller, MediaSessionCommands.COMMAND_GET_AUDIO_EFFECTS, Bundle.EMPTY)

    suspend fun setEqEnabled(controller: MediaController, enabled: Boolean): AudioEffectsState? =
        sendForEffects(
            controller,
            MediaSessionCommands.COMMAND_SET_EQ_ENABLED,
            Bundle().apply { putBoolean(MediaSessionCommands.ARG_ENABLED, enabled) }
        )

    suspend fun setEqBand(controller: MediaController, bandIndex: Int, levelMb: Int): AudioEffectsState? =
        sendForEffects(
            controller,
            MediaSessionCommands.COMMAND_SET_EQ_BAND,
            Bundle().apply {
                putInt(MediaSessionCommands.ARG_BAND_INDEX, bandIndex)
                putInt(MediaSessionCommands.ARG_LEVEL_MB, levelMb)
            }
        )

    suspend fun applyBuiltInPreset(controller: MediaController, presetIndex: Int): AudioEffectsState? =
        sendForEffects(
            controller,
            MediaSessionCommands.COMMAND_APPLY_BUILTIN_PRESET,
            Bundle().apply { putInt(MediaSessionCommands.ARG_PRESET_INDEX, presetIndex) }
        )

    suspend fun applyCustomPreset(controller: MediaController, preset: EqualizerPresetModel): AudioEffectsState? =
        sendForEffects(
            controller,
            MediaSessionCommands.COMMAND_APPLY_CUSTOM_PRESET,
            Bundle().apply {
                putString(MediaSessionCommands.ARG_PRESET_NAME, preset.name)
                putIntArray(MediaSessionCommands.ARG_BAND_LEVELS, preset.bandLevelsMb.toIntArray())
                putInt(MediaSessionCommands.ARG_BASS_STRENGTH, preset.bassBoostStrength)
                putInt(MediaSessionCommands.ARG_VIRTUALIZER_STRENGTH, preset.virtualizerStrength)
            }
        )

    suspend fun setBassBoost(controller: MediaController, strength: Int): AudioEffectsState? =
        sendForEffects(
            controller,
            MediaSessionCommands.COMMAND_SET_BASS_BOOST,
            Bundle().apply { putInt(MediaSessionCommands.ARG_STRENGTH, strength) }
        )

    suspend fun setVirtualizer(controller: MediaController, strength: Int): AudioEffectsState? =
        sendForEffects(
            controller,
            MediaSessionCommands.COMMAND_SET_VIRTUALIZER,
            Bundle().apply { putInt(MediaSessionCommands.ARG_STRENGTH, strength) }
        )

    suspend fun setLoudnessNorm(
        controller: MediaController,
        enabled: Boolean,
        targetGainMb: Int
    ): AudioEffectsState? = sendForEffects(
        controller,
        MediaSessionCommands.COMMAND_SET_LOUDNESS_NORM,
        Bundle().apply {
            putBoolean(MediaSessionCommands.ARG_ENABLED, enabled)
            putInt(MediaSessionCommands.ARG_GAIN_MB, targetGainMb)
        }
    )

    suspend fun resetAudioEffects(controller: MediaController): AudioEffectsState? =
        sendForEffects(controller, MediaSessionCommands.COMMAND_RESET_AUDIO_EFFECTS, Bundle.EMPTY)

    suspend fun setSleepTimer(
        controller: MediaController,
        durationMs: Long,
        modeLabel: String
    ): SleepTimerState? {
        val args = Bundle().apply {
            putLong(MediaSessionCommands.ARG_DURATION_MS, durationMs)
            putString(MediaSessionCommands.ARG_MODE_LABEL, modeLabel)
        }
        val res = send(controller, MediaSessionCommands.COMMAND_SET_SLEEP_TIMER, args) ?: return null
        return if (res.resultCode == SessionResult.RESULT_SUCCESS) {
            MediaSessionCommands.sleepTimerFromBundle(res.extras)
        } else null
    }

    suspend fun getSleepTimer(controller: MediaController): SleepTimerState? {
        val res = send(controller, MediaSessionCommands.COMMAND_GET_SLEEP_TIMER, Bundle.EMPTY) ?: return null
        return if (res.resultCode == SessionResult.RESULT_SUCCESS) {
            MediaSessionCommands.sleepTimerFromBundle(res.extras)
        } else null
    }

    private suspend fun sendForEffects(
        controller: MediaController,
        command: SessionCommand,
        args: Bundle
    ): AudioEffectsState? {
        val res = send(controller, command, args) ?: return null
        return if (res.resultCode == SessionResult.RESULT_SUCCESS) {
            MediaSessionCommands.audioEffectsFromBundle(res.extras)
        } else null
    }

    private suspend fun send(
        controller: MediaController,
        command: SessionCommand,
        args: Bundle
    ): SessionResult? = runCatching {
        controller.sendCustomCommand(command, args).await()
    }.getOrNull()
}
