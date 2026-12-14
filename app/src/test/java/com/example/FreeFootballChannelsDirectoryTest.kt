package com.example

import com.example.data.repository.FreeFootballChannelsDirectory
import com.example.data.repository.LiveMatchChannelRepository
import com.example.model.LiveNewsBroadcast
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FreeFootballChannelsDirectoryTest {

    @Test
    fun `keeps verified free football and club TV streams and blocks non-football noise`() {
        val football = LiveNewsBroadcast(
            id = "fb1",
            title = "FIFA+ Football Live",
            broadcasterName = "FIFA+ Football",
            category = "Sports",
            streamUrl = "https://example.com/fifa/master.m3u8"
        )
        val clubTv = LiveNewsBroadcast(
            id = "fb2",
            title = "Real Madrid TV Live",
            broadcasterName = "Real Madrid TV",
            category = "Entertainment",
            streamUrl = "https://example.com/rmtv/master.m3u8"
        )
        val generalSport = LiveNewsBroadcast(
            id = "sp1",
            title = "SuperSport Free Live",
            broadcasterName = "Public Sport TV",
            category = "Sports",
            streamUrl = "https://example.com/sport/index.m3u8"
        )
        val geoBlocked = LiveNewsBroadcast(
            id = "b1",
            title = "Football [Geo-blocked] Live",
            broadcasterName = "Blocked Football",
            category = "Sports",
            streamUrl = "https://example.com/blocked/index.m3u8"
        )
        val poker = LiveNewsBroadcast(
            id = "b2",
            title = "World Poker Tour Live",
            broadcasterName = "Poker TV",
            category = "Sports",
            streamUrl = "https://example.com/poker/index.m3u8"
        )
        val nflOnly = LiveNewsBroadcast(
            id = "b3",
            title = "NFL Network Live",
            broadcasterName = "NFL Network",
            category = "Sports",
            streamUrl = "https://example.com/nfl/index.m3u8"
        )
        val cartoon = LiveNewsBroadcast(
            id = "b4",
            title = "Cartoon Kids Live",
            broadcasterName = "Cartoon TV",
            category = "Sports",
            streamUrl = "https://example.com/kids/index.m3u8"
        )

        assertTrue(FreeFootballChannelsDirectory.isFreePublicFootballChannel(football, fromSportsList = true))
        assertTrue(FreeFootballChannelsDirectory.isFreePublicFootballChannel(clubTv, fromSportsList = false))
        assertTrue(FreeFootballChannelsDirectory.isFreePublicFootballChannel(generalSport, fromSportsList = true))
        assertFalse(FreeFootballChannelsDirectory.isFreePublicFootballChannel(generalSport, fromSportsList = false))
        assertFalse(FreeFootballChannelsDirectory.isFreePublicFootballChannel(geoBlocked, fromSportsList = true))
        assertFalse(FreeFootballChannelsDirectory.isFreePublicFootballChannel(poker, fromSportsList = true))
        assertFalse(FreeFootballChannelsDirectory.isFreePublicFootballChannel(nflOnly, fromSportsList = true))
        assertFalse(FreeFootballChannelsDirectory.isFreePublicFootballChannel(cartoon, fromSportsList = true))
    }

    @Test
    fun `ranks explicit football channels ahead of general sports and deduplicates existing defaults`() {
        val general = LiveNewsBroadcast(
            id = "g1",
            title = "World Sport HD Live",
            broadcasterName = "World Sport HD",
            streamUrl = "https://example.com/worldsport/index.m3u8"
        )
        val football = LiveNewsBroadcast(
            id = "f1",
            title = "Gol Football 1080p Live",
            broadcasterName = "Gol Football",
            qualityLabel = "1080p Live",
            streamUrl = "https://example.com/gol/index.m3u8"
        )
        val duplicateUrl = LiveNewsBroadcast(
            id = "dup",
            title = "Duplicate Football Live",
            broadcasterName = "Duplicate Football",
            streamUrl = "https://example.com/existing/master.m3u8"
        )

        val result = FreeFootballChannelsDirectory.mergeFilterAndRank(
            remote = listOf(general, football, duplicateUrl),
            existingUrls = setOf("https://example.com/existing/master.m3u8")
        )

        assertEquals(2, result.size)
        assertEquals("f1".let { "free_fb_$it" }, result.first().id)
        assertFalse(LiveMatchChannelRepository.isCuratorBroadcast(result.first()))
        assertFalse(LiveMatchChannelRepository.isUgandaSportsChannel(result.first()))
    }
}
