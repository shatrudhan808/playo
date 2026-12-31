package com.playvo.player.connectivity

import android.content.Context
import android.net.wifi.WifiManager
import android.util.Xml
import com.playvo.player.domain.model.DlnaDeviceModel
import com.playvo.player.domain.model.DlnaPlaybackStatus
import com.playvo.player.domain.model.MediaItemModel
import com.playvo.player.domain.repository.DlnaRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Dns
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.xmlpull.v1.XmlPullParser
import java.io.StringReader
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.SocketTimeoutException
import java.net.URI
import java.net.UnknownHostException
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

data class ParsedUpnpDevice(
    val udn: String,
    val friendlyName: String,
    val manufacturer: String,
    val modelName: String,
    val avTransportControlUrl: String?,
    val avTransportScpdUrl: String?,
    val renderingControlUrl: String?
)

object UpnpDescriptionParser {

    fun parseDeviceDescription(xmlText: String, baseUrl: String): ParsedUpnpDevice? {
        if (xmlText.isBlank()) return null
        val parser = Xml.newPullParser().apply {
            setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            setInput(StringReader(xmlText))
        }

        var udn = ""
        var friendlyName = ""
        var manufacturer = ""
        var modelName = ""
        var inService = false
        var serviceType = ""
        var controlUrl = ""
        var scpdUrl = ""

        var avControl: String? = null
        var avScpd: String? = null
        var renderingControl: String? = null

        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT) {
            when (eventType) {
                XmlPullParser.START_TAG -> {
                    when (parser.name.lowercase(Locale.US)) {
                        "service" -> {
                            inService = true
                            serviceType = ""
                            controlUrl = ""
                            scpdUrl = ""
                        }
                        "udn" -> if (udn.isBlank()) udn = parser.nextText().trim()
                        "friendlyname" -> if (friendlyName.isBlank()) friendlyName = parser.nextText().trim()
                        "manufacturer" -> if (manufacturer.isBlank()) manufacturer = parser.nextText().trim()
                        "modelname" -> if (modelName.isBlank()) modelName = parser.nextText().trim()
                        "servicetype" -> if (inService) serviceType = parser.nextText().trim()
                        "controlurl" -> if (inService) controlUrl = parser.nextText().trim()
                        "scpdurl" -> if (inService) scpdUrl = parser.nextText().trim()
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (parser.name.equals("service", ignoreCase = true) && inService) {
                        inService = false
                        if (serviceType.contains("AVTransport", ignoreCase = true) && controlUrl.isNotBlank()) {
                            avControl = resolveRelativeUrl(baseUrl, controlUrl)
                            if (scpdUrl.isNotBlank()) avScpd = resolveRelativeUrl(baseUrl, scpdUrl)
                        } else if (serviceType.contains("RenderingControl", ignoreCase = true) && controlUrl.isNotBlank()) {
                            renderingControl = resolveRelativeUrl(baseUrl, controlUrl)
                        }
                    }
                }
            }
            eventType = parser.next()
        }

        if (avControl.isNullOrBlank()) return null
        return ParsedUpnpDevice(
            udn = udn.ifBlank { baseUrl },
            friendlyName = friendlyName.ifBlank { "DLNA Media Renderer" },
            manufacturer = manufacturer,
            modelName = modelName,
            avTransportControlUrl = avControl,
            avTransportScpdUrl = avScpd,
            renderingControlUrl = renderingControl
        )
    }

    fun parseScpdSupportsSeek(scpdXml: String): Boolean {
        return scpdXml.contains("<name>Seek</name>", ignoreCase = true)
    }

    fun parsePositionInfo(xmlText: String): Triple<Long, Long, String> {
        val dur = extractXmlTag(xmlText, "TrackDuration")
        val rel = extractXmlTag(xmlText, "RelTime")
        val trackUri = extractXmlTag(xmlText, "TrackURI")
        return Triple(parseUpnpTimeMs(rel), parseUpnpTimeMs(dur), trackUri)
    }

    fun parseTransportState(xmlText: String): String =
        extractXmlTag(xmlText, "CurrentTransportState").ifBlank { "STOPPED" }

    fun parseVolume(xmlText: String): Int =
        extractXmlTag(xmlText, "CurrentVolume").toIntOrNull()?.coerceIn(0, 100) ?: 50

