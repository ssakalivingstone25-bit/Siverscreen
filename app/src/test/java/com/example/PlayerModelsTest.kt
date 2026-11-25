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

        assertEquals("00:00", formatMediaTimestamp(0L))
        assertEquals("00:00", formatMediaTimestamp(-500L))
        assertEquals("00:45", formatMediaTimestamp(45_000L))
        assertEquals("12:08", formatMediaTimestamp(728_000L))
        assertEquals("1:36:05", formatMediaTimestamp(5_765_000L))
    }

    @Test
    fun `cycles video quality presets with valid resolution constraints`() {
        assertEquals(VideoQualityPreset.HIGH_1080P, VideoQualityPreset.AUTO_HD.next())
        assertEquals(VideoQualityPreset.HD_720P, VideoQualityPreset.HIGH_1080P.next())
        assertEquals(VideoQualityPreset.SD_480P, VideoQualityPreset.HD_720P.next())
        assertEquals(VideoQualityPreset.AUTO_HD, VideoQualityPreset.SD_480P.next())

        assertTrue(VideoQualityPreset.HIGH_1080P.preferHighestBitrate)
        assertFalse(VideoQualityPreset.SD_480P.preferHighestBitrate)
        assertEquals(1920, VideoQualityPreset.HIGH_1080P.maxWidth)
        assertEquals(1080, VideoQualityPreset.HIGH_1080P.maxHeight)
        assertEquals(720, VideoQualityPreset.HD_720P.maxHeight)
        assertEquals(480, VideoQualityPreset.SD_480P.maxHeight)
    }
}
