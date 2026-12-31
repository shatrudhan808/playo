package com.playvo.player.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Fts4
import androidx.room.Index
import androidx.room.PrimaryKey
import com.playvo.player.domain.model.MediaItemModel
import com.playvo.player.domain.model.MediaType

@Entity(
    tableName = "media_items",
    indices = [
        Index(value = ["type"]),
        Index(value = ["albumId"]),
        Index(value = ["artist"]),
        Index(value = ["folderPath"]),
        Index(value = ["isFavorite"]),
        Index(value = ["isTrashed"]),
        Index(value = ["type", "isTrashed", "title"]),
        Index(value = ["type", "isTrashed", "dateAddedSec"]),
        Index(value = ["uriString"])
    ]
)
data class MediaEntity(
    @PrimaryKey val id: String,
    val mediaStoreId: Long,
    val uriString: String,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: Long,
    val folderName: String,
    val folderPath: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val mimeType: String,
    val dateAddedSec: Long,
    val width: Int,
    val height: Int,
    val bitrate: Int,
    val artworkUriString: String?,
    val type: String,
    val isFavorite: Boolean = false,
    val lastPositionMs: Long = 0L,
    val playCount: Int = 0,
    val isSafDocument: Boolean = false,
    val genre: String = "",
    val lastPlayedAtMs: Long = 0L,
    val isTrashed: Boolean = false,
    val trashedAtMs: Long = 0L
) {
    fun toDomain(): MediaItemModel = MediaItemModel(
        id = id,
        mediaStoreId = mediaStoreId,
        uriString = uriString,
        title = title,
        artist = artist,
        album = album,
        albumId = albumId,
        folderName = folderName,
        folderPath = folderPath,
        durationMs = durationMs,
        sizeBytes = sizeBytes,
        mimeType = mimeType,
        dateAddedSec = dateAddedSec,
        width = width,
        height = height,
        bitrate = bitrate,
        artworkUriString = artworkUriString,
        type = if (type == MediaType.VIDEO.name) MediaType.VIDEO else MediaType.AUDIO,
        isFavorite = isFavorite,
        lastPositionMs = lastPositionMs,
        playCount = playCount,
        isSafDocument = isSafDocument,
        genre = genre,
        lastPlayedAtMs = lastPlayedAtMs,
        isTrashed = isTrashed,
        trashedAtMs = trashedAtMs
    )

    companion object {
        fun fromDomain(model: MediaItemModel): MediaEntity = MediaEntity(
            id = model.id,
            mediaStoreId = model.mediaStoreId,
            uriString = model.uriString,
            title = model.title,
            artist = model.artist,
            album = model.album,
            albumId = model.albumId,
            folderName = model.folderName,
            folderPath = model.folderPath,
            durationMs = model.durationMs,
            sizeBytes = model.sizeBytes,
            mimeType = model.mimeType,
            dateAddedSec = model.dateAddedSec,
            width = model.width,
            height = model.height,
            bitrate = model.bitrate,
            artworkUriString = model.artworkUriString,
            type = model.type.name,
            isFavorite = model.isFavorite,
            lastPositionMs = model.lastPositionMs,
            playCount = model.playCount,
            isSafDocument = model.isSafDocument,
            genre = model.genre,
            lastPlayedAtMs = model.lastPlayedAtMs,
            isTrashed = model.isTrashed,
            trashedAtMs = model.trashedAtMs
        )
    }
}

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val description: String = "",
    val createdAtMs: Long = System.currentTimeMillis(),
    val smartRule: String? = null,
    val updatedAtMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "playlist_media_cross_ref",
    primaryKeys = ["playlistId", "mediaId"],
    foreignKeys = [
        ForeignKey(
            entity = PlaylistEntity::class,
            parentColumns = ["id"],
            childColumns = ["playlistId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = MediaEntity::class,
            parentColumns = ["id"],
            childColumns = ["mediaId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("playlistId"), Index("mediaId")]
)
data class PlaylistMediaCrossRef(
    val playlistId: Long,
    val mediaId: String,
    val addedAtMs: Long = System.currentTimeMillis(),
    val sortOrder: Int = 0
)

@Entity(
    tableName = "playback_history",
    foreignKeys = [
        ForeignKey(
            entity = MediaEntity::class,
            parentColumns = ["id"],
            childColumns = ["mediaId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("mediaId"), Index("playedAtMs")]
)
data class HistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val mediaId: String,
    val playedAtMs: Long = System.currentTimeMillis(),
    val positionMs: Long = 0L
)

@Entity(
    tableName = "playback_queue",
    indices = [Index("mediaId")]
)
data class PlaybackQueueEntity(
    @PrimaryKey val positionIndex: Int,
    val mediaId: String,
    val externalSubtitleUri: String? = null,
    val externalSubtitleLabel: String? = null
)

@Fts4(contentEntity = MediaEntity::class)
@Entity(tableName = "media_items_fts")
data class MediaFtsEntity(
    val title: String,
    val artist: String,
    val album: String,
    val genre: String,
    val folderName: String
)