    fun parseUpnpTimeMs(raw: String): Long {
        val parts = raw.trim().split(":")
        if (parts.size != 3) return 0L
        val h = parts[0].toLongOrNull() ?: 0L
        val m = parts[1].toLongOrNull() ?: 0L
        val s = parts[2].substringBefore('.').toLongOrNull() ?: 0L
        return ((h * 3600L) + (m * 60L) + s) * 1000L
    }

    fun formatUpnpTime(ms: Long): String {
        val totalSec = (ms / 1000L).coerceAtLeast(0L)
        val h = totalSec / 3600L
        val m = (totalSec % 3600L) / 60L
        val s = totalSec % 60L
        return String.format(Locale.US, "%02d:%02d:%02d", h, m, s)
    }

    fun extractXmlTag(xml: String, tagName: String): String {
        if (xml.isBlank() || tagName.isBlank()) return ""
        return runCatching {
            val parser = Xml.newPullParser().apply {
                setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
                setInput(StringReader(xml))
            }
            var eventType = parser.eventType
            while (eventType != XmlPullParser.END_DOCUMENT) {
                if (eventType == XmlPullParser.START_TAG) {
                    val localName = parser.name?.substringAfter(':')
                    if (localName.equals(tagName, ignoreCase = true)) {
                        return@runCatching parser.nextText().trim()
                    }
                }
                eventType = parser.next()
            }
            ""
        }.getOrDefault("")
    }

    fun resolveRelativeUrl(baseUrl: String, relativeOrAbsolute: String): String {
        val resolved = runCatching {
            URI(baseUrl).resolve(relativeOrAbsolute).toString()
        }.getOrDefault(relativeOrAbsolute)
        val scheme = runCatching { URI(resolved).scheme?.lowercase(Locale.US) }.getOrNull()
        return if (scheme == "http" || scheme == "https") resolved else ""
    }

    fun escapeXml(value: String): String = buildString(value.length) {
        value.forEach { ch ->
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                else -> append(ch)
            }
        }
    }
}

@Singleton
class DlnaSoapController @Inject constructor() {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(4, TimeUnit.SECONDS)
        .writeTimeout(4, TimeUnit.SECONDS)
        .followRedirects(false)
        .dns(
            object : Dns {
                override fun lookup(hostname: String): List<InetAddress> {
                    val resolved = Dns.SYSTEM.lookup(hostname)
                    if (resolved.isEmpty() || resolved.any { !NetworkInterfaceHelper.isSafeLanIpv4(it) }) {
                        throw UnknownHostException("Refusing non-LAN UPnP address for $hostname")
                    }
                    return resolved
                }
            }
        )
        .build()

