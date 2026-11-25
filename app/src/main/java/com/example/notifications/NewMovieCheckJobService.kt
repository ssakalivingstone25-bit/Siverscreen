package com.example.notifications

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.util.Log
import com.example.R
import com.example.data.repository.PublishedMovieRepository
import com.example.model.PublishedMovie
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

class NewMovieCheckJobService : JobService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onStartJob(params: JobParameters?): Boolean {
        val appContext = applicationContext
        serviceScope.launch {
            var needsReschedule = false
            try {
                val dbId = appContext.getString(R.string.firestore_database_id)
                val firestore = FirebaseFirestore.getInstance(dbId)
                val snapshot = firestore
                    .collection(PublishedMovieRepository.COLLECTION_PUBLISHED_MOVIES)
                    .whereEqualTo("isPublished", true)
                    .get()
                    .await()

                val liveMovies = snapshot.documents.mapNotNull { doc ->
                    runCatching {
                        doc.toObject(
                            PublishedMovie::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    }.getOrNull()
                }

                val newMovies = NewMovieMonitorStore(appContext).syncAndDetectNewMovies(liveMovies)
                newMovies.forEach { movie ->
                    SilverScreenNotifications.showNewMoviePublishedNotification(appContext, movie)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Background new movie check deferred", e)
                needsReschedule = true
            } finally {
                jobFinished(params, needsReschedule)
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters?): Boolean {
        return true
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
    }

    companion object {
        private const val TAG = "NewMovieCheckJob"
    }
}

object NewMovieAlertScheduler {
    private const val JOB_ID = 6102
    private const val INTERVAL_MS = 15 * 60 * 1000L

    fun schedulePeriodicChecks(context: Context) {
        val appContext = context.applicationContext
        val scheduler = appContext.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
        val existing = scheduler.getPendingJob(JOB_ID)
        if (existing != null) return

        val component = ComponentName(appContext, NewMovieCheckJobService::class.java)
        val jobInfo = JobInfo.Builder(JOB_ID, component)
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
            .setPeriodic(INTERVAL_MS)
            .setPersisted(true)
            .build()

        runCatching {
            scheduler.schedule(jobInfo)
        }
    }
}
