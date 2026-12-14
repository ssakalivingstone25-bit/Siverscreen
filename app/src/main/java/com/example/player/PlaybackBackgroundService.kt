package com.example.player

import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.notifications.SilverScreenNotifications
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Real Android foreground media playback service backed by the system [MediaSession] and
 * [android.app.Notification.MediaStyle]. Provides full lock-screen controls, Quick Settings
 * media card, seek-bar scrubbing, album art, Bluetooth/headset button support, and keeps the
 * notification resumable while paused.
 */
class PlaybackBackgroundService : Service() {

    private var mediaSession: MediaSession? = null
    private var lastArtworkUri: String = ""
    private var lastArtworkBitmap: Bitmap? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureMediaSession()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        isServiceInstanceActive.set(true)
        ensureMediaSession()
        val launchedAsForeground = intent?.getBooleanExtra(EXTRA_STARTED_FOREGROUND, false) == true

        when (intent?.action) {
            ACTION_STOP_PLAYBACK -> {
                if (launchedAsForeground && !isForegroundEntered.get()) {
                    showOrUpdateNotification(
                        title = ActivePlaybackBridge.title.ifBlank { "SilverScreen Audio" },
                        subtitle = ActivePlaybackBridge.subtitle,
                        isPlaying = false,
                        isLive = ActivePlaybackBridge.isLive,
                        forceForeground = true
                    )
                }
                pendingStopRequested.set(false)
                ActivePlaybackBridge.triggerStopPlayback()
                stopSelfCleanly()
                return START_NOT_STICKY
            }

            ACTION_TOGGLE_PLAY -> {
                if (launchedAsForeground && !isForegroundEntered.get()) {
                    showOrUpdateNotification(
                        title = ActivePlaybackBridge.title.ifBlank { "SilverScreen Audio" },
                        subtitle = ActivePlaybackBridge.subtitle,
                        isPlaying = ActivePlaybackBridge.isPlaying,
                        isLive = ActivePlaybackBridge.isLive,
                        forceForeground = true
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
                val nowPlaying = ActivePlaybackBridge.isPlaying
                showOrUpdateNotification(
                    title = ActivePlaybackBridge.title.ifBlank { "SilverScreen Audio" },
                    subtitle = ActivePlaybackBridge.subtitle,
                    isPlaying = nowPlaying,
                    isLive = ActivePlaybackBridge.isLive,
                    forceForeground = nowPlaying
                )
            }

            ACTION_PREV_TRACK -> {
                ActivePlaybackBridge.triggerSkipPrevious()
                showOrUpdateNotification(
                    title = ActivePlaybackBridge.title.ifBlank { "SilverScreen Audio" },
                    subtitle = ActivePlaybackBridge.subtitle,
                    isPlaying = ActivePlaybackBridge.isPlaying,
                    isLive = ActivePlaybackBridge.isLive,
                    forceForeground = ActivePlaybackBridge.isPlaying
                )
            }

            ACTION_NEXT_TRACK -> {
                ActivePlaybackBridge.triggerSkipNext()
                showOrUpdateNotification(
                    title = ActivePlaybackBridge.title.ifBlank { "SilverScreen Audio" },
                    subtitle = ActivePlaybackBridge.subtitle,
                    isPlaying = ActivePlaybackBridge.isPlaying,
                    isLive = ActivePlaybackBridge.isLive,
                    forceForeground = ActivePlaybackBridge.isPlaying
                )
            }

            ACTION_UPDATE_PAUSED -> {
                val title = intent.getStringExtra(EXTRA_TITLE)
                    ?.takeIf { it.isNotBlank() }
                    ?: ActivePlaybackBridge.title.ifBlank { "SilverScreen Audio" }
                val subtitle = intent.getStringExtra(EXTRA_SUBTITLE)
                    ?: ActivePlaybackBridge.subtitle
                val isLive = intent.getBooleanExtra(EXTRA_IS_LIVE, ActivePlaybackBridge.isLive)

                if (isForegroundEntered.get()) {
                    // Detach foreground so Android lets the user swipe away if desired, while keeping Play button alive
                    runCatching {
                        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_DETACH)
                    }
                    isForegroundEntered.set(false)
                }
                showOrUpdateNotification(
                    title = title,
                    subtitle = subtitle,
                    isPlaying = false,
                    isLive = isLive,
                    forceForeground = false
                )
            }

            else -> {
                val title = intent?.getStringExtra(EXTRA_TITLE)
                    ?.takeIf { it.isNotBlank() }
                    ?: ActivePlaybackBridge.title.ifBlank { "SilverScreen Audio" }
                val subtitle = intent?.getStringExtra(EXTRA_SUBTITLE)
                    ?: ActivePlaybackBridge.subtitle
                val isPlaying = intent?.getBooleanExtra(EXTRA_IS_PLAYING, ActivePlaybackBridge.isPlaying)
                    ?: ActivePlaybackBridge.isPlaying
                val isLive = intent?.getBooleanExtra(EXTRA_IS_LIVE, ActivePlaybackBridge.isLive)
                    ?: ActivePlaybackBridge.isLive

                // Satisfy startForegroundService() contract before evaluating pending stop requests
                val entered = showOrUpdateNotification(
                    title = title,
                    subtitle = subtitle,
                    isPlaying = isPlaying,
                    isLive = isLive,
                    forceForeground = true
                )
                if (!entered || pendingStopRequested.getAndSet(false)) {
                    stopSelfCleanly()
                    return START_NOT_STICKY
                }
                if (!isPlaying && isForegroundEntered.get()) {
                    runCatching {
                        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_DETACH)
                    }
                    isForegroundEntered.set(false)
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        serviceScope.cancel()
        releaseMediaSession()
        isServiceInstanceActive.set(false)
        isForegroundEntered.set(false)
        pendingForegroundStart.set(false)
        pendingStopRequested.set(false)
        super.onDestroy()
    }

    private fun ensureMediaSession(): MediaSession {
        mediaSession?.let { return it }
        return MediaSession(this, "SilverScreenMediaSession").apply {
            setCallback(object : MediaSession.Callback() {
                override fun onPlay() {
                    if (!ActivePlaybackBridge.isPlaying) {
                        ActivePlaybackBridge.triggerTogglePlayPause()
                    }
                    refreshAfterSessionAction()
                }

                override fun onPause() {
                    if (ActivePlaybackBridge.isPlaying) {
                        ActivePlaybackBridge.triggerTogglePlayPause()
                    }
                    refreshAfterSessionAction()
                }

                override fun onSkipToNext() {
                    ActivePlaybackBridge.triggerSkipNext()
                    refreshAfterSessionAction()
                }

                override fun onSkipToPrevious() {
                    ActivePlaybackBridge.triggerSkipPrevious()
                    refreshAfterSessionAction()
                }

                override fun onSeekTo(pos: Long) {
                    ActivePlaybackBridge.triggerSeekTo(pos)
                    syncMediaSession(
                        title = ActivePlaybackBridge.title.ifBlank { "SilverScreen Audio" },
                        subtitle = ActivePlaybackBridge.subtitle,
                        isPlaying = ActivePlaybackBridge.isPlaying,
                        isLive = ActivePlaybackBridge.isLive,
                        artwork = lastArtworkBitmap
                    )
                }

                override fun onStop() {
                    ActivePlaybackBridge.triggerStopPlayback()
                    stopSelfCleanly()
                }
            })
            isActive = true
            mediaSession = this
        }
    }

    private fun refreshAfterSessionAction() {
        if (!ActivePlaybackBridge.isPlayerActive) {
            stopSelfCleanly()
            return
        }
        val playing = ActivePlaybackBridge.isPlaying
        showOrUpdateNotification(
            title = ActivePlaybackBridge.title.ifBlank { "SilverScreen Audio" },
            subtitle = ActivePlaybackBridge.subtitle,
            isPlaying = playing,
            isLive = ActivePlaybackBridge.isLive,
            forceForeground = playing
        )
    }

    private fun releaseMediaSession() {
        runCatching {
            mediaSession?.isActive = false
            mediaSession?.release()
        }
        mediaSession = null
        lastArtworkUri = ""
        lastArtworkBitmap = null
    }

    private fun syncMediaSession(
        title: String,
        subtitle: String,
        isPlaying: Boolean,
        isLive: Boolean,
        artwork: Bitmap?
    ) {
        val session = mediaSession ?: return
        val durationMs = if (isLive) -1L else ActivePlaybackBridge.currentDurationMs()
        val positionMs = if (isLive) 0L else ActivePlaybackBridge.currentPositionMs().coerceAtLeast(0L)
        val speed = if (isPlaying) ActivePlaybackBridge.currentPlaybackSpeed() else 0f

        var actions = PlaybackState.ACTION_PLAY or
            PlaybackState.ACTION_PAUSE or
            PlaybackState.ACTION_PLAY_PAUSE or
            PlaybackState.ACTION_STOP
        if (ActivePlaybackBridge.hasSkipControls()) {
            actions = actions or PlaybackState.ACTION_SKIP_TO_PREVIOUS or PlaybackState.ACTION_SKIP_TO_NEXT
        }
        if (ActivePlaybackBridge.canSeek()) {
            actions = actions or PlaybackState.ACTION_SEEK_TO
        }

        val stateBuilder = PlaybackState.Builder()
            .setActions(actions)
            .setState(
                if (isPlaying) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED,
                positionMs,
                speed
            )
        session.setPlaybackState(stateBuilder.build())

        val metaBuilder = MediaMetadata.Builder()
            .putString(MediaMetadata.METADATA_KEY_TITLE, title.ifBlank { "SilverScreen Audio" })
            .putString(MediaMetadata.METADATA_KEY_ARTIST, subtitle.ifBlank { "SilverScreen" })
        if (durationMs > 0L) {
            metaBuilder.putLong(MediaMetadata.METADATA_KEY_DURATION, durationMs)
        }
        if (artwork != null) {
            metaBuilder.putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, artwork)
            metaBuilder.putBitmap(MediaMetadata.METADATA_KEY_ART, artwork)
        }
        session.setMetadata(metaBuilder.build())
        session.isActive = true
    }

    private fun showOrUpdateNotification(
        title: String,
        subtitle: String,
        isPlaying: Boolean,
        isLive: Boolean,
        forceForeground: Boolean
    ): Boolean {
        val artUri = ActivePlaybackBridge.artworkUri
        if (artUri.isNotBlank() && artUri != lastArtworkUri) {
            lastArtworkUri = artUri
            lastArtworkBitmap = null
            serviceScope.launch {
                val bmp = LocalAudioDeviceLoader.loadAlbumArtBitmap(applicationContext, artUri)
                if (bmp != null && lastArtworkUri == artUri && isServiceInstanceActive.get()) {
                    lastArtworkBitmap = bmp
                    syncMediaSession(title, subtitle, ActivePlaybackBridge.isPlaying, isLive, bmp)
                    postNotificationInternal(
                        title = title,
                        subtitle = subtitle,
                        isPlaying = ActivePlaybackBridge.isPlaying,
                        isLive = isLive,
                        artwork = bmp,
                        forceForeground = false
                    )
                }
            }
        } else if (artUri.isBlank()) {
            lastArtworkUri = ""
            lastArtworkBitmap = null
        }

        syncMediaSession(title, subtitle, isPlaying, isLive, lastArtworkBitmap)
        return postNotificationInternal(
            title = title,
            subtitle = subtitle,
            isPlaying = isPlaying,
            isLive = isLive,
            artwork = lastArtworkBitmap,
            forceForeground = forceForeground
        )
    }

    private fun postNotificationInternal(
        title: String,
        subtitle: String,
        isPlaying: Boolean,
        isLive: Boolean,
        artwork: Bitmap?,
        forceForeground: Boolean
    ): Boolean {
        val notification = SilverScreenNotifications.buildBackgroundPlaybackNotification(
            context = applicationContext,
            title = title,
            subtitle = subtitle,
            isPlaying = isPlaying,
            isLive = isLive,
            mediaSessionToken = mediaSession?.sessionToken,
            albumArt = artwork,
            hasSkipControls = ActivePlaybackBridge.hasSkipControls(),
            openAudioPlayerOnTap = ActivePlaybackBridge.isAudioPlayer
        )

        if (!forceForeground && !isForegroundEntered.get()) {
            return runCatching {
                val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                manager.notify(SilverScreenNotifications.NOTIFICATION_ID_PLAYBACK, notification)
                true
            }.getOrDefault(false)
        }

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
        releaseMediaSession()
        runCatching {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        }
        runCatching {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.cancel(SilverScreenNotifications.NOTIFICATION_ID_PLAYBACK)
        }
        runCatching { stopSelf() }
    }

    companion object {
        private const val TAG = "PlaybackBgService"
        const val ACTION_START_OR_UPDATE = "com.example.silverscreen.PLAYBACK_START_UPDATE"
        const val ACTION_UPDATE_PAUSED = "com.example.silverscreen.PLAYBACK_UPDATE_PAUSED"
        const val ACTION_TOGGLE_PLAY = "com.example.silverscreen.PLAYBACK_TOGGLE_PLAY"
        const val ACTION_PREV_TRACK = "com.example.silverscreen.PLAYBACK_PREV_TRACK"
        const val ACTION_NEXT_TRACK = "com.example.silverscreen.PLAYBACK_NEXT_TRACK"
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
                action = if (isPlaying) ACTION_START_OR_UPDATE else ACTION_UPDATE_PAUSED
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_SUBTITLE, subtitle)
                putExtra(EXTRA_IS_PLAYING, isPlaying)
                putExtra(EXTRA_IS_LIVE, isLive)
                putExtra(EXTRA_STARTED_FOREGROUND, isPlaying)
            }
            if (isPlaying) {
                pendingForegroundStart.set(true)
                runCatching {
                    ContextCompat.startForegroundService(context, intent)
                }.onFailure { err ->
                    pendingForegroundStart.set(false)
                    Log.w(TAG, "Failed to start background playback service", err)
                }
            } else if (isServiceInstanceActive.get() || isForegroundEntered.get()) {
                runCatching {
                    context.startService(intent)
                }.onFailure { err ->
                    Log.w(TAG, "Failed to update paused playback notification", err)
                }
            }
        }

        fun stop(context: Context) {
            if (!pendingForegroundStart.get() && !isServiceInstanceActive.get() && !isForegroundEntered.get()) {
                return
            }
            if (pendingForegroundStart.get() && !isForegroundEntered.get()) {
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

        fun createPrevIntent(context: Context): Intent =
            Intent(context, PlaybackBackgroundService::class.java).apply {
                action = ACTION_PREV_TRACK
            }

        fun createNextIntent(context: Context): Intent =
            Intent(context, PlaybackBackgroundService::class.java).apply {
                action = ACTION_NEXT_TRACK
            }

        fun createStopIntent(context: Context): Intent =
            Intent(context, PlaybackBackgroundService::class.java).apply {
                action = ACTION_STOP_PLAYBACK
            }
    }
}
