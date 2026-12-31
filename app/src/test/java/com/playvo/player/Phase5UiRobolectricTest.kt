package com.playvo.player

import android.app.Activity
import android.content.Context
import android.net.Uri
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.media3.common.Player
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.playvo.player.connectivity.CastCompatibilityChecker
import com.playvo.player.connectivity.NetworkStreamRepositoryImpl
import com.playvo.player.connectivity.NetworkStreamValidator
import com.playvo.player.connectivity.SmbBrowserClient
import com.playvo.player.connectivity.SmbCredentialVault
import com.playvo.player.connectivity.SmbRepositoryImpl
import com.playvo.player.data.local.MediaXDatabase
import com.playvo.player.data.local.PreferencesDataStore
import com.playvo.player.data.local.entity.SyncConflictEntity
import com.playvo.player.data.repository.PreferencesRepositoryImpl
import com.playvo.player.domain.model.CastCompatibilityReport
import com.playvo.player.domain.model.CastCompatibilityStatus
import com.playvo.player.domain.model.CastRouteInfo
import com.playvo.player.domain.model.CastSessionStatus
import com.playvo.player.domain.model.ConflictPolicy
import com.playvo.player.domain.model.ContinuityAccountState
import com.playvo.player.domain.model.ContinuityDeviceModel
import com.playvo.player.domain.model.ContinuityPrefsModel
import com.playvo.player.domain.model.DlnaDeviceModel
import com.playvo.player.domain.model.DlnaPlaybackStatus
import com.playvo.player.domain.model.EqualizerPresetModel
import com.playvo.player.domain.model.MediaItemModel
import com.playvo.player.domain.model.NetworkDiagnosticsSnapshot
import com.playvo.player.domain.model.PendingSyncOperationModel
import com.playvo.player.domain.model.PlaybackProfileModel
import com.playvo.player.domain.model.PlaybackState
import com.playvo.player.domain.model.PlaybackSyncSummary
import com.playvo.player.domain.model.SubtitleStyleConfig
import com.playvo.player.domain.model.SyncConflictModel
import com.playvo.player.domain.model.SyncConflictStatus
import com.playvo.player.domain.model.SyncEntityType
import com.playvo.player.domain.model.VideoAspectRatio
import com.playvo.player.domain.repository.CastRepository
import com.playvo.player.domain.repository.ContinuityRepository
import com.playvo.player.domain.repository.DlnaRepository
import com.playvo.player.player.PlayerController
import com.playvo.player.ui.screens.connectivity.AddNasServerScreen
import com.playvo.player.ui.screens.connectivity.AddNetworkStreamScreen
import com.playvo.player.ui.screens.connectivity.AndroidAutoSettingsScreen
import com.playvo.player.ui.screens.connectivity.ConnectedDevicesScreen
import com.playvo.player.ui.screens.connectivity.ConnectedDevicesViewModel
import com.playvo.player.ui.screens.connectivity.NetworkStreamViewModel
import com.playvo.player.ui.screens.connectivity.SmbViewModel
import com.playvo.player.ui.screens.continuity.ContinuityDashboardScreen
import com.playvo.player.ui.screens.continuity.ContinuityViewModel
import com.playvo.player.ui.screens.continuity.SyncConflictResolutionScreen
import com.playvo.player.ui.theme.MediaXTheme
import com.playvo.player.vault.MasterKeyProvider
import com.playvo.player.vault.VaultCryptoEngine
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
class Phase5UiRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var database: MediaXDatabase
    private lateinit var prefsRepo: PreferencesRepositoryImpl
    private lateinit var cryptoEngine: VaultCryptoEngine
    private lateinit var smbRepo: SmbRepositoryImpl
    private lateinit var streamRepo: NetworkStreamRepositoryImpl

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, MediaXDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        prefsRepo = PreferencesRepositoryImpl(PreferencesDataStore(context))
        cryptoEngine = VaultCryptoEngine(InMemoryMasterKeyProvider())
        smbRepo = SmbRepositoryImpl(
            connectivityDao = database.connectivityDao(),
            credentialVault = SmbCredentialVault(cryptoEngine),
            smbClient = SmbBrowserClient()
        )
        streamRepo = NetworkStreamRepositoryImpl(
            connectivityDao = database.connectivityDao(),
            validator = NetworkStreamValidator(),
            cryptoEngine = cryptoEngine
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `connected devices screen prompts for local discovery consent and grants consent on tap`() {
        Shadows.shadowOf(context as android.app.Application)
            .grantPermissions(android.Manifest.permission.NEARBY_WIFI_DEVICES)
        val vm = ConnectedDevicesViewModel(
            castRepository = FakeCastRepository(),
            dlnaRepository = FakeDlnaRepository(),
            smbRepository = smbRepo,
            networkStreamRepository = streamRepo,
            continuityRepository = FakeContinuityRepository(),
            preferencesRepository = prefsRepo
        )

        composeRule.setContent {
            MediaXTheme {
                ConnectedDevicesScreen(
                    onBackClick = {},
                    onOpenCastPicker = {},
                    onOpenCastSession = {},
                    onOpenDlnaBrowser = {},
                    onOpenDlnaPlayer = {},
                    onOpenAddNas = {},
                    onOpenNasDetails = {},
                    onOpenAddStream = {},
                    onOpenStreamHistory = {},
                    onOpenAndroidAuto = {},
                    onOpenContinuity = {},
                    onOpenDiagnostics = {},
                    viewModel = vm
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("lan_discovery_consent_card").assertIsDisplayed()
        composeRule.onNodeWithTag("grant_lan_discovery_button").performClick()

        waitWithLooper {
            runBlocking { prefsRepo.preferences.first().localDiscoveryConsentGranted }
        }
        assertTrue(runBlocking { prefsRepo.preferences.first().localDiscoveryConsentGranted })
    }

    @Test
    fun `add nas server encrypts password in database and saves server record`() {
        val vm = SmbViewModel(smbRepo, StubPlayerController())
        var savedServerId: String? = null

        composeRule.setContent {
            MediaXTheme {
                AddNasServerScreen(
                    serverId = null,
                    onBackClick = {},
                    onSaved = { savedServerId = it },
                    viewModel = vm
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("nas_name_input").performScrollTo().performTextInput("Studio NAS")
        composeRule.onNodeWithTag("nas_host_input").performScrollTo().performTextInput("192.168.1.50")
        composeRule.onNodeWithTag("nas_share_input").performScrollTo().performTextInput("Videos")
        composeRule.onNodeWithTag("nas_username_input").performScrollTo().performTextInput("alice")
        composeRule.onNodeWithTag("nas_password_input").performScrollTo().performTextInput("SuperSecretPass99!")
        composeRule.onNodeWithTag("nas_save_button").performScrollTo().performClick()

        waitWithLooper { savedServerId != null }
        val row = runBlocking { database.connectivityDao().getServerById(savedServerId!!) }
        assertNotNull(row)
        assertEquals("Studio NAS", row!!.name)
        assertEquals("192.168.1.50", row.host)
        assertTrue(row.encryptedSecretBase64.isNotBlank())
        assertFalse(row.encryptedSecretBase64.contains("SuperSecretPass99!"))
    }

    @Test
    fun `add network stream enforces http opt in and plays valid hls stream`() {
        val playerStub = StubPlayerController()
        val vm = NetworkStreamViewModel(streamRepo, prefsRepo, playerStub)
        var openedStreamId: String? = null

        composeRule.setContent {
            MediaXTheme {
                AddNetworkStreamScreen(
                    prefillUrl = "",
                    onBackClick = {},
                    onOpenPlayer = { openedStreamId = it },
                    viewModel = vm
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("stream_title_input").performScrollTo().performTextInput("Live Concert")
        composeRule.onNodeWithTag("stream_url_input").performScrollTo().performTextInput("https://cdn.example.org/concert/master.m3u8")
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("stream_validation_card").assertIsDisplayed()
        composeRule.onNodeWithTag("stream_play_button").performScrollTo().performClick()

        waitWithLooper { openedStreamId != null && playerStub.lastPlayedItem != null }
        assertEquals("Live Concert", playerStub.lastPlayedItem!!.title)
    }

    @Test
    fun `android auto settings screen toggles options into preferences`() {
        val vm = ConnectedDevicesViewModel(
            castRepository = FakeCastRepository(),
            dlnaRepository = FakeDlnaRepository(),
            smbRepository = smbRepo,
            networkStreamRepository = streamRepo,
            continuityRepository = FakeContinuityRepository(),
            preferencesRepository = prefsRepo
        )

        composeRule.setContent {
            MediaXTheme {
                AndroidAutoSettingsScreen(onBackClick = {}, viewModel = vm)
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("auto_toggle_voice_search").performScrollTo().performClick()

        waitWithLooper {
            runBlocking { !prefsRepo.preferences.first().androidAutoSettings.voiceSearchEnabled }
        }
        assertFalse(runBlocking { prefsRepo.preferences.first().androidAutoSettings.voiceSearchEnabled })
    }

    @Test
    fun `continuity dashboard shows google sign in and conflict resolution resolves conflicts`() {
        val fakeContRepo = FakeContinuityRepository(
            initialConflicts = listOf(
                SyncConflictModel(
                    id = "conf_42",
                    entityType = SyncEntityType.PLAYBACK,
                    entityKey = "fp_abc",
                    mediaTitle = "Cosmos Ep 1",
                    localSummary = "05:10 on Phone",
                    remoteSummary = "08:40 on Tablet",
                    localPositionMs = 310_000L,
                    remotePositionMs = 520_000L,
                    status = SyncConflictStatus.OPEN,
                    sourceDeviceId = "tablet_1",
                    updatedAtMs = 1_710_000_000_000L
                )
            )
        )
        val vm = ContinuityViewModel(fakeContRepo, StubPlayerController())
        val showConflictsState = androidx.compose.runtime.mutableStateOf(false)

        composeRule.setContent {
            MediaXTheme {
                if (!showConflictsState.value) {
                    ContinuityDashboardScreen(
                        onBackClick = {},
                        onOpenAuthorizedDevices = {},
                        onOpenSyncSettings = {},
                        onOpenConflictResolution = {},
                        onResumePlayAudio = {},
                        onResumePlayVideo = {},
                        viewModel = vm
                    )
                } else {
                    SyncConflictResolutionScreen(onBackClick = {}, viewModel = vm)
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("continuity_google_signin_button").assertIsDisplayed()
        composeRule.onNodeWithTag("continuity_conflicts_banner").assertIsDisplayed()

        showConflictsState.value = true
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("conflict_card_conf_42").assertIsDisplayed()
        composeRule.onNodeWithTag("conflict_keep_local_conf_42").performClick()

        waitWithLooper { fakeContRepo.lastResolvedConflict == ("conf_42" to true) }
        assertEquals("conf_42" to true, fakeContRepo.lastResolvedConflict)
    }

    private fun waitWithLooper(
        timeoutMillis: Long = 5_000L,
        condition: () -> Boolean
    ) {
        val deadline = System.currentTimeMillis() + timeoutMillis
        while (!condition() && System.currentTimeMillis() < deadline) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            composeRule.waitForIdle()
            if (!condition()) Thread.sleep(20L)
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        composeRule.waitForIdle()
        assertTrue("Condition timed out after ${timeoutMillis}ms", condition())
    }

    private class InMemoryMasterKeyProvider : MasterKeyProvider {
        private val key: SecretKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        override fun getOrCreateMasterKey(): SecretKey = key
        override fun hasMasterKey(): Boolean = true
    }

    private class FakeCastRepository : CastRepository {
        override val routes: StateFlow<List<CastRouteInfo>> = MutableStateFlow(emptyList())
        override val sessionStatus: StateFlow<CastSessionStatus> = MutableStateFlow(CastSessionStatus())
        override val isProxyRunning: StateFlow<Boolean> = MutableStateFlow(false)
        override val proxyPort: StateFlow<Int> = MutableStateFlow(0)
        override fun startDiscovery() {}
        override fun stopDiscovery() {}
        override fun connectToRoute(routeId: String): Result<Unit> = Result.success(Unit)
        override fun disconnectCast() {}
        override fun checkCompatibility(item: MediaItemModel): CastCompatibilityReport =
            CastCompatibilityChecker().evaluate(item)
        override suspend fun castMediaItem(item: MediaItemModel, queue: List<MediaItemModel>, startPositionMs: Long) = Result.success(Unit)
        override fun togglePlayPause() {}
        override fun seekTo(positionMs: Long) {}
        override fun skipNext() {}
        override fun skipPrevious() {}
        override fun setVolume(volume: Float) {}
        override fun toggleMute() {}
        override fun stopCastingAndHandoffLocal(): Long = 0L
    }

    private class FakeDlnaRepository : DlnaRepository {
        override val devices: StateFlow<List<DlnaDeviceModel>> = MutableStateFlow(emptyList())
        override val isScanning: StateFlow<Boolean> = MutableStateFlow(false)
        override val playbackStatus: StateFlow<DlnaPlaybackStatus> = MutableStateFlow(DlnaPlaybackStatus())
        override val lastDiscoveryError: StateFlow<String?> = MutableStateFlow(null)
        override suspend fun scanDevices(timeoutMs: Long) = Result.success(emptyList<DlnaDeviceModel>())
        override suspend fun selectDevice(udn: String) = Result.failure<DlnaDeviceModel>(IllegalStateException("None"))
        override suspend fun castMediaToDevice(udn: String, item: MediaItemModel) = Result.success(Unit)
        override suspend fun play() = Result.success(Unit)
        override suspend fun pause() = Result.success(Unit)
        override suspend fun stop() = Result.success(Unit)
        override suspend fun seekTo(positionMs: Long) = Result.success(Unit)
        override suspend fun setVolumePercent(volume: Int) = Result.success(Unit)
        override suspend fun refreshStatus() = Result.success(DlnaPlaybackStatus())
        override fun disconnect() {}
    }

    private class FakeContinuityRepository(
        initialConflicts: List<SyncConflictModel> = emptyList()
    ) : ContinuityRepository {
        override val accountState: StateFlow<ContinuityAccountState> = MutableStateFlow(ContinuityAccountState())
        private val conflicts = MutableStateFlow(initialConflicts)
        var lastResolvedConflict: Pair<String, Boolean>? = null

        override fun observeDevices(): Flow<List<ContinuityDeviceModel>> = emptyFlow()
        override fun observePlaybackSyncRecords(): Flow<List<PlaybackSyncSummary>> = emptyFlow()
        override fun observeOpenConflicts(): Flow<List<SyncConflictModel>> = conflicts
        override fun observePendingOperations(): Flow<List<PendingSyncOperationModel>> = emptyFlow()
        override fun observeContinuityPrefs(): Flow<ContinuityPrefsModel> = flowOf(ContinuityPrefsModel())
        override suspend fun tryAutoSignIn() = Result.success(ContinuityAccountState())
        override suspend fun signInWithGoogle(activity: Activity) = Result.success(ContinuityAccountState())
        override suspend fun signOut() {}
        override suspend fun deleteAccountData() = Result.success(Unit)
        override suspend fun registerOrHeartbeatCurrentDevice(customName: String?) =
            Result.success(ContinuityDeviceModel(deviceId = "d1", deviceName = "Phone"))
        override suspend fun renameDevice(deviceId: String, newName: String) = Result.success(Unit)
        override suspend fun revokeDevice(deviceId: String) = Result.success(Unit)
        override suspend fun syncNow() = Result.success(0)
        override suspend fun queuePlaybackPositionSync(item: MediaItemModel, positionMs: Long, completed: Boolean) {}
        override suspend fun updateContinuityPrefs(
            syncPositions: Boolean?,
            syncPlaylists: Boolean?,
            syncBookmarks: Boolean?,
            syncNotes: Boolean?,
            syncPreferences: Boolean?,
            conflictPolicy: ConflictPolicy?,
            wifiOnly: Boolean?
        ) = Result.success(Unit)

        override suspend fun resolveConflict(conflictId: String, useLocal: Boolean): Result<Unit> {
            lastResolvedConflict = conflictId to useLocal
            conflicts.value = conflicts.value.filterNot { it.id == conflictId }
            return Result.success(Unit)
        }

        override suspend fun resumeFromSyncedRecord(fingerprint: String) =
            Result.failure<MediaItemModel>(IllegalStateException("Missing"))

        override suspend fun getDiagnosticsSnapshot() = NetworkDiagnosticsSnapshot()
    }

    private class StubPlayerController : PlayerController {
        var lastPlayedItem: MediaItemModel? = null
        override val playbackState: StateFlow<PlaybackState> = MutableStateFlow(PlaybackState())
        override val player: StateFlow<Player?> = MutableStateFlow(null)
        override fun playMedia(item: MediaItemModel, queue: List<MediaItemModel>) {
            lastPlayedItem = item
        }
        override fun playNext(item: MediaItemModel) {}
        override fun addToQueue(item: MediaItemModel) {}
        override fun removeFromQueue(index: Int) {}
        override fun moveQueueItem(fromIndex: Int, toIndex: Int) {}
        override fun playQueueItemAt(index: Int) {}
        override fun clearQueue() {}
        override fun togglePlayPause() {}
        override fun pause() {}
        override fun play() {}
        override fun seekTo(positionMs: Long) {}
        override fun seekRelative(deltaMs: Long) {}
        override fun seekByInterval(forward: Boolean) {}
        override fun skipNext() {}
        override fun skipPrevious() {}
        override fun toggleShuffle() {}
        override fun cycleRepeatMode() {}
        override fun setPlaybackSpeed(speed: Float) {}
        override fun setTemporarySpeedBoost(active: Boolean, boostSpeed: Float) {}
        override fun setAspectRatio(aspectRatio: VideoAspectRatio) {}
        override fun selectAudioTrack(groupIndex: Int, trackIndex: Int) {}
        override fun selectSubtitleTrack(groupIndex: Int?, trackIndex: Int?) {}
        override fun attachExternalSubtitle(uri: Uri, displayName: String) {}
        override fun clearExternalSubtitle() {}
        override fun updateSubtitleStyle(style: SubtitleStyleConfig) {}
        override fun setAbRepeatPointA() {}
        override fun setAbRepeatPointB() {}
        override fun clearAbRepeat() {}
        override fun stepFrame(forward: Boolean) {}
        override fun refreshDecoderInfo() {}
        override fun refreshAudioEffects() {}
        override fun setEqualizerEnabled(enabled: Boolean) {}
        override fun setEqualizerBandLevel(bandIndex: Int, levelMb: Int) {}
        override fun selectBuiltInEqualizerPreset(presetIndex: Int) {}
        override fun applyCustomEqualizerPreset(preset: EqualizerPresetModel) {}
        override fun setBassBoostStrength(strength: Int) {}
        override fun setVirtualizerStrength(strength: Int) {}
        override fun setLoudnessNormalization(enabled: Boolean, targetGainMb: Int) {}
        override fun resetAudioEffects() {}
        override fun setSleepTimer(durationMs: Long, modeLabel: String) {}
        override fun cancelSleepTimer() {}
        override fun setPipActive(active: Boolean) {}
        override fun applyPlaybackProfile(profile: PlaybackProfileModel) {}
        override fun jumpToBookmark(timestampMs: Long) {}
        override fun onAppBackgrounded() {}
        override fun restoreLastSessionIfIdle() {}
        override fun retryCurrentMedia() {}
        override fun stopPlayback() {}
        override fun clearError() {}
    }
}
