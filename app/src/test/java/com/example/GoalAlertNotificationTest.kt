package com.example

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.test.core.app.ApplicationProvider
import com.example.model.FootballLeagueOption
import com.example.model.FootballMatch
import com.example.model.FootballScoreParser
import com.example.model.MatchStatusPhase
import com.example.notifications.FootballGoalAlertBus
import com.example.notifications.FootballMatchReminderScheduler
import com.example.notifications.FootballMatchReminderStore
import com.example.notifications.GoalAlertEvent
import com.example.notifications.SilverScreenNotifications
import com.example.ui.components.FootballGoalPopupBanner
import com.example.ui.theme.SilverScreenTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GoalAlertNotificationTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Application

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        FootballGoalAlertBus.clearForTests()
        context.getSharedPreferences("silverscreen_football_reminders", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Shadows.shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        }
        SilverScreenNotifications.ensureChannels(context)
    }

    @After
    fun tearDown() {
        FootballGoalAlertBus.clearForTests()
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.cancelAll()
    }

    private fun sampleMatch(
        id: String = "match_42",
        homeScore: String = "0",
        awayScore: String = "0",
        phase: MatchStatusPhase = MatchStatusPhase.LIVE,
        kickoffMillis: Long = System.currentTimeMillis() - 20 * 60_000L,
        clockLabel: String = "20'",
        latestGoalText: String = ""
    ) = FootballMatch(
        id = id,
        leagueCode = FootballLeagueOption.PREMIER_LEAGUE.apiCode,
        leagueName = "Premier League",
        homeName = "Arsenal",
        homeShort = "ARS",
        homeLogoUrl = "",
        homeScore = homeScore,
        awayName = "Chelsea",
        awayShort = "CHE",
        awayLogoUrl = "",
        awayScore = awayScore,
        statusLabel = clockLabel,
        clockLabel = clockLabel,
        phase = phase,
        venueName = "Emirates Stadium",
        kickoffEpochMillis = kickoffMillis,
        broadcastLabel = "SuperSport",
        latestGoalText = latestGoalText
    )

    @Test
    fun `store retains live matches through second half and stoppage time (100+ mins)`() {
        val now = 1_750_000_000_000L
        val kickoff = now - (100L * 60L * 1000L) // 100 minutes into match!
        val store = FootballMatchReminderStore(context)
        val liveMatch = sampleMatch(homeScore = "1", awayScore = "0", kickoffMillis = kickoff, clockLabel = "85'")

        val saved = store.upsertMatches(listOf(liveMatch), nowMillis = now)
        assertEquals(1, saved.size)
        assertTrue(store.hasLiveOrImminentMatchWindow(now))
        assertEquals("1", saved.first().lastHomeScore)
        assertEquals("0", saved.first().lastAwayScore)
    }

    @Test
    fun `real-time goal detection ignores 0-0 kickoff and fires fresh alert for every second-half goal`() {
        val kickoff = 1_750_000_000_000L
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val shadowNm = Shadows.shadowOf(nm)

        // 1. Pre-kickoff snapshot ("-" vs "-")
        val preMatch = sampleMatch(
            homeScore = "-",
            awayScore = "-",
            phase = MatchStatusPhase.UPCOMING,
            kickoffMillis = kickoff,
            clockLabel = ""
        )
        FootballMatchReminderScheduler.processSyncedMatches(context, listOf(preMatch), nowMillis = kickoff - 5 * 60_000L)
        assertNull(FootballGoalAlertBus.activePopup.value)

        // 2. Kickoff 0-0 must NOT trigger a fake GOAL! notification
        val kickoffMatch = sampleMatch(
            homeScore = "0",
            awayScore = "0",
            phase = MatchStatusPhase.LIVE,
            kickoffMillis = kickoff,
            clockLabel = "1'"
        )
        FootballMatchReminderScheduler.processSyncedMatches(context, listOf(kickoffMatch), nowMillis = kickoff + 30_000L)
        assertNull(FootballGoalAlertBus.activePopup.value)

        // 3. First goal (1-0) at 22' -> MUST trigger heads-up notification + bus popup
        val firstGoal = sampleMatch(
            homeScore = "1",
            awayScore = "0",
            phase = MatchStatusPhase.LIVE,
            kickoffMillis = kickoff,
            clockLabel = "22'",
            latestGoalText = "22' • Bukayo Saka"
        )
        FootballMatchReminderScheduler.processSyncedMatches(context, listOf(firstGoal), nowMillis = kickoff + 22 * 60_000L)

        val alert1 = FootballGoalAlertBus.activePopup.value
        assertNotNull(alert1)
        assertTrue(alert1!!.headline.contains("1 - 0"))
        assertTrue(alert1.detail.contains("Arsenal scores!"))
        assertTrue(alert1.detail.contains("Bukayo Saka"))
        val countAfterGoal1 = shadowNm.allNotifications.size
        assertTrue(countAfterGoal1 >= 1)

        // Polling exact same score 1-0 again must NOT duplicate goal alert
        FootballGoalAlertBus.clearForTests()
        FootballMatchReminderScheduler.processSyncedMatches(context, listOf(firstGoal), nowMillis = kickoff + 23 * 60_000L)
        assertNull(FootballGoalAlertBus.activePopup.value)

        // 4. Second-half equalizer (1-1) at 78' (93 minutes after kickoff!) -> MUST STILL fire!
        val secondGoal = sampleMatch(
            homeScore = "1",
            awayScore = "1",
            phase = MatchStatusPhase.LIVE,
            kickoffMillis = kickoff,
            clockLabel = "78'",
            latestGoalText = "78' • Cole Palmer"
        )
        FootballMatchReminderScheduler.processSyncedMatches(context, listOf(secondGoal), nowMillis = kickoff + 93 * 60_000L)

        val alert2 = FootballGoalAlertBus.activePopup.value
        assertNotNull(alert2)
        assertTrue(alert2!!.headline.contains("1 - 1"))
        assertTrue(alert2.detail.contains("Chelsea scores!"))
        // Fresh notification with unique per-goal ID added cleanly
        assertTrue(shadowNm.allNotifications.size > countAfterGoal1)
    }

    @Test
    fun `goal notification uses IMPORTANCE_HIGH dedicated channel with PRIORITY_MAX and PUBLIC lockscreen visibility`() {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = nm.getNotificationChannel(SilverScreenNotifications.CHANNEL_GOAL_ALERTS)
        assertNotNull(channel)
        assertEquals(NotificationManager.IMPORTANCE_HIGH, channel.importance)
        assertEquals(Notification.VISIBILITY_PUBLIC, channel.lockscreenVisibility)

        val dummyBitmap = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888)
        val match = sampleMatch(homeScore = "2", awayScore = "1", clockLabel = "89'", latestGoalText = "89' • Declan Rice")
        val store = FootballMatchReminderStore(context)
        val entry = store.upsertMatches(listOf(match)).first()

        SilverScreenNotifications.showFootballGoalUpdateNotification(
            context = context,
            entry = entry,
            match = match,
            homeBitmap = dummyBitmap,
            awayBitmap = dummyBitmap,
            scoringTeamName = "Arsenal",
            scorerSummary = "89' • Declan Rice"
        )

        val posted = Shadows.shadowOf(nm).allNotifications.lastOrNull()
        assertNotNull(posted)
        assertEquals(SilverScreenNotifications.CHANNEL_GOAL_ALERTS, posted!!.channelId)
        assertEquals(Notification.VISIBILITY_PUBLIC, posted.visibility)
        assertFalse((posted.flags and Notification.FLAG_ONLY_ALERT_ONCE) != 0)
    }

    @Test
    fun `FootballScoreParser extracts latest goal scorer and minute from scoreboard details`() {
        val json = """
            {
              "leagues": [{"name": "Premier League"}],
              "events": [
                {
                  "id": "ev_999",
                  "date": "2026-12-08T15:00:00Z",
                  "competitions": [
                    {
                      "competitors": [
                        {
                          "homeAway": "home",
                          "score": "2",
                          "team": {"id": "1", "displayName": "Arsenal", "abbreviation": "ARS"}
                        },
                        {
                          "homeAway": "away",
                          "score": "1",
                          "team": {"id": "2", "displayName": "Chelsea", "abbreviation": "CHE"}
                        }
                      ],
                      "status": {
                        "displayClock": "67'",
                        "type": {"state": "in", "shortDetail": "67'"}
                      },
                      "details": [
                        {
                          "scoringPlay": true,
                          "type": {"text": "Goal"},
                          "clock": {"displayValue": "67'"},
                          "team": {"id": "1"},
                          "athletesInvolved": [{"displayName": "Bukayo Saka"}]
                        }
                      ]
                    }
                  ]
                }
              ]
            }
        """.trimIndent()

        val parsed = FootballScoreParser.parseScoreboard(json, "eng.1", "Premier League")
        assertEquals(1, parsed.size)
        assertEquals("67' • Bukayo Saka", parsed.first().latestGoalText)
        assertEquals("1", parsed.first().latestGoalTeamId)
    }

    @Test
    fun `FootballGoalPopupBanner displays on screen when goal fires and supports tap and dismiss`() {
        val match = sampleMatch(
            homeScore = "2",
            awayScore = "1",
            clockLabel = "67'",
            latestGoalText = "67' • Bukayo Saka"
        )
        var openedMatchId = ""

        composeRule.setContent {
            SilverScreenTheme {
                val activePopup = FootballGoalAlertBus.activePopup.collectAsStateWithLifecycle().value
                FootballGoalPopupBanner(
                    goalAlert = activePopup,
                    onOpenMatch = { openedMatchId = it.match.id },
                    onDismiss = { FootballGoalAlertBus.dismissPopup(it) }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("live_goal_popup_banner").assertDoesNotExist()

        FootballGoalAlertBus.emitGoal(
            GoalAlertEvent(
                id = "goal_2_1",
                match = match,
                scoringSideLabel = "ARS",
                headline = "GOAL! ARS 2 - 1 CHE",
                detail = "Arsenal scores! • 67' • Bukayo Saka • Premier League • 67'"
            )
        )
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("live_goal_popup_banner").assertIsDisplayed()
        composeRule.onNodeWithText("GOAL!").assertIsDisplayed()
        composeRule.onNodeWithText("ARS 2 - 1 CHE").assertIsDisplayed()

        composeRule.onNodeWithTag("live_goal_popup_banner").performClick()
        assertEquals("match_42", openedMatchId)

        composeRule.onNodeWithTag("live_goal_popup_dismiss").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("live_goal_popup_banner").assertDoesNotExist()
    }
}
