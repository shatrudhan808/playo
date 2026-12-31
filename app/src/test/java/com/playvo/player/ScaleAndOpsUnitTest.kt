package com.playvo.player

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.playvo.player.ai.AiProviderException
import com.playvo.player.ai.AiUsageGuard
import com.playvo.player.core.ops.AppTelemetry
import com.playvo.player.core.ops.DevicePerformanceProfile
import com.playvo.player.core.ops.RemoteFeatureFlags
import com.playvo.player.data.local.MediaXDatabase
import com.playvo.player.data.local.entity.MediaEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ScaleAndOpsUnitTest {

    @Test
    fun appTelemetry_sanitizesPathsEmailsAndTokens_andBoundsBuffer() {
        val telemetry = AppTelemetry()
        telemetry.logEvent(
            "test_error",
            mapOf("detail" to "user@example.com /storage/emulated/0/Music/secret.mp3 content://media/123 token=abcdef123456")
        )
        val snap = telemetry.snapshotRecords()
        assertEquals(1, snap.size)
        val detail = snap.first().detail
        assertFalse(detail.contains("user@example.com"))
        assertFalse(detail.contains("/storage/emulated/0/Music/secret.mp3"))
        assertFalse(detail.contains("content://media/123"))
        assertFalse(detail.contains("abcdef123456"))

        // Verify ring buffer cap (80)
        repeat(120) { idx -> telemetry.logEvent("ev_$idx") }
        assertEquals(80, telemetry.snapshotRecords().size)
    }

    @Test
    fun remoteFeatureFlags_appliesValuesAndClampsBounds() {
        val flags = RemoteFeatureFlags()
        flags.applyRemoteValues(
            mapOf(
                "ai_cloud_enabled" to "false",
                "ai_daily_quota" to "99999",
                "max_sync_page_size" to "5",
                "ads_enabled" to "true"
            )
        )
        val current = flags.current
        assertFalse(current.aiCloudEnabled)
        assertEquals(500, current.aiDailyQuota)
        assertEquals(25, current.maxSyncPageSize)
        assertTrue(current.adsEnabled)
    }

    @Test
    fun aiUsageGuard_enforcesKillSwitchQuotaAndCache() {
        val flags = RemoteFeatureFlags()
        flags.update { it.copy(aiCloudEnabled = true, aiDailyQuota = 2) }
        val guard = AiUsageGuard(flags, AppTelemetry())

        guard.ensureAllowed("chat")
        guard.ensureAllowed("summary")
        assertEquals(0, guard.remainingToday())

        try {
            guard.ensureAllowed("chat")
            fail("Expected quota exception")
        } catch (e: AiProviderException) {
            assertTrue(e.message.orEmpty().contains("Daily AI limit"))
        }

        // Cache hit works independently of quota
        guard.putCached("summary", "prompt_1", "{\"ok\":true}")
        assertEquals("{\"ok\":true}", guard.getCached("summary", "prompt_1"))
        assertNull(guard.getCached("summary", "prompt_2"))

        // Kill switch blocks calls
        flags.update { it.copy(aiCloudEnabled = false, aiDailyQuota = 100) }
        try {
            guard.ensureAllowed("chat")
            fail("Expected kill-switch exception")
        } catch (e: AiProviderException) {
            assertTrue(e.message.orEmpty().contains("temporarily paused"))
        }
    }

    @Test
    fun devicePerformanceProfile_returnsValidCacheBudgets() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val profile = DevicePerformanceProfile.detect(ctx)
        assertTrue(profile.coilMemoryCachePercent in 0.1..0.25)
        assertTrue(profile.coilDiskCacheBytes >= 32L * 1024L * 1024L)
        assertTrue(profile.tierLabel in setOf("LOW_RAM", "STANDARD", "HIGH"))
    }

    @Test
    fun roomScaleQueries_ftsSearchSqlSummariesBatchFavoritesAndDeltaSyncWork() = runTest {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(ctx, MediaXDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val dao = db.mediaDao()
            // Insert >1,050 items to verify chunked batch upsert & delete never hit SQLite bind limits.
            val items = (1..1050).map { i ->
                MediaEntity(
                    id = "audio_$i",
                    mediaStoreId = i.toLong(),
                    uriString = "content://media/external/audio/$i",
                    title = if (i == 42) "Interstellar Symphony" else "Track $i",
                    artist = if (i <= 500) "Artist Alpha" else "Artist Beta",
                    album = "Album ${i % 5}",
                    albumId = (i % 5).toLong(),
                    folderName = if (i <= 10) "Hidden" else "Music",
                    folderPath = if (i <= 10) "/sdcard/Hidden" else "/sdcard/Music",
                    durationMs = 180_000L,
                    sizeBytes = 5_000_000L,
                    mimeType = "audio/mpeg",
                    dateAddedSec = i.toLong(),
                    width = 0,
                    height = 0,
                    bitrate = 320_000,
                    artworkUriString = null,
                    type = "AUDIO",
                    genre = if (i % 2 == 0) "Ambient" else ""
                )
            }
            dao.applyDeltaSync(toUpsert = items, toDeleteIds = emptyList())

            // Indexed URI lookup
            val found = dao.getByUriString("content://media/external/audio/42")
            assertNotNull(found)
            assertEquals("Interstellar Symphony", found?.title)

            // FTS4 prefix search
            val ftsHits = dao.searchMediaFts("Interstell*").first()
            assertEquals(1, ftsHits.size)
            assertEquals("audio_42", ftsHits.first().id)

            // SQL GROUP BY summaries with excluded folder
            val artists = dao.observeArtistSummaries(listOf("/sdcard/Hidden"), hasExcluded = 1).first()
            assertEquals(2, artists.size)
            val alpha = artists.first { it.artist == "Artist Alpha" }
            assertEquals(490, alpha.trackCount)

            val folders = dao.observeFolderSummaries(listOf("/sdcard/Hidden"), hasExcluded = 1).first()
            assertEquals(1, folders.size)
            assertEquals("Music", folders.first().folderName)

            val genres = dao.observeGenreSummaries(emptyList(), hasExcluded = 0).first()
            assertEquals(2, genres.size)
            assertTrue(genres.any { it.genre == "Uncategorized" })

            // Batch favorite update across 600 IDs
            val favIds = (1..600).map { "audio_$it" }
            favIds.chunked(450).forEach { dao.setFavoritesForIds(it, true) }
            assertEquals(600, dao.observeFavorites().first().size)

            // Chunked delta delete of >1,000 IDs
            val deleteIds = (1..1000).map { "audio_$it" }
            dao.applyDeltaSync(toUpsert = emptyList(), toDeleteIds = deleteIds)
            assertEquals(50, dao.getAllSyncStamps().size)
        } finally {
            db.close()
        }
    }
}
