package com.example

import com.example.model.FootballScoreParser
import com.example.model.LiveMatchChannel
import com.example.model.MatchStatusPhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FootballScoreParserTest {

    @Test
    fun `parses scoreboard matches and sorts LIVE before UPCOMING and FINISHED`() {
        val rawScoreboardJson = """
            {
              "leagues": [{ "name": "Uganda Premier League" }],
              "events": [
                {
                  "id": "m_finished",
                  "date": "2026-11-24T13:00:00Z",
                  "competitions": [{
                    "league": { "name": "Uganda Premier League" },
                    "venue": { "fullName": "St. Mary's Stadium Kitende" },
                    "status": { "displayClock": "90'", "type": { "state": "post", "shortDetail": "FT" } },
                    "competitors": [
                      { "homeAway": "home", "score": "2", "team": { "displayName": "Vipers SC", "abbreviation": "VIP", "logo": "https://cdn.example/vipers.png" } },
                      { "homeAway": "away", "score": "1", "team": { "displayName": "KCCA FC", "abbreviation": "KCC", "logo": "https://cdn.example/kcca.png" } }
                    ]
                  }]
                },
                {
                  "id": "m_upcoming",
                  "date": "2026-11-25T16:00:00Z",
                  "competitions": [{
                    "status": { "type": { "state": "pre", "shortDetail": "16:00" } },
                    "competitors": [
                      { "homeAway": "home", "score": "0", "team": { "displayName": "SC Villa", "abbreviation": "VIL" } },
                      { "homeAway": "away", "score": "0", "team": { "displayName": "Express FC", "abbreviation": "EXP" } }
                    ]
                  }]
                },
                {
                  "id": "m_live",
                  "date": "2026-11-25T14:00:00Z",
                  "competitions": [{
                    "status": { "displayClock": "67'", "type": { "state": "in", "shortDetail": "67'" } },
                    "broadcasts": [{ "names": ["FUFA TV"] }],
                    "competitors": [
                      { "homeAway": "away", "score": "1", "team": { "displayName": "URA FC", "abbreviation": "URA" } },
                      { "homeAway": "home", "score": "3", "team": { "displayName": "BUL FC", "abbreviation": "BUL" } }
                    ]
                  }]
                }
              ]
            }
        """.trimIndent()

        val matches = FootballScoreParser.parseScoreboard(
            rawJson = rawScoreboardJson,
            leagueCode = "uga.1",
            fallbackLeagueName = "Uganda PL",
            nowMillis = FootballScoreParser.parseIsoUtcMillis("2026-11-25T14:30:00Z")
        )

        assertEquals(3, matches.size)

        // LIVE match first, with proper home/away swap handled even if away listed first in JSON
        val live = matches[0]
        assertEquals("m_live", live.id)
        assertEquals(MatchStatusPhase.LIVE, live.phase)
        assertEquals("BUL FC", live.homeName)
        assertEquals("3", live.homeScore)
        assertEquals("URA FC", live.awayName)
        assertEquals("1", live.awayScore)
        assertEquals("67'", live.clockLabel)
        assertEquals("FUFA TV", live.broadcastLabel)

        // UPCOMING match second, with '-' scores before kickoff
        val upcoming = matches[1]
        assertEquals("m_upcoming", upcoming.id)
        assertEquals(MatchStatusPhase.UPCOMING, upcoming.phase)
        assertEquals("-", upcoming.homeScore)
        assertEquals("-", upcoming.awayScore)

        // FINISHED match third, with venue preserved
        val finished = matches[2]
        assertEquals("m_finished", finished.id)
        assertEquals(MatchStatusPhase.FINISHED, finished.phase)
        assertEquals("St. Mary's Stadium Kitende", finished.venueName)
        assertEquals("FT", finished.statusLabel)
    }

    @Test
    fun `parses standings sorted by rank and converts LiveMatchChannel to PublishedMovie`() {
        val rawStandingsJson = """
            {
              "children": [{
                "standings": {
                  "entries": [
                    {
                      "team": { "displayName": "Arsenal", "abbreviation": "ARS", "logos": [{ "href": "https://cdn.example/ars.png" }] },
                      "stats": [
                        { "name": "rank", "displayValue": "2" },
                        { "name": "gamesPlayed", "displayValue": "12" },
                        { "name": "wins", "displayValue": "8" },
                        { "name": "ties", "displayValue": "2" },
                        { "name": "losses", "displayValue": "2" },
                        { "name": "pointDifferential", "displayValue": "+15" },
                        { "name": "points", "displayValue": "26" }
                      ]
                    },
                    {
                      "team": { "displayName": "Liverpool", "abbreviation": "LIV", "logo": "https://cdn.example/liv.png" },
                      "stats": [
                        { "name": "rank", "displayValue": "1" },
                        { "name": "gamesPlayed", "displayValue": "12" },
                        { "name": "wins", "displayValue": "10" },
                        { "name": "ties", "displayValue": "1" },
                        { "name": "losses", "displayValue": "1" },
                        { "name": "pointDifferential", "displayValue": "+18" },
                        { "name": "points", "displayValue": "31" }
                      ]
                    }
                  ]
                }
              }]
            }
        """.trimIndent()

        val rows = FootballScoreParser.parseStandings(rawStandingsJson)
        assertEquals(2, rows.size)
        assertEquals(1, rows[0].rank)
        assertEquals("Liverpool", rows[0].teamName)
        assertEquals(31, rows[0].points)
        assertEquals(2, rows[1].rank)
        assertEquals("Arsenal", rows[1].teamName)
        assertEquals("+15", rows[1].goalDiff)

        val channel = LiveMatchChannel(
            id = "vipers_kcca",
            publisherId = "curator_1",
            matchTitle = "Vipers SC vs KCCA FC",
            competition = "Uganda Premier League",
            streamUrl = "https://stream.example.com/live/match.m3u8",
            qualityLabel = "HD 720p",
            kickoffInfo = "LIVE NOW",
            liveNow = true,
            active = true
        )
        val playable = channel.toPublishedMovie()
        assertEquals("match_vipers_kcca", playable.id)
        assertEquals("Vipers SC vs KCCA FC", playable.title)
        assertEquals("https://stream.example.com/live/match.m3u8", playable.streamUrl)
        assertTrue(playable.isPublished)
    }
}
