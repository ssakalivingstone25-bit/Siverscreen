package com.example.player

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.example.model.AudiusTrack
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class MusicPlaybackState(
    val activeTrack: AudiusTrack? = null,
    val queue: List<AudiusTrack> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val isMuted: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val errorMessage: String? = null
) {
    val progressFraction: Float
        get() {
            val effectiveDur = durationMs.takeIf { it > 0L }
                ?: ((activeTrack?.durationSeconds ?: 0) * 1000L)
            if (effectiveDur <= 0L) return 0f
            return (positionMs.toFloat() / effectiveDur.toFloat()).coerceIn(0f, 1f)
        }
}

@OptIn(UnstableApi::class)
object MusicAudioManager {

    private var appContext: Context? = null
    private var exoPlayer: ExoPlayer? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    private val _state = MutableStateFlow(MusicPlaybackState())
    val state: StateFlow<MusicPlaybackState> = _state.asStateFlow()

    private val progressTicker = object : Runnable {
        override fun run() {
            val player = exoPlayer
            val active = _state.value.activeTrack
            if (player != null && active != null) {
                val pos = runCatching { player.currentPosition.coerceAtLeast(0L) }.getOrDefault(0L)
                val dur = runCatching { player.duration.takeIf { it > 0L } ?: 0L }.getOrDefault(0L)
                _state.value = _state.value.copy(
                    positionMs = pos,
                    durationMs = dur
                )
                if (_state.value.isPlaying || _state.value.isBuffering) {
                    mainHandler.postDelayed(this, 500L)
                }
            }
        }
    }

    fun playTrack(
        context: Context,
        track: AudiusTrack,
        queue: List<AudiusTrack> = listOf(track)
    ) {
        val ctx = context.applicationContext
        appContext = ctx
        val current = _state.value

        if (current.activeTrack?.id == track.id && exoPlayer != null) {
            togglePlayPause()
            return
        }

        val cleanUrl = track.streamUrl.trim()
        if (cleanUrl.isBlank()) {
            _state.value = current.copy(
                activeTrack = track,
                isPlaying = false,
                isBuffering = false,
                errorMessage = "Audio stream URL is unavailable."
            )
            return
        }

        // Prevent simultaneous Radio + Music audio overlap
        if (RadioAudioManager.state.value.activeStation != null) {
            RadioAudioManager.stop()
        }

        val normalizedQueue = queue.ifEmpty { listOf(track) }
        val resolvedIndex = normalizedQueue.indexOfFirst { it.id == track.id }.let { idx ->
            if (idx >= 0) idx else 0
        }

        val player = runCatching { ensurePlayer(ctx) }.getOrNull() ?: return
        _state.value = MusicPlaybackState(
            activeTrack = track,
            queue = normalizedQueue,
            currentIndex = resolvedIndex,
            isPlaying = false,
            isBuffering = true,
            isMuted = current.isMuted,
            positionMs = 0L,
            durationMs = (track.durationSeconds * 1000L).coerceAtLeast(0L),
            errorMessage = null
        )

        registerMusicBridge(track, isPlayingNow = false)

        runCatching {
            player.volume = if (current.isMuted) 0f else 1f
            player.setMediaItem(MediaItem.fromUri(cleanUrl))
            player.prepare()
            player.playWhenReady = true
            scheduleProgressTicker()
        }.onFailure {
            _state.value = _state.value.copy(
                isPlaying = false,
                isBuffering = false,
                errorMessage = "Unable to play this track right now."
            )
        }
    }

    fun playNext() {
        val ctx = appContext ?: return
        val current = _state.value
        val queue = current.queue
        if (queue.isEmpty()) return
        val nextIndex = (current.currentIndex + 1).let { idx ->
            if (idx in queue.indices) idx else 0
        }
        val nextTrack = queue[nextIndex]
        if (nextTrack.id == current.activeTrack?.id && queue.size == 1) {
            exoPlayer?.seekTo(0L)
            exoPlayer?.play()
            return
        }
        playTrackForceNew(ctx, nextTrack, queue, nextIndex)
    }

    fun playPrevious() {
        val ctx = appContext ?: return
        val current = _state.value
        val queue = current.queue
        if (queue.isEmpty()) return
        if ((exoPlayer?.currentPosition ?: 0L) > 4_000L || queue.size == 1) {
            exoPlayer?.seekTo(0L)
            return
        }
        val prevIndex = if (current.currentIndex > 0) current.currentIndex - 1 else queue.lastIndex
        playTrackForceNew(ctx, queue[prevIndex], queue, prevIndex)
    }

    private fun playTrackForceNew(
        context: Context,
        track: AudiusTrack,
        queue: List<AudiusTrack>,
        index: Int
    ) {
        val player = runCatching { ensurePlayer(context) }.getOrNull() ?: return
        val muted = _state.value.isMuted
        _state.value = MusicPlaybackState(
            activeTrack = track,
            queue = queue,
            currentIndex = index,
            isPlaying = false,
            isBuffering = true,
            isMuted = muted,
            positionMs = 0L,
            durationMs = (track.durationSeconds * 1000L).coerceAtLeast(0L),
            errorMessage = null
        )
        registerMusicBridge(track, isPlayingNow = false)
        runCatching {
            player.volume = if (muted) 0f else 1f
            player.setMediaItem(MediaItem.fromUri(track.streamUrl.trim()))
            player.prepare()
            player.playWhenReady = true
            scheduleProgressTicker()
        }
    }

