package com.playvo.player.data.local.dao

import androidx.paging.PagingSource
import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.playvo.player.data.local.entity.HistoryEntity
import com.playvo.player.data.local.entity.MediaEntity
import com.playvo.player.data.local.entity.PlaybackQueueEntity
import com.playvo.player.data.local.entity.PlaylistEntity
import com.playvo.player.data.local.entity.PlaylistMediaCrossRef
import kotlinx.coroutines.flow.Flow

data class MediaSyncStamp(
    val id: String,
    val title: String,
    val sizeBytes: Long,
    val durationMs: Long,
    val dateAddedSec: Long,
    val artworkUriString: String?,
    val folderPath: String,
    val mimeType: String
)

data class AlbumSummaryRow(
    val albumId: Long,
    val album: String,
    val artist: String,
    val trackCount: Int,
    val artworkUriString: String?,
    val totalDurationMs: Long
)

data class ArtistSummaryRow(
    val artist: String,
    val trackCount: Int,
    val albumCount: Int,
    val artworkUriString: String?
)

data class GenreSummaryRow(
    val genre: String,
    val trackCount: Int,
    val albumCount: Int,
    val totalDurationMs: Long,
    val artworkUriString: String?
)

data class FolderSummaryRow(
    val folderPath: String,
    val folderName: String,
    val itemCount: Int,
    val audioCount: Int,
    val videoCount: Int,
    val totalSizeBytes: Long,
    val previewArtworkUri: String?
)

@Dao
interface MediaDao {
    @Query("SELECT * FROM media_items WHERE isTrashed = 0 ORDER BY dateAddedSec DESC")
    fun observeAllMedia(): Flow<List<MediaEntity>>

    @Query("SELECT * FROM media_items WHERE type = 'AUDIO' AND isTrashed = 0 ORDER BY title ASC")
    fun observeAllAudio(): Flow<List<MediaEntity>>

    @Query("SELECT * FROM media_items WHERE type = 'VIDEO' AND isTrashed = 0 ORDER BY dateAddedSec DESC")
    fun observeAllVideos(): Flow<List<MediaEntity>>

    @Query("SELECT * FROM media_items WHERE isFavorite = 1 AND isTrashed = 0 ORDER BY title ASC")
    fun observeFavorites(): Flow<List<MediaEntity>>

    @Query("SELECT * FROM media_items WHERE type = 'AUDIO' AND isTrashed = 0 AND albumId = :albumId ORDER BY title ASC")
    fun observeByAlbum(albumId: Long): Flow<List<MediaEntity>>

    @Query("SELECT * FROM media_items WHERE type = 'AUDIO' AND isTrashed = 0 AND artist = :artist ORDER BY album ASC, title ASC")
    fun observeByArtist(artist: String): Flow<List<MediaEntity>>

    @Query("SELECT * FROM media_items WHERE type = 'AUDIO' AND isTrashed = 0 AND genre = :genre ORDER BY title ASC")
    fun observeByGenre(genre: String): Flow<List<MediaEntity>>

    @Query("SELECT * FROM media_items WHERE isTrashed = 0 AND folderPath = :folderPath ORDER BY title ASC")
    fun observeByFolder(folderPath: String): Flow<List<MediaEntity>>

    @Query("SELECT * FROM media_items WHERE type = 'AUDIO' AND isTrashed = 0 ORDER BY dateAddedSec DESC LIMIT :limit")
    fun observeRecentlyAddedAudio(limit: Int = 50): Flow<List<MediaEntity>>

    @Query("SELECT * FROM media_items WHERE type = 'AUDIO' AND isTrashed = 0 AND playCount > 0 ORDER BY playCount DESC, lastPlayedAtMs DESC LIMIT :limit")
    fun observeMostPlayedAudio(limit: Int = 50): Flow<List<MediaEntity>>

    @Query("SELECT * FROM media_items WHERE type = 'AUDIO' AND isTrashed = 0 AND lastPlayedAtMs > 0 ORDER BY lastPlayedAtMs DESC LIMIT :limit")
    fun observeRecentlyPlayedAudio(limit: Int = 50): Flow<List<MediaEntity>>

