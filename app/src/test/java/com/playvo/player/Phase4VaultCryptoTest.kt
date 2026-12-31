package com.playvo.player

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.playvo.player.data.local.MediaXDatabase
import com.playvo.player.data.local.PreferencesDataStore
import com.playvo.player.data.repository.PreferencesRepositoryImpl
import com.playvo.player.data.repository.VaultRepositoryImpl
import com.playvo.player.domain.model.VaultLockReason
import com.playvo.player.vault.MasterKeyProvider
import com.playvo.player.vault.VaultCryptoEngine
import com.playvo.player.vault.VaultSessionManager
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.File
import java.io.RandomAccessFile
import javax.crypto.AEADBadTagException
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase4VaultCryptoTest {

    private lateinit var context: Context
    private lateinit var tempDir: File
    private lateinit var keyProvider: InMemoryTestMasterKeyProvider
    private lateinit var engine: VaultCryptoEngine

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        tempDir = File(context.cacheDir, "vault_crypto_test_${System.nanoTime()}").apply { mkdirs() }
        keyProvider = InMemoryTestMasterKeyProvider()
        engine = VaultCryptoEngine(keyProvider)
    }

    @After
    fun tearDown() {
        tempDir.deleteRecursively()
    }

    @Test
    fun `chunked streaming encryption decrypts identically across multi-chunk random access seeks`() {
        // 160 KB spans 3 chunks (65536 + 65536 + 28928 bytes)
        val plaintext = ByteArray(160_000) { idx -> ((idx * 31 + 7) and 0xFF).toByte() }
        val encFile = File(tempDir, "sample.enc")

        val result = engine.encryptStream(
            input = ByteArrayInputStream(plaintext),
            destinationFile = encFile,
            isCancelled = { false },
            onBytesProcessed = {}
        )
        assertEquals(plaintext.size.toLong(), result.plaintextSize)
        assertTrue(encFile.exists())
        assertTrue(result.sha256Hex.length == 64)

        // Full stream decryption check via readDecryptedRange
        RandomAccessFile(encFile, "r").use { raf ->
            val header = engine.readHeader(raf)
            assertEquals(plaintext.size.toLong(), header.plaintextSize)

            // Random seek crossing chunk 0 -> chunk 1 boundary (65,000 .. 67,000)
            val crossBoundary = ByteArray(2_000)
            val readCross = engine.readDecryptedRange(raf, header, 65_000L, crossBoundary, 0, crossBoundary.size)
            assertEquals(2_000, readCross)
            assertArrayEquals(plaintext.copyOfRange(65_000, 67_000), crossBoundary)

            // Random seek crossing chunk 1 -> chunk 2 tail boundary (130,500 .. 160,000)
            val tailBuf = ByteArray(35_000)
            val readTail = engine.readDecryptedRange(raf, header, 130_500L, tailBuf, 0, tailBuf.size)
            assertEquals(160_000 - 130_500, readTail)
            assertArrayEquals(
                plaintext.copyOfRange(130_500, 160_000),
                tailBuf.copyOfRange(0, readTail)
            )
        }

        // Full buffer decryption round-trip
        val decryptedAll = engine.decryptFileToBytes(encFile)
        assertArrayEquals(plaintext, decryptedAll)
    }

    @Test
    fun `tampered ciphertext and wrong key fail GCM authentication with AEADBadTagException`() {
        val plaintext = "Top secret MediaX studio clip".repeat(200).toByteArray()
        val encFile = File(tempDir, "tamper.enc")
        engine.encryptStream(ByteArrayInputStream(plaintext), encFile, isCancelled = { false }, onBytesProcessed = {})

        // Wrong key check
        val wrongEngine = VaultCryptoEngine(InMemoryTestMasterKeyProvider())
        var wrongKeyFailed = false
        try {
            wrongEngine.decryptFileToBytes(encFile)
        } catch (_: AEADBadTagException) {
            wrongKeyFailed = true
        }
        assertTrue("Expected AEADBadTagException when decrypting with wrong key", wrongKeyFailed)

        // Tamper ciphertext byte
        val raw = encFile.readBytes()
        raw[40] = (raw[40].toInt() xor 0x55).toByte()
        encFile.writeBytes(raw)

        var tamperFailed = false
        try {
            engine.decryptFileToBytes(encFile)
        } catch (_: AEADBadTagException) {
            tamperFailed = true
        }
        assertTrue("Expected AEADBadTagException on tampered ciphertext", tamperFailed)
    }

    @Test
    fun `identical plaintexts receive unique random base IVs and distinct ciphertexts`() {
        val plaintext = "Identical file payload".toByteArray()
        val enc1 = File(tempDir, "copy1.enc")
        val enc2 = File(tempDir, "copy2.enc")

        engine.encryptStream(ByteArrayInputStream(plaintext), enc1, isCancelled = { false }, onBytesProcessed = {})
        engine.encryptStream(ByteArrayInputStream(plaintext), enc2, isCancelled = { false }, onBytesProcessed = {})

        val h1 = RandomAccessFile(enc1, "r").use { engine.readHeader(it) }
        val h2 = RandomAccessFile(enc2, "r").use { engine.readHeader(it) }
        assertFalse(h1.baseIv.contentEquals(h2.baseIv))
        assertFalse(enc1.readBytes().contentEquals(enc2.readBytes()))
    }

    @Test
    fun `cancelled encryption cleans up temp and destination files cleanly`() {
        val plaintext = ByteArray(200_000) { 1 }
        val encFile = File(tempDir, "cancelled.enc")
        var chunksProcessed = 0

        var threwInterrupted = false
        try {
            engine.encryptStream(
                input = ByteArrayInputStream(plaintext),
                destinationFile = encFile,
                isCancelled = { chunksProcessed >= 1 },
                onBytesProcessed = { chunksProcessed++ }
            )
        } catch (_: InterruptedException) {
            threwInterrupted = true
        }

        assertTrue(threwInterrupted)
        assertFalse(encFile.exists())
        assertFalse(File(tempDir, "cancelled.enc.tmp").exists())
    }

    @Test
    fun `pbkdf2 pin hashing and small blob sealing plus session manager auto-lock work`() {
        val salt = engine.generateSalt()
        val hash1 = engine.hashSecretPbkdf2("123456".toCharArray(), salt, iterations = 10_000)
        val hash2 = engine.hashSecretPbkdf2("123456".toCharArray(), salt, iterations = 10_000)
        val wrong = engine.hashSecretPbkdf2("654321".toCharArray(), salt, iterations = 10_000)

        assertTrue(engine.constantTimeEquals(hash1, hash2))
        assertFalse(engine.constantTimeEquals(hash1, wrong))

        val sealed = engine.encryptSmallBlob(hash1)
        val unsealed = engine.decryptSmallBlob(sealed)
        assertArrayEquals(hash1, unsealed)

        val session = VaultSessionManager(context)
        session.updateCatalogStats(
            isInitialized = true,
            hasPin = true,
            hasRecovery = true,
            itemCount = 2,
            totalBytes = 2048L
        )
        session.setAutoLockMinutes(1)
        session.markUnlocked()
        assertTrue(session.status.value.isUnlocked)

        session.onAppBackgrounded()
        assertFalse(session.status.value.isUnlocked)
        assertEquals(VaultLockReason.LOCKED_BACKGROUND, session.status.value.lockReason)

        session.markUnlocked()
        session.lock(VaultLockReason.LOCKED_MANUAL)
        assertFalse(session.status.value.isUnlocked)
        assertEquals(VaultLockReason.LOCKED_MANUAL, session.status.value.lockReason)
        assertNotEquals(VaultLockReason.UNLOCKED, session.status.value.lockReason)
    }

    @Test
    fun `vault brute force lockout blocks repeated wrong pins and rejects valid pin during cooldown`() = runBlocking {
        val vaultDir = File(context.filesDir, "vault").apply { deleteRecursively() }
        val db = Room.inMemoryDatabaseBuilder(context, MediaXDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val prefs = PreferencesRepositoryImpl(PreferencesDataStore(context))
            val session = VaultSessionManager(context)
            val repo = VaultRepositoryImpl(context, db.vaultDao(), engine, session, prefs)

            assertTrue(repo.setupVault("2468", "emerald river horizon").isFailure)
            assertTrue(repo.setupVault("246810", "emerald river horizon").isSuccess)
            repo.lockVault(manual = true)
            assertFalse(session.status.value.isUnlocked)

            repeat(VaultRepositoryImpl.MAX_ATTEMPTS_BEFORE_LOCKOUT - 1) {
                val res = repo.unlockWithPin("000000")
                assertTrue(res.isFailure)
                assertFalse(session.status.value.isUnlocked)
            }

            // 5th wrong attempt triggers persisted cooldown lockout
            val trigger = repo.unlockWithPin("000000")
            assertTrue(trigger.isFailure)
            assertTrue(trigger.exceptionOrNull()?.message.orEmpty().contains("locked", ignoreCase = true))

            // Even the valid PIN must be rejected during active cooldown
            val validDuringCooldown = repo.unlockWithPin("246810")
            assertTrue(validDuringCooldown.isFailure)
            assertFalse(session.status.value.isUnlocked)
            assertTrue(
                validDuringCooldown.exceptionOrNull()?.message.orEmpty()
                    .contains("Too many incorrect attempts", ignoreCase = true)
            )
        } finally {
            db.close()
            vaultDir.deleteRecursively()
        }
    }

    private class InMemoryTestMasterKeyProvider : MasterKeyProvider {
        private val masterKey: SecretKey = KeyGenerator.getInstance("AES").apply {
            init(256)
        }.generateKey()
        private val blobKey: SecretKey = KeyGenerator.getInstance("AES").apply {
            init(256)
        }.generateKey()

        override fun getOrCreateMasterKey(): SecretKey = masterKey
        override fun getOrCreateBlobKey(): SecretKey = blobKey
        override fun hasMasterKey(): Boolean = true
    }
}
