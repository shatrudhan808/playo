package com.playvo.player.continuity

import android.app.Activity
import android.content.Context
import com.playvo.player.connectivity.NetworkInterfaceHelper
import com.playvo.player.data.local.PreferencesDataStore
import com.playvo.player.data.local.dao.ConnectivityDao
import com.playvo.player.data.local.dao.ContinuityDao
import com.playvo.player.data.local.dao.LearningDao
import com.playvo.player.data.local.dao.MediaDao
import com.playvo.player.data.local.dao.PlaybackBookmarkDao
import com.playvo.player.data.local.dao.PlaylistDao
import com.playvo.player.data.local.entity.DeviceRegistrationEntity
import com.playvo.player.data.local.entity.PlaybackSyncEntity
import com.playvo.player.data.local.entity.SyncConflictEntity
import com.playvo.player.data.local.entity.SyncOperationEntity
import com.playvo.player.domain.model.ConflictPolicy
import com.playvo.player.domain.model.ContinuityAccountState
import com.playvo.player.domain.model.ContinuityDeviceModel
import com.playvo.player.domain.model.ContinuityPrefsModel
import com.playvo.player.domain.model.MediaItemModel
import com.playvo.player.domain.model.MediaType
import com.playvo.player.domain.model.NetworkDiagnosticsSnapshot
import com.playvo.player.domain.model.PendingSyncOperationModel
import com.playvo.player.domain.model.PlaybackSyncSummary
import com.playvo.player.domain.model.SyncConflictModel
import com.playvo.player.domain.model.SyncConflictStatus
import com.playvo.player.domain.model.SyncEntityType
import com.playvo.player.domain.repository.CastRepository
import com.playvo.player.domain.repository.ContinuityRepository
import com.playvo.player.domain.repository.DlnaRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONObject
import com.google.firebase.Timestamp
import com.playvo.player.core.ops.AppTelemetry
import com.playvo.player.core.ops.RemoteFeatureFlags
import java.util.Date
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

