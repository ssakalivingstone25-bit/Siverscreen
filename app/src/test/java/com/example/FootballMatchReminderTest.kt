package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.model.FootballLeagueOption
import com.example.model.FootballMatch
import com.example.model.MatchStatusPhase
import com.example.notifications.FootballMatchReminderScheduler
import com.example.notifications.FootballMatchReminderStore
import com.example.notifications.MatchReminderStage
import com.example.notifications.MatchupBitmapRenderer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FootballMatchReminderTest {

    private lateinit var context: Context
    private lateinit var store: FootballMatchReminderStore

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("silverscreen_football_reminders", Context.MODE_PRIVATE)
            .edit().clear().commit()
        store = FootballMatchReminderStore(context)
    }

    private fun sampleMatch(
        id: String,
        leagueCode: String,
        leagueName: String,
        home: String,
        homeShort: String,
        away: String,
        awayShort: String,
        kickoffMillis: Long,
        phase: MatchStatusPhase = MatchStatusPhase.UPCOMING
    ) = FootballMatch(
        id = id,
        leagueCode = leagueCode,
        leagueName = leagueName,
        homeName = home,
        homeShort = homeShort,
        homeLogoUrl = "",
        homeScore = if (phase == MatchStatusPhase.UPCOMING) "-" else "1",
        awayName = away,
        awayShort = awayShort,
        awayLogoUrl = "",
        awayScore = if (phase == MatchStatusPhase.UPCOMING) "-" else "0",
        statusLabel = "Today • 20:00",
        clockLabel = "",
        phase = phase,
        venueName = "Stamford Bridge",
        kickoffEpochMillis = kickoffMillis,
        broadcastLabel = ""
    )

    @Test
    fun `auto tracks Champions League and Premier League offline and respects per match toggle`() {
        val now = 1_760_000_000_000L
        val uclMatch = sampleMatch(
            id = "ucl_101",
            leagueCode = FootballLeagueOption.CHAMPIONS_LEAGUE.apiCode,
            leagueName = "UEFA Champions League",
            home = "Chelsea",
            homeShort = "CHE",
            away = "Real Madrid",
            awayShort = "RMA",
            kickoffMillis = now + 50L * 60_000L
        )
        val eplMatch = sampleMatch(
            id = "epl_202",
            leagueCode = FootballLeagueOption.PREMIER_LEAGUE.apiCode,
            leagueName = "English Premier League",
            home = "Arsenal",
            homeShort = "ARS",
            away = "Liverpool",
            awayShort = "LIV",
            kickoffMillis = now + 3L * 60L * 60_000L
        )
        val laLigaMatch = sampleMatch(
            id = "esp_303",
            leagueCode = FootballLeagueOption.LA_LIGA.apiCode,
            leagueName = "LaLiga",
            home = "Barcelona",
            homeShort = "BAR",
            away = "Sevilla",
            awayShort = "SEV",
            kickoffMillis = now + 4L * 60L * 60_000L
        )

        assertTrue(store.isMatchReminderActive(uclMatch))
        assertTrue(store.isMatchReminderActive(eplMatch))
        assertFalse(store.isMatchReminderActive(laLigaMatch))

        val saved = store.upsertMatches(listOf(uclMatch, eplMatch, laLigaMatch), nowMillis = now)
        assertEquals(2, saved.size)

        // Toggle La Liga match ON explicitly
        assertTrue(store.toggleMatchReminder(laLigaMatch))
        assertTrue(store.isMatchReminderActive(laLigaMatch))

        // Toggle UCL match OFF (mutes it)
        assertFalse(store.toggleMatchReminder(uclMatch))
        assertFalse(store.isMatchReminderActive(uclMatch))
    }

    @Test
    fun `selects urgent pre-kickoff and kickoff notification stages without duplicates`() {
        val now = 1_760_000_000_000L
        val chelseaMatch = sampleMatch(
            id = "epl_chelsea_45m",
            leagueCode = FootballLeagueOption.PREMIER_LEAGUE.apiCode,
            leagueName = "Premier League",
            home = "Chelsea",
            homeShort = "CHE",
            away = "Manchester City",
            awayShort = "MCI",
            kickoffMillis = now + 45L * 60_000L
        )
        val saved = store.upsertMatches(listOf(chelseaMatch), nowMillis = now)
        val entry = saved.first()

        // 45 minutes out -> ONE_HOUR stage
        assertEquals(
            MatchReminderStage.ONE_HOUR,
            FootballMatchReminderScheduler.determineDueStage(entry, 45L * 60_000L)
        )
        val after60m = store.markStageSent(entry.matchKey, MatchReminderStage.ONE_HOUR, nowMillis = now)!!
        assertNull(FootballMatchReminderScheduler.determineDueStage(after60m, 45L * 60_000L))

        // 12 minutes out -> FIFTEEN_MINUTES stage
        assertEquals(
            MatchReminderStage.FIFTEEN_MINUTES,
            FootballMatchReminderScheduler.determineDueStage(after60m, 12L * 60_000L)
        )
        val after15m = store.markStageSent(entry.matchKey, MatchReminderStage.FIFTEEN_MINUTES, nowMillis = now)!!

        // Kickoff time -> KICKOFF_LIVE stage
        assertEquals(
            MatchReminderStage.KICKOFF_LIVE,
            FootballMatchReminderScheduler.determineDueStage(after15m, 0L)
        )
        val afterKickoff = store.markStageSent(entry.matchKey, MatchReminderStage.KICKOFF_LIVE, nowMillis = now)!!
        assertNull(FootballMatchReminderScheduler.determineDueStage(afterKickoff, 0L))
    }

    @Test
    fun `renders offline fallback crests and dual team matchup bitmap without network`() {
        val homeBmp = MatchupBitmapRenderer.loadCrestBitmapOfflineSafe(
            context = context,
            logoUrl = "",
            shortCode = "CHE",
            allowNetwork = false
        )
        val awayBmp = MatchupBitmapRenderer.loadCrestBitmapOfflineSafe(
            context = context,
            logoUrl = "",
            shortCode = "ARS",
            allowNetwork = false
        )
        val dualIcon = MatchupBitmapRenderer.createDualCrestLargeIcon(homeBmp, awayBmp)

        assertNotNull(homeBmp)
        assertNotNull(awayBmp)
        assertEquals(192, dualIcon.width)
        assertEquals(192, dualIcon.height)
    }

    @Test
    fun `schedules offline alarms safely from saved matches`() {
        val now = 1_760_000_000_000L
        val futureUcl = sampleMatch(
            id = "ucl_future",
            leagueCode = FootballLeagueOption.CHAMPIONS_LEAGUE.apiCode,
            leagueName = "UEFA Champions League",
            home = "Chelsea",
            homeShort = "CHE",
            away = "Bayern Munich",
            awayShort = "BAY",
            kickoffMillis = now + 2L * 60L * 60_000L
        )
        FootballMatchReminderScheduler.processSyncedMatches(
            context = context,
            matches = listOf(futureUcl),
            nowMillis = now,
            allowImmediateDispatch = false
        )
        FootballMatchReminderScheduler.scheduleAlarmsFromSavedMatches(
            context = context,
            nowMillis = now
        )
        assertEquals(1, store.getSavedMatches(now).size)
    }
}