    @Query("SELECT * FROM media_items WHERE type = 'AUDIO' AND isTrashed = 0 AND playCount = 0 ORDER BY dateAddedSec DESC LIMIT :limit")
    fun observeNeverPlayedAudio(limit: Int = 50): Flow<List<MediaEntity>>

    @Query(
        """
        SELECT * FROM media_items
        WHERE isTrashed = 0
          AND (
            title LIKE '%' || :query || '%'
            OR artist LIKE '%' || :query || '%'
            OR album LIKE '%' || :query || '%'
            OR genre LIKE '%' || :query || '%'
            OR folderName LIKE '%' || :query || '%'
          )
        ORDER BY title ASC
        """
    )
    fun searchMedia(query: String): Flow<List<MediaEntity>>

    @Query(
        """
        SELECT m.* FROM media_items m
        JOIN media_items_fts fts ON m.rowid = fts.rowid
        WHERE m.isTrashed = 0 AND media_items_fts MATCH :ftsQuery
        ORDER BY m.title ASC
        """
    )
    fun searchMediaFts(ftsQuery: String): Flow<List<MediaEntity>>

    @Query(
        """
        SELECT * FROM media_items
        WHERE type = 'AUDIO' AND isTrashed = 0
          AND (:hasExcluded = 0 OR folderPath NOT IN (:excludedFolders))
        ORDER BY title ASC
        """
    )
    fun pagingAudioFiltered(
        excludedFolders: List<String>,
        hasExcluded: Int
    ): PagingSource<Int, MediaEntity>

    @Query(
        """
        SELECT * FROM media_items
        WHERE type = 'VIDEO' AND isTrashed = 0
          AND (:hasExcluded = 0 OR folderPath NOT IN (:excludedFolders))
        ORDER BY dateAddedSec DESC
        """
    )
    fun pagingVideosFiltered(
        excludedFolders: List<String>,
        hasExcluded: Int
    ): PagingSource<Int, MediaEntity>

    @Query("SELECT * FROM media_items WHERE type = 'AUDIO' AND isTrashed = 0 ORDER BY title ASC")
    fun pagingAudio(): PagingSource<Int, MediaEntity>

    @Query("SELECT * FROM media_items WHERE type = 'VIDEO' AND isTrashed = 0 ORDER BY dateAddedSec DESC")
    fun pagingVideos(): PagingSource<Int, MediaEntity>

    @Query(
        """
        SELECT albumId, album,
               MIN(artist) AS artist,
               COUNT(*) AS trackCount,
               MAX(CASE WHEN artworkUriString IS NOT NULL AND artworkUriString != '' THEN artworkUriString END) AS artworkUriString,
               COALESCE(SUM(durationMs), 0) AS totalDurationMs
        FROM media_items
        WHERE type = 'AUDIO' AND isTrashed = 0
          AND (:hasExcluded = 0 OR folderPath NOT IN (:excludedFolders))
        GROUP BY albumId, album
        ORDER BY LOWER(album) ASC
        """
    )
    fun observeAlbumSummaries(
        excludedFolders: List<String>,
        hasExcluded: Int
    ): Flow<List<AlbumSummaryRow>>

    @Query(
        """
        SELECT artist,
               COUNT(*) AS trackCount,
               COUNT(DISTINCT album) AS albumCount,
               MAX(CASE WHEN artworkUriString IS NOT NULL AND artworkUriString != '' THEN artworkUriString END) AS artworkUriString
        FROM media_items
        WHERE type = 'AUDIO' AND isTrashed = 0
          AND (:hasExcluded = 0 OR folderPath NOT IN (:excludedFolders))
        GROUP BY artist
        ORDER BY LOWER(artist) ASC
        """
    )
    fun observeArtistSummaries(
        excludedFolders: List<String>,
        hasExcluded: Int
    ): Flow<List<ArtistSummaryRow>>

