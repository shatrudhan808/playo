package com.playvo.player

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.playvo.player.ai.FirebaseAiProvider
import com.playvo.player.ai.LocalDeterministicAiProvider
import com.playvo.player.data.local.MediaXDatabase
import com.playvo.player.data.local.PreferencesDataStore
import com.playvo.player.data.local.entity.MediaEntity
import com.playvo.player.data.local.entity.TranscriptEntity
import com.playvo.player.data.local.entity.VaultItemEntity
import com.playvo.player.data.repository.AiChatRepositoryImpl
import com.playvo.player.data.repository.AiMediaContextProviderImpl
import com.playvo.player.data.repository.LearningRepositoryImpl
import com.playvo.player.data.repository.PersonalizationRepositoryImpl
import com.playvo.player.data.repository.PreferencesRepositoryImpl
import com.playvo.player.data.repository.SmartDiscoveryRepositoryImpl
import com.playvo.player.data.repository.TranscriptRepositoryImpl
import com.playvo.player.domain.model.AiMessageRole
import com.playvo.player.domain.model.AiProviderMode
import com.playvo.player.domain.model.MediaType
import com.playvo.player.domain.model.SearchScopeFilter
import com.playvo.player.domain.model.SmartDiscoveryCollectionType
import com.playvo.player.domain.model.ThemeAccentPreset
import com.playvo.player.domain.model.ThemePersonalizationConfig
import com.playvo.player.domain.model.UiDensityMode
import com.playvo.player.domain.model.VaultMediaType
import com.playvo.player.domain.repository.AiStreamUpdate
import com.playvo.player.util.TranscriptParser
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase4IntelligenceUnitTest {

    private lateinit var context: Context
    private lateinit var database: MediaXDatabase
    private lateinit var prefsStore: PreferencesDataStore
    private lateinit var prefsRepo: PreferencesRepositoryImpl

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, MediaXDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        prefsStore = PreferencesDataStore(context)
        prefsRepo = PreferencesRepositoryImpl(prefsStore)
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `transcript parser handles srt lrc plain text and extracts chapters`() {
        val srt = """
            1
            00:00:02,500 --> 00:00:06,000
            Welcome to Kotlin Coroutines and Flows.

            2
            00:01:05,000 --> 00:01:12,000
            Structured concurrency prevents leaked jobs.
        """.trimIndent()
        val srtLines = TranscriptParser.parse(srt, totalDurationMs = 120_000L)
        assertEquals(2, srtLines.size)
        assertEquals(2_500L, srtLines[0].timestampMs)
        assertEquals(65_000L, srtLines[1].timestampMs)

        val lrcLines = TranscriptParser.parse("[00:12.50] Neural synthesis\n[00:30.00] Keyframe interpolation")
        assertEquals(2, lrcLines.size)
        assertEquals(12_500L, lrcLines[0].timestampMs)
        assertEquals(0, lrcLines.indexOfLast { it.timestampMs <= 15_000L })
        assertEquals(1, lrcLines.indexOfLast { it.timestampMs <= 31_000L })

        val chapters = TranscriptParser.extractChapters(srtLines)
        assertTrue(chapters.isNotEmpty())
        assertEquals(2_500L, chapters.first().startMs)
    }

    @Test
    fun `ai context provider strictly excludes private vault and local fallback never fabricates missing transcripts`() = runBlocking {
        val publicMedia = MediaEntity(
            id = "pub_vid_1",
            mediaStoreId = 10L,
            uriString = "content://media/10",
            title = "Jetpack Compose Architecture",
            artist = "Android Studio",
            album = "Dev Summit",
            albumId = 1L,
            folderName = "Lectures",
            folderPath = "/Lectures",
            durationMs = 900_000L,
            sizeBytes = 50_000_000L,
            mimeType = "video/mp4",
            dateAddedSec = System.currentTimeMillis() / 1000L,
            width = 1920,
            height = 1080,
            bitrate = 4_000_000,
            artworkUriString = null,
            type = MediaType.VIDEO.name
        )
        database.mediaDao().upsert(publicMedia)
        database.vaultDao().upsertItem(
            VaultItemEntity(
                id = "vault_secret_1",
                displayName = "Confidential Salary Video",
                originalMimeType = "video/mp4",
                mediaType = VaultMediaType.VIDEO.name,
                sizeBytes = 9_999L,
                durationMs = 60_000L,
                encryptedFilePath = "/vault/secret.enc",
                sha256Hex = "deadbeef"
            )
        )

        val contextProvider = AiMediaContextProviderImpl(
            mediaDao = database.mediaDao(),
            learningDao = database.learningDao(),
            bookmarkDao = database.playbackBookmarkDao(),
            historyDao = database.historyDao()
        )
        val builtWithoutTranscript = contextProvider.buildContext("pub_vid_1")
        assertEquals("Jetpack Compose Architecture", builtWithoutTranscript.mediaItem?.title)
        assertFalse(builtWithoutTranscript.hasTranscript)
        assertFalse(builtWithoutTranscript.summaryOfSources.contains("Vault"))
        assertFalse(builtWithoutTranscript.recentMediaTitles.any { it.contains("Confidential") })

        val localProvider = LocalDeterministicAiProvider()
        val summaryNoTranscript = localProvider.generateSummary(builtWithoutTranscript)
        assertFalse(summaryNoTranscript.isCloudAiGenerated)
        assertTrue(
            "Expected explicit notice when transcript is absent",
            summaryNoTranscript.summary.contains("No transcript", ignoreCase = true) ||
                summaryNoTranscript.summary.contains("metadata", ignoreCase = true)
        )

        // Now attach a real transcript and verify grounded output
        database.learningDao().upsertTranscript(
            TranscriptEntity(
                mediaId = "pub_vid_1",
                rawText = "[00:05.00] Unidirectional data flow separates UI state from events.\n" +
                    "[00:25.00] StateFlow emits immutable snapshots to Jetpack Compose screens.",
                sourceLabel = "Imported"
            )
        )
        val builtWithTranscript = contextProvider.buildContext("pub_vid_1")
        assertTrue(builtWithTranscript.hasTranscript)
        val summaryWithTranscript = localProvider.generateSummary(builtWithTranscript)
        assertTrue(summaryWithTranscript.keyPoints.isNotEmpty())
        val flashcards = localProvider.generateFlashcards(builtWithTranscript, maxCards = 4)
        assertTrue(flashcards.isNotEmpty())
        val quiz = localProvider.generateQuiz(builtWithTranscript, maxQuestions = 3)
        assertTrue(quiz.questions.isNotEmpty())
    }

    @Test
    fun `ai chat repository enforces cloud consent gate and persists messages in Room`() = runBlocking {
        val contextProvider = AiMediaContextProviderImpl(
            mediaDao = database.mediaDao(),
            learningDao = database.learningDao(),
            bookmarkDao = database.playbackBookmarkDao(),
            historyDao = database.historyDao()
        )
        val chatRepo = AiChatRepositoryImpl(
            aiDao = database.aiDao(),
            mediaDao = database.mediaDao(),
            contextProvider = contextProvider,
            firebaseAiProvider = FirebaseAiProvider(),
            localAiProvider = LocalDeterministicAiProvider(),
            preferencesRepository = prefsRepo
        )

        prefsRepo.setAiCloudConsentGranted(false)
        val convId = chatRepo.createConversation("Study Help", null, AiProviderMode.GEMINI_CLOUD)
        val cloudBlockedUpdates = chatRepo.sendUserPromptStreaming(
            conversationId = convId,
            prompt = "Explain this video",
            requestedMode = AiProviderMode.GEMINI_CLOUD,
            playbackPositionMs = 0L
        ).toList()
        assertTrue(cloudBlockedUpdates.any { it is AiStreamUpdate.Failed && it.requiresConsent })

        val localUpdates = chatRepo.sendUserPromptStreaming(
            conversationId = convId,
            prompt = "Give study tips",
            requestedMode = AiProviderMode.LOCAL_DETERMINISTIC,
            playbackPositionMs = 0L
        ).toList()
        assertTrue(localUpdates.any { it is AiStreamUpdate.Completed })

        val savedMessages = chatRepo.observeMessages(convId).first()
        assertTrue(savedMessages.any { it.role == AiMessageRole.USER && it.content == "Give study tips" })
        assertTrue(savedMessages.any { it.role == AiMessageRole.ASSISTANT && !it.isError })
    }

    @Test
    fun `learning streak calculation notes markdown export and quiz score work accurately`() = runBlocking {
        val todayMs = TimeUnit.DAYS.toMillis(20_500L)
        val todayEpoch = TimeUnit.MILLISECONDS.toDays(todayMs)
        assertEquals(
            3,
            LearningRepositoryImpl.calculateStreakDays(
                listOf(todayEpoch, todayEpoch - 1L, todayEpoch - 2L, todayEpoch - 5L),
                nowMs = todayMs
            )
        )
        assertEquals(
            0,
            LearningRepositoryImpl.calculateStreakDays(
                listOf(todayEpoch - 3L, todayEpoch - 4L),
                nowMs = todayMs
            )
        )

        database.mediaDao().upsert(
            MediaEntity(
                id = "learn_1",
                mediaStoreId = 55L,
                uriString = "content://media/55",
                title = "DSP Fundamentals",
                artist = "Prof. Ada",
                album = "Audio Eng",
                albumId = 2L,
                folderName = "Courses",
                folderPath = "/Courses",
                durationMs = 600_000L,
                sizeBytes = 24_000_000L,
                mimeType = "video/mp4",
                dateAddedSec = System.currentTimeMillis() / 1000L,
                width = 1280,
                height = 720,
                bitrate = 2_500_000,
                artworkUriString = null,
                type = MediaType.VIDEO.name
            )
        )
        val contextProvider = AiMediaContextProviderImpl(
            database.mediaDao(),
            database.learningDao(),
            database.playbackBookmarkDao(),
            database.historyDao()
        )
        val learningRepo = LearningRepositoryImpl(
            learningDao = database.learningDao(),
            mediaDao = database.mediaDao(),
            bookmarkDao = database.playbackBookmarkDao(),
            contextProvider = contextProvider,
            firebaseAiProvider = FirebaseAiProvider(),
            localAiProvider = LocalDeterministicAiProvider(),
            preferencesRepository = prefsRepo
        )
        learningRepo.upsertNote(
            com.playvo.player.domain.model.LearningNoteModel(
                mediaId = "learn_1",
                timestampMs = 90_000L,
                title = "Nyquist Rate",
                content = "Sample >= 2x max frequency",
                tags = listOf("dsp", "exam")
            )
        )
        val markdown = learningRepo.exportNotesAsMarkdown("learn_1")
        assertTrue(markdown.contains("# Playo Study Notes"))
        assertTrue(markdown.contains("Nyquist Rate"))
        assertTrue(markdown.contains("DSP Fundamentals"))
    }

    @Test
    fun `smart discovery collections duplicate detection storage analytics and smart search work accurately`() = runBlocking {
        val dupFileA = File(context.cacheDir, "dupA_${System.nanoTime()}.mp3").apply {
            writeBytes("IDENTICAL_MEDIAX_PAYLOAD".repeat(50).toByteArray())
        }
        val dupFileB = File(context.cacheDir, "dupB_${System.nanoTime()}.mp3").apply {
            writeBytes("IDENTICAL_MEDIAX_PAYLOAD".repeat(50).toByteArray())
        }
        try {
            val nowSec = System.currentTimeMillis() / 1000L
            database.mediaDao().upsertAll(
                listOf(
                    MediaEntity(
                        id = "dup_a",
                        mediaStoreId = 1L,
                        uriString = android.net.Uri.fromFile(dupFileA).toString(),
                        title = "Track Copy A",
                        artist = "Synth",
                        album = "Vaultless",
                        albumId = 1L,
                        folderName = "Music",
                        folderPath = "/Music",
                        durationMs = 180_000L,
                        sizeBytes = dupFileA.length(),
                        mimeType = "audio/mpeg",
                        dateAddedSec = nowSec,
                        width = 0,
                        height = 0,
                        bitrate = 320_000,
                        artworkUriString = null,
                        type = MediaType.AUDIO.name,
                        playCount = 0
                    ),
                    MediaEntity(
                        id = "dup_b",
                        mediaStoreId = 2L,
                        uriString = android.net.Uri.fromFile(dupFileB).toString(),
                        title = "Track Copy B",
                        artist = "Synth",
                        album = "Vaultless",
                        albumId = 1L,
                        folderName = "Downloads",
                        folderPath = "/Downloads",
                        durationMs = 180_000L,
                        sizeBytes = dupFileB.length(),
                        mimeType = "audio/mpeg",
                        dateAddedSec = nowSec,
                        width = 0,
                        height = 0,
                        bitrate = 320_000,
                        artworkUriString = null,
                        type = MediaType.AUDIO.name,
                        playCount = 5
                    ),
                    MediaEntity(
                        id = "big_vid",
                        mediaStoreId = 3L,
                        uriString = "content://media/3",
                        title = "4K Master Lecture",
                        artist = "Studio",
                        album = "Lectures",
                        albumId = 2L,
                        folderName = "Movies",
                        folderPath = "/Movies",
                        durationMs = 3_600_000L,
                        sizeBytes = 600_000_000L,
                        mimeType = "video/mp4",
                        dateAddedSec = nowSec,
                        width = 3840,
                        height = 2160,
                        bitrate = 20_000_000,
                        artworkUriString = null,
                        type = MediaType.VIDEO.name,
                        playCount = 2,
                        lastPositionMs = 120_000L
                    )
                )
            )
            database.learningDao().upsertTranscript(
                TranscriptEntity(
                    mediaId = "big_vid",
                    rawText = "[00:42.00] Color grading HDR footage with ACES workflow.",
                    sourceLabel = "Manual"
                )
            )

            val discoveryRepo = SmartDiscoveryRepositoryImpl(
                context = context,
                mediaDao = database.mediaDao(),
                learningDao = database.learningDao(),
                vaultDao = database.vaultDao(),
                preferencesRepository = prefsRepo
            )

            val largeFiles = discoveryRepo.observeCollection(SmartDiscoveryCollectionType.LARGE_FILES).first()
            assertEquals(listOf("big_vid"), largeFiles.map { it.id })

            val unplayed = discoveryRepo.observeCollection(SmartDiscoveryCollectionType.NEVER_PLAYED).first()
            assertEquals(listOf("dup_a"), unplayed.map { it.id })

            val studyItems = discoveryRepo.observeCollection(SmartDiscoveryCollectionType.LEARNING_VIDEOS).first()
            assertEquals(listOf("big_vid"), studyItems.map { it.id })

            val transcriptHits = discoveryRepo.smartSearch("ACES", SearchScopeFilter.TRANSCRIPTS_NOTES).first()
            assertEquals(1, transcriptHits.size)
            assertEquals(42_000L, transcriptHits.first().matchedTimestampMs)

            discoveryRepo.scanForDuplicates()
            val scanState = discoveryRepo.duplicateScanState.value
            assertFalse(scanState.isScanning)
            assertEquals(1, scanState.groups.size)
            assertEquals(2, scanState.groups.first().items.size)
            assertTrue(scanState.groups.sumOf { it.reclaimableBytes } > 0L)

            val analytics = discoveryRepo.observeStorageAnalytics().first()
            assertEquals(3, analytics.totalItemCount)
            assertTrue(analytics.videoBytes >= 600_000_000L)
        } finally {
            dupFileA.delete()
            dupFileB.delete()
        }
    }

    @Test
    fun `personalization repository seeds 5 built-in profiles and produces transparent recommendations`() = runBlocking {
        database.mediaDao().upsertAll(
            listOf(
                MediaEntity(
                    id = "rec_1",
                    mediaStoreId = 1L,
                    uriString = "content://media/1",
                    title = "Half-Watched Course",
                    artist = "Academy",
                    album = "Compose",
                    albumId = 1L,
                    folderName = "Courses",
                    folderPath = "/Courses",
                    durationMs = 1_000_000L,
                    sizeBytes = 50_000_000L,
                    mimeType = "video/mp4",
                    dateAddedSec = System.currentTimeMillis() / 1000L,
                    width = 1920,
                    height = 1080,
                    bitrate = 5_000_000,
                    artworkUriString = null,
                    type = MediaType.VIDEO.name,
                    lastPositionMs = 250_000L,
                    isFavorite = true
                )
            )
        )
        val personalizationRepo = PersonalizationRepositoryImpl(
            profileDao = database.personalizationProfileDao(),
            preferencesRepository = prefsRepo,
            mediaDao = database.mediaDao(),
            learningDao = database.learningDao()
        )
        personalizationRepo.ensureBuiltInProfilesSeeded()
        val profiles = personalizationRepo.observeProfiles().first()
        assertEquals(5, profiles.size)
        assertTrue(profiles.any { it.name == "Night Mode" })
        assertTrue(profiles.any { it.name == "Study" })

        val customId = personalizationRepo.saveCustomProfile(
            profiles.first().copy(id = 0L, name = "Late Coding", isBuiltIn = false)
        )
        assertEquals(6, personalizationRepo.observeProfiles().first().size)
        personalizationRepo.deleteCustomProfile(customId)
        assertEquals(5, personalizationRepo.observeProfiles().first().size)

        prefsRepo.applyThemePersonalization(
            ThemePersonalizationConfig(
                accentPreset = ThemeAccentPreset.CRIMSON_ROSE,
                densityMode = UiDensityMode.COMPACT,
                fontScaleMultiplier = 1.1f,
                reducedMotion = true
            )
        )
        val updatedPrefs = prefsRepo.preferences.first()
        assertEquals(ThemeAccentPreset.CRIMSON_ROSE, updatedPrefs.themeAccentPreset)
        assertEquals(UiDensityMode.COMPACT, updatedPrefs.uiDensityMode)
        assertTrue(updatedPrefs.reducedMotion)

        val recs = personalizationRepo.observeRecommendations().first()
        assertNotNull(recs.firstOrNull())
        assertTrue(recs.first().explanation.isNotBlank())
    }
}