    fun togglePlayPause() {
        val player = exoPlayer ?: return
        val track = _state.value.activeTrack ?: return
        runCatching {
            if (player.isPlaying) {
                player.pause()
                appContext?.let { PlaybackBackgroundService.stop(it) }
            } else {
                if (player.playbackState == Player.STATE_IDLE || player.playbackState == Player.STATE_ENDED) {
                    player.setMediaItem(MediaItem.fromUri(track.streamUrl.trim()))
                    player.prepare()
                }
                player.play()
                scheduleProgressTicker()
            }
        }
    }

    fun toggleMute() {
        val nextMuted = !_state.value.isMuted
        runCatching { exoPlayer?.volume = if (nextMuted) 0f else 1f }
        _state.value = _state.value.copy(isMuted = nextMuted)
    }

    fun seekToFraction(fraction: Float) {
        val player = exoPlayer ?: return
        val dur = _state.value.durationMs.takeIf { it > 0L }
            ?: ((_state.value.activeTrack?.durationSeconds ?: 0) * 1000L)
        if (dur <= 0L) return
        val targetMs = (dur * fraction.coerceIn(0f, 1f)).toLong()
        runCatching { player.seekTo(targetMs) }
        _state.value = _state.value.copy(positionMs = targetMs)
    }

    fun stop() {
        mainHandler.removeCallbacks(progressTicker)
        val ctx = appContext
        val currentPlayer = exoPlayer
        exoPlayer = null
        currentPlayer?.runCatching {
            removeListener(playerListener)
            stop()
            clearMediaItems()
            release()
        }
        if (_state.value.activeTrack != null) {
            ActivePlaybackBridge.unregisterPlayer()
        }
        ctx?.let { PlaybackBackgroundService.stop(it) }
        _state.value = MusicPlaybackState()
    }

    private fun scheduleProgressTicker() {
        mainHandler.removeCallbacks(progressTicker)
        mainHandler.post(progressTicker)
    }

    private fun ensurePlayer(context: Context): ExoPlayer {
        exoPlayer?.let { return it }

        val httpFactory = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(10_000)
            .setReadTimeoutMs(15_000)
            .setUserAgent("Mozilla/5.0 (Linux; Android 14) SilverScreenMusic/1.1")
        val mediaSourceFactory = DefaultMediaSourceFactory(DefaultDataSource.Factory(context, httpFactory))

        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                2_000,
                20_000,
                500,
                1_200
            )
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()

        val audioAttrs = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        return ExoPlayer.Builder(context)
            .setLoadControl(loadControl)
            .setMediaSourceFactory(mediaSourceFactory)
            .setAudioAttributes(audioAttrs, true)
            .setHandleAudioBecomingNoisy(true)
            .build()
            .also { player ->
                player.addListener(playerListener)
                exoPlayer = player
            }
    }

    private val playerListener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            if (exoPlayer == null) return
            when (playbackState) {
                Player.STATE_BUFFERING -> {
                    _state.value = _state.value.copy(isBuffering = true)
                }
                Player.STATE_READY -> {
                    val dur = runCatching { exoPlayer?.duration?.takeIf { it > 0L } ?: 0L }.getOrDefault(0L)
                    _state.value = _state.value.copy(
                        isBuffering = false,
                        durationMs = if (dur > 0L) dur else _state.value.durationMs,
                        errorMessage = null
                    )
                    scheduleProgressTicker()
                }
                Player.STATE_ENDED -> {
                    if (_state.value.queue.size > 1) {
                        playNext()
                    } else {
                        _state.value = _state.value.copy(isPlaying = false, isBuffering = false)
                        appContext?.let { PlaybackBackgroundService.stop(it) }
                    }
                }
                else -> Unit
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (exoPlayer == null) return
            val track = _state.value.activeTrack ?: return
            _state.value = _state.value.copy(
                isPlaying = isPlaying,
                isBuffering = if (isPlaying) false else _state.value.isBuffering
            )
            ActivePlaybackBridge.updateState(
                title = track.title,
                subtitle = track.artistName,
                streamUrl = track.streamUrl,
                isPlaying = isPlaying,
                isLive = false,
                backgroundPlayEnabled = true
            )
            if (isPlaying) {
                scheduleProgressTicker()
                appContext?.let { ctx ->
                    PlaybackBackgroundService.startOrUpdate(
                        context = ctx,
                        title = track.title,
                        subtitle = "${track.artistName} • SilverScreen Music",
                        isPlaying = true,
                        isLive = false
                    )
                }
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            _state.value = _state.value.copy(
                isPlaying = false,
                isBuffering = false,
                errorMessage = "Track unavailable right now. Tap next or try another track."
            )
            appContext?.let { PlaybackBackgroundService.stop(it) }
        }
    }

    private fun registerMusicBridge(track: AudiusTrack, isPlayingNow: Boolean) {
        ActivePlaybackBridge.registerPlayer(
            title = track.title,
            subtitle = track.artistName,
            streamUrl = track.streamUrl,
            isPlaying = isPlayingNow,
            isLive = false,
            backgroundPlayEnabled = true,
            positionProvider = { _state.value.positionMs },
            onPauseLocal = { runCatching { exoPlayer?.pause() } },
            onTogglePlayPause = { togglePlayPause() },
            onSecondaryAction = { toggleMute() },
            onStopPlayback = { stop() }
        )
    }
}
