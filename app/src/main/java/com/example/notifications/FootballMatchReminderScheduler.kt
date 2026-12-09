package com.example.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import com.example.data.repository.FootballRepository
import com.example.model.FootballMatch
import com.example.model.MatchStatusPhase
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

data class DetectedGoalChange(
    val match: FootballMatch,
    val scoringTeamName: String,
    val scoringSideLabel: String,
    val scoreKey: String
)

object FootballMatchReminderScheduler {

    private const val SYNC_JOB_ID = 6103
    private const val SYNC_INTERVAL_MS = 15L * 60L * 1000L
    private const val LIVE_GOAL_POLL_INTERVAL_MS = 15_000L
    private const val LIVE_GOAL_POLL_REQ_CODE = 69_001
    private const val MAX_FAST_SUMMARY_MATCHES = 8

    fun schedulePeriodicSync(context: Context) {
        val appContext = context.applicationContext
        val scheduler = appContext.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
        val existing = scheduler.getPendingJob(SYNC_JOB_ID)
        if (existing != null && existing.intervalMillis <= SYNC_INTERVAL_MS) return
        if (existing != null) {
            runCatching { scheduler.cancel(SYNC_JOB_ID) }
        }

        val component = ComponentName(appContext, FootballMatchSyncJobService::class.java)
        val builder = JobInfo.Builder(SYNC_JOB_ID, component)
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
            .setPeriodic(SYNC_INTERVAL_MS)
            .setPersisted(true)

        runCatching {
            scheduler.schedule(builder.build())
        }
    }

    /**
     * Fetches fresh cache-busted live scoreboards across all monitored competitions, then immediately
     * polls fast single-match /summary endpoints for live tracked fixtures so goals arrive within seconds
     * (even before TV broadcast streams finish encoding).
     */
    suspend fun pollActiveLeaguesForGoals(
        context: Context,
        repository: FootballRepository = FootballRepository(),
        nowMillis: Long = System.currentTimeMillis()
    ): List<FootballMatch> {
        val appContext = context.applicationContext
        val store = FootballMatchReminderStore(appContext)
        val leagues = store.getActiveMonitoredLeagues(nowMillis).toList()

        val scoreboardMatches = coroutineScope {
            leagues.map { code ->
                async {
                    repository.getScoreboardByLeagueCode(code, bypassNetworkCache = true)
                        .getOrDefault(emptyList())
                }
            }.awaitAll().flatten()
        }.distinctBy { "${it.leagueCode}_${it.id}" }

        // Probe direct /summary?event={id} in parallel for active live matches to beat scoreboard CDN lag
        val liveTrackedUnique = scoreboardMatches
            .filter { it.phase == MatchStatusPhase.LIVE && store.isMatchReminderActive(it) }
            .sortedBy { if (it.leagueCode.equals("all", ignoreCase = true)) 1 else 0 }
            .distinctBy { FootballMatchReminderStore.stableMatchKey(it) }
            .take(MAX_FAST_SUMMARY_MATCHES)

        val fastUpdatesById = if (liveTrackedUnique.isNotEmpty()) {
            coroutineScope {
                liveTrackedUnique.map { match ->
                    async {
                        repository.getLiveMatchFastUpdate(match)
                    }
                }.awaitAll().filterNotNull()
                    .associateBy { FootballMatchReminderStore.stableMatchKey(it) }
            }
        } else {
            emptyMap()
        }

        val combined = scoreboardMatches.map { sbMatch ->
            val key = FootballMatchReminderStore.stableMatchKey(sbMatch)
            val fast = fastUpdatesById[key]
            if (fast != null) {
                val sbTotal = (sbMatch.homeScore.toIntOrNull() ?: 0) + (sbMatch.awayScore.toIntOrNull() ?: 0)
                val fastTotal = (fast.homeScore.toIntOrNull() ?: 0) + (fast.awayScore.toIntOrNull() ?: 0)
                if (fastTotal >= sbTotal || fast.phase == MatchStatusPhase.FINISHED) {
                    sbMatch.copy(
                        homeScore = fast.homeScore,
                        awayScore = fast.awayScore,
                        phase = fast.phase,
                        clockLabel = fast.clockLabel.ifBlank { sbMatch.clockLabel },
                        statusLabel = fast.statusLabel.ifBlank { sbMatch.statusLabel },
                        latestGoalText = fast.latestGoalText.ifBlank { sbMatch.latestGoalText },
                        latestGoalTeamId = fast.latestGoalTeamId.ifBlank { sbMatch.latestGoalTeamId }
                    )
                } else {
                    sbMatch
                }
            } else {
                sbMatch
            }
        }

        if (combined.isNotEmpty()) {
            processSyncedMatches(
                context = appContext,
                matches = combined,
                nowMillis = nowMillis,
                allowImmediateDispatch = true
            )
        } else {
            scheduleAlarmsFromSavedMatches(appContext, nowMillis)
        }
        return combined
    }

