package com.example

import com.example.data.repository.LiveMatchChannelRepository
import com.example.data.repository.LiveNewsBroadcastRepository
import com.example.data.repository.PublicLiveTvPlaylistParser
import com.example.data.repository.PublishedMovieRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PublicLiveTvPlaylistParserTest {

    @Test
    fun `parses valid https Ugandan M3U channels and filters insecure or webpage links`() {
        val sampleM3u = """
            #EXTM3U
            #EXTINF:-1 tvg-id="BukeddeTV1.ug" group-title="General",Bukedde TV 1 (720p)
            https://stream.hydeinnovations.com/bukedde1flussonic/index.m3u8
            #EXTINF:-1 tvg-id="TVWest.ug" group-title="General",TV West (1080p) [Not 24/7]
            https://tvwest.co.ug/
            #EXTINF:-1 tvg-id="NBS.ug" group-title="News",NBS TV (540p)
            http://insecure.example.com/nbstv/playlist.m3u8
            #EXTINF:-1 tvg-id="SaltTV.ug" group-title="Religious",Salt TV (720p) [Not 24/7]
            https://cdn.example.org/hls/salttv/playlist.m3u8
            #EXTINF:-1 tvg-id="SaltTVDuplicate.ug" group-title="Religious",Salt TV (720p)
            https://cdn.example.org/hls/salttv/playlist.m3u8
        """.trimIndent()

        val channels = PublicLiveTvPlaylistParser.parseM3uPlaylist(sampleM3u)

        assertEquals(2, channels.size)
        assertEquals("Bukedde TV 1", channels[0].broadcasterName)
        assertEquals("720p Live", channels[0].qualityLabel)
        assertEquals("Uganda Free-to-Air • General", channels[0].category)
        assertTrue(channels[0].id.startsWith("ug_iptv_"))

        assertEquals("Salt TV", channels[1].broadcasterName)
        assertTrue(channels[1].description.contains("Not 24/7"))
    }

    @Test
    fun `validates playable https stream urls strictly`() {
        assertTrue(PublicLiveTvPlaylistParser.isPlayableHttpsStreamUrl("https://stream.hydeinnovations.com/bukedde1flussonic/index.m3u8"))
        assertTrue(PublicLiveTvPlaylistParser.isPlayableHttpsStreamUrl("https://readymedia.moderntv.cloud:8092/distribute/readymedia/NBSTV_stream_qb/5-20-hls/live.m3u8"))
        assertFalse(PublicLiveTvPlaylistParser.isPlayableHttpsStreamUrl("http://stream.hydeinnovations.com/bukedde1flussonic/index.m3u8"))
        assertFalse(PublicLiveTvPlaylistParser.isPlayableHttpsStreamUrl("https://tvwest.co.ug/"))
        assertFalse(PublicLiveTvPlaylistParser.isPlayableHttpsStreamUrl("https://example.com/watch.html"))
    }

    @Test
    fun `merges remote synced Ugandan and international broadcasts without duplicates`() {
        val synced = PublicLiveTvPlaylistParser.parseM3uPlaylist(
            """
            #EXTM3U
            #EXTINF:-1 tvg-id="NTVUganda.ug" group-title="News",NTV Uganda (720p)
            https://uvotv-aniview.global.ssl.fastly.net/hls/live/2119694/ntvuganda/playlist.m3u8
            #EXTINF:-1 tvg-id="GalaxyTV.ug" group-title="Entertainment",Galaxy TV (720p)
            https://cdn.example.org/hls/galaxytv/master.m3u8
            #EXTINF:-1 tvg-id="BBSTV.ug" group-title="Luganda",BBS TV (720p)
            https://cdn.example.org/hls/bbstv/master.m3u8
            """.trimIndent()
        )

        val merged = LiveNewsBroadcastRepository.mergeBroadcastLists(
            remoteBroadcasts = emptyList(),
            syncedUgandaBroadcasts = synced
        )

        assertTrue(merged.any { it.broadcasterName == "KBS TV" })
        assertTrue(merged.any { it.broadcasterName == "Spark TV" })
        assertTrue(merged.any { it.broadcasterName == "UBC TV Uganda" })
        assertTrue(merged.any { it.broadcasterName == "NTV Uganda" })
        assertTrue(merged.any { it.broadcasterName == "Salt TV" })
        assertTrue(merged.any { it.broadcasterName == "Channel 44" })
        assertTrue(merged.any { it.broadcasterName == "Top TV" })
        assertTrue(merged.any { it.broadcasterName == "Salaam TV" })
        assertTrue(merged.any { it.broadcasterName == "TV West" })
        assertTrue(merged.any { it.broadcasterName == "TV East" })
        assertTrue(merged.any { it.broadcasterName == "Galaxy TV" })
        assertTrue(merged.any { it.broadcasterName == "BBS TV" })
        assertTrue(merged.any { it.broadcasterName == "Wan Luo TV" })
        assertTrue(merged.any { it.broadcasterName == "KRC TV" })
        assertTrue(merged.any { it.broadcasterName == "Rest TV" })
        assertTrue(merged.any { it.broadcasterName == "BBC News" })
        assertTrue(merged.any { it.broadcasterName == "Al Jazeera" })
        assertTrue(merged.any { it.broadcasterName == "CGTN English" })
        assertTrue(merged.any { it.broadcasterName == "FIFA+" })
        assertEquals(1, merged.count { it.broadcasterName == "NTV Uganda" })
        assertTrue(
            LiveNewsBroadcastRepository.getFallbackUrls(
                broadcastId = "ug_nbs_tv",
                titleOrName = "NBS TV Uganda",
                currentStreamUrl = "https://uvotv-aniview.global.ssl.fastly.net/hls/live/2119694/nbs/playlist.m3u8"
            ).isNotEmpty()
        )
        assertTrue(
            LiveNewsBroadcastRepository.getFallbackUrls(
                broadcastId = "ug_kbs_tv",
                titleOrName = "KBS TV",
                currentStreamUrl = "https://broken.example.org/kbs.m3u8"
            ).contains("https://kbstv.co.ug/live/abr/master.m3u8")
        )

        val kbs = merged.first { it.broadcasterName == "KBS TV" }
        val spark = merged.first { it.broadcasterName == "Spark TV" }
        val k24 = merged.first { it.broadcasterName == "K24 Kenya" }
        val fifa = merged.first { it.broadcasterName == "FIFA+" }
        assertTrue(LiveNewsBroadcastRepository.isUgandaBroadcast(kbs))
        assertTrue(LiveNewsBroadcastRepository.isUgandaBroadcast(spark))
        assertFalse(LiveNewsBroadcastRepository.isUgandaBroadcast(k24))
        assertTrue(LiveNewsBroadcastRepository.isAfricanRegionBroadcast(k24))
        assertFalse(LiveNewsBroadcastRepository.isUgandaBroadcast(fifa))
        assertTrue(LiveNewsBroadcastRepository.isSportsOrEntertainmentBroadcast(fifa))
    }

    @Test
    fun `supports custom publisherId in M3U parsing`() {
        val sampleM3u = """
            #EXTM3U
            #EXTINF:-1 tvg-id="K24.ke" group-title="News",K24 Kenya
            https://livecdn.premiumfree.tv/afxpstr/K24Backup/index.m3u8
        """.trimIndent()

        val channels = PublicLiveTvPlaylistParser.parseM3uPlaylist(
            rawM3u = sampleM3u,
            countryLabel = "Kenya Free-to-Air",
            idPrefix = "ea_iptv_",
            publisherId = "system_public_eastafrica"
        )
        assertEquals(1, channels.size)
        assertEquals("system_public_eastafrica", channels[0].publisherId)
        assertTrue(channels[0].id.startsWith("ea_iptv_"))
        assertFalse(LiveNewsBroadcastRepository.isUgandaBroadcast(channels[0]))
        assertTrue(LiveNewsBroadcastRepository.isAfricanRegionBroadcast(channels[0]))
    }

    @Test
    fun `identifies bootstrapped owner email and Ugandan sports channels`() {
        assertTrue(PublishedMovieRepository.isBootstrappedOwnerEmail("ssakalivingstone25@gmail.com"))
        assertTrue(PublishedMovieRepository.isBootstrappedOwnerEmail("  SSAKALIVINGSTONE25@GMAIL.COM "))
        assertFalse(PublishedMovieRepository.isBootstrappedOwnerEmail("viewer@gmail.com"))
        assertFalse(PublishedMovieRepository.isBootstrappedOwnerEmail(null))

        val sports = LiveMatchChannelRepository.DEFAULT_SPORTS_CHANNELS
        assertTrue(sports.any { LiveMatchChannelRepository.isUgandaSportsChannel(it) })
        assertTrue(sports.any { !LiveMatchChannelRepository.isUgandaSportsChannel(it) })
        assertTrue(sports.any { it.matchTitle.contains("KBS TV", ignoreCase = true) })
        assertTrue(sports.any { it.matchTitle.contains("Spark TV", ignoreCase = true) })
        assertTrue(sports.any { it.matchTitle.contains("FIFA+", ignoreCase = true) })
        assertTrue(sports.any { it.matchTitle.contains("Salt TV", ignoreCase = true) })
        assertTrue(sports.any { it.matchTitle.contains("Bukedde TV 2", ignoreCase = true) })
    }
}
