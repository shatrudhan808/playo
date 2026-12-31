package com.playvo.player.ui.navigation

import android.Manifest
import android.app.Activity
import android.app.RecoverableSecurityException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import android.content.pm.PackageManager
import java.io.File
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.playvo.player.domain.model.MediaItemModel
import com.playvo.player.domain.model.MediaType
import com.playvo.player.domain.model.SmartPlaylistType
import com.playvo.player.ui.MediaXAppViewModel
import com.playvo.player.ui.components.MediaContextMenu
import com.playvo.player.ui.components.MediaInfoSheet
import com.playvo.player.ui.components.MediaXBottomBar
import com.playvo.player.ui.components.MediaXNavigationRail
import com.playvo.player.ui.components.MiniPlayer
import com.playvo.player.ui.components.PrimaryNavItem
import com.playvo.player.ui.screens.ai.AiAssistantHomeScreen
import com.playvo.player.ui.screens.ai.AiChatScreen
import com.playvo.player.ui.screens.ai.AiSummaryScreen
import com.playvo.player.ui.screens.connectivity.AddNasServerScreen
import com.playvo.player.ui.screens.connectivity.AddNetworkStreamScreen
import com.playvo.player.ui.screens.connectivity.AndroidAutoSettingsScreen
import com.playvo.player.ui.screens.connectivity.CastDevicePickerScreen
import com.playvo.player.ui.screens.connectivity.CastSessionPlayerScreen
import com.playvo.player.ui.screens.connectivity.ConnectedDevicesScreen
import com.playvo.player.ui.screens.connectivity.ConnectionDiagnosticsScreen
import com.playvo.player.ui.screens.connectivity.DlnaDeviceBrowserScreen
import com.playvo.player.ui.screens.connectivity.DlnaRemotePlayerScreen
import com.playvo.player.ui.screens.connectivity.NasServerDetailsScreen
import com.playvo.player.ui.screens.connectivity.NetworkMediaPlayerScreen
import com.playvo.player.ui.screens.connectivity.NetworkStreamHistoryScreen
import com.playvo.player.ui.screens.connectivity.SmbFileBrowserScreen
import com.playvo.player.ui.screens.continuity.AuthorizedDevicesScreen
import com.playvo.player.ui.screens.continuity.ContinuityDashboardScreen
import com.playvo.player.ui.screens.continuity.SyncConflictResolutionScreen
import com.playvo.player.ui.screens.continuity.SyncSettingsScreen
import com.playvo.player.ui.screens.details.DetailsViewModel
import com.playvo.player.ui.screens.details.FavoritesScreen
import com.playvo.player.ui.screens.details.HistoryScreen
import com.playvo.player.ui.screens.details.MediaCollectionDetailScreen
import com.playvo.player.ui.screens.details.PlaylistsScreen
import com.playvo.player.ui.screens.discovery.DuplicateFinderScreen
import com.playvo.player.ui.screens.discovery.SmartCollectionsScreen
import com.playvo.player.ui.screens.discovery.SmartSearchScreen
import com.playvo.player.ui.screens.discovery.StorageAnalyzerScreen
import com.playvo.player.ui.screens.dsp.EqualizerScreen
import com.playvo.player.ui.screens.folders.FoldersScreen
import com.playvo.player.ui.screens.home.HomeScreen
import com.playvo.player.ui.screens.learning.FlashcardsScreen
import com.playvo.player.ui.screens.learning.LearningDashboardScreen
import com.playvo.player.ui.screens.learning.NotesManagerScreen
import com.playvo.player.ui.screens.learning.QuizScreen
import com.playvo.player.ui.screens.learning.TranscriptViewerScreen
import com.playvo.player.ui.screens.learning.WatchAndLearnPlayerScreen
import com.playvo.player.ui.screens.lyrics.LyricsScreen
import com.playvo.player.ui.screens.music.MusicScreen
import com.playvo.player.ui.screens.onboarding.OnboardingScreen
import com.playvo.player.ui.screens.personalization.PersonalizationSettingsScreen
import com.playvo.player.ui.screens.personalization.PlaybackPreferencesScreen
import com.playvo.player.ui.screens.personalization.RecommendationsScreen
import com.playvo.player.ui.screens.personalization.ThemeCustomizationScreen
import com.playvo.player.ui.screens.player.AudioPlayerScreen
import com.playvo.player.ui.screens.player.VideoPlayerScreen
import com.playvo.player.ui.screens.profiles.PlaybackProfilesScreen
import com.playvo.player.ui.screens.recyclebin.RecycleBinScreen
import com.playvo.player.ui.screens.search.SearchScreen
import com.playvo.player.ui.screens.settings.SettingsScreen
import com.playvo.player.ui.screens.splash.MediaXSplashScreen
import com.playvo.player.ui.screens.vault.VaultAuthScreen
import com.playvo.player.ui.screens.vault.VaultHomeScreen
import com.playvo.player.ui.screens.vault.VaultMediaPlayerScreen
import com.playvo.player.ui.screens.vault.VaultSetupScreen
import com.playvo.player.ui.screens.videos.VideosScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun MediaXAppShell(
    widthSizeClass: WindowWidthSizeClass,
    appViewModel: MediaXAppViewModel = hiltViewModel()
) {
    val onboardingCompleted by appViewModel.onboardingCompleted.collectAsStateWithLifecycle()
    val playbackState by appViewModel.playbackState.collectAsStateWithLifecycle()
    val vaultStatus by appViewModel.vaultStatus.collectAsStateWithLifecycle()
    val playlists by appViewModel.playlists.collectAsStateWithLifecycle()
    val contextMenuTarget by appViewModel.contextMenuTarget.collectAsStateWithLifecycle()
    val infoSheetTarget by appViewModel.infoSheetTarget.collectAsStateWithLifecycle()
    val playlistPickerTargets by appViewModel.playlistPickerTargets.collectAsStateWithLifecycle()
    val statusBanner by appViewModel.statusBannerMessage.collectAsStateWithLifecycle()
    val pendingExternalNav by appViewModel.pendingExternalNavigation.collectAsStateWithLifecycle()
    val recycleBinItems by appViewModel.recycleBinItems.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    var pendingSystemDeleteItems by remember { mutableStateOf<List<MediaItemModel>>(emptyList()) }
    var pendingCompanionLocalDeleteItems by remember { mutableStateOf<List<MediaItemModel>>(emptyList()) }
    var confirmLegacyDeleteItems by remember { mutableStateOf<List<MediaItemModel>>(emptyList()) }

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDest = backStackEntry?.destination
    val isVideoPlaybackScreenVisible =
        currentDest?.hasRoute<MediaXRoute.VideoPlayer>() == true ||
        currentDest?.hasRoute<MediaXRoute.WatchAndLearnPlayer>() == true

    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        appViewModel.onAppBackgrounded(isVideoScreenVisible = isVideoPlaybackScreenVisible)
    }

    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        appViewModel.onAppForegrounded()
    }

    LaunchedEffect(statusBanner) {
        statusBanner?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            appViewModel.consumeStatusMessage()
        }
    }

    if (onboardingCompleted == null) {
        MediaXSplashScreen()
        return
    }

    var notificationPromptAttempted by rememberSaveable { mutableStateOf(false) }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { /* optional — playback works regardless */ }

    LaunchedEffect(onboardingCompleted, playbackState.isPlaying) {
        if (onboardingCompleted == true &&
            playbackState.isPlaying &&
            !notificationPromptAttempted &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
        ) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            notificationPromptAttempted = true
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    val onDismissMiniPlayer: () -> Unit = {
        val stoppedTitle = appViewModel.dismissMiniPlayerWithUndo()
        if (stoppedTitle != null) {
            coroutineScope.launch {
                val result = snackbarHostState.showSnackbar(
                    message = "Stopped \"$stoppedTitle\"",
                    actionLabel = "Undo",
                    duration = SnackbarDuration.Short
                )
                if (result == SnackbarResult.ActionPerformed) {
                    appViewModel.undoDismissMiniPlayer()
                }
            }
        }
    }

    LaunchedEffect(pendingExternalNav) {
        val targetType = pendingExternalNav ?: return@LaunchedEffect
        val targetRoute = if (targetType == MediaType.VIDEO) MediaXRoute.VideoPlayer else MediaXRoute.AudioPlayer
        navController.navigate(targetRoute) {
            launchSingleTop = true
        }
        appViewModel.consumePendingExternalNavigation()
    }

    val safMultipleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris -> appViewModel.importSafUris(uris, autoPlayFirst = true) }

    val videoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri -> if (uri != null) appViewModel.importSafUris(listOf(uri), autoPlayFirst = true) }

    val mediaPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        appViewModel.rescanLibrary()
    }

    val deleteSenderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        val targets = pendingSystemDeleteItems
        val companionLocalTargets = pendingCompanionLocalDeleteItems
        pendingSystemDeleteItems = emptyList()
        pendingCompanionLocalDeleteItems = emptyList()
        if (result.resultCode == Activity.RESULT_OK) {
            if (targets.isNotEmpty()) {
                appViewModel.onMediaBatchDeletedFromDevice(targets, removedFromDevice = true)
            }
            if (companionLocalTargets.isNotEmpty()) {
                coroutineScope.launch {
                    val (deleted, removedOnly) = withContext(Dispatchers.IO) {
                        val deletedList = mutableListOf<MediaItemModel>()
                        val removedList = mutableListOf<MediaItemModel>()
                        for (other in companionLocalTargets) {
                            if (deleteSingleLocalMedia(context, other)) {
                                deletedList += other
                            } else {
                                removedList += other
                            }
                        }
                        deletedList to removedList
                    }
                    if (deleted.isNotEmpty()) {
                        appViewModel.onMediaBatchDeletedFromDevice(deleted, removedFromDevice = true)
                    }
                    if (removedOnly.isNotEmpty()) {
                        appViewModel.onMediaBatchDeletedFromDevice(removedOnly, removedFromDevice = false)
                    }
                }
            }
        }
    }

    val shareMediaItem: (MediaItemModel) -> Unit = { item ->
        shareMediaViaIntent(context, item, onError = appViewModel::showStatusMessage)
    }

    val requestDeleteMediaItem: (MediaItemModel) -> Unit = { item ->
        val uri = Uri.parse(item.uriString)
        val isMediaStoreUri = item.uriString.startsWith("content://media/")
        if (isMediaStoreUri && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                val pendingIntent = MediaStore.createDeleteRequest(context.contentResolver, listOf(uri))
                pendingSystemDeleteItems = listOf(item)
                deleteSenderLauncher.launch(IntentSenderRequest.Builder(pendingIntent.intentSender).build())
            }.onFailure {
                confirmLegacyDeleteItems = listOf(item)
            }
        } else {
            confirmLegacyDeleteItems = listOf(item)
        }
    }

    val requestDeleteMediaBatch: (List<MediaItemModel>) -> Unit = { items ->
        if (items.isNotEmpty()) {
            val remoteItems = items.filter { it.uriString.startsWith("http") || it.uriString.startsWith("smb") }
            if (remoteItems.isNotEmpty()) {
                appViewModel.onMediaBatchDeletedFromDevice(remoteItems, removedFromDevice = false)
            }
            val localItems = items.filterNot { it.uriString.startsWith("http") || it.uriString.startsWith("smb") }
            val mediaStoreItems = localItems.filter { it.uriString.startsWith("content://media/") }
            val otherLocalItems = localItems.filterNot { it.uriString.startsWith("content://media/") }

            if (mediaStoreItems.isNotEmpty()) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    runCatching {
                        val pendingIntent = MediaStore.createDeleteRequest(
                            context.contentResolver,
                            mediaStoreItems.map { Uri.parse(it.uriString) }
                        )
                        pendingSystemDeleteItems = mediaStoreItems
                        pendingCompanionLocalDeleteItems = otherLocalItems
                        deleteSenderLauncher.launch(IntentSenderRequest.Builder(pendingIntent.intentSender).build())
                    }.onFailure {
                        confirmLegacyDeleteItems = mediaStoreItems + otherLocalItems
                    }
                } else {
                    confirmLegacyDeleteItems = mediaStoreItems + otherLocalItems
                }
            } else if (otherLocalItems.isNotEmpty()) {
                confirmLegacyDeleteItems = otherLocalItems
            }
        }
    }

    val launchMediaPermission = {
        val perms = buildList {
            addAll(appViewModel.requiredMediaPermissions())
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.POST_NOTIFICATIONS)
        }.toTypedArray()
        mediaPermissionLauncher.launch(perms)
    }

    val launchSafPicker = { safMultipleLauncher.launch(arrayOf("audio/*", "video/*")) }
    val launchVideoPicker = { videoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)) }

    val playAndNavigate: (MediaItemModel, List<MediaItemModel>) -> Unit = { item, queue ->
        appViewModel.playMedia(item, queue)
        if (item.type == MediaType.VIDEO) {
            navController.navigate(MediaXRoute.VideoPlayer) {
                launchSingleTop = true
            }
        }
    }

    val selectedPrimary = when {
        currentDest?.hasRoute<MediaXRoute.Home>() == true -> PrimaryNavItem.HOME
        currentDest?.hasRoute<MediaXRoute.Videos>() == true -> PrimaryNavItem.VIDEOS
        currentDest?.hasRoute<MediaXRoute.Music>() == true -> PrimaryNavItem.MUSIC
        currentDest?.hasRoute<MediaXRoute.Folders>() == true -> PrimaryNavItem.FOLDERS
        currentDest?.hasRoute<MediaXRoute.Settings>() == true -> PrimaryNavItem.SETTINGS
        else -> PrimaryNavItem.HOME
    }

    val isFullScreenRoute = currentDest?.hasRoute<MediaXRoute.Onboarding>() == true ||
        currentDest?.hasRoute<MediaXRoute.AudioPlayer>() == true ||
        currentDest?.hasRoute<MediaXRoute.VideoPlayer>() == true ||
        currentDest?.hasRoute<MediaXRoute.Equalizer>() == true ||
        currentDest?.hasRoute<MediaXRoute.Lyrics>() == true ||
        currentDest?.hasRoute<MediaXRoute.PlaybackProfiles>() == true ||
        currentDest?.hasRoute<MediaXRoute.AiAssistantHome>() == true ||
        currentDest?.hasRoute<MediaXRoute.AiChat>() == true ||
        currentDest?.hasRoute<MediaXRoute.AiSummary>() == true ||
        currentDest?.hasRoute<MediaXRoute.TranscriptViewer>() == true ||
        currentDest?.hasRoute<MediaXRoute.WatchAndLearnPlayer>() == true ||
        currentDest?.hasRoute<MediaXRoute.LearningDashboard>() == true ||
        currentDest?.hasRoute<MediaXRoute.NotesManager>() == true ||
        currentDest?.hasRoute<MediaXRoute.Flashcards>() == true ||
        currentDest?.hasRoute<MediaXRoute.Quiz>() == true ||
        currentDest?.hasRoute<MediaXRoute.VaultSetup>() == true ||
        currentDest?.hasRoute<MediaXRoute.VaultAuth>() == true ||
        currentDest?.hasRoute<MediaXRoute.VaultHome>() == true ||
        currentDest?.hasRoute<MediaXRoute.VaultMediaPlayer>() == true ||
        currentDest?.hasRoute<MediaXRoute.SmartCollections>() == true ||
        currentDest?.hasRoute<MediaXRoute.DuplicateFinder>() == true ||
        currentDest?.hasRoute<MediaXRoute.StorageAnalyzer>() == true ||
        currentDest?.hasRoute<MediaXRoute.SmartSearch>() == true ||
        currentDest?.hasRoute<MediaXRoute.PersonalizationSettings>() == true ||
        currentDest?.hasRoute<MediaXRoute.ThemeCustomization>() == true ||
        currentDest?.hasRoute<MediaXRoute.PlaybackPreferences>() == true ||
        currentDest?.hasRoute<MediaXRoute.Recommendations>() == true ||
        currentDest?.hasRoute<MediaXRoute.ConnectedDevices>() == true ||
        currentDest?.hasRoute<MediaXRoute.CastDevicePicker>() == true ||
        currentDest?.hasRoute<MediaXRoute.CastSessionPlayer>() == true ||
        currentDest?.hasRoute<MediaXRoute.DlnaDeviceBrowser>() == true ||
        currentDest?.hasRoute<MediaXRoute.DlnaRemotePlayer>() == true ||
        currentDest?.hasRoute<MediaXRoute.AddNasServer>() == true ||
        currentDest?.hasRoute<MediaXRoute.NasServerDetails>() == true ||
        currentDest?.hasRoute<MediaXRoute.SmbFileBrowser>() == true ||
        currentDest?.hasRoute<MediaXRoute.NetworkMediaPlayer>() == true ||
        currentDest?.hasRoute<MediaXRoute.AddNetworkStream>() == true ||
        currentDest?.hasRoute<MediaXRoute.NetworkStreamHistory>() == true ||
        currentDest?.hasRoute<MediaXRoute.AndroidAutoSettings>() == true ||
        currentDest?.hasRoute<MediaXRoute.ContinuityDashboard>() == true ||
        currentDest?.hasRoute<MediaXRoute.AuthorizedDevices>() == true ||
        currentDest?.hasRoute<MediaXRoute.SyncSettings>() == true ||
        currentDest?.hasRoute<MediaXRoute.SyncConflictResolution>() == true ||
        currentDest?.hasRoute<MediaXRoute.ConnectionDiagnostics>() == true ||
        currentDest?.hasRoute<MediaXRoute.RecycleBin>() == true

    val showChrome = !isFullScreenRoute
    val useRail = showChrome && widthSizeClass >= WindowWidthSizeClass.Medium

    val onPrimaryNavSelect: (PrimaryNavItem) -> Unit = { item ->
        val route: MediaXRoute = when (item) {
            PrimaryNavItem.HOME -> MediaXRoute.Home
            PrimaryNavItem.VIDEOS -> MediaXRoute.Videos
            PrimaryNavItem.MUSIC -> MediaXRoute.Music
            PrimaryNavItem.FOLDERS -> MediaXRoute.Folders
            PrimaryNavItem.SETTINGS -> MediaXRoute.Settings
        }
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    val openActivePlayer = {
        val active = playbackState.currentItem
        if (active?.type == MediaType.VIDEO) navController.navigate(MediaXRoute.VideoPlayer)
        else if (active != null) navController.navigate(MediaXRoute.AudioPlayer)
    }

    val bottomClearance = when {
        !showChrome -> 0.dp
        useRail && playbackState.hasActiveMedia -> 92.dp
        useRail -> 16.dp
        else -> 8.dp
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        bottomBar = {
            if (showChrome && !useRail) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    MiniPlayer(
                        playbackState = playbackState,
                        onOpenPlayer = openActivePlayer,
                        onTogglePlayPause = appViewModel::togglePlayPause,
                        onSkipNext = appViewModel::skipNext,
                        onSkipPrevious = appViewModel::skipPrevious,
                        onDismiss = onDismissMiniPlayer
                    )
                    MediaXBottomBar(selectedItem = selectedPrimary, onItemSelected = onPrimaryNavSelect)
                }
            }
        }
    ) { innerPadding ->
        Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            if (useRail) {
                MediaXNavigationRail(selectedItem = selectedPrimary, onItemSelected = onPrimaryNavSelect, modifier = Modifier.fillMaxHeight())
            }

            Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                NavHost(
                    navController = navController,
                    startDestination = if (onboardingCompleted == true) MediaXRoute.Home else MediaXRoute.Onboarding,
                    modifier = Modifier.fillMaxSize()
                ) {
                    composable<MediaXRoute.Onboarding> {
                        OnboardingScreen(
                            onFinished = { navController.navigate(MediaXRoute.Home) { popUpTo(MediaXRoute.Onboarding) { inclusive = true } } },
                            onPickSafFiles = launchSafPicker
                        )
                    }
                    composable<MediaXRoute.Home> {
                        HomeScreen(
                            currentPlayingId = playbackState.currentItem?.id,
                            onSearchClick = { navController.navigate(MediaXRoute.Search) },
                            onOpenFavorites = { navController.navigate(MediaXRoute.Favorites) },
                            onOpenPlaylists = { navController.navigate(MediaXRoute.Playlists) },
                            onOpenPlaylist = { id, name -> navController.navigate(MediaXRoute.PlaylistDetails(id, name)) },
                            onOpenHistory = { navController.navigate(MediaXRoute.History) },
                            onOpenRecycleBin = { navController.navigate(MediaXRoute.RecycleBin) },
                            onOpenVideos = { onPrimaryNavSelect(PrimaryNavItem.VIDEOS) },
                            onOpenMusic = { onPrimaryNavSelect(PrimaryNavItem.MUSIC) },
                            onOpenVault = {
                                val target = when {
                                    !vaultStatus.isInitialized -> MediaXRoute.VaultSetup
                                    !vaultStatus.isUnlocked -> MediaXRoute.VaultAuth
                                    else -> MediaXRoute.VaultHome
                                }
                                navController.navigate(target)
                            },
                            onOpenAiAssistant = { navController.navigate(MediaXRoute.AiAssistantHome) },
                            onOpenSmartDiscovery = { navController.navigate(MediaXRoute.SmartCollections()) },
                            onOpenConnectedDevices = { navController.navigate(MediaXRoute.ConnectedDevices) },
                            onPlayMedia = playAndNavigate,
                            onMediaMoreClick = appViewModel::openContextMenu,
                            onToggleFavorite = appViewModel::toggleFavorite,
                            onRequestMediaPermission = launchMediaPermission,
                            onPickSafFiles = launchSafPicker,
                            onShowMessage = { msg -> coroutineScope.launch { snackbarHostState.showSnackbar(msg) } },
                            contentBottomPadding = bottomClearance
                        )
                    }
                    composable<MediaXRoute.Videos> {
                        VideosScreen(
                            onSearchClick = { navController.navigate(MediaXRoute.Search) },
                            onPlayVideo = playAndNavigate,
                            onMediaMoreClick = appViewModel::openContextMenu,
                            onRequestMediaPermission = launchMediaPermission,
                            onPickVideoViaPicker = launchVideoPicker,
                            contentBottomPadding = bottomClearance
                        )
                    }
                    composable<MediaXRoute.Music> {
                        MusicScreen(
                            currentPlayingId = playbackState.currentItem?.id,
                            onSearchClick = { navController.navigate(MediaXRoute.Search) },
                            onPlaySong = playAndNavigate,
                            onShuffleSongs = { songs ->
                                if (songs.isNotEmpty()) {
                                    val shuffled = songs.shuffled()
                                    playAndNavigate(shuffled.first(), shuffled)
                                }
                            },
                            onAlbumClick = { id, title -> navController.navigate(MediaXRoute.AlbumDetails(id, title)) },
                            onArtistClick = { artist -> navController.navigate(MediaXRoute.ArtistDetails(artist)) },
                            onGenreClick = { genre -> navController.navigate(MediaXRoute.GenreDetails(genre)) },
                            onPlaylistClick = { id, name -> navController.navigate(MediaXRoute.PlaylistDetails(id, name)) },
                            onSmartPlaylistClick = { smart -> navController.navigate(MediaXRoute.SmartPlaylistDetails(smart.name, smart.title)) },
                            onPlayBatch = { batch -> if (batch.isNotEmpty()) playAndNavigate(batch.first(), batch) },
                            onQueueBatch = appViewModel::addBatchToQueue,
                            onAddBatchToPlaylist = appViewModel::openPlaylistPickerForBatch,
                            onMediaMoreClick = appViewModel::openContextMenu,
                            onToggleFavorite = appViewModel::toggleFavorite,
                            onRequestMediaPermission = launchMediaPermission,
                            onPickSafFiles = launchSafPicker,
                            contentBottomPadding = bottomClearance
                        )
                    }
                    composable<MediaXRoute.Folders> {
                        FoldersScreen(
                            onSearchClick = { navController.navigate(MediaXRoute.Search) },
                            onFolderClick = { path, name -> navController.navigate(MediaXRoute.FolderDetails(path, name)) },
                            onRequestMediaPermission = launchMediaPermission,
                            onPickSafFiles = launchSafPicker,
                            contentBottomPadding = bottomClearance,
                            onOpenNetworkDevices = { navController.navigate(MediaXRoute.ConnectedDevices) },
                            onOpenNetworkStreams = { navController.navigate(MediaXRoute.NetworkStreamHistory) },
                            onOpenRecycleBin = { navController.navigate(MediaXRoute.RecycleBin) }
                        )
                    }
                    composable<MediaXRoute.Settings> {
                        SettingsScreen(
                            onRequestMediaPermission = launchMediaPermission,
                            onShowMessage = { msg -> coroutineScope.launch { snackbarHostState.showSnackbar(msg) } },
                            onOpenEqualizer = { navController.navigate(MediaXRoute.Equalizer) },
                            onOpenProfiles = { navController.navigate(MediaXRoute.PlaybackProfiles) },
                            onOpenThemeCustomization = { navController.navigate(MediaXRoute.ThemeCustomization) },
                            onOpenConnectedDevices = { navController.navigate(MediaXRoute.ConnectedDevices) },
                            onOpenAddNas = { navController.navigate(MediaXRoute.AddNasServer()) },
                            onOpenStreamHistory = { navController.navigate(MediaXRoute.NetworkStreamHistory) },
                            onOpenAndroidAuto = { navController.navigate(MediaXRoute.AndroidAutoSettings) },
                            onOpenContinuity = { navController.navigate(MediaXRoute.ContinuityDashboard) },
                            onOpenSyncSettings = { navController.navigate(MediaXRoute.SyncSettings) },
                            onOpenDiagnostics = { navController.navigate(MediaXRoute.ConnectionDiagnostics) },
                            onOpenRecycleBin = { navController.navigate(MediaXRoute.RecycleBin) },
                            recycleBinCount = recycleBinItems.size,
                            contentBottomPadding = bottomClearance
                        )
                    }
                    composable<MediaXRoute.Search> {
                        SearchScreen(
                            currentPlayingId = playbackState.currentItem?.id,
                            onBackClick = { navController.popBackStack() },
                            onPlayMedia = playAndNavigate,
                            onMediaMoreClick = appViewModel::openContextMenu,
                            onToggleFavorite = appViewModel::toggleFavorite,
                            contentBottomPadding = bottomClearance
                        )
                    }
                    composable<MediaXRoute.Playlists> {
                        PlaylistsScreen(
                            onBackClick = { navController.popBackStack() },
                            onPlaylistClick = { id, name -> navController.navigate(MediaXRoute.PlaylistDetails(id, name)) },
                            contentBottomPadding = bottomClearance
                        )
                    }
                    composable<MediaXRoute.Favorites> {
                        FavoritesScreen(
                            currentPlayingId = playbackState.currentItem?.id,
                            onBackClick = { navController.popBackStack() },
                            onPlayMedia = playAndNavigate,
                            onMediaMoreClick = appViewModel::openContextMenu,
                            onToggleFavorite = appViewModel::toggleFavorite,
                            contentBottomPadding = bottomClearance
                        )
                    }
                    composable<MediaXRoute.History> {
                        HistoryScreen(
                            currentPlayingId = playbackState.currentItem?.id,
                            onBackClick = { navController.popBackStack() },
                            onPlayMedia = playAndNavigate,
                            onMediaMoreClick = appViewModel::openContextMenu,
                            onToggleFavorite = appViewModel::toggleFavorite,
                            contentBottomPadding = bottomClearance
                        )
                    }
                    composable<MediaXRoute.Equalizer> {
                        EqualizerScreen(onBackClick = { navController.popBackStack() })
                    }
                    composable<MediaXRoute.Lyrics> {
                        LyricsScreen(onBackClick = { navController.popBackStack() })
                    }
                    composable<MediaXRoute.PlaybackProfiles> {
                        PlaybackProfilesScreen(onBackClick = { navController.popBackStack() })
                    }
                    composable<MediaXRoute.RecycleBin> {
                        RecycleBinScreen(
                            items = recycleBinItems,
                            onBackClick = { navController.popBackStack() },
                            onRestoreItem = appViewModel::restoreFromRecycleBin,
                            onDeletePermanently = { target ->
                                if (target.uriString.startsWith("http") || target.uriString.startsWith("smb")) {
                                    appViewModel.onMediaDeletedFromDevice(target, removedFromDevice = false)
                                } else {
                                    requestDeleteMediaItem(target)
                                }
                            },
                            onEmptyRecycleBin = requestDeleteMediaBatch,
                            contentBottomPadding = bottomClearance
                        )
                    }
                    composable<MediaXRoute.AlbumDetails> { entry ->
                        val route = entry.toRoute<MediaXRoute.AlbumDetails>()
                        val detailsVm: DetailsViewModel = hiltViewModel()
                        MediaCollectionDetailScreen(
                            title = route.albumTitle,
                            subtitle = "Album",
                            itemsFlow = detailsVm.albumTracks(route.albumId),
                            currentPlayingId = playbackState.currentItem?.id,
                            onBackClick = { navController.popBackStack() },
                            onPlayMedia = playAndNavigate,
                            onMediaMoreClick = appViewModel::openContextMenu,
                            onToggleFavorite = appViewModel::toggleFavorite,
                            contentBottomPadding = bottomClearance
                        )
                    }
                    composable<MediaXRoute.ArtistDetails> { entry ->
                        val route = entry.toRoute<MediaXRoute.ArtistDetails>()
                        val detailsVm: DetailsViewModel = hiltViewModel()
                        MediaCollectionDetailScreen(
                            title = route.artistName,
                            subtitle = "Artist",
                            itemsFlow = detailsVm.artistTracks(route.artistName),
                            currentPlayingId = playbackState.currentItem?.id,
                            onBackClick = { navController.popBackStack() },
                            onPlayMedia = playAndNavigate,
                            onMediaMoreClick = appViewModel::openContextMenu,
                            onToggleFavorite = appViewModel::toggleFavorite,
                            contentBottomPadding = bottomClearance
                        )
                    }
                    composable<MediaXRoute.GenreDetails> { entry ->
                        val route = entry.toRoute<MediaXRoute.GenreDetails>()
                        val detailsVm: DetailsViewModel = hiltViewModel()
                        MediaCollectionDetailScreen(
                            title = route.genreName,
                            subtitle = "Genre",
                            itemsFlow = detailsVm.genreTracks(route.genreName),
                            currentPlayingId = playbackState.currentItem?.id,
                            onBackClick = { navController.popBackStack() },
                            onPlayMedia = playAndNavigate,
                            onMediaMoreClick = appViewModel::openContextMenu,
                            onToggleFavorite = appViewModel::toggleFavorite,
                            contentBottomPadding = bottomClearance
                        )
                    }
                    composable<MediaXRoute.FolderDetails> { entry ->
                        val route = entry.toRoute<MediaXRoute.FolderDetails>()
                        val detailsVm: DetailsViewModel = hiltViewModel()
                        MediaCollectionDetailScreen(
                            title = route.folderName,
                            subtitle = route.folderPath,
                            itemsFlow = detailsVm.folderMedia(route.folderPath),
                            currentPlayingId = playbackState.currentItem?.id,
                            onBackClick = { navController.popBackStack() },
                            onPlayMedia = playAndNavigate,
                            onMediaMoreClick = appViewModel::openContextMenu,
                            onToggleFavorite = appViewModel::toggleFavorite,
                            contentBottomPadding = bottomClearance
                        )
                    }
                    composable<MediaXRoute.PlaylistDetails> { entry ->
                        val route = entry.toRoute<MediaXRoute.PlaylistDetails>()
                        val detailsVm: DetailsViewModel = hiltViewModel()
                        MediaCollectionDetailScreen(
                            title = route.playlistName,
                            subtitle = "Playlist",
                            itemsFlow = detailsVm.playlistMedia(route.playlistId),
                            currentPlayingId = playbackState.currentItem?.id,
                            onBackClick = { navController.popBackStack() },
                            onPlayMedia = playAndNavigate,
                            onMediaMoreClick = appViewModel::openContextMenu,
                            onToggleFavorite = appViewModel::toggleFavorite,
                            contentBottomPadding = bottomClearance,
                            playlistIdForRemoval = route.playlistId,
                            detailsViewModel = detailsVm
                        )
                    }
                    composable<MediaXRoute.SmartPlaylistDetails> { entry ->
                        val route = entry.toRoute<MediaXRoute.SmartPlaylistDetails>()
                        val detailsVm: DetailsViewModel = hiltViewModel()
                        val smartType = runCatching { SmartPlaylistType.valueOf(route.smartTypeName) }
                            .getOrDefault(SmartPlaylistType.RECENTLY_ADDED)
                        MediaCollectionDetailScreen(
                            title = route.title,
                            subtitle = "Smart Mix",
                            itemsFlow = detailsVm.smartPlaylistTracks(smartType),
                            currentPlayingId = playbackState.currentItem?.id,
                            onBackClick = { navController.popBackStack() },
                            onPlayMedia = playAndNavigate,
                            onMediaMoreClick = appViewModel::openContextMenu,
                            onToggleFavorite = appViewModel::toggleFavorite,
                            contentBottomPadding = bottomClearance
                        )
                    }
                    composable<MediaXRoute.AudioPlayer> {
                        AudioPlayerScreen(
                            onBackClick = { navController.popBackStack() },
                            onAddToPlaylist = appViewModel::openPlaylistPicker,
                            onShowMediaInfo = appViewModel::openMediaInfo,
                            onOpenEqualizerScreen = { navController.navigate(MediaXRoute.Equalizer) },
                            onOpenLyricsScreen = { navController.navigate(MediaXRoute.Lyrics) },
                            onOpenCastPicker = { mediaId -> navController.navigate(MediaXRoute.CastDevicePicker(mediaId)) }
                        )
                    }
                    composable<MediaXRoute.VideoPlayer> {
                        VideoPlayerScreen(
                            onBackClick = { navController.popBackStack() },
                            onOpenCastPicker = { mediaId ->
                                navController.navigate(MediaXRoute.CastDevicePicker(mediaId))
                            },
                            onSwitchToAudioOnly = {
                                navController.navigate(MediaXRoute.AudioPlayer) {
                                    popUpTo(MediaXRoute.VideoPlayer) { inclusive = true }
                                    launchSingleTop = true
                                }
                            }
                        )
                    }

                    // Phase 4: AI Media Assistant
                    composable<MediaXRoute.AiAssistantHome> {
                        AiAssistantHomeScreen(
                            onBackClick = { navController.popBackStack() },
                            onOpenChat = { convId, mediaId ->
                                navController.navigate(MediaXRoute.AiChat(convId, mediaId))
                            },
                            onOpenSummary = { mediaId ->
                                navController.navigate(MediaXRoute.AiSummary(mediaId))
                            }
                        )
                    }
                    composable<MediaXRoute.AiChat> { entry ->
                        val route = entry.toRoute<MediaXRoute.AiChat>()
                        AiChatScreen(
                            conversationId = route.conversationId,
                            initialMediaId = route.mediaId,
                            onBackClick = { navController.popBackStack() },
                            onOpenSummary = { mediaId ->
                                navController.navigate(MediaXRoute.AiSummary(mediaId))
                            }
                        )
                    }
                    composable<MediaXRoute.AiSummary> { entry ->
                        val route = entry.toRoute<MediaXRoute.AiSummary>()
                        AiSummaryScreen(
                            mediaId = route.mediaId,
                            onBackClick = { navController.popBackStack() },
                            onOpenWatchAndLearn = { mediaId, seekMs ->
                                navController.navigate(MediaXRoute.WatchAndLearnPlayer(mediaId, seekMs))
                            },
                            onOpenFlashcards = { mediaId ->
                                navController.navigate(MediaXRoute.Flashcards(mediaId))
                            },
                            onOpenQuiz = { mediaId ->
                                navController.navigate(MediaXRoute.Quiz(mediaId))
                            }
                        )
                    }

                    // Phase 4: Watch & Learn Mode
                    composable<MediaXRoute.TranscriptViewer> { entry ->
                        val route = entry.toRoute<MediaXRoute.TranscriptViewer>()
                        TranscriptViewerScreen(
                            mediaId = route.mediaId,
                            onBackClick = { navController.popBackStack() },
                            onJumpToPlayer = { mediaId, seekMs ->
                                navController.navigate(MediaXRoute.WatchAndLearnPlayer(mediaId, seekMs))
                            }
                        )
                    }
                    composable<MediaXRoute.WatchAndLearnPlayer> { entry ->
                        val route = entry.toRoute<MediaXRoute.WatchAndLearnPlayer>()
                        WatchAndLearnPlayerScreen(
                            mediaId = route.mediaId,
                            initialSeekMs = route.initialSeekMs,
                            onBackClick = { navController.popBackStack() },
                            onOpenTranscriptViewer = { mediaId ->
                                navController.navigate(MediaXRoute.TranscriptViewer(mediaId))
                            },
                            onOpenSummary = { mediaId ->
                                navController.navigate(MediaXRoute.AiSummary(mediaId))
                            },
                            onOpenFlashcards = { mediaId ->
                                navController.navigate(MediaXRoute.Flashcards(mediaId))
                            },
                            onOpenQuiz = { mediaId ->
                                navController.navigate(MediaXRoute.Quiz(mediaId))
                            }
                        )
                    }
                    composable<MediaXRoute.LearningDashboard> {
                        LearningDashboardScreen(
                            onBackClick = { navController.popBackStack() },
                            onOpenWatchAndLearn = { mediaId, seekMs ->
                                navController.navigate(MediaXRoute.WatchAndLearnPlayer(mediaId, seekMs))
                            },
                            onOpenNotesManager = { navController.navigate(MediaXRoute.NotesManager()) }
                        )
                    }
                    composable<MediaXRoute.NotesManager> { entry ->
                        val route = entry.toRoute<MediaXRoute.NotesManager>()
                        NotesManagerScreen(
                            mediaIdFilter = route.mediaId,
                            onBackClick = { navController.popBackStack() },
                            onJumpToNoteMedia = { mediaId, seekMs ->
                                navController.navigate(MediaXRoute.WatchAndLearnPlayer(mediaId, seekMs))
                            }
                        )
                    }
                    composable<MediaXRoute.Flashcards> { entry ->
                        val route = entry.toRoute<MediaXRoute.Flashcards>()
                        FlashcardsScreen(
                            mediaId = route.mediaId,
                            onBackClick = { navController.popBackStack() }
                        )
                    }
                    composable<MediaXRoute.Quiz> { entry ->
                        val route = entry.toRoute<MediaXRoute.Quiz>()
                        QuizScreen(
                            mediaId = route.mediaId,
                            onBackClick = { navController.popBackStack() },
                            onJumpToTimestamp = { mediaId, seekMs ->
                                navController.navigate(MediaXRoute.WatchAndLearnPlayer(mediaId, seekMs))
                            }
                        )
                    }

                    // Phase 4: Encrypted Private Vault
                    composable<MediaXRoute.VaultSetup> {
                        VaultSetupScreen(
                            onBackClick = { navController.popBackStack() },
                            onSetupComplete = {
                                navController.navigate(MediaXRoute.VaultHome) {
                                    popUpTo(MediaXRoute.VaultSetup) { inclusive = true }
                                }
                            }
                        )
                    }
                    composable<MediaXRoute.VaultAuth> {
                        VaultAuthScreen(
                            onBackClick = { navController.popBackStack() },
                            onUnlocked = {
                                navController.navigate(MediaXRoute.VaultHome) {
                                    popUpTo(MediaXRoute.VaultAuth) { inclusive = true }
                                }
                            }
                        )
                    }
                    composable<MediaXRoute.VaultHome> {
                        VaultHomeScreen(
                            onBackClick = { navController.popBackStack() },
                            onLockedRedirect = {
                                navController.navigate(MediaXRoute.VaultAuth) {
                                    popUpTo(MediaXRoute.VaultHome) { inclusive = true }
                                }
                            },
                            onOpenVaultMedia = { vaultItemId ->
                                navController.navigate(MediaXRoute.VaultMediaPlayer(vaultItemId))
                            }
                        )
                    }
                    composable<MediaXRoute.VaultMediaPlayer> { entry ->
                        val route = entry.toRoute<MediaXRoute.VaultMediaPlayer>()
                        VaultMediaPlayerScreen(
                            vaultItemId = route.vaultItemId,
                            onBackClick = { navController.popBackStack() },
                            onLockedRedirect = {
                                navController.navigate(MediaXRoute.VaultAuth) {
                                    popUpTo(MediaXRoute.VaultHome) { inclusive = true }
                                }
                            }
                        )
                    }

                    // Phase 4: Smart Discovery & Storage
                    composable<MediaXRoute.SmartCollections> { entry ->
                        val route = entry.toRoute<MediaXRoute.SmartCollections>()
                        SmartCollectionsScreen(
                            initialTypeName = route.initialTypeName,
                            onBackClick = { navController.popBackStack() },
                            onPlayMedia = playAndNavigate,
                            onMoreClick = appViewModel::openContextMenu,
                            onToggleFavorite = appViewModel::toggleFavorite
                        )
                    }
                    composable<MediaXRoute.DuplicateFinder> {
                        DuplicateFinderScreen(
                            onBackClick = { navController.popBackStack() }
                        )
                    }
                    composable<MediaXRoute.StorageAnalyzer> {
                        StorageAnalyzerScreen(
                            onBackClick = { navController.popBackStack() },
                            onOpenDuplicateFinder = { navController.navigate(MediaXRoute.DuplicateFinder) }
                        )
                    }
                    composable<MediaXRoute.SmartSearch> {
                        SmartSearchScreen(
                            onBackClick = { navController.popBackStack() },
                            onPlayMedia = playAndNavigate,
                            onOpenWatchAndLearnAtTimestamp = { mediaId, seekMs ->
                                navController.navigate(MediaXRoute.WatchAndLearnPlayer(mediaId, seekMs))
                            },
                            onAskAiAssistant = { _ ->
                                navController.navigate(MediaXRoute.AiChat())
                            }
                        )
                    }

                    // Phase 4: Personalization & Dynamic Theme
                    composable<MediaXRoute.PersonalizationSettings> {
                        PersonalizationSettingsScreen(
                            onBackClick = { navController.popBackStack() },
                            onOpenThemeCustomization = { navController.navigate(MediaXRoute.ThemeCustomization) },
                            onOpenPlaybackPreferences = { navController.navigate(MediaXRoute.PlaybackPreferences) },
                            onOpenRecommendations = { navController.navigate(MediaXRoute.Recommendations) }
                        )
                    }
                    composable<MediaXRoute.ThemeCustomization> {
                        ThemeCustomizationScreen(onBackClick = { navController.popBackStack() })
                    }
                    composable<MediaXRoute.PlaybackPreferences> {
                        PlaybackPreferencesScreen(onBackClick = { navController.popBackStack() })
                    }
                    composable<MediaXRoute.Recommendations> {
                        RecommendationsScreen(
                            onBackClick = { navController.popBackStack() },
                            onPlayMedia = playAndNavigate
                        )
                    }

                    // Phase 5: Connectivity & Ecosystem (17 screens)
                    composable<MediaXRoute.ConnectedDevices> {
                        ConnectedDevicesScreen(
                            onBackClick = { navController.popBackStack() },
                            onOpenCastPicker = { navController.navigate(MediaXRoute.CastDevicePicker(playbackState.currentItem?.id)) },
                            onOpenCastSession = { navController.navigate(MediaXRoute.CastSessionPlayer) },
                            onOpenDlnaBrowser = { navController.navigate(MediaXRoute.DlnaDeviceBrowser(playbackState.currentItem?.id)) },
                            onOpenDlnaPlayer = { navController.navigate(MediaXRoute.DlnaRemotePlayer) },
                            onOpenAddNas = { navController.navigate(MediaXRoute.AddNasServer()) },
                            onOpenNasDetails = { serverId -> navController.navigate(MediaXRoute.NasServerDetails(serverId)) },
                            onOpenAddStream = { navController.navigate(MediaXRoute.AddNetworkStream()) },
                            onOpenStreamHistory = { navController.navigate(MediaXRoute.NetworkStreamHistory) },
                            onOpenAndroidAuto = { navController.navigate(MediaXRoute.AndroidAutoSettings) },
                            onOpenContinuity = { navController.navigate(MediaXRoute.ContinuityDashboard) },
                            onOpenDiagnostics = { navController.navigate(MediaXRoute.ConnectionDiagnostics) }
                        )
                    }
                    composable<MediaXRoute.CastDevicePicker> { entry ->
                        val route = entry.toRoute<MediaXRoute.CastDevicePicker>()
                        CastDevicePickerScreen(
                            mediaId = route.mediaId,
                            onBackClick = { navController.popBackStack() },
                            onOpenCastSession = { navController.navigate(MediaXRoute.CastSessionPlayer) },
                            onOpenDlnaPicker = { mediaId ->
                                navController.navigate(MediaXRoute.DlnaDeviceBrowser(mediaId))
                            }
                        )
                    }
                    composable<MediaXRoute.CastSessionPlayer> {
                        CastSessionPlayerScreen(
                            onBackClick = { navController.popBackStack() },
                            onOpenDevicePicker = {
                                navController.navigate(MediaXRoute.CastDevicePicker(playbackState.currentItem?.id))
                            }
                        )
                    }
                    composable<MediaXRoute.DlnaDeviceBrowser> { entry ->
                        val route = entry.toRoute<MediaXRoute.DlnaDeviceBrowser>()
                        DlnaDeviceBrowserScreen(
                            mediaId = route.mediaId,
                            onBackClick = { navController.popBackStack() },
                            onOpenRemotePlayer = { navController.navigate(MediaXRoute.DlnaRemotePlayer) }
                        )
                    }
                    composable<MediaXRoute.DlnaRemotePlayer> {
                        DlnaRemotePlayerScreen(
                            onBackClick = { navController.popBackStack() }
                        )
                    }
                    composable<MediaXRoute.AddNasServer> { entry ->
                        val route = entry.toRoute<MediaXRoute.AddNasServer>()
                        AddNasServerScreen(
                            serverId = route.serverId,
                            onBackClick = { navController.popBackStack() },
                            onSaved = { savedId ->
                                navController.navigate(MediaXRoute.NasServerDetails(savedId)) {
                                    popUpTo(MediaXRoute.AddNasServer()) { inclusive = true }
                                }
                            }
                        )
                    }
                    composable<MediaXRoute.NasServerDetails> { entry ->
                        val route = entry.toRoute<MediaXRoute.NasServerDetails>()
                        NasServerDetailsScreen(
                            serverId = route.serverId,
                            onBackClick = { navController.popBackStack() },
                            onEditServer = { serverId -> navController.navigate(MediaXRoute.AddNasServer(serverId)) },
                            onBrowseShare = { serverId, shareName, path ->
                                navController.navigate(MediaXRoute.SmbFileBrowser(serverId, shareName, path))
                            }
                        )
                    }
                    composable<MediaXRoute.SmbFileBrowser> { entry ->
                        val route = entry.toRoute<MediaXRoute.SmbFileBrowser>()
                        SmbFileBrowserScreen(
                            serverId = route.serverId,
                            shareName = route.shareName,
                            remotePath = route.remotePath,
                            onBackClick = { navController.popBackStack() },
                            onOpenSubdirectory = { serverId, shareName, path ->
                                navController.navigate(MediaXRoute.SmbFileBrowser(serverId, shareName, path))
                            },
                            onPlayStarted = { isVideo ->
                                navController.navigate(if (isVideo) MediaXRoute.VideoPlayer else MediaXRoute.AudioPlayer)
                            }
                        )
                    }
                    composable<MediaXRoute.NetworkMediaPlayer> { entry ->
                        val route = entry.toRoute<MediaXRoute.NetworkMediaPlayer>()
                        NetworkMediaPlayerScreen(
                            streamId = route.streamId,
                            onBackClick = { navController.popBackStack() },
                            onOpenAddStream = { navController.navigate(MediaXRoute.AddNetworkStream()) },
                            onOpenHistory = { navController.navigate(MediaXRoute.NetworkStreamHistory) }
                        )
                    }
                    composable<MediaXRoute.AddNetworkStream> { entry ->
                        val route = entry.toRoute<MediaXRoute.AddNetworkStream>()
                        AddNetworkStreamScreen(
                            prefillUrl = route.prefillUrl,
                            onBackClick = { navController.popBackStack() },
                            onOpenPlayer = { streamId ->
                                navController.navigate(MediaXRoute.NetworkMediaPlayer(streamId)) {
                                    popUpTo(MediaXRoute.AddNetworkStream()) { inclusive = true }
                                }
                            }
                        )
                    }
                    composable<MediaXRoute.NetworkStreamHistory> {
                        NetworkStreamHistoryScreen(
                            onBackClick = { navController.popBackStack() },
                            onAddStream = { navController.navigate(MediaXRoute.AddNetworkStream()) },
                            onPlayStream = { streamId -> navController.navigate(MediaXRoute.NetworkMediaPlayer(streamId)) }
                        )
                    }
                    composable<MediaXRoute.AndroidAutoSettings> {
                        AndroidAutoSettingsScreen(
                            onBackClick = { navController.popBackStack() }
                        )
                    }
                    composable<MediaXRoute.ContinuityDashboard> {
                        ContinuityDashboardScreen(
                            onBackClick = { navController.popBackStack() },
                            onOpenAuthorizedDevices = { navController.navigate(MediaXRoute.AuthorizedDevices) },
                            onOpenSyncSettings = { navController.navigate(MediaXRoute.SyncSettings) },
                            onOpenConflictResolution = { navController.navigate(MediaXRoute.SyncConflictResolution) },
                            onResumePlayAudio = { navController.navigate(MediaXRoute.AudioPlayer) },
                            onResumePlayVideo = { navController.navigate(MediaXRoute.VideoPlayer) }
                        )
                    }
                    composable<MediaXRoute.AuthorizedDevices> {
                        AuthorizedDevicesScreen(
                            onBackClick = { navController.popBackStack() }
                        )
                    }
                    composable<MediaXRoute.SyncSettings> {
                        SyncSettingsScreen(
                            onBackClick = { navController.popBackStack() }
                        )
                    }
                    composable<MediaXRoute.SyncConflictResolution> {
                        SyncConflictResolutionScreen(
                            onBackClick = { navController.popBackStack() }
                        )
                    }
                    composable<MediaXRoute.ConnectionDiagnostics> {
                        ConnectionDiagnosticsScreen(
                            onBackClick = { navController.popBackStack() }
                        )
                    }
                }

                if (showChrome && useRail) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .windowInsetsPadding(WindowInsets.navigationBars)
                    ) {
                        MiniPlayer(
                            playbackState = playbackState,
                            onOpenPlayer = openActivePlayer,
                            onTogglePlayPause = appViewModel::togglePlayPause,
                            onSkipNext = appViewModel::skipNext,
                            onSkipPrevious = appViewModel::skipPrevious,
                            onDismiss = onDismissMiniPlayer
                        )
                    }
                }
            }
        }
    }

    MediaContextMenu(
        item = contextMenuTarget,
        onDismiss = appViewModel::dismissContextMenu,
        onPlayNow = { playAndNavigate(it, listOf(it)) },
        onPlayNext = appViewModel::playNext,
        onAddToQueue = appViewModel::addToQueue,
        onToggleFavorite = appViewModel::toggleFavorite,
        onAddToPlaylist = appViewModel::openPlaylistPicker,
        onShowMediaInfo = appViewModel::openMediaInfo,
        onShare = shareMediaItem,
        onMoveToRecycleBin = appViewModel::moveToRecycleBin,
        onDelete = { target ->
            if (target.uriString.startsWith("http") || target.uriString.startsWith("smb")) {
                appViewModel.onMediaDeletedFromDevice(target, removedFromDevice = false)
            } else {
                requestDeleteMediaItem(target)
            }
        }
    )

    MediaInfoSheet(item = infoSheetTarget, onDismiss = appViewModel::dismissMediaInfo)

    PlaylistPickerSheet(
        targetItems = playlistPickerTargets,
        playlists = playlists,
        onDismiss = appViewModel::dismissPlaylistPicker,
        onSelectPlaylist = { playlist -> appViewModel.addMediaListToPlaylist(playlist.id, playlistPickerTargets) },
        onCreateAndAdd = { name -> appViewModel.createPlaylistAndAddBatch(name, playlistPickerTargets) }
    )

    if (confirmLegacyDeleteItems.isNotEmpty()) {
        val pendingItems = confirmLegacyDeleteItems
        val singleItem = pendingItems.singleOrNull()
        AlertDialog(
            onDismissRequest = { confirmLegacyDeleteItems = emptyList() },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text(if (singleItem != null) "Delete media?" else "Delete ${pendingItems.size} items?") },
            text = {
                Text(
                    when {
                        singleItem != null && singleItem.isSafDocument && !singleItem.uriString.startsWith("file://") ->
                            "Remove \"${singleItem.title}\" from your library and attempt to delete the linked file?"
                        singleItem != null ->
                            "Delete \"${singleItem.title}\" permanently from device storage?"
                        else ->
                            "Delete ${pendingItems.size} items permanently from device storage?"
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmLegacyDeleteItems = emptyList()
                        coroutineScope.launch {
                            val outcome = withContext(Dispatchers.IO) {
                                val deletedFromDevice = mutableListOf<MediaItemModel>()
                                val removedOnly = mutableListOf<MediaItemModel>()
                                var recoveryTarget: MediaItemModel? = null
                                var recoveryIntent: IntentSenderRequest? = null

                                for (item in pendingItems) {
                                    try {
                                        if (deleteSingleLocalMediaOrThrow(context, item)) {
                                            deletedFromDevice += item
                                        } else {
                                            removedOnly += item
                                        }
                                    } catch (sec: SecurityException) {
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                                            sec is RecoverableSecurityException &&
                                            recoveryIntent == null
                                        ) {
                                            recoveryTarget = item
                                            recoveryIntent = IntentSenderRequest.Builder(sec.userAction.actionIntent.intentSender).build()
                                        } else {
                                            removedOnly += item
                                        }
                                    }
                                }
                                Triple(deletedFromDevice, removedOnly, recoveryTarget?.let { it to recoveryIntent })
                            }
                            val (deletedFromDevice, removedOnly, recoveryPair) = outcome
                            if (deletedFromDevice.isNotEmpty()) {
                                appViewModel.onMediaBatchDeletedFromDevice(deletedFromDevice, removedFromDevice = true)
                            }
                            if (removedOnly.isNotEmpty()) {
                                appViewModel.onMediaBatchDeletedFromDevice(removedOnly, removedFromDevice = false)
                            }
                            val recoveryTarget = recoveryPair?.first
                            val recoveryIntent = recoveryPair?.second
                            if (recoveryTarget != null && recoveryIntent != null) {
                                pendingSystemDeleteItems = listOf(recoveryTarget)
                                deleteSenderLauncher.launch(recoveryIntent)
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmLegacyDeleteItems = emptyList() }) {
                    Text("Cancel")
                }
            }
        )
    }
}

