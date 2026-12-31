package com.playvo.player.vault

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import java.io.IOException
import java.io.RandomAccessFile

@UnstableApi
class VaultMediaDataSource(
    private val cryptoEngine: VaultCryptoEngine,
    private val sessionManager: VaultSessionManager,
    private val resolveEncryptedFilePath: (vaultId: String) -> String?
) : BaseDataSource(/* isNetwork = */ false) {

    private var activeUri: Uri? = null
    private var raf: RandomAccessFile? = null
    private var header: VaultFileHeader? = null
    private var readPosition: Long = 0L
    private var bytesRemaining: Long = 0L
    private var opened: Boolean = false

    override fun open(dataSpec: DataSpec): Long {
        if (!sessionManager.isUnlockedNow()) {
            throw IOException("Private Vault is locked")
        }
        val uri = dataSpec.uri
        if (uri.scheme != VAULT_SCHEME) {
            throw IOException("Unsupported scheme for VaultMediaDataSource: ${uri.scheme}")
        }
        val vaultId = uri.host?.takeIf { it.isNotBlank() }
            ?: uri.pathSegments.firstOrNull()
            ?: throw IOException("Missing vault item ID in URI: $uri")

        val encryptedPath = resolveEncryptedFilePath(vaultId)
            ?: throw IOException("Encrypted vault file not found for ID: $vaultId")

        transferInitializing(dataSpec)
        val fileRaf = RandomAccessFile(encryptedPath, "r")
        val fileHeader = cryptoEngine.readHeader(fileRaf)

        if (dataSpec.position > fileHeader.plaintextSize) {
            fileRaf.close()
            throw IOException("Seek position out of range")
        }

        activeUri = uri
        raf = fileRaf
        header = fileHeader
        readPosition = dataSpec.position
        bytesRemaining = if (dataSpec.length != C.LENGTH_UNSET.toLong()) {
            dataSpec.length
        } else {
            fileHeader.plaintextSize - dataSpec.position
        }
        opened = true
        transferStarted(dataSpec)
        return bytesRemaining
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (!sessionManager.isUnlockedNow()) {
            throw IOException("Private Vault locked during playback")
        }
        val currentHeader = header ?: return C.RESULT_END_OF_INPUT
        val currentRaf = raf ?: return C.RESULT_END_OF_INPUT
        if (bytesRemaining <= 0L) return C.RESULT_END_OF_INPUT

        val toRead = minOf(length.toLong(), bytesRemaining).toInt()
        val decrypted = cryptoEngine.readDecryptedRange(
            raf = currentRaf,
            header = currentHeader,
            plaintextOffset = readPosition,
            dest = buffer,
            destOffset = offset,
            length = toRead
        )
        if (decrypted <= 0) return C.RESULT_END_OF_INPUT

        readPosition += decrypted
        bytesRemaining -= decrypted
        bytesTransferred(decrypted)
        return decrypted
    }

    override fun getUri(): Uri? = activeUri

    override fun close() {
        activeUri = null
        header = null
        try {
            raf?.close()
        } finally {
            raf = null
            if (opened) {
                opened = false
                transferEnded()
            }
        }
    }

    class Factory(
        private val cryptoEngine: VaultCryptoEngine,
        private val sessionManager: VaultSessionManager,
        private val resolveEncryptedFilePath: (vaultId: String) -> String?
    ) : DataSource.Factory {
        override fun createDataSource(): DataSource =
            VaultMediaDataSource(cryptoEngine, sessionManager, resolveEncryptedFilePath)
    }

    companion object {
        const val VAULT_SCHEME = "vault"

        fun uriForItem(vaultId: String): Uri = Uri.parse("$VAULT_SCHEME://$vaultId")
    }
}