    /**
     * Persists upcoming UCL / EPL & followed matches locally, pre-caches real team crest PNGs
     * to disk, schedules offline-capable AlarmManager triggers (-60m, -15m, kickoff, live goal poll),
     * and fires immediate real-time alerts for goals and imminent kickoffs.
     */
    fun processSyncedMatches(
        context: Context,
        matches: List<FootballMatch>,
        nowMillis: Long = System.currentTimeMillis(),
        allowImmediateDispatch: Boolean = true
    ) {
        val appContext = context.applicationContext
        val store = FootballMatchReminderStore(appContext)
        val prevEntries = store.getSavedMatches(nowMillis).associateBy { it.matchKey }
        val entries = store.upsertMatches(matches, nowMillis)

        if (allowImmediateDispatch) {
            detectAndDispatchGoalUpdates(
                context = appContext,
                store = store,
                prevEntries = prevEntries,
                incomingMatches = matches,
                nowMillis = nowMillis
            )
        }

        if (entries.isEmpty()) {
            cancelLiveGoalPollAlarm(appContext)
            return
        }

        MatchupBitmapRenderer.precacheCrestsForEntries(appContext, entries)
        scheduleAndDispatchEntries(
            context = appContext,
            store = store,
            entries = entries,
            nowMillis = nowMillis,
            allowNetworkForImmediate = true,
            allowImmediateDispatch = allowImmediateDispatch
        )
        syncLiveGoalPollAlarm(appContext, store, nowMillis)
    }

    /**
     * Re-arms all offline AlarmManager reminders purely from local disk storage (used after reboot
     * or app restart even with zero internet connectivity).
     */
    fun scheduleAlarmsFromSavedMatches(
        context: Context,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        val appContext = context.applicationContext
        val store = FootballMatchReminderStore(appContext)
        val entries = store.getSavedMatches(nowMillis)
        if (entries.isEmpty()) {
            cancelLiveGoalPollAlarm(appContext)
            return
        }

        scheduleAndDispatchEntries(
            context = appContext,
            store = store,
            entries = entries,
            nowMillis = nowMillis,
            allowNetworkForImmediate = false,
            allowImmediateDispatch = true
        )
        syncLiveGoalPollAlarm(appContext, store, nowMillis)
    }

