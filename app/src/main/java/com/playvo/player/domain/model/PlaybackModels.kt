package com.playvo.player.domain.model

enum class RepeatMode {
    OFF,
    ONE,
    ALL
}

enum class SortOption(val label: String) {
    TITLE("Title"),
    ARTIST("Artist"),
    ALBUM("Album"),
    DATE_ADDED("Date Added"),
    DURATION("Duration"),
    SIZE("File Size")
}

enum class SortDirection {
    ASCENDING,
    DESCENDING
}

enum class LibraryPermissionState {
    GRANTED,
    PARTIAL,
    DENIED
}

enum class VideoAspectRatio(val label: String) {
    FIT("Fit"),
    FILL("Fill"),
    CROP("Crop"),
    STRETCH("Stretch"),
    ORIGINAL("Original"),
    ZOOM("Zoom"),
    RATIO_16_9("16:9"),
    RATIO_4_3("4:3")
}

enum class SubtitleEdgeStyle(val label: String) {
    NONE("Clean"),
    DROP_SHADOW("Shadow"),
    OUTLINE("Outline")
}

enum class SubtitleColorPreset(val label: String, val argb: Int) {
    WHITE("White", 0xFFFFFFFF.toInt()),
    YELLOW("Yellow", 0xFFFFE066.toInt()),
    CYAN("Cyan", 0xFF80E5FF.toInt()),
    GREEN("Green", 0xFF9EFFA8.toInt())
}

enum class LastPlaybackMode {
    NONE,
    AUDIO,
    VIDEO
}

data class SubtitleStyleConfig(
    val fontSizeSp: Float = 18f,
    val edgeStyle: SubtitleEdgeStyle = SubtitleEdgeStyle.OUTLINE,
    val backgroundOpacity: Float = 0.45f,
    val delayMs: Long = 0L,
    val textColor: SubtitleColorPreset = SubtitleColorPreset.WHITE,
    val bottomPaddingPercent: Int = 8
)

data class VideoGestureConfig(
    val doubleTapSeekEnabled: Boolean = true,
    val doubleTapPlayPauseEnabled: Boolean = true,
    val horizontalSwipeSeekEnabled: Boolean = true,
    val verticalSwipeBrightnessEnabled: Boolean = true,
    val verticalSwipeVolumeEnabled: Boolean = true,
    val pinchZoomEnabled: Boolean = true,
    val longPressSpeedBoostEnabled: Boolean = true,
    val longPressBoostSpeed: Float = 2.0f
)

data class SleepTimerState(
    val isActive: Boolean = false,
    val remainingMs: Long = 0L,
    val modeLabel: String = ""
)

data class MediaTrackInfo(
    val groupIndex: Int,
    val trackIndex: Int,
    val trackId: String,
    val label: String,
    val language: String? = null,
    val mimeType: String? = null,
    val isSelected: Boolean = false,
    val isExternal: Boolean = false,
    val channelCount: Int = 0,
    val sampleRate: Int = 0
)

data class DecoderInfo(
    val videoCodec: String = "Unavailable",
    val videoMimeType: String = "-",
    val resolution: String = "-",
    val frameRate: Float = 0f,
    val videoBitrateBps: Int = 0,
    val audioCodec: String = "Unavailable",
    val audioMimeType: String = "-",
    val audioChannels: Int = 0,
    val audioSampleRateHz: Int = 0,
    val audioBitrateBps: Int = 0,
    val droppedFrames: Int = 0,
    val renderedFrames: Int = 0
)

data class AbRepeatState(
    val pointAMs: Long? = null,
    val pointBMs: Long? = null
) {
    val isActive: Boolean
        get() = pointAMs != null && pointBMs != null && pointBMs > pointAMs
}

data class PersistedQueueEntry(
    val mediaId: String,
    val positionIndex: Int,
    val externalSubtitleUri: String? = null,
    val externalSubtitleLabel: String? = null
)

data class PersistedPlaybackSnapshot(
    val currentMediaId: String? = null,
    val positionMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val playbackSpeed: Float = 1.0f,
    val lastMode: LastPlaybackMode = LastPlaybackMode.NONE,
    val queueEntries: List<PersistedQueueEntry> = emptyList()
)

data class RestoredPlaybackSession(
    val currentItem: MediaItemModel? = null,
    val queue: List<MediaItemModel> = emptyList(),
    val currentIndex: Int = 0,
    val positionMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val playbackSpeed: Float = 1.0f,
    val lastMode: LastPlaybackMode = LastPlaybackMode.NONE,
    val externalSubtitlesByMediaId: Map<String, Pair<String, String?>> = emptyMap()
)