@Singleton
class ContinuityRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val authManager: ContinuityAuthManager,
    private val firestoreDataSource: FirestoreContinuityDataSource,
    private val identityMatcher: MediaIdentityMatcher,
    private val continuityDao: ContinuityDao,
    private val connectivityDao: ConnectivityDao,
    private val mediaDao: MediaDao,
    private val playlistDao: PlaylistDao,
    private val bookmarkDao: PlaybackBookmarkDao,
    private val learningDao: LearningDao,
    private val preferencesDataStore: PreferencesDataStore,
    private val networkInterfaceHelper: NetworkInterfaceHelper,
    private val castRepository: CastRepository,
    private val dlnaRepository: DlnaRepository,
    private val featureFlags: RemoteFeatureFlags = RemoteFeatureFlags(),
    private val telemetry: AppTelemetry = AppTelemetry()
) : ContinuityRepository {

    override val accountState: StateFlow<ContinuityAccountState> = authManager.accountState

    override fun observeDevices(): Flow<List<ContinuityDeviceModel>> =
        continuityDao.observeDevices().map { rows ->
            rows.map {
                ContinuityDeviceModel(
                    deviceId = it.deviceId,
                    deviceName = it.deviceName,
                    platform = it.platform,
                    appVersion = it.appVersion,
                    capabilities = it.capabilitiesCsv.split(',').map { c -> c.trim() }.filter { c -> c.isNotEmpty() },
                    status = it.status,
                    lastSeenMs = it.lastSeenAtMs,
                    isCurrentDevice = it.isCurrentDevice
                )
            }
        }

    override fun observePlaybackSyncRecords(): Flow<List<PlaybackSyncSummary>> =
        continuityDao.observePlaybackSyncRecords().map { rows ->
            rows.map {
                PlaybackSyncSummary(
                    mediaFingerprint = it.mediaFingerprint,
                    title = it.title,
                    artist = it.artist,
                    mediaType = if (it.mediaType == MediaType.VIDEO.name) MediaType.VIDEO else MediaType.AUDIO,
                    positionMs = it.positionMs,
                    durationMs = it.durationMs,
                    completed = it.completed,
                    sourceDeviceName = it.sourceDeviceName,
                    updatedAtMs = it.updatedAtMs,
                    matchedLocalMediaId = it.matchedLocalMediaId
                )
            }
        }

    override fun observeOpenConflicts(): Flow<List<SyncConflictModel>> =
        continuityDao.observeOpenConflicts().map { rows ->
            rows.map {
                SyncConflictModel(
                    id = it.id,
                    entityType = enumValues<SyncEntityType>().firstOrNull { t -> t.name == it.entityType }
                        ?: SyncEntityType.PLAYBACK,
                    entityKey = it.entityKey,
                    mediaTitle = it.mediaTitle,
                    localSummary = it.localSummary,
                    remoteSummary = it.remoteSummary,
                    localPositionMs = it.localPositionMs,
                    remotePositionMs = it.remotePositionMs,
                    status = enumValues<SyncConflictStatus>().firstOrNull { s -> s.name == it.status }
                        ?: SyncConflictStatus.OPEN,
                    sourceDeviceId = it.sourceDeviceId,
                    updatedAtMs = it.updatedAtMs
                )
            }
        }

    override fun observePendingOperations(): Flow<List<PendingSyncOperationModel>> =
        continuityDao.observePendingOperations().map { rows ->
            rows.map {
                PendingSyncOperationModel(
                    id = it.id,
                    entityType = enumValues<SyncEntityType>().firstOrNull { t -> t.name == it.entityType }
                        ?: SyncEntityType.PLAYBACK,
                    entityKey = it.entityKey,
                    operation = it.operation,
                    retryCount = it.retryCount,
                    lastError = it.lastError,
                    createdAtMs = it.createdAtMs
                )
            }
        }

    override fun observeContinuityPrefs(): Flow<ContinuityPrefsModel> =
        preferencesDataStore.preferencesFlow.map { prefs ->
            ContinuityPrefsModel(
                syncPositions = prefs.continuitySyncPositions,
                syncPlaylists = prefs.continuitySyncPlaylists,
                syncBookmarks = prefs.continuitySyncBookmarks,
                syncNotes = prefs.continuitySyncNotes,
                syncPreferences = prefs.continuitySyncPreferences,
                conflictPolicy = prefs.continuityConflictPolicy,
                wifiOnly = prefs.continuityWifiOnly,
                lastSyncedAtMs = prefs.continuityLastSyncedAtMs
            )
        }

    override suspend fun tryAutoSignIn(): Result<ContinuityAccountState> {
        val result = authManager.tryAutoSignIn()
        if (result.isSuccess && accountState.value.isSignedIn) {
            registerOrHeartbeatCurrentDevice()
        }
        return result
    }

    override suspend fun signInWithGoogle(activity: Activity): Result<ContinuityAccountState> {
        val result = authManager.signInWithGoogle(activity)
        if (result.isSuccess && accountState.value.isSignedIn) {
            registerOrHeartbeatCurrentDevice()
            syncNow()
        }
        return result
    }

    override suspend fun signOut() {
        authManager.signOut()
        withContext(Dispatchers.IO) {
            continuityDao.clearDevices()
            continuityDao.clearPlaybackSyncCache()
            continuityDao.clearConflicts()
            continuityDao.clearOperations()
        }
    }

    override suspend fun deleteAccountData(): Result<Unit> = withContext(Dispatchers.IO) {
        val uid = authManager.currentUserId()
            ?: return@withContext Result.failure(IllegalStateException("Sign in with Google before deleting your account and cloud data."))
        val dataRes = firestoreDataSource.deleteAllUserContinuityData(uid)
        continuityDao.clearDevices()
        continuityDao.clearPlaybackSyncCache()
        continuityDao.clearConflicts()
        continuityDao.clearOperations()
        preferencesDataStore.updateContinuitySyncOptions(lastSyncedAtMs = 0L)
        if (dataRes.isFailure) {
            return@withContext dataRes
        }
        val authRes = authManager.deleteCurrentUserAccount()
        if (authRes.isFailure) {
            val err = authRes.exceptionOrNull()
            val needsReauth = err?.message?.contains("recent", ignoreCase = true) == true ||
                err?.javaClass?.simpleName == "FirebaseAuthRecentLoginRequiredException"
            val msg = if (needsReauth) {
                "Cloud data deleted. Sign out and sign back in with Google once, then tap Delete Account again to finish removing your login."
            } else {
                "Cloud data deleted, but account removal could not complete right now. Please sign in again and retry."
            }
            return@withContext Result.failure(IllegalStateException(msg))
        }
        Result.success(Unit)
    }

    override suspend fun registerOrHeartbeatCurrentDevice(customName: String?): Result<ContinuityDeviceModel> =
        withContext(Dispatchers.IO) {
            val deviceId = preferencesDataStore.getOrCreateContinuityDeviceId()
            if (!customName.isNullOrBlank()) {
                preferencesDataStore.setContinuityDeviceName(customName)
            }
            val prefs = preferencesDataStore.preferencesFlow.first()
            val name = (customName?.trim()?.takeIf { it.isNotBlank() } ?: prefs.continuityDeviceName)
                .ifBlank { ContinuitySyncWorker.defaultDeviceName() }
            val capabilities = listOf("CAST", "DLNA", "SMB", "STREAM", "AUTO", "CONTINUITY")
            val appVersion = runCatching {
                context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "1.0"
            }.getOrDefault("1.0")

            val localModel = ContinuityDeviceModel(
                deviceId = deviceId,
                deviceName = name,
                platform = "ANDROID",
                appVersion = appVersion,
                capabilities = capabilities,
                status = "ACTIVE",
                lastSeenMs = System.currentTimeMillis(),
                isCurrentDevice = true
            )
            continuityDao.upsertDevice(
                DeviceRegistrationEntity(
                    deviceId = localModel.deviceId,
                    deviceName = localModel.deviceName,
                    platform = localModel.platform,
                    appVersion = localModel.appVersion,
                    capabilitiesCsv = capabilities.joinToString(","),
                    status = localModel.status,
                    lastSeenAtMs = localModel.lastSeenMs,
                    isCurrentDevice = true
                )
            )

            val uid = authManager.currentUserId() ?: return@withContext Result.success(localModel)
            val remoteRes = firestoreDataSource.upsertDevice(
                uid = uid,
                deviceId = deviceId,
                deviceName = name,
                appVersion = appVersion,
                capabilities = capabilities,
                status = "ACTIVE"
            )
            if (remoteRes.isFailure) {
                return@withContext Result.failure(remoteRes.exceptionOrNull() ?: IllegalStateException("Device registration failed"))
            }
            Result.success(localModel)
        }

    override suspend fun renameDevice(deviceId: String, newName: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            val clean = newName.trim().take(64)
            if (clean.isBlank()) return@withContext Result.failure(IllegalArgumentException("Device name cannot be empty."))
            val myId = preferencesDataStore.getOrCreateContinuityDeviceId()
            if (deviceId == myId) {
                preferencesDataStore.setContinuityDeviceName(clean)
            }
            val existing = continuityDao.getDeviceById(deviceId)
            if (existing != null) {
                continuityDao.upsertDevice(existing.copy(deviceName = clean, lastSeenAtMs = System.currentTimeMillis()))
            }
            val uid = authManager.currentUserId()
                ?: return@withContext Result.failure(IllegalStateException("Google Sign-In required."))
            val caps = existing?.capabilitiesCsv?.split(',')?.filter { it.isNotBlank() }.orEmpty()
                .ifEmpty { listOf("CONTINUITY") }
            firestoreDataSource.upsertDevice(
                uid = uid,
                deviceId = deviceId,
                deviceName = clean,
                appVersion = existing?.appVersion ?: "1.0",
                capabilities = caps,
                status = existing?.status ?: "ACTIVE"
            )
        }

    override suspend fun revokeDevice(deviceId: String): Result<Unit> = withContext(Dispatchers.IO) {
        val uid = authManager.currentUserId()
            ?: return@withContext Result.failure(IllegalStateException("Google Sign-In required."))
        val existing = continuityDao.getDeviceById(deviceId)
        val res = firestoreDataSource.upsertDevice(
            uid = uid,
            deviceId = deviceId,
            deviceName = existing?.deviceName ?: "Revoked Device",
            appVersion = existing?.appVersion ?: "1.0",
            capabilities = existing?.capabilitiesCsv?.split(',')?.filter { it.isNotBlank() }.orEmpty(),
            status = "REVOKED"
        )
        if (res.isSuccess && existing != null) {
            continuityDao.upsertDevice(existing.copy(status = "REVOKED"))
        }
        res
    }

    override suspend fun syncNow(): Result<Int> = withContext(Dispatchers.IO) {
        val startedAtMs = System.currentTimeMillis()
        if (!featureFlags.current.continuitySyncEnabled) {
            telemetry.logEvent("continuity_sync_skipped_killswitch")
            return@withContext Result.failure(IllegalStateException("Cloud continuity sync is temporarily paused."))
        }
        val uid = authManager.currentUserId()
            ?: return@withContext Result.failure(IllegalStateException("Sign in with Google to sync continuity data."))
        val prefs = preferencesDataStore.preferencesFlow.first()
        if (prefs.continuityWifiOnly && !networkInterfaceHelper.isWifiConnected() && networkInterfaceHelper.hasActiveNetwork()) {
            ContinuitySyncWorker.schedule(context, wifiOnly = true)
            return@withContext Result.failure(IllegalStateException("Waiting for Wi-Fi (Wi-Fi-only continuity enabled)."))
        }

        val myDeviceId = preferencesDataStore.getOrCreateContinuityDeviceId()
        val myDeviceName = prefs.continuityDeviceName.ifBlank { ContinuitySyncWorker.defaultDeviceName() }
        // 60-second clock-skew safety overlap for delta sync cursor.
        val deltaCursor = if (prefs.continuityLastSyncedAtMs > 60_000L) {
            Timestamp(Date(prefs.continuityLastSyncedAtMs - 60_000L))
        } else {
            null
        }
        val pageLimit = featureFlags.current.maxSyncPageSize.toLong()

        // 1. Heartbeat this device and refresh device roster
        registerOrHeartbeatCurrentDevice()
        firestoreDataSource.listDevices(uid, limit = pageLimit).getOrNull()?.let { remoteDevices ->
            continuityDao.upsertDevices(
                remoteDevices.map { d ->
                    DeviceRegistrationEntity(
                        deviceId = d.deviceId,
                        deviceName = d.deviceName,
                        platform = d.platform,
                        appVersion = d.appVersion,
                        capabilitiesCsv = d.capabilities.joinToString(","),
                        status = d.status,
                        lastSeenAtMs = d.lastSeenAt?.toDate()?.time ?: System.currentTimeMillis(),
                        isCurrentDevice = d.deviceId == myDeviceId
                    )
                }
            )
        }

        var syncedCount = 0

        // 2. Flush queued offline operations first
        val now = System.currentTimeMillis()
        val dueOps = continuityDao.getDueOperations(now)
        for (op in dueOps) {
            val opRes = executeQueuedOperation(uid, op, myDeviceId, myDeviceName)
            if (opRes.isSuccess) {
                continuityDao.deleteOperation(op.id)
                syncedCount++
            } else {
                val nextRetry = op.retryCount + 1
                val delayMs = ContinuitySyncWorker.nextBackoffMs(nextRetry)
                continuityDao.updateOperationBackoff(
                    id = op.id,
                    retryCount = nextRetry,
                    nextAttemptAtMs = now + delayMs,
                    lastError = opRes.exceptionOrNull()?.localizedMessage ?: "Sync error"
                )
            }
        }

        // 3. Reconcile playback positions if opted in
        val localLibrary = mediaDao.getAllSnapshot().map { it.toDomain() }
        if (prefs.continuitySyncPositions) {
            val remoteRecords = firestoreDataSource.listPlaybackSync(
                uid = uid,
                updatedAfter = deltaCursor,
                limit = pageLimit
            ).getOrNull().orEmpty()
            telemetry.recordMetric(
                name = "continuity_pull",
                durationMs = System.currentTimeMillis() - startedAtMs,
                extra = mapOf("records" to remoteRecords.size.toString(), "delta" to (deltaCursor != null).toString())
            )
            val cacheEntities = mutableListOf<PlaybackSyncEntity>()
            for (remote in remoteRecords) {
                val matchedLocal = identityMatcher.findBestLocalMatch(
                    fingerprint = remote.mediaFingerprint,
                    title = remote.title,
                    artist = remote.artist,
                    album = remote.album,
                    durationMs = remote.durationMs,
                    localLibrary = localLibrary
                )
                val remoteUpdatedMs = remote.updatedAt?.toDate()?.time ?: System.currentTimeMillis()
                cacheEntities += PlaybackSyncEntity(
                    mediaFingerprint = remote.mediaFingerprint,
                    title = remote.title,
                    artist = remote.artist,
                    album = remote.album,
                    mediaType = remote.mediaType,
                    durationMs = remote.durationMs,
                    positionMs = remote.positionMs,
                    completed = remote.completed,
                    sourceDeviceId = remote.sourceDeviceId,
                    sourceDeviceName = remote.sourceDeviceName,
                    syncVersion = remote.syncVersion,
                    updatedAtMs = remoteUpdatedMs,
                    matchedLocalMediaId = matchedLocal?.id
                )

                if (matchedLocal != null && remote.sourceDeviceId != myDeviceId) {
                    val localPos = matchedLocal.lastPositionMs
                    val divergence = abs(localPos - remote.positionMs)
                    if (divergence > 15_000L && localPos > 3_000L && remote.positionMs > 3_000L) {
                        when (prefs.continuityConflictPolicy) {
                            ConflictPolicy.PREFER_CLOUD -> {
                                mediaDao.updateLastPosition(matchedLocal.id, remote.positionMs)
                            }
                            ConflictPolicy.PREFER_LOCAL -> {
                                queuePlaybackPositionSync(matchedLocal, localPos, false)
                            }
                            ConflictPolicy.KEEP_LATEST -> {
                                val localTs = matchedLocal.lastPlayedAtMs
                                if (remoteUpdatedMs >= localTs) {
                                    mediaDao.updateLastPosition(matchedLocal.id, remote.positionMs)
                                } else {
                                    queuePlaybackPositionSync(matchedLocal, localPos, false)
                                }
                            }
                            ConflictPolicy.ASK_USER -> {
                                val conflictId = "cf_${remote.mediaFingerprint}"
                                val localMin = formatMsShort(localPos)
                                val remoteMin = formatMsShort(remote.positionMs)
                                continuityDao.upsertConflict(
                                    SyncConflictEntity(
                                        id = conflictId,
                                        entityType = SyncEntityType.PLAYBACK.name,
                                        entityKey = remote.mediaFingerprint,
                                        mediaTitle = matchedLocal.title,
                                        localSummary = "This device at $localMin",
                                        remoteSummary = "${remote.sourceDeviceName} at $remoteMin",
                                        localPositionMs = localPos,
                                        remotePositionMs = remote.positionMs,
                                        status = SyncConflictStatus.OPEN.name,
                                        sourceDeviceId = remote.sourceDeviceId,
                                        updatedAtMs = remoteUpdatedMs
                                    )
                                )
                                firestoreDataSource.upsertSyncConflict(
                                    uid = uid,
                                    conflictId = conflictId,
                                    entityType = SyncEntityType.PLAYBACK.name,
                                    entityKey = remote.mediaFingerprint,
                                    mediaTitle = matchedLocal.title,
                                    localSummary = "This device at $localMin",
                                    remoteSummary = "${remote.sourceDeviceName} at $remoteMin",
                                    localPositionMs = localPos,
                                    remotePositionMs = remote.positionMs,
                                    status = SyncConflictStatus.OPEN.name,
                                    sourceDeviceId = myDeviceId
                                )
                            }
                        }
                    } else if (localPos < 3_000L && remote.positionMs >= 3_000L) {
                        mediaDao.updateLastPosition(matchedLocal.id, remote.positionMs)
                    }
                }
            }
            if (cacheEntities.isNotEmpty()) {
                continuityDao.upsertPlaybackSyncRecords(cacheEntities)
                syncedCount += cacheEntities.size
            }
        }

        // 4. Sync opted-in playlists, bookmarks, notes, preferences
        if (prefs.continuitySyncPlaylists) {
            val playlists = playlistDao.observePlaylistsWithCounts().first()
            playlists.forEach { row ->
                val refs = playlistDao.getCrossRefsForPlaylist(row.playlist.id)
                val fingerprints = refs.mapNotNull { ref ->
                    localLibrary.firstOrNull { it.id == ref.mediaId }?.takeIf { identityMatcher.isEligibleForContinuity(it) }
                }.map { identityMatcher.computeFingerprint(it) }
                val res = firestoreDataSource.upsertSharedPlaylist(
                    uid = uid,
                    playlistDocId = "pl_${row.playlist.id}",
                    name = row.playlist.name,
                    description = row.playlist.description,
                    itemFingerprints = fingerprints,
                    sourceDeviceId = myDeviceId,
                    syncVersion = 1
                )
                if (res.isSuccess) syncedCount++
            }
        }

        if (prefs.continuitySyncBookmarks) {
            val bookmarks = bookmarkDao.observeAllBookmarks().first()
            bookmarks.take(40).forEach { bm ->
                val media = localLibrary.firstOrNull { it.id == bm.mediaId }
                if (media != null && identityMatcher.isEligibleForContinuity(media)) {
                    val fp = identityMatcher.computeFingerprint(media)
                    val res = firestoreDataSource.upsertSharedBookmark(
                        uid = uid,
                        bookmarkDocId = "bm_${bm.id}",
                        mediaFingerprint = fp,
                        mediaTitle = media.title,
                        timestampMs = bm.timestampMs,
                        title = bm.title,
                        notes = bm.notes,
                        sourceDeviceId = myDeviceId
                    )
                    if (res.isSuccess) syncedCount++
                }
            }
        }

        if (prefs.continuitySyncNotes) {
            val notes = learningDao.observeAllNotes().first()
            notes.take(40).forEach { note ->
                val media = localLibrary.firstOrNull { it.id == note.mediaId }
                if (media != null && identityMatcher.isEligibleForContinuity(media)) {
                    val fp = identityMatcher.computeFingerprint(media)
                    val tags = note.tagsCsv.split(',').map { it.trim() }.filter { it.isNotBlank() }
                    val res = firestoreDataSource.upsertSharedNote(
                        uid = uid,
                        noteDocId = "nt_${note.id}",
                        mediaFingerprint = fp,
                        mediaTitle = media.title,
                        timestampMs = note.timestampMs,
                        title = note.title,
                        content = note.content,
                        tags = tags,
                        sourceDeviceId = myDeviceId
                    )
                    if (res.isSuccess) syncedCount++
                }
            }
        }

        if (prefs.continuitySyncPreferences) {
            val res = firestoreDataSource.upsertContinuityPrefs(
                uid = uid,
                prefs = FirestoreContinuityPrefsRecord(
                    userId = uid,
                    syncPositions = prefs.continuitySyncPositions,
                    syncPlaylists = prefs.continuitySyncPlaylists,
                    syncBookmarks = prefs.continuitySyncBookmarks,
                    syncNotes = prefs.continuitySyncNotes,
                    syncPreferences = prefs.continuitySyncPreferences,
                    conflictPolicy = prefs.continuityConflictPolicy.name,
                    wifiOnly = prefs.continuityWifiOnly,
                    preferredAudioLang = prefs.preferredAudioLanguage,
                    preferredSubtitleLang = prefs.preferredSubtitleLanguage,
                    defaultPlaybackSpeed = prefs.defaultPlaybackSpeed.toDouble()
                )
            )
            if (res.isSuccess) syncedCount++
        }

        preferencesDataStore.updateContinuitySyncOptions(lastSyncedAtMs = System.currentTimeMillis())
        Result.success(syncedCount)
    }

    override suspend fun queuePlaybackPositionSync(item: MediaItemModel, positionMs: Long, completed: Boolean) {
        withContext(Dispatchers.IO) {
            if (!identityMatcher.isEligibleForContinuity(item)) return@withContext
            val prefs = preferencesDataStore.preferencesFlow.first()
            if (!prefs.continuitySyncPositions) return@withContext

            val fingerprint = identityMatcher.computeFingerprint(item)
            val deviceId = preferencesDataStore.getOrCreateContinuityDeviceId()
            val deviceName = prefs.continuityDeviceName.ifBlank { ContinuitySyncWorker.defaultDeviceName() }
            val existingCache = continuityDao.getPlaybackSyncRecord(fingerprint)
            val nextVersion = (existingCache?.syncVersion ?: 0) + 1
            val cleanPos = if (completed) 0L else positionMs.coerceAtLeast(0L)

            continuityDao.upsertPlaybackSyncRecord(
                PlaybackSyncEntity(
                    mediaFingerprint = fingerprint,
                    title = item.title.take(200),
                    artist = item.artist.take(120),
                    album = item.album.take(120),
                    mediaType = identityMatcher.safeMediaTypeName(item.type),
                    durationMs = item.durationMs.coerceAtLeast(0L),
                    positionMs = cleanPos,
                    completed = completed,
                    sourceDeviceId = deviceId,
                    sourceDeviceName = deviceName,
                    syncVersion = nextVersion,
                    updatedAtMs = System.currentTimeMillis(),
                    matchedLocalMediaId = item.id
                )
            )

            val uid = authManager.currentUserId() ?: return@withContext
            val record = FirestorePlaybackSyncRecord(
                userId = uid,
                mediaFingerprint = fingerprint,
                title = item.title.take(200),
                artist = item.artist.take(120),
                album = item.album.take(120),
                mediaType = identityMatcher.safeMediaTypeName(item.type),
                durationMs = item.durationMs.coerceAtLeast(0L),
                positionMs = cleanPos,
                completed = completed,
                sourceDeviceId = deviceId,
                sourceDeviceName = deviceName,
                syncVersion = nextVersion
            )

            val canSendNow = !prefs.continuityWifiOnly || networkInterfaceHelper.isWifiConnected()
            if (canSendNow) {
                val push = firestoreDataSource.upsertPlaybackSync(uid, record)
                if (push.isSuccess) {
                    return@withContext
                }
            }

            val json = JSONObject().apply {
                put("fingerprint", fingerprint)
                put("title", record.title)
                put("artist", record.artist)
                put("album", record.album)
                put("mediaType", record.mediaType)
                put("durationMs", record.durationMs)
                put("positionMs", record.positionMs)
                put("completed", record.completed)
                put("syncVersion", record.syncVersion)
            }.toString()

            continuityDao.enqueueOperation(
                SyncOperationEntity(
                    entityType = SyncEntityType.PLAYBACK.name,
                    entityKey = fingerprint,
                    payloadJson = json,
                    operation = "UPSERT"
                )
            )
            ContinuitySyncWorker.schedule(context, prefs.continuityWifiOnly)
        }
    }

    override suspend fun updateContinuityPrefs(
        syncPositions: Boolean?,
        syncPlaylists: Boolean?,
        syncBookmarks: Boolean?,
        syncNotes: Boolean?,
        syncPreferences: Boolean?,
        conflictPolicy: ConflictPolicy?,
        wifiOnly: Boolean?
    ): Result<Unit> = withContext(Dispatchers.IO) {
        preferencesDataStore.updateContinuitySyncOptions(
            syncPositions = syncPositions,
            syncPlaylists = syncPlaylists,
            syncBookmarks = syncBookmarks,
            syncNotes = syncNotes,
            syncPreferences = syncPreferences,
            conflictPolicy = conflictPolicy,
            wifiOnly = wifiOnly
        )
        val uid = authManager.currentUserId() ?: return@withContext Result.success(Unit)
        val prefs = preferencesDataStore.preferencesFlow.first()
        if (!prefs.continuitySyncPreferences) return@withContext Result.success(Unit)
        firestoreDataSource.upsertContinuityPrefs(
            uid = uid,
            prefs = FirestoreContinuityPrefsRecord(
                userId = uid,
                syncPositions = prefs.continuitySyncPositions,
                syncPlaylists = prefs.continuitySyncPlaylists,
                syncBookmarks = prefs.continuitySyncBookmarks,
                syncNotes = prefs.continuitySyncNotes,
                syncPreferences = prefs.continuitySyncPreferences,
                conflictPolicy = prefs.continuityConflictPolicy.name,
                wifiOnly = prefs.continuityWifiOnly,
                preferredAudioLang = prefs.preferredAudioLanguage,
                preferredSubtitleLang = prefs.preferredSubtitleLanguage,
                defaultPlaybackSpeed = prefs.defaultPlaybackSpeed.toDouble()
            )
        )
    }

    override suspend fun resolveConflict(conflictId: String, useLocal: Boolean): Result<Unit> =
        withContext(Dispatchers.IO) {
            val conflict = continuityDao.getConflict(conflictId)
                ?: return@withContext Result.failure(IllegalArgumentException("Conflict no longer exists."))
            val resolvedStatus = if (useLocal) SyncConflictStatus.RESOLVED_LOCAL else SyncConflictStatus.RESOLVED_REMOTE

            if (conflict.entityType == SyncEntityType.PLAYBACK.name) {
                val cached = continuityDao.getPlaybackSyncRecord(conflict.entityKey)
                val targetPos = if (useLocal) conflict.localPositionMs else conflict.remotePositionMs
                if (cached != null) {
                    val localId = cached.matchedLocalMediaId
                    if (!useLocal && !localId.isNullOrBlank()) {
                        mediaDao.updateLastPosition(localId, targetPos)
                    }
                    continuityDao.upsertPlaybackSyncRecord(cached.copy(positionMs = targetPos))
                    val uid = authManager.currentUserId()
                    if (uid != null) {
                        val deviceId = preferencesDataStore.getOrCreateContinuityDeviceId()
                        val deviceName = preferencesDataStore.preferencesFlow.first().continuityDeviceName
                            .ifBlank { ContinuitySyncWorker.defaultDeviceName() }
                        firestoreDataSource.upsertPlaybackSync(
                            uid,
                            FirestorePlaybackSyncRecord(
                                userId = uid,
                                mediaFingerprint = cached.mediaFingerprint,
                                title = cached.title,
                                artist = cached.artist,
                                album = cached.album,
                                mediaType = cached.mediaType,
                                durationMs = cached.durationMs,
                                positionMs = targetPos,
                                completed = false,
                                sourceDeviceId = deviceId,
                                sourceDeviceName = deviceName,
                                syncVersion = cached.syncVersion + 1
                            )
                        )
                    }
                }
            }

            continuityDao.upsertConflict(conflict.copy(status = resolvedStatus.name, updatedAtMs = System.currentTimeMillis()))
            val uid = authManager.currentUserId()
            if (uid != null) {
                val deviceId = preferencesDataStore.getOrCreateContinuityDeviceId()
                firestoreDataSource.upsertSyncConflict(
                    uid = uid,
                    conflictId = conflict.id,
                    entityType = conflict.entityType,
                    entityKey = conflict.entityKey,
                    mediaTitle = conflict.mediaTitle,
                    localSummary = conflict.localSummary,
                    remoteSummary = conflict.remoteSummary,
                    localPositionMs = conflict.localPositionMs,
                    remotePositionMs = conflict.remotePositionMs,
                    status = resolvedStatus.name,
                    sourceDeviceId = deviceId
                )
            }
            Result.success(Unit)
        }

    override suspend fun resumeFromSyncedRecord(fingerprint: String): Result<MediaItemModel> =
        withContext(Dispatchers.IO) {
            val cached = continuityDao.getPlaybackSyncRecord(fingerprint)
                ?: return@withContext Result.failure(IllegalArgumentException("Synced playback record not found."))
            val library = mediaDao.getAllSnapshot().map { it.toDomain() }
            val matched = cached.matchedLocalMediaId?.let { id -> library.firstOrNull { it.id == id } }
                ?: identityMatcher.findBestLocalMatch(
                    fingerprint = cached.mediaFingerprint,
                    title = cached.title,
                    artist = cached.artist,
                    album = cached.album,
                    durationMs = cached.durationMs,
                    localLibrary = library
                )
                ?: return@withContext Result.failure(
                    IllegalStateException("Media file '${cached.title}' is not indexed locally on this device.")
                )
            Result.success(matched.copy(lastPositionMs = cached.positionMs))
        }

    override suspend fun getDiagnosticsSnapshot(): NetworkDiagnosticsSnapshot =
        withContext(Dispatchers.IO) {
            NetworkDiagnosticsSnapshot(
                hasActiveNetwork = networkInterfaceHelper.hasActiveNetwork(),
                isWifiConnected = networkInterfaceHelper.isWifiConnected(),
                wifiIpAddress = networkInterfaceHelper.findActiveLocalIpv4Address()?.hostAddress ?: "Unavailable",
                multicastSupported = networkInterfaceHelper.isMulticastCapable(),
                localProxyRunning = castRepository.isProxyRunning.value,
                localProxyPort = castRepository.proxyPort.value,
                castAvailableCount = castRepository.routes.value.size,
                dlnaAvailableCount = dlnaRepository.devices.value.size,
                smbServerCount = connectivityDao.countServers(),
                pendingSyncCount = continuityDao.countPendingOperations(),
                openConflictCount = continuityDao.countOpenConflicts(),
                lastErrorSummary = dlnaRepository.lastDiscoveryError.value
                    ?: castRepository.sessionStatus.value.errorMessage
                    ?: accountState.value.errorMessage
            )
        }

    private suspend fun executeQueuedOperation(
        uid: String,
        op: SyncOperationEntity,
        deviceId: String,
        deviceName: String
    ): Result<Unit> {
        if (op.entityType == SyncEntityType.PLAYBACK.name) {
            val json = runCatching { JSONObject(op.payloadJson) }.getOrNull()
                ?: return Result.failure(IllegalArgumentException("Corrupted sync payload"))
            return firestoreDataSource.upsertPlaybackSync(
                uid = uid,
                record = FirestorePlaybackSyncRecord(
                    userId = uid,
                    mediaFingerprint = json.optString("fingerprint", op.entityKey),
                    title = json.optString("title", "Media"),
                    artist = json.optString("artist", ""),
                    album = json.optString("album", ""),
                    mediaType = json.optString("mediaType", "AUDIO"),
                    durationMs = json.optLong("durationMs", 0L),
                    positionMs = json.optLong("positionMs", 0L),
                    completed = json.optBoolean("completed", false),
                    sourceDeviceId = deviceId,
                    sourceDeviceName = deviceName,
                    syncVersion = json.optInt("syncVersion", 1)
                )
            )
        }
        return Result.success(Unit)
    }

    private fun formatMsShort(ms: Long): String {
        val totalSec = (ms / 1_000L).coerceAtLeast(0L)
        val min = totalSec / 60L
        val sec = totalSec % 60L
        return "%d:%02d".format(min, sec)
    }
}
