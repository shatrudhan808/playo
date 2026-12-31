package com.playvo.player.data.repository

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import com.playvo.player.data.local.dao.LearningDao
import com.playvo.player.data.local.dao.MediaDao
import com.playvo.player.data.local.dao.VaultDao
import com.playvo.player.domain.model.DuplicateGroupModel
import com.playvo.player.domain.model.DuplicateScanState
import com.playvo.player.domain.model.FolderStorageModel
import com.playvo.player.domain.model.MediaInsightCardModel
import com.playvo.player.domain.model.MediaItemModel
import com.playvo.player.domain.model.MediaType
import com.playvo.player.domain.model.SearchScopeFilter
import com.playvo.player.domain.model.SmartDiscoveryCollectionType
import com.playvo.player.domain.model.SmartSearchHit
import com.playvo.player.domain.model.StorageAnalyticsModel
import com.playvo.player.domain.repository.PreferencesRepository
import com.playvo.player.domain.repository.SmartDiscoveryRepository
import com.playvo.player.util.TranscriptParser
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SmartDiscoveryRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val mediaDao: MediaDao,
    private val learningDao: LearningDao,
    private val vaultDao: VaultDao,
    private val preferencesRepository: PreferencesRepository
) : SmartDiscoveryRepository {

    private val _duplicateScanState = MutableStateFlow(DuplicateScanState())
    override val duplicateScanState: StateFlow<DuplicateScanState> = _duplicateScanState.asStateFlow()
    private val scanCancelled = AtomicBoolean(false)

    override fun observeCollection(type: SmartDiscoveryCollectionType): Flow<List<MediaItemModel>> =
        combine(
            mediaDao.observeAllMedia(),
            learningDao.observeTranscriptMediaIds(),
            learningDao.observeAllSessions(),
            learningDao.observeAllNotes()
        ) { entities, transcriptIds, sessions, notes ->
            val items = entities.map { it.toDomain() }
            val learningIds = (transcriptIds + sessions.map { it.mediaId } + notes.map { it.mediaId }).toSet()
            filterForCollection(type, items, learningIds)
        }

    override fun observeCollectionCounts(): Flow<Map<SmartDiscoveryCollectionType, Int>> =
        combine(
            mediaDao.observeAllMedia(),
            learningDao.observeTranscriptMediaIds(),
            learningDao.observeAllSessions(),
            learningDao.observeAllNotes()
        ) { entities, transcriptIds, sessions, notes ->
            val items = entities.map { it.toDomain() }
            val learningIds = (transcriptIds + sessions.map { it.mediaId } + notes.map { it.mediaId }).toSet()
            SmartDiscoveryCollectionType.entries.associateWith { type ->
                filterForCollection(type, items, learningIds).size
            }
        }

    override fun observeStorageAnalytics(): Flow<StorageAnalyticsModel> =
        combine(
            mediaDao.observeAllMedia(),
            vaultDao.observeTotalBytes(),
            duplicateScanState
        ) { entities, vaultBytes, dupState ->
            val items = entities.map { it.toDomain() }
            val videoBytes = items.filter { it.type == MediaType.VIDEO }.sumOf { it.sizeBytes }
            val audioBytes = items.filter { it.type == MediaType.AUDIO }.sumOf { it.sizeBytes }
            val otherBytes = items.filter { it.type != MediaType.VIDEO && it.type != MediaType.AUDIO }.sumOf { it.sizeBytes }
            val folderBreakdown = items
                .groupBy { it.folderPath to it.folderName }
                .map { (key, list) ->
                    FolderStorageModel(
                        folderPath = key.first,
                        folderName = key.second,
                        itemCount = list.size,
                        totalBytes = list.sumOf { it.sizeBytes }
                    )
                }
                .sortedByDescending { it.totalBytes }
                .take(12)

            StorageAnalyticsModel(
                totalIndexedBytes = videoBytes + audioBytes + otherBytes,
                videoBytes = videoBytes,
                audioBytes = audioBytes,
                otherBytes = otherBytes,
                vaultBytes = vaultBytes,
                totalItemCount = items.size,
                duplicateBytes = dupState.groups.sumOf { it.reclaimableBytes },
                largestFiles = items.sortedByDescending { it.sizeBytes }.take(15),
                folderBreakdown = folderBreakdown
            )
        }

    override fun observeInsights(): Flow<List<MediaInsightCardModel>> =
        combine(
            mediaDao.observeAllMedia(),
            learningDao.observeAllSessions(),
            learningDao.observeTranscriptMediaIds(),
            preferencesRepository.preferences
        ) { entities, sessions, transcriptIds, prefs ->
            if (!prefs.activityRecommendationsEnabled) {
                return@combine emptyList()
            }
            val items = entities.map { it.toDomain() }
            if (items.isEmpty()) return@combine emptyList()

            val insights = mutableListOf<MediaInsightCardModel>()

            val unfinished = items.filter {
                it.type == MediaType.VIDEO && it.lastPositionMs > 5_000L &&
                    (it.durationMs == 0L || it.lastPositionMs < (it.durationMs * 0.90).toLong())
            }.sortedByDescending { it.lastPlayedAtMs }.take(5)
            if (unfinished.isNotEmpty()) {
                insights.add(
                    MediaInsightCardModel(
                        id = "resume_watching",
                        title = "Continue Unfinished Videos",
                        reason = "Based on saved playback progress in your library",
                        badge = "${unfinished.size} in progress",
                        mediaItems = unfinished
                    )
                )
            }

            val learningMedia = items.filter { it.id in transcriptIds || sessions.any { s -> s.mediaId == it.id && !s.completed } }
                .take(5)
            if (learningMedia.isNotEmpty()) {
                insights.add(
                    MediaInsightCardModel(
                        id = "watch_and_learn",
                        title = "Study Queue",
                        reason = "Media with attached transcripts or active Watch & Learn sessions",
                        badge = "${learningMedia.size} ready",
                        mediaItems = learningMedia
                    )
                )
            }

            val heavyFiles = items.filter { it.sizeBytes >= 100L * 1024L * 1024L }
                .sortedByDescending { it.sizeBytes }.take(5)
            if (heavyFiles.isNotEmpty()) {
                insights.add(
                    MediaInsightCardModel(
                        id = "storage_heaviest",
                        title = "Space Savers",
                        reason = "Largest indexed media files (100 MB+) you may review or archive",
                        badge = "${heavyFiles.size} large files",
                        mediaItems = heavyFiles
                    )
                )
            }

            val topAudio = items.filter { it.type == MediaType.AUDIO && it.playCount > 0 }
                .sortedByDescending { it.playCount }.take(5)
            if (topAudio.isNotEmpty()) {
                insights.add(
                    MediaInsightCardModel(
                        id = "top_rotation",
                        title = "Heavy Rotation",
                        reason = "Ranked strictly from your on-device play count",
                        badge = "Top ${topAudio.size} tracks",
                        mediaItems = topAudio
                    )
                )
            }
            insights
        }

    override fun smartSearch(query: String, scope: SearchScopeFilter): Flow<List<SmartSearchHit>> =
        combine(
            mediaDao.observeAllMedia(),
            learningDao.observeAllNotes()
        ) { entities, notes ->
            val q = query.trim().lowercase()
            val items = entities.map { it.toDomain() }
            val scoped = items.filter { item ->
                when (scope) {
                    SearchScopeFilter.ALL -> true
                    SearchScopeFilter.VIDEOS -> item.type == MediaType.VIDEO
                    SearchScopeFilter.AUDIO -> item.type == MediaType.AUDIO
                    SearchScopeFilter.RECENT -> item.lastPlayedAtMs > 0L
                    SearchScopeFilter.FAVORITES -> item.isFavorite
                    SearchScopeFilter.SHORT -> item.durationMs in 1L..300_000L
                    SearchScopeFilter.LONG -> item.durationMs >= 1_200_000L
                    SearchScopeFilter.TRANSCRIPTS_NOTES -> true
                }
            }

            if (q.isEmpty()) {
                return@combine scoped.take(40).map { SmartSearchHit(it, "Library match (${it.folderName})") }
            }

            val notesByMedia = notes.groupBy { it.mediaId }
            val transcripts = learningDao.getAllTranscriptsSnapshot().associateBy { it.mediaId }

            scoped.mapNotNull { item ->
                val titleHit = item.title.lowercase().contains(q)
                val artistHit = item.artist.lowercase().contains(q)
                val albumHit = item.album.lowercase().contains(q)
                val folderHit = item.folderName.lowercase().contains(q)

                val matchedNote = notesByMedia[item.id]?.firstOrNull {
                    it.title.lowercase().contains(q) ||
                        it.content.lowercase().contains(q) ||
                        it.tagsCsv.lowercase().contains(q)
                }

                val matchedTranscript = transcripts[item.id]?.let { t ->
                    if (t.rawText.lowercase().contains(q)) {
                        TranscriptParser.parse(t.rawText, item.durationMs)
                            .firstOrNull { it.text.lowercase().contains(q) }
                    } else null
                }

                if (scope == SearchScopeFilter.TRANSCRIPTS_NOTES) {
                    when {
                        matchedTranscript != null -> SmartSearchHit(
                            mediaItem = item,
                            matchReason = "Transcript @ ${TranscriptParser.formatTimestamp(matchedTranscript.timestampMs)}: \"${matchedTranscript.text.take(64)}\"",
                            matchedTimestampMs = matchedTranscript.timestampMs
                        )
                        matchedNote != null -> SmartSearchHit(
                            mediaItem = item,
                            matchReason = "Note @ ${TranscriptParser.formatTimestamp(matchedNote.timestampMs)}: ${matchedNote.title}",
                            matchedTimestampMs = matchedNote.timestampMs
                        )
                        else -> null
                    }
                } else {
                    when {
                        titleHit -> SmartSearchHit(item, "Title match")
                        artistHit -> SmartSearchHit(item, "Artist: ${item.artist}")
                        albumHit -> SmartSearchHit(item, "Album: ${item.album}")
                        folderHit -> SmartSearchHit(item, "Folder: ${item.folderName}")
                        matchedTranscript != null -> SmartSearchHit(
                            mediaItem = item,
                            matchReason = "Transcript @ ${TranscriptParser.formatTimestamp(matchedTranscript.timestampMs)}",
                            matchedTimestampMs = matchedTranscript.timestampMs
                        )
                        matchedNote != null -> SmartSearchHit(
                            mediaItem = item,
                            matchReason = "Note @ ${TranscriptParser.formatTimestamp(matchedNote.timestampMs)}: ${matchedNote.title}",
                            matchedTimestampMs = matchedNote.timestampMs
                        )
                        else -> null
                    }
                }
            }
        }

    override suspend fun scanForDuplicates() = withContext(Dispatchers.IO) {
        scanCancelled.set(false)
        _duplicateScanState.value = DuplicateScanState(
            isScanning = true,
            progressFraction = 0.05f,
            statusMessage = "Grouping files by exact byte size..."
        )

        val allItems = mediaDao.getAllSnapshot().map { it.toDomain() }
        // Multi-stage filter: Stage 1 exact size match, Stage 2 duration bucket match
        val stageCandidates = allItems
            .filter { it.sizeBytes > 0L }
            .groupBy { it.sizeBytes }
            .values
            .filter { it.size >= 2 }
            .flatMap { sizeGroup ->
                sizeGroup.groupBy { it.type to (it.durationMs / 1000L) }
                    .values
                    .filter { it.size >= 2 }
            }
            .flatten()

        if (stageCandidates.isEmpty()) {
            _duplicateScanState.value = DuplicateScanState(
                isScanning = false,
                progressFraction = 1f,
                scannedFiles = 0,
                totalCandidates = 0,
                groups = emptyList(),
                statusMessage = "No duplicate files detected."
            )
            return@withContext
        }

        val total = stageCandidates.size
        val byHash = linkedMapOf<String, MutableList<MediaItemModel>>()
        var processed = 0

        for (item in stageCandidates) {
            if (scanCancelled.get()) {
                _duplicateScanState.value = _duplicateScanState.value.copy(
                    isScanning = false,
                    statusMessage = "Duplicate scan cancelled."
                )
                return@withContext
            }

            val hash = computeSha256ForMedia(item.uriString)
            if (hash != null) {
                byHash.getOrPut(hash) { mutableListOf() }.add(item)
            }
            processed++
            _duplicateScanState.value = _duplicateScanState.value.copy(
                isScanning = true,
                progressFraction = (processed.toFloat() / total.toFloat()).coerceIn(0.05f, 0.99f),
                scannedFiles = processed,
                totalCandidates = total,
                statusMessage = "Hashing candidate $processed of $total..."
            )
        }

        val groups = byHash.entries
            .filter { it.value.size >= 2 }
            .map { (sha, groupItems) ->
                DuplicateGroupModel(
                    groupId = sha.take(12),
                    sha256Hex = sha,
                    sizeBytes = groupItems.first().sizeBytes,
                    durationMs = groupItems.first().durationMs,
                    items = groupItems.sortedByDescending { it.dateAddedSec }
                )
            }
            .sortedByDescending { it.reclaimableBytes }

        _duplicateScanState.value = DuplicateScanState(
            isScanning = false,
            progressFraction = 1f,
            scannedFiles = processed,
            totalCandidates = total,
            groups = groups,
            statusMessage = if (groups.isEmpty()) {
                "Verified $processed candidates — no identical SHA-256 duplicates found."
            } else {
                "Found ${groups.size} confirmed duplicate group(s)."
            }
        )
    }

    override fun cancelDuplicateScan() {
        scanCancelled.set(true)
    }

    override suspend fun deleteDuplicateItem(item: MediaItemModel): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val uri = Uri.parse(item.uriString)
            var deleted = false
            if (item.isSafDocument) {
                deleted = runCatching {
                    DocumentsContract.deleteDocument(context.contentResolver, uri)
                }.getOrDefault(false)
            }
            if (!deleted) {
                val rows = runCatching {
                    context.contentResolver.delete(uri, null, null)
                }.getOrDefault(0)
                deleted = rows > 0
            }
            // Remove from index and active duplicate state even if document provider rejected physical unlink,
            // surfacing clear status when physical delete wasn't permitted by scoped storage.
            mediaDao.deleteById(item.id)
            val updatedGroups = _duplicateScanState.value.groups
                .map { grp -> grp.copy(items = grp.items.filterNot { it.id == item.id }) }
                .filter { it.items.size >= 2 }
            _duplicateScanState.value = _duplicateScanState.value.copy(
                groups = updatedGroups,
                statusMessage = if (deleted) {
                    "Deleted ${item.title} from device storage."
                } else {
                    "Removed ${item.title} from duplicate list (scoped storage prevented direct file deletion)."
                }
            )
        }
    }

    private fun computeSha256ForMedia(uriString: String): String? = runCatching {
        val uri = Uri.parse(uriString)
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(8192)
        context.contentResolver.openInputStream(uri)?.use { input ->
            var n: Int
            while (input.read(buffer).also { n = it } > 0) {
                if (scanCancelled.get()) return null
                digest.update(buffer, 0, n)
            }
            digest.digest().joinToString("") { "%02x".format(it) }
        }
    }.getOrNull()

    private fun filterForCollection(
        type: SmartDiscoveryCollectionType,
        items: List<MediaItemModel>,
        learningIds: Set<String>
    ): List<MediaItemModel> = when (type) {
        SmartDiscoveryCollectionType.RECENTLY_ADDED ->
            items.sortedByDescending { it.dateAddedSec }.take(40)
        SmartDiscoveryCollectionType.RECENTLY_PLAYED ->
            items.filter { it.lastPlayedAtMs > 0L }.sortedByDescending { it.lastPlayedAtMs }.take(40)
        SmartDiscoveryCollectionType.MOST_PLAYED ->
            items.filter { it.playCount > 0 }.sortedByDescending { it.playCount }.take(40)
        SmartDiscoveryCollectionType.NEVER_PLAYED ->
            items.filter { it.playCount == 0 && it.lastPlayedAtMs == 0L }.sortedByDescending { it.dateAddedSec }
        SmartDiscoveryCollectionType.LONG_VIDEOS ->
            items.filter { it.type == MediaType.VIDEO && it.durationMs >= 20L * 60_000L }
                .sortedByDescending { it.durationMs }
        SmartDiscoveryCollectionType.SHORT_VIDEOS ->
            items.filter { it.type == MediaType.VIDEO && it.durationMs in 1L until 3L * 60_000L }
                .sortedBy { it.durationMs }
        SmartDiscoveryCollectionType.LARGE_FILES ->
            items.filter { it.sizeBytes >= 100L * 1024L * 1024L }
                .sortedByDescending { it.sizeBytes }
        SmartDiscoveryCollectionType.FAVORITES ->
            items.filter { it.isFavorite }.sortedBy { it.title.lowercase() }
        SmartDiscoveryCollectionType.LEARNING_VIDEOS ->
            items.filter { it.id in learningIds || (it.type == MediaType.VIDEO && it.title.contains("lecture", true)) }
                .sortedByDescending { it.lastPlayedAtMs }
        SmartDiscoveryCollectionType.MUSIC_COLLECTIONS ->
            items.filter { it.type == MediaType.AUDIO }.sortedBy { it.title.lowercase() }
        SmartDiscoveryCollectionType.UNFINISHED_VIDEOS ->
            items.filter {
                it.type == MediaType.VIDEO && it.lastPositionMs > 5_000L &&
                    (it.durationMs == 0L || it.lastPositionMs < (it.durationMs * 0.90).toLong())
            }.sortedByDescending { it.lastPlayedAtMs }
    }
}
