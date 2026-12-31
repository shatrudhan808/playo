package com.playvo.player.ui.navigation

import kotlinx.serialization.Serializable

@Serializable
sealed interface MediaXRoute {
    @Serializable data object Onboarding : MediaXRoute
    @Serializable data object Home : MediaXRoute
    @Serializable data object Videos : MediaXRoute
    @Serializable data object Music : MediaXRoute
    @Serializable data object Folders : MediaXRoute
    @Serializable data object Settings : MediaXRoute
    @Serializable data object Search : MediaXRoute
    @Serializable data object Playlists : MediaXRoute
    @Serializable data object Favorites : MediaXRoute
    @Serializable data object History : MediaXRoute
    @Serializable data object RecycleBin : MediaXRoute
    @Serializable data object Equalizer : MediaXRoute
    @Serializable data object Lyrics : MediaXRoute
    @Serializable data object PlaybackProfiles : MediaXRoute
    @Serializable data class AlbumDetails(val albumId: Long, val albumTitle: String) : MediaXRoute
    @Serializable data class ArtistDetails(val artistName: String) : MediaXRoute
    @Serializable data class GenreDetails(val genreName: String) : MediaXRoute
    @Serializable data class FolderDetails(val folderPath: String, val folderName: String) : MediaXRoute
    @Serializable data class PlaylistDetails(val playlistId: Long, val playlistName: String) : MediaXRoute
    @Serializable data class SmartPlaylistDetails(val smartTypeName: String, val title: String) : MediaXRoute
    @Serializable data object AudioPlayer : MediaXRoute
    @Serializable data object VideoPlayer : MediaXRoute

    // Phase 4: AI Assistant
    @Serializable data object AiAssistantHome : MediaXRoute
    @Serializable data class AiChat(val conversationId: Long = 0L, val mediaId: String? = null) : MediaXRoute
    @Serializable data class AiSummary(val mediaId: String = "") : MediaXRoute

    // Phase 4: Watch & Learn
    @Serializable data class TranscriptViewer(val mediaId: String) : MediaXRoute
    @Serializable data class WatchAndLearnPlayer(val mediaId: String, val initialSeekMs: Long = 0L) : MediaXRoute
    @Serializable data object LearningDashboard : MediaXRoute
    @Serializable data class NotesManager(val mediaId: String? = null) : MediaXRoute
    @Serializable data class Flashcards(val mediaId: String) : MediaXRoute
    @Serializable data class Quiz(val mediaId: String) : MediaXRoute

    // Phase 4: Encrypted Private Vault
    @Serializable data object VaultSetup : MediaXRoute
    @Serializable data object VaultAuth : MediaXRoute
    @Serializable data object VaultHome : MediaXRoute
    @Serializable data class VaultMediaPlayer(val vaultItemId: String) : MediaXRoute

    // Phase 4: Smart Discovery & Storage
    @Serializable data class SmartCollections(val initialTypeName: String = "") : MediaXRoute
    @Serializable data object DuplicateFinder : MediaXRoute
    @Serializable data object StorageAnalyzer : MediaXRoute
    @Serializable data object SmartSearch : MediaXRoute

    // Phase 4: Personalization & Dynamic Theme
    @Serializable data object PersonalizationSettings : MediaXRoute
    @Serializable data object ThemeCustomization : MediaXRoute
    @Serializable data object PlaybackPreferences : MediaXRoute
    @Serializable data object Recommendations : MediaXRoute

    // Phase 5: Connectivity & Ecosystem (17 screens)
    @Serializable data object ConnectedDevices : MediaXRoute
    @Serializable data class CastDevicePicker(val mediaId: String? = null) : MediaXRoute
    @Serializable data object CastSessionPlayer : MediaXRoute
    @Serializable data class DlnaDeviceBrowser(val mediaId: String? = null) : MediaXRoute
    @Serializable data object DlnaRemotePlayer : MediaXRoute
    @Serializable data class AddNasServer(val serverId: String? = null) : MediaXRoute
    @Serializable data class NasServerDetails(val serverId: String) : MediaXRoute
    @Serializable data class SmbFileBrowser(val serverId: String, val shareName: String = "", val remotePath: String = "") : MediaXRoute
    @Serializable data class NetworkMediaPlayer(val streamId: String? = null) : MediaXRoute
    @Serializable data class AddNetworkStream(val prefillUrl: String = "") : MediaXRoute
    @Serializable data object NetworkStreamHistory : MediaXRoute
    @Serializable data object AndroidAutoSettings : MediaXRoute
    @Serializable data object ContinuityDashboard : MediaXRoute
    @Serializable data object AuthorizedDevices : MediaXRoute
    @Serializable data object SyncSettings : MediaXRoute
    @Serializable data object SyncConflictResolution : MediaXRoute
    @Serializable data object ConnectionDiagnostics : MediaXRoute
}
