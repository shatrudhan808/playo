package com.playvo.player.connectivity

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.playvo.player.data.local.dao.VaultDao
import com.playvo.player.domain.model.CastCompatibilityReport
import com.playvo.player.domain.model.CastCompatibilityStatus
import com.playvo.player.domain.model.MediaItemModel
import com.playvo.player.domain.model.MediaType
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.net.Inet4Address
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

data class RegisteredCastMedia(
    val token: String,
    val mediaId: String,
    val uriString: String,
    val mimeType: String,
    val sizeBytes: Long,
    val createdAtMs: Long = System.currentTimeMillis(),
    @Volatile var lastAccessedAtMs: Long = System.currentTimeMillis()
)

@Singleton
class CastCompatibilityChecker @Inject constructor() {

    fun evaluate(item: MediaItemModel): CastCompatibilityReport {
        val uri = runCatching { Uri.parse(item.uriString) }.getOrNull()
        val scheme = uri?.scheme?.lowercase().orEmpty()
        if (scheme == "vault" || item.id.startsWith("vault_")) {
            return CastCompatibilityReport(
                status = CastCompatibilityStatus.BLOCKED_PRIVATE_VAULT,
                reason = "Private Vault media is encrypted locally and cannot be streamed to external receivers.",
                resolvedMimeType = item.mimeType,
                supportsVideo = false
            )
        }

        val mime = resolveMimeType(item)
        if (mime in UNSUPPORTED_CAST_MIMES) {
            return CastCompatibilityReport(
                status = CastCompatibilityStatus.UNSUPPORTED_FORMAT,
                reason = "Container $mime is typically unsupported by Chromecast/DLNA receivers without transcoding.",
                resolvedMimeType = mime,
                supportsVideo = false
            )
        }

        val isRemoteHttp = scheme == "http" || scheme == "https"
        if (isRemoteHttp) {
            return CastCompatibilityReport(
                status = CastCompatibilityStatus.COMPATIBLE,
                reason = "Direct remote stream URL compatible with receiver.",
                resolvedMimeType = mime,
                supportsVideo = item.type == MediaType.VIDEO
            )
        }

        if (scheme == "smb") {
            return CastCompatibilityReport(
                status = CastCompatibilityStatus.UNSUPPORTED_FORMAT,
                reason = "SMB/NAS streams currently play directly on this device; download or copy locally to cast.",
                resolvedMimeType = mime,
                supportsVideo = false
            )
        }

        return CastCompatibilityReport(
            status = CastCompatibilityStatus.REQUIRES_LOCAL_PROXY,
            reason = "Streamed via tokenized local Wi-Fi HTTP session server.",
            resolvedMimeType = mime,
            supportsVideo = item.type == MediaType.VIDEO
        )
    }

    private fun resolveMimeType(item: MediaItemModel): String {
        if (item.mimeType.isNotBlank() && item.mimeType != "*/*") {
            return item.mimeType.lowercase()
        }
        val path = item.uriString.lowercase()
        return when {
            path.endsWith(".mp3") -> "audio/mpeg"
            path.endsWith(".m4a") || path.endsWith(".aac") -> "audio/mp4"
            path.endsWith(".flac") -> "audio/flac"
            path.endsWith(".ogg") -> "audio/ogg"
            path.endsWith(".wav") -> "audio/wav"
            path.endsWith(".mp4") || path.endsWith(".m4v") -> "video/mp4"
            path.endsWith(".webm") -> "video/webm"
            item.type == MediaType.AUDIO -> "audio/mpeg"
            else -> "video/mp4"
        }
    }

    companion object {
        private val UNSUPPORTED_CAST_MIMES = setOf(
            "video/x-msvideo",
            "video/x-flv",
            "video/x-ms-wmv",
            "application/vnd.rn-realmedia",
            "audio/x-ms-wma"
        )
    }
}

