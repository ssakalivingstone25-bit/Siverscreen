package com.example.player

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.notifications.SilverScreenNotifications
import java.util.concurrent.atomic.AtomicBoolean

class PlaybackBackgroundService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        isServiceInstanceActive.set(true)
        val launchedAsForeground = intent?.getBooleanExtra(EXTRA_STARTED_FOREGROUND, false) == true

        when (intent?.action) {
            ACTION_STOP_PLAYBACK -> {
                if (launchedAsForeground && !isForegroundEntered.get()) {
                    showOrUpdateForeground(
                        title = ActivePlaybackBridge.title.ifBlank { "SilverScreen Playback" },
                        subtitle = ActivePlaybackBridge.subtitle,
                        isPlaying = false,
                        isLive = ActivePlaybackBridge.isLive
                    )
                }
                pendingStopRequested.set(false)
                ActivePlaybackBridge.triggerStopPlayback()
                stopSelfCleanly()
                return START_NOT_STICKY
            }

            ACTION_TOGGLE_PLAY -> {
                if (launchedAsForeground && !isForegroundEntered.get()) {
                    showOrUpdateForeground(
                        title = ActivePlaybackBridge.title.ifBlank { "SilverScreen Playback" },
                        subtitle = ActivePlaybackBridge.subtitle,
                        isPlaying = ActivePlaybackBridge.isPlaying,
                        isLive = ActivePlaybackBridge.isLive
                    )
                }
                ActivePlaybackBridge.triggerTogglePlayPause()
                if (!ActivePlaybackBridge.isPlayerActive ||
                    !isServiceInstanceActive.get() ||
                    pendingStopRequested.getAndSet(false)
                ) {
                    stopSelfCleanly()
                    return START_NOT_STICKY
                }
                showOrUpdateForeground(
                    title = ActivePlaybackBridge.title.ifBlank { "SilverScreen Playback" },
                    subtitle = ActivePlaybackBridge.subtitle,
                    isPlaying = !ActivePlaybackBridge.isPlaying,
                    isLive = ActivePlaybackBridge.isLive
                )
            }

            else -> {
                val title = intent?.getStringExtra(EXTRA_TITLE)
                    ?.takeIf { it.isNotBlank() }
                    ?: ActivePlaybackBridge.title.ifBlank { "SilverScreen Playback" }
                val subtitle = intent?.getStringExtra(EXTRA_SUBTITLE)
                    ?: ActivePlaybackBridge.subtitle
                val isPlaying = intent?.getBooleanExtra(EXTRA_IS_PLAYING, ActivePlaybackBridge.isPlaying)
                    ?: ActivePlaybackBridge.isPlaying
                val isLive = intent?.getBooleanExtra(EXTRA_IS_LIVE, ActivePlaybackBridge.isLive)
                    ?: ActivePlaybackBridge.isLive

                // Satisfy startForegroundService() contract before evaluating pending stop requests
                val entered = showOrUpdateForeground(
                    title = title,
                    subtitle = subtitle,
                    isPlaying = isPlaying,
                    isLive = isLive
                )
                if (!entered || pendingStopRequested.getAndSet(false)) {
                    stopSelfCleanly()
                    return START_NOT_STICKY
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        isServiceInstanceActive.set(false)
        isForegroundEntered.set(false)
        pendingForegroundStart.set(false)
        pendingStopRequested.set(false)
        super.onDestroy()
    }

    private fun showOrUpdateForeground(
        title: String,
        subtitle: String,
        isPlaying: Boolean,
        isLive: Boolean
    ): Boolean {
        val notification = SilverScreenNotifications.buildBackgroundPlaybackNotification(
            context = applicationContext,
            title = title,
            subtitle = subtitle,
            isPlaying = isPlaying,
            isLive = isLive
        )
        return runCatching {
            val fgType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            } else {
                0
            }
            ServiceCompat.startForeground(
                this,
                SilverScreenNotifications.NOTIFICATION_ID_PLAYBACK,
                notification,
                fgType
            )
            isForegroundEntered.set(true)
            pendingForegroundStart.set(false)
            true
        }.onFailure { err ->
            Log.w(TAG, "Unable to enter foreground mediaPlayback service", err)
            isForegroundEntered.set(false)
            pendingForegroundStart.set(false)
            stopSelfCleanly()
        }.getOrDefault(false)
    }

    private fun stopSelfCleanly() {
        pendingStopRequested.set(false)
        pendingForegroundStart.set(false)
        isForegroundEntered.set(false)
        isServiceInstanceActive.set(false)
        runCatching {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        }
        runCatching { stopSelf() }
    }

    companion object {
        private const val TAG = "PlaybackBgService"
        const val ACTION_START_OR_UPDATE = "com.example.silverscreen.PLAYBACK_START_UPDATE"
        const val ACTION_TOGGLE_PLAY = "com.example.silverscreen.PLAYBACK_TOGGLE_PLAY"
        const val ACTION_STOP_PLAYBACK = "com.example.silverscreen.PLAYBACK_STOP"

        private const val EXTRA_TITLE = "extra_playback_title"
        private const val EXTRA_SUBTITLE = "extra_playback_subtitle"
        private const val EXTRA_IS_PLAYING = "extra_playback_is_playing"
        private const val EXTRA_IS_LIVE = "extra_playback_is_live"
        private const val EXTRA_STARTED_FOREGROUND = "extra_started_foreground"

        private val pendingForegroundStart = AtomicBoolean(false)
        private val isServiceInstanceActive = AtomicBoolean(false)
        private val isForegroundEntered = AtomicBoolean(false)
        private val pendingStopRequested = AtomicBoolean(false)

        internal fun resetTrackingForTests() {
            pendingForegroundStart.set(false)
            isServiceInstanceActive.set(false)
            isForegroundEntered.set(false)
            pendingStopRequested.set(false)
        }

        internal fun hasPendingOrActiveService(): Boolean =
            pendingForegroundStart.get() || isServiceInstanceActive.get() || isForegroundEntered.get()

        fun startOrUpdate(
            context: Context,
            title: String,
            subtitle: String,
            isPlaying: Boolean,
            isLive: Boolean
        ) {
            pendingStopRequested.set(false)
            val intent = Intent(context, PlaybackBackgroundService::class.java).apply {
                action = ACTION_START_OR_UPDATE
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_SUBTITLE, subtitle)
                putExtra(EXTRA_IS_PLAYING, isPlaying)
                putExtra(EXTRA_IS_LIVE, isLive)
                putExtra(EXTRA_STARTED_FOREGROUND, true)
            }
            pendingForegroundStart.set(true)
            runCatching {
                ContextCompat.startForegroundService(context, intent)
            }.onFailure { err ->
                pendingForegroundStart.set(false)
                Log.w(TAG, "Failed to start background playback service", err)
            }
        }

        fun stop(context: Context) {
            if (!pendingForegroundStart.get() && !isServiceInstanceActive.get() && !isForegroundEntered.get()) {
                return
            }
            if (pendingForegroundStart.get() && !isForegroundEntered.get()) {
                // Service start is still queued on the main thread; defer stop until onStartCommand calls startForeground()
                pendingStopRequested.set(true)
                return
            }
            pendingStopRequested.set(false)
            pendingForegroundStart.set(false)
            isForegroundEntered.set(false)
            isServiceInstanceActive.set(false)
            runCatching {
                context.stopService(Intent(context, PlaybackBackgroundService::class.java))
            }
        }

        fun createTogglePlayIntent(context: Context): Intent =
            Intent(context, PlaybackBackgroundService::class.java).apply {
                action = ACTION_TOGGLE_PLAY
            }

        fun createStopIntent(context: Context): Intent =
            Intent(context, PlaybackBackgroundService::class.java).apply {
                action = ACTION_STOP_PLAYBACK
            }
    }
}
