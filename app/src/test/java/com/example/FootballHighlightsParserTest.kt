package com.example

import com.example.data.repository.FootballHighlightsParser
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
}
