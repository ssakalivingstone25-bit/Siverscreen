package com.example

import androidx.media3.common.MimeTypes
import com.example.model.LowBandwidthAbrConfig
import com.example.model.PlayerMode
import com.example.model.VideoQualityPreset
import com.example.model.VideoResizeOption
import com.example.model.formatMediaTimestamp
import com.example.player.SilverScreenCastManager
import com.google.android.gms.cast.CastStatusCodes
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
        assertEquals(VideoQualityPreset.DATA_SAVER_360P, VideoQualityPreset.SD_480P.next())
        assertEquals(VideoQualityPreset.AUTO_HD, VideoQualityPreset.DATA_SAVER_360P.next())

        assertFalse(VideoQualityPreset.HIGH_1080P.preferHighestBitrate)
        assertFalse(VideoQualityPreset.SD_480P.preferHighestBitrate)
        assertEquals(1920, VideoQualityPreset.HIGH_1080P.maxWidth)
        assertEquals(1080, VideoQualityPreset.HIGH_1080P.maxHeight)
        assertEquals(720, VideoQualityPreset.HD_720P.maxHeight)
        assertEquals(480, VideoQualityPreset.SD_480P.maxHeight)
        assertEquals(360, VideoQualityPreset.DATA_SAVER_360P.maxHeight)
    }

    @Test
    fun `configures aggressive low-bandwidth adaptive track selection defaults`() {
        assertTrue(LowBandwidthAbrConfig.INITIAL_BITRATE_LIVE_BPS <= 500_000L)
        assertTrue(LowBandwidthAbrConfig.INITIAL_BITRATE_VOD_BPS <= 750_000L)
        assertTrue(LowBandwidthAbrConfig.MIN_DURATION_FOR_QUALITY_INCREASE_MS >= 12_000)
        assertTrue(LowBandwidthAbrConfig.MAX_DURATION_FOR_QUALITY_DECREASE_MS <= 2_500)
        assertTrue(LowBandwidthAbrConfig.BANDWIDTH_FRACTION <= 0.55f)
        assertTrue(VideoQualityPreset.AUTO_HD.maxBitrateBps <= 1_600_000)
        assertTrue(VideoQualityPreset.DATA_SAVER_360P.maxBitrateBps <= 650_000)
    }

    @Test
    fun `infers media3 cast mime types accurately for live and vod urls`() {
        assertEquals(
            MimeTypes.APPLICATION_M3U8,
            SilverScreenCastManager.inferCastMimeType("https://cdn.example.com/live/ntv.m3u8?token=abc")
        )
        assertEquals(
            MimeTypes.APPLICATION_M3U8,
            SilverScreenCastManager.inferCastMimeType("https://stream.example.com/hls/channel/index")
        )
        assertEquals(
            MimeTypes.APPLICATION_MPD,
            SilverScreenCastManager.inferCastMimeType("https://cdn.example.com/dash/manifest.mpd")
        )
        assertEquals(
            MimeTypes.VIDEO_MP4,
            SilverScreenCastManager.inferCastMimeType("https://pub-r2.dev/movies/film.mp4")
        )
    }

    @Test
    fun `validates castable http urls and formats cast error codes`() {
        assertTrue(SilverScreenCastManager.isCastableStreamUrl("https://cdn.example.com/live.m3u8"))
        assertTrue(SilverScreenCastManager.isCastableStreamUrl("http://192.168.1.10:8080/movie.mp4"))
        assertFalse(SilverScreenCastManager.isCastableStreamUrl("file:///storage/emulated/0/movie.mp4"))
        assertFalse(SilverScreenCastManager.isCastableStreamUrl("content://media/external/video/12"))
        assertFalse(SilverScreenCastManager.isCastableStreamUrl("   "))

        assertTrue(
            SilverScreenCastManager.formatCastStatusError(CastStatusCodes.NETWORK_ERROR)
                .contains("network", ignoreCase = true)
        )
        assertTrue(
            SilverScreenCastManager.formatCastStatusError(CastStatusCodes.TIMEOUT)
                .contains("timed out", ignoreCase = true)
        )
    }
}
