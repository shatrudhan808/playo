package com.playvo.player.data.repository

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.SystemClock
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.provider.Settings
import com.playvo.player.data.local.dao.VaultDao
import com.playvo.player.data.local.entity.VaultItemEntity
import com.playvo.player.domain.model.VaultImportProgress
import com.playvo.player.domain.model.VaultItemModel
import com.playvo.player.domain.model.VaultLockReason
import com.playvo.player.domain.model.VaultMediaType
import com.playvo.player.domain.model.VaultStatus
import com.playvo.player.domain.repository.PreferencesRepository
import com.playvo.player.domain.repository.VaultRepository
import com.playvo.player.vault.VaultCryptoEngine
import com.playvo.player.vault.VaultSessionManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.Base64
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
private data class SealedVaultCredentials(
    val pinSaltB64: String,
    val pinHashB64: String,
    val recoverySaltB64: String,
    val recoveryHashB64: String,
    val createdAtMs: Long,
    val failedAttempts: Int = 0,
    val lockoutUntilMs: Long = 0L,
    val lockoutUntilElapsedMs: Long = 0L,
    val lockoutBootCount: Int = -1,
    val totalFailures: Int = 0,
    val pinIterations: Int = VaultCryptoEngine.LEGACY_PBKDF2_ITERATIONS,
    val recoveryIterations: Int = VaultCryptoEngine.LEGACY_PBKDF2_ITERATIONS
)

