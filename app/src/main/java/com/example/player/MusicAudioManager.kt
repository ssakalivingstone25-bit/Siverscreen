package com.example.player

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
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
import com.example.data.repository.AudiusRepository
import com.example.model.AudiusTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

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

    private const val TAG = "MusicAudioManager"
    private const val USER_AGENT = "Mozilla/5.0 (Linux; Android 14) SilverScreen/1.1"

    private var appContext: Context? = null
    private var exoPlayer: ExoPlayer? = null
    private var resolveJob: Job? = null
    private val playGeneration = AtomicLong(0L)
    private var remainingFallbackUrls: List<String> = emptyList()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mainHandler = Handler(Looper.getMainLooper())

    private val probeClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .followRedirects(true)
            .followSslRedirects(true)
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()
    }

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

        if (current.activeTrack?.id == track.id && exoPlayer != null && current.errorMessage == null) {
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

        if (RadioAudioManager.state.value.activeStation != null) {
            RadioAudioManager.stop()
        }

        val normalizedQueue = queue.ifEmpty { listOf(track) }
        val resolvedIndex = normalizedQueue.indexOfFirst { it.id == track.id }.let { idx ->
            if (idx >= 0) idx else 0
        }

        startTrackInternal(ctx, track, normalizedQueue, resolvedIndex)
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
        startTrackInternal(ctx, nextTrack, queue, nextIndex)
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
        startTrackInternal(ctx, queue[prevIndex], queue, prevIndex)
    }

    private fun startTrackInternal(
        context: Context,
        track: AudiusTrack,
        queue: List<AudiusTrack>,
        index: Int
    ) {
        val generation = playGeneration.incrementAndGet()
        resolveJob?.cancel()
        val player = runCatching { ensurePlayer(context) }.getOrNull() ?: return
        val muted = _state.value.isMuted
        val cleanUrl = track.streamUrl.trim()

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

        val isLocalUri = cleanUrl.startsWith("file://", ignoreCase = true) ||
            cleanUrl.startsWith("content://", ignoreCase = true) ||
            cleanUrl.startsWith("/")

        if (isLocalUri) {
            remainingFallbackUrls = emptyList()
            prepareExoPlayerUrl(player, cleanUrl, muted)
            return
        }

        val candidates = AudiusRepository.buildCandidateStreamUrls(track.id, cleanUrl)
        remainingFallbackUrls = candidates.drop(1)

        resolveJob = scope.launch {
            val resolved = withContext(Dispatchers.IO) {
                resolveFirstWorkingStreamUrl(candidates)
            }
            if (playGeneration.get() != generation) return@launch

            val targetUrl = resolved?.resolvedUrl ?: cleanUrl
            remainingFallbackUrls = resolved?.remainingCandidates ?: candidates.drop(1)
            prepareExoPlayerUrl(player, targetUrl, _state.value.isMuted)
        }
    }

    private fun prepareExoPlayerUrl(player: ExoPlayer, url: String, muted: Boolean) {
        runCatching {
            player.stop()
            player.volume = if (muted) 0f else 1f
            player.setMediaItem(MediaItem.fromUri(url))
            player.prepare()
            player.playWhenReady = true
            scheduleProgressTicker()
        }.onFailure { err ->
            Log.w(TAG, "ExoPlayer prepare failed for $url", err)
            _state.value = _state.value.copy(
                isPlaying = false,
                isBuffering = false,
                errorMessage = "Unable to play this track right now."
            )
        }
    }

    private data class ResolvedStreamCandidate(
        val resolvedUrl: String,
        val remainingCandidates: List<String>
    )

    private fun resolveFirstWorkingStreamUrl(candidates: List<String>): ResolvedStreamCandidate? {
        candidates.forEachIndexed { idx, candidate ->
            val resolved = probePlayableRedirectUrl(candidate)
            if (!resolved.isNullOrBlank()) {
                return ResolvedStreamCandidate(
                    resolvedUrl = resolved,
                    remainingCandidates = candidates.drop(idx + 1)
                )
            }
        }
        return null
    }

    private fun probePlayableRedirectUrl(url: String): String? = runCatching {
        val req = Request.Builder()
            .url(url)
            .get()
            .header("User-Agent", USER_AGENT)
            .header("Accept", "audio/*,*/*;q=0.9")
            .header("Range", "bytes=0-1023")
            .build()
        probeClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful && resp.code != 206) {
                Log.w(TAG, "Stream probe HTTP ${resp.code} for $url")
                return null
            }
            val contentType = resp.header("Content-Type").orEmpty().lowercase(Locale.US)
            if (contentType.contains("text/html") ||
                contentType.contains("application/json") ||
                contentType.contains("application/xml")
            ) {
                Log.w(TAG, "Stream probe non-audio Content-Type=$contentType for $url")
                return null
            }
            resp.request.url.toString()
        }
    }.getOrNull()

    fun togglePlayPause() {
        val player = exoPlayer ?: return
        val track = _state.value.activeTrack ?: return
        val ctx = appContext
        if (_state.value.errorMessage != null && ctx != null) {
            startTrackInternal(ctx, track, _state.value.queue.ifEmpty { listOf(track) }, _state.value.currentIndex.coerceAtLeast(0))
            return
        }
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
        playGeneration.incrementAndGet()
        resolveJob?.cancel()
        resolveJob = null
        remainingFallbackUrls = emptyList()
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
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(20_000)
            .setDefaultRequestProperties(mapOf("Accept" to "audio/*,*/*;q=0.9"))
            .setUserAgent(USER_AGENT)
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
            val player = exoPlayer
            val fallbacks = remainingFallbackUrls
            if (player != null && fallbacks.isNotEmpty()) {
                val nextUrl = fallbacks.first()
                remainingFallbackUrls = fallbacks.drop(1)
                Log.w(TAG, "Playback error (${error.errorCodeName}), trying fallback: $nextUrl")
                _state.value = _state.value.copy(isBuffering = true, errorMessage = null)
                prepareExoPlayerUrl(player, nextUrl, _state.value.isMuted)
                return
            }
            Log.w(TAG, "Music playback failed: ${error.errorCodeName} - ${error.message}")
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
