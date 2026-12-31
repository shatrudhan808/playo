package com.playvo.player.vault

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.min

interface MasterKeyProvider {
    fun getOrCreateMasterKey(): SecretKey
    fun getOrCreateBlobKey(): SecretKey = getOrCreateMasterKey()
    fun hasMasterKey(): Boolean
}

@Singleton
class AndroidKeyStoreMasterKeyProvider @Inject constructor() : MasterKeyProvider {
    override fun hasMasterKey(): Boolean {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        return ks.containsAlias(KEY_ALIAS) || ks.containsAlias(BLOB_KEY_ALIAS)
    }

    override fun getOrCreateMasterKey(): SecretKey =
        getOrCreateAesGcmKey(alias = KEY_ALIAS, randomizedEncryptionRequired = false)

    override fun getOrCreateBlobKey(): SecretKey =
        getOrCreateAesGcmKey(alias = BLOB_KEY_ALIAS, randomizedEncryptionRequired = true)

    private fun getOrCreateAesGcmKey(
        alias: String,
        randomizedEncryptionRequired: Boolean
    ): SecretKey {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = ks.getKey(alias, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            alias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(randomizedEncryptionRequired)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    sealed interface BiometricCipherResult {
        data class Available(val cipher: Cipher) : BiometricCipherResult
        data object Invalidated : BiometricCipherResult
        data object Unavailable : BiometricCipherResult
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "mediax_vault_master_key_v1"
        private const val BLOB_KEY_ALIAS = "mediax_vault_blob_key_v2"
        const val BIOMETRIC_KEY_ALIAS = "playo_vault_bio_auth_v1"

        fun createBiometricCipherResult(): BiometricCipherResult {
            if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.R) {
                return BiometricCipherResult.Unavailable
            }
            return try {
                val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
                val key = (ks.getKey(BIOMETRIC_KEY_ALIAS, null) as? SecretKey) ?: generateBiometricAuthKey()
                val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
                    init(Cipher.ENCRYPT_MODE, key)
                }
                BiometricCipherResult.Available(cipher)
            } catch (_: android.security.keystore.KeyPermanentlyInvalidatedException) {
                runCatching {
                    val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
                    if (ks.containsAlias(BIOMETRIC_KEY_ALIAS)) {
                        ks.deleteEntry(BIOMETRIC_KEY_ALIAS)
                    }
                }
                BiometricCipherResult.Invalidated
            } catch (_: Exception) {
                BiometricCipherResult.Unavailable
            }
        }

        private fun generateBiometricAuthKey(): SecretKey {
            val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
            val spec = KeyGenParameterSpec.Builder(
                BIOMETRIC_KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setUserAuthenticationRequired(true)
                .setUserAuthenticationParameters(
                    0,
                    KeyProperties.AUTH_BIOMETRIC_STRONG or KeyProperties.AUTH_DEVICE_CREDENTIAL
                )
                .setInvalidatedByBiometricEnrollment(true)
                .build()
            generator.init(spec)
            return generator.generateKey()
        }

        fun createBiometricCipherOrNull(): Cipher? =
            (createBiometricCipherResult() as? BiometricCipherResult.Available)?.cipher
    }
}

data class VaultFileHeader(
    val chunkSize: Int,
    val plaintextSize: Long,
    val baseIv: ByteArray
)

data class VaultEncryptionResult(
    val plaintextSize: Long,
    val sha256Hex: String
)

@Singleton
class VaultCryptoEngine @Inject constructor(
    private val keyProvider: MasterKeyProvider
) {
    private val secureRandom = SecureRandom()

    fun encryptStream(
        input: InputStream,
        destinationFile: File,
        isCancelled: () -> Boolean,
        onBytesProcessed: (Long) -> Unit
    ): VaultEncryptionResult {
        val parentDir = destinationFile.parentFile
        if (parentDir != null && !parentDir.exists()) {
            parentDir.mkdirs()
        }
        val tempFile = File(parentDir, "${destinationFile.name}.tmp")
        if (tempFile.exists()) tempFile.delete()

        val key = keyProvider.getOrCreateMasterKey()
        val baseIv = ByteArray(IV_LEN_BYTES).also { secureRandom.nextBytes(it) }
        val digest = MessageDigest.getInstance("SHA-256")
        var totalPlaintextBytes = 0L

        try {
            RandomAccessFile(tempFile, "rw").use { raf ->
                // Write placeholder header; update plaintextSize at the end once verified
                raf.write(writeHeaderBytes(DEFAULT_CHUNK_SIZE, 0L, baseIv))

                val buffer = ByteArray(DEFAULT_CHUNK_SIZE)
                var chunkIndex = 0
                while (true) {
                    if (isCancelled()) {
                        throw InterruptedException("Vault import cancelled by user")
                    }
                    var readTotal = 0
                    while (readTotal < buffer.size) {
                        val n = input.read(buffer, readTotal, buffer.size - readTotal)
                        if (n <= 0) break
                        readTotal += n
                    }
                    if (readTotal <= 0) break

                    digest.update(buffer, 0, readTotal)
                    totalPlaintextBytes += readTotal
                    onBytesProcessed(totalPlaintextBytes)

                    val iv = deriveChunkIv(baseIv, chunkIndex)
                    val cipher = Cipher.getInstance(TRANSFORMATION)
                    cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
                    cipher.updateAAD(buildChunkAad(chunkIndex))
                    val encryptedChunk = cipher.doFinal(buffer, 0, readTotal)
                    raf.write(encryptedChunk)
                    chunkIndex++
                }

                // Rewrite final header with exact plaintextSize
                raf.seek(0L)
                raf.write(writeHeaderBytes(DEFAULT_CHUNK_SIZE, totalPlaintextBytes, baseIv))
                raf.fd.sync()
            }

            if (isCancelled()) {
                throw InterruptedException("Vault import cancelled before commit")
            }

            if (destinationFile.exists()) {
                destinationFile.delete()
            }
            if (!tempFile.renameTo(destinationFile)) {
                tempFile.copyTo(destinationFile, overwrite = true)
                tempFile.delete()
            }

            val shaHex = digest.digest().joinToString("") { "%02x".format(it) }
            return VaultEncryptionResult(
                plaintextSize = totalPlaintextBytes,
                sha256Hex = shaHex
            )
        } catch (t: Throwable) {
            runCatching { tempFile.delete() }
            runCatching {
                if (!destinationFile.exists()) return@runCatching
                destinationFile.delete()
            }
            throw t
        }
    }

    fun readHeader(raf: RandomAccessFile): VaultFileHeader {
        raf.seek(0L)
        val header = ByteArray(HEADER_LEN_BYTES)
        raf.readFully(header)
        val buf = ByteBuffer.wrap(header)
        val magic = ByteArray(4)
        buf.get(magic)
        require(magic.contentEquals(MAGIC)) { "Invalid encrypted vault file header" }
        val chunkSize = buf.int
        require(chunkSize in 1024..1048576) { "Corrupted chunk size: $chunkSize" }
        val plaintextSize = buf.long
        require(plaintextSize >= 0L) { "Corrupted plaintext size: $plaintextSize" }
        val baseIv = ByteArray(IV_LEN_BYTES)
        buf.get(baseIv)
        return VaultFileHeader(chunkSize = chunkSize, plaintextSize = plaintextSize, baseIv = baseIv)
    }

    fun readDecryptedRange(
        raf: RandomAccessFile,
        header: VaultFileHeader,
        plaintextOffset: Long,
        dest: ByteArray,
        destOffset: Int,
        length: Int
    ): Int {
        if (plaintextOffset >= header.plaintextSize || length <= 0) return -1
        val key = keyProvider.getOrCreateMasterKey()
        val remainingInFile = header.plaintextSize - plaintextOffset
        val toRead = min(length.toLong(), remainingInFile).toInt()
        var bytesCopied = 0
        var currentPos = plaintextOffset

        while (bytesCopied < toRead) {
            val chunkIndex = (currentPos / header.chunkSize).toInt()
            val offsetInChunk = (currentPos % header.chunkSize).toInt()
            val chunkPlainLen = min(
                header.chunkSize.toLong(),
                header.plaintextSize - (chunkIndex.toLong() * header.chunkSize)
            ).toInt()
            val encryptedChunkLen = chunkPlainLen + GCM_TAG_BYTES
            val fileOffset = HEADER_LEN_BYTES.toLong() +
                chunkIndex.toLong() * (header.chunkSize + GCM_TAG_BYTES).toLong()

            raf.seek(fileOffset)
            val cipherBytes = ByteArray(encryptedChunkLen)
            raf.readFully(cipherBytes)

            val iv = deriveChunkIv(header.baseIv, chunkIndex)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.updateAAD(buildChunkAad(chunkIndex))
            val plainChunk = cipher.doFinal(cipherBytes)

            val availableFromChunk = plainChunk.size - offsetInChunk
            val step = min(toRead - bytesCopied, availableFromChunk)
            System.arraycopy(plainChunk, offsetInChunk, dest, destOffset + bytesCopied, step)
            plainChunk.fill(0)

            bytesCopied += step
            currentPos += step
        }
        return bytesCopied
    }

    fun decryptFileToBytes(encryptedFile: File): ByteArray {
        RandomAccessFile(encryptedFile, "r").use { raf ->
            val header = readHeader(raf)
            if (header.plaintextSize == 0L) return ByteArray(0)
            require(header.plaintextSize <= 32 * 1024 * 1024L) { "Preview file too large to buffer in RAM" }
            val out = ByteArrayOutputStream(header.plaintextSize.toInt())
            val buf = ByteArray(header.chunkSize)
            var offset = 0L
            while (offset < header.plaintextSize) {
                val read = readDecryptedRange(raf, header, offset, buf, 0, buf.size)
                if (read <= 0) break
                out.write(buf, 0, read)
                offset += read
            }
            return out.toByteArray()
        }
    }

    fun encryptSmallBlob(plaintext: ByteArray): ByteArray {
        val key = keyProvider.getOrCreateBlobKey()
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val iv = cipher.iv
        require(iv != null && iv.isNotEmpty() && iv.size <= 255) { "Invalid cipher IV" }
        val sealed = cipher.doFinal(plaintext)
        return ByteBuffer.allocate(2 + iv.size + sealed.size)
            .put(BLOB_VERSION_V2)
            .put(iv.size.toByte())
            .put(iv)
            .put(sealed)
            .array()
    }

    fun decryptSmallBlob(blob: ByteArray): ByteArray {
        require(blob.size > 1 + IV_LEN_BYTES + GCM_TAG_BYTES) { "Invalid sealed blob" }
        val buf = ByteBuffer.wrap(blob)
        val version = buf.get()
        return when (version) {
            BLOB_VERSION_V2 -> {
                val ivLen = buf.get().toInt() and 0xFF
                require(ivLen in 12..32 && buf.remaining() > ivLen + GCM_TAG_BYTES) { "Invalid v2 blob" }
                val iv = ByteArray(ivLen)
                buf.get(iv)
                val cipherBytes = ByteArray(buf.remaining())
                buf.get(cipherBytes)
                val cipher = Cipher.getInstance(TRANSFORMATION)
                cipher.init(
                    Cipher.DECRYPT_MODE,
                    keyProvider.getOrCreateBlobKey(),
                    GCMParameterSpec(GCM_TAG_BITS, iv)
                )
                cipher.doFinal(cipherBytes)
            }
            BLOB_VERSION_V1 -> {
                val iv = ByteArray(IV_LEN_BYTES)
                buf.get(iv)
                val cipherBytes = ByteArray(buf.remaining())
                buf.get(cipherBytes)
                val cipher = Cipher.getInstance(TRANSFORMATION)
                cipher.init(
                    Cipher.DECRYPT_MODE,
                    keyProvider.getOrCreateMasterKey(),
                    GCMParameterSpec(GCM_TAG_BITS, iv)
                )
                cipher.doFinal(cipherBytes)
            }
            else -> throw IllegalArgumentException("Unsupported blob version")
        }
    }

    fun generateSalt(): ByteArray = ByteArray(16).also { secureRandom.nextBytes(it) }

    fun hashSecretPbkdf2(secret: CharArray, salt: ByteArray, iterations: Int = PBKDF2_ITERATIONS): ByteArray {
        val spec = PBEKeySpec(secret, salt, iterations, 256)
        return try {
            val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            factory.generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
            secret.fill('\u0000')
        }
    }

    fun constantTimeEquals(a: ByteArray, b: ByteArray): Boolean = MessageDigest.isEqual(a, b)

    private fun writeHeaderBytes(chunkSize: Int, plaintextSize: Long, baseIv: ByteArray): ByteArray =
        ByteBuffer.allocate(HEADER_LEN_BYTES)
            .put(MAGIC)
            .putInt(chunkSize)
            .putLong(plaintextSize)
            .put(baseIv)
            .array()

    private fun deriveChunkIv(baseIv: ByteArray, chunkIndex: Int): ByteArray {
        val iv = baseIv.copyOf()
        val counter = ByteBuffer.allocate(4).putInt(chunkIndex).array()
        for (i in 0 until 4) {
            iv[iv.size - 4 + i] = (iv[iv.size - 4 + i].toInt() xor counter[i].toInt()).toByte()
        }
        return iv
    }

    private fun buildChunkAad(chunkIndex: Int): ByteArray =
        ByteBuffer.allocate(8)
            .put(MAGIC)
            .putInt(chunkIndex)
            .array()

    companion object {
        private val MAGIC = byteArrayOf('M'.code.toByte(), 'X'.code.toByte(), 'V'.code.toByte(), '1'.code.toByte())
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val BLOB_VERSION_V1: Byte = 1
        private const val BLOB_VERSION_V2: Byte = 2
        private const val IV_LEN_BYTES = 12
        private const val GCM_TAG_BITS = 128
        private const val GCM_TAG_BYTES = 16
        private const val HEADER_LEN_BYTES = 4 + 4 + 8 + IV_LEN_BYTES // 28 bytes
        const val DEFAULT_CHUNK_SIZE = 65536
        const val LEGACY_PBKDF2_ITERATIONS = 100_000
        const val PBKDF2_ITERATIONS = 310_000
    }
}
