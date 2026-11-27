package com.example

import com.example.data.repository.LiveRadioRepository
import com.example.data.repository.RadioStationParser
import com.example.model.RadioCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveRadioParserTest {

    @Test
    fun `parses Radio Browser Ugandan stations and filters out http, broken, or ssl_error streams`() {
        val rawJson = """
            [
              {
                "stationuuid": "ug-1",
                "name": "Galaxy FM 100.2 Kampala",
                "url_resolved": "https://stream.zeno.fm/ahtmyttw5mftv",
                "tags": "music,afrobeat,uganda",
                "country": "Uganda",
                "bitrate": 96,
                "ssl_error": 0,
                "lastcheckok": 1,
                "favicon": "https://example.com/galaxy.png"
              },
              {
                "stationuuid": "ug-2",
                "name": "Insecure HTTP Station",
                "url_resolved": "http://insecure.example.com:8000/stream",
                "tags": "news",
                "country": "Uganda",
                "bitrate": 64,
                "ssl_error": 0,
                "lastcheckok": 1
              },
              {
                "stationuuid": "ug-3",
                "name": "Broken SSL Station",
                "url_resolved": "https://broken.example.com/stream",
                "tags": "talk",
                "country": "Uganda",
                "bitrate": 64,
                "ssl_error": 1,
                "lastcheckok": 1
              },
              {
                "stationuuid": "ug-4",
                "name": "CBS 89.2 FM Buganda",
                "url_resolved": "https://stream.example.ug/cbs.mp3",
                "tags": "news,talk,sport",
                "country": "Uganda",
                "bitrate": 64,
                "ssl_error": 0,
                "lastcheckok": 1
              }
            ]
        """.trimIndent()

        val parsed = RadioStationParser.parseRadioBrowserJson(rawJson)
        assertEquals(2, parsed.size)
        assertEquals("100.2 FM", parsed[0].frequency)
        assertEquals(RadioCategory.MUSIC, parsed[0].category)
        assertEquals("89.2 FM", parsed[1].frequency)
        assertEquals(RadioCategory.TALK_NEWS, parsed[1].category)
        assertTrue(parsed.all { it.streamUrl.startsWith("https://") })
    }

    @Test
    fun `allows http Shoutcast streams and strictly filters Ugandan brands when targeted search runs`() {
        val rawJson = """
            [
              {
                "stationuuid": "cbs-888",
                "name": "CBS 88.8 FM Eyobujjajja",
                "url_resolved": "http://s5.voscast.com:9908/EYOBUJJAJJA",
                "tags": "luganda,talk,buganda",
                "country": "",
                "countrycode": "",
                "bitrate": 96,
                "ssl_error": 0,
                "lastcheckok": 1
              },
              {
                "stationuuid": "us-cbs",
                "name": "CBS News Radio New York",
                "url_resolved": "https://live.example.us/cbsnews.mp3",
                "tags": "news,usa",
                "country": "United States",
                "countrycode": "US",
                "bitrate": 128,
                "ssl_error": 0,
                "lastcheckok": 1
              },
              {
                "stationuuid": "bukedde-1005",
                "name": "Bukedde FM 100.5",
                "url_resolved": "https://stream.example.ug/bukeddefm.pls",
                "tags": "luganda,music,news",
                "country": "Uganda",
                "countrycode": "UG",
                "bitrate": 64,
                "ssl_error": 0,
                "lastcheckok": 0
              }
            ]
        """.trimIndent()

        val parsed = RadioStationParser.parseRadioBrowserJson(
            rawJson = rawJson,
            allowHttpStreams = true,
            includeUnchecked = true,
            requireUgandanMatch = true
        )

        assertEquals(2, parsed.size)
        assertTrue(parsed.any { it.name == "CBS 88.8 FM Eyobujjajja" && it.isUgandan })
        assertTrue(parsed.any { it.name == "Bukedde FM 100.5" && it.isUgandan })
        assertFalse(parsed.any { it.name.contains("New York") })
    }

    @Test
    fun `extracts stream URLs from pls and m3u radio playlists`() {
        val pls = """
            [playlist]
            NumberOfEntries=1
            File1=http://s5.voscast.com:9908/EYOBUJJAJJA
            Title1=CBS Eyobujjajja
        """.trimIndent()
        val m3u = """
            #EXTM3U
            #EXTINF:-1,Bukedde FM
            https://stream.example.ug/bukedde
        """.trimIndent()

        assertEquals("http://s5.voscast.com:9908/EYOBUJJAJJA", RadioStationParser.extractStreamUrlFromPlaylist(pls))
        assertEquals("https://stream.example.ug/bukedde", RadioStationParser.extractStreamUrlFromPlaylist(m3u))
    }

    @Test
    fun `merges built-in seeds and remote stations without duplicate URLs`() {
        val seeds = LiveRadioRepository.builtInStations()
        assertTrue(seeds.any { it.name.contains("Eyobujjajja", ignoreCase = true) })
        assertTrue(seeds.any { it.name.contains("KFM", ignoreCase = true) })
        val merged = RadioStationParser.mergeStations(seeds, seeds)
        assertEquals(seeds.size, merged.size)
    }
}
