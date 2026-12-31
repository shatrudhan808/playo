package com.playvo.player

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
import com.playvo.player.ai.FirebaseAiProvider
import com.playvo.player.ai.LocalDeterministicAiProvider
import com.playvo.player.data.local.MediaXDatabase
import com.playvo.player.data.local.PreferencesDataStore
import com.playvo.player.data.local.entity.MediaEntity
import com.playvo.player.data.local.entity.TranscriptEntity
import com.playvo.player.data.mediastore.MediaStoreScanner
import com.playvo.player.data.repository.AiChatRepositoryImpl
import com.playvo.player.data.repository.AiMediaContextProviderImpl
import com.playvo.player.data.repository.AiSummaryRepositoryImpl
import com.playvo.player.data.repository.MediaLibraryRepositoryImpl
import com.playvo.player.data.repository.PersonalizationRepositoryImpl
import com.playvo.player.data.repository.PreferencesRepositoryImpl
import com.playvo.player.data.repository.SmartDiscoveryRepositoryImpl
import com.playvo.player.data.repository.TranscriptRepositoryImpl
import com.playvo.player.data.repository.VaultRepositoryImpl
import com.playvo.player.domain.model.DuplicateGroupModel
import com.playvo.player.domain.model.DuplicateScanState
import com.playvo.player.domain.model.EqualizerPresetModel
import com.playvo.player.domain.model.MediaInsightCardModel
import com.playvo.player.domain.model.MediaItemModel
import com.playvo.player.domain.model.MediaType
import com.playvo.player.domain.model.PlaybackProfileModel
import com.playvo.player.domain.model.PlaybackState
import com.playvo.player.domain.model.SearchScopeFilter
import com.playvo.player.domain.model.SmartDiscoveryCollectionType
import com.playvo.player.domain.model.SmartSearchHit
import com.playvo.player.domain.model.StorageAnalyticsModel
import com.playvo.player.domain.model.SubtitleStyleConfig
import com.playvo.player.domain.model.VideoAspectRatio
import com.playvo.player.domain.repository.SmartDiscoveryRepository
import com.playvo.player.player.PlayerController
import com.playvo.player.ui.screens.ai.AiAssistantViewModel
import com.playvo.player.ui.screens.ai.AiChatScreen
import com.playvo.player.ui.screens.discovery.DuplicateFinderScreen
import com.playvo.player.ui.screens.discovery.SmartDiscoveryViewModel
import com.playvo.player.ui.screens.learning.TranscriptViewerScreen
import com.playvo.player.ui.screens.learning.WatchAndLearnViewModel
import com.playvo.player.ui.screens.personalization.PersonalizationViewModel
import com.playvo.player.ui.screens.personalization.ThemeCustomizationScreen
import com.playvo.player.ui.screens.vault.VaultAuthScreen
import com.playvo.player.ui.screens.vault.VaultSetupScreen
import com.playvo.player.ui.screens.vault.VaultViewModel
import com.playvo.player.ui.theme.MediaXTheme
import com.playvo.player.vault.MasterKeyProvider
import com.playvo.player.vault.VaultCryptoEngine
import com.playvo.player.vault.VaultSessionManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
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
class Phase4UiRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var database: MediaXDatabase
    private lateinit var prefsStore: PreferencesDataStore
    private lateinit var prefsRepo: PreferencesRepositoryImpl
    private lateinit var mediaRepo: MediaLibraryRepositoryImpl

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, MediaXDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        prefsStore = PreferencesDataStore(context)
        prefsRepo = PreferencesRepositoryImpl(prefsStore)
        mediaRepo = MediaLibraryRepositoryImpl(
            context = context,
            mediaDao = database.mediaDao(),
            scanner = MediaStoreScanner(context),
            preferencesDataStore = prefsStore
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `ai chat screen renders prompt input and shows consent dialog when cloud requested without consent`() {
        runBlocking {
            prefsRepo.setAiPreferredMode(com.playvo.player.domain.model.AiProviderMode.GEMINI_CLOUD)
            prefsRepo.setAiCloudConsentGranted(false)
        }
        val contextProvider = AiMediaContextProviderImpl(
            database.mediaDao(),
            database.learningDao(),
            database.playbackBookmarkDao(),
            database.historyDao()
        )
        val chatRepo = AiChatRepositoryImpl(
            database.aiDao(),
            database.mediaDao(),
            contextProvider,
            FirebaseAiProvider(),
            LocalDeterministicAiProvider(),
            prefsRepo
        )
        val summaryRepo = AiSummaryRepositoryImpl(
            contextProvider,
            FirebaseAiProvider(),
            LocalDeterministicAiProvider(),
            prefsRepo
        )
        val vm = AiAssistantViewModel(chatRepo, summaryRepo, mediaRepo, prefsRepo, StubPlayerController())

        composeRule.setContent {
            MediaXTheme {
                AiChatScreen(
                    conversationId = 0L,
                    initialMediaId = null,
                    onBackClick = {},
                    onOpenSummary = {},
                    viewModel = vm
                )
            }
        }
        composeRule.waitForIdle()
        waitWithLooper {
            vm.preferredMode.value == com.playvo.player.domain.model.AiProviderMode.GEMINI_CLOUD &&
                vm.conversations.value.isNotEmpty()
        }

        composeRule.onNodeWithTag("ai_chat_input").assertIsDisplayed()
        composeRule.onNodeWithTag("ai_chat_input").performTextInput("Summarize my lectures")
        composeRule.onNodeWithTag("ai_chat_send_button").performClick()

        waitWithLooper { vm.showConsentDialog.value }
        composeRule.onNodeWithTag("ai_consent_local_button").assertIsDisplayed()
        composeRule.onNodeWithTag("ai_consent_local_button").performClick()

        waitWithLooper {
            vm.activeMessages.value.any { it.content == "Summarize my lectures" }
        }
        composeRule.onNodeWithText("Summarize my lectures").assertIsDisplayed()
    }

    @Test
    fun `transcript viewer renders cues and seeks when cue is tapped`(): Unit = runBlocking {
        database.mediaDao().upsert(
            MediaEntity(
                id = "vid_tr_1",
                mediaStoreId = 1L,
                uriString = "content://media/1",
                title = "Physics 101",
                artist = "Prof",
                album = "",
                albumId = 0L,
                folderName = "Study",
                folderPath = "/Study",
                durationMs = 120_000L,
                sizeBytes = 10_000_000L,
                mimeType = "video/mp4",
                dateAddedSec = 1000L,
                width = 1920,
                height = 1080,
                bitrate = 2_000_000,
                artworkUriString = null,
                type = MediaType.VIDEO.name
            )
        )
        database.learningDao().upsertTranscript(
            TranscriptEntity(
                mediaId = "vid_tr_1",
                rawText = "[00:10.00] Conservation of momentum applies in isolated systems.",
                sourceLabel = "Imported"
            )
        )

        val contextProvider = AiMediaContextProviderImpl(
            database.mediaDao(),
            database.learningDao(),
            database.playbackBookmarkDao(),
            database.historyDao()
        )
        val learningRepo = com.playvo.player.data.repository.LearningRepositoryImpl(
            database.learningDao(),
            database.mediaDao(),
            database.playbackBookmarkDao(),
            contextProvider,
            FirebaseAiProvider(),
            LocalDeterministicAiProvider(),
            prefsRepo
        )
        val vm = WatchAndLearnViewModel(
            mediaLibraryRepository = mediaRepo,
            transcriptRepository = TranscriptRepositoryImpl(context, database.learningDao(), database.mediaDao()),
            learningRepository = learningRepo,
            bookmarkRepository = com.playvo.player.data.repository.BookmarkRepositoryImpl(database.playbackBookmarkDao()),
            preferencesRepository = prefsRepo,
            playerController = StubPlayerController()
        )

        var jumpedMs = -1L
        composeRule.setContent {
            MediaXTheme {
                TranscriptViewerScreen(
                    mediaId = "vid_tr_1",
                    onBackClick = {},
                    onJumpToPlayer = { _, ms -> jumpedMs = ms },
                    viewModel = vm
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("transcript_line_0").assertIsDisplayed()
        composeRule.onNodeWithTag("transcript_line_0").performClick()
        assertEquals(10_000L, jumpedMs)
    }

    @Test
    fun `vault setup initializes pin and vault auth unlocks cleanly`() {
        val cryptoEngine = VaultCryptoEngine(InMemoryMasterKeyProvider())
        val sessionManager = VaultSessionManager(context)
        val vaultRepo = VaultRepositoryImpl(
            context = context,
            vaultDao = database.vaultDao(),
            preferencesRepository = prefsRepo,
            cryptoEngine = cryptoEngine,
            sessionManager = sessionManager
        )
        val vm = VaultViewModel(context, vaultRepo, prefsRepo, cryptoEngine, sessionManager)

        var setupDone = false
        var unlockedAgain = false
        val showAuthState = androidx.compose.runtime.mutableStateOf(false)
        composeRule.setContent {
            MediaXTheme {
                if (!showAuthState.value) {
                    VaultSetupScreen(
                        onBackClick = {},
                        onSetupComplete = { setupDone = true },
                        viewModel = vm
                    )
                } else {
                    VaultAuthScreen(
                        onBackClick = {},
                        onUnlocked = { unlockedAgain = true },
                        viewModel = vm
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("vault_setup_pin_input").performScrollTo().performTextInput("246810")
        composeRule.onNodeWithTag("vault_setup_confirm_pin_input").performScrollTo().performTextInput("246810")
        composeRule.onNodeWithTag("vault_setup_recovery_input").performScrollTo().performTextInput("purple nebula")
        composeRule.onNodeWithTag("vault_setup_submit_button").performScrollTo().performClick()

        waitWithLooper {
            setupDone && vaultRepo.vaultStatus.value.isUnlocked
        }
        assertTrue(setupDone)
        assertTrue(vaultRepo.vaultStatus.value.isUnlocked)

        vaultRepo.lockVault()
        showAuthState.value = true
        waitWithLooper { !vaultRepo.vaultStatus.value.isUnlocked }

        composeRule.onNodeWithTag("vault_auth_pin_input").performTextInput("246810")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("vault_auth_unlock_button").performClick()

        waitWithLooper(
            timeoutMillis = 8_000L,
            failureMessage = {
                "unlockedAgain=$unlockedAgain, status=${vaultRepo.vaultStatus.value}, err=${vm.errorMessage.value}"
            }
        ) {
            unlockedAgain && vaultRepo.vaultStatus.value.isUnlocked
        }
        assertTrue(unlockedAgain)
        assertTrue(vaultRepo.vaultStatus.value.isUnlocked)
    }

    @Test
    fun `duplicate finder always displays explicit confirmation dialog before deletion`() {
        val sampleDup = MediaItemModel(
            id = "dup_1",
            mediaStoreId = 1L,
            uriString = "content://media/1",
            title = "Duplicate Song.mp3",
            artist = "Artist",
            album = "Album",
            albumId = 1L,
            folderName = "Downloads",
            folderPath = "/Downloads",
            durationMs = 180_000L,
            sizeBytes = 5_000_000L,
            mimeType = "audio/mpeg",
            dateAddedSec = 100L,
            type = MediaType.AUDIO
        )
        val fakeDiscovery = FakeDuplicateDiscoveryRepository(
            DuplicateScanState(
                groups = listOf(
                    DuplicateGroupModel(
                        groupId = "hash_1",
                        sha256Hex = "abc123",
                        sizeBytes = 5_000_000L,
                        durationMs = 180_000L,
                        items = listOf(sampleDup, sampleDup.copy(id = "dup_2", title = "Original Song.mp3"))
                    )
                )
            )
        )
        val vm = SmartDiscoveryViewModel(fakeDiscovery)

        composeRule.setContent {
            MediaXTheme {
                DuplicateFinderScreen(onBackClick = {}, viewModel = vm)
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("duplicate_delete_dup_1").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("duplicate_confirm_delete_button").assertIsDisplayed()
        composeRule.onNodeWithTag("duplicate_confirm_delete_button").performClick()
        composeRule.waitForIdle()

        assertEquals("dup_1", fakeDiscovery.lastDeletedId)
    }

    @Test
    fun `theme customization screen toggles density and reduced motion`() {
        runBlocking {
            prefsRepo.applyThemePersonalization(com.playvo.player.domain.model.ThemePersonalizationConfig())
        }
        val repo = PersonalizationRepositoryImpl(
            database.personalizationProfileDao(),
            prefsRepo,
            database.mediaDao(),
            database.learningDao()
        )
        val vm = PersonalizationViewModel(repo, prefsRepo)

        composeRule.setContent {
            MediaXTheme {
                ThemeCustomizationScreen(onBackClick = {}, viewModel = vm)
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("theme_density_COMPACT").performScrollTo().performClick()
        waitWithLooper {
            vm.preferences.value.uiDensityMode == com.playvo.player.domain.model.UiDensityMode.COMPACT
        }
        composeRule.onNodeWithTag("theme_reduced_motion_switch").performScrollTo().performClick()

        waitWithLooper {
            vm.preferences.value.uiDensityMode == com.playvo.player.domain.model.UiDensityMode.COMPACT &&
                vm.preferences.value.reducedMotion
        }
        val prefs = runBlocking { prefsRepo.preferences.first() }
        assertEquals(com.playvo.player.domain.model.UiDensityMode.COMPACT, prefs.uiDensityMode)
        assertTrue(prefs.reducedMotion)
    }

    private fun waitWithLooper(
        timeoutMillis: Long = 5_000L,
        failureMessage: () -> String = { "Condition was not satisfied within ${timeoutMillis}ms" },
        condition: () -> Boolean
    ) {
        val deadlineNanos = System.nanoTime() + timeoutMillis * 1_000_000L
        while (!condition() && System.nanoTime() < deadlineNanos) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            composeRule.waitForIdle()
            if (!condition()) {
                Thread.sleep(20L)
            }
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        composeRule.waitForIdle()
        assertTrue(failureMessage(), condition())
    }

    private class InMemoryMasterKeyProvider : MasterKeyProvider {
        private val key: SecretKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        override fun getOrCreateMasterKey(): SecretKey = key
        override fun hasMasterKey(): Boolean = true
    }

    private class FakeDuplicateDiscoveryRepository(initialState: DuplicateScanState) : SmartDiscoveryRepository {
        override val duplicateScanState: StateFlow<DuplicateScanState> = MutableStateFlow(initialState)
        var lastDeletedId: String? = null
        override fun observeCollection(type: SmartDiscoveryCollectionType): Flow<List<MediaItemModel>> = emptyFlow()
        override fun observeCollectionCounts(): Flow<Map<SmartDiscoveryCollectionType, Int>> = emptyFlow()
        override fun observeStorageAnalytics(): Flow<StorageAnalyticsModel> = emptyFlow()
        override fun observeInsights(): Flow<List<MediaInsightCardModel>> = emptyFlow()
        override fun smartSearch(query: String, scope: SearchScopeFilter): Flow<List<SmartSearchHit>> = flowOf(emptyList())
        override suspend fun scanForDuplicates() {}
        override fun cancelDuplicateScan() {}
        override suspend fun deleteDuplicateItem(item: MediaItemModel): Result<Unit> {
            lastDeletedId = item.id
            return Result.success(Unit)
        }
    }

    private class StubPlayerController : PlayerController {
        override val playbackState: StateFlow<PlaybackState> = MutableStateFlow(PlaybackState())
        override val player: StateFlow<Player?> = MutableStateFlow(null)
        override fun playMedia(item: MediaItemModel, queue: List<MediaItemModel>) {}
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
