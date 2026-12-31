package com.playvo.player.domain.model

data class AlbumModel(
    val id: Long,
    val title: String,
    val artist: String,
    val trackCount: Int,
    val artworkUriString: String?,
    val totalDurationMs: Long
)

data class ArtistModel(
    val name: String,
    val trackCount: Int,
    val albumCount: Int,
    val artworkUriString: String?
)

data class GenreModel(
    val name: String,
    val trackCount: Int,
    val albumCount: Int,
    val totalDurationMs: Long,
    val artworkUriString: String?
)

data class FolderModel(
    val path: String,
    val name: String,
    val itemCount: Int,
    val audioCount: Int,
    val videoCount: Int,
    val totalSizeBytes: Long,
    val previewArtworkUri: String?
)

data class PlaylistModel(
    val id: Long,
    val name: String,
    val description: String,
    val itemCount: Int,
    val createdAtMs: Long,
    val coverUriString: String? = null,
    val totalDurationMs: Long = 0L,
    val updatedAtMs: Long = createdAtMs,
    val smartRule: String? = null
)

enum class SmartPlaylistType(val title: String, val subtitle: String) {
    RECENTLY_ADDED("Recently Added", "Newest tracks & media added to your device"),
    MOST_PLAYED("Most Played", "Your highest rotation songs"),
    RECENTLY_PLAYED("Recently Played", "Latest listening sessions"),
    FAVORITES("Favorites", "Pinned tracks you love"),
    NEVER_PLAYED("Never Played", "Fresh tracks waiting for first listen"),
    FREQUENT_ARTISTS("Top Artists Mix", "Songs by your most-played artists")
}

data class HistoryEntryModel(
    val historyId: Long,
    val mediaItem: MediaItemModel,
    val playedAtMs: Long,
    val positionMs: Long
)

data class VideoAppGroupModel(
    val id: String,
    val appName: String,
    val videos: List<MediaItemModel>
)

data class HomeFeedModel(
    val continueWatching: List<MediaItemModel> = emptyList(),
    val recentlyAdded: List<MediaItemModel> = emptyList(),
    val recentAudio: List<MediaItemModel> = emptyList(),
    val videoAppGroups: List<VideoAppGroupModel> = emptyList(),
    val favorites: List<MediaItemModel> = emptyList(),
    val playlists: List<PlaylistModel> = emptyList(),
    val favoriteCount: Int = 0,
    val playlistCount: Int = 0,
    val historyCount: Int = 0,
    val recycleBinCount: Int = 0,
    val totalAudioCount: Int = 0,
    val totalVideoCount: Int = 0
)

data class PlaybackBookmarkModel(
    val id: Long = 0L,
    val mediaId: String,
    val timestampMs: Long,
    val title: String,
    val notes: String = "",
    val createdAtMs: Long = System.currentTimeMillis()
)

data class PlaybackProfileModel(
    val id: Long = 0L,
    val name: String,
    val description: String = "",
    val playbackSpeed: Float = 1.0f,
    val subtitlesEnabled: Boolean = true,
    val subtitleFontSizeSp: Float = 18f,
    val preferredAudioLanguage: String = "",
    val aspectRatio: VideoAspectRatio = VideoAspectRatio.FIT,
    val orientationLockLandscape: Boolean = false,
    val resumeEnabled: Boolean = true,
    val gesturesEnabled: Boolean = true,
    val isBuiltIn: Boolean = false
)

data class LyricLine(
    val timestampMs: Long?,
    val text: String
)

data class LyricsModel(
    val mediaId: String,
    val rawText: String,
    val lines: List<LyricLine>,
    val isSynced: Boolean,
    val sourceLabel: String = "Local",
    val updatedAtMs: Long = System.currentTimeMillis()
)

data class EqualizerBandModel(
    val index: Int,
    val centerFreqHz: Int,
    val minLevelMb: Int,
    val maxLevelMb: Int,
    val currentLevelMb: Int
)

data class EqualizerPresetModel(
    val id: Long = 0L,
    val name: String,
    val bandLevelsMb: List<Int>,
    val bassBoostStrength: Int = 0,
    val virtualizerStrength: Int = 0,
    val isBuiltIn: Boolean = false
)

data class AudioEffectsState(
    val isSupported: Boolean = false,
    val enabled: Boolean = false,
    val bands: List<EqualizerBandModel> = emptyList(),
    val builtInPresets: List<String> = emptyList(),
    val activePresetName: String = "Custom",
    val bassBoostSupported: Boolean = false,
    val bassBoostStrength: Int = 0,
    val virtualizerSupported: Boolean = false,
    val virtualizerStrength: Int = 0,
    val loudnessSupported: Boolean = false,
    val loudnessEnabled: Boolean = false,
    val loudnessTargetGainMb: Int = 600,
    val statusDetail: String = "Attach audio session to inspect DSP capabilities"
)

data class MusicStatsModel(
    val mediaId: String,
    val playCount: Int = 0,
    val totalListenMs: Long = 0L,
    val lastPlayedAtMs: Long = 0L,
    val skipCount: Int = 0
)

data class MediaPlaybackSettingsModel(
    val mediaId: String,
    val playbackSpeed: Float? = null,
    val aspectRatio: VideoAspectRatio? = null,
    val preferredAudioLang: String? = null,
    val preferredSubtitleLang: String? = null,
    val subtitleDelayMs: Long? = null,
    val zoomScale: Float = 1.0f
)
