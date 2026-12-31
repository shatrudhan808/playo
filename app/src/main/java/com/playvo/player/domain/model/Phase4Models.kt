package com.playvo.player.domain.model

enum class AiProviderMode(val label: String) {
    AUTO("Auto (Gemini + Local Fallback)"),
    GEMINI_CLOUD("Gemini Cloud (Consent Required)"),
    LOCAL_DETERMINISTIC("On-Device Deterministic Only")
}

enum class AiMessageRole {
    USER,
    ASSISTANT
}

data class AiConversationModel(
    val id: Long = 0L,
    val title: String,
    val linkedMediaId: String? = null,
    val linkedMediaTitle: String? = null,
    val providerMode: AiProviderMode = AiProviderMode.AUTO,
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis()
)

data class AiMessageModel(
    val id: Long = 0L,
    val conversationId: Long,
    val role: AiMessageRole,
    val content: String,
    val contextSourceLabel: String,
    val isError: Boolean = false,
    val timestampMs: Long = System.currentTimeMillis()
)

data class AiMediaContext(
    val mediaItem: MediaItemModel?,
    val playbackPositionMs: Long = 0L,
    val transcriptLines: List<TranscriptLineModel> = emptyList(),
    val bookmarks: List<PlaybackBookmarkModel> = emptyList(),
    val notes: List<LearningNoteModel> = emptyList(),
    val recentMediaTitles: List<String> = emptyList()
) {
    val hasTranscript: Boolean get() = transcriptLines.isNotEmpty()
    val summaryOfSources: String
        get() = buildList {
            if (mediaItem != null) add("Metadata")
            if (transcriptLines.isNotEmpty()) add("Transcript (${transcriptLines.size} lines)")
            if (bookmarks.isNotEmpty()) add("Bookmarks (${bookmarks.size})")
            if (notes.isNotEmpty()) add("Notes (${notes.size})")
            if (recentMediaTitles.isNotEmpty()) add("Watch History")
        }.joinToString(" + ").ifBlank { "Library Context" }
}

data class AiSummaryResult(
    val mediaId: String,
    val headline: String,
    val summary: String,
    val keyPoints: List<String>,
    val topics: List<String>,
    val keywords: List<String>,
    val chapters: List<ChapterMarkerModel>,
    val studyQuestions: List<String>,
    val sourceLabel: String,
    val isCloudAiGenerated: Boolean
)

data class TranscriptLineModel(
    val index: Int,
    val timestampMs: Long,
    val text: String
)

data class TranscriptModel(
    val mediaId: String,
    val rawText: String,
    val lines: List<TranscriptLineModel>,
    val sourceLabel: String,
    val language: String = "en",
    val updatedAtMs: Long = System.currentTimeMillis()
)

data class ChapterMarkerModel(
    val index: Int,
    val title: String,
    val startMs: Long,
    val preview: String
)

data class LearningNoteModel(
    val id: Long = 0L,
    val mediaId: String,
    val mediaTitle: String = "",
    val timestampMs: Long,
    val title: String,
    val content: String,
    val tags: List<String> = emptyList(),
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis()
)

data class FlashcardModel(
    val id: Long = 0L,
    val mediaId: String,
    val front: String,
    val back: String,
    val sourceTimestampMs: Long? = null,
    val isAiGenerated: Boolean = false,
    val mastered: Boolean = false,
    val createdAtMs: Long = System.currentTimeMillis()
)

data class QuizQuestionModel(
    val id: Long = 0L,
    val quizId: Long = 0L,
    val question: String,
    val options: List<String>,
    val correctIndex: Int,
    val explanation: String,
    val timestampMs: Long? = null
)

data class QuizModel(
    val id: Long = 0L,
    val mediaId: String,
    val title: String,
    val isAiGenerated: Boolean = false,
    val lastScore: Int = 0,
    val totalQuestions: Int = 0,
    val questions: List<QuizQuestionModel> = emptyList(),
    val createdAtMs: Long = System.currentTimeMillis()
)

data class LearningSessionModel(
    val id: Long = 0L,
    val mediaId: String,
    val mediaTitle: String = "",
    val durationMs: Long = 0L,
    val watchedMs: Long = 0L,
    val completed: Boolean = false,
    val lastTimestampMs: Long = 0L,
    val dateDayEpoch: Long = 0L,
    val updatedAtMs: Long = System.currentTimeMillis()
)

data class LearningDashboardStats(
    val totalLearningMs: Long = 0L,
    val videosCompleted: Int = 0,
    val videosInProgress: Int = 0,
    val savedNotesCount: Int = 0,
    val bookmarksCount: Int = 0,
    val activeStreakDays: Int = 0,
    val recentSessions: List<LearningSessionModel> = emptyList()
)

// Private Vault Models
enum class VaultMediaType {
    VIDEO, AUDIO, IMAGE
}

enum class VaultLockReason {
    NOT_INITIALIZED, LOCKED_MANUAL, LOCKED_TIMEOUT, LOCKED_BACKGROUND, UNLOCKED
}

data class VaultStatus(
    val isInitialized: Boolean = false,
    val hasPinConfigured: Boolean = false,
    val hasRecoveryConfigured: Boolean = false,
    val biometricSupported: Boolean = false,
    val isUnlocked: Boolean = false,
    val lockReason: VaultLockReason = VaultLockReason.NOT_INITIALIZED,
    val itemCount: Int = 0,
    val totalEncryptedBytes: Long = 0L
)

data class VaultItemModel(
    val id: String,
    val displayName: String,
    val originalMimeType: String,
    val mediaType: VaultMediaType,
    val sizeBytes: Long,
    val durationMs: Long,
    val encryptedFilePath: String,
    val sha256Hex: String,
    val importedAtMs: Long,
    val lastAccessedAtMs: Long
)

