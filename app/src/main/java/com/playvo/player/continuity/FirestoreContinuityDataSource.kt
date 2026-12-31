package com.playvo.player.continuity

import android.content.Context
import android.util.Log
import androidx.annotation.Keep
import com.playvo.player.BuildConfig
import com.playvo.player.R
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.SetOptions
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write")
}

fun handleFirestoreError(exception: Throwable, operationType: OperationType, path: String?): String {
    val causes = generateSequence(exception) { it.cause }
    val rootError = causes.firstOrNull { it is FirebaseFirestoreException }
        ?: causes.firstOrNull { it !is CancellationException }
        ?: exception

    val isSignedIn = runCatching { FirebaseAuth.getInstance().currentUser != null }.getOrDefault(false)
    val redactedPath = path?.replace(Regex("users/[^/]+"), "users/[redacted]")
    val errorCode = (rootError as? FirebaseFirestoreException)?.code?.name ?: rootError.javaClass.simpleName

    val errorInfoJson = JSONObject().apply {
        put("code", errorCode)
        if (BuildConfig.DEBUG) {
            put("error", rootError.message ?: rootError.toString())
        }
        put("operationType", operationType.value)
        put("path", redactedPath)
        put("authenticated", isSignedIn)
    }

    val jsonString = errorInfoJson.toString()
    Log.e("FirestoreError", "Firestore Error: $jsonString")
    return jsonString
}

