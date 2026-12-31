package com.playvo.player.connectivity

import android.content.Context
import android.net.Uri
import android.util.Base64
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.TransferListener
import com.playvo.player.data.local.dao.ConnectivityDao
import com.playvo.player.data.local.dao.VaultDao
import com.playvo.player.data.local.entity.NetworkStreamHistoryEntity
import com.playvo.player.domain.model.MediaItemModel
import com.playvo.player.domain.model.MediaType
import com.playvo.player.domain.model.NetworkStreamModel
import com.playvo.player.domain.model.StreamProtocol
import com.playvo.player.domain.model.StreamValidationResult
import com.playvo.player.domain.repository.NetworkStreamRepository
import com.playvo.player.vault.VaultCryptoEngine
import com.playvo.player.vault.VaultMediaDataSource
import com.playvo.player.vault.VaultSessionManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.Dns
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.json.JSONObject
import java.io.IOException
import java.io.InputStream
import java.net.InetAddress
import java.net.URI
import java.net.UnknownHostException
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class NetworkStreamValidator @Inject constructor() {

    fun validate(rawUrl: String, allowInsecureHttp: Boolean): StreamValidationResult {
        val trimmed = rawUrl.trim()
        if (trimmed.isBlank()) {
            return StreamValidationResult(
                isValid = false,
                normalizedUrl = "",
                sanitizedDisplayUrl = "",
                protocol = StreamProtocol.HTTPS,
                errorMessage = "Enter a media stream URL."
            )
        }
        val uri = runCatching { URI(trimmed) }.getOrNull()
            ?: return StreamValidationResult(
                isValid = false,
                normalizedUrl = trimmed,
                sanitizedDisplayUrl = trimmed,
                protocol = StreamProtocol.HTTPS,
                errorMessage = "Malformed URL syntax."
            )

        val scheme = uri.scheme?.lowercase(Locale.US).orEmpty()
        if (scheme !in setOf("https", "http", "rtsp")) {
            return StreamValidationResult(
                isValid = false,
                normalizedUrl = trimmed,
                sanitizedDisplayUrl = trimmed,
                protocol = StreamProtocol.HTTPS,
                errorMessage = "Only HTTPS, HTTP, HLS, DASH, and RTSP URLs are supported."
            )
        }

        val host = uri.host?.lowercase(Locale.US).orEmpty()
        if (host.isBlank()) {
            return StreamValidationResult(
                isValid = false,
                normalizedUrl = trimmed,
                sanitizedDisplayUrl = trimmed,
                protocol = StreamProtocol.HTTPS,
                errorMessage = "URL is missing a host name or IP."
            )
        }

        if (isBlockedSsrfHost(host)) {
            return StreamValidationResult(
                isValid = false,
                normalizedUrl = trimmed,
                sanitizedDisplayUrl = sanitizeDisplayUrl(uri),
                protocol = StreamProtocol.HTTPS,
                errorMessage = "Loopback and cloud metadata addresses are blocked for security."
            )
        }

        val lowerPath = uri.path.orEmpty().lowercase(Locale.US)
        val protocol = when {
            scheme == "rtsp" -> StreamProtocol.RTSP
            lowerPath.endsWith(".m3u8") || trimmed.contains(".m3u8", ignoreCase = true) -> StreamProtocol.HLS
            lowerPath.endsWith(".mpd") || trimmed.contains(".mpd", ignoreCase = true) -> StreamProtocol.DASH
            scheme == "http" -> StreamProtocol.HTTP
            else -> StreamProtocol.HTTPS
        }

        val warnings = mutableListOf<String>()
        if (!uri.userInfo.isNullOrBlank()) {
            warnings += "Embedded URL credentials will be masked in history."
        }
        val isHttpPlain = scheme == "http"
        if (isHttpPlain && !allowInsecureHttp) {
            return StreamValidationResult(
                isValid = false,
                normalizedUrl = trimmed,
                sanitizedDisplayUrl = sanitizeDisplayUrl(uri),
                protocol = protocol,
                warnings = warnings,
                requiresHttpOptIn = true,
                errorMessage = "Cleartext HTTP requires explicit opt-in below (prefer HTTPS)."
            )
        }
        if (isHttpPlain) {
            warnings += "Unencrypted HTTP stream enabled by user."
        }

        return StreamValidationResult(
            isValid = true,
            normalizedUrl = trimmed,
            sanitizedDisplayUrl = sanitizeDisplayUrl(uri),
            protocol = protocol,
            warnings = warnings,
            requiresHttpOptIn = isHttpPlain
        )
    }

    companion object {
        private val BLOCKED_HOSTNAMES = setOf(
            "localhost",
            "ip6-localhost",
            "ip6-loopback",
            "metadata.google.internal",
            "metadata",
            "169.254.169.254",
            "100.100.100.200",
            "0.0.0.0",
            "::1",
            "::"
        )

        fun isBlockedSsrfHost(host: String): Boolean {
            val clean = host.trim().trim('[', ']').substringBefore('%').lowercase(Locale.US)
            if (clean.isEmpty()) return true
            if (clean in BLOCKED_HOSTNAMES ||
                clean.endsWith(".localhost") ||
                clean.endsWith(".internal") ||
                clean.endsWith(".local")
            ) {
                return true
            }
            if (clean == "127.0.0.1" || clean.startsWith("127.") || clean.startsWith("169.254.")) return true

            val looksLikeIpLiteral =
                clean.contains(':') ||
                    clean.matches(Regex("^[0-9.]+$")) ||
                    clean.matches(Regex("^0x[0-9a-f]+$"))
            if (looksLikeIpLiteral) {
                val parsed = runCatching { InetAddress.getByName(clean) }.getOrNull() ?: return true
                if (isBlockedInetAddress(parsed)) {
                    return true
                }
            }
            return false
        }

        fun isBlockedInetAddress(addr: InetAddress): Boolean {
            if (addr.isLoopbackAddress ||
                addr.isAnyLocalAddress ||
                addr.isLinkLocalAddress ||
                addr.isMulticastAddress
            ) {
                return true
            }
            val raw = addr.address
            if (raw.size == 4) {
                val b0 = raw[0].toInt() and 0xFF
                val b1 = raw[1].toInt() and 0xFF
                val b2 = raw[2].toInt() and 0xFF
                val b3 = raw[3].toInt() and 0xFF
                // 127.0.0.0/8, 0.0.0.0/8, 169.254.0.0/16, 100.100.100.200
                if (b0 == 127 || b0 == 0) return true
                if (b0 == 169 && b1 == 254) return true
                if (b0 == 100 && b1 == 100 && b2 == 100 && b3 == 200) return true
            } else if (raw.size == 16) {
                val b0 = raw[0].toInt() and 0xFF
                // IPv6 unique local fc00::/7
                if ((b0 and 0xFE) == 0xFC) return true
            }
            return false
        }

        fun isPrivateLanInetAddress(addr: InetAddress): Boolean {
            val raw = addr.address
            if (raw.size == 4) {
                val b0 = raw[0].toInt() and 0xFF
                val b1 = raw[1].toInt() and 0xFF
                // 10.0.0.0/8, 172.16.0.0/12, 192.168.0.0/16
                if (b0 == 10) return true
                if (b0 == 172 && b1 in 16..31) return true
                if (b0 == 192 && b1 == 168) return true
            }
            return false
        }

        fun validateResolvedHostOrThrow(host: String, blockPrivateLan: Boolean = false): List<InetAddress> {
            if (isBlockedSsrfHost(host)) {
                throw IOException("Blocked stream host for security: $host")
            }
            val addrs = runCatching { InetAddress.getAllByName(host) }.getOrElse {
                throw UnknownHostException("Unable to resolve host: $host")
            }
            if (addrs.isEmpty() || addrs.any { isBlockedInetAddress(it) }) {
                throw IOException("Stream target resolves to a blocked loopback or metadata address.")
            }
            if (blockPrivateLan && addrs.any { isPrivateLanInetAddress(it) }) {
                throw IOException("Blocked redirect from public stream host into private LAN address.")
            }
            return addrs.toList()
        }

        fun sanitizeDisplayUrl(uri: URI): String {
            return runCatching {
                URI(uri.scheme, null, uri.host, uri.port, uri.path, uri.query, null).toString()
            }.getOrDefault(uri.toString())
        }

        fun parseHeadersText(raw: String): Map<String, String> {
            val result = linkedMapOf<String, String>()
            raw.lineSequence().forEach { line ->
                val idx = line.indexOf(':')
                if (idx > 0) {
                    val key = line.substring(0, idx).trim()
                    val value = line.substring(idx + 1).trim()
                    if (key.isNotBlank() && value.isNotBlank() && !key.contains('\r') && !key.contains('\n')) {
                        result[key] = value
                    }
                }
            }
            return result
        }

        fun redactHeadersSummary(headers: Map<String, String>): String {
            if (headers.isEmpty()) return ""
            return headers.keys.joinToString(", ") { "$it: [protected]" }
        }
    }
}

