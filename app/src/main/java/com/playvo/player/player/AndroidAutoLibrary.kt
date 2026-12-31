package com.playvo.player.player

import android.net.Uri
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.playvo.player.data.local.dao.MediaDao
import com.playvo.player.data.local.dao.PlaylistDao
import com.playvo.player.data.local.entity.MediaEntity
import com.playvo.player.domain.model.AndroidAutoSettings
import com.playvo.player.domain.model.MediaType
import com.playvo.player.domain.repository.PreferencesRepository
import kotlinx.coroutines.flow.first
import java.net.URLDecoder
import java.net.URLEncoder
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AndroidAutoLibrary @Inject constructor(
    private val mediaDao: MediaDao,
    private val playlistDao: PlaylistDao,
    private val preferencesRepository: PreferencesRepository
) {
    companion object {
        const val ROOT_ID = "mediax_auto_root"
        const val NODE_RECENT = "mediax_auto_recent"
        const val NODE_FAVORITES = "mediax_auto_favorites"
        const val NODE_SONGS = "mediax_auto_songs"
        const val NODE_ALBUMS = "mediax_auto_albums"
        const val NODE_ARTISTS = "mediax_auto_artists"
        const val NODE_PLAYLISTS = "mediax_auto_playlists"

        private const val PREFIX_ALBUM = "album:"
        private const val PREFIX_ARTIST = "artist:"
        private const val PREFIX_PLAYLIST = "playlist:"
        private const val PREFIX_TRACK = "track:"
        private val ALLOWED_AUTO_PLAYABLE_SCHEMES = setOf("content", "file", "http", "https")
    }

    suspend fun getSettings(): AndroidAutoSettings =
        preferencesRepository.preferences.first().androidAutoSettings

    fun getRootItem(isRecentRoot: Boolean = false): MediaItem {
        val extras = Bundle().apply {
            putBoolean("android.media.browse.CONTENT_STYLE_SUPPORTED", true)
            putInt("android.media.browse.CONTENT_STYLE_BROWSABLE_HINT", 2)
            putInt("android.media.browse.CONTENT_STYLE_PLAYABLE_HINT", 1)
        }
        val title = if (isRecentRoot) "Resume Listening" else "Playo"
        val metadata = MediaMetadata.Builder()
            .setTitle(title)
            .setIsBrowsable(true)
            .setIsPlayable(false)
            .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)
            .setExtras(extras)
            .build()
        return MediaItem.Builder()
            .setMediaId(if (isRecentRoot) NODE_RECENT else ROOT_ID)
            .setMediaMetadata(metadata)
            .build()
    }

    suspend fun getChildren(parentId: String, page: Int, pageSize: Int): List<MediaItem> {
        val settings = getSettings()
        if (!settings.enabled) return emptyList()

        val allItems = when (parentId) {
            ROOT_ID -> buildRootChildren(settings)
            NODE_RECENT -> if (settings.browseTreeShowRecent) {
                loadSafeAudio().sortedByDescending { it.lastPlayedAtMs.coerceAtLeast(it.dateAddedSec * 1000L) }
                    .take(40)
                    .map { toPlayableAutoItem(it, settings.showArtworkInCar) }
            } else emptyList()

            NODE_FAVORITES -> if (settings.browseTreeShowFavorites) {
                loadSafeAudio().filter { it.isFavorite }
                    .map { toPlayableAutoItem(it, settings.showArtworkInCar) }
            } else emptyList()

            NODE_SONGS -> loadSafeAudio()
                .sortedBy { it.title.lowercase() }
                .map { toPlayableAutoItem(it, settings.showArtworkInCar) }

            NODE_ALBUMS -> loadSafeAudio()
                .groupBy { it.albumId to it.album.ifBlank { "Unknown Album" } }
                .entries
                .sortedBy { it.key.second.lowercase() }
                .map { (albumKey, tracks) ->
                    val art = if (settings.showArtworkInCar) {
                        tracks.firstOrNull { !it.artworkUriString.isNullOrBlank() }?.artworkUriString
                    } else null
                    browsableNode(
                        id = "$PREFIX_ALBUM${albumKey.first}",
                        title = albumKey.second,
                        subtitle = "${tracks.firstOrNull()?.artist?.ifBlank { "Various Artists" } ?: ""} • ${tracks.size} tracks",
                        mediaType = MediaMetadata.MEDIA_TYPE_ALBUM,
                        artworkUri = art
                    )
                }

            NODE_ARTISTS -> loadSafeAudio()
                .groupBy { it.artist.ifBlank { "Unknown Artist" } }
                .entries
                .sortedBy { it.key.lowercase() }
                .map { (artistName, tracks) ->
                    val art = if (settings.showArtworkInCar) {
                        tracks.firstOrNull { !it.artworkUriString.isNullOrBlank() }?.artworkUriString
                    } else null
                    browsableNode(
                        id = "$PREFIX_ARTIST${URLEncoder.encode(artistName, "UTF-8")}",
                        title = artistName,
                        subtitle = "${tracks.size} tracks",
                        mediaType = MediaMetadata.MEDIA_TYPE_ARTIST,
                        artworkUri = art
                    )
                }

            NODE_PLAYLISTS -> if (settings.browseTreeShowPlaylists) {
                playlistDao.observePlaylistsWithCounts().first().map { row ->
                    browsableNode(
                        id = "$PREFIX_PLAYLIST${row.playlist.id}",
                        title = row.playlist.name,
                        subtitle = "${row.itemCount} items",
                        mediaType = MediaMetadata.MEDIA_TYPE_PLAYLIST,
                        artworkUri = if (settings.showArtworkInCar) row.coverUriString else null
                    )
                }
            } else emptyList()

            else -> when {
                parentId.startsWith(PREFIX_ALBUM) -> {
                    val albumId = parentId.removePrefix(PREFIX_ALBUM).toLongOrNull() ?: -1L
                    loadSafeAudio().filter { it.albumId == albumId }
                        .sortedBy { it.title.lowercase() }
                        .map { toPlayableAutoItem(it, settings.showArtworkInCar) }
                }

                parentId.startsWith(PREFIX_ARTIST) -> {
                    val artistName = URLDecoder.decode(parentId.removePrefix(PREFIX_ARTIST), "UTF-8")
                    loadSafeAudio().filter { it.artist.ifBlank { "Unknown Artist" } == artistName }
                        .sortedBy { it.title.lowercase() }
                        .map { toPlayableAutoItem(it, settings.showArtworkInCar) }
                }

                parentId.startsWith(PREFIX_PLAYLIST) -> {
                    val playlistId = parentId.removePrefix(PREFIX_PLAYLIST).toLongOrNull() ?: -1L
                    playlistDao.observeMediaForPlaylist(playlistId).first()
                        .filter { isAutoEligibleAudio(it) }
                        .map { toPlayableAutoItem(it, settings.showArtworkInCar) }
                }

                else -> emptyList()
            }
        }

        return paginate(allItems, page, pageSize)
    }

    suspend fun getItem(mediaId: String): MediaItem? {
        val settings = getSettings()
        if (!settings.enabled) return null
        if (mediaId == ROOT_ID) return getRootItem(false)
        val rawId = mediaId.removePrefix(PREFIX_TRACK)
        val entity = mediaDao.getById(rawId) ?: return null
        if (!isAutoEligibleAudio(entity)) return null
        return toPlayableAutoItem(entity, settings.showArtworkInCar)
    }

    suspend fun search(query: String, page: Int, pageSize: Int): List<MediaItem> {
        val settings = getSettings()
        if (!settings.enabled || !settings.voiceSearchEnabled) return emptyList()
        val trimmed = query.trim()
        if (trimmed.isBlank()) return emptyList()
        val matches = loadSafeAudio().filter { entity ->
            entity.title.contains(trimmed, ignoreCase = true) ||
                entity.artist.contains(trimmed, ignoreCase = true) ||
                entity.album.contains(trimmed, ignoreCase = true) ||
                entity.genre.contains(trimmed, ignoreCase = true)
        }.map { toPlayableAutoItem(it, settings.showArtworkInCar) }
        return paginate(matches, page, pageSize)
    }

    suspend fun resolvePlayableItems(requestedItems: List<MediaItem>): List<MediaItem> {
        val settings = getSettings()
        if (!settings.enabled) return emptyList()
        val resolved = mutableListOf<MediaItem>()
        requestedItems.forEach { req ->
            if (req.localConfiguration != null) {
                val uri = req.localConfiguration?.uri
                val scheme = uri?.scheme?.lowercase().orEmpty()
                val rawUri = uri?.toString()?.lowercase().orEmpty()
                val isVault = req.mediaId.startsWith("vault", ignoreCase = true) ||
                    scheme == "vault" ||
                    rawUri.contains("private_vault") ||
                    rawUri.contains("/files/vault") ||
                    rawUri.contains("/vault/") ||
                    rawUri.endsWith("/vault") ||
                    rawUri.contains("/data/data/") ||
                    rawUri.contains("/data/user/") ||
                    rawUri.endsWith(".mxv") ||
                    rawUri.endsWith(".vault_auth.bin")
                if (!isVault && scheme in ALLOWED_AUTO_PLAYABLE_SCHEMES) {
                    resolved += req
                }
            } else {
                val query = req.requestMetadata.searchQuery
                if (!query.isNullOrBlank()) {
                    val found = search(query, 0, 25)
                    resolved += found
                } else {
                    val rawId = req.mediaId.removePrefix(PREFIX_TRACK)
                    val entity = mediaDao.getById(rawId)
                    if (entity != null && isAutoEligibleAudio(entity)) {
                        resolved += toPlayableAutoItem(entity, settings.showArtworkInCar)
                    }
                }
            }
        }
        return resolved
    }

    private fun buildRootChildren(settings: AndroidAutoSettings): List<MediaItem> {
        val nodes = mutableListOf<MediaItem>()
        if (settings.browseTreeShowRecent) {
            nodes += browsableNode(
                id = NODE_RECENT,
                title = "Recently Played",
                subtitle = "Resume recent audio",
                mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_MIXED
            )
        }
        if (settings.browseTreeShowFavorites) {
            nodes += browsableNode(
                id = NODE_FAVORITES,
                title = "Favorites",
                subtitle = "Liked songs",
                mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_MIXED
            )
        }
        nodes += browsableNode(
            id = NODE_SONGS,
            title = "Songs",
            subtitle = "All audio tracks",
            mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_MIXED
        )
        nodes += browsableNode(
            id = NODE_ALBUMS,
            title = "Albums",
            subtitle = "Browse by album",
            mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_ALBUMS
        )
        nodes += browsableNode(
            id = NODE_ARTISTS,
            title = "Artists",
            subtitle = "Browse by artist",
            mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_ARTISTS
        )
        if (settings.browseTreeShowPlaylists) {
            nodes += browsableNode(
                id = NODE_PLAYLISTS,
                title = "Playlists",
                subtitle = "Your audio playlists",
                mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_PLAYLISTS
            )
        }
        return nodes
    }

    private suspend fun loadSafeAudio(): List<MediaEntity> =
        mediaDao.getAllSnapshot().filter { isAutoEligibleAudio(it) }

    /**
     * Strict Android Auto safety filter:
     * - Audio only (no video distractions while driving)
     * - Never expose Private Vault items
     */
    fun isAutoEligibleAudio(entity: MediaEntity): Boolean {
        if (entity.isTrashed) return false
        if (entity.type != MediaType.AUDIO.name) return false
        if (entity.uriString.startsWith("vault://", ignoreCase = true)) return false
        if (entity.id.startsWith("vault", ignoreCase = true)) return false
        if (entity.folderName.equals("Private Vault", ignoreCase = true)) return false
        return true
    }

    private fun browsableNode(
        id: String,
        title: String,
        subtitle: String,
        mediaType: Int,
        artworkUri: String? = null
    ): MediaItem {
        val meta = MediaMetadata.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setIsBrowsable(true)
            .setIsPlayable(false)
            .setMediaType(mediaType)
            .apply {
                if (!artworkUri.isNullOrBlank()) {
                    setArtworkUri(Uri.parse(artworkUri))
                }
            }
            .build()
        return MediaItem.Builder()
            .setMediaId(id)
            .setMediaMetadata(meta)
            .build()
    }

    private fun toPlayableAutoItem(entity: MediaEntity, showArtwork: Boolean): MediaItem {
        val model = entity.toDomain()
        val base = MediaItemConverter.toMedia3Item(
            if (showArtwork) model else model.copy(artworkUriString = null)
        )
        val meta = base.mediaMetadata.buildUpon()
            .setIsBrowsable(false)
            .setIsPlayable(true)
            .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
            .build()
        return base.buildUpon()
            .setMediaMetadata(meta)
            .build()
    }

    private fun paginate(items: List<MediaItem>, page: Int, pageSize: Int): List<MediaItem> {
        if (pageSize <= 0) return items
        val from = (page.coerceAtLeast(0)) * pageSize
        if (from >= items.size) return emptyList()
        val to = (from + pageSize).coerceAtMost(items.size)
        return items.subList(from, to)
    }
}
