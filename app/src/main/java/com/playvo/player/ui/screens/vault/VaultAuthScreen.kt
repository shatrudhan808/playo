package com.playvo.player.ui.screens.vault

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.biometric.BiometricPrompt
import com.playvo.player.ui.components.MediaXTopBar
import com.playvo.player.vault.AndroidKeyStoreMasterKeyProvider
import com.playvo.player.vault.ProtectVaultScreenEffect
import com.playvo.player.vault.VaultSessionManager
import com.playvo.player.vault.findActivity

@Composable
fun VaultAuthScreen(
    onBackClick: () -> Unit,
    onUnlocked: () -> Unit,
    viewModel: VaultViewModel = hiltViewModel()
) {
    ProtectVaultScreenEffect()

    val status by viewModel.vaultStatus.collectAsStateWithLifecycle()
    val errorMessage by viewModel.errorMessage.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() as? FragmentActivity }

    var pinInput by remember { mutableStateOf("") }
    var showRecoveryDialog by remember { mutableStateOf(false) }
    var recoveryInput by remember { mutableStateOf("") }
    var newPinInput by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        MediaXTopBar(
            title = "Unlock Private Vault",
            subtitle = "${status.itemCount} encrypted item(s)",
            showBackButton = true,
            onBackClick = onBackClick
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Lock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(56.dp)
            )
            Spacer(modifier = Modifier.height(14.dp))
            Text("Private Vault Locked", style = MaterialTheme.typography.headlineSmall)
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Authenticate with your Vault PIN or device biometrics to decrypt playback.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(20.dp))

            OutlinedTextField(
                value = pinInput,
                onValueChange = { pinInput = it },
                label = { Text("Vault PIN") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("vault_auth_pin_input")
            )

            if (errorMessage != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = errorMessage!!,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Spacer(modifier = Modifier.height(14.dp))
            Button(
                onClick = {
                    val candidate = pinInput
                    pinInput = ""
                    viewModel.unlockWithPin(candidate, onUnlocked)
                },
                enabled = pinInput.isNotBlank(),
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("vault_auth_unlock_button")
            ) {
                Text("Unlock with PIN")
            }

            if (status.biometricSupported && activity != null) {
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = {
                        when (val bioResult = AndroidKeyStoreMasterKeyProvider.createBiometricCipherResult()) {
                            is AndroidKeyStoreMasterKeyProvider.BiometricCipherResult.Invalidated -> {
                                viewModel.setAuthError(
                                    "Device biometrics changed. Unlock once with your Vault PIN to re-enable biometric unlock."
                                )
                            }
                            is AndroidKeyStoreMasterKeyProvider.BiometricCipherResult.Available -> {
                                VaultSessionManager.launchBiometricPrompt(
                                    activity = activity,
                                    title = "Unlock Playo Private Vault",
                                    subtitle = "Verify your identity to access encrypted files",
                                    cryptoObject = BiometricPrompt.CryptoObject(bioResult.cipher),
                                    onSuccess = { viewModel.markBiometricSuccess(onUnlocked) },
                                    onError = { msg -> viewModel.setAuthError(msg) }
                                )
                            }
                            is AndroidKeyStoreMasterKeyProvider.BiometricCipherResult.Unavailable -> {
                                VaultSessionManager.launchBiometricPrompt(
                                    activity = activity,
                                    title = "Unlock Playo Private Vault",
                                    subtitle = "Verify your identity to access encrypted files",
                                    onSuccess = { viewModel.markBiometricSuccess(onUnlocked) },
                                    onError = { msg -> viewModel.setAuthError(msg) }
                                )
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("vault_auth_biometric_button")
                ) {
                    Icon(Icons.Rounded.Fingerprint, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Use Biometrics / Device Lock")
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            TextButton(onClick = { showRecoveryDialog = true }) {
                Text("Forgot PIN? Use Recovery Phrase")
            }
        }
    }

    if (showRecoveryDialog) {
        AlertDialog(
            onDismissRequest = {
                showRecoveryDialog = false
                recoveryInput = ""
                newPinInput = ""
            },
            title = { Text("Recover Private Vault") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = recoveryInput,
                        onValueChange = { recoveryInput = it },
                        label = { Text("Recovery Passphrase") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = newPinInput,
                        onValueChange = { newPinInput = it },
                        label = { Text("New PIN (optional, min 6 chars)") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val phrase = recoveryInput
                        val updatedPin = newPinInput.takeIf { it.isNotBlank() }
                        recoveryInput = ""
                        newPinInput = ""
                        showRecoveryDialog = false
                        viewModel.unlockWithRecovery(
                            phrase = phrase,
                            newPin = updatedPin,
                            onSuccess = onUnlocked
                        )
                    },
                    enabled = recoveryInput.isNotBlank()
                ) { Text("Verify & Unlock") }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showRecoveryDialog = false
                        recoveryInput = ""
                        newPinInput = ""
                    }
                ) { Text("Cancel") }
            }
        )
    }
}
