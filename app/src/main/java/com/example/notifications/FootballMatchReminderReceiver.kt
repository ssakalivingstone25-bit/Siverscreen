package com.example.notifications

import android.app.job.JobParameters
import android.app.job.JobService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.data.repository.FootballRepository
import com.example.model.FootballLeagueOption
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Offline-capable alarm receiver that loads the saved fixture and pre-cached club crest PNGs
 * directly from device storage and posts the Google-style dual-crest matchup notification.
 */
class FootballMatchReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != ACTION_TRIGGER_MATCH_REMINDER) return
        val matchKey = intent.getStringExtra(EXTRA_MATCH_KEY).orEmpty()
        if (matchKey.isBlank()) return
        val stage = MatchReminderStage.fromCode(intent.getStringExtra(EXTRA_STAGE_CODE))

        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val store = FootballMatchReminderStore(appContext)
                val entry = store.getMatch(matchKey)
                if (entry != null && !entry.hasSent(stage)) {
                    FootballMatchReminderScheduler.dispatchReminderNotification(
                        context = appContext,
                        store = store,
                        entry = entry,
                        stage = stage,
                        allowNetwork = false // Guaranteed offline-safe local disk/fallback rendering
                    )
                }
            } catch (t: Throwable) {
                Log.w(TAG, "Failed to post offline match reminder", t)
            } finally {
                runCatching { pendingResult.finish() }
            }
        }
    }

    companion object {
        private const val TAG = "FootballMatchAlarm"
        const val ACTION_TRIGGER_MATCH_REMINDER = "com.example.silverscreen.ACTION_MATCH_REMINDER"
        const val EXTRA_MATCH_KEY = "extra_match_key"
        const val EXTRA_STAGE_CODE = "extra_stage_code"
    }
}

/**
 * Re-arms scheduled offline match reminders and periodic sync jobs after device reboot or app update.
 */
class FootballBootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) {
            return
        }
        val appContext = context.applicationContext
        runCatching { NewMovieAlertScheduler.schedulePeriodicChecks(appContext) }
        runCatching { FootballMatchReminderScheduler.schedulePeriodicSync(appContext) }

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                FootballMatchReminderScheduler.scheduleAlarmsFromSavedMatches(appContext)
                val dlManager = com.example.data.download.MovieDownloadManager(appContext)
                if (dlManager.hasScheduledNightDownloads()) {
                    com.example.data.download.NightDownloadScheduler.schedule(appContext)
                }
            } catch (t: Throwable) {
                Log.w(TAG, "Boot receiver background rescheduling deferred", t)
            } finally {
                runCatching { pendingResult.finish() }
            }
        }
    }

    private companion object {
        const val TAG = "FootballBootReceiver"
    }
}

/**
 * Periodically syncs Champions League & Premier League fixtures in the background when online,
 * caches club crest icons locally, and arms offline AlarmManager triggers for upcoming kickoffs.
 */
class FootballMatchSyncJobService : JobService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onStartJob(params: JobParameters?): Boolean {
        val appContext = applicationContext
        val store = FootballMatchReminderStore(appContext)
        val alertsWanted = store.isAutoLeagueAlertsEnabled() || store.getFollowedMatchIds().isNotEmpty()
        if (!SilverScreenNotifications.hasNotificationPermission(appContext) || !alertsWanted) {
            runCatching { jobFinished(params, false) }
            return false
        }

        serviceScope.launch {
            var needsReschedule = false
            try {
                val combined = withTimeoutOrNull(20_000L) {
                    val repository = FootballRepository()
                    val uclMatches = repository
                        .getLeagueData(FootballLeagueOption.CHAMPIONS_LEAGUE, forceRefresh = false)
                        .getOrNull()
                        ?.matches
                        .orEmpty()
                    val eplMatches = repository
                        .getLeagueData(FootballLeagueOption.PREMIER_LEAGUE, forceRefresh = false)
                        .getOrNull()
                        ?.matches
                        .orEmpty()
                    uclMatches + eplMatches
                }.orEmpty()

                if (combined.isNotEmpty()) {
                    FootballMatchReminderScheduler.processSyncedMatches(
                        context = appContext,
                        matches = combined,
                        allowImmediateDispatch = true
                    )
                } else {
                    FootballMatchReminderScheduler.scheduleAlarmsFromSavedMatches(appContext)
                }
            } catch (t: Throwable) {
                Log.w(TAG, "Background UCL/EPL fixture sync deferred", t)
                needsReschedule = true
            } finally {
                runCatching { jobFinished(params, needsReschedule) }
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters?): Boolean = false

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
    }

    companion object {
        private const val TAG = "FootballSyncJob"
    }
}
