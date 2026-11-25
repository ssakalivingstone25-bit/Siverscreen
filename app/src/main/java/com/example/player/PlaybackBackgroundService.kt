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

class PlaybackBackgroundService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP_PLAYBACK -> {
                ActivePlaybackBridge.triggerStopPlayback()
                stopSelfCleanly()
                return START_NOT_STICKY
            }
            ACTION_TOGGLE_PLAY -> {
                ActivePlaybackBridge.triggerTogglePlayPause()
                if (!ActivePlaybackBridge.isPlayerActive) {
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
                showOrUpdateForeground(
                    title = title,
                    subtitle = subtitle,
                    isPlaying = isPlaying,
                    isLive = isLive
                )
            }
        }
        return START_NOT_STICKY
    }

    private fun showOrUpdateForeground(
        title: String,
        subtitle: String,
        isPlaying: Boolean,
        isLive: Boolean
    ) {
        val notification = SilverScreenNotifications.buildBackgroundPlaybackNotification(
            context = applicationContext,
            title = title,
            subtitle = subtitle,
            isPlaying = isPlaying,
            isLive = isLive
        )
        runCatching {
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
        }.onFailure { err ->
            Log.w(TAG, "Unable to enter foreground mediaPlayback service", err)
            stopSelf()
        }
    }

    private fun stopSelfCleanly() {
        runCatching {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        }
        stopSelf()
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

        fun startOrUpdate(
            context: Context,
            title: String,
            subtitle: String,
            isPlaying: Boolean,
            isLive: Boolean
        ) {
            val intent = Intent(context, PlaybackBackgroundService::class.java).apply {
                action = ACTION_START_OR_UPDATE
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_SUBTITLE, subtitle)
                putExtra(EXTRA_IS_PLAYING, isPlaying)
                putExtra(EXTRA_IS_LIVE, isLive)
            }
            runCatching {
                ContextCompat.startForegroundService(context, intent)
            }.onFailure { err ->
                Log.w(TAG, "Failed to start background playback service", err)
            }
        }

        fun stop(context: Context) {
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