data class PlaybackState(
    val currentItem: MediaItemModel? = null,
    val queue: List<MediaItemModel> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val playbackSpeed: Float = 1.0f,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val aspectRatio: VideoAspectRatio = VideoAspectRatio.FIT,
    val subtitleStyle: SubtitleStyleConfig = SubtitleStyleConfig(),
    val audioTracks: List<MediaTrackInfo> = emptyList(),
    val subtitleTracks: List<MediaTrackInfo> = emptyList(),
    val externalSubtitleUri: String? = null,
    val externalSubtitleLabel: String? = null,
    val abRepeat: AbRepeatState = AbRepeatState(),
    val decoderInfo: DecoderInfo? = null,
    val seekIntervalSec: Int = 10,
    val playbackSuppressionText: String? = null,
    val errorMessage: String? = null,
    val sleepTimer: SleepTimerState = SleepTimerState(),
    val audioEffects: AudioEffectsState = AudioEffectsState(),
    val activeProfileName: String? = null,
    val crossfadeDurationSec: Int = 0,
    val gaplessEnabled: Boolean = true,
    val isPipActive: Boolean = false
) {
    val hasActiveMedia: Boolean
        get() = currentItem != null

    val progressFraction: Float
        get() = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
}

data class UserPreferences(
    val onboardingCompleted: Boolean = false,
    val autoScanOnLaunch: Boolean = true,
    val hideShortAudioClips: Boolean = true,
    val resumeVideoPosition: Boolean = true,
    val defaultPlaybackSpeed: Float = 1.0f,
    val sortOption: SortOption = SortOption.DATE_ADDED,
    val sortDirection: SortDirection = SortDirection.DESCENDING,
    val videoSortOption: SortOption = SortOption.DATE_ADDED,
    val videoSortDirection: SortDirection = SortDirection.DESCENDING,
    val seekIntervalSec: Int = 10,
    val backgroundVideoPlayback: Boolean = false,
    val videoViewMode: VideoViewMode = VideoViewMode.GRID,
    val defaultAspectRatio: VideoAspectRatio = VideoAspectRatio.FIT,
    val subtitleFontSizeSp: Float = 18f,
    val subtitleEdgeStyle: SubtitleEdgeStyle = SubtitleEdgeStyle.OUTLINE,
    val subtitleBackgroundOpacity: Float = 0.45f,
    val subtitleDelayMs: Long = 0L,
    val subtitleTextColor: SubtitleColorPreset = SubtitleColorPreset.WHITE,
    val subtitleBottomPaddingPercent: Int = 8,
    val controlsAutoHideSec: Int = 4,
    val gestureConfig: VideoGestureConfig = VideoGestureConfig(),
    val crossfadeDurationSec: Int = 0,
    val gaplessPlaybackEnabled: Boolean = true,
    val loudnessNormalizationEnabled: Boolean = false,
    val loudnessTargetGainMb: Int = 600,
    val activeProfileId: Long? = null,
    val autoPipEnabled: Boolean = true,
    // Phase 4 preferences
    val aiCloudConsentGranted: Boolean = false,
    val aiPreferredMode: AiProviderMode = AiProviderMode.AUTO,
    val activityRecommendationsEnabled: Boolean = true,
    val preferredAudioLanguage: String = "",
    val preferredSubtitleLanguage: String = "en",
    val autoNextEnabled: Boolean = true,
    val vaultAutoLockMinutes: Int = 1,
    val themeAccentPreset: ThemeAccentPreset = ThemeAccentPreset.ACID_LIME,
    val customAccentArgb: Long = 0xFFB8FF4A,
    val useDynamicColor: Boolean = false,
    val reducedMotion: Boolean = false,
    val fontScaleMultiplier: Float = 1.0f,
    val uiDensityMode: UiDensityMode = UiDensityMode.BALANCED,
    val themeMode: AppThemeMode = AppThemeMode.DARK,
    val activePersonalizationProfileId: Long? = null,
    // Phase 5 preferences
    val localDiscoveryConsentGranted: Boolean = false,
    val androidAutoSettings: AndroidAutoSettings = AndroidAutoSettings(),
    val continuityDeviceId: String = "",
    val continuityDeviceName: String = "",
    val continuitySyncPositions: Boolean = true,
    val continuitySyncPlaylists: Boolean = true,
    val continuitySyncBookmarks: Boolean = true,
    val continuitySyncNotes: Boolean = false,
    val continuitySyncPreferences: Boolean = true,
    val continuityConflictPolicy: ConflictPolicy = ConflictPolicy.ASK_USER,
    val continuityWifiOnly: Boolean = true,
    val continuityLastSyncedAtMs: Long = 0L,
    val allowInsecureHttpStreams: Boolean = false,
    val excludedFolderPaths: Set<String> = emptySet(),
    val stopPlaybackOnTaskRemoved: Boolean = true,
    val hideVoiceNotesAndRecordings: Boolean = false,
    val recentSearchQueries: List<String> = emptyList()
) {
    val themeConfig: ThemePersonalizationConfig
        get() = ThemePersonalizationConfig(
            accentPreset = themeAccentPreset,
            customAccentArgb = customAccentArgb,
            useDynamicColor = useDynamicColor,
            reducedMotion = reducedMotion,
            fontScaleMultiplier = fontScaleMultiplier,
            densityMode = uiDensityMode,
            themeMode = themeMode
        )
}

enum class VideoViewMode {
    GRID,
    LIST
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String, val cause: Throwable? = null) : UiState<Nothing>
}