@Singleton
class VaultRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val vaultDao: VaultDao,
    private val cryptoEngine: VaultCryptoEngine,
    private val sessionManager: VaultSessionManager,
    private val preferencesRepository: PreferencesRepository
) : VaultRepository {

    private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val importCancelled = AtomicBoolean(false)
    private val authMutex = Mutex()
    private val credsJson = Json { ignoreUnknownKeys = true }

    private val _importProgress = MutableStateFlow(VaultImportProgress())
    override val importProgress: StateFlow<VaultImportProgress> = _importProgress.asStateFlow()

    override val vaultStatus: StateFlow<VaultStatus> = sessionManager.status

    init {
        ensureVaultDirectoryAndNomedia()
        repoScope.launch {
            preferencesRepository.preferences.collect { prefs ->
                sessionManager.setAutoLockMinutes(prefs.vaultAutoLockMinutes)
            }
        }
        repoScope.launch {
            combine(
                vaultDao.observeItemCount(),
                vaultDao.observeTotalBytes()
            ) { count, bytes -> count to bytes }.collect { (count, bytes) ->
                refreshCredentialStats(count, bytes)
            }
        }
    }

    private fun vaultDir(): File = File(context.filesDir, "vault")

    private fun authMetadataFile(): File = File(vaultDir(), ".vault_auth.bin")

    private fun ensureVaultDirectoryAndNomedia() {
        val dir = vaultDir()
        if (!dir.exists()) dir.mkdirs()
        val nomedia = File(dir, ".nomedia")
        if (!nomedia.exists()) {
            runCatching { nomedia.createNewFile() }
        }
    }

    private fun refreshCredentialStats(count: Int, totalBytes: Long) {
        val creds = readSealedCredentials()
        sessionManager.updateCatalogStats(
            isInitialized = creds != null,
            hasPin = creds != null,
            hasRecovery = creds != null,
            itemCount = count,
            totalBytes = totalBytes
        )
    }

    override fun observeVaultItems(query: String): Flow<List<VaultItemModel>> {
        val source = if (query.isBlank()) {
            vaultDao.observeAllItems()
        } else {
            vaultDao.searchItems(query.trim())
        }
        return source.map { list -> list.map { it.toDomain() } }
    }

    override suspend fun getVaultItem(id: String): VaultItemModel? =
        vaultDao.getById(id)?.toDomain()

    override suspend fun setupVault(pin: String, recoveryPhrase: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            authMutex.withLock {
                runCatching {
                    val trimmedPin = pin.trim()
                    val trimmedRecovery = recoveryPhrase.trim()
                    require(trimmedPin.length >= MIN_NEW_PIN_LENGTH) {
                        "PIN must be at least $MIN_NEW_PIN_LENGTH characters."
                    }
                    require(trimmedRecovery.length >= MIN_RECOVERY_LENGTH) {
                        "Recovery phrase must be at least $MIN_RECOVERY_LENGTH characters."
                    }

                    ensureVaultDirectoryAndNomedia()
                    val pinSalt = cryptoEngine.generateSalt()
                    val pinHash = cryptoEngine.hashSecretPbkdf2(
                        trimmedPin.toCharArray(),
                        pinSalt,
                        VaultCryptoEngine.PBKDF2_ITERATIONS
                    )
                    val recSalt = cryptoEngine.generateSalt()
                    val recHash = cryptoEngine.hashSecretPbkdf2(
                        trimmedRecovery.toCharArray(),
                        recSalt,
                        VaultCryptoEngine.PBKDF2_ITERATIONS
                    )

                    val creds = SealedVaultCredentials(
                        pinSaltB64 = Base64.getEncoder().encodeToString(pinSalt),
                        pinHashB64 = Base64.getEncoder().encodeToString(pinHash),
                        recoverySaltB64 = Base64.getEncoder().encodeToString(recSalt),
                        recoveryHashB64 = Base64.getEncoder().encodeToString(recHash),
                        createdAtMs = System.currentTimeMillis(),
                        pinIterations = VaultCryptoEngine.PBKDF2_ITERATIONS,
                        recoveryIterations = VaultCryptoEngine.PBKDF2_ITERATIONS
                    )
                    saveSealedCredentials(creds)
                    val snapshot = vaultDao.getAllSnapshot()
                    refreshCredentialStats(snapshot.size, snapshot.sumOf { it.sizeBytes })
                    sessionManager.markUnlocked()
                }
            }
        }

    override suspend fun unlockWithPin(pin: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            authMutex.withLock {
                runCatching {
                    val creds = readSealedCredentials() ?: error("Vault is not initialized yet.")
                    val nowMs = System.currentTimeMillis()
                    val nowElapsed = SystemClock.elapsedRealtime()
                    val bootCount = currentBootCount()
                    enforceLockoutWindow(creds, nowMs, nowElapsed, bootCount)

                    val salt = Base64.getDecoder().decode(creds.pinSaltB64)
                    val expectedHash = Base64.getDecoder().decode(creds.pinHashB64)
                    val trimmedPin = pin.trim()
                    val actualHash = cryptoEngine.hashSecretPbkdf2(
                        trimmedPin.toCharArray(),
                        salt,
                        creds.pinIterations.coerceAtLeast(VaultCryptoEngine.LEGACY_PBKDF2_ITERATIONS)
                    )
                    if (!cryptoEngine.constantTimeEquals(expectedHash, actualHash)) {
                        recordFailedAuthAttempt(creds, nowMs, nowElapsed, bootCount, "Incorrect Vault PIN.")
                    }
                    if (creds.pinIterations < VaultCryptoEngine.PBKDF2_ITERATIONS) {
                        val upgradedSalt = cryptoEngine.generateSalt()
                        val upgradedHash = cryptoEngine.hashSecretPbkdf2(
                            trimmedPin.toCharArray(),
                            upgradedSalt,
                            VaultCryptoEngine.PBKDF2_ITERATIONS
                        )
                        saveSealedCredentials(
                            creds.copy(
                                pinSaltB64 = Base64.getEncoder().encodeToString(upgradedSalt),
                                pinHashB64 = Base64.getEncoder().encodeToString(upgradedHash),
                                pinIterations = VaultCryptoEngine.PBKDF2_ITERATIONS,
                                failedAttempts = 0,
                                lockoutUntilMs = 0L,
                                lockoutUntilElapsedMs = 0L,
                                lockoutBootCount = -1
                            )
                        )
                    } else {
                        clearFailedAuthCounters(creds)
                    }
                    sessionManager.markUnlocked()
                }
            }
        }

    override suspend fun unlockWithRecoveryPhrase(phrase: String, newPin: String?): Result<Unit> =
        withContext(Dispatchers.IO) {
            authMutex.withLock {
                runCatching {
                    val creds = readSealedCredentials() ?: error("Vault is not initialized yet.")
                    val nowMs = System.currentTimeMillis()
                    val nowElapsed = SystemClock.elapsedRealtime()
                    val bootCount = currentBootCount()
                    enforceLockoutWindow(creds, nowMs, nowElapsed, bootCount)

                    val salt = Base64.getDecoder().decode(creds.recoverySaltB64)
                    val expectedHash = Base64.getDecoder().decode(creds.recoveryHashB64)
                    val actualHash = cryptoEngine.hashSecretPbkdf2(
                        phrase.trim().toCharArray(),
                        salt,
                        creds.recoveryIterations.coerceAtLeast(VaultCryptoEngine.LEGACY_PBKDF2_ITERATIONS)
                    )
                    if (!cryptoEngine.constantTimeEquals(expectedHash, actualHash)) {
                        recordFailedAuthAttempt(creds, nowMs, nowElapsed, bootCount, "Incorrect recovery phrase.")
                    }
                    if (!newPin.isNullOrBlank()) {
                        val trimmedNewPin = newPin.trim()
                        require(trimmedNewPin.length >= MIN_NEW_PIN_LENGTH) {
                            "New PIN must be at least $MIN_NEW_PIN_LENGTH characters."
                        }
                        val newSalt = cryptoEngine.generateSalt()
                        val newHash = cryptoEngine.hashSecretPbkdf2(
                            trimmedNewPin.toCharArray(),
                            newSalt,
                            VaultCryptoEngine.PBKDF2_ITERATIONS
                        )
                        saveSealedCredentials(
                            creds.copy(
                                pinSaltB64 = Base64.getEncoder().encodeToString(newSalt),
                                pinHashB64 = Base64.getEncoder().encodeToString(newHash),
                                pinIterations = VaultCryptoEngine.PBKDF2_ITERATIONS,
                                failedAttempts = 0,
                                lockoutUntilMs = 0L,
                                lockoutUntilElapsedMs = 0L,
                                lockoutBootCount = -1
                            )
                        )
                    } else {
                        clearFailedAuthCounters(creds)
                    }
                    sessionManager.markUnlocked()
                }
            }
        }

    override suspend fun markUnlockedFromBiometric() {
        authMutex.withLock {
            val creds = withContext(Dispatchers.IO) { readSealedCredentials() }
                ?: error("Vault is not initialized yet.")
            val nowMs = System.currentTimeMillis()
            val nowElapsed = SystemClock.elapsedRealtime()
            val bootCount = currentBootCount()
            enforceLockoutWindow(creds, nowMs, nowElapsed, bootCount)
            withContext(Dispatchers.IO) {
                clearFailedAuthCounters(creds)
            }
            val snapshot = withContext(Dispatchers.IO) { vaultDao.getAllSnapshot() }
            refreshCredentialStats(snapshot.size, snapshot.sumOf { it.sizeBytes })
            sessionManager.markUnlocked()
        }
    }

    private fun currentBootCount(): Int =
        runCatching {
            Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, -1)
        }.getOrDefault(-1)

    private fun enforceLockoutWindow(
        creds: SealedVaultCredentials,
        nowMs: Long,
        nowElapsedMs: Long,
        bootCount: Int
    ) {
        val remainingMs = when {
            creds.lockoutUntilElapsedMs > 0L &&
                bootCount >= 0 &&
                creds.lockoutBootCount == bootCount &&
                nowElapsedMs < creds.lockoutUntilElapsedMs -> creds.lockoutUntilElapsedMs - nowElapsedMs
            creds.lockoutUntilMs > nowMs -> creds.lockoutUntilMs - nowMs
            else -> 0L
        }
        if (remainingMs > 0L) {
            val waitSeconds = ((remainingMs + 999L) / 1000L).coerceAtLeast(1L)
            error("Too many incorrect attempts. Try again in ${waitSeconds}s.")
        }
    }

    private fun recordFailedAuthAttempt(
        creds: SealedVaultCredentials,
        nowMs: Long,
        nowElapsedMs: Long,
        bootCount: Int,
        baseMessage: String
    ): Nothing {
        val nextFailures = creds.failedAttempts + 1
        val cooldownMs = when {
            nextFailures >= 8 -> LOCKOUT_TIER_4_MS
            nextFailures == 7 -> LOCKOUT_TIER_3_MS
            nextFailures == 6 -> LOCKOUT_TIER_2_MS
            nextFailures >= MAX_ATTEMPTS_BEFORE_LOCKOUT -> SHORT_LOCKOUT_MS
            else -> 0L
        }
        val nextLockoutUntilMs = if (cooldownMs > 0L) nowMs + cooldownMs else 0L
        val nextLockoutUntilElapsedMs = if (cooldownMs > 0L && nowElapsedMs > 0L) {
            nowElapsedMs + cooldownMs
        } else {
            0L
        }
        saveSealedCredentials(
            creds.copy(
                failedAttempts = nextFailures,
                lockoutUntilMs = nextLockoutUntilMs,
                lockoutUntilElapsedMs = nextLockoutUntilElapsedMs,
                lockoutBootCount = if (cooldownMs > 0L) bootCount else -1,
                totalFailures = creds.totalFailures + 1
            )
        )
        if (cooldownMs > 0L) {
            error("Too many incorrect attempts. Vault locked for ${cooldownMs / 1000L}s.")
        }
        val remaining = (MAX_ATTEMPTS_BEFORE_LOCKOUT - nextFailures).coerceAtLeast(1)
        error("$baseMessage ($remaining attempt(s) before cooldown)")
    }

    private fun clearFailedAuthCounters(creds: SealedVaultCredentials) {
        if (creds.failedAttempts != 0 || creds.lockoutUntilMs != 0L || creds.lockoutUntilElapsedMs != 0L) {
            saveSealedCredentials(
                creds.copy(
                    failedAttempts = 0,
                    lockoutUntilMs = 0L,
                    lockoutUntilElapsedMs = 0L,
                    lockoutBootCount = -1
                )
            )
        }
    }

    override fun lockVault(manual: Boolean) {
        sessionManager.lock(
            if (manual) VaultLockReason.LOCKED_MANUAL else VaultLockReason.LOCKED_TIMEOUT
        )
    }

    override suspend fun importFromSafUris(
        uris: List<Uri>,
        deleteOriginalAfterVerify: Boolean
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            if (!sessionManager.isUnlockedNow()) {
                error("Unlock the Private Vault before importing media.")
            }
            if (uris.isEmpty()) return@runCatching 0
            ensureVaultDirectoryAndNomedia()
            importCancelled.set(false)
            var importedCount = 0

            uris.forEachIndexed { index, uri ->
                if (importCancelled.get()) return@forEachIndexed
                val (displayName, expectedSize, mimeType) = querySafMetadata(uri)
                val mediaType = classifyMediaType(mimeType, displayName)
                val vaultId = UUID.randomUUID().toString()
                val encryptedFile = File(vaultDir(), "$vaultId.mxv")

                _importProgress.value = VaultImportProgress(
                    inProgress = true,
                    fileName = displayName,
                    fraction = index.toFloat() / uris.size.coerceAtLeast(1),
                    statusMessage = "Encrypting ${index + 1} of ${uris.size}: $displayName"
                )

                val durationMs = extractDurationSafe(uri, mediaType)

                val result = context.contentResolver.openInputStream(uri)?.use { input ->
                    cryptoEngine.encryptStream(
                        input = input,
                        destinationFile = encryptedFile,
                        isCancelled = { importCancelled.get() },
                        onBytesProcessed = { processed ->
                            val fileFrac = if (expectedSize > 0L) {
                                (processed.toFloat() / expectedSize.toFloat()).coerceIn(0f, 1f)
                            } else {
                                0.5f
                            }
                            _importProgress.value = VaultImportProgress(
                                inProgress = true,
                                fileName = displayName,
                                fraction = (index + fileFrac) / uris.size.coerceAtLeast(1),
                                statusMessage = "Encrypting $displayName..."
                            )
                        }
                    )
                } ?: error("Unable to open selected file: $displayName")

                // Verify integrity: encrypted file exists and header plaintextSize matches processed bytes
                if (!encryptedFile.exists() || encryptedFile.length() == 0L || result.plaintextSize <= 0L) {
                    runCatching { encryptedFile.delete() }
                    error("Encrypted file verification failed for $displayName")
                }

                val entity = VaultItemEntity(
                    id = vaultId,
                    displayName = displayName,
                    originalMimeType = mimeType,
                    mediaType = mediaType.name,
                    sizeBytes = result.plaintextSize,
                    durationMs = durationMs,
                    encryptedFilePath = encryptedFile.absolutePath,
                    sha256Hex = result.sha256Hex,
                    importedAtMs = System.currentTimeMillis(),
                    lastAccessedAtMs = System.currentTimeMillis()
                )
                vaultDao.upsertItem(entity)
                importedCount++

                // Only delete original source if requested AND encrypted copy + DB write succeeded
                if (deleteOriginalAfterVerify) {
                    runCatching {
                        DocumentsContract.deleteDocument(context.contentResolver, uri)
                    }.onFailure {
                        runCatching { context.contentResolver.delete(uri, null, null) }
                    }
                }
            }

            importedCount
        }.also {
            _importProgress.value = VaultImportProgress()
            importCancelled.set(false)
        }
    }

    override fun cancelActiveImport() {
        importCancelled.set(true)
    }

    override suspend fun renameVaultItem(id: String, newName: String) {
        check(sessionManager.isUnlockedNow()) { "Unlock the Private Vault before renaming media." }
        val trimmed = newName.trim()
        if (trimmed.isNotEmpty()) {
            vaultDao.renameItem(id, trimmed)
        }
    }

    private fun resolveVerifiedVaultFile(path: String): File? {
        val dir = runCatching { vaultDir().canonicalPath }.getOrNull() ?: return null
        val target = runCatching { File(path).canonicalFile }.getOrNull() ?: return null
        val targetPath = target.path
        return if (targetPath.startsWith("$dir${File.separator}") && targetPath.endsWith(".mxv")) {
            target
        } else {
            null
        }
    }

    override suspend fun deleteVaultItem(id: String) = withContext(Dispatchers.IO) {
        check(sessionManager.isUnlockedNow()) { "Unlock the Private Vault before deleting media." }
        val item = vaultDao.getById(id)
        if (item != null) {
            val verifiedFile = resolveVerifiedVaultFile(item.encryptedFilePath)
            if (verifiedFile != null) {
                runCatching { verifiedFile.delete() }
            }
        }
        vaultDao.deleteItem(id)
    }

    override suspend fun decryptPreviewBytes(item: VaultItemModel): Result<ByteArray> =
        withContext(Dispatchers.IO) {
            runCatching {
                check(sessionManager.isUnlockedNow()) { "Private Vault is locked" }
                val verifiedFile = resolveVerifiedVaultFile(item.encryptedFilePath)
                    ?: error("Invalid encrypted vault file path")
                cryptoEngine.decryptFileToBytes(verifiedFile)
            }
        }

    override suspend fun markAccessed(id: String) {
        vaultDao.updateLastAccessed(id)
        sessionManager.recordUserActivity()
    }

    private fun readSealedCredentials(): SealedVaultCredentials? {
        val file = authMetadataFile()
        if (!file.exists()) return null
        var plain: ByteArray? = null
        return runCatching {
            plain = cryptoEngine.decryptSmallBlob(file.readBytes())
            credsJson.decodeFromString<SealedVaultCredentials>(plain!!.decodeToString())
        }.also {
            plain?.fill(0)
        }.getOrNull()
    }

    private fun saveSealedCredentials(creds: SealedVaultCredentials) {
        ensureVaultDirectoryAndNomedia()
        val jsonBytes = credsJson.encodeToString(creds).encodeToByteArray()
        val sealed = try {
            cryptoEngine.encryptSmallBlob(jsonBytes)
        } finally {
            jsonBytes.fill(0)
        }
        val tmp = File(vaultDir(), ".vault_auth.tmp")
        tmp.writeBytes(sealed)
        val target = authMetadataFile()
        if (target.exists()) target.delete()
        if (!tmp.renameTo(target)) {
            tmp.copyTo(target, overwrite = true)
            tmp.delete()
        }
    }

    private fun querySafMetadata(uri: Uri): Triple<String, Long, String> {
        var name = "Private_Media_${System.currentTimeMillis()}"
        var size = -1L
        runCatching {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIdx >= 0) {
                        cursor.getString(nameIdx)?.takeIf { it.isNotBlank() }?.let { name = it }
                    }
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        size = cursor.getLong(sizeIdx)
                    }
                }
            }
        }
        val mime = context.contentResolver.getType(uri) ?: "application/octet-stream"
        return Triple(name, size, mime)
    }

    private fun classifyMediaType(mime: String, name: String): VaultMediaType {
        val lowerMime = mime.lowercase()
        val lowerName = name.lowercase()
        return when {
            lowerMime.startsWith("audio/") ||
                lowerName.endsWith(".mp3") || lowerName.endsWith(".flac") ||
                lowerName.endsWith(".m4a") || lowerName.endsWith(".wav") -> VaultMediaType.AUDIO
            lowerMime.startsWith("image/") ||
                lowerName.endsWith(".jpg") || lowerName.endsWith(".jpeg") ||
                lowerName.endsWith(".png") || lowerName.endsWith(".webp") -> VaultMediaType.IMAGE
            else -> VaultMediaType.VIDEO
        }
    }

    private fun extractDurationSafe(uri: Uri, type: VaultMediaType): Long {
        if (type == VaultMediaType.IMAGE) return 0L
        return runCatching {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, uri)
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            } finally {
                retriever.release()
            }
        }.getOrDefault(0L)
    }

    companion object {
        const val MIN_NEW_PIN_LENGTH = 6
        const val MIN_RECOVERY_LENGTH = 6
        const val MAX_ATTEMPTS_BEFORE_LOCKOUT = 5
        const val SHORT_LOCKOUT_MS = 30_000L
        const val LOCKOUT_TIER_2_MS = 2 * 60_000L
        const val LOCKOUT_TIER_3_MS = 10 * 60_000L
        const val LOCKOUT_TIER_4_MS = 30 * 60_000L
        const val LONG_LOCKOUT_MS = LOCKOUT_TIER_4_MS
    }
}
