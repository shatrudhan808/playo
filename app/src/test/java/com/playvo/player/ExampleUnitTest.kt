package com.playvo.player

import com.playvo.player.util.MediaFormatters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun `formatDuration formats minutes and hours accurately`() {
        assertEquals("0:00", MediaFormatters.formatDuration(0L))
        assertEquals("0:45", MediaFormatters.formatDuration(45_000L))
        assertEquals("3:05", MediaFormatters.formatDuration(185_000L))
        assertEquals("1:02:09", MediaFormatters.formatDuration(3_729_000L))
    }

    @Test
    fun `formatFileSize formats KB MB and GB`() {
        assertEquals("0 B", MediaFormatters.formatFileSize(0L))
        assertEquals("512 B", MediaFormatters.formatFileSize(512L))
        assertEquals("1.5 MB", MediaFormatters.formatFileSize(1_572_864L))
    }

    @Test
    fun `resolutionBadge classifies 4K 1080p HD and SD`() {
        assertEquals("4K", MediaFormatters.resolutionBadge(3840, 2160))
        assertEquals("1080p", MediaFormatters.resolutionBadge(1920, 1080))
        assertEquals("HD", MediaFormatters.resolutionBadge(1280, 720))
        assertEquals("SD", MediaFormatters.resolutionBadge(640, 480))
        assertNull(MediaFormatters.resolutionBadge(0, 0))
    }
}