@Singleton
class NetworkStreamRepositoryImpl @Inject constructor(
    private val connectivityDao: ConnectivityDao,
    private val validator: NetworkStreamValidator,
    private val cryptoEngine: VaultCryptoEngine
) : NetworkStreamRepository {

    override fun observeStreams(): Flow<List<NetworkStreamModel>> =
        connectivityDao.observeStreams().map { rows -> rows.map { it.toDomain() } }

    override fun validateStreamUrl(rawUrl: String, allowInsecureHttp: Boolean): StreamValidationResult =
        validator.validate(rawUrl, allowInsecureHttp)

    override suspend fun addOrUpdateStream(
        title: String,
        rawUrl: String,
        headersRaw: String,
        allowInsecureHttp: Boolean
    ): Result<NetworkStreamModel> = withContext(Dispatchers.IO) {
        val check = validator.validate(rawUrl, allowInsecureHttp)
        if (!check.isValid) {
            return@withContext Result.failure(IllegalArgumentException(check.errorMessage ?: "Invalid stream URL"))
        }

        val parsedUri = runCatching { URI(check.normalizedUrl) }.getOrNull()
        val parsedHeaders = NetworkStreamValidator.parseHeadersText(headersRaw).toMutableMap()
        if (parsedUri != null && !parsedUri.userInfo.isNullOrBlank()) {
            val hasAuthHeader = parsedHeaders.keys.any { it.equals("Authorization", ignoreCase = true) }
            if (!hasAuthHeader) {
                val basic = Base64.encodeToString(
                    parsedUri.userInfo.toByteArray(Charsets.UTF_8),
                    Base64.NO_WRAP
                )
                parsedHeaders["Authorization"] = "Basic $basic"
            }
        }
        val storedUrl = parsedUri?.let { NetworkStreamValidator.sanitizeDisplayUrl(it) } ?: check.normalizedUrl
        val summary = NetworkStreamValidator.redactHeadersSummary(parsedHeaders)
        val sealedHeaders = if (parsedHeaders.isNotEmpty()) {
            val json = JSONObject(parsedHeaders as Map<*, *>).toString()
            val sealed = cryptoEngine.encryptSmallBlob(json.toByteArray(Charsets.UTF_8))
            Base64.encodeToString(sealed, Base64.NO_WRAP)
        } else {
            ""
        }

        val existing = connectivityDao.getStreamByUrl(storedUrl)
        val streamId = existing?.id ?: "stream_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val inferredTitle = title.trim().ifBlank {
            Uri.parse(storedUrl).lastPathSegment?.takeIf { it.isNotBlank() }
                ?: Uri.parse(storedUrl).host
                ?: "Network Stream"
        }

        val entity = NetworkStreamHistoryEntity(
            id = streamId,
            title = inferredTitle,
            url = storedUrl,
            protocol = check.protocol.name,
            customHeadersSummary = summary,
            encryptedHeadersBase64 = sealedHeaders,
            allowInsecureHttp = allowInsecureHttp,
            isFavorite = existing?.isFavorite ?: false,
            lastPlayedAtMs = System.currentTimeMillis(),
            lastPositionMs = existing?.lastPositionMs ?: 0L,
            playCount = (existing?.playCount ?: 0) + 1
        )
        connectivityDao.upsertStream(entity)
        Result.success(entity.toDomain())
    }

    override suspend fun toggleFavorite(streamId: String) = withContext(Dispatchers.IO) {
        val existing = connectivityDao.getStreamById(streamId) ?: return@withContext
        connectivityDao.upsertStream(existing.copy(isFavorite = !existing.isFavorite))
    }

    override suspend fun deleteStream(streamId: String) = withContext(Dispatchers.IO) {
        connectivityDao.deleteStream(streamId)
    }

    override suspend fun clearHistory() = withContext(Dispatchers.IO) {
        connectivityDao.clearNonFavoriteStreams()
    }

    override suspend fun recordPlayed(streamId: String, positionMs: Long) = withContext(Dispatchers.IO) {
        val existing = connectivityDao.getStreamById(streamId) ?: return@withContext
        connectivityDao.upsertStream(
            existing.copy(
                lastPlayedAtMs = System.currentTimeMillis(),
                lastPositionMs = positionMs.coerceAtLeast(0L),
                playCount = existing.playCount + 1
            )
        )
    }

    override fun toPlayableMediaItem(stream: NetworkStreamModel): MediaItemModel {
        val mime = when (stream.protocol) {
            StreamProtocol.HLS -> "application/x-mpegURL"
            StreamProtocol.DASH -> "application/dash+xml"
            StreamProtocol.RTSP -> "application/x-rtsp"
            StreamProtocol.HTTP, StreamProtocol.HTTPS -> {
                val lower = stream.url.lowercase(Locale.US)
                if (lower.endsWith(".mp3") || lower.endsWith(".aac") || lower.endsWith(".m4a")) "audio/mpeg"
                else "video/mp4"
            }
        }
        val mediaType = if (mime.startsWith("audio/")) MediaType.AUDIO else MediaType.VIDEO
        return MediaItemModel(
            id = stream.id,
            mediaStoreId = 0L,
            uriString = stream.url,
            title = stream.title,
            artist = stream.protocol.label,
            album = Uri.parse(stream.url).host.orEmpty(),
            albumId = 0L,
            folderName = "Network Stream",
            folderPath = stream.protocol.name,
            durationMs = 0L,
            sizeBytes = 0L,
            mimeType = mime,
            dateAddedSec = stream.lastPlayedAtMs / 1000L,
            type = mediaType,
            isFavorite = stream.isFavorite,
            lastPositionMs = stream.lastPositionMs,
            playCount = stream.playCount
        )
    }

    override suspend fun resolveHeadersForUri(uriString: String): Map<String, String> = withContext(Dispatchers.IO) {
        val entity = connectivityDao.getStreamByUrl(uriString) ?: return@withContext emptyMap()
        if (entity.encryptedHeadersBase64.isBlank()) return@withContext emptyMap()
        runCatching {
            val raw = Base64.decode(entity.encryptedHeadersBase64, Base64.NO_WRAP)
            val plain = cryptoEngine.decryptSmallBlob(raw)
            val json = JSONObject(String(plain, Charsets.UTF_8))
            plain.fill(0)
            buildMap {
                json.keys().forEach { k -> put(k, json.optString(k)) }
            }
        }.getOrDefault(emptyMap())
    }
}

