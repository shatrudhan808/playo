package com.playvo.player.connectivity

import android.net.Uri
import android.util.Base64
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import com.playvo.player.data.local.dao.ConnectivityDao
import com.playvo.player.data.local.entity.NetworkLocationEntity
import com.playvo.player.data.local.entity.NetworkServerEntity
import com.playvo.player.domain.model.MediaItemModel
import com.playvo.player.domain.model.MediaType
import com.playvo.player.domain.model.NetworkLocationModel
import com.playvo.player.domain.model.NetworkServerModel
import com.playvo.player.domain.model.SmbAuthType
import com.playvo.player.domain.model.SmbEntryModel
import com.playvo.player.domain.repository.SmbRepository
import com.playvo.player.vault.VaultCryptoEngine
import com.hierynomus.msdtyp.AccessMask
import com.hierynomus.msfscc.FileAttributes
import com.hierynomus.mssmb2.SMB2CreateDisposition
import com.hierynomus.mssmb2.SMB2Dialect
import com.hierynomus.mssmb2.SMB2ShareAccess
import com.hierynomus.smbj.SMBClient
import com.hierynomus.smbj.SmbConfig
import com.hierynomus.smbj.auth.AuthenticationContext
import com.hierynomus.smbj.connection.Connection
import com.hierynomus.smbj.session.Session
import com.hierynomus.smbj.share.DiskShare
import com.hierynomus.smbj.share.File as SmbRemoteFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.EnumSet
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SmbCredentialVault @Inject constructor(
    private val cryptoEngine: VaultCryptoEngine
) {
    fun encryptSecret(secret: String): String {
        if (secret.isEmpty()) return ""
        val sealed = cryptoEngine.encryptSmallBlob(secret.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(sealed, Base64.NO_WRAP)
    }

    fun decryptSecret(encoded: String): String {
        if (encoded.isBlank()) return ""
        val raw = Base64.decode(encoded, Base64.NO_WRAP)
        val plain = cryptoEngine.decryptSmallBlob(raw)
        return try {
            String(plain, Charsets.UTF_8)
        } finally {
            plain.fill(0)
        }
    }
}

@Singleton
class SmbBrowserClient @Inject constructor() {

    private fun buildClient(signingRequired: Boolean): SMBClient {
        val config = SmbConfig.builder()
            .withDialects(
                SMB2Dialect.SMB_3_1_1,
                SMB2Dialect.SMB_3_0_2,
                SMB2Dialect.SMB_3_0,
                SMB2Dialect.SMB_2_1
            )
            .withMultiProtocolNegotiate(false)
            .withSigningRequired(signingRequired)
            .withDfsEnabled(false)
            .withTimeout(8, TimeUnit.SECONDS)
            .withSoTimeout(10, TimeUnit.SECONDS)
            .build()
        return SMBClient(config)
    }

    private val signedClient: SMBClient by lazy { buildClient(signingRequired = true) }
    private val guestClient: SMBClient by lazy { buildClient(signingRequired = false) }

    private fun clientForAuth(auth: AuthenticationContext): SMBClient =
        if (auth.username.isNullOrBlank()) guestClient else signedClient

    fun buildAuthContext(
        authType: SmbAuthType,
        username: String,
        password: String,
        domain: String
    ): AuthenticationContext {
        return when (authType) {
            SmbAuthType.GUEST -> AuthenticationContext.guest()
            SmbAuthType.CREDENTIALS -> AuthenticationContext(
                username.trim(),
                password.toCharArray(),
                domain.trim().ifBlank { null }
            )
        }
    }

    fun testAndVerifyShare(
        host: String,
        port: Int,
        shareName: String,
        auth: AuthenticationContext
    ): Result<List<String>> = runCatching {
        val targetHost = host.trim()
        validateSmbHostOrThrow(targetHost)
        val targetPort = port.takeIf { it in 1..65535 } ?: 445
        clientForAuth(auth).connect(targetHost, targetPort).use { conn ->
            val session = conn.authenticate(auth)
            session.use {
                val shares = shareName
                    .split(',')
                    .map { it.trim() }
                    .filter { it.isNotBlank() }
                if (shares.isEmpty()) {
                    return@runCatching emptyList()
                }
                val verified = mutableListOf<String>()
                shares.forEach { shareCandidate ->
                    val cleanShare = sanitizeShareName(shareCandidate)
                    val share = session.connectShare(cleanShare)
                    if (share is DiskShare) {
                        share.use {
                            share.list("")
                            verified += cleanShare
                        }
                    } else {
                        runCatching { share.close() }
                    }
                }
                verified
            }
        }
    }

    fun listDirectory(
        serverId: String,
        host: String,
        port: Int,
        shareName: String,
        remotePath: String,
        auth: AuthenticationContext
    ): Result<List<SmbEntryModel>> = runCatching {
        val targetHost = host.trim()
        validateSmbHostOrThrow(targetHost)
        val cleanShare = sanitizeShareName(shareName)
        val cleanPath = sanitizeSmbRelativePath(remotePath)

        clientForAuth(auth).connect(targetHost, port.takeIf { it in 1..65535 } ?: 445).use { conn ->
            conn.authenticate(auth).use { session ->
                val diskShare = session.connectShare(cleanShare) as? DiskShare
                    ?: error("Share '$cleanShare' is not a browsable disk share")
                diskShare.use { share ->
                    share.list(cleanPath)
                        .asSequence()
                        .filter { it.fileName != "." && it.fileName != ".." }
                        .map { info ->
                            val isDir = (info.fileAttributes and FileAttributes.FILE_ATTRIBUTE_DIRECTORY.value) != 0L
                            val childPath = if (cleanPath.isBlank()) info.fileName else "$cleanPath\\${info.fileName}"
                            val mime = if (isDir) "" else inferMimeFromName(info.fileName)
                            SmbEntryModel(
                                serverId = serverId,
                                shareName = cleanShare,
                                path = childPath.replace('\\', '/'),
                                name = info.fileName,
                                isDirectory = isDir,
                                sizeBytes = if (isDir) 0L else info.endOfFile,
                                modifiedAtMs = info.lastWriteTime.toEpochMillis(),
                                mimeType = mime,
                                isMediaFile = !isDir && isSupportedMediaExtension(info.fileName)
                            )
                        }
                        .filter { it.isDirectory || it.isMediaFile }
                        .sortedWith(compareByDescending<SmbEntryModel> { it.isDirectory }.thenBy { it.name.lowercase(Locale.US) })
                        .toList()
                }
            }
        }
    }

    fun openFileHandle(
        host: String,
        port: Int,
        shareName: String,
        remotePath: String,
        auth: AuthenticationContext
    ): SmbOpenedFile {
        val targetHost = host.trim()
        validateSmbHostOrThrow(targetHost)
        val cleanShare = sanitizeShareName(shareName)
        val smbPath = sanitizeSmbRelativePath(remotePath)
        val conn = clientForAuth(auth).connect(targetHost, port.takeIf { it in 1..65535 } ?: 445)
        try {
            val session = conn.authenticate(auth)
            val share = session.connectShare(cleanShare) as? DiskShare
                ?: throw IOException("SMB share '$cleanShare' is not a disk share")
            val file = share.openFile(
                smbPath,
                EnumSet.of(AccessMask.GENERIC_READ),
                null,
                SMB2ShareAccess.ALL,
                SMB2CreateDisposition.FILE_OPEN,
                null
            )
            val totalLen = file.fileInformation.standardInformation.endOfFile
            return SmbOpenedFile(conn, session, share, file, totalLen)
        } catch (t: Throwable) {
            runCatching { conn.close() }
            throw t
        }
    }

    companion object {
        private val VIDEO_EXT = setOf("mp4", "m4v", "mkv", "webm", "mov", "avi", "ts", "3gp")
        private val AUDIO_EXT = setOf("mp3", "m4a", "aac", "flac", "wav", "ogg", "opus", "alac")

        fun validateSmbHostOrThrow(host: String) {
            val clean = host.trim()
            require(clean.isNotBlank()) { "NAS host address is required" }
            if (NetworkStreamValidator.isBlockedSsrfHost(clean)) {
                throw SecurityException("Blocked loopback or metadata SMB host: $clean")
            }
            val resolved = runCatching { java.net.InetAddress.getAllByName(clean) }.getOrNull()
            if (resolved != null && resolved.any { NetworkStreamValidator.isBlockedInetAddress(it) }) {
                throw SecurityException("SMB host resolves to a blocked loopback or metadata address.")
            }
        }

        fun sanitizeShareName(shareName: String): String {
            val clean = shareName.trim()
            require(clean.isNotBlank()) { "SMB share name is required" }
            require(!clean.contains('/') && !clean.contains('\\') && clean != "." && clean != "..") {
                "Invalid SMB share name"
            }
            require(clean.none { it.code < 0x20 }) { "Invalid control characters in SMB share name" }
            return clean
        }

        fun sanitizeSmbRelativePath(rawPath: String): String {
            val normalized = rawPath.trim().replace('\\', '/').trim('/')
            require(normalized.none { it.code < 0x20 }) { "Invalid control characters in SMB path" }
            if (normalized.isEmpty()) return ""
            val segments = normalized.split('/')
            for (seg in segments) {
                if (seg.isEmpty() || seg == "." || seg == "..") {
                    throw SecurityException("Blocked invalid SMB path segment: '$seg'")
                }
            }
            return segments.joinToString("\\")
        }

        fun isSupportedMediaExtension(fileName: String): Boolean {
            val ext = fileName.substringAfterLast('.', "").lowercase(Locale.US)
            return ext in VIDEO_EXT || ext in AUDIO_EXT
        }

        fun isVideoExtension(fileName: String): Boolean {
            val ext = fileName.substringAfterLast('.', "").lowercase(Locale.US)
            return ext in VIDEO_EXT
        }

        fun inferMimeFromName(fileName: String): String {
            return when (fileName.substringAfterLast('.', "").lowercase(Locale.US)) {
                "mp4", "m4v" -> "video/mp4"
                "mkv" -> "video/x-matroska"
                "webm" -> "video/webm"
                "mov" -> "video/quicktime"
                "avi" -> "video/x-msvideo"
                "ts" -> "video/mp2t"
                "mp3" -> "audio/mpeg"
                "m4a", "aac" -> "audio/mp4"
                "flac" -> "audio/flac"
                "ogg", "opus" -> "audio/ogg"
                "wav" -> "audio/wav"
                else -> "application/octet-stream"
            }
        }
    }
}

data class SmbOpenedFile(
    val connection: Connection,
    val session: Session,
    val share: DiskShare,
    val file: SmbRemoteFile,
    val lengthBytes: Long
) {
    fun closeQuietly() {
        runCatching { file.close() }
        runCatching { share.close() }
        runCatching { session.close() }
        runCatching { connection.close() }
    }
}

@UnstableApi
class SmbMediaDataSource(
    private val resolveOpenHandle: (uri: Uri) -> SmbOpenedFile
) : BaseDataSource(/* isNetwork = */ true) {

    private var activeUri: Uri? = null
    private var handle: SmbOpenedFile? = null
    private var readPosition: Long = 0L
    private var bytesRemaining: Long = 0L
    private var opened: Boolean = false

    override fun open(dataSpec: DataSpec): Long {
        val uri = dataSpec.uri
        if (!uri.scheme.equals(SMB_SCHEME, ignoreCase = true)) {
            throw IOException("Unsupported scheme for SmbMediaDataSource: ${uri.scheme}")
        }
        transferInitializing(dataSpec)
        val openedFile = resolveOpenHandle(uri)
        if (dataSpec.position > openedFile.lengthBytes) {
            openedFile.closeQuietly()
            throw IOException("SMB seek offset beyond EOF")
        }
        activeUri = uri
        handle = openedFile
        readPosition = dataSpec.position
        bytesRemaining = if (dataSpec.length != C.LENGTH_UNSET.toLong()) {
            dataSpec.length
        } else {
            (openedFile.lengthBytes - dataSpec.position).coerceAtLeast(0L)
        }
        opened = true
        transferStarted(dataSpec)
        return bytesRemaining
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        val current = handle ?: return C.RESULT_END_OF_INPUT
        if (bytesRemaining <= 0L) return C.RESULT_END_OF_INPUT
        val toRead = minOf(length.toLong(), bytesRemaining).toInt()
        val read = current.file.read(buffer, readPosition, offset, toRead)
        if (read <= 0) return C.RESULT_END_OF_INPUT
        readPosition += read
        bytesRemaining -= read
        bytesTransferred(read)
        return read
    }

    override fun getUri(): Uri? = activeUri

    override fun close() {
        activeUri = null
        handle?.closeQuietly()
        handle = null
        if (opened) {
            opened = false
            transferEnded()
        }
    }

    companion object {
        const val SMB_SCHEME = "smb"

        fun uriFor(serverId: String, shareName: String, remotePath: String): Uri {
            val cleanShare = shareName.trim('/')
            val cleanPath = remotePath.trim('/')
            return Uri.Builder()
                .scheme(SMB_SCHEME)
                .authority(serverId)
                .appendPath(cleanShare)
                .appendEncodedPath(Uri.encode(cleanPath, "/"))
                .build()
        }
    }
}

@Singleton
class SmbRepositoryImpl @Inject constructor(
    private val connectivityDao: ConnectivityDao,
    private val credentialVault: SmbCredentialVault,
    private val smbClient: SmbBrowserClient
) : SmbRepository {

    override fun observeServers(): Flow<List<NetworkServerModel>> =
        connectivityDao.observeServers().map { rows -> rows.map { it.toDomain() } }

    override fun observeLocations(serverId: String?): Flow<List<NetworkLocationModel>> =
        connectivityDao.observeLocations(serverId).map { rows -> rows.map { it.toDomain() } }

    override suspend fun getServer(serverId: String): NetworkServerModel? =
        connectivityDao.getServerById(serverId)?.toDomain()

    override suspend fun testConnection(
        host: String,
        port: Int,
        shareName: String,
        domain: String,
        username: String,
        password: String,
        authType: SmbAuthType
    ): Result<List<String>> = withContext(Dispatchers.IO) {
        val auth = smbClient.buildAuthContext(authType, username, password, domain)
        smbClient.testAndVerifyShare(host, port, shareName, auth)
    }

    override suspend fun saveServer(
        id: String?,
        name: String,
        host: String,
        port: Int,
        shareName: String,
        domain: String,
        username: String,
        password: String?,
        authType: SmbAuthType
    ): Result<NetworkServerModel> = withContext(Dispatchers.IO) {
        val cleanHost = host.trim()
        val cleanShare = shareName.trim()
        if (cleanHost.isBlank()) return@withContext Result.failure(IllegalArgumentException("Host or IP is required"))
        if (cleanShare.isBlank()) return@withContext Result.failure(IllegalArgumentException("Share name is required"))
        runCatching { SmbBrowserClient.validateSmbHostOrThrow(cleanHost) }
            .onFailure { return@withContext Result.failure(it) }

        val existing = id?.let { connectivityDao.getServerById(it) }
        val serverId = existing?.id ?: "smb_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val sealedSecret = when {
            authType == SmbAuthType.GUEST -> ""
            !password.isNullOrEmpty() -> credentialVault.encryptSecret(password)
            else -> existing?.encryptedSecretBase64.orEmpty()
        }

        val entity = NetworkServerEntity(
            id = serverId,
            name = name.trim().ifBlank { cleanHost },
            host = cleanHost,
            port = port.takeIf { it in 1..65535 } ?: 445,
            shareName = cleanShare,
            domain = domain.trim(),
            username = if (authType == SmbAuthType.GUEST) "guest" else username.trim(),
            authType = authType.name,
            encryptedSecretBase64 = sealedSecret,
            lastConnectedAtMs = existing?.lastConnectedAtMs ?: 0L,
            lastStatusMessage = existing?.lastStatusMessage ?: "Saved"
        )
        connectivityDao.upsertServer(entity)
        Result.success(entity.toDomain())
    }

    override suspend fun deleteServer(serverId: String) = withContext(Dispatchers.IO) {
        connectivityDao.deleteServer(serverId)
    }

    override suspend fun listShares(serverId: String): Result<List<String>> = withContext(Dispatchers.IO) {
        val server = connectivityDao.getServerById(serverId)
            ?: return@withContext Result.failure(IllegalArgumentException("NAS server not found"))
        val auth = resolveAuth(server)
        smbClient.testAndVerifyShare(server.host, server.port, server.shareName, auth).onSuccess {
            connectivityDao.upsertServer(
                server.copy(lastConnectedAtMs = System.currentTimeMillis(), lastStatusMessage = "Connected (SMB2/3)")
            )
        }.onFailure { err ->
            connectivityDao.upsertServer(
                server.copy(lastStatusMessage = err.localizedMessage ?: "Connection failed")
            )
        }
    }

    override suspend fun listDirectory(
        serverId: String,
        shareName: String,
        remotePath: String
    ): Result<List<SmbEntryModel>> = withContext(Dispatchers.IO) {
        val server = connectivityDao.getServerById(serverId)
            ?: return@withContext Result.failure(IllegalArgumentException("NAS server not found"))
        val auth = resolveAuth(server)
        smbClient.listDirectory(
            serverId = serverId,
            host = server.host,
            port = server.port,
            shareName = shareName.ifBlank { server.shareName.substringBefore(',').trim() },
            remotePath = remotePath,
            auth = auth
        ).onSuccess {
            connectivityDao.upsertServer(
                server.copy(lastConnectedAtMs = System.currentTimeMillis(), lastStatusMessage = "Connected")
            )
        }
    }

    override suspend fun toggleFavoriteLocation(
        serverId: String,
        shareName: String,
        remotePath: String,
        label: String
    ) = withContext(Dispatchers.IO) {
        val existing = connectivityDao.findLocation(serverId, shareName, remotePath)
        connectivityDao.upsertLocation(
            NetworkLocationEntity(
                id = existing?.id ?: 0L,
                serverId = serverId,
                shareName = shareName,
                remotePath = remotePath,
                label = label.ifBlank { "/$shareName/${remotePath.trim('/')}".trimEnd('/') },
                isFavorite = !(existing?.isFavorite ?: false),
                lastVisitedAtMs = System.currentTimeMillis()
            )
        )
        Unit
    }

    override suspend fun recordVisitedLocation(
        serverId: String,
        shareName: String,
        remotePath: String,
        label: String
    ) = withContext(Dispatchers.IO) {
        val existing = connectivityDao.findLocation(serverId, shareName, remotePath)
        connectivityDao.upsertLocation(
            NetworkLocationEntity(
                id = existing?.id ?: 0L,
                serverId = serverId,
                shareName = shareName,
                remotePath = remotePath,
                label = label.ifBlank { "/$shareName/${remotePath.trim('/')}".trimEnd('/') },
                isFavorite = existing?.isFavorite ?: false,
                lastVisitedAtMs = System.currentTimeMillis()
            )
        )
        Unit
    }

    override suspend fun buildPlaybackMediaItem(
        serverId: String,
        shareName: String,
        entry: SmbEntryModel
    ): Result<MediaItemModel> = withContext(Dispatchers.IO) {
        val server = connectivityDao.getServerById(serverId)
            ?: return@withContext Result.failure(IllegalArgumentException("NAS server not found"))
        val smbUri = SmbMediaDataSource.uriFor(server.id, shareName, entry.path).toString()
        val isVideo = SmbBrowserClient.isVideoExtension(entry.name)
        Result.success(
            MediaItemModel(
                id = "smb_${server.id}_${entry.path.hashCode().toUInt()}",
                mediaStoreId = 0L,
                uriString = smbUri,
                title = entry.name.substringBeforeLast('.'),
                artist = server.name,
                album = shareName,
                albumId = 0L,
                folderName = shareName,
                folderPath = entry.path.substringBeforeLast('/', ""),
                durationMs = 0L,
                sizeBytes = entry.sizeBytes,
                mimeType = entry.mimeType.ifBlank { SmbBrowserClient.inferMimeFromName(entry.name) },
                dateAddedSec = entry.modifiedAtMs / 1000L,
                type = if (isVideo) MediaType.VIDEO else MediaType.AUDIO,
                isSafDocument = false
            )
        )
    }

    suspend fun openMediaStreamForUri(uri: Uri): SmbOpenedFile {
        val serverId = uri.host ?: throw IOException("Missing SMB server ID")
        val server = connectivityDao.getServerById(serverId)
            ?: throw IOException("SMB server configuration not found: $serverId")
        val segments = uri.pathSegments
        if (segments.isEmpty()) throw IOException("Missing SMB share/path in URI")
        val shareName = SmbBrowserClient.sanitizeShareName(segments.first())
        val remotePath = SmbBrowserClient.sanitizeSmbRelativePath(segments.drop(1).joinToString("/"))
        val auth = resolveAuth(server)
        return smbClient.openFileHandle(server.host, server.port, shareName, remotePath, auth)
    }

    private fun resolveAuth(server: NetworkServerEntity): AuthenticationContext {
        val authType = enumValues<SmbAuthType>().firstOrNull { it.name == server.authType } ?: SmbAuthType.CREDENTIALS
        val password = if (authType == SmbAuthType.GUEST) "" else credentialVault.decryptSecret(server.encryptedSecretBase64)
        return smbClient.buildAuthContext(authType, server.username, password, server.domain)
    }
}
