package com.playvo.player.ui.screens.vault

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import com.playvo.player.domain.model.VaultMediaType
import com.playvo.player.ui.components.MediaXTopBar
import com.playvo.player.vault.ProtectVaultScreenEffect

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun VaultMediaPlayerScreen(
    vaultItemId: String,
    onBackClick: () -> Unit,
    onLockedRedirect: () -> Unit,
    viewModel: VaultViewModel = hiltViewModel()
) {
    ProtectVaultScreenEffect()

    val status by viewModel.vaultStatus.collectAsStateWithLifecycle()
    val activeItem by viewModel.activeVaultItem.collectAsStateWithLifecycle()
    val vaultPlayer by viewModel.vaultPlayer.collectAsStateWithLifecycle()
    val bitmap by viewModel.decryptedImageBitmap.collectAsStateWithLifecycle()
    val errorMessage by viewModel.errorMessage.collectAsStateWithLifecycle()

    LaunchedEffect(status.isUnlocked) {
        if (!status.isUnlocked) {
            viewModel.releaseVaultMediaPlayer()
            onLockedRedirect()
        }
    }

    LaunchedEffect(vaultItemId) {
        viewModel.openVaultMedia(vaultItemId)
    }

    DisposableEffect(Unit) {
        onDispose {
            viewModel.releaseVaultMediaPlayer()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        MediaXTopBar(
            title = activeItem?.displayName ?: "Vault Player",
            subtitle = "In-Memory AES-GCM Stream Decryption",
            showBackButton = true,
            onBackClick = {
                viewModel.releaseVaultMediaPlayer()
                onBackClick()
            }
        )

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            when {
                errorMessage != null -> {
                    Text(
                        text = errorMessage!!,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(16.dp)
                    )
                }
                activeItem?.mediaType == VaultMediaType.IMAGE && bitmap != null -> {
                    Image(
                        bitmap = bitmap!!.asImageBitmap(),
                        contentDescription = activeItem?.displayName,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                vaultPlayer != null -> {
                    AndroidView(
                        factory = { ctx ->
                            PlayerView(ctx).apply {
                                useController = true
                                player = vaultPlayer
                            }
                        },
                        update = { view ->
                            if (view.player !== vaultPlayer) view.player = vaultPlayer
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }
                else -> {
                    CircularProgressIndicator()
                }
            }
        }
    }
}
