package com.playvo.player.player

import android.net.Uri
import androidx.media3.common.Player
import com.playvo.player.domain.model.EqualizerPresetModel
import com.playvo.player.domain.model.MediaItemModel
import com.playvo.player.domain.model.PlaybackProfileModel
import com.playvo.player.domain.model.PlaybackState
import com.playvo.player.domain.model.SubtitleStyleConfig
import com.playvo.player.domain.model.VideoAspectRatio
import kotlinx.coroutines.flow.StateFlow

interface PlayerController {
    val playbackState: StateFlow<PlaybackState>
    val player: StateFlow<Player?>

    fun playMedia(item: MediaItemModel, queue: List<MediaItemModel> = listOf(item))
    fun playNext(item: MediaItemModel)
    fun addToQueue(item: MediaItemModel)
    fun removeFromQueue(index: Int)
    fun moveQueueItem(fromIndex: Int, toIndex: Int)
    fun playQueueItemAt(index: Int)
    fun clearQueue()

    fun togglePlayPause()
    fun pause()
    fun play()
    fun seekTo(positionMs: Long)
    fun seekRelative(deltaMs: Long)
    fun seekByInterval(forward: Boolean)
    fun skipNext()
    fun skipPrevious()
    fun toggleShuffle()
    fun cycleRepeatMode()
    fun setPlaybackSpeed(speed: Float)
    fun setTemporarySpeedBoost(active: Boolean, boostSpeed: Float = 2.0f)

    fun setAspectRatio(aspectRatio: VideoAspectRatio)
    fun selectAudioTrack(groupIndex: Int, trackIndex: Int)
    fun selectSubtitleTrack(groupIndex: Int?, trackIndex: Int?)
    fun attachExternalSubtitle(uri: Uri, displayName: String)
    fun clearExternalSubtitle()
    fun updateSubtitleStyle(style: SubtitleStyleConfig)

    fun setAbRepeatPointA()
    fun setAbRepeatPointB()
    fun clearAbRepeat()
    fun stepFrame(forward: Boolean)
    fun refreshDecoderInfo()

    // Phase 3 Audio DSP, Sleep Timer, PiP & Profiles
    fun refreshAudioEffects()
    fun setEqualizerEnabled(enabled: Boolean)
    fun setEqualizerBandLevel(bandIndex: Int, levelMb: Int)
    fun selectBuiltInEqualizerPreset(presetIndex: Int)
    fun applyCustomEqualizerPreset(preset: EqualizerPresetModel)
    fun setBassBoostStrength(strength: Int)
    fun setVirtualizerStrength(strength: Int)
    fun setLoudnessNormalization(enabled: Boolean, targetGainMb: Int)
    fun setTransientVolumeBoost(gainMb: Int) {}
    fun resetAudioEffects()

    fun setSleepTimer(durationMs: Long, modeLabel: String)
    fun cancelSleepTimer()
    fun setPipActive(active: Boolean)
    fun applyPlaybackProfile(profile: PlaybackProfileModel)
    fun jumpToBookmark(timestampMs: Long)

    fun onAppBackgrounded()
    fun onAppBackgrounded(allowVideoPause: Boolean) {
        onAppBackgrounded()
    }
    fun onAppForegrounded() {}
    fun restoreLastSessionIfIdle()
    fun retryCurrentMedia()
    fun stopPlayback()
    fun clearError()
}
