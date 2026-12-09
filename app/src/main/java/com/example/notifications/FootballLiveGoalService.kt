package com.example.notifications

import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.ServiceCompat
import com.example.data.repository.FootballRepository
import com.example.model.MatchStatusPhase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Lightweight Play-compliant dataSync foreground service active only while live/imminent
 * followed football matches are underway so goal alerts push in real time (~20s) even when
 * the app is backgrounded or closed.
 */
class FootballLiveGoalService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var pollJob: Job? = null
    private val repository = FootballRepository()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP_LIVE_RADAR) {
            pollJob?.cancel()
            runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
            stopSelf()
            return START_NOT_STICKY
        }

        val store = FootballMatchReminderStore(applicationContext)
        val saved = store.getSavedMatches()
        val liveCount = saved.count {
            val now = System.currentTimeMillis()
            now >= it.kickoffEpochMillis - 60_000L
        }

        val notification = SilverScreenNotifications.buildLiveGoalMonitorNotification(
            context = applicationContext,
            trackedMatchesCount = saved.size.coerceAtLeast(1),
            liveMatchesCount = liveCount,
            stopPendingIntent = createStopPendingIntent(applicationContext)
        )

        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        } else {
            0
        }
        runCatching {
            ServiceCompat.startForeground(
                this,
                SilverScreenNotifications.NOTIFICATION_ID_LIVE_GOAL_MONITOR,
                notification,
                fgsType
            )
        }.onFailure { err ->
            Log.w(TAG, "Unable to enter foreground for live goal radar", err)
            stopSelf()
            return START_NOT_STICKY
        }

        startPollingLoop()
        return START_STICKY
    }

    private fun startPollingLoop() {
        if (pollJob?.isActive == true) return
        pollJob = serviceScope.launch {
            while (isActive) {
                val now = System.currentTimeMillis()
                val store = FootballMatchReminderStore(applicationContext)
                val alertsWanted = store.isAutoLeagueAlertsEnabled() || store.getFollowedMatchIds().isNotEmpty()
                if (!alertsWanted || !SilverScreenNotifications.hasNotificationPermission(applicationContext)) {
                    break
                }

                val synced = runCatching {
                    FootballMatchReminderScheduler.pollActiveLeaguesForGoals(
                        context = applicationContext,
                        repository = repository,
                        nowMillis = now
                    )
                }.getOrDefault(emptyList())

                val refreshedSaved = store.getSavedMatches()
                val hasActiveWindow = store.hasLiveOrImminentMatchWindow() ||
                    synced.any { it.phase == MatchStatusPhase.LIVE && store.isMatchReminderActive(it) }

                if (!hasActiveWindow) {
                    // Stop cleanly outside live matchdays to conserve battery
                    break
                }

                val liveCount = synced.count { it.phase == MatchStatusPhase.LIVE }
                    .takeIf { it > 0 }
                    ?: refreshedSaved.count { System.currentTimeMillis() >= it.kickoffEpochMillis }

                val updatedNotification = SilverScreenNotifications.buildLiveGoalMonitorNotification(
                    context = applicationContext,
                    trackedMatchesCount = refreshedSaved.size.coerceAtLeast(liveCount).coerceAtLeast(1),
                    liveMatchesCount = liveCount,
                    stopPendingIntent = createStopPendingIntent(applicationContext)
                )
                SilverScreenNotifications.safeNotify(
                    applicationContext,
                    SilverScreenNotifications.NOTIFICATION_ID_LIVE_GOAL_MONITOR,
                    updatedNotification
                )

                val delayMs = if (liveCount > 0) LIVE_POLL_INTERVAL_MS else IMMINENT_POLL_INTERVAL_MS
                delay(delayMs)
            }

            runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
            stopSelf()
        }
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        pollJob?.cancel()
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        stopSelf()
    }

    override fun onDestroy() {
        pollJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "FootballLiveGoalSvc"
        private const val ACTION_START_LIVE_RADAR = "com.example.silverscreen.ACTION_START_LIVE_GOAL_RADAR"
        private const val ACTION_STOP_LIVE_RADAR = "com.example.silverscreen.ACTION_STOP_LIVE_GOAL_RADAR"
        private const val LIVE_POLL_INTERVAL_MS = 4_000L
        private const val IMMINENT_POLL_INTERVAL_MS = 12_000L

        fun startIfNeeded(context: Context, forceActiveWindowCheck: Boolean = true) {
            val appCtx = context.applicationContext
            val store = FootballMatchReminderStore(appCtx)
            val alertsWanted = store.isAutoLeagueAlertsEnabled() || store.getFollowedMatchIds().isNotEmpty()
            if (!alertsWanted || !SilverScreenNotifications.hasNotificationPermission(appCtx)) {
                stop(appCtx)
                return
            }
            if (forceActiveWindowCheck && !store.hasLiveOrImminentMatchWindow()) {
                return
            }
            val intent = Intent(appCtx, FootballLiveGoalService::class.java).apply {
                action = ACTION_START_LIVE_RADAR
            }
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    appCtx.startForegroundService(intent)
                } else {
                    appCtx.startService(intent)
                }
            }
        }

        fun stop(context: Context) {
            val appCtx = context.applicationContext
            val intent = Intent(appCtx, FootballLiveGoalService::class.java).apply {
                action = ACTION_STOP_LIVE_RADAR
            }
            runCatching { appCtx.stopService(intent) }
        }

        private fun createStopPendingIntent(context: Context): PendingIntent {
            val stopIntent = Intent(context, FootballLiveGoalService::class.java).apply {
                action = ACTION_STOP_LIVE_RADAR
            }
            return PendingIntent.getService(
                context,
                406,
                stopIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
    }
}