    @Query(
        """
        SELECT CASE WHEN TRIM(genre) = '' THEN 'Uncategorized' ELSE genre END AS genre,
               COUNT(*) AS trackCount,
               COUNT(DISTINCT album) AS albumCount,
               COALESCE(SUM(durationMs), 0) AS totalDurationMs,
               MAX(CASE WHEN artworkUriString IS NOT NULL AND artworkUriString != '' THEN artworkUriString END) AS artworkUriString
        FROM media_items
        WHERE type = 'AUDIO' AND isTrashed = 0
          AND (:hasExcluded = 0 OR folderPath NOT IN (:excludedFolders))
        GROUP BY CASE WHEN TRIM(genre) = '' THEN 'Uncategorized' ELSE genre END
        ORDER BY LOWER(CASE WHEN TRIM(genre) = '' THEN 'Uncategorized' ELSE genre END) ASC
        """
    )
    fun observeGenreSummaries(
        excludedFolders: List<String>,
        hasExcluded: Int
    ): Flow<List<GenreSummaryRow>>

    @Query(
        """
        SELECT * FROM media_items
        WHERE type = 'AUDIO' AND isTrashed = 0
          AND LOWER(CASE WHEN TRIM(genre) = '' THEN 'Uncategorized' ELSE genre END) = LOWER(:genreName)
        ORDER BY LOWER(title) ASC
        """
    )
    fun observeByGenreNormalized(genreName: String): Flow<List<MediaEntity>>

    @Query(
        """
        SELECT folderPath,
               MIN(folderName) AS folderName,
               COUNT(*) AS itemCount,
               SUM(CASE WHEN type = 'AUDIO' THEN 1 ELSE 0 END) AS audioCount,
               SUM(CASE WHEN type = 'VIDEO' THEN 1 ELSE 0 END) AS videoCount,
               COALESCE(SUM(sizeBytes), 0) AS totalSizeBytes,
               MAX(CASE WHEN artworkUriString IS NOT NULL AND artworkUriString != '' THEN artworkUriString END) AS previewArtworkUri
        FROM media_items
        WHERE isTrashed = 0
          AND (:hasExcluded = 0 OR folderPath NOT IN (:excludedFolders))
        GROUP BY folderPath
        ORDER BY LOWER(MIN(folderName)) ASC
        """
    )
    fun observeFolderSummaries(
        excludedFolders: List<String>,
        hasExcluded: Int
    ): Flow<List<FolderSummaryRow>>

    @Query("SELECT * FROM media_items WHERE isTrashed = 1 ORDER BY trashedAtMs DESC")
    fun observeTrashedMedia(): Flow<List<MediaEntity>>

    @Query("SELECT * FROM media_items WHERE isTrashed = 1 ORDER BY trashedAtMs DESC")
    suspend fun getTrashedSnapshot(): List<MediaEntity>

