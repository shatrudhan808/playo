package com.playvo.player.player

import android.net.Uri
import android.os.Bundle
import androidx.core.net.toUri
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.session.SessionCommand
import com.playvo.player.domain.model.AudioEffectsState
import com.playvo.player.domain.model.DecoderInfo
import com.playvo.player.domain.model.EqualizerBandModel
import com.playvo.player.domain.model.MediaItemModel
import com.playvo.player.domain.model.SleepTimerState

object MediaSessionCommands {
    const val ACTION_GET_DECODER_INFO = "com.playvo.player.GET_DECODER_INFO"
    const val ACTION_FRAME_STEP = "com.playvo.player.FRAME_STEP"
    const val ARG_FORWARD = "arg_forward"

    // Phase 3 Audio DSP & Sleep Timer commands
    const val ACTION_GET_AUDIO_EFFECTS = "com.playvo.player.GET_AUDIO_EFFECTS"
    const val ACTION_SET_EQ_ENABLED = "com.playvo.player.SET_EQ_ENABLED"
    const val ACTION_SET_EQ_BAND = "com.playvo.player.SET_EQ_BAND"
    const val ACTION_APPLY_BUILTIN_PRESET = "com.playvo.player.APPLY_BUILTIN_PRESET"
    const val ACTION_APPLY_CUSTOM_PRESET = "com.playvo.player.APPLY_CUSTOM_PRESET"
    const val ACTION_SET_BASS_BOOST = "com.playvo.player.SET_BASS_BOOST"
    const val ACTION_SET_VIRTUALIZER = "com.playvo.player.SET_VIRTUALIZER"
    const val ACTION_SET_LOUDNESS_NORM = "com.playvo.player.SET_LOUDNESS_NORM"
    const val ACTION_RESET_AUDIO_EFFECTS = "com.playvo.player.RESET_AUDIO_EFFECTS"
    const val ACTION_SET_SLEEP_TIMER = "com.playvo.player.SET_SLEEP_TIMER"
    const val ACTION_GET_SLEEP_TIMER = "com.playvo.player.GET_SLEEP_TIMER"
    const val ACTION_SESSION_DISMISSED = "com.playvo.player.SESSION_DISMISSED"

    const val ARG_ENABLED = "arg_enabled"
    const val ARG_BAND_INDEX = "arg_band_index"
    const val ARG_LEVEL_MB = "arg_level_mb"
    const val ARG_PRESET_INDEX = "arg_preset_index"
    const val ARG_PRESET_NAME = "arg_preset_name"
    const val ARG_BAND_LEVELS = "arg_band_levels"
    const val ARG_STRENGTH = "arg_strength"
    const val ARG_BASS_STRENGTH = "arg_bass_strength"
    const val ARG_VIRTUALIZER_STRENGTH = "arg_virtualizer_strength"
    const val ARG_GAIN_MB = "arg_gain_mb"
    const val ARG_DURATION_MS = "arg_duration_ms"
    const val ARG_MODE_LABEL = "arg_mode_label"