    fun cancelMatchAlarms(context: Context, matchKey: String) {
        val appContext = context.applicationContext
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        MatchReminderStage.entries.forEach { stage ->
            val pi = buildAlarmPendingIntent(
                context = appContext,
                matchKey = matchKey,
                stage = stage,
                flags = PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            if (pi != null) {
                runCatching { alarmManager.cancel(pi) }
                runCatching { pi.cancel() }
            }
        }
    }

    private fun detectAndDispatchGoalUpdates(
        context: Context,
        store: FootballMatchReminderStore,
        prevEntries: Map<String, MatchReminderEntry>,
        incomingMatches: List<FootballMatch>,
        nowMillis: Long
    ) {
        val currentEntriesByKey = store.getSavedMatches(nowMillis).associateBy { it.matchKey }
        incomingMatches.distinctBy { FootballMatchReminderStore.stableMatchKey(it) }.forEach { match ->
            val key = FootballMatchReminderStore.stableMatchKey(match)
            val prevStored = prevEntries[key] ?: return@forEach
            if (!store.isMatchReminderActive(match)) return@forEach

            val detected = detectGoalScoreChange(prevStored, match) ?: return@forEach
            val targetEntry = currentEntriesByKey[key] ?: prevStored
            dispatchGoalUpdateNotification(
                context = context,
                store = store,
                entry = targetEntry,
                match = detected.match,
                scoringTeamName = detected.scoringTeamName,
                scoringSideLabel = detected.scoringSideLabel,
                allowNetwork = true,
                nowMillis = nowMillis
            )
            store.updateLastNotifiedScore(key, detected.scoreKey, nowMillis)
        }
    }

    /**
     * Compares previous stored score snapshot against latest scoreboard match.
     * Fires only on genuine integer goal increases (prevents 0-0 kickoff false alarms and VAR downward drops).
     */
    internal fun detectGoalScoreChange(
        prevStored: MatchReminderEntry?,
        match: FootballMatch
    ): DetectedGoalChange? {
        if (prevStored == null) return null
        if (match.phase == MatchStatusPhase.UPCOMING) return null

        val newHome = match.homeScore.trim().toIntOrNull() ?: return null
        val newAway = match.awayScore.trim().toIntOrNull() ?: return null
        val currentScoreKey = "$newHome-$newAway"
        if (currentScoreKey == prevStored.lastNotifiedScore) return null

        val oldHomeRaw = prevStored.lastHomeScore.trim()
        val oldAwayRaw = prevStored.lastAwayScore.trim()
        val hadNoPreLiveScore = oldHomeRaw.isBlank() || oldHomeRaw == "-" || oldAwayRaw.isBlank() || oldAwayRaw == "-"

        if (hadNoPreLiveScore) {
            // Transitioning from pre-kickoff ("-") to 0-0 is kickoff, NOT a goal.
            if (newHome == 0 && newAway == 0) return null
            val scoringTeam = when {
                newHome > newAway -> match.homeName
                newAway > newHome -> match.awayName
                else -> "${match.homeName} vs ${match.awayName}"
            }
            val sideLabel = when {
                newHome > newAway -> match.homeShort
                newAway > newHome -> match.awayShort
                else -> "GOAL"
            }
            return DetectedGoalChange(match, scoringTeam, sideLabel, currentScoreKey)
        }

        val oldHome = oldHomeRaw.toIntOrNull() ?: return null
        val oldAway = oldAwayRaw.toIntOrNull() ?: return null
        val homeScored = newHome > oldHome
        val awayScored = newAway > oldAway
        if (!homeScored && !awayScored) return null

        val scoringTeam = when {
            homeScored && !awayScored -> match.homeName
            awayScored && !homeScored -> match.awayName
            else -> "${match.homeName} & ${match.awayName}"
        }
        val sideLabel = when {
            homeScored && !awayScored -> match.homeShort
            awayScored && !homeScored -> match.awayShort
            else -> "GOAL"
        }
        return DetectedGoalChange(match, scoringTeam, sideLabel, currentScoreKey)
    }

    private fun scheduleAndDispatchEntries(
        context: Context,
        store: FootballMatchReminderStore,
        entries: List<MatchReminderEntry>,
        nowMillis: Long,
        allowNetworkForImmediate: Boolean,
        allowImmediateDispatch: Boolean
    ) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
        var immediatePostedCount = 0

        entries.forEach { entry ->
            val millisUntilKickoff = entry.kickoffEpochMillis - nowMillis

            // 1. Check if an urgent window (-60m, -15m, or live kickoff) is already open right now
            if (allowImmediateDispatch && immediatePostedCount < 2) {
                val dueStage = determineDueStage(entry, millisUntilKickoff)
                if (dueStage != null) {
                    dispatchReminderNotification(
                        context = context,
                        store = store,
                        entry = entry,
                        stage = dueStage,
                        allowNetwork = allowNetworkForImmediate,
                        nowMillis = nowMillis
                    )
                    immediatePostedCount++
                }
            }

            // 2. Schedule future offline AlarmManager triggers for remaining stages
            if (alarmManager != null) {
                MatchReminderStage.entries.forEach { stage ->
                    val updatedEntry = store.getMatch(entry.matchKey, nowMillis) ?: entry
                    if (updatedEntry.hasSent(stage)) return@forEach

                    val triggerAt = entry.kickoffEpochMillis - stage.leadMillis
                    if (triggerAt > nowMillis + 15_000L) {
                        val pi = buildAlarmPendingIntent(
                            context = context,
                            matchKey = entry.matchKey,
                            stage = stage,
                            flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                        ) ?: return@forEach

                        runCatching {
                            alarmManager.setAndAllowWhileIdle(
                                AlarmManager.RTC_WAKEUP,
                                triggerAt,
                                pi
                            )
                        }
                    }
                }
            }
        }
    }

