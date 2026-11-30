package com.example.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import com.example.model.FootballMatch
import com.example.model.MatchStatusPhase

object FootballMatchReminderScheduler {

    private const val SYNC_JOB_ID = 6103
    private const val SYNC_INTERVAL_MS = 60L * 60L * 1000L

    fun schedulePeriodicSync(context: Context) {
        val appContext = context.applicationContext
        val scheduler = appContext.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
        val existing = scheduler.getPendingJob(SYNC_JOB_ID)
        if (existing != null && existing.intervalMillis >= SYNC_INTERVAL_MS) return
        if (existing != null) {
            runCatching { scheduler.cancel(SYNC_JOB_ID) }
        }

        val component = ComponentName(appContext, FootballMatchSyncJobService::class.java)
        val builder = JobInfo.Builder(SYNC_JOB_ID, component)
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
            .setPeriodic(SYNC_INTERVAL_MS)
            .setPersisted(true)
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            builder.setRequiresBatteryNotLow(true)
        }

        runCatching {
            scheduler.schedule(builder.build())
        }
    }

    /**
     * Persists upcoming UCL / EPL & followed matches locally, pre-caches real team crest PNGs
     * to disk, schedules offline-capable AlarmManager triggers (-60m, -15m, kickoff), and
     * fires immediate alerts for matches starting right away.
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
        if (entries.isEmpty()) return

        MatchupBitmapRenderer.precacheCrestsForEntries(appContext, entries)
        scheduleAndDispatchEntries(
            context = appContext,
            store = store,
            entries = entries,
            prevEntries = prevEntries,
            incomingMatches = matches,
            nowMillis = nowMillis,
            allowNetworkForImmediate = true,
            allowImmediateDispatch = allowImmediateDispatch
        )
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
        if (entries.isEmpty()) return

        scheduleAndDispatchEntries(
            context = appContext,
            store = store,
            entries = entries,
            prevEntries = emptyMap(),
            incomingMatches = emptyList(),
            nowMillis = nowMillis,
            allowNetworkForImmediate = false,
            allowImmediateDispatch = true
        )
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

    private fun scheduleAndDispatchEntries(
        context: Context,
        store: FootballMatchReminderStore,
        entries: List<MatchReminderEntry>,
        prevEntries: Map<String, MatchReminderEntry>,
        incomingMatches: List<FootballMatch>,
        nowMillis: Long,
        allowNetworkForImmediate: Boolean,
        allowImmediateDispatch: Boolean
    ) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
        var immediatePostedCount = 0

        entries.forEach { entry ->
            val match = incomingMatches.firstOrNull { FootballMatchReminderStore.stableMatchKey(it) == entry.matchKey }
            val millisUntilKickoff = entry.kickoffEpochMillis - nowMillis

            // 1. Detect live goal / score updates during ongoing matches (Google sports score style)
            if (match != null && match.phase == MatchStatusPhase.LIVE && allowImmediateDispatch && immediatePostedCount < 2) {
                val currentScoreKey = "${match.homeScore}-${match.awayScore}"
                val prevStored = prevEntries[entry.matchKey]
                val prevScoreKey = if (prevStored != null) "${prevStored.lastHomeScore}-${prevStored.lastAwayScore}" else ""
                val lastNotified = prevStored?.lastNotifiedScore.orEmpty()

                val isGoalOrScoreChange = match.homeScore.isNotBlank() && match.awayScore.isNotBlank() &&
                    match.homeScore != "-" && match.awayScore != "-" &&
                    currentScoreKey != prevScoreKey && currentScoreKey != lastNotified &&
                    prevScoreKey.isNotBlank() && prevScoreKey != "- -"

                if (isGoalOrScoreChange) {
                    dispatchGoalUpdateNotification(
                        context = context,
                        store = store,
                        entry = entry,
                        match = match,
                        allowNetwork = allowNetworkForImmediate,
                        nowMillis = nowMillis
                    )
                    store.updateLastNotifiedScore(entry.matchKey, currentScoreKey, nowMillis)
                    immediatePostedCount++
                }
            }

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
            // If kickoff fired directly, mark earlier pre-kickoff windows sent so stale alarms don't fire later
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
        allowNetwork: Boolean,
        nowMillis: Long = System.currentTimeMillis()
    ) {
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
                awayBitmap = awayBitmap
            )
        }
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
}