private fun deleteSingleLocalMedia(context: Context, item: MediaItemModel): Boolean =
    runCatching { deleteSingleLocalMediaOrThrow(context, item) }.getOrDefault(false)

private fun deleteSingleLocalMediaOrThrow(context: Context, item: MediaItemModel): Boolean {
    val uri = Uri.parse(item.uriString)
    return when {
        item.uriString.startsWith("content://media/") ->
            context.contentResolver.delete(uri, null, null) > 0
        item.uriString.startsWith("content://") ->
            runCatching { DocumentsContract.deleteDocument(context.contentResolver, uri) }.getOrDefault(false)
        item.uriString.startsWith("file://") -> {
            val filePath = uri.path
            !filePath.isNullOrBlank() && File(filePath).delete()
        }
        else -> false
    }
}

private fun shareMediaViaIntent(
    context: Context,
    item: MediaItemModel,
    onError: (String) -> Unit
) {
    val uriString = item.uriString
    val sendIntent = if (uriString.startsWith("http://") || uriString.startsWith("https://")) {
        val safeUrl = runCatching {
            com.playvo.player.connectivity.NetworkStreamValidator.sanitizeDisplayUrl(java.net.URI(uriString))
        }.getOrDefault(uriString)
        Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, item.title)
            putExtra(Intent.EXTRA_TEXT, safeUrl)
        }
    } else if (uriString.startsWith("content://")) {
        val mediaUri = Uri.parse(uriString)
        Intent(Intent.ACTION_SEND).apply {
            type = item.mimeType.ifBlank { if (item.type == MediaType.VIDEO) "video/*" else "audio/*" }
            putExtra(Intent.EXTRA_SUBJECT, item.title)
            putExtra(Intent.EXTRA_STREAM, mediaUri)
            clipData = ClipData.newRawUri(item.title, mediaUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    } else {
        onError("Sharing is supported for device library and web stream media")
        return
    }
    runCatching {
        context.startActivity(Intent.createChooser(sendIntent, "Share ${item.title}"))
    }.onFailure {
        onError("No app found to share this media")
    }
}
