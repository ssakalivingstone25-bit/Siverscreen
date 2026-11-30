package com.example.data.download

import android.app.AlarmManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.data.local.NightBundleScheduleCalculator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

object NightDownloadScheduler {

    private const val JOB_ID_UNMETERED_DOWNLOADS = 6204
    private const val ALARM_REQUEST_CODE = 6205

    fun schedule(context: Context) {
        val appContext = context.applicationContext
        scheduleUnmeteredJob(appContext)
        scheduleNightBundleAlarm(appContext)
    }

    fun cancel(context: Context) {
        val appContext = context.applicationContext
        val scheduler = appContext.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler
        runCatching { scheduler?.cancel(JOB_ID_UNMETERED_DOWNLOADS) }

        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
        val pi = buildAlarmPendingIntent(
            appContext,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pi != null) {
            runCatching { alarmManager?.cancel(pi) }
            pi.cancel()
        }
    }

    private fun scheduleUnmeteredJob(appContext: Context) {
        val scheduler = appContext.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
        val component = ComponentName(appContext, NightDownloadJobService::class.java)
        val info = JobInfo.Builder(JOB_ID_UNMETERED_DOWNLOADS, component)
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_UNMETERED)
            .setPersisted(true)
            .build()
        runCatching { scheduler.schedule(info) }
    }

    private fun scheduleNightBundleAlarm(appContext: Context) {
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val triggerAt = NightBundleScheduleCalculator.nextNightWindowTriggerMillis()
        val pi = buildAlarmPendingIntent(
            appContext,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        ) ?: return
        runCatching {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
        }
    }

    private fun buildAlarmPendingIntent(context: Context, flags: Int): PendingIntent? {
        val intent = Intent(context, NightDownloadAlarmReceiver::class.java).apply {
            action = NightDownloadAlarmReceiver.ACTION_START_NIGHT_DOWNLOADS
        }
        return runCatching {
            PendingIntent.getBroadcast(context, ALARM_REQUEST_CODE, intent, flags)
        }.getOrNull()
    }
}

class NightDownloadJobService : JobService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onStartJob(params: JobParameters?): Boolean {
        val appContext = applicationContext
        serviceScope.launch {
            try {
                val started = MovieDownloadManager(appContext).processScheduledNightDownloads()
                Log.d(TAG, "Unmetered job processed night downloads: started=$started")
            } catch (t: Throwable) {
                Log.w(TAG, "NightDownloadJobService error", t)
            } finally {
                runCatching { jobFinished(params, false) }
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters?): Boolean = false

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
    }

    private companion object {
        const val TAG = "NightDownloadJob"
    }
}

class NightDownloadAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != ACTION_START_NIGHT_DOWNLOADS) return
        val pending = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val started = MovieDownloadManager(appContext).processScheduledNightDownloads()
                Log.d(TAG, "Night-Bundle alarm processed downloads: started=$started")
            } catch (t: Throwable) {
                Log.w(TAG, "NightDownloadAlarmReceiver error", t)
            } finally {
                runCatching { pending.finish() }
            }
        }
    }

    companion object {
        private const val TAG = "NightDownloadAlarm"
        const val ACTION_START_NIGHT_DOWNLOADS = "com.example.silverscreen.ACTION_NIGHT_DOWNLOADS"
    }
}