@Keep
@IgnoreExtraProperties
data class FirestorePlaybackSyncRecord(
    val userId: String = "",
    val mediaFingerprint: String = "",
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val mediaType: String = "AUDIO",
    val durationMs: Long = 0L,
    val positionMs: Long = 0L,
    val completed: Boolean = false,
    val sourceDeviceId: String = "",
    val sourceDeviceName: String = "",
    val syncVersion: Int = 1,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FirestoreDeviceRecord(
    val deviceId: String = "",
    val userId: String = "",
    val deviceName: String = "",
    val platform: String = "ANDROID",
    val appVersion: String = "1.0",
    val capabilities: List<String> = emptyList(),
    val status: String = "ACTIVE",
    val lastSeenAt: Timestamp? = null,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FirestoreSyncConflictRecord(
    val conflictId: String = "",
    val userId: String = "",
    val entityType: String = "PLAYBACK",
    val entityKey: String = "",
    val mediaTitle: String = "",
    val localSummary: String = "",
    val remoteSummary: String = "",
    val localPositionMs: Long = 0L,
    val remotePositionMs: Long = 0L,
    val status: String = "OPEN",
    val sourceDeviceId: String = "",
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FirestoreContinuityPrefsRecord(
    val userId: String = "",
    val syncPositions: Boolean = true,
    val syncPlaylists: Boolean = true,
    val syncBookmarks: Boolean = true,
    val syncNotes: Boolean = false,
    val syncPreferences: Boolean = true,
    val conflictPolicy: String = "ASK_USER",
    val wifiOnly: Boolean = true,
    val preferredAudioLang: String = "",
    val preferredSubtitleLang: String = "en",
    val defaultPlaybackSpeed: Double = 1.0,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Singleton
class FirestoreContinuityDataSource @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val firestore: FirebaseFirestore? by lazy {
        runCatching {
            val dbId = context.getString(R.string.firestore_database_id)
            FirebaseFirestore.getInstance(dbId)
        }.getOrNull()
    }

    private fun requireDb(): FirebaseFirestore =
        firestore ?: throw IllegalStateException("Cloud Firestore is not initialized.")

    suspend fun upsertDevice(
        uid: String,
        deviceId: String,
        deviceName: String,
        appVersion: String,
        capabilities: List<String>,
        status: String
    ): Result<Unit> {
        val path = "users/$uid/devices/$deviceId"
        return try {
            val ref = requireDb().collection("users").document(uid).collection("devices").document(deviceId)
            val updateFields = mapOf(
                "deviceName" to deviceName.take(64).ifBlank { "Playo Android" },
                "appVersion" to appVersion.take(32).ifBlank { "1.0" },
                "capabilities" to capabilities.take(10),
                "status" to status,
                "lastSeenAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val createFields = updateFields + mapOf(
                "userId" to uid,
                "platform" to "ANDROID",
                "createdAt" to FieldValue.serverTimestamp()
            )
            updateOrCreate(ref, updateFields, createFields)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun listDevices(
        uid: String,
        updatedAfter: Timestamp? = null,
        limit: Long = DEFAULT_PAGE_LIMIT
    ): Result<List<FirestoreDeviceRecord>> {
        val path = "users/$uid/devices"
        return try {
            var query: com.google.firebase.firestore.Query = requireDb()
                .collection("users").document(uid).collection("devices")
            if (updatedAfter != null) {
                query = query.whereGreaterThan("updatedAt", updatedAfter)
            }
            val snap = query.limit(limit.coerceIn(1L, MAX_PAGE_LIMIT)).get().await()
            val list = snap.documents.map { doc ->
                val data = doc.data.orEmpty()
                val rawCaps = (data["capabilities"] as? List<*>)?.filterIsInstance<String>().orEmpty()
                FirestoreDeviceRecord(
                    deviceId = doc.id,
                    userId = data["userId"] as? String ?: uid,
                    deviceName = data["deviceName"] as? String ?: "Android Device",
                    platform = data["platform"] as? String ?: "ANDROID",
                    appVersion = data["appVersion"] as? String ?: "1.0",
                    capabilities = rawCaps,
                    status = data["status"] as? String ?: "ACTIVE",
                    lastSeenAt = doc.getTimestamp("lastSeenAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
                    createdAt = doc.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
                    updatedAt = doc.getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                )
            }
            Result.success(list)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    suspend fun getPlaybackSync(uid: String, fingerprint: String): Result<FirestorePlaybackSyncRecord?> {
        val path = "users/$uid/playbackSync/$fingerprint"
        return try {
            val doc = requireDb().collection("users").document(uid)
                .collection("playbackSync").document(fingerprint).get().await()
            if (!doc.exists()) return Result.success(null)
            Result.success(docToPlaybackSync(doc, uid))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    suspend fun listPlaybackSync(
        uid: String,
        updatedAfter: Timestamp? = null,
        limit: Long = DEFAULT_SYNC_LIMIT
    ): Result<List<FirestorePlaybackSyncRecord>> {
        val path = "users/$uid/playbackSync"
        return try {
            var query: com.google.firebase.firestore.Query = requireDb()
                .collection("users").document(uid).collection("playbackSync")
            if (updatedAfter != null) {
                query = query.whereGreaterThan("updatedAt", updatedAfter)
            }
            val snap = query.limit(limit.coerceIn(1L, MAX_PAGE_LIMIT)).get().await()
            Result.success(snap.documents.map { docToPlaybackSync(it, uid) })
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    suspend fun upsertPlaybackSync(
        uid: String,
        record: FirestorePlaybackSyncRecord
    ): Result<Unit> {
        val path = "users/$uid/playbackSync/${record.mediaFingerprint}"
        return try {
            val ref = requireDb().collection("users").document(uid)
                .collection("playbackSync").document(record.mediaFingerprint)
            val baseFields = mapOf(
                "title" to record.title.take(200).ifBlank { "Untitled" },
                "artist" to record.artist.take(120),
                "album" to record.album.take(120),
                "mediaType" to record.mediaType,
                "durationMs" to record.durationMs.coerceIn(0L, 86_400_000L),
                "positionMs" to record.positionMs.coerceIn(0L, 86_400_000L),
                "completed" to record.completed,
                "sourceDeviceId" to record.sourceDeviceId,
                "sourceDeviceName" to record.sourceDeviceName.take(64).ifBlank { "Playo" },
                "updatedAt" to FieldValue.serverTimestamp()
            )
            // Atomic server-side increment satisfies `syncVersion > existing().syncVersion` without a pre-read.
            val updateFields = baseFields + ("syncVersion" to FieldValue.increment(1L))
            val createFields = baseFields + mapOf(
                "userId" to uid,
                "mediaFingerprint" to record.mediaFingerprint,
                "syncVersion" to record.syncVersion.coerceIn(1, 1_000_000),
                "createdAt" to FieldValue.serverTimestamp()
            )
            updateOrCreate(ref, updateFields, createFields)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun upsertSharedPlaylist(
        uid: String,
        playlistDocId: String,
        name: String,
        description: String,
        itemFingerprints: List<String>,
        sourceDeviceId: String,
        syncVersion: Int
    ): Result<Unit> {
        val path = "users/$uid/sharedPlaylists/$playlistDocId"
        return try {
            val ref = requireDb().collection("users").document(uid)
                .collection("sharedPlaylists").document(playlistDocId)
            val boundedItems = itemFingerprints.take(50)
            val baseFields = mapOf(
                "name" to name.take(100).ifBlank { "Playlist" },
                "description" to description.take(300),
                "itemFingerprints" to boundedItems,
                "sourceDeviceId" to sourceDeviceId,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val updateFields = baseFields + ("syncVersion" to FieldValue.increment(1L))
            val createFields = baseFields + mapOf(
                "userId" to uid,
                "syncVersion" to syncVersion.coerceIn(1, 1_000_000),
                "createdAt" to FieldValue.serverTimestamp()
            )
            updateOrCreate(ref, updateFields, createFields)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun upsertSharedBookmark(
        uid: String,
        bookmarkDocId: String,
        mediaFingerprint: String,
        mediaTitle: String,
        timestampMs: Long,
        title: String,
        notes: String,
        sourceDeviceId: String
    ): Result<Unit> {
        val path = "users/$uid/sharedBookmarks/$bookmarkDocId"
        return try {
            val ref = requireDb().collection("users").document(uid)
                .collection("sharedBookmarks").document(bookmarkDocId)
            val updateFields = mapOf(
                "mediaFingerprint" to mediaFingerprint,
                "mediaTitle" to mediaTitle.take(200).ifBlank { "Media" },
                "timestampMs" to timestampMs.coerceIn(0L, 86_400_000L),
                "title" to title.take(120).ifBlank { "Bookmark" },
                "notes" to notes.take(500),
                "sourceDeviceId" to sourceDeviceId,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val createFields = updateFields + mapOf(
                "userId" to uid,
                "createdAt" to FieldValue.serverTimestamp()
            )
            updateOrCreate(ref, updateFields, createFields)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun upsertSharedNote(
        uid: String,
        noteDocId: String,
        mediaFingerprint: String,
        mediaTitle: String,
        timestampMs: Long,
        title: String,
        content: String,
        tags: List<String>,
        sourceDeviceId: String
    ): Result<Unit> {
        val path = "users/$uid/sharedNotes/$noteDocId"
        return try {
            val ref = requireDb().collection("users").document(uid)
                .collection("sharedNotes").document(noteDocId)
            val boundedTags = tags.take(10)
            val updateFields = mapOf(
                "mediaFingerprint" to mediaFingerprint,
                "mediaTitle" to mediaTitle.take(200).ifBlank { "Media" },
                "timestampMs" to timestampMs.coerceIn(0L, 86_400_000L),
                "title" to title.take(120).ifBlank { "Study Note" },
                "content" to content.take(2000).ifBlank { "-" },
                "tags" to boundedTags,
                "sourceDeviceId" to sourceDeviceId,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val createFields = updateFields + mapOf(
                "userId" to uid,
                "createdAt" to FieldValue.serverTimestamp()
            )
            updateOrCreate(ref, updateFields, createFields)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun upsertSyncConflict(
        uid: String,
        conflictId: String,
        entityType: String,
        entityKey: String,
        mediaTitle: String,
        localSummary: String,
        remoteSummary: String,
        localPositionMs: Long,
        remotePositionMs: Long,
        status: String,
        sourceDeviceId: String
    ): Result<Unit> {
        val path = "users/$uid/syncConflicts/$conflictId"
        return try {
            val ref = requireDb().collection("users").document(uid)
                .collection("syncConflicts").document(conflictId)
            val updateFields = mapOf(
                "status" to status,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val createFields = mapOf(
                "userId" to uid,
                "entityType" to entityType,
                "entityKey" to entityKey.take(128).ifBlank { "unknown" },
                "mediaTitle" to mediaTitle.take(200).ifBlank { "Untitled" },
                "localSummary" to localSummary.take(300).ifBlank { "Local state" },
                "remoteSummary" to remoteSummary.take(300).ifBlank { "Cloud state" },
                "localPositionMs" to localPositionMs.coerceIn(0L, 86_400_000L),
                "remotePositionMs" to remotePositionMs.coerceIn(0L, 86_400_000L),
                "status" to status,
                "sourceDeviceId" to sourceDeviceId,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            updateOrCreate(ref, updateFields, createFields)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun upsertContinuityPrefs(
        uid: String,
        prefs: FirestoreContinuityPrefsRecord
    ): Result<Unit> {
        val path = "users/$uid/continuityPrefs/config"
        return try {
            val ref = requireDb().collection("users").document(uid)
                .collection("continuityPrefs").document("config")
            val updateFields = mapOf(
                "syncPositions" to prefs.syncPositions,
                "syncPlaylists" to prefs.syncPlaylists,
                "syncBookmarks" to prefs.syncBookmarks,
                "syncNotes" to prefs.syncNotes,
                "syncPreferences" to prefs.syncPreferences,
                "conflictPolicy" to prefs.conflictPolicy,
                "wifiOnly" to prefs.wifiOnly,
                "preferredAudioLang" to prefs.preferredAudioLang.take(32),
                "preferredSubtitleLang" to prefs.preferredSubtitleLang.take(32),
                "defaultPlaybackSpeed" to prefs.defaultPlaybackSpeed.coerceIn(0.25, 3.0),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val createFields = updateFields + mapOf(
                "userId" to uid,
                "createdAt" to FieldValue.serverTimestamp()
            )
            updateOrCreate(ref, updateFields, createFields)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteAllUserContinuityData(uid: String): Result<Unit> {
        val subcollections = listOf(
            "devices",
            "playbackSync",
            "sharedPlaylists",
            "sharedBookmarks",
            "sharedNotes",
            "syncConflicts",
            "continuityPrefs"
        )
        return try {
            val db = requireDb()
            for (sub in subcollections) {
                while (true) {
                    val snap = db.collection("users").document(uid)
                        .collection(sub)
                        .limit(DELETE_BATCH_LIMIT)
                        .get()
                        .await()
                    if (snap.isEmpty) break
                    val batch = db.batch()
                    snap.documents.forEach { batch.delete(it.reference) }
                    batch.commit().await()
                    if (snap.size() < DELETE_BATCH_LIMIT) break
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "users/$uid")
            Result.failure(e)
        }
    }

    /**
     * Rule-safe upsert avoiding a pre-write `ref.get()` read:
     * attempts `update()` first (1 write, 0 reads) and only calls `set()` on `NOT_FOUND`.
     */
    private suspend fun updateOrCreate(
        ref: com.google.firebase.firestore.DocumentReference,
        updateFields: Map<String, Any>,
        createFields: Map<String, Any>
    ) {
        try {
            ref.update(updateFields).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: com.google.firebase.firestore.FirebaseFirestoreException) {
            if (e.code == com.google.firebase.firestore.FirebaseFirestoreException.Code.NOT_FOUND) {
                ref.set(createFields).await()
            } else {
                throw e
            }
        }
    }

    private fun docToPlaybackSync(doc: DocumentSnapshot, fallbackUid: String): FirestorePlaybackSyncRecord {
        val data = doc.data.orEmpty()
        return FirestorePlaybackSyncRecord(
            userId = data["userId"] as? String ?: fallbackUid,
            mediaFingerprint = data["mediaFingerprint"] as? String ?: doc.id,
            title = data["title"] as? String ?: "",
            artist = data["artist"] as? String ?: "",
            album = data["album"] as? String ?: "",
            mediaType = data["mediaType"] as? String ?: "AUDIO",
            durationMs = (data["durationMs"] as? Number)?.toLong() ?: 0L,
            positionMs = (data["positionMs"] as? Number)?.toLong() ?: 0L,
            completed = data["completed"] as? Boolean ?: false,
            sourceDeviceId = data["sourceDeviceId"] as? String ?: "",
            sourceDeviceName = data["sourceDeviceName"] as? String ?: "Remote Device",
            syncVersion = (data["syncVersion"] as? Number)?.toInt() ?: 1,
            createdAt = doc.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
            updatedAt = doc.getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        )
    }

    companion object {
        private const val DEFAULT_PAGE_LIMIT = 100L
        private const val DEFAULT_SYNC_LIMIT = 200L
        private const val MAX_PAGE_LIMIT = 500L
        private const val DELETE_BATCH_LIMIT = 450L
    }
}
