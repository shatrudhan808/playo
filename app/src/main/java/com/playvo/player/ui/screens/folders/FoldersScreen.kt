package com.playvo.player.ui.screens.folders

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Http
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.playvo.player.R
import com.playvo.player.domain.model.LibraryPermissionState
import com.playvo.player.domain.model.UiState
import com.playvo.player.ui.components.EmptyState
import com.playvo.player.ui.components.ErrorState
import com.playvo.player.ui.components.FolderCard
import com.playvo.player.ui.components.LoadingSkeleton
import com.playvo.player.ui.components.MediaXTopBar
import com.playvo.player.ui.components.PermissionState
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FoldersScreen(
    onSearchClick: () -> Unit,
    onFolderClick: (String, String) -> Unit,
    onRequestMediaPermission: () -> Unit,
    onPickSafFiles: () -> Unit,
    contentBottomPadding: Dp,
    onOpenNetworkDevices: () -> Unit = {},
    onOpenNetworkStreams: () -> Unit = {},
    onOpenRecycleBin: () -> Unit = {},
    viewModel: FoldersViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val permissionState by viewModel.permissionState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var isRefreshing by remember { mutableStateOf(false) }

    LifecycleResumeEffect(Unit) {
        viewModel.onResume()
        onPauseOrDispose {}
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("folders_screen")
    ) {
    Column(
        modifier = Modifier.fillMaxSize()
    ) {
        MediaXTopBar(
            title = stringResource(R.string.folders_title),
            subtitle = (uiState as? UiState.Success)?.data?.let { "${it.size} folders" },
            onSearchClick = onSearchClick,
            actions = {
                IconButton(
                    onClick = onOpenRecycleBin,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("folders_recycle_bin_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = stringResource(R.string.recycle_bin_title),
                        tint = MaterialTheme.colorScheme.secondary
                    )
                }
                IconButton(
                    onClick = onPickSafFiles,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("folders_pick_saf_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CreateNewFolder,
                        contentDescription = stringResource(R.string.folders_pick_folder),
                        tint = MaterialTheme.colorScheme.secondary
                    )
                }
            }
        )

        Column(
            modifier = Modifier
                .widthIn(max = 840.dp)
                .fillMaxWidth()
                .weight(1f)
                .align(Alignment.CenterHorizontally)
        ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onOpenNetworkDevices,
                modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("folders_open_nas_banner")
            ) {
                Icon(Icons.Rounded.Dns, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("SMB / NAS")
            }
            OutlinedButton(
                onClick = onOpenNetworkStreams,
                modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("folders_open_streams_banner")
            ) {
                Icon(Icons.Rounded.Http, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Streams")
            }
        }

        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = {
                if (!isRefreshing) {
                    isRefreshing = true
                    viewModel.refreshAndScan()
                    scope.launch {
                        delay(600L)
                        isRefreshing = false
                    }
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
        when (val state = uiState) {
            is UiState.Loading -> LoadingSkeleton(itemCount = 5)
            is UiState.Error -> ErrorState(
                title = stringResource(R.string.error_generic_title),
                message = state.message,
                onRetry = { viewModel.refreshAndScan() }
            )
            is UiState.Success -> {
                val folders = state.data
                if (folders.isEmpty()) {
                    if (permissionState == LibraryPermissionState.DENIED) {
                        PermissionState(
                            title = stringResource(R.string.permission_denied_title),
                            message = stringResource(R.string.permission_denied_message),
                            onGrantClick = onRequestMediaPermission,
                            onPickFilesClick = onPickSafFiles
                        )
                    } else {
                        EmptyState(
                            title = stringResource(R.string.empty_library_title),
                            message = stringResource(R.string.empty_library_message),
                            primaryActionLabel = stringResource(R.string.home_rescan),
                            onPrimaryAction = { viewModel.refreshAndScan() },
                            secondaryActionLabel = stringResource(R.string.onboarding_cta_pick_files),
                            onSecondaryAction = onPickSafFiles
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 8.dp,
                            bottom = contentBottomPadding + 16.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(folders, key = { it.path }) { folder ->
                            FolderCard(
                                folder = folder,
                                onClick = { onFolderClick(folder.path, folder.name) },
                                onHideClick = {
                                    viewModel.hideFolder(folder.path)
                                    scope.launch {
                                        snackbarHostState.currentSnackbarData?.dismiss()
                                        val res = snackbarHostState.showSnackbar(
                                            message = "Hid \"${folder.name}\" from library",
                                            actionLabel = "Undo",
                                            duration = SnackbarDuration.Short
                                        )
                                        if (res == SnackbarResult.ActionPerformed) {
                                            viewModel.restoreFolder(folder.path)
                                        }
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
        }
        }
    }
    SnackbarHost(
        hostState = snackbarHostState,
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .padding(bottom = contentBottomPadding + 8.dp)
    )
    }
}