    val COMMAND_GET_DECODER_INFO = SessionCommand(ACTION_GET_DECODER_INFO, Bundle.EMPTY)
    val COMMAND_FRAME_STEP = SessionCommand(ACTION_FRAME_STEP, Bundle.EMPTY)
    val COMMAND_GET_AUDIO_EFFECTS = SessionCommand(ACTION_GET_AUDIO_EFFECTS, Bundle.EMPTY)
    val COMMAND_SET_EQ_ENABLED = SessionCommand(ACTION_SET_EQ_ENABLED, Bundle.EMPTY)
    val COMMAND_SET_EQ_BAND = SessionCommand(ACTION_SET_EQ_BAND, Bundle.EMPTY)
    val COMMAND_APPLY_BUILTIN_PRESET = SessionCommand(ACTION_APPLY_BUILTIN_PRESET, Bundle.EMPTY)
    val COMMAND_APPLY_CUSTOM_PRESET = SessionCommand(ACTION_APPLY_CUSTOM_PRESET, Bundle.EMPTY)
    val COMMAND_SET_BASS_BOOST = SessionCommand(ACTION_SET_BASS_BOOST, Bundle.EMPTY)
    val COMMAND_SET_VIRTUALIZER = SessionCommand(ACTION_SET_VIRTUALIZER, Bundle.EMPTY)
    val COMMAND_SET_LOUDNESS_NORM = SessionCommand(ACTION_SET_LOUDNESS_NORM, Bundle.EMPTY)
    val COMMAND_RESET_AUDIO_EFFECTS = SessionCommand(ACTION_RESET_AUDIO_EFFECTS, Bundle.EMPTY)
    val COMMAND_SET_SLEEP_TIMER = SessionCommand(ACTION_SET_SLEEP_TIMER, Bundle.EMPTY)
    val COMMAND_GET_SLEEP_TIMER = SessionCommand(ACTION_GET_SLEEP_TIMER, Bundle.EMPTY)
    val COMMAND_SESSION_DISMISSED = SessionCommand(ACTION_SESSION_DISMISSED, Bundle.EMPTY)

    private const val KEY_VIDEO_CODEC = "video_codec"
    private const val KEY_VIDEO_MIME = "video_mime"
    private const val KEY_VIDEO_RES = "video_res"
    private const val KEY_VIDEO_FPS = "video_fps"
    private const val KEY_VIDEO_BITRATE = "video_bitrate"
    private const val KEY_AUDIO_CODEC = "audio_codec"
    private const val KEY_AUDIO_MIME = "audio_mime"
    private const val KEY_AUDIO_CHANNELS = "audio_channels"
    private const val KEY_AUDIO_SAMPLE_RATE = "audio_sample_rate"
    private const val KEY_AUDIO_BITRATE = "audio_bitrate"
    private const val KEY_DROPPED_FRAMES = "dropped_frames"
    private const val KEY_RENDERED_FRAMES = "rendered_frames"

    private const val KEY_EQ_SUPPORTED = "eq_supported"
    private const val KEY_EQ_ENABLED = "eq_enabled"
    private const val KEY_EQ_ACTIVE_PRESET = "eq_active_preset"
    private const val KEY_EQ_PRESETS = "eq_presets"
    private const val KEY_EQ_BAND_FREQS = "eq_band_freqs"
    private const val KEY_EQ_BAND_MINS = "eq_band_mins"
    private const val KEY_EQ_BAND_MAXS = "eq_band_maxs"
    private const val KEY_EQ_BAND_LEVELS = "eq_band_levels"
    private const val KEY_BASS_SUPPORTED = "bass_supported"
    private const val KEY_BASS_STRENGTH = "bass_strength"
    private const val KEY_VIRT_SUPPORTED = "virt_supported"
    private const val KEY_VIRT_STRENGTH = "virt_strength"
    private const val KEY_LOUD_SUPPORTED = "loud_supported"
    private const val KEY_LOUD_ENABLED = "loud_enabled"
    private const val KEY_LOUD_GAIN = "loud_gain"
    private const val KEY_DSP_STATUS = "dsp_status"

    private const val KEY_SLEEP_ACTIVE = "sleep_active"
    private const val KEY_SLEEP_REMAINING = "sleep_remaining"
    private const val KEY_SLEEP_LABEL = "sleep_label"

    fun DecoderInfo.toBundle(): Bundle = Bundle().apply {
        putString(KEY_VIDEO_CODEC, videoCodec)
        putString(KEY_VIDEO_MIME, videoMimeType)
        putString(KEY_VIDEO_RES, resolution)
        putFloat(KEY_VIDEO_FPS, frameRate)
        putInt(KEY_VIDEO_BITRATE, videoBitrateBps)
        putString(KEY_AUDIO_CODEC, audioCodec)
        putString(KEY_AUDIO_MIME, audioMimeType)
        putInt(KEY_AUDIO_CHANNELS, audioChannels)
        putInt(KEY_AUDIO_SAMPLE_RATE, audioSampleRateHz)
        putInt(KEY_AUDIO_BITRATE, audioBitrateBps)
        putInt(KEY_DROPPED_FRAMES, droppedFrames)
        putInt(KEY_RENDERED_FRAMES, renderedFrames)
    }