data class VaultImportProgress(
    val inProgress: Boolean = false,
    val fileName: String = "",
    val fraction: Float = 0f,
    val statusMessage: String = ""
)

// Smart Discovery Models
enum class SmartDiscoveryCollectionType(val title: String, val subtitle: String) {
    RECENTLY_ADDED("Recently Added", "Newest media indexed on this device"),
    RECENTLY_PLAYED("Recently Played", "Last opened videos and music"),
    MOST_PLAYED("Most Played", "Your highest rotation items"),
    NEVER_PLAYED("Never Played", "Fresh content waiting for playback"),
    LONG_VIDEOS("Long Videos", "Features, lectures & sessions 20+ mins"),
    SHORT_VIDEOS("Short Clips", "Quick videos under 3 minutes"),
    LARGE_FILES("Large Files", "High-bitrate media 100 MB or larger"),
    FAVORITES("Favorites", "Hearted videos and tracks"),
    LEARNING_VIDEOS("Learning Videos", "Videos with transcripts, notes or sessions"),
    MUSIC_COLLECTIONS("Music Collections", "All indexed audio tracks"),
    UNFINISHED_VIDEOS("Unfinished Videos", "Started videos with saved resume points")
}

data class DuplicateGroupModel(
    val groupId: String,
    val sha256Hex: String,
    val sizeBytes: Long,
    val durationMs: Long,
    val items: List<MediaItemModel>
) {
    val reclaimableBytes: Long get() = if (items.size > 1) sizeBytes * (items.size - 1) else 0L
}

data class DuplicateScanState(
    val isScanning: Boolean = false,
    val progressFraction: Float = 0f,
    val scannedFiles: Int = 0,
    val totalCandidates: Int = 0,
    val groups: List<DuplicateGroupModel> = emptyList(),
    val statusMessage: String? = null
)

data class FolderStorageModel(
    val folderPath: String,
    val folderName: String,
    val itemCount: Int,
    val totalBytes: Long
)

data class StorageAnalyticsModel(
    val totalIndexedBytes: Long = 0L,
    val videoBytes: Long = 0L,
    val audioBytes: Long = 0L,
    val otherBytes: Long = 0L,
    val vaultBytes: Long = 0L,
    val totalItemCount: Int = 0,
    val duplicateBytes: Long = 0L,
    val largestFiles: List<MediaItemModel> = emptyList(),
    val folderBreakdown: List<FolderStorageModel> = emptyList()
)

data class MediaInsightCardModel(
    val id: String,
    val title: String,
    val reason: String,
    val badge: String,
    val mediaItems: List<MediaItemModel>
)

enum class SearchScopeFilter(val label: String) {
    ALL("All"),
    VIDEOS("Videos"),
    AUDIO("Audio"),
    RECENT("Recent"),
    FAVORITES("Favorites"),
    SHORT("Under 5m"),
    LONG("20m+"),
    TRANSCRIPTS_NOTES("Notes & Captions")
}

data class SmartSearchHit(
    val mediaItem: MediaItemModel,
    val matchReason: String,
    val matchedTimestampMs: Long? = null
)

// Personalization & Theme Models
enum class ThemeAccentPreset(val label: String, val primaryArgb: Long, val secondaryArgb: Long) {
    ACID_LIME("Acid Lime", 0xFFB8FF4A, 0xFF38BDF8),
    ELECTRIC_INDIGO("Hyper Cyan", 0xFF22D3EE, 0xFF7DD3FC),
    CRIMSON_ROSE("Sunset Coral", 0xFFFF6B57, 0xFFFFB088),
    EMERALD_PULSE("Mint Pulse", 0xFF34E89E, 0xFF96F7C8),
    AMBER_GOLD("Solar Amber", 0xFFFFBE3B, 0xFFFFE082),
    SIGNATURE_PURPLE("Ultra Violet", 0xFF9B6DFF, 0xFFC5A9FF),
    CUSTOM("Custom Accent", 0xFFB8FF4A, 0xFF38BDF8)
}

enum class AppThemeMode(val label: String) {
    DARK("Dark"),
    LIGHT("Light"),
    SYSTEM("System")
}

enum class UiDensityMode(val label: String) {
    BALANCED("Balanced"),
    COMPACT("Compact")
}

data class ThemePersonalizationConfig(
    val accentPreset: ThemeAccentPreset = ThemeAccentPreset.ACID_LIME,
    val customAccentArgb: Long = 0xFFB8FF4A,
    val useDynamicColor: Boolean = false,
    val reducedMotion: Boolean = false,
    val fontScaleMultiplier: Float = 1.0f,
    val densityMode: UiDensityMode = UiDensityMode.BALANCED,
    val themeMode: AppThemeMode = AppThemeMode.DARK
)

data class PersonalizationProfileModel(
    val id: Long = 0L,
    val name: String,
    val accentPreset: ThemeAccentPreset = ThemeAccentPreset.ACID_LIME,
    val customAccentArgb: Long = 0xFFB8FF4A,
    val useDynamicColor: Boolean = false,
    val densityMode: UiDensityMode = UiDensityMode.BALANCED,
    val fontScaleMultiplier: Float = 1.0f,
    val reducedMotion: Boolean = false,
    val defaultVideoSpeed: Float = 1.0f,
    val defaultAspectRatio: VideoAspectRatio = VideoAspectRatio.FIT,
    val autoNextEnabled: Boolean = true,
    val seekIntervalSec: Int = 10,
    val subtitleLanguage: String = "en",
    val preferredAudioLanguage: String = "",
    val isBuiltIn: Boolean = false
)

data class RecommendationItemModel(
    val mediaItem: MediaItemModel,
    val explanation: String,
    val score: Float
)
