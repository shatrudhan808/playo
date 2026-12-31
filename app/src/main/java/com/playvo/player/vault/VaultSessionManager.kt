package com.playvo.player.vault

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.view.WindowManager
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.playvo.player.domain.model.VaultLockReason
import com.playvo.player.domain.model.VaultStatus
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class VaultSessionManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val _status = MutableStateFlow(
        VaultStatus(
            biometricSupported = isBiometricOrCredentialAvailable(context)
        )
    )
    val status: StateFlow<VaultStatus> = _status.asStateFlow()

    @Volatile
    private var lastActivityTimestampMs: Long = 0L

    @Volatile
    private var configuredAutoLockMinutes: Int = 1

    fun updateCatalogStats(
        isInitialized: Boolean,
        hasPin: Boolean,
        hasRecovery: Boolean,
        itemCount: Int,
        totalBytes: Long
    ) {
        _status.update { current ->
            val resolvedReason = when {
                !isInitialized -> VaultLockReason.NOT_INITIALIZED
                current.isUnlocked -> VaultLockReason.UNLOCKED
                current.lockReason == VaultLockReason.NOT_INITIALIZED -> VaultLockReason.LOCKED_MANUAL
                else -> current.lockReason
            }
            current.copy(
                isInitialized = isInitialized,
                hasPinConfigured = hasPin,
                hasRecoveryConfigured = hasRecovery,
                biometricSupported = isBiometricOrCredentialAvailable(context),
                isUnlocked = isInitialized && current.isUnlocked,
                lockReason = resolvedReason,
                itemCount = itemCount,
                totalEncryptedBytes = totalBytes
            )
        }
    }

    fun setAutoLockMinutes(minutes: Int) {
        configuredAutoLockMinutes = minutes
    }

    fun markUnlocked() {
        lastActivityTimestampMs = System.currentTimeMillis()
        _status.update {
            it.copy(
                isUnlocked = true,
                lockReason = VaultLockReason.UNLOCKED
            )
        }
    }

    fun recordUserActivity() {
        if (_status.value.isUnlocked) {
            lastActivityTimestampMs = System.currentTimeMillis()
        }
    }

    fun lock(reason: VaultLockReason) {
        if (!_status.value.isInitialized) return
        _status.update {
            it.copy(
                isUnlocked = false,
                lockReason = reason
            )
        }
    }

    fun onAppBackgrounded() {
        if (!_status.value.isUnlocked) return
        // Lock immediately on background when auto-lock is immediate (0) or short timeout (<= 5m),
        // or respect explicit Never (-1).
        if (configuredAutoLockMinutes >= 0) {
            lock(VaultLockReason.LOCKED_BACKGROUND)
        }
    }

    fun checkIdleTimeout() {
        val current = _status.value
        if (!current.isUnlocked) return
        val timeoutMinutes = configuredAutoLockMinutes
        if (timeoutMinutes <= 0) return
        val elapsedMs = System.currentTimeMillis() - lastActivityTimestampMs
        if (elapsedMs > timeoutMinutes * 60_000L) {
            lock(VaultLockReason.LOCKED_TIMEOUT)
        }
    }

    fun isUnlockedNow(): Boolean {
        checkIdleTimeout()
        return _status.value.isUnlocked
    }

    companion object {
        fun allowedAuthenticators(): Int =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                BiometricManager.Authenticators.BIOMETRIC_STRONG or
                    BiometricManager.Authenticators.DEVICE_CREDENTIAL
            } else {
                BiometricManager.Authenticators.BIOMETRIC_WEAK or
                    BiometricManager.Authenticators.DEVICE_CREDENTIAL
            }

        fun isBiometricOrCredentialAvailable(context: Context): Boolean {
            return runCatching {
                val manager = BiometricManager.from(context)
                manager.canAuthenticate(allowedAuthenticators()) == BiometricManager.BIOMETRIC_SUCCESS
            }.getOrDefault(false)
        }

        fun launchBiometricPrompt(
            activity: FragmentActivity,
            title: String,
            subtitle: String,
            cryptoObject: BiometricPrompt.CryptoObject? = null,
            onSuccess: () -> Unit,
            onError: (String) -> Unit
        ) {
            val executor = ContextCompat.getMainExecutor(activity)
            val prompt = BiometricPrompt(
                activity,
                executor,
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                        if (cryptoObject != null) {
                            val verifiedCipher = result.cryptoObject?.cipher
                            val proofOk = runCatching {
                                verifiedCipher?.doFinal(byteArrayOf(0x01)) != null
                            }.getOrDefault(false)
                            if (!proofOk) {
                                onError("Biometric cryptographic verification failed. Use your Vault PIN.")
                                return
                            }
                        }
                        onSuccess()
                    }

                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                        onError(errString.toString())
                    }

                    override fun onAuthenticationFailed() {
                        onError("Authentication failed. Try again or use your Vault PIN.")
                    }
                }
            )
            val promptInfo = BiometricPrompt.PromptInfo.Builder()
                .setTitle(title)
                .setSubtitle(subtitle)
                .setAllowedAuthenticators(allowedAuthenticators())
                .build()
            if (cryptoObject != null) {
                prompt.authenticate(promptInfo, cryptoObject)
            } else {
                prompt.authenticate(promptInfo)
            }
        }
    }
}

private object VaultScreenSecurityCounter {
    private val lock = Any()
    private val activeCounts = mutableMapOf<Int, Int>()

    fun acquire(activity: Activity) {
        val id = System.identityHashCode(activity)
        val shouldEnable = synchronized(lock) {
            val next = (activeCounts[id] ?: 0) + 1
            activeCounts[id] = next
            next == 1
        }
        if (shouldEnable) {
            activity.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    fun release(activity: Activity) {
        val id = System.identityHashCode(activity)
        val shouldDisable = synchronized(lock) {
            val current = activeCounts[id] ?: 0
            if (current <= 1) {
                activeCounts.remove(id)
                true
            } else {
                activeCounts[id] = current - 1
                false
            }
        }
        if (shouldDisable) {
            activity.window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }
}

@Composable
fun ProtectVaultScreenEffect() {
    val context = LocalContext.current
    DisposableEffect(context) {
        val activity = context.findActivity()
        if (activity != null) {
            VaultScreenSecurityCounter.acquire(activity)
        }
        onDispose {
            if (activity != null) {
                VaultScreenSecurityCounter.release(activity)
            }
        }
    }
}

tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
