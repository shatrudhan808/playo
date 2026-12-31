package com.playvo.player.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.playvo.player.domain.model.EqualizerPresetModel
import com.playvo.player.domain.model.MediaPlaybackSettingsModel
import com.playvo.player.domain.model.MusicStatsModel
import com.playvo.player.domain.model.PlaybackBookmarkModel
import com.playvo.player.domain.model.PlaybackProfileModel
import com.playvo.player.domain.model.VideoAspectRatio

@Entity(tableName = "equalizer_presets")
data class EqualizerPresetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val bandLevelsCsv: String,
    val bassBoostStrength: Int = 0,
    val virtualizerStrength: Int = 0,
    val isBuiltIn: Boolean = false
) {
    fun toDomain(): EqualizerPresetModel = EqualizerPresetModel(
        id = id,
        name = name,
        bandLevelsMb = bandLevelsCsv.split(',').mapNotNull { it.trim().toIntOrNull() },
        bassBoostStrength = bassBoostStrength,
        virtualizerStrength = virtualizerStrength,
        isBuiltIn = isBuiltIn
    )

    companion object {
        fun fromDomain(model: EqualizerPresetModel): EqualizerPresetEntity = EqualizerPresetEntity(
            id = model.id,
            name = model.name,
            bandLevelsCsv = model.bandLevelsMb.joinToString(","),
            bassBoostStrength = model.bassBoostStrength,
            virtualizerStrength = model.virtualizerStrength,
            isBuiltIn = model.isBuiltIn
        )
    }
}

@Entity(
    tableName = "playback_bookmarks",
    foreignKeys = [
        ForeignKey(
            entity = MediaEntity::class,
            parentColumns = ["id"],
            childColumns = ["mediaId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("mediaId"), Index("timestampMs")]
)
data class PlaybackBookmarkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val mediaId: String,
    val timestampMs: Long,
    val title: String,
    val notes: String = "",
    val createdAtMs: Long = System.currentTimeMillis()
) {
    fun toDomain(): PlaybackBookmarkModel = PlaybackBookmarkModel(
        id = id,
        mediaId = mediaId,
        timestampMs = timestampMs,
        title = title,
        notes = notes,
        createdAtMs = createdAtMs
    )
}

@Entity(tableName = "playback_profiles")
data class PlaybackProfileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val description: String = "",
    val playbackSpeed: Float = 1.0f,
    val subtitlesEnabled: Boolean = true,
    val subtitleFontSizeSp: Float = 18f,
    val preferredAudioLanguage: String = "",
    val aspectRatioName: String = VideoAspectRatio.FIT.name,
    val orientationLockLandscape: Boolean = false,
    val resumeEnabled: Boolean = true,
    val gesturesEnabled: Boolean = true,
    val isBuiltIn: Boolean = false
) {
    fun toDomain(): PlaybackProfileModel = PlaybackProfileModel(
        id = id,
        name = name,
        description = description,
        playbackSpeed = playbackSpeed,
        subtitlesEnabled = subtitlesEnabled,
        subtitleFontSizeSp = subtitleFontSizeSp,
        preferredAudioLanguage = preferredAudioLanguage,
        aspectRatio = runCatching { VideoAspectRatio.valueOf(aspectRatioName) }.getOrDefault(VideoAspectRatio.FIT),
        orientationLockLandscape = orientationLockLandscape,
        resumeEnabled = resumeEnabled,
        gesturesEnabled = gesturesEnabled,
        isBuiltIn = isBuiltIn
    )

    companion object {
        fun fromDomain(model: PlaybackProfileModel): PlaybackProfileEntity = PlaybackProfileEntity(
            id = model.id,
            name = model.name,
            description = model.description,
            playbackSpeed = model.playbackSpeed,
            subtitlesEnabled = model.subtitlesEnabled,
            subtitleFontSizeSp = model.subtitleFontSizeSp,
            preferredAudioLanguage = model.preferredAudioLanguage,
            aspectRatioName = model.aspectRatio.name,
            orientationLockLandscape = model.orientationLockLandscape,
            resumeEnabled = model.resumeEnabled,
            gesturesEnabled = model.gesturesEnabled,
            isBuiltIn = model.isBuiltIn
        )
    }
}

@Entity(
    tableName = "lyrics_cache",
    foreignKeys = [
        ForeignKey(
            entity = MediaEntity::class,
            parentColumns = ["id"],
            childColumns = ["mediaId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("mediaId")]
)
data class LyricsEntity(
    @PrimaryKey val mediaId: String,
    val rawText: String,
    val isSynced: Boolean,
    val sourceLabel: String = "Local",
    val updatedAtMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "music_statistics",
    foreignKeys = [
        ForeignKey(
            entity = MediaEntity::class,
            parentColumns = ["id"],
            childColumns = ["mediaId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("mediaId")]
)
data class MusicStatisticsEntity(
    @PrimaryKey val mediaId: String,
    val playCount: Int = 0,
    val totalListenMs: Long = 0L,
    val lastPlayedAtMs: Long = 0L,
    val skipCount: Int = 0
) {
    fun toDomain(): MusicStatsModel = MusicStatsModel(
        mediaId = mediaId,
        playCount = playCount,
        totalListenMs = totalListenMs,
        lastPlayedAtMs = lastPlayedAtMs,
        skipCount = skipCount
    )
}

@Entity(
    tableName = "media_playback_settings",
    foreignKeys = [
        ForeignKey(
            entity = MediaEntity::class,
            parentColumns = ["id"],
            childColumns = ["mediaId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("mediaId")]
)
data class MediaPlaybackSettingsEntity(
    @PrimaryKey val mediaId: String,
    val playbackSpeed: Float? = null,
    val aspectRatioName: String? = null,
    val preferredAudioLang: String? = null,
    val preferredSubtitleLang: String? = null,
    val subtitleDelayMs: Long? = null,
    val zoomScale: Float = 1.0f
) {
    fun toDomain(): MediaPlaybackSettingsModel = MediaPlaybackSettingsModel(
        mediaId = mediaId,
        playbackSpeed = playbackSpeed,
        aspectRatio = aspectRatioName?.let { runCatching { VideoAspectRatio.valueOf(it) }.getOrNull() },
        preferredAudioLang = preferredAudioLang,
        preferredSubtitleLang = preferredSubtitleLang,
        subtitleDelayMs = subtitleDelayMs,
        zoomScale = zoomScale
    )
}