    fun decoderInfoFromBundle(bundle: Bundle): DecoderInfo = DecoderInfo(
        videoCodec = bundle.getString(KEY_VIDEO_CODEC, "Unavailable"),
        videoMimeType = bundle.getString(KEY_VIDEO_MIME, "-"),
        resolution = bundle.getString(KEY_VIDEO_RES, "-"),
        frameRate = bundle.getFloat(KEY_VIDEO_FPS, 0f),
        videoBitrateBps = bundle.getInt(KEY_VIDEO_BITRATE, 0),
        audioCodec = bundle.getString(KEY_AUDIO_CODEC, "Unavailable"),
        audioMimeType = bundle.getString(KEY_AUDIO_MIME, "-"),
        audioChannels = bundle.getInt(KEY_AUDIO_CHANNELS, 0),
        audioSampleRateHz = bundle.getInt(KEY_AUDIO_SAMPLE_RATE, 0),
        audioBitrateBps = bundle.getInt(KEY_AUDIO_BITRATE, 0),
        droppedFrames = bundle.getInt(KEY_DROPPED_FRAMES, 0),
        renderedFrames = bundle.getInt(KEY_RENDERED_FRAMES, 0)
    )

    fun AudioEffectsState.toBundle(): Bundle = Bundle().apply {
        putBoolean(KEY_EQ_SUPPORTED, isSupported)
        putBoolean(KEY_EQ_ENABLED, enabled)
        putString(KEY_EQ_ACTIVE_PRESET, activePresetName)
        putStringArrayList(KEY_EQ_PRESETS, ArrayList(builtInPresets))
        putIntArray(KEY_EQ_BAND_FREQS, bands.map { it.centerFreqHz }.toIntArray())
        putIntArray(KEY_EQ_BAND_MINS, bands.map { it.minLevelMb }.toIntArray())
        putIntArray(KEY_EQ_BAND_MAXS, bands.map { it.maxLevelMb }.toIntArray())
        putIntArray(KEY_EQ_BAND_LEVELS, bands.map { it.currentLevelMb }.toIntArray())
        putBoolean(KEY_BASS_SUPPORTED, bassBoostSupported)
        putInt(KEY_BASS_STRENGTH, bassBoostStrength)
        putBoolean(KEY_VIRT_SUPPORTED, virtualizerSupported)
        putInt(KEY_VIRT_STRENGTH, virtualizerStrength)
        putBoolean(KEY_LOUD_SUPPORTED, loudnessSupported)
        putBoolean(KEY_LOUD_ENABLED, loudnessEnabled)
        putInt(KEY_LOUD_GAIN, loudnessTargetGainMb)
        putString(KEY_DSP_STATUS, statusDetail)
    }