    fun syncLiveGoalPollAlarm(
        context: Context,
        store: FootballMatchReminderStore = FootballMatchReminderStore(context),
        nowMillis: Long = System.currentTimeMillis()
    ) {
        val appContext = context.applicationContext
        val alertsWanted = store.isAutoLeagueAlertsEnabled() || store.getFollowedMatchIds().isNotEmpty()
        if (!alertsWanted || !SilverScreenNotifications.hasNotificationPermission(appContext)) {
            cancelLiveGoalPollAlarm(appContext)
            return
        }

        val saved = store.getSavedMatches(nowMillis)
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pi = buildLiveGoalPollPendingIntent(
            appContext,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        ) ?: return

        val triggerAt = when {
            store.hasLiveOrImminentMatchWindow(nowMillis) -> nowMillis + LIVE_GOAL_POLL_INTERVAL_MS
            else -> saved
                .map { it.kickoffEpochMillis }
                .filter { it > nowMillis }
                .minOrNull()
                ?.let { nextKickoff -> nextKickoff + 30_000L }
        }

        if (triggerAt != null) {
            runCatching {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
            }
        } else {
            cancelLiveGoalPollAlarm(appContext)
        }
    }

    fun cancelLiveGoalPollAlarm(context: Context) {
        val appContext = context.applicationContext
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pi = buildLiveGoalPollPendingIntent(
            appContext,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        ) ?: return
        runCatching { alarmManager.cancel(pi) }
        runCatching { pi.cancel() }
    }

    internal fun determineDueStage(
        entry: MatchReminderEntry,
        millisUntilKickoff: Long
    ): MatchReminderStage? {
        return when {
            millisUntilKickoff in (-25L * 60_000L)..(90_000L) && !entry.sentKickoff ->
                MatchReminderStage.KICKOFF_LIVE
            millisUntilKickoff in (90_001L)..(20L * 60_000L) && !entry.sent15m ->
                MatchReminderStage.FIFTEEN_MINUTES
            millisUntilKickoff in (20L * 60_000L + 1L)..(65L * 60_000L) && !entry.sent60m ->
                MatchReminderStage.ONE_HOUR
            else -> null
        }
    }

    internal fun dispatchReminderNotification(
        context: Context,
        store: FootballMatchReminderStore,
        entry: MatchReminderEntry,
        stage: MatchReminderStage,
        allowNetwork: Boolean,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        if (entry.hasSent(stage)) return
        runCatching {
            val homeBitmap = MatchupBitmapRenderer.loadCrestBitmapOfflineSafe(
                context = context,
                logoUrl = entry.homeLogoUrl,
                shortCode = entry.homeShort,
                allowNetwork = allowNetwork
            )
            val awayBitmap = MatchupBitmapRenderer.loadCrestBitmapOfflineSafe(
                context = context,
                logoUrl = entry.awayLogoUrl,
                shortCode = entry.awayShort,
                allowNetwork = allowNetwork
            )
            SilverScreenNotifications.showFootballMatchReminderNotification(
                context = context,
                entry = entry,
                stage = stage,
                homeBitmap = homeBitmap,
                awayBitmap = awayBitmap
            )
            store.markStageSent(entry.matchKey, stage, nowMillis)
            if (stage == MatchReminderStage.KICKOFF_LIVE) {
                store.markStageSent(entry.matchKey, MatchReminderStage.ONE_HOUR, nowMillis)
                store.markStageSent(entry.matchKey, MatchReminderStage.FIFTEEN_MINUTES, nowMillis)
            } else if (stage == MatchReminderStage.FIFTEEN_MINUTES) {
                store.markStageSent(entry.matchKey, MatchReminderStage.ONE_HOUR, nowMillis)
            }
        }
    }