    suspend fun fetchTextFromLan(url: String): Result<String> = withContext(Dispatchers.IO) {
        validateLanHttpUrl(url).getOrElse { return@withContext Result.failure(it) }
        runCatching {
            val req = Request.Builder().url(url).get().build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("UPnP HTTP ${resp.code}")
                readBoundedUtf8(resp.body?.byteStream(), MAX_XML_BODY_BYTES)
            }
        }
    }

    suspend fun sendSoapAction(
        controlUrl: String,
        serviceUrn: String,
        action: String,
        innerBodyXml: String
    ): Result<String> = withContext(Dispatchers.IO) {
        validateLanHttpUrl(controlUrl).getOrElse { return@withContext Result.failure(it) }
        if (!SAFE_XML_TOKEN.matches(action) || !SAFE_URN_TOKEN.matches(serviceUrn)) {
            return@withContext Result.failure(IllegalArgumentException("Invalid UPnP SOAP action or service URN"))
        }
        val envelope = """
            <?xml version="1.0" encoding="utf-8"?>
            <s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/">
              <s:Body>
                <u:$action xmlns:u="$serviceUrn">
                  $innerBodyXml
                </u:$action>
              </s:Body>
            </s:Envelope>
        """.trimIndent()

        runCatching {
            val req = Request.Builder()
                .url(controlUrl)
                .header("SOAPACTION", "\"$serviceUrn#$action\"")
                .post(envelope.toRequestBody("text/xml; charset=\"utf-8\"".toMediaType()))
                .build()
            client.newCall(req).execute().use { resp ->
                val text = readBoundedUtf8(resp.body?.byteStream(), MAX_XML_BODY_BYTES)
                if (!resp.isSuccessful) {
                    val fault = UpnpDescriptionParser.extractXmlTag(text, "errorDescription")
                        .ifBlank { "UPnP SOAP error HTTP ${resp.code}" }
                    error(fault)
                }
                text
            }
        }
    }

    suspend fun setAvTransportUri(controlUrl: String, mediaUrl: String, title: String, mimeType: String): Result<Unit> {
        val mediaScheme = runCatching { URI(mediaUrl).scheme?.lowercase(Locale.US) }.getOrNull()
        if (mediaScheme != "http" && mediaScheme != "https") {
            return Result.failure(SecurityException("Unsupported DLNA media URL scheme."))
        }
        val didl = """
            <DIDL-Lite xmlns="urn:schemas-upnp-org:metadata-1-0/DIDL-Lite/" xmlns:dc="http://purl.org/dc/elements/1.1/" xmlns:upnp="urn:schemas-upnp-org:metadata-1-0/upnp/">
              <item id="0" parentID="-1" restricted="1">
                <dc:title>${UpnpDescriptionParser.escapeXml(title)}</dc:title>
                <upnp:class>object.item.videoItem</upnp:class>
                <res protocolInfo="http-get:*:${UpnpDescriptionParser.escapeXml(mimeType)}:*">${UpnpDescriptionParser.escapeXml(mediaUrl)}</res>
              </item>
            </DIDL-Lite>
        """.trimIndent()
        return sendSoapAction(
            controlUrl = controlUrl,
            serviceUrn = AV_TRANSPORT_URN,
            action = "SetAVTransportURI",
            innerBodyXml = """
                <InstanceID>0</InstanceID>
                <CurrentURI>${UpnpDescriptionParser.escapeXml(mediaUrl)}</CurrentURI>
                <CurrentURIMetaData>${UpnpDescriptionParser.escapeXml(didl)}</CurrentURIMetaData>
            """.trimIndent()
        ).map { Unit }
    }

    suspend fun play(controlUrl: String): Result<Unit> =
        sendSoapAction(controlUrl, AV_TRANSPORT_URN, "Play", "<InstanceID>0</InstanceID><Speed>1</Speed>").map { Unit }

    suspend fun pause(controlUrl: String): Result<Unit> =
        sendSoapAction(controlUrl, AV_TRANSPORT_URN, "Pause", "<InstanceID>0</InstanceID>").map { Unit }

    suspend fun stop(controlUrl: String): Result<Unit> =
        sendSoapAction(controlUrl, AV_TRANSPORT_URN, "Stop", "<InstanceID>0</InstanceID>").map { Unit }

    suspend fun seek(controlUrl: String, positionMs: Long): Result<Unit> =
        sendSoapAction(
            controlUrl,
            AV_TRANSPORT_URN,
            "Seek",
            "<InstanceID>0</InstanceID><Unit>REL_TIME</Unit><Target>${UpnpDescriptionParser.formatUpnpTime(positionMs)}</Target>"
        ).map { Unit }

    suspend fun getPositionInfo(controlUrl: String): Result<Triple<Long, Long, String>> =
        sendSoapAction(controlUrl, AV_TRANSPORT_URN, "GetPositionInfo", "<InstanceID>0</InstanceID>")
            .map { UpnpDescriptionParser.parsePositionInfo(it) }

    suspend fun getTransportState(controlUrl: String): Result<String> =
        sendSoapAction(controlUrl, AV_TRANSPORT_URN, "GetTransportInfo", "<InstanceID>0</InstanceID>")
            .map { UpnpDescriptionParser.parseTransportState(it) }

    suspend fun setVolume(controlUrl: String, volumePercent: Int): Result<Unit> =
        sendSoapAction(
            controlUrl,
            RENDERING_CONTROL_URN,
            "SetVolume",
            "<InstanceID>0</InstanceID><Channel>Master</Channel><DesiredVolume>${volumePercent.coerceIn(0, 100)}</DesiredVolume>"
        ).map { Unit }

    suspend fun getVolume(controlUrl: String): Result<Int> =
        sendSoapAction(controlUrl, RENDERING_CONTROL_URN, "GetVolume", "<InstanceID>0</InstanceID><Channel>Master</Channel>")
            .map { UpnpDescriptionParser.parseVolume(it) }

    companion object {
        const val AV_TRANSPORT_URN = "urn:schemas-upnp-org:service:AVTransport:1"
        const val RENDERING_CONTROL_URN = "urn:schemas-upnp-org:service:RenderingControl:1"
        private const val MAX_XML_BODY_BYTES = 256 * 1024
        private val SAFE_XML_TOKEN = Regex("^[A-Za-z0-9_:-]{1,64}$")
        private val SAFE_URN_TOKEN = Regex("^[A-Za-z0-9_.:-]{1,128}$")

        private fun readBoundedUtf8(stream: java.io.InputStream?, maxBytes: Int): String {
            if (stream == null) return ""
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(8192)
            var total = 0
            while (true) {
                val read = stream.read(buf)
                if (read <= 0) break
                total += read
                if (total > maxBytes) {
                    throw java.io.IOException("UPnP XML response exceeds maximum allowed size.")
                }
                out.write(buf, 0, read)
            }
            return out.toString(Charsets.UTF_8.name())
        }

        fun validateLanHttpUrl(url: String): Result<Unit> {
            val uri = runCatching { URI(url) }.getOrNull()
                ?: return Result.failure(IllegalArgumentException("Malformed UPnP URL"))
            val scheme = uri.scheme?.lowercase().orEmpty()
            if (scheme != "http" && scheme != "https") {
                return Result.failure(SecurityException("Disallowed UPnP URL scheme: $scheme"))
            }
            val host = uri.host ?: return Result.failure(IllegalArgumentException("Missing UPnP host"))
            val addr = runCatching { InetAddress.getByName(host) }.getOrNull()
                ?: return Result.failure(IllegalArgumentException("Unresolvable UPnP host"))
            if (!NetworkInterfaceHelper.isSafeLanIpv4(addr)) {
                return Result.failure(SecurityException("Refusing non-LAN UPnP endpoint: $host"))
            }
            return Result.success(Unit)
        }
    }
}