    @Query("SELECT * FROM media_items WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): MediaEntity?

    @Query("SELECT * FROM media_items WHERE uriString = :uriString LIMIT 1")
    suspend fun getByUriString(uriString: String): MediaEntity?

    @Query("SELECT * FROM media_items WHERE id IN (:ids)")
    suspend fun getByIds(ids: List<String>): List<MediaEntity>

    @Query("SELECT id, title, sizeBytes, durationMs, dateAddedSec, artworkUriString, folderPath, mimeType FROM media_items")
    suspend fun getAllSyncStamps(): List<MediaSyncStamp>

    @Query("SELECT id FROM media_items WHERE isSafDocument = 0 AND type = :type")
    suspend fun getMediaStoreIdsByType(type: String): List<String>

    @Query("SELECT * FROM media_items")
    suspend fun getAllSnapshot(): List<MediaEntity>

    @Upsert
    suspend fun upsertAll(items: List<MediaEntity>)

    @Upsert
    suspend fun upsert(item: MediaEntity)

    @Query("DELETE FROM media_items WHERE isSafDocument = 0 AND id IN (:ids)")
    suspend fun deleteMediaStoreItemsByIds(ids: List<String>)

    @Query("DELETE FROM media_items WHERE isSafDocument = 0 AND id NOT IN (:activeIds)")
    suspend fun deleteStaleMediaStoreItems(activeIds: List<String>)

    @Query("DELETE FROM media_items WHERE isSafDocument = 0 AND type = :type AND id NOT IN (:activeIds)")
    suspend fun deleteStaleMediaStoreItemsByType(type: String, activeIds: List<String>)

    @Query("DELETE FROM media_items WHERE isSafDocument = 0 AND type = :type")
    suspend fun deleteAllMediaStoreItemsByType(type: String)

    @Query("DELETE FROM media_items WHERE isSafDocument = 0")
    suspend fun deleteAllMediaStoreItems()

    @Query("DELETE FROM media_items WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM media_items WHERE isTrashed = 1")
    suspend fun deleteAllTrashed()

    @Transaction
    suspend fun applyDeltaSync(toUpsert: List<MediaEntity>, toDeleteIds: List<String>) {
        if (toUpsert.isNotEmpty()) {
            toUpsert.chunked(SQLITE_BATCH_SIZE).forEach { chunk ->
                upsertAll(chunk)
            }
        }
        if (toDeleteIds.isNotEmpty()) {
            toDeleteIds.chunked(SQLITE_BATCH_SIZE).forEach { chunk ->
                deleteMediaStoreItemsByIds(chunk)
            }
        }
    }

    @Query("UPDATE media_items SET isTrashed = :isTrashed, trashedAtMs = :trashedAtMs WHERE id = :id")
    suspend fun setTrashed(id: String, isTrashed: Boolean, trashedAtMs: Long)

    @Query("UPDATE media_items SET isFavorite = :isFavorite WHERE id = :id")
    suspend fun setFavorite(id: String, isFavorite: Boolean)

    @Query("UPDATE media_items SET isFavorite = :isFavorite WHERE id IN (:ids)")
    suspend fun setFavoritesForIds(ids: List<String>, isFavorite: Boolean)

    @Query("UPDATE media_items SET lastPositionMs = :positionMs WHERE id = :id")
    suspend fun updateLastPosition(id: String, positionMs: Long)

    @Query(
        """
        UPDATE media_items
        SET playCount = playCount + 1,
            lastPositionMs = :positionMs,
            lastPlayedAtMs = :playedAtMs
        WHERE id = :id
        """
    )
    suspend fun recordPlay(id: String, positionMs: Long, playedAtMs: Long = System.currentTimeMillis())

    companion object {
        const val SQLITE_BATCH_SIZE = 450
    }
}

data class PlaylistWithCountRow(
    @Embedded val playlist: PlaylistEntity,
    val itemCount: Int,
    val coverUriString: String?,
    val totalDurationMs: Long
)

@Dao
interface PlaylistDao {
    @Query(
        """
        SELECT p.*,
               COUNT(CASE WHEN mAll.isTrashed = 0 THEN 1 END) AS itemCount,
               (SELECT m.artworkUriString
                FROM media_items m
                INNER JOIN playlist_media_cross_ref pm2 ON m.id = pm2.mediaId
                WHERE pm2.playlistId = p.id AND m.isTrashed = 0
                ORDER BY pm2.sortOrder ASC, pm2.addedAtMs DESC
                LIMIT 1) AS coverUriString,
               COALESCE(SUM(CASE WHEN mAll.isTrashed = 0 THEN mAll.durationMs ELSE 0 END), 0) AS totalDurationMs
        FROM playlists p
        LEFT JOIN playlist_media_cross_ref pm ON p.id = pm.playlistId
        LEFT JOIN media_items mAll ON pm.mediaId = mAll.id
        GROUP BY p.id
        ORDER BY p.updatedAtMs DESC, p.createdAtMs DESC
        """
    )
    fun observePlaylistsWithCounts(): Flow<List<PlaylistWithCountRow>>

    @Query(
        """
        SELECT m.* FROM media_items m
        INNER JOIN playlist_media_cross_ref pm ON m.id = pm.mediaId
        WHERE pm.playlistId = :playlistId AND m.isTrashed = 0
        ORDER BY pm.sortOrder ASC, pm.addedAtMs ASC
        """
    )
    fun observeMediaForPlaylist(playlistId: Long): Flow<List<MediaEntity>>

    @Query("SELECT COALESCE(MAX(sortOrder), -1) FROM playlist_media_cross_ref WHERE playlistId = :playlistId")
    suspend fun getMaxSortOrder(playlistId: Long): Int

    @Query("SELECT * FROM playlist_media_cross_ref WHERE playlistId = :playlistId ORDER BY sortOrder ASC, addedAtMs ASC")
    suspend fun getCrossRefsForPlaylist(playlistId: Long): List<PlaylistMediaCrossRef>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun createPlaylist(playlist: PlaylistEntity): Long