    internal fun dispatchGoalUpdateNotification(
        context: Context,
        store: FootballMatchReminderStore,
        entry: MatchReminderEntry,
        match: FootballMatch,
        scoringTeamName: String = "",
        scoringSideLabel: String = "GOAL",
        allowNetwork: Boolean,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        val clockInfo = match.clockLabel.ifBlank { match.statusLabel }.ifBlank { "LIVE" }
        val headline = "GOAL! ${match.homeShort} ${match.homeScore} - ${match.awayScore} ${match.awayShort}"
        val detail = buildList {
            if (scoringTeamName.isNotBlank()) add("$scoringTeamName scores!")
            if (match.latestGoalText.isNotBlank()) add(match.latestGoalText)
            add("${match.leagueName.ifBlank { entry.leagueName }} • $clockInfo")
        }.joinToString(" • ")

        if (store.isInAppGoalPopupEnabled()) {
            FootballGoalAlertBus.emitGoal(
                GoalAlertEvent(
                    id = "${entry.matchKey}_${match.homeScore}_${match.awayScore}_$nowMillis",
                    match = match,
                    scoringSideLabel = scoringSideLabel,
                    headline = headline,
                    detail = detail,
                    timestampMs = nowMillis
                )
            )
        }

        runCatching {
            val homeBitmap = MatchupBitmapRenderer.loadCrestBitmapOfflineSafe(
                context = context,
                logoUrl = entry.homeLogoUrl,
                shortCode = entry.homeShort,
                allowNetwork = allowNetwork
            )
            val awayBitmap = MatchupBitmapRenderer.loadCrestBitmapOfflineSafe(
                context = context,
                logoUrl = entry.awayLogoUrl,
                shortCode = entry.awayShort,
                allowNetwork = allowNetwork
            )
            SilverScreenNotifications.showFootballGoalUpdateNotification(
                context = context,
                entry = entry,
                match = match,
                homeBitmap = homeBitmap,
                awayBitmap = awayBitmap,
                scoringTeamName = scoringTeamName,
                scorerSummary = match.latestGoalText
            )
        }
    }

    fun triggerTestGoalAlert(
        context: Context,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        val appContext = context.applicationContext
        val store = FootballMatchReminderStore(appContext)
        val sampleMatch = FootballMatch(
            id = "test_goal_radar_${nowMillis}",
            leagueCode = "uefa.champions",
            leagueName = "UEFA Champions League",
            homeName = "Arsenal",
            homeShort = "ARS",
            homeLogoUrl = "",
            homeScore = "2",
            awayName = "Real Madrid",
            awayShort = "RMA",
            awayLogoUrl = "",
            awayScore = "1",
            statusLabel = "65'",
            clockLabel = "65'",
            phase = MatchStatusPhase.LIVE,
            venueName = "Emirates Stadium",
            kickoffEpochMillis = nowMillis - 65L * 60_000L,
            broadcastLabel = "SilverScreen Radar",
            latestGoalText = "65' • Bukayo Saka"
        )
        val entry = MatchReminderEntry(
            matchKey = sampleMatch.id,
            matchId = sampleMatch.id,
            leagueCode = sampleMatch.leagueCode,
            leagueName = sampleMatch.leagueName,
            homeName = sampleMatch.homeName,
            homeShort = sampleMatch.homeShort,
            homeLogoUrl = sampleMatch.homeLogoUrl,
            awayName = sampleMatch.awayName,
            awayShort = sampleMatch.awayShort,
            awayLogoUrl = sampleMatch.awayLogoUrl,
            kickoffEpochMillis = sampleMatch.kickoffEpochMillis,
            venueName = sampleMatch.venueName,
            broadcastLabel = sampleMatch.broadcastLabel
        )
        dispatchGoalUpdateNotification(
            context = appContext,
            store = store,
            entry = entry,
            match = sampleMatch,
            scoringTeamName = "Arsenal",
            scoringSideLabel = "ARS",
            allowNetwork = false,
            nowMillis = nowMillis
        )
    }

    private fun buildAlarmPendingIntent(
        context: Context,
        matchKey: String,
        stage: MatchReminderStage,
        flags: Int
    ): PendingIntent? {
        val intent = Intent(context, FootballMatchReminderReceiver::class.java).apply {
            action = FootballMatchReminderReceiver.ACTION_TRIGGER_MATCH_REMINDER
            putExtra(FootballMatchReminderReceiver.EXTRA_MATCH_KEY, matchKey)
            putExtra(FootballMatchReminderReceiver.EXTRA_STAGE_CODE, stage.code)
        }
        val reqCode = ((matchKey + "_" + stage.code).hashCode() and 0x0FFF_FFFF) + 20_000
        return runCatching { PendingIntent.getBroadcast(context, reqCode, intent, flags) }.getOrNull()
    }

    private fun buildLiveGoalPollPendingIntent(
        context: Context,
        flags: Int
    ): PendingIntent? {
        val intent = Intent(context, FootballMatchReminderReceiver::class.java).apply {
            action = FootballMatchReminderReceiver.ACTION_POLL_LIVE_GOALS
        }
        return runCatching {
            PendingIntent.getBroadcast(context, LIVE_GOAL_POLL_REQ_CODE, intent, flags)
        }.getOrNull()
    }
}