@Singleton
class DlnaRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val soapController: DlnaSoapController,
    private val compatibilityChecker: CastCompatibilityChecker,
    private val castHttpServer: CastHttpMediaServer
) : DlnaRepository {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _devices = MutableStateFlow<List<DlnaDeviceModel>>(emptyList())
    override val devices: StateFlow<List<DlnaDeviceModel>> = _devices.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    override val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _playbackStatus = MutableStateFlow(DlnaPlaybackStatus())
    override val playbackStatus: StateFlow<DlnaPlaybackStatus> = _playbackStatus.asStateFlow()

    private val _lastDiscoveryError = MutableStateFlow<String?>(null)
    override val lastDiscoveryError: StateFlow<String?> = _lastDiscoveryError.asStateFlow()

    private var statusPollerJob: Job? = null

    override suspend fun scanDevices(timeoutMs: Long): Result<List<DlnaDeviceModel>> = withContext(Dispatchers.IO) {
        _isScanning.value = true
        _lastDiscoveryError.value = null

        val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        val multicastLock = runCatching {
            wifiManager?.createMulticastLock("mediax_dlna_ssdp")?.apply {
                setReferenceCounted(false)
                acquire()
            }
        }.getOrNull()

        try {
            val locations = linkedSetOf<String>()
            DatagramSocket().use { socket ->
                socket.reuseAddress = true
                socket.soTimeout = 600
                val group = InetAddress.getByName(SSDP_ADDRESS)
                val queries = listOf(
                    "urn:schemas-upnp-org:device:MediaRenderer:1",
                    "urn:schemas-upnp-org:service:AVTransport:1"
                )
                queries.forEach { st ->
                    val payload = buildString {
                        append("M-SEARCH * HTTP/1.1\r\n")
                        append("HOST: $SSDP_ADDRESS:$SSDP_PORT\r\n")
                        append("MAN: \"ssdp:discover\"\r\n")
                        append("MX: 2\r\n")
                        append("ST: $st\r\n")
                        append("\r\n")
                    }.toByteArray(Charsets.US_ASCII)
                    val packet = DatagramPacket(payload, payload.size, InetSocketAddress(group, SSDP_PORT))
                    runCatching { socket.send(packet) }
                }

                val deadline = System.currentTimeMillis() + timeoutMs.coerceIn(1_200L, 6_000L)
                val recvBuf = ByteArray(4096)
                while (System.currentTimeMillis() < deadline && locations.size < MAX_DISCOVERED_LOCATIONS) {
                    val packet = DatagramPacket(recvBuf, recvBuf.size)
                    try {
                        socket.receive(packet)
                        val text = String(packet.data, 0, packet.length, Charsets.UTF_8)
                        extractLocationHeader(text)?.let { loc ->
                            if (locations.size < MAX_DISCOVERED_LOCATIONS) {
                                locations.add(loc)
                            }
                        }
                    } catch (_: SocketTimeoutException) {
                        // keep listening until deadline
                    }
                }
            }

            val discovered = mutableListOf<DlnaDeviceModel>()
            for (loc in locations) {
                val xml = soapController.fetchTextFromLan(loc).getOrNull() ?: continue
                val parsed = UpnpDescriptionParser.parseDeviceDescription(xml, loc) ?: continue
                val supportsSeek = parsed.avTransportScpdUrl?.let { scpdUrl ->
                    soapController.fetchTextFromLan(scpdUrl).getOrNull()
                        ?.let { UpnpDescriptionParser.parseScpdSupportsSeek(it) }
                } ?: true
                val hostAddr = runCatching { URI(loc).host.orEmpty() }.getOrDefault("")
                discovered += DlnaDeviceModel(
                    udn = parsed.udn,
                    friendlyName = parsed.friendlyName,
                    manufacturer = parsed.manufacturer,
                    modelName = parsed.modelName,
                    locationUrl = loc,
                    avTransportControlUrl = parsed.avTransportControlUrl.orEmpty(),
                    renderingControlUrl = parsed.renderingControlUrl,
                    hostAddress = hostAddr,
                    isReachable = true,
                    supportsSeek = supportsSeek,
                    supportsVolume = !parsed.renderingControlUrl.isNullOrBlank()
                )
            }
            val unique = discovered.distinctBy { it.udn }
            _devices.value = unique
            Result.success(unique)
        } catch (t: Throwable) {
            val msg = t.localizedMessage ?: "DLNA discovery failed on current network"
            _lastDiscoveryError.value = msg
            Result.failure(t)
        } finally {
            runCatching { multicastLock?.release() }
            _isScanning.value = false
        }
    }

    override suspend fun selectDevice(udn: String): Result<DlnaDeviceModel> {
        val device = _devices.value.firstOrNull { it.udn == udn }
            ?: return Result.failure(IllegalArgumentException("DLNA device is no longer available"))
        _playbackStatus.value = DlnaPlaybackStatus(device = device)
        refreshStatus()
        return Result.success(device)
    }

    override suspend fun castMediaToDevice(udn: String, item: MediaItemModel): Result<Unit> {
        val device = _devices.value.firstOrNull { it.udn == udn }
            ?: return Result.failure(IllegalArgumentException("Selected DLNA renderer disappeared"))

        val compat = compatibilityChecker.evaluate(item)
        if (compat.status == com.playvo.player.domain.model.CastCompatibilityStatus.BLOCKED_PRIVATE_VAULT ||
            compat.status == com.playvo.player.domain.model.CastCompatibilityStatus.UNSUPPORTED_FORMAT
        ) {
            return Result.failure(IllegalStateException(compat.reason))
        }

        val streamUrl = if (compat.status == com.playvo.player.domain.model.CastCompatibilityStatus.REQUIRES_LOCAL_PROXY) {
            castHttpServer.registerMedia(item, compat.resolvedMimeType).getOrElse { return Result.failure(it) }
        } else {
            item.uriString
        }

        val setRes = soapController.setAvTransportUri(
            controlUrl = device.avTransportControlUrl,
            mediaUrl = streamUrl,
            title = item.title,
            mimeType = compat.resolvedMimeType
        )
        if (setRes.isFailure) return setRes

        val playRes = soapController.play(device.avTransportControlUrl)
        if (playRes.isFailure) return playRes

        _playbackStatus.value = DlnaPlaybackStatus(
            device = device,
            currentTitle = item.title,
            currentUri = streamUrl,
            isPlaying = true,
            transportState = "PLAYING",
            positionMs = 0L,
            durationMs = item.durationMs
        )
        startPolling()
        return Result.success(Unit)
    }

    override suspend fun play(): Result<Unit> {
        val device = _playbackStatus.value.device ?: return Result.failure(IllegalStateException("No DLNA device selected"))
        return soapController.play(device.avTransportControlUrl).onSuccess {
            _playbackStatus.value = _playbackStatus.value.copy(isPlaying = true, transportState = "PLAYING", errorMessage = null)
        }
    }

    override suspend fun pause(): Result<Unit> {
        val device = _playbackStatus.value.device ?: return Result.failure(IllegalStateException("No DLNA device selected"))
        return soapController.pause(device.avTransportControlUrl).onSuccess {
            _playbackStatus.value = _playbackStatus.value.copy(isPlaying = false, transportState = "PAUSED_PLAYBACK", errorMessage = null)
        }
    }

    override suspend fun stop(): Result<Unit> {
        val device = _playbackStatus.value.device ?: return Result.failure(IllegalStateException("No DLNA device selected"))
        statusPollerJob?.cancel()
        castHttpServer.stop()
        return soapController.stop(device.avTransportControlUrl).onSuccess {
            _playbackStatus.value = _playbackStatus.value.copy(isPlaying = false, transportState = "STOPPED", positionMs = 0L)
        }
    }

    override suspend fun seekTo(positionMs: Long): Result<Unit> {
        val device = _playbackStatus.value.device ?: return Result.failure(IllegalStateException("No DLNA device selected"))
        if (!device.supportsSeek) {
            return Result.failure(UnsupportedOperationException("This DLNA renderer does not advertise Seek support."))
        }
        return soapController.seek(device.avTransportControlUrl, positionMs).onSuccess {
            _playbackStatus.value = _playbackStatus.value.copy(positionMs = positionMs.coerceAtLeast(0L))
        }
    }

    override suspend fun setVolumePercent(volume: Int): Result<Unit> {
        val device = _playbackStatus.value.device ?: return Result.failure(IllegalStateException("No DLNA device selected"))
        val rcUrl = device.renderingControlUrl
            ?: return Result.failure(UnsupportedOperationException("Renderer does not support UPnP volume control."))
        return soapController.setVolume(rcUrl, volume).onSuccess {
            _playbackStatus.value = _playbackStatus.value.copy(volumePercent = volume.coerceIn(0, 100))
        }
    }

    override suspend fun refreshStatus(): Result<DlnaPlaybackStatus> {
        val device = _playbackStatus.value.device ?: return Result.failure(IllegalStateException("No DLNA device selected"))
        val pos = soapController.getPositionInfo(device.avTransportControlUrl).getOrNull()
        val state = soapController.getTransportState(device.avTransportControlUrl).getOrNull()
        val vol = device.renderingControlUrl?.let { soapController.getVolume(it).getOrNull() }

        val updated = _playbackStatus.value.copy(
            positionMs = pos?.first ?: _playbackStatus.value.positionMs,
            durationMs = pos?.second?.takeIf { it > 0L } ?: _playbackStatus.value.durationMs,
            transportState = state ?: _playbackStatus.value.transportState,
            isPlaying = (state ?: _playbackStatus.value.transportState) == "PLAYING",
            volumePercent = vol ?: _playbackStatus.value.volumePercent
        )
        _playbackStatus.value = updated
        return Result.success(updated)
    }

    override fun disconnect() {
        statusPollerJob?.cancel()
        statusPollerJob = null
        castHttpServer.stop()
        _playbackStatus.value = DlnaPlaybackStatus()
    }

    private fun startPolling() {
        statusPollerJob?.cancel()
        statusPollerJob = scope.launch {
            while (isActive) {
                if (_playbackStatus.value.device == null) break
                refreshStatus()
                delay(2_000L)
            }
        }
    }

    companion object {
        private const val SSDP_ADDRESS = "239.255.255.250"
        private const val SSDP_PORT = 1900
        private const val MAX_DISCOVERED_LOCATIONS = 25

        fun extractLocationHeader(ssdpResponse: String): String? {
            return ssdpResponse.lineSequence()
                .firstOrNull { it.startsWith("LOCATION:", ignoreCase = true) }
                ?.substringAfter(':')
                ?.trim()
                ?.takeIf { it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true) }
        }
    }
}
