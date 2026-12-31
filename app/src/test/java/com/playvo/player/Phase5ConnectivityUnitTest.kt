package com.playvo.player

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.playvo.player.connectivity.CastCompatibilityChecker
import com.playvo.player.connectivity.CastHttpMediaServer
import com.playvo.player.connectivity.DlnaSoapController
import com.playvo.player.connectivity.NetworkInterfaceHelper
import com.playvo.player.connectivity.NetworkStreamValidator
import com.playvo.player.connectivity.SmbBrowserClient
import com.playvo.player.connectivity.UpnpDescriptionParser
import com.playvo.player.continuity.ContinuitySyncWorker
import com.playvo.player.continuity.MediaIdentityMatcher
import com.playvo.player.data.local.MediaXDatabase
import com.playvo.player.data.local.PreferencesDataStore
import com.playvo.player.data.local.entity.MediaEntity
import com.playvo.player.data.local.entity.VaultItemEntity
import com.playvo.player.data.repository.PreferencesRepositoryImpl
import com.playvo.player.domain.model.CastCompatibilityStatus
import com.playvo.player.domain.model.MediaItemModel
import com.playvo.player.domain.model.MediaType
import com.playvo.player.domain.model.StreamProtocol
import com.playvo.player.domain.model.VaultMediaType
import com.playvo.player.player.AndroidAutoLibrary
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.URL

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase5ConnectivityUnitTest {

    private lateinit var context: Context
    private lateinit var db: MediaXDatabase
    private lateinit var tempFile: File

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, MediaXDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        tempFile = File.createTempFile("mediax_cast_test", ".mp3").apply {
            writeBytes("0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ".toByteArray())
            deleteOnExit()
        }
    }

    @After
    fun tearDown() {
        db.close()
        tempFile.delete()
    }

    @Test
    fun `cast compatibility checker blocks vault and avi while allowing local proxy or direct https`() {
        val checker = CastCompatibilityChecker()

        val vaultRes = checker.evaluate(sampleItem(id = "vault_12", uri = "vault://vault_12", mime = "video/mp4"))
        assertEquals(CastCompatibilityStatus.BLOCKED_PRIVATE_VAULT, vaultRes.status)

        val localMp4 = checker.evaluate(sampleItem(id = "vid_1", uri = "content://media/1", mime = "video/mp4"))
        assertEquals(CastCompatibilityStatus.REQUIRES_LOCAL_PROXY, localMp4.status)

        val httpsHls = checker.evaluate(sampleItem(id = "hls_1", uri = "https://cdn.example.com/a.m3u8", mime = "application/x-mpegURL"))
        assertEquals(CastCompatibilityStatus.COMPATIBLE, httpsHls.status)

        val aviUnsupported = checker.evaluate(sampleItem(id = "avi_1", uri = "content://media/2", mime = "video/x-msvideo"))
        assertEquals(CastCompatibilityStatus.UNSUPPORTED_FORMAT, aviUnsupported.status)
    }

    @Test
    fun `cast http media server parses ranges rejects loopback and vault and serves tokenized requests`() = runBlocking {
        // Range header parser verification
        assertEquals(0L to 99L, CastHttpMediaServer.parseByteRange("bytes=0-99", 1000L))
        assertEquals(500L to 999L, CastHttpMediaServer.parseByteRange("bytes=500-", 1000L))
        assertEquals(800L to 999L, CastHttpMediaServer.parseByteRange("bytes=-200", 1000L))
        assertNull(CastHttpMediaServer.parseByteRange("bytes=1500-2000", 1000L))

        val server = CastHttpMediaServer(context, NetworkInterfaceHelper(context), db.vaultDao())

        // Loopback bind must always be rejected
        val loopback = InetAddress.getByName("127.0.0.1") as Inet4Address
        assertTrue(server.ensureStarted(loopback).isFailure)

        // Vault items must strictly be rejected even if present in VaultDao
        db.vaultDao().upsertItem(
            VaultItemEntity(
                id = "secret_vid_1",
                displayName = "Secret.mp4",
                originalMimeType = "video/mp4",
                mediaType = VaultMediaType.VIDEO.name,
                sizeBytes = 128L,
                durationMs = 1000L,
                encryptedFilePath = "/tmp/private_vault/secret.enc",
                sha256Hex = "abc"
            )
        )
        val vaultItem = sampleItem(id = "secret_vid_1", uri = tempFile.toURI().toString(), mime = "audio/mpeg")
        assertTrue(server.registerMedia(vaultItem, "audio/mpeg").isFailure)

        // Find any live non-loopback site/link-local IPv4 interface if present on test host to exercise HTTP 200/206/403
        val nonLoopbackLan = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            .filter { it.isUp && !it.isLoopback }
            .flatMap { it.inetAddresses.toList() }
            .filterIsInstance<Inet4Address>()
            .firstOrNull { NetworkInterfaceHelper.isSafeLanIpv4(it) }

        if (nonLoopbackLan != null) {
            try {
                val localItem = sampleItem(id = "local_mp3", uri = tempFile.toURI().toString(), mime = "audio/mpeg", type = MediaType.AUDIO)
                val urlRes = server.registerMedia(localItem, "audio/mpeg", bindAddressOverride = nonLoopbackLan)
                assertTrue(urlRes.isSuccess)
                val fullUrl = urlRes.getOrThrow()
                assertTrue(fullUrl.startsWith("http://${nonLoopbackLan.hostAddress}:"))
                assertTrue(server.isRunning.value)
                assertTrue(server.port.value > 0)

                val reachable = runCatching {
                    java.net.Socket().use { sock ->
                        sock.connect(java.net.InetSocketAddress(nonLoopbackLan, server.port.value), 500)
                    }
                    true
                }.getOrDefault(false)

                if (reachable) {
                    // Valid token 200 OK
                    val connOk = (URL(fullUrl).openConnection() as HttpURLConnection).apply {
                        requestMethod = "GET"
                        connectTimeout = 1_500
                        readTimeout = 1_500
                    }
                    assertEquals(200, connOk.responseCode)
                    assertEquals(tempFile.readBytes().toList(), connOk.inputStream.readBytes().toList())
                    connOk.disconnect()

                    // Byte-Range 206 Partial Content
                    val connRange = (URL(fullUrl).openConnection() as HttpURLConnection).apply {
                        setRequestProperty("Range", "bytes=0-9")
                        connectTimeout = 1_500
                        readTimeout = 1_500
                    }
                    assertEquals(206, connRange.responseCode)
                    assertEquals("0123456789", String(connRange.inputStream.readBytes()))
                    connRange.disconnect()

                    // Bad token 403 Forbidden
                    val badUrl = fullUrl.substringBeforeLast('/') + "/invalid_token"
                    val connBad = (URL(badUrl).openConnection() as HttpURLConnection).apply {
                        connectTimeout = 1_500
                        readTimeout = 1_500
                    }
                    assertEquals(403, connBad.responseCode)
                    connBad.disconnect()
                }
            } finally {
                server.stop()
                assertFalse(server.isRunning.value)
            }
        }
    }

    @Test
    fun `upnp description parser and lan soap validator handle device xml and block wan endpoints`() {
        val xml = """
            <?xml version="1.0"?>
            <root xmlns="urn:schemas-upnp-org:device-1-0">
              <device>
                <friendlyName>Living Room TV</friendlyName>
                <manufacturer>Sony</manufacturer>
                <modelName>Bravia XR</modelName>
                <UDN>uuid:tv-1234</UDN>
                <serviceList>
                  <service>
                    <serviceType>urn:schemas-upnp-org:service:AVTransport:1</serviceType>
                    <controlURL>/upnp/control/AVTransport1</controlURL>
                    <SCPDURL>/upnp/scpd/AVTransport1.xml</SCPDURL>
                  </service>
                  <service>
                    <serviceType>urn:schemas-upnp-org:service:RenderingControl:1</serviceType>
                    <controlURL>/upnp/control/RenderingControl1</controlURL>
                  </service>
                </serviceList>
              </device>
            </root>
        """.trimIndent()

        val parsed = UpnpDescriptionParser.parseDeviceDescription(xml, "http://192.168.1.40:49152/desc.xml")
        assertNotNull(parsed)
        assertEquals("Living Room TV", parsed!!.friendlyName)
        assertEquals("http://192.168.1.40:49152/upnp/control/AVTransport1", parsed.avTransportControlUrl)
        assertEquals("http://192.168.1.40:49152/upnp/control/RenderingControl1", parsed.renderingControlUrl)
        assertTrue(UpnpDescriptionParser.parseScpdSupportsSeek("<action><name>Seek</name></action>"))

        assertEquals(135_000L, UpnpDescriptionParser.parseUpnpTimeMs("00:02:15"))
        assertEquals("00:02:15", UpnpDescriptionParser.formatUpnpTime(135_000L))
        assertEquals("&lt;A &amp; B&gt;", UpnpDescriptionParser.escapeXml("<A & B>"))

        assertTrue(DlnaSoapController.validateLanHttpUrl("http://192.168.1.40:49152/control").isSuccess)
        assertTrue(DlnaSoapController.validateLanHttpUrl("http://8.8.8.8/evil").isFailure)
        assertTrue(DlnaSoapController.validateLanHttpUrl("ftp://192.168.1.40/file").isFailure)
    }

    @Test
    fun `network stream validator enforces ssrf rules http opt in and header redaction`() {
        val validator = NetworkStreamValidator()

        assertFalse(validator.validate("http://127.0.0.1:8080/video.mp4", allowInsecureHttp = true).isValid)
        assertFalse(validator.validate("https://169.254.169.254/latest/meta-data", allowInsecureHttp = false).isValid)
        assertFalse(validator.validate("http://localhost/stream.m3u8", allowInsecureHttp = true).isValid)

        val httpDenied = validator.validate("http://media.example.org/movie.mp4", allowInsecureHttp = false)
        assertFalse(httpDenied.isValid)
        assertTrue(httpDenied.requiresHttpOptIn)

        val httpAllowed = validator.validate("http://media.example.org/movie.mp4", allowInsecureHttp = true)
        assertTrue(httpAllowed.isValid)
        assertEquals(StreamProtocol.HTTP, httpAllowed.protocol)

        val hls = validator.validate("https://cdn.example.org/live/playlist.m3u8?token=abc", allowInsecureHttp = false)
        assertTrue(hls.isValid)
        assertEquals(StreamProtocol.HLS, hls.protocol)

        val rtsp = validator.validate("rtsp://cam.example.org:554/stream1", allowInsecureHttp = false)
        assertTrue(rtsp.isValid)
        assertEquals(StreamProtocol.RTSP, rtsp.protocol)

        val parsedHeaders = NetworkStreamValidator.parseHeadersText("Authorization: Bearer secret123\nX-Custom: val")
        assertEquals(2, parsedHeaders.size)
        val redacted = NetworkStreamValidator.redactHeadersSummary(parsedHeaders)
        assertTrue(redacted.contains("Authorization: [protected]"))
        assertFalse(redacted.contains("secret123"))
    }

    @Test
    fun `media identity matcher computes deterministic fingerprints matches across paths and excludes vault`() {
        val matcher = MediaIdentityMatcher()

        val vault = sampleItem(id = "vault_99", uri = "vault://vault_99", mime = "audio/mpeg", folder = "Private Vault")
        assertFalse(matcher.isEligibleForContinuity(vault))

        val phoneItem = sampleItem(
            id = "p_1",
            uri = "content://media/external/audio/1",
            mime = "audio/mpeg",
            title = "Midnight Skyline.mp3",
            artist = "Synth-Wave",
            album = "Neon Nights",
            durationMs = 210_500L,
            type = MediaType.AUDIO
        )
        val tabletItem = sampleItem(
            id = "t_99",
            uri = "file:///storage/sdcard/Music/Midnight Skyline.flac",
            mime = "audio/flac",
            title = "Midnight Skyline",
            artist = "Synth Wave",
            album = "Neon Nights",
            durationMs = 210_900L,
            type = MediaType.AUDIO
        )

        val fp1 = matcher.computeFingerprint(phoneItem)
        val fp2 = matcher.computeFingerprint(tabletItem)
        assertTrue(fp1.startsWith("fp_"))
        assertEquals(fp1, fp2)

        val matched = matcher.findBestLocalMatch(
            fingerprint = fp1,
            title = tabletItem.title,
            artist = tabletItem.artist,
            album = tabletItem.album,
            durationMs = tabletItem.durationMs,
            localLibrary = listOf(vault, phoneItem)
        )
        assertEquals("p_1", matched?.id)
    }

    @Test
    fun `android auto library excludes videos and vault items and worker backoff scales exponentially`() {
        val prefs = PreferencesRepositoryImpl(PreferencesDataStore(context))
        val autoLib = AndroidAutoLibrary(db.mediaDao(), db.playlistDao(), prefs)

        val song = MediaEntity(
            id = "song_1", mediaStoreId = 1L, uriString = "content://media/1",
            title = "Roadtrip", artist = "Band", album = "Drive", albumId = 1L,
            folderName = "Music", folderPath = "/Music", durationMs = 180_000L,
            sizeBytes = 4_000_000L, mimeType = "audio/mpeg", dateAddedSec = 100L,
            width = 0, height = 0, bitrate = 320_000, artworkUriString = null, type = MediaType.AUDIO.name
        )
        val video = song.copy(id = "vid_1", type = MediaType.VIDEO.name, mimeType = "video/mp4")
        val vaultAudio = song.copy(id = "vault_song", uriString = "vault://vault_song", folderName = "Private Vault")

        assertTrue(autoLib.isAutoEligibleAudio(song))
        assertFalse(autoLib.isAutoEligibleAudio(video))
        assertFalse(autoLib.isAutoEligibleAudio(vaultAudio))

        assertEquals(15_000L, ContinuitySyncWorker.nextBackoffMs(0))
        assertEquals(30_000L, ContinuitySyncWorker.nextBackoffMs(1))
        assertEquals(60_000L, ContinuitySyncWorker.nextBackoffMs(2))
        assertEquals(960_000L, ContinuitySyncWorker.nextBackoffMs(10))
    }

    @Test
    fun `security hardenings block internal cast paths crlf mime ipv6 ssrf dlna xml injection and smb traversal`() = runBlocking {
        // 1. Cast server internal file rejection & CRLF header sanitization
        assertEquals("video/mp4", CastHttpMediaServer.sanitizeMimeType("video/mp4"))
        assertEquals(
            "application/octet-stream",
            CastHttpMediaServer.sanitizeMimeType("video/mp4\r\nX-Injected: evil")
        )

        val internalVaultSecret = File(context.filesDir, "vault/.vault_auth.bin").apply {
            parentFile?.mkdirs()
            writeBytes("secret".toByteArray())
        }
        val dbCandidate = File(context.dataDir, "databases/mediax_database").apply {
            parentFile?.mkdirs()
            writeBytes("db".toByteArray())
        }
        val server = CastHttpMediaServer(context, NetworkInterfaceHelper(context), db.vaultDao())
        try {
            assertTrue(
                server.registerMedia(
                    sampleItem(id = "int_1", uri = internalVaultSecret.toURI().toString(), mime = "video/mp4"),
                    "video/mp4"
                ).isFailure
            )
            assertTrue(
                server.registerMedia(
                    sampleItem(id = "int_2", uri = dbCandidate.toURI().toString(), mime = "video/mp4"),
                    "video/mp4"
                ).isFailure
            )
        } finally {
            server.stop()
            internalVaultSecret.delete()
            dbCandidate.delete()
        }

        // 2. Network stream IPv6, hex IPv4, and metadata SSRF blocking
        val validator = NetworkStreamValidator()
        assertFalse(validator.validate("http://[::1]:8080/live.m3u8", allowInsecureHttp = true).isValid)
        assertFalse(validator.validate("http://[::ffff:127.0.0.1]/live.m3u8", allowInsecureHttp = true).isValid)
        assertFalse(validator.validate("https://[fe80::1]/live.m3u8", allowInsecureHttp = false).isValid)
        assertFalse(validator.validate("https://[fc00::1]/live.m3u8", allowInsecureHttp = false).isValid)
        assertFalse(validator.validate("http://metadata.internal/latest", allowInsecureHttp = true).isValid)
        assertFalse(validator.validate("http://0x7f000001/video.mp4", allowInsecureHttp = true).isValid)

        // 3. DLNA XML control URL scheme restriction & SOAP action XML injection block
        val maliciousXml = """
            <root><device><friendlyName>BadTV</friendlyName><UDN>uuid:bad</UDN><serviceList>
              <service>
                <serviceType>urn:schemas-upnp-org:service:AVTransport:1</serviceType>
                <controlURL>javascript:alert(1)</controlURL>
              </service>
            </serviceList></device></root>
        """.trimIndent()
        val parsed = UpnpDescriptionParser.parseDeviceDescription(maliciousXml, "http://192.168.1.40:49152/desc.xml")
        assertNull(parsed?.avTransportControlUrl)

        val soap = DlnaSoapController()
        val injectedSoap = soap.sendSoapAction(
            controlUrl = "http://192.168.1.40:49152/upnp/control/AVTransport1",
            serviceUrn = DlnaSoapController.AV_TRANSPORT_URN,
            action = "Play><Injected",
            innerBodyXml = "<InstanceID>0</InstanceID>"
        )
        assertTrue(injectedSoap.isFailure)

        // 4. SMB share and relative path traversal guards
        var shareBlocked = false
        try {
            SmbBrowserClient.sanitizeShareName("../admin")
        } catch (_: IllegalArgumentException) {
            shareBlocked = true
        }
        assertTrue(shareBlocked)

        var pathTraversalBlocked = false
        try {
            SmbBrowserClient.sanitizeSmbRelativePath("movies/../../etc/passwd")
        } catch (_: SecurityException) {
            pathTraversalBlocked = true
        }
        assertTrue(pathTraversalBlocked)
        assertEquals("Movies\\2026\\clip.mp4", SmbBrowserClient.sanitizeSmbRelativePath("/Movies/2026/clip.mp4"))
    }

    private fun sampleItem(
        id: String,
        uri: String,
        mime: String,
        title: String = "Track",
        artist: String = "Artist",
        album: String = "Album",
        folder: String = "Media",
        durationMs: Long = 180_000L,
        type: MediaType = MediaType.VIDEO
    ): MediaItemModel = MediaItemModel(
        id = id,
        mediaStoreId = 1L,
        uriString = uri,
        title = title,
        artist = artist,
        album = album,
        albumId = 1L,
        folderName = folder,
        folderPath = "/$folder",
        durationMs = durationMs,
        sizeBytes = 1024L,
        mimeType = mime,
        dateAddedSec = 100L,
        type = type
    )
}
