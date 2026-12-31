package com.playvo.player.ui.screens.vault

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.playvo.player.ui.components.MediaXTopBar
import com.playvo.player.vault.ProtectVaultScreenEffect

@Composable
fun VaultSetupScreen(
    onBackClick: () -> Unit,
    onSetupComplete: () -> Unit,
    viewModel: VaultViewModel = hiltViewModel()
) {
    ProtectVaultScreenEffect()

    val errorMessage by viewModel.errorMessage.collectAsStateWithLifecycle()
    var pin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var recoveryPhrase by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        MediaXTopBar(
            title = "Setup Private Vault",
            subtitle = "Android Keystore AES-256 GCM Encryption",
            showBackButton = true,
            onBackClick = onBackClick
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(18.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text("Hardware-Backed Private Storage", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Files imported into Private Vault are encrypted inside app-private storage using a 256-bit Android Keystore AES-GCM key, hidden via .nomedia, excluded from MediaStore & AI features, and decrypted only in RAM during playback.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.error.copy(alpha = 0.14f)),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(Icons.Rounded.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                    Text("Important Recovery Warning", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Because Vault encryption is local and zero-knowledge, forgetting BOTH your Vault PIN and Recovery Phrase makes encrypted media permanently unrecoverable.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }

            OutlinedTextField(
                value = pin,
                onValueChange = { pin = it },
                label = { Text("Create PIN (min 6 characters)") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("vault_setup_pin_input")
            )

            OutlinedTextField(
                value = confirmPin,
                onValueChange = { confirmPin = it },
                label = { Text("Confirm PIN") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("vault_setup_confirm_pin_input")
            )

            OutlinedTextField(
                value = recoveryPhrase,
                onValueChange = { recoveryPhrase = it },
                label = { Text("Recovery Passphrase (min 6 characters)") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("vault_setup_recovery_input")
            )

            if (errorMessage != null) {
                Text(
                    text = errorMessage!!,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Spacer(modifier = Modifier.height(6.dp))
            Button(
                onClick = {
                    if (pin != confirmPin) {
                        viewModel.setAuthError("PIN entries do not match.")
                    } else {
                        viewModel.setupVault(pin, recoveryPhrase, onSetupComplete)
                    }
                },
                enabled = pin.length >= 6 && recoveryPhrase.length >= 6,
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("vault_setup_submit_button")
            ) {
                Text("Create Encrypted Vault")
            }
        }
    }
}