    @Query("UPDATE playlists SET name = :newName, updatedAtMs = :updatedAtMs WHERE id = :playlistId")
    suspend fun renamePlaylist(playlistId: Long, newName: String, updatedAtMs: Long = System.currentTimeMillis())

    @Query("UPDATE playlists SET updatedAtMs = :updatedAtMs WHERE id = :playlistId")
    suspend fun touchPlaylist(playlistId: Long, updatedAtMs: Long = System.currentTimeMillis())

    @Query("DELETE FROM playlists WHERE id = :playlistId")
    suspend fun deletePlaylist(playlistId: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addMediaToPlaylist(crossRef: PlaylistMediaCrossRef)

    @Query("UPDATE playlist_media_cross_ref SET sortOrder = :sortOrder WHERE playlistId = :playlistId AND mediaId = :mediaId")
    suspend fun updateTrackSortOrder(playlistId: Long, mediaId: String, sortOrder: Int)

    @Transaction
    suspend fun addMediaAtEnd(playlistId: Long, mediaIds: List<String>) {
        var nextOrder = getMaxSortOrder(playlistId) + 1
        mediaIds.forEach { mediaId ->
            addMediaToPlaylist(
                PlaylistMediaCrossRef(
                    playlistId = playlistId,
                    mediaId = mediaId,
                    sortOrder = nextOrder++
                )
            )
        }
        touchPlaylist(playlistId)
    }

    @Transaction
    suspend fun reorderTrack(playlistId: Long, fromIndex: Int, toIndex: Int) {
        val current = getCrossRefsForPlaylist(playlistId).toMutableList()
        if (fromIndex !in current.indices || toIndex !in current.indices || fromIndex == toIndex) return
        val item = current.removeAt(fromIndex)
        current.add(toIndex, item)
        current.forEachIndexed { idx, ref ->
            updateTrackSortOrder(playlistId, ref.mediaId, idx)
        }
        touchPlaylist(playlistId)
    }

    @Query("DELETE FROM playlist_media_cross_ref WHERE playlistId = :playlistId AND mediaId = :mediaId")
    suspend fun removeMediaFromPlaylist(playlistId: Long, mediaId: String)
}

data class HistoryWithMediaRow(
    val historyId: Long,
    val playedAtMs: Long,
    val positionMs: Long,
    @Embedded val media: MediaEntity
)

@Dao
interface HistoryDao {
    @Query(
        """
        SELECT h.id AS historyId,
               h.playedAtMs AS playedAtMs,
               h.positionMs AS positionMs,
               m.*
        FROM playback_history h
        INNER JOIN media_items m ON h.mediaId = m.id
        WHERE m.isTrashed = 0
        ORDER BY h.playedAtMs DESC
        LIMIT 100
        """
    )
    fun observeRecentHistory(): Flow<List<HistoryWithMediaRow>>

    @Insert
    suspend fun insertHistory(entry: HistoryEntity)

    @Query("DELETE FROM playback_history WHERE mediaId = :mediaId")
    suspend fun deleteEntriesForMedia(mediaId: String)

    @Query("DELETE FROM playback_history")
    suspend fun clearAll()
}

@Dao
interface PlaybackQueueDao {
    @Query("SELECT * FROM playback_queue ORDER BY positionIndex ASC")
    fun observeQueue(): Flow<List<PlaybackQueueEntity>>

    @Query("SELECT * FROM playback_queue ORDER BY positionIndex ASC")
    suspend fun getQueueSnapshot(): List<PlaybackQueueEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entries: List<PlaybackQueueEntity>)

    @Query("DELETE FROM playback_queue")
    suspend fun clearQueue()

    @Transaction
    suspend fun replaceQueue(entries: List<PlaybackQueueEntity>) {
        clearQueue()
        if (entries.isNotEmpty()) {
            insertAll(entries)
        }
    }

    @Query(
        """
        UPDATE playback_queue
        SET externalSubtitleUri = :subtitleUri, externalSubtitleLabel = :subtitleLabel
        WHERE mediaId = :mediaId
        """
    )
    suspend fun updateExternalSubtitle(
        mediaId: String,
        subtitleUri: String?,
        subtitleLabel: String?
    )
}