@Singleton
class CastHttpMediaServer @Inject constructor(
    @ApplicationContext private val context: Context,
    private val networkInterfaceHelper: NetworkInterfaceHelper,
    private val vaultDao: VaultDao
) {
    private val secureRandom = SecureRandom()
    private val tokens = ConcurrentHashMap<String, RegisteredCastMedia>()
    private val ipFailures = ConcurrentHashMap<String, Pair<Int, Long>>()
    private val executor = ThreadPoolExecutor(
        2,
        MAX_CONCURRENT_CLIENTS,
        30L,
        TimeUnit.SECONDS,
        LinkedBlockingQueue(32)
    ) { runnable, _ ->
        if (runnable is ClientTask) {
            runCatching { runnable.socket.close() }
        }
    }

    private class ClientTask(
        val socket: Socket,
        private val handler: (Socket) -> Unit
    ) : Runnable {
        override fun run() = handler(socket)
    }

    @Volatile
    private var serverSocket: ServerSocket? = null

    @Volatile
    private var acceptThread: Thread? = null

    @Volatile
    private var boundHostAddress: String? = null

    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    private val _port = MutableStateFlow(0)
    val port: StateFlow<Int> = _port.asStateFlow()

    @Synchronized
    fun ensureStarted(bindAddressOverride: Inet4Address? = null): Result<Pair<String, Int>> {
        val currentSocket = serverSocket
        val currentHost = boundHostAddress
        if (currentSocket != null && !currentSocket.isClosed && currentHost != null && _isRunning.value) {
            return Result.success(currentHost to currentSocket.localPort)
        }

        val bindAddr = bindAddressOverride ?: networkInterfaceHelper.findActiveLocalIpv4Address()
            ?: return Result.failure(
                IllegalStateException("Connect to a Wi-Fi or Ethernet network to start local media streaming.")
            )

        if (bindAddr.isLoopbackAddress || bindAddr.isAnyLocalAddress) {
            return Result.failure(IllegalStateException("Refusing to bind local cast server to loopback or wildcard interface."))
        }

        return runCatching {
            val socket = ServerSocket(0, 16, bindAddr).apply {
                soTimeout = 1_500
            }
            serverSocket = socket
            boundHostAddress = bindAddr.hostAddress
            _port.value = socket.localPort
            _isRunning.value = true

            val worker = Thread({
                while (_isRunning.value && !socket.isClosed) {
                    try {
                        val client = socket.accept()
                        executor.submit(ClientTask(client) { handleClient(it) })
                    } catch (_: SocketTimeoutException) {
                        // Continue polling _isRunning
                    } catch (_: IOException) {
                        break
                    }
                }
            }, "Playo-CastHttpServer").apply {
                isDaemon = true
                start()
            }
            acceptThread = worker
            (bindAddr.hostAddress ?: "") to socket.localPort
        }
    }

    suspend fun registerMedia(
        item: MediaItemModel,
        mimeType: String,
        bindAddressOverride: Inet4Address? = null
    ): Result<String> {
        if (item.uriString.startsWith("vault:", ignoreCase = true) ||
            item.id.startsWith("vault_") ||
            vaultDao.getById(item.id) != null
        ) {
            return Result.failure(SecurityException("Private Vault files cannot be exposed via local HTTP server."))
        }

        val uri = runCatching { Uri.parse(item.uriString) }.getOrNull()
            ?: return Result.failure(IllegalArgumentException("Invalid media URI"))
        val scheme = uri.scheme?.lowercase().orEmpty()
        if (scheme == "file") {
            val rawPath = uri.path.orEmpty()
            if (rawPath.isBlank()) {
                return Result.failure(IllegalArgumentException("Missing file path"))
            }
            val canonicalPath = runCatching { File(rawPath).canonicalPath }.getOrNull()
                ?: return Result.failure(IllegalArgumentException("Invalid file path"))
            if (isProtectedInternalPath(canonicalPath)) {
                return Result.failure(SecurityException("Private application storage paths are strictly blocked."))
            }
        } else if (scheme == "content") {
            if (uri.authority.equals("${context.packageName}.fileprovider", ignoreCase = true)) {
                return Result.failure(SecurityException("Internal FileProvider URIs cannot be exposed via local HTTP server."))
            }
        } else {
            return Result.failure(IllegalArgumentException("Only local content/file media requires local proxy registration."))
        }

        val (host, portNum) = ensureStarted(bindAddressOverride).getOrElse { return Result.failure(it) }
        val tokenBytes = ByteArray(24).also { secureRandom.nextBytes(it) }
        val token = Base64.getUrlEncoder().withoutPadding().encodeToString(tokenBytes)
        val safeMime = sanitizeMimeType(mimeType)

        pruneExpiredTokens()
        if (tokens.size >= MAX_ACTIVE_TOKENS) {
            tokens.entries.minByOrNull { it.value.lastAccessedAtMs }?.key?.let { tokens.remove(it) }
        }

        val resolvedSize = resolveMediaSize(uri, item.sizeBytes)
        tokens[token] = RegisteredCastMedia(
            token = token,
            mediaId = item.id,
            uriString = item.uriString,
            mimeType = safeMime,
            sizeBytes = resolvedSize
        )
        return Result.success("http://$host:$portNum/media/$token")
    }

    fun revokeAllTokens() {
        tokens.clear()
    }

    @Synchronized
    fun stop() {
        _isRunning.value = false
        _port.value = 0
        boundHostAddress = null
        tokens.clear()
        runCatching { serverSocket?.close() }
        serverSocket = null
        acceptThread?.interrupt()
        acceptThread = null
    }

    private fun resolveMediaSize(uri: Uri, fallbackSize: Long): Long {
        if (fallbackSize > 0L) return fallbackSize
        if (uri.scheme == "file") {
            return uri.path?.let { File(it).length() } ?: 0L
        }
        return runCatching {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                afd.length.takeIf { it > 0L } ?: 0L
            } ?: 0L
        }.getOrDefault(0L)
    }

    private fun isProtectedInternalPath(canonicalPath: String): Boolean {
        val lower = canonicalPath.lowercase()
        if (lower.contains("private_vault") ||
            lower.contains("/vault/") ||
            lower.endsWith("/vault") ||
            lower.contains("/data/data/") ||
            lower.contains("/data/user/") ||
            lower.endsWith(".mxv") ||
            lower.endsWith(".vault_auth.bin")
        ) {
            return true
        }
        val protectedDirs = listOfNotNull(
            runCatching { context.filesDir.canonicalPath }.getOrNull(),
            runCatching { context.cacheDir.canonicalPath }.getOrNull(),
            runCatching { context.dataDir.canonicalPath }.getOrNull()
        )
        return protectedDirs.any { dir ->
            canonicalPath == dir || canonicalPath.startsWith("$dir${File.separator}")
        }
    }

    private fun pruneExpiredTokens(nowMs: Long = System.currentTimeMillis()) {
        tokens.entries.removeIf { (_, value) -> (nowMs - value.lastAccessedAtMs) > TOKEN_TTL_MS }
    }

    private fun handleClient(socket: Socket) {
        socket.use { client ->
            runCatching {
                client.soTimeout = 10_000
                val out = BufferedOutputStream(client.getOutputStream())
                val remoteAddr = client.inetAddress
                if (remoteAddr == null ||
                    (!remoteAddr.isSiteLocalAddress &&
                        !remoteAddr.isLinkLocalAddress &&
                        !remoteAddr.isLoopbackAddress &&
                        !(remoteAddr is Inet4Address && NetworkInterfaceHelper.isSafeLanIpv4(remoteAddr)))
                ) {
                    writeSimpleResponse(out, 403, "Forbidden")
                    return
                }

                val clientIp = remoteAddr.hostAddress.orEmpty()
                if (isIpRateLimited(clientIp)) {
                    writeSimpleResponse(out, 429, "Too Many Requests")
                    return
                }

                val input = BufferedInputStream(client.getInputStream())
                val requestLines = readHeaderLines(input)
                if (requestLines.isEmpty()) {
                    writeSimpleResponse(out, 400, "Bad Request")
                    return
                }

                val requestParts = requestLines.first().split(" ")
                if (requestParts.size < 2) {
                    writeSimpleResponse(out, 400, "Bad Request")
                    return
                }

                val method = requestParts[0].uppercase()
                if (method != "GET" && method != "HEAD") {
                    writeSimpleResponse(out, 405, "Method Not Allowed")
                    return
                }

                val rawPath = requestParts[1].substringBefore('?')
                if (rawPath.contains("..") || !rawPath.startsWith("/media/")) {
                    recordIpFailure(clientIp)
                    writeSimpleResponse(out, 403, "Forbidden")
                    return
                }
                val token = rawPath.removePrefix("/media/")
                val entry = tokens[token]
                val nowMs = System.currentTimeMillis()
                if (entry == null || (nowMs - entry.lastAccessedAtMs) > TOKEN_TTL_MS) {
                    tokens.remove(token)
                    recordIpFailure(clientIp)
                    writeSimpleResponse(out, 403, "Invalid or Expired Session Token")
                    return
                }
                entry.lastAccessedAtMs = nowMs
                ipFailures.remove(clientIp)

                val rangeHeader = requestLines.drop(1)
                    .firstOrNull { it.startsWith("Range:", ignoreCase = true) }
                    ?.substringAfter(':')
                    ?.trim()

                streamEntry(entry, method == "HEAD", rangeHeader, out)
            }
        }
    }

    private fun streamEntry(
        entry: RegisteredCastMedia,
        isHead: Boolean,
        rangeHeader: String?,
        out: BufferedOutputStream
    ) {
        val uri = Uri.parse(entry.uriString)
        val pfd: ParcelFileDescriptor? = when (uri.scheme?.lowercase()) {
            "file" -> {
                val canonicalPath = runCatching { File(uri.path.orEmpty()).canonicalPath }.getOrNull()
                if (canonicalPath == null || isProtectedInternalPath(canonicalPath)) {
                    writeSimpleResponse(out, 403, "Forbidden")
                    return
                }
                ParcelFileDescriptor.open(File(canonicalPath), ParcelFileDescriptor.MODE_READ_ONLY)
            }
            else -> context.contentResolver.openFileDescriptor(uri, "r")
        }
        if (pfd == null) {
            writeSimpleResponse(out, 404, "Not Found")
            return
        }

        pfd.use { descriptor ->
            FileInputStream(descriptor.fileDescriptor).use { fis ->
                val channel = fis.channel
                val totalSize = channel.size().takeIf { it > 0L } ?: entry.sizeBytes
                val parsedRange = parseByteRange(rangeHeader, totalSize)

                if (rangeHeader != null && parsedRange == null) {
                    val headers = buildString {
                        append("HTTP/1.1 416 Range Not Satisfiable\r\n")
                        append("Content-Range: bytes */$totalSize\r\n")
                        append("Connection: close\r\n\r\n")
                    }
                    out.write(headers.toByteArray(Charsets.US_ASCII))
                    out.flush()
                    return
                }

                val start = parsedRange?.first ?: 0L
                val end = parsedRange?.second ?: (totalSize - 1L).coerceAtLeast(0L)
                val contentLength = if (totalSize > 0L) (end - start + 1L).coerceAtLeast(0L) else 0L

                val headers = buildString {
                    if (parsedRange != null) {
                        append("HTTP/1.1 206 Partial Content\r\n")
                        append("Content-Range: bytes $start-$end/$totalSize\r\n")
                    } else {
                        append("HTTP/1.1 200 OK\r\n")
                    }
                    append("Content-Type: ${entry.mimeType}\r\n")
                    append("Accept-Ranges: bytes\r\n")
                    append("Cache-Control: no-store\r\n")
                    if (contentLength > 0L) {
                        append("Content-Length: $contentLength\r\n")
                    }
                    append("Connection: close\r\n\r\n")
                }
                out.write(headers.toByteArray(Charsets.US_ASCII))

                if (!isHead && contentLength > 0L) {
                    channel.position(start)
                    val buffer = ByteArray(64 * 1024)
                    var remaining = contentLength
                    while (remaining > 0L) {
                        val toRead = minOf(buffer.size.toLong(), remaining).toInt()
                        val read = fis.read(buffer, 0, toRead)
                        if (read <= 0) break
                        out.write(buffer, 0, read)
                        remaining -= read
                    }
                }
                out.flush()
            }
        }
    }

    private fun readHeaderLines(input: BufferedInputStream): List<String> {
        val lines = mutableListOf<String>()
        val lineBytes = ByteArrayOutputStream(256)
        while (lines.size < 64) {
            lineBytes.reset()
            var prev = -1
            while (true) {
                val b = input.read()
                if (b == -1) break
                if (b == '\n'.code) break
                if (prev == '\r'.code) lineBytes.write(prev)
                if (b != '\r'.code) lineBytes.write(b)
                prev = b
                if (lineBytes.size() > 8192) break
            }
            val line = lineBytes.toString(Charsets.US_ASCII.name())
            if (line.isEmpty()) break
            lines.add(line)
        }
        return lines
    }

    private fun writeSimpleResponse(out: BufferedOutputStream, code: Int, message: String) {
        val body = message.toByteArray(Charsets.UTF_8)
        val headers = "HTTP/1.1 $code $message\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n"
        out.write(headers.toByteArray(Charsets.US_ASCII))
        out.write(body)
        out.flush()
    }

    private fun isIpRateLimited(ip: String): Boolean {
        if (ip.isBlank()) return false
        val record = ipFailures[ip] ?: return false
        val now = System.currentTimeMillis()
        if (now > record.second) {
            ipFailures.remove(ip)
            return false
        }
        return record.first >= MAX_TOKEN_FAILURES_PER_WINDOW
    }

    private fun recordIpFailure(ip: String) {
        if (ip.isBlank()) return
        val now = System.currentTimeMillis()
        if (ipFailures.size > 256) {
            ipFailures.entries.removeIf { (_, v) -> now > v.second }
        }
        ipFailures.compute(ip) { _, current ->
            if (current == null || now > current.second) {
                1 to (now + FAILURE_WINDOW_MS)
            } else {
                (current.first + 1) to current.second
            }
        }
    }

    companion object {
        private const val MAX_CONCURRENT_CLIENTS = 16
        private const val MAX_ACTIVE_TOKENS = 64
        private const val TOKEN_TTL_MS = 30 * 60_000L
        private const val MAX_TOKEN_FAILURES_PER_WINDOW = 10
        private const val FAILURE_WINDOW_MS = 60_000L

        fun sanitizeMimeType(raw: String): String {
            val cleaned = raw.replace("\r", "").replace("\n", "").trim()
            return if (cleaned.matches(Regex("^[a-zA-Z0-9.+_-]+/[a-zA-Z0-9.+_-]+$"))) {
                cleaned
            } else {
                "application/octet-stream"
            }
        }

        fun parseByteRange(rangeHeader: String?, totalSize: Long): Pair<Long, Long>? {
            if (rangeHeader.isNullOrBlank() || totalSize <= 0L) return null
            if (!rangeHeader.startsWith("bytes=", ignoreCase = true)) return null
            val spec = rangeHeader.substringAfter('=').substringBefore(',').trim()
            val dashIdx = spec.indexOf('-')
            if (dashIdx < 0) return null
            val startStr = spec.substring(0, dashIdx).trim()
            val endStr = spec.substring(dashIdx + 1).trim()
            return if (startStr.isEmpty()) {
                val suffixLen = endStr.toLongOrNull()?.takeIf { it > 0L } ?: return null
                val start = (totalSize - suffixLen).coerceAtLeast(0L)
                start to (totalSize - 1L)
            } else {
                val start = startStr.toLongOrNull() ?: return null
                if (start < 0L || start >= totalSize) return null
                val end = if (endStr.isEmpty()) {
                    totalSize - 1L
                } else {
                    endStr.toLongOrNull()?.coerceAtMost(totalSize - 1L) ?: return null
                }
                if (end < start) return null
                start to end
            }
        }
    }
}
