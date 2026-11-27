package com.example

import com.example.data.repository.FootballHighlightsParser
import com.example.model.FootballHighlight
import com.example.model.HighlightFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FootballHighlightsParserTest {

    @Test
    fun `parses ScoreBat JSON highlights and upgrades http links to https`() {
        val sampleJson = """
            [
              {
                "title": "Arsenal - Chelsea",
                "url": "http://www.scorebat.com/arsenal-vs-chelsea-live-stream/",
                "thumbnail": "http://www.scorebat.com/og/123.jpg",
                "date": "2026-11-25T20:00:00+0000",
                "competition": { "name": "ENGLAND: Premier League" },
                "videos": [
                  {
                    "title": "Highlights",
                    "embed": "<iframe src='http://www.scorebat.com/embed/v/123'></iframe>"
                  }
                ]
              }
            ]
        """.trimIndent()

        val parsed = FootballHighlightsParser.parseScoreBatJson(sampleJson)
        assertEquals(1, parsed.size)
        val item = parsed.first()
        assertEquals("Arsenal - Chelsea", item.title)
        assertEquals("ENGLAND: Premier League", item.competition)
        assertTrue(item.videoPageUrl.startsWith("https://"))
        assertTrue(item.thumbnailUrl.startsWith("https://"))
        assertTrue(item.embedUrl.startsWith("https://"))
        assertTrue(FootballHighlightsParser.matchesFilter(item, HighlightFilter.PREMIER_LEAGUE))
    }

    @Test
    fun `parses official YouTube Atom XML highlights cleanly`() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <feed xmlns:yt="http://www.youtube.com/xml/schemas/2015" xmlns:media="http://search.yahoo.com/mrss/">
              <entry>
                <yt:videoId>abc123XYZ</yt:videoId>
                <title>HIGHLIGHTS | Barcelona vs Real Madrid (3-2)</title>
                <link rel="alternate" href="https://www.youtube.com/watch?v=abc123XYZ"/>
                <published>2026-11-25T21:30:00+00:00</published>
                <media:group>
                  <media:thumbnail url="https://i.ytimg.com/vi/abc123XYZ/hqdefault.jpg"/>
                </media:group>
              </entry>
            </feed>
        """.trimIndent()

        val parsed = FootballHighlightsParser.parseYouTubeAtomXml(
            xml = xml,
            competitionLabel = "La Liga",
            sourceName = "LALIGA Official"
        )
        assertEquals(1, parsed.size)
        val item = parsed.first()
        assertEquals("https://www.youtube.com/embed/abc123XYZ?autoplay=1&rel=0", item.embedUrl)
        assertEquals("https://i.ytimg.com/vi/abc123XYZ/hqdefault.jpg", item.thumbnailUrl)
        assertTrue(FootballHighlightsParser.matchesFilter(item, HighlightFilter.LA_LIGA))
    }

    @Test
    fun `extracts YouTube video ID from various highlight formats`() {
        val fromId = FootballHighlight(
            id = "yt_WaN91Izyewk",
            title = "Man City 2-2 Napoli",
            competition = "Champions League",
            thumbnailUrl = "",
            videoPageUrl = "",
            embedUrl = ""
        )
        assertEquals("WaN91Izyewk", FootballHighlightsParser.extractYouTubeVideoId(fromId))

        val fromWatch = FootballHighlight(
            id = "custom_1",
            title = "Match recap",
            competition = "EPL",
            thumbnailUrl = "",
            videoPageUrl = "https://www.youtube.com/watch?v=I7SOMPdk7J4",
            embedUrl = ""
        )
        assertEquals("I7SOMPdk7J4", FootballHighlightsParser.extractYouTubeVideoId(fromWatch))

        val fromShort = FootballHighlight(
            id = "custom_2",
            title = "Match recap short",
            competition = "EPL",
            thumbnailUrl = "",
            videoPageUrl = "https://youtu.be/1dA214fWqzM?si=test",
            embedUrl = ""
        )
        assertEquals("1dA214fWqzM", FootballHighlightsParser.extractYouTubeVideoId(fromShort))
    }

    @Test
    fun `builds responsive in-app embed HTML with youtube-nocookie and localhost origin`() {
        val highlight = FootballHighlight(
            id = "yt_WaN91Izyewk",
            title = "Man City 2-2 Napoli",
            competition = "Champions League",
            thumbnailUrl = "https://i.ytimg.com/vi/WaN91Izyewk/hqdefault.jpg",
            videoPageUrl = "https://www.youtube.com/watch?v=WaN91Izyewk",
            embedUrl = "https://www.youtube.com/embed/WaN91Izyewk?autoplay=1&rel=0",
            sourceName = "Manchester City"
        )
        val html = FootballHighlightsParser.buildEmbedHtml(highlight)
        assertTrue(html.contains("youtube-nocookie.com/embed/WaN91Izyewk"))
        assertTrue(html.contains("origin=https://localhost"))
        assertTrue(html.contains("playsinline=1"))
        assertTrue(html.contains("allowfullscreen"))
        assertTrue(html.contains("background:transparent"))
        assertTrue(html.contains("SilverScreenBridge"))
        assertTrue(html.contains("strict-origin-when-cross-origin"))
    }

    @Test
    fun `matches filter correctly for premier clubs and leagues`() {
        val arsenal = FootballHighlight(
            id = "yt_cWuOCZp-E8o",
            title = "Arsenal tactical recap",
            competition = "Premier League & UCL",
            thumbnailUrl = "",
            videoPageUrl = "",
            embedUrl = "",
            sourceName = "Arsenal FC"
        )
        assertTrue(FootballHighlightsParser.matchesFilter(arsenal, HighlightFilter.PREMIER_LEAGUE))

        val realMadrid = FootballHighlight(
            id = "yt_YLKoC-8qF10",
            title = "Real Madrid post-match",
            competition = "La Liga & UCL",
            thumbnailUrl = "",
            videoPageUrl = "",
            embedUrl = "",
            sourceName = "Real Madrid Official"
        )
        assertTrue(FootballHighlightsParser.matchesFilter(realMadrid, HighlightFilter.LA_LIGA))
    }
}