    fun audioEffectsFromBundle(bundle: Bundle): AudioEffectsState {
        val freqs = bundle.getIntArray(KEY_EQ_BAND_FREQS) ?: intArrayOf()
        val mins = bundle.getIntArray(KEY_EQ_BAND_MINS) ?: intArrayOf()
        val maxs = bundle.getIntArray(KEY_EQ_BAND_MAXS) ?: intArrayOf()
        val levels = bundle.getIntArray(KEY_EQ_BAND_LEVELS) ?: intArrayOf()
        val bands = freqs.indices.map { idx ->
            EqualizerBandModel(
                index = idx,
                centerFreqHz = freqs[idx],
                minLevelMb = mins.getOrElse(idx) { -1500 },
                maxLevelMb = maxs.getOrElse(idx) { 1500 },
                currentLevelMb = levels.getOrElse(idx) { 0 }
            )
        }
        return AudioEffectsState(
            isSupported = bundle.getBoolean(KEY_EQ_SUPPORTED, false),
            enabled = bundle.getBoolean(KEY_EQ_ENABLED, false),
            bands = bands,
            builtInPresets = bundle.getStringArrayList(KEY_EQ_PRESETS) ?: emptyList(),
            activePresetName = bundle.getString(KEY_EQ_ACTIVE_PRESET, "Flat"),
            bassBoostSupported = bundle.getBoolean(KEY_BASS_SUPPORTED, false),
            bassBoostStrength = bundle.getInt(KEY_BASS_STRENGTH, 0),
            virtualizerSupported = bundle.getBoolean(KEY_VIRT_SUPPORTED, false),
            virtualizerStrength = bundle.getInt(KEY_VIRT_STRENGTH, 0),
            loudnessSupported = bundle.getBoolean(KEY_LOUD_SUPPORTED, false),
            loudnessEnabled = bundle.getBoolean(KEY_LOUD_ENABLED, false),
            loudnessTargetGainMb = bundle.getInt(KEY_LOUD_GAIN, 600),
            statusDetail = bundle.getString(KEY_DSP_STATUS, "")
        )
    }

    fun SleepTimerState.toBundle(): Bundle = Bundle().apply {
        putBoolean(KEY_SLEEP_ACTIVE, isActive)
        putLong(KEY_SLEEP_REMAINING, remainingMs)
        putString(KEY_SLEEP_LABEL, modeLabel)
    }

    fun sleepTimerFromBundle(bundle: Bundle): SleepTimerState = SleepTimerState(
        isActive = bundle.getBoolean(KEY_SLEEP_ACTIVE, false),
        remainingMs = bundle.getLong(KEY_SLEEP_REMAINING, 0L),
        modeLabel = bundle.getString(KEY_SLEEP_LABEL, "")
    )
}

object MediaItemConverter {
    fun toMedia3Item(
        item: MediaItemModel,
        externalSubtitleUri: String? = null,
        externalSubtitleLabel: String? = null
    ): MediaItem {
        val metadataBuilder = MediaMetadata.Builder()
            .setTitle(item.title)
            .setArtist(item.artist.ifBlank { null })
            .setAlbumTitle(item.album.ifBlank { null })
            .setGenre(item.genre.ifBlank { null })

        if (!item.artworkUriString.isNullOrBlank()) {
            metadataBuilder.setArtworkUri(Uri.parse(item.artworkUriString))
        }

        val builder = MediaItem.Builder()
            .setMediaId(item.id)
            .setUri(item.uriString.toUri())
            .setMediaMetadata(metadataBuilder.build())

        if (!externalSubtitleUri.isNullOrBlank()) {
            val mimeType = inferSubtitleMimeType(externalSubtitleUri, externalSubtitleLabel)
            val subtitleConfig = MediaItem.SubtitleConfiguration.Builder(externalSubtitleUri.toUri())
                .setMimeType(mimeType)
                .setLabel(externalSubtitleLabel ?: "External Subtitle")
                .setLanguage("und")
                .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                .build()
            builder.setSubtitleConfigurations(listOf(subtitleConfig))
        }

        return builder.build()
    }

    fun inferSubtitleMimeType(uriString: String, label: String?): String {
        val candidate = "${label.orEmpty()} $uriString".lowercase()
        return when {
            candidate.contains(".vtt") -> MimeTypes.TEXT_VTT
            candidate.contains(".ass") || candidate.contains(".ssa") -> MimeTypes.TEXT_SSA
            candidate.contains(".ttml") || candidate.contains(".dfxp") || candidate.contains(".xml") ->
                MimeTypes.APPLICATION_TTML
            else -> MimeTypes.APPLICATION_SUBRIP
        }
    }
}
