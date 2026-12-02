package com.example

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.example.model.FootballHighlight
import com.example.model.FootballLeagueOption
import com.example.model.FootballMatch
import com.example.model.FootballMatchDetailHelpers
import com.example.model.FootballMatchSummary
import com.example.model.FootballMatchSummaryParser
import com.example.model.FootballStandingRow
import com.example.model.MatchDetailTab
import com.example.model.MatchDetailUiState
import com.example.model.MatchEventType
import com.example.model.MatchKeyEvent
import com.example.model.MatchPlayerSlot
import com.example.model.MatchStatPair
import com.example.model.MatchStatusPhase
import com.example.model.StandingTeamSide
import com.example.model.TeamMatchLineup
import com.example.ui.screens.FootballHubSection
import com.example.ui.screens.FootballMatchDetailScreen
import com.example.ui.theme.SilverScreenTheme
import com.example.ui.viewmodel.FootballSubTab
import com.example.ui.viewmodel.FootballUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FootballMatchDetailTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleMatch(
        id: String = "match_ars_che",
        phase: MatchStatusPhase = MatchStatusPhase.LIVE,
        kickoffMillis: Long = 0L,
        leagueCode: String = "eng.1",
        leagueName: String = "Premier League"
    ) = FootballMatch(
        id = id,
        leagueCode = leagueCode,
        leagueName = leagueName,
        homeName = "Arsenal",
        homeShort = "ARS",
        homeLogoUrl = "",
        homeScore = if (phase == MatchStatusPhase.UPCOMING) "-" else "2",
        awayName = "Chelsea",
        awayShort = "CHE",
        awayLogoUrl = "",
        awayScore = if (phase == MatchStatusPhase.UPCOMING) "-" else "1",
        statusLabel = when (phase) {
            MatchStatusPhase.LIVE -> "74'"
            MatchStatusPhase.UPCOMING -> "19:30"
            MatchStatusPhase.FINISHED -> "FT"
        },
        clockLabel = if (phase == MatchStatusPhase.LIVE) "74'" else "",
        phase = phase,
        venueName = "Emirates Stadium",
        kickoffEpochMillis = kickoffMillis,
        broadcastLabel = "SuperSport"
    )

    private fun sampleEleven(teamPrefix: String): List<MatchPlayerSlot> = listOf(
        MatchPlayerSlot("${teamPrefix}_1", "$teamPrefix Keeper", "GK1", "1", "GK", isStarter = true, formationPlace = 1),
        MatchPlayerSlot("${teamPrefix}_2", "$teamPrefix RB", "RB2", "2", "DF", isStarter = true, formationPlace = 2),
        MatchPlayerSlot("${teamPrefix}_3", "$teamPrefix RCB", "CB5", "5", "DF", isStarter = true, formationPlace = 3),
        MatchPlayerSlot("${teamPrefix}_4", "$teamPrefix LCB", "CB6", "6", "DF", isStarter = true, formationPlace = 4),
        MatchPlayerSlot("${teamPrefix}_5", "$teamPrefix LB", "LB3", "3", "DF", isStarter = true, formationPlace = 5),
        MatchPlayerSlot("${teamPrefix}_6", "$teamPrefix CM1", "CM8", "8", "MF", isStarter = true, isCaptain = true, formationPlace = 6),
        MatchPlayerSlot("${teamPrefix}_7", "$teamPrefix CM2", "CM4", "4", "MF", isStarter = true, formationPlace = 7),
        MatchPlayerSlot("${teamPrefix}_8", "$teamPrefix CAM", "AM10", "10", "MF", isStarter = true, formationPlace = 8),
        MatchPlayerSlot("${teamPrefix}_9", "$teamPrefix RW", "Saka", "7", "FW", isStarter = true, formationPlace = 9, goalsCount = 1),
        MatchPlayerSlot("${teamPrefix}_10", "$teamPrefix ST", "ST9", "9", "FW", isStarter = true, formationPlace = 10),
        MatchPlayerSlot("${teamPrefix}_11", "$teamPrefix LW", "LW11", "11", "FW", isStarter = true, formationPlace = 11, yellowCard = true)
    )

    private fun sampleLineup(teamName: String, short: String, formation: String) = TeamMatchLineup(
        teamName = teamName,
        teamShort = short,
        teamLogoUrl = "",
        formation = formation,
        starters = sampleEleven(short),
        bench = listOf(
            MatchPlayerSlot("${short}_b1", "$short Sub Keeper", "SubGK", "22", "GK", isStarter = false),
            MatchPlayerSlot("${short}_b2", "$short Impact Winger", "Trossard", "19", "FW", isStarter = false, subbedMinute = "68'")
        ),
        coachName = "$short Coach"
    )

    @Test
    fun `auto selects Lineups 45 to 60 mins before kickoff and restricts Highlights to post-match`() {
        val now = 1_750_000_000_000L

        val matchIn50Mins = sampleMatch(phase = MatchStatusPhase.UPCOMING, kickoffMillis = now + 50L * 60_000L)
        assertEquals(MatchDetailTab.LINEUPS, FootballMatchDetailHelpers.resolveInitialDetailTab(matchIn50Mins, now))
        assertTrue(FootballMatchDetailHelpers.isPreMatchLineupWindow(matchIn50Mins, now))

        val matchIn45Mins = sampleMatch(phase = MatchStatusPhase.UPCOMING, kickoffMillis = now + 45L * 60_000L)
        assertEquals(MatchDetailTab.LINEUPS, FootballMatchDetailHelpers.resolveInitialDetailTab(matchIn45Mins, now))

        val matchIn2Hours = sampleMatch(phase = MatchStatusPhase.UPCOMING, kickoffMillis = now + 120L * 60_000L)
        assertEquals(MatchDetailTab.SUMMARY, FootballMatchDetailHelpers.resolveInitialDetailTab(matchIn2Hours, now))
        assertFalse(FootballMatchDetailHelpers.isPreMatchLineupWindow(matchIn2Hours, now))

        val liveMatch = sampleMatch(phase = MatchStatusPhase.LIVE, kickoffMillis = now - 30L * 60_000L)
        assertEquals(MatchDetailTab.SUMMARY, FootballMatchDetailHelpers.resolveInitialDetailTab(liveMatch, now))

        // Visible tabs: Lineups before, during, and after; Highlights only post-match
        val upcomingTabs = FootballMatchDetailHelpers.visibleTabsForMatch(matchIn50Mins)
        assertEquals(listOf(MatchDetailTab.SUMMARY, MatchDetailTab.LINEUPS, MatchDetailTab.STANDINGS), upcomingTabs)

        val liveTabs = FootballMatchDetailHelpers.visibleTabsForMatch(liveMatch)
        assertEquals(listOf(MatchDetailTab.SUMMARY, MatchDetailTab.LINEUPS, MatchDetailTab.STANDINGS), liveTabs)

        val finishedTabs = FootballMatchDetailHelpers.visibleTabsForMatch(sampleMatch(phase = MatchStatusPhase.FINISHED))
        assertEquals(
            listOf(MatchDetailTab.SUMMARY, MatchDetailTab.LINEUPS, MatchDetailTab.HIGHLIGHTS, MatchDetailTab.STANDINGS),
            finishedTabs
        )
    }

    @Test
    fun `arrangeFormationRows splits starting XI into GK and tactical lines`() {
        val starters = sampleEleven("ARS")
        val rows4231 = FootballMatchDetailHelpers.arrangeFormationRows("4-2-3-1", starters)
        assertEquals(listOf(1, 4, 2, 3, 1), rows4231.map { it.size })

        val rows433 = FootballMatchDetailHelpers.arrangeFormationRows("4-3-3", starters)
        assertEquals(listOf(1, 4, 3, 3), rows433.map { it.size })
    }

    @Test
    fun `parses ESPN match summary JSON events stats and rosters`() {
        val rawJson = """
            {
              "header": {
                "competitions": [{
                  "status": { "displayClock": "81'", "type": { "state": "in", "shortDetail": "81'" } },
                  "competitors": [
                    { "id": "359", "homeAway": "home", "score": "2", "team": { "id": "359", "displayName": "Arsenal" } },
                    { "id": "363", "homeAway": "away", "score": "1", "team": { "id": "363", "displayName": "Chelsea" } }
                  ]
                }]
              },
              "gameInfo": {
                "attendance": 60214,
                "venue": { "fullName": "Emirates Stadium" },
                "officials": [{ "displayName": "Michael Oliver" }]
              },
              "keyEvents": [
                {
                  "id": "ev_1",
                  "type": { "text": "Goal" },
                  "clock": { "displayValue": "23'" },
                  "scoringPlay": true,
                  "text": "Goal! Bukayo Saka scores for Arsenal",
                  "shortText": "Goal",
                  "team": { "id": "359", "displayName": "Arsenal" },
                  "participants": [
                    { "athlete": { "displayName": "Bukayo Saka" } },
                    { "athlete": { "displayName": "Martin Odegaard" } }
                  ]
                },
                {
                  "id": "ev_2",
                  "type": { "text": "Yellow Card" },
                  "clock": { "displayValue": "55'" },
                  "yellowCard": true,
                  "shortText": "Yellow Card",
                  "team": { "id": "363", "displayName": "Chelsea" },
                  "participants": [{ "athlete": { "displayName": "Moises Caicedo" } }]
                }
              ],
              "boxscore": {
                "teams": [
                  {
                    "homeAway": "home",
                    "team": { "id": "359", "displayName": "Arsenal" },
                    "statistics": [
                      { "name": "possessionPct", "displayValue": "58" },
                      { "name": "shotsOnTarget", "displayValue": "6" }
                    ]
                  },
                  {
                    "homeAway": "away",
                    "team": { "id": "363", "displayName": "Chelsea" },
                    "statistics": [
                      { "name": "possessionPct", "displayValue": "42" },
                      { "name": "shotsOnTarget", "displayValue": "3" }
                    ]
                  }
                ]
              },
              "rosters": [
                {
                  "homeAway": "home",
                  "formation": "4-3-3",
                  "coach": { "displayName": "Mikel Arteta" },
                  "team": { "id": "359", "displayName": "Arsenal", "abbreviation": "ARS" },
                  "roster": [
                    { "starter": true, "formationPlace": 1, "jersey": "22", "position": { "abbreviation": "GK" }, "athlete": { "id": "p1", "displayName": "David Raya", "shortName": "Raya" } },
                    { "starter": true, "captain": true, "formationPlace": 8, "jersey": "8", "position": { "abbreviation": "MF" }, "athlete": { "id": "p2", "displayName": "Martin Odegaard", "shortName": "Odegaard" } },
                    { "starter": true, "formationPlace": 9, "jersey": "7", "position": { "abbreviation": "FW" }, "athlete": { "id": "p3", "displayName": "Bukayo Saka", "shortName": "Saka" } },
                    { "starter": false, "jersey": "19", "position": { "abbreviation": "FW" }, "athlete": { "id": "p4", "displayName": "Leandro Trossard", "shortName": "Trossard" } }
                  ]
                },
                {
                  "homeAway": "away",
                  "formation": "4-2-3-1",
                  "coach": { "displayName": "Enzo Maresca" },
                  "team": { "id": "363", "displayName": "Chelsea", "abbreviation": "CHE" },
                  "roster": [
                    { "starter": true, "formationPlace": 6, "jersey": "25", "position": { "abbreviation": "MF" }, "athlete": { "id": "p5", "displayName": "Moises Caicedo", "shortName": "Caicedo" } }
                  ]
                }
              ]
            }
        """.trimIndent()

        val summary = FootballMatchSummaryParser.parseMatchSummary(
            rawJson = rawJson,
            fallbackMatch = sampleMatch(phase = MatchStatusPhase.LIVE)
        )

        assertEquals("Michael Oliver", summary.referee)
        assertEquals("60,214", summary.attendance)
        assertEquals("81'", summary.match.clockLabel)
        assertEquals(2, summary.keyEvents.size)
        assertEquals(MatchEventType.GOAL, summary.keyEvents[0].type)
        assertEquals("Bukayo Saka", summary.keyEvents[0].primaryPlayer)
        assertEquals("Martin Odegaard", summary.keyEvents[0].secondaryPlayer)
        assertEquals(MatchEventType.YELLOW_CARD, summary.keyEvents[1].type)

        assertEquals("Possession", summary.teamStats[0].label)
        assertEquals("58%", summary.teamStats[0].homeValue)
        assertEquals("42%", summary.teamStats[0].awayValue)

        val homeLineup = summary.homeLineup
        assertNotNull(homeLineup)
        assertEquals("4-3-3", homeLineup!!.formation)
        assertEquals("Mikel Arteta", homeLineup.coachName)
        assertEquals(3, homeLineup.starters.size)
        assertEquals(1, homeLineup.bench.size)
        val saka = homeLineup.starters.first { it.shortName == "Saka" }
        assertEquals(1, saka.goalsCount)

        val caicedo = summary.awayLineup!!.starters.first()
        assertTrue(caicedo.yellowCard)
    }

    @Test
    fun `matchHighlightsForFixture and matchStandingSide identify playing teams accurately`() {
        val match = sampleMatch(phase = MatchStatusPhase.FINISHED)
        val highlights = listOf(
            FootballHighlight("h1", "Arsenal 2-1 Chelsea Highlights", "Premier League", "", "https://example.com/1"),
            FootballHighlight("h2", "Liverpool vs Man City Highlights", "Premier League", "", "https://example.com/2")
        )
        val (matched, exact) = FootballMatchDetailHelpers.matchHighlightsForFixture(match, highlights)
        assertTrue(exact)
        assertEquals(listOf("h1"), matched.map { it.id })

        val homeRow = FootballStandingRow(1, "Arsenal", "ARS", "", 15, 11, 3, 1, "+18", 36)
        val awayRow = FootballStandingRow(4, "Chelsea", "CHE", "", 15, 8, 4, 3, "+9", 28)
        val neutralRow = FootballStandingRow(2, "Liverpool", "LIV", "", 15, 10, 4, 1, "+16", 34)

        assertEquals(StandingTeamSide.HOME, FootballMatchDetailHelpers.matchStandingSide(homeRow, match))
        assertEquals(StandingTeamSide.AWAY, FootballMatchDetailHelpers.matchStandingSide(awayRow, match))
        assertEquals(StandingTeamSide.NONE, FootballMatchDetailHelpers.matchStandingSide(neutralRow, match))
    }

    @Test
    fun `FootballMatchDetailScreen shows pre-match Lineups, pitch board, bench, and highlighted Standings`() {
        val now = System.currentTimeMillis()
        val preMatch = sampleMatch(phase = MatchStatusPhase.UPCOMING, kickoffMillis = now + 50L * 60_000L)
        val standings = listOf(
            FootballStandingRow(1, "Arsenal", "ARS", "", 12, 9, 2, 1, "+16", 29),
            FootballStandingRow(2, "Liverpool", "LIV", "", 12, 8, 3, 1, "+14", 27),
            FootballStandingRow(4, "Chelsea", "CHE", "", 12, 7, 3, 2, "+9", 24)
        )
        val summary = FootballMatchSummary(
            match = preMatch,
            homeLineup = sampleLineup("Arsenal", "ARS", "4-3-3"),
            awayLineup = sampleLineup("Chelsea", "CHE", "4-2-3-1"),
            standings = standings
        )

        var uiState by mutableStateOf(
            MatchDetailUiState(
                match = preMatch,
                summary = summary,
                selectedTab = FootballMatchDetailHelpers.resolveInitialDetailTab(preMatch, now)
            )
        )

        composeRule.setContent {
            SilverScreenTheme {
                FootballMatchDetailScreen(
                    uiState = uiState,
                    onBack = {},
                    onRefresh = {},
                    onSelectTab = { tab -> uiState = uiState.copy(selectedTab = tab) }
                )
            }
        }
        composeRule.waitForIdle()

        // Auto-selected Lineups pre-match; Highlights tab hidden before full-time
        assertEquals(MatchDetailTab.LINEUPS, uiState.selectedTab)
        composeRule.onNodeWithTag("match_tab_highlights").assertDoesNotExist()
        composeRule.onNodeWithTag("match_detail_list").performScrollToNode(hasTestTag("match_lineup_pitch_board"))
        composeRule.onNodeWithTag("match_lineup_pitch_board").assertIsDisplayed()

        // Switch to Away Lineup and verify bench is populated
        composeRule.onNodeWithTag("match_lineup_away_tab").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("match_detail_list").performScrollToNode(hasTestTag("match_lineup_bench_list"))
        composeRule.onNodeWithTag("match_lineup_bench_list").assertIsDisplayed()

        // Switch to Standings and confirm both playing teams are highlighted
        composeRule.onNodeWithTag("match_detail_list").performScrollToNode(hasTestTag("match_detail_tab_row"))
        composeRule.onNodeWithTag("match_detail_tab_row").performScrollToNode(hasTestTag("match_tab_standings"))
        composeRule.onNodeWithTag("match_tab_standings").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("match_detail_list").performScrollToNode(hasTestTag("match_standing_row_home"))
        composeRule.onNodeWithTag("match_standing_row_home").assertIsDisplayed()
        composeRule.onNodeWithTag("match_detail_list").performScrollToNode(hasTestTag("match_standing_row_away"))
        composeRule.onNodeWithTag("match_standing_row_away").assertIsDisplayed()
    }

    @Test
    fun `FootballMatchDetailScreen post-match shows Summary events and unlocks Highlights tab`() {
        val finishedMatch = sampleMatch(phase = MatchStatusPhase.FINISHED)
        val highlight = FootballHighlight(
            id = "hl_ars_che",
            title = "Arsenal 2-1 Chelsea | Extended Highlights",
            competition = "Premier League",
            thumbnailUrl = "",
            videoPageUrl = "https://www.scorebat.com/ars-che"
        )
        val summary = FootballMatchSummary(
            match = finishedMatch,
            keyEvents = listOf(
                MatchKeyEvent("e1", "18'", 1800, MatchEventType.GOAL, true, "Arsenal", "Bukayo Saka", "Martin Odegaard"),
                MatchKeyEvent("e2", "44'", 4400, MatchEventType.YELLOW_CARD, false, "Chelsea", "Moises Caicedo")
            ),
            teamStats = listOf(
                MatchStatPair("Possession", "57%", "43%")
            ),
            homeLineup = sampleLineup("Arsenal", "ARS", "4-3-3"),
            relatedHighlights = listOf(highlight),
            isExactHighlightMatch = true
        )

        var uiState by mutableStateOf(
            MatchDetailUiState(
                match = finishedMatch,
                summary = summary,
                selectedTab = MatchDetailTab.SUMMARY
            )
        )
        var watchedHighlight: FootballHighlight? = null

        composeRule.setContent {
            SilverScreenTheme {
                FootballMatchDetailScreen(
                    uiState = uiState,
                    onBack = {},
                    onRefresh = {},
                    onSelectTab = { tab -> uiState = uiState.copy(selectedTab = tab) },
                    onWatchHighlight = { watchedHighlight = it }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("match_detail_list").performScrollToNode(hasTestTag("match_detail_tab_row"))
        composeRule.onNodeWithTag("match_detail_tab_row").performScrollToNode(hasTestTag("match_tab_highlights"))
        composeRule.onNodeWithTag("match_tab_highlights").assertIsDisplayed()
        composeRule.onNodeWithTag("match_detail_list").performScrollToNode(hasTestTag("match_summary_events_card"))
        composeRule.onNodeWithTag("match_summary_events_card").assertIsDisplayed()
        composeRule.onNodeWithText("Bukayo Saka", substring = true).assertIsDisplayed()

        // Navigate to post-match Highlights tab and click the highlight card
        composeRule.onNodeWithTag("match_detail_list").performScrollToNode(hasTestTag("match_detail_tab_row"))
        composeRule.onNodeWithTag("match_detail_tab_row").performScrollToNode(hasTestTag("match_tab_highlights"))
        composeRule.onNodeWithTag("match_tab_highlights").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("match_detail_list").performScrollToNode(hasTestTag("match_highlight_item_hl_ars_che"))
        composeRule.onNodeWithTag("match_highlight_item_hl_ars_che").performClick()
        composeRule.waitForIdle()
        assertEquals("hl_ars_che", watchedHighlight?.id)
    }

    @Test
    fun `FootballHubSection groups matches and opens Match Center on card click`() {
        val liveMatch = sampleMatch(id = "m_live", phase = MatchStatusPhase.LIVE)
        val upcomingMatch = sampleMatch(id = "m_up", phase = MatchStatusPhase.UPCOMING)
        val finishedMatch = sampleMatch(id = "m_fin", phase = MatchStatusPhase.FINISHED)
        var clickedMatch: FootballMatch? = null

        composeRule.setContent {
            SilverScreenTheme {
                FootballHubSection(
                    uiState = FootballUiState(
                        selectedLeague = FootballLeagueOption.PREMIER_LEAGUE,
                        selectedSubTab = FootballSubTab.MATCHES_AND_LIVE,
                        matches = listOf(liveMatch, upcomingMatch, finishedMatch),
                        isLoading = false
                    ),
                    isCuratorAdmin = false,
                    onSelectLeague = {},
                    onSelectSubTab = {},
                    onRefresh = {},
                    onWatchLiveChannel = {},
                    onOpenManageChannels = {},
                    onSelectMatch = { clickedMatch = it }
                )
            }
        }
        composeRule.waitForIdle()

        // Sub-tabs organised cleanly: Matches & Live | League Table | Highlights
        composeRule.onNodeWithTag("football_tab_matches").assertIsDisplayed()
        composeRule.onNodeWithTag("football_tab_standings").assertIsDisplayed()
        composeRule.onNodeWithTag("football_tab_highlights").assertIsDisplayed()

        // Live, Upcoming, and Full-Time sections appear in organised order and card click opens Match Center
        composeRule.onNodeWithTag("football_hub_list").performScrollToNode(hasText("Live Now (1)", substring = true))
        composeRule.onNodeWithText("Live Now (1)", substring = true).assertIsDisplayed()

        composeRule.onNodeWithTag("football_hub_list").performScrollToNode(hasText("Upcoming Fixtures", substring = true))
        composeRule.onNodeWithText("Upcoming Fixtures", substring = true).assertIsDisplayed()

        composeRule.onNodeWithTag("football_hub_list").performScrollToNode(hasText("Full-Time & Highlights", substring = true))
        composeRule.onNodeWithText("Full-Time & Highlights", substring = true).assertIsDisplayed()

        composeRule.onNodeWithTag("football_hub_list").performScrollToNode(hasTestTag("football_match_card_m_live"))
        composeRule.onNodeWithTag("football_match_card_m_live").performClick()
        composeRule.waitForIdle()
        assertEquals("m_live", clickedMatch?.id)
    }
}
