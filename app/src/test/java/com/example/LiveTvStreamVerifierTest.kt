package com.example

import com.example.data.repository.LiveTvStreamVerifier
import com.example.model.LiveNewsBroadcast
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveTvStreamVerifierTest {

    @Test
    fun `evaluates HLS and DASH manifests while rejecting HTML error pages`() {
        assertTrue(
            LiveTvStreamVerifier.evaluatePlaylistPayload(
                url = "https://cdn.example.org/nbs/playlist.m3u8",
                contentType = "application/vnd.apple.mpegurl",
                bodySnippet = "#EXTM3U\n#EXT-X-VERSION:3\n#EXT-X-STREAM-INF:BANDWIDTH=1200000"
            )
        )
        assertTrue(
            LiveTvStreamVerifier.evaluatePlaylistPayload(
                url = "https://cdn.example.org/manifest.mpd",
                contentType = "application/dash+xml",
                bodySnippet = "<?xml version=\"1.0\"?><MPD xmlns=\"urn:mpeg:dash:schema:mpd:2011\">"
            )
        )
        assertFalse(
            LiveTvStreamVerifier.evaluatePlaylistPayload(
                url = "https://cdn.example.org/broken/playlist.m3u8",
                contentType = "text/html; charset=utf-8",
                bodySnippet = "<!DOCTYPE html><html><title>404 Not Found</title></html>"
            )
        )
    }

    @Test
    fun `swaps broken primary URL for working backup and removes unreachable TV channels when online`() = runBlocking {
        val workingUrls = setOf(
            "https://backup.example.org/nbs/playlist.m3u8",
            "https://primary.example.org/ntv/playlist.m3u8"
        )
        val verifier = LiveTvStreamVerifier(
            customProbe = { url -> url in workingUrls }
        )

        val candidates = listOf(
            LiveNewsBroadcast(
                id = "ug_nbs_tv",
                title = "NBS TV",
                broadcasterName = "NBS TV Uganda",
                streamUrl = "https://dead.example.org/nbs/playlist.m3u8"
            ),
            LiveNewsBroadcast(
                id = "ug_ntv_uganda",
                title = "NTV Uganda",
                broadcasterName = "NTV Uganda",
                streamUrl = "https://primary.example.org/ntv/playlist.m3u8"
            ),
            LiveNewsBroadcast(
                id = "ug_dead_channel",
                title = "Dead Channel",
                broadcasterName = "Dead Channel",
                streamUrl = "https://dead.example.org/offline/playlist.m3u8"
            )
        )

        val verified = verifier.verifyBroadcasts(
            candidates = candidates,
            extraFallbacksProvider = { broadcast ->
                if (broadcast.id == "ug_nbs_tv") {
                    listOf("https://backup.example.org/nbs/playlist.m3u8")
                } else {
                    emptyList()
                }
            }
        )

        assertEquals(2, verified.size)
        assertEquals("https://backup.example.org/nbs/playlist.m3u8", verified[0].streamUrl)
        assertEquals("https://primary.example.org/ntv/playlist.m3u8", verified[1].streamUrl)
        assertFalse(verified.any { it.id == "ug_dead_channel" })
    }

    @Test
    fun `preserves fallback channel list when completely offline`() = runBlocking {
        val offlineVerifier = LiveTvStreamVerifier(customProbe = { false })
        val candidates = listOf(
            LiveNewsBroadcast(
                id = "ug_ubc_tv",
                title = "UBC TV",
                broadcasterName = "UBC TV Uganda",
                streamUrl = "https://uvotv-aniview.global.ssl.fastly.net/hls/live/2119694/ubc/playlist.m3u8"
            )
        )

        val result = offlineVerifier.verifyBroadcasts(
            candidates = candidates,
            extraFallbacksProvider = { emptyList() }
        )

        assertEquals(1, result.size)
        assertEquals("ug_ubc_tv", result[0].id)
    }
}