@UnstableApi
@Singleton
class DelegatingMedia3DataSourceFactory @Inject constructor(
    @ApplicationContext private val context: Context,
    private val vaultCryptoEngine: VaultCryptoEngine,
    private val vaultSessionManager: VaultSessionManager,
    private val vaultDao: VaultDao,
    private val smbRepository: SmbRepositoryImpl,
    private val networkStreamRepository: NetworkStreamRepository
) : DataSource.Factory {

    private val ssrfSafeHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .dns(
            object : Dns {
                override fun lookup(hostname: String): List<InetAddress> {
                    if (NetworkStreamValidator.isBlockedSsrfHost(hostname)) {
                        throw UnknownHostException("Blocked stream host: $hostname")
                    }
                    val resolved = Dns.SYSTEM.lookup(hostname)
                    if (resolved.isEmpty() || resolved.any { NetworkStreamValidator.isBlockedInetAddress(it) }) {
                        throw UnknownHostException("Refusing loopback or metadata address for $hostname")
                    }
                    return resolved
                }
            }
        )
        .build()

    private val defaultDataSourceFactory = DefaultDataSource.Factory(
        context,
        DefaultHttpDataSource.Factory().setUserAgent("Playo/1.0 (Android)")
    )

    override fun createDataSource(): DataSource {
        return RoutingDataSource(
            defaultDataSource = defaultDataSourceFactory.createDataSource(),
            vaultDataSource = VaultMediaDataSource(
                cryptoEngine = vaultCryptoEngine,
                sessionManager = vaultSessionManager,
                resolveEncryptedFilePath = { id ->
                    runBlocking(Dispatchers.IO) {
                        withTimeout(5_000L) { vaultDao.getById(id)?.encryptedFilePath }
                    }
                }
            ),
            smbDataSource = SmbMediaDataSource { uri ->
                runBlocking(Dispatchers.IO) {
                    withTimeout(10_000L) { smbRepository.openMediaStreamForUri(uri) }
                }
            },
            resolveHeaders = { uriString ->
                runBlocking(Dispatchers.IO) {
                    withTimeout(5_000L) { networkStreamRepository.resolveHeadersForUri(uriString) }
                }
            },
            httpDataSource = SsrfSafeOkHttpDataSource(ssrfSafeHttpClient)
        )
    }

    private class SsrfSafeOkHttpDataSource(
        private val client: OkHttpClient
    ) : BaseDataSource(/* isNetwork = */ true) {

        private val customHeaders = linkedMapOf<String, String>()
        private var activeUri: Uri? = null
        private var response: Response? = null
        private var inputStream: InputStream? = null
        private var bytesRemaining: Long = C.LENGTH_UNSET.toLong()
        private var opened = false

        fun clearCustomHeaders() {
            customHeaders.clear()
        }

        fun putCustomHeader(name: String, value: String) {
            if (!name.contains('\r') && !name.contains('\n') && !value.contains('\r') && !value.contains('\n')) {
                customHeaders[name] = value
            }
        }

        override fun open(dataSpec: DataSpec): Long {
            val initialUri = dataSpec.uri
            val initialHost = initialUri.host.orEmpty()
            val initialAddrs = NetworkStreamValidator.validateResolvedHostOrThrow(initialHost)
            val initialIsPublic = initialAddrs.none { NetworkStreamValidator.isPrivateLanInetAddress(it) }

            transferInitializing(dataSpec)
            val pos = dataSpec.position
            val len = dataSpec.length
            val rangeValue = if (pos > 0L || len != C.LENGTH_UNSET.toLong()) {
                if (len != C.LENGTH_UNSET.toLong()) "bytes=$pos-${pos + len - 1L}" else "bytes=$pos-"
            } else {
                null
            }

            var currentUrl = initialUri.toString()
            var isSameOrigin = true
            var callResponse: Response? = null
            var redirects = 0

            while (true) {
                val parsed = currentUrl.toHttpUrlOrNull()
                    ?: throw IOException("Malformed stream URL")
                val reqBuilder = Request.Builder()
                    .url(parsed)
                    .header("User-Agent", "Playo/1.0 (Android)")
                if (isSameOrigin) {
                    customHeaders.forEach { (k, v) -> reqBuilder.header(k, v) }
                }
                if (rangeValue != null) {
                    reqBuilder.header("Range", rangeValue)
                }

                val resp = client.newCall(reqBuilder.build()).execute()
                if (resp.isRedirect) {
                    val location = resp.header("Location")
                    resp.close()
                    if (location.isNullOrBlank() || redirects >= MAX_REDIRECTS) {
                        throw IOException("Invalid or excessive stream redirects")
                    }
                    val nextUrl = parsed.resolve(location)
                        ?: throw IOException("Malformed redirect URL")
                    val nextScheme = nextUrl.scheme.lowercase(Locale.US)
                    if (nextScheme != "http" && nextScheme != "https") {
                        throw IOException("Blocked redirect scheme: $nextScheme")
                    }
                    if (parsed.isHttps && nextScheme == "http") {
                        throw IOException("Blocked HTTPS downgrade redirect")
                    }
                    NetworkStreamValidator.validateResolvedHostOrThrow(
                        host = nextUrl.host,
                        blockPrivateLan = initialIsPublic
                    )
                    if (isSameOrigin &&
                        (!nextUrl.host.equals(initialHost, ignoreCase = true) ||
                            nextUrl.port != (if (initialUri.port > 0) initialUri.port else parsed.port) ||
                            !nextScheme.equals(initialUri.scheme, ignoreCase = true))
                    ) {
                        // Strip custom credentials/headers on cross-origin redirect
                        isSameOrigin = false
                    }
                    currentUrl = nextUrl.toString()
                    redirects++
                    continue
                }
                callResponse = resp
                break
            }

            if (!callResponse.isSuccessful) {
                val code = callResponse.code
                callResponse.close()
                throw IOException("HTTP error code $code")
            }

            val body = callResponse.body ?: run {
                callResponse.close()
                throw IOException("Empty HTTP response body")
            }

            val contentLength = body.contentLength()
            bytesRemaining = if (len != C.LENGTH_UNSET.toLong()) {
                len
            } else if (contentLength >= 0L) {
                contentLength
            } else {
                C.LENGTH_UNSET.toLong()
            }

            activeUri = Uri.parse(callResponse.request.url.toString())
            response = callResponse
            inputStream = body.byteStream()
            opened = true
            transferStarted(dataSpec)
            return bytesRemaining
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            if (length == 0) return 0
            if (bytesRemaining == 0L) return C.RESULT_END_OF_INPUT
            val stream = inputStream ?: return C.RESULT_END_OF_INPUT
            val toRead = if (bytesRemaining != C.LENGTH_UNSET.toLong()) {
                minOf(length.toLong(), bytesRemaining).toInt()
            } else {
                length
            }
            val read = stream.read(buffer, offset, toRead)
            if (read == -1) return C.RESULT_END_OF_INPUT
            if (bytesRemaining != C.LENGTH_UNSET.toLong()) {
                bytesRemaining -= read
            }
            bytesTransferred(read)
            return read
        }

        override fun getUri(): Uri? = activeUri

        override fun close() {
            activeUri = null
            runCatching { inputStream?.close() }
            inputStream = null
            runCatching { response?.close() }
            response = null
            if (opened) {
                opened = false
                transferEnded()
            }
        }

        private companion object {
            const val MAX_REDIRECTS = 5
        }
    }

    private class RoutingDataSource(
        private val defaultDataSource: DataSource,
        private val vaultDataSource: VaultMediaDataSource,
        private val smbDataSource: SmbMediaDataSource,
        private val resolveHeaders: (String) -> Map<String, String>,
        private val httpDataSource: SsrfSafeOkHttpDataSource
    ) : DataSource {
        private var activeSource: DataSource? = null

        override fun addTransferListener(transferListener: TransferListener) {
            defaultDataSource.addTransferListener(transferListener)
            vaultDataSource.addTransferListener(transferListener)
            smbDataSource.addTransferListener(transferListener)
            httpDataSource.addTransferListener(transferListener)
        }

        override fun open(dataSpec: DataSpec): Long {
            val scheme = dataSpec.uri.scheme?.lowercase(Locale.US).orEmpty()
            activeSource = when (scheme) {
                VaultMediaDataSource.VAULT_SCHEME -> vaultDataSource
                SmbMediaDataSource.SMB_SCHEME -> smbDataSource
                "http", "https" -> {
                    httpDataSource.clearCustomHeaders()
                    val headers = resolveHeaders(dataSpec.uri.toString())
                    headers.forEach { (k, v) -> httpDataSource.putCustomHeader(k, v) }
                    httpDataSource
                }
                else -> defaultDataSource
            }
            return activeSource!!.open(dataSpec)
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
            activeSource?.read(buffer, offset, length) ?: -1

        override fun getUri(): Uri? = activeSource?.uri

        override fun close() {
            try {
                activeSource?.close()
            } finally {
                activeSource = null
            }
        }
    }
}
