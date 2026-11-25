package com.example

import com.example.model.PlayerMode
import com.example.model.VideoQualityPreset
import com.example.model.VideoResizeOption
import com.example.model.formatMediaTimestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerModelsTest {

    @Test
    fun `parses player modes safely and falls back to CINEMA`() {
        assertEquals(PlayerMode.CINEMA, PlayerMode.fromRoute("cinema"))
        assertEquals(PlayerMode.ORIGINAL, PlayerMode.fromRoute("original"))
        assertEquals(PlayerMode.LIVE_FOOTBALL, PlayerMode.fromRoute("live_football"))
        assertEquals(PlayerMode.CINEMA, PlayerMode.fromRoute("unknown"))
        assertEquals(PlayerMode.CINEMA, PlayerMode.fromRoute(null))
    }

    @Test
    fun `cycles resize modes and formats timestamps cleanly`() {
        assertEquals(VideoResizeOption.FILL, VideoResizeOption.FIT.next())
        assertEquals(VideoResizeOption.ZOOM, VideoResizeOption.FILL.next())
        assertEquals(VideoResizeOption.FIT, VideoResizeOption.ZOOM.next())

        assertEquals("0:00", formatMediaTimestamp(0L))
        assertEquals("0:00", formatMediaTimestamp(-500L))
        assertEquals("0:45", formatMediaTimestamp(45_000L))
        assertEquals("12:08", formatMediaTimestamp(728_000L))
        assertEquals("1:36:05", formatMediaTimestamp(5_765_000L))
    }

    @Test
    fun `cycles video quality presets with valid resolution constraints`() {
        assertEquals(VideoQualityPreset.FULL_HD_1080, VideoQualityPreset.AUTO_HD.next())
        assertEquals(VideoQualityPreset.HD_720, VideoQualityPreset.FULL_HD_1080.next())
        assertEquals(VideoQualityPreset.DATA_SAVER_480, VideoQualityPreset.HD_720.next())
        assertEquals(VideoQualityPreset.AUTO_HD, VideoQualityPreset.DATA_SAVER_480.next())

        assertTrue(VideoQualityPreset.FULL_HD_1080.preferHighestBitrate)
        assertFalse(VideoQualityPreset.DATA_SAVER_480.preferHighestBitrate)
        assertEquals(1920, VideoQualityPreset.FULL_HD_1080.maxWidth)
        assertEquals(1080, VideoQualityPreset.FULL_HD_1080.maxHeight)
        assertEquals(720, VideoQualityPreset.HD_720.maxHeight)
        assertEquals(480, VideoQualityPreset.DATA_SAVER_480.maxHeight)
    }
}
