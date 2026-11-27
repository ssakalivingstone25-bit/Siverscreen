package com.example

import com.example.data.repository.FootballHighlightsParser
import com.example.model.FootballHighlight
import com.example.model.HighlightFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
    fun `excludes YouTube Shorts and non-football or non-highlight clips from Atom XML`() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <feed xmlns:yt="http://www.youtube.com/xml/schemas/2015" xmlns:media="http://search.yahoo.com/mrss/">
              <entry>
                <yt:videoId>shortVid001</yt:videoId>
                <title>Incredible goal! #shorts</title>
                <link rel="alternate" href="https://www.youtube.com/shorts/shortVid001"/>
                <published>2026-11-26T10:00:00+00:00</published>
              </entry>
              <entry>
                <yt:videoId>cricket0001</yt:videoId>
                <title>Ashes Day 2 Cricket Highlights</title>
                <link rel="alternate" href="https://www.youtube.com/watch?v=cricket0001"/>
                <published>2026-11-26T11:00:00+00:00</published>
              </entry>
              <entry>
                <yt:videoId>presser0001</yt:videoId>
                <title>Manager Press Conference | Match Preview 2-1</title>
                <link rel="alternate" href="https://www.youtube.com/watch?v=presser0001"/>
                <published>2026-11-26T12:00:00+00:00</published>
              </entry>
              <entry>
                <yt:videoId>u18clip0001</yt:videoId>
                <title>Arsenal U18 3-1 Chelsea U18 | Youth Highlights</title>
                <link rel="alternate" href="https://www.youtube.com/watch?v=u18clip0001"/>
                <published>2026-11-26T13:00:00+00:00</published>
              </entry>
              <entry>
                <yt:videoId>validUcl001</yt:videoId>
                <title>EVERY Champions League Goal From Matchday 5 | Highlights</title>
                <link rel="alternate" href="https://www.youtube.com/watch?v=validUcl001"/>
                <published>2026-11-26T14:00:00+00:00</published>
              </entry>
              <entry>
                <yt:videoId>validEpl001</yt:videoId>
                <title>Chelsea 1-4 Leeds Utd | HIGHLIGHTS - Extended | Premier League</title>
                <link rel="alternate" href="https://www.youtube.com/watch?v=validEpl001"/>
                <published>2026-11-26T15:00:00+00:00</published>
              </entry>
            </feed>
        """.trimIndent()

        val parsed = FootballHighlightsParser.parseYouTubeAtomXml(
            xml = xml,
            competitionLabel = "Champions League",
            sourceName = "UEFA"
        )
        assertEquals(2, parsed.size)
        assertEquals(listOf("yt_validUcl001", "yt_validEpl001"), parsed.map { it.id })
    }

    @Test
    fun `detects Shorts URLs and non-major highlight titles accurately`() {
        assertTrue(
            FootballHighlightsParser.isShortsUrlOrTitle(
                url = "https://www.youtube.com/shorts/AbCdEf12345",
                title = "Top Goal"
            )
        )
        assertTrue(
            FootballHighlightsParser.isShortsUrlOrTitle(
                url = "https://www.youtube.com/watch?v=AbCdEf12345",
                title = "Bellingham skill move #Shorts"
            )
        )
        assertFalse(
            FootballHighlightsParser.isLegalMajorFootballHighlight(
                title = "MotoGP Sprint Race Highlights | Qatar GP",
                pageUrl = "https://www.youtube.com/watch?v=motogp12345"
            )
        )
        assertTrue(
            FootballHighlightsParser.isLegalMajorFootballHighlight(
                title = "Chelsea 1-4 Leeds Utd | HIGHLIGHTS - Extended | Premier League",
                pageUrl = "https://www.youtube.com/watch?v=7FO9vPbudn4"
            )
        )
    }

    @Test
    fun `deduplicateAndSort removes duplicate IDs and duplicate URLs safely`() {
        val first = FootballHighlight(
            id = "yt_7FO9vPbudn4",
            title = "Chelsea 1-4 Leeds Utd | HIGHLIGHTS",
            competition = "Premier League",
            thumbnailUrl = "",
            videoPageUrl = "https://www.youtube.com/watch?v=7FO9vPbudn4",
            embedUrl = "",
            publishedAtMillis = 200L
        )
        val duplicateId = first.copy(
            videoPageUrl = "https://www.youtube.com/watch?v=different",
            publishedAtMillis = 150L
        )
        val duplicateUrl = first.copy(
            id = "yt_other_copy",
            publishedAtMillis = 100L
        )
        val second = FootballHighlight(
            id = "yt_uJUN2WCrxuU",
            title = "EVERY Champions League Goal",
            competition = "Champions League",
            thumbnailUrl = "",
            videoPageUrl = "https://www.youtube.com/watch?v=uJUN2WCrxuU",
            embedUrl = "",
            publishedAtMillis = 300L
        )

        val deduped = FootballHighlightsParser.deduplicateAndSort(
            listOf(first, duplicateId, duplicateUrl, second)
        )
        assertEquals(2, deduped.size)
        assertEquals(listOf("yt_uJUN2WCrxuU", "yt_7FO9vPbudn4"), deduped.map { it.id })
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
