package com.example.player

import android.content.Context
import android.net.Uri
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
import androidx.media3.exoplayer.trackselection.AdaptiveTrackSelection
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import com.example.data.repository.LiveRadioRepository
import com.example.model.LowBandwidthAbrConfig
import com.example.model.RadioStation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class RadioPlaybackState(
    val activeStation: RadioStation? = null,
    val activeLocalAudio: com.example.model.LocalAudioItem? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val isMuted: Boolean = false,
    val errorMessage: String? = null
)

@OptIn(UnstableApi::class)
object RadioAudioManager {

    private var appContext: Context? = null
    private var exoPlayer: ExoPlayer? = null
    private val failedUrlsForActiveStation = HashSet<String>()

    private val _state = MutableStateFlow(RadioPlaybackState())
    val state: StateFlow<RadioPlaybackState> = _state.asStateFlow()

    fun playOrToggleLocalAudio(context: Context, audio: com.example.model.LocalAudioItem) {
        val ctx = context.applicationContext
        appContext = ctx
        val current = _state.value

        if (current.activeLocalAudio?.id == audio.id && exoPlayer != null) {
            togglePlayPause()
            return
        }

        val cleanUri = audio.contentUri.trim()
        if (cleanUri.isBlank()) return

        val player = runCatching { ensurePlayer(ctx) }.getOrNull() ?: return
        _state.value = RadioPlaybackState(
            activeStation = null,
            activeLocalAudio = audio,
            isPlaying = false,
            isBuffering = true,
            isMuted = current.isMuted,
            errorMessage = null
        )

        ActivePlaybackBridge.registerPlayer(
            title = audio.title,
            subtitle = "${audio.artist} • Local Audio File",
            streamUrl = audio.contentUri,
            isPlaying = false,
            isLive = false,
            backgroundPlayEnabled = true,
            positionProvider = { runCatching { player.currentPosition }.getOrDefault(0L) },
            onPauseLocal = { runCatching { player.pause() } },
            onTogglePlayPause = { togglePlayPause() },
            onSecondaryAction = { toggleMute() },
            onStopPlayback = { stop() }
        )

        runCatching {
            player.setMediaItem(MediaItem.fromUri(Uri.parse(cleanUri)))
            player.prepare()
            player.playWhenReady = true
        }.onFailure {
            _state.value = _state.value.copy(
                isPlaying = false,
                isBuffering = false,
                errorMessage = "Unable to play local audio track."
            )
        }
    }

    fun playOrToggle(context: Context, station: RadioStation) {
        val ctx = context.applicationContext
        appContext = ctx
        val current = _state.value

        if (current.activeStation?.id == station.id && exoPlayer != null) {
            togglePlayPause()
            return
        }

        val cleanUrl = station.streamUrl.trim()
        if (cleanUrl.isBlank()) {
            _state.value = RadioPlaybackState(
                activeStation = station,
                isPlaying = false,
                isBuffering = false,
                isMuted = current.isMuted,
                errorMessage = "Station stream URL is unavailable."
            )
            return
        }

        failedUrlsForActiveStation.clear()
        val player = runCatching { ensurePlayer(ctx) }.getOrNull() ?: return
        _state.value = RadioPlaybackState(
            activeStation = station,
            isPlaying = false,
            isBuffering = true,
            isMuted = current.isMuted,
            errorMessage = null
        )

        registerRadioBridge(station, isPlayingNow = false)

        runCatching {
            player.setMediaItem(MediaItem.fromUri(cleanUrl))
            player.prepare()
            player.playWhenReady = true
        }.onFailure {
            _state.value = _state.value.copy(
                isPlaying = false,
                isBuffering = false,
                errorMessage = "Unable to start radio playback right now."
            )
        }
    }

    fun togglePlayPause() {
        val player = exoPlayer ?: return
        val station = _state.value.activeStation ?: return
        runCatching {
            if (player.isPlaying) {
                player.pause()
                appContext?.let { PlaybackBackgroundService.stop(it) }
            } else {
                if (player.playbackState == Player.STATE_IDLE || player.playbackState == Player.STATE_ENDED) {
                    player.setMediaItem(MediaItem.fromUri(station.streamUrl))
                    player.prepare()
                }
                player.play()
            }
        }
    }

    fun toggleMute() {
        val nextMuted = !_state.value.isMuted
        runCatching { exoPlayer?.volume = if (nextMuted) 0f else 1f }
        _state.value = _state.value.copy(isMuted = nextMuted)
    }

    fun stop() {
        val ctx = appContext
        val currentPlayer = exoPlayer
        exoPlayer = null
        currentPlayer?.runCatching {
            removeListener(playerListener)
            stop()
            clearMediaItems()
            release()
        }
        if (_state.value.activeStation != null) {
            ActivePlaybackBridge.unregisterPlayer()
        }
        ctx?.let { PlaybackBackgroundService.stop(it) }
        _state.value = RadioPlaybackState()
    }

    private fun ensurePlayer(context: Context): ExoPlayer {
        exoPlayer?.let { return it }

        val bandwidthMeter = DefaultBandwidthMeter.Builder(context)
            .setInitialBitrateEstimate(LowBandwidthAbrConfig.INITIAL_BITRATE_AUDIO_BPS)
            .setResetOnNetworkTypeChange(true)
            .build()

        val httpFactory = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(10_000)
            .setReadTimeoutMs(15_000)
            .setTransferListener(bandwidthMeter)
            .setUserAgent("Mozilla/5.0 (Linux; Android 14) SilverScreenRadio/1.1")
        val mediaSourceFactory = DefaultMediaSourceFactory(DefaultDataSource.Factory(context, httpFactory))

        val adaptiveSelectionFactory = AdaptiveTrackSelection.Factory(
            LowBandwidthAbrConfig.MIN_DURATION_FOR_QUALITY_INCREASE_MS,
            LowBandwidthAbrConfig.MAX_DURATION_FOR_QUALITY_DECREASE_MS,
            LowBandwidthAbrConfig.MIN_DURATION_TO_RETAIN_AFTER_DISCARD_MS,
            LowBandwidthAbrConfig.BANDWIDTH_FRACTION
        )
        val trackSelector = DefaultTrackSelector(context, adaptiveSelectionFactory).apply {
            parameters = buildUponParameters()
                .setAllowAudioMixedMimeTypeAdaptiveness(true)
                .setExceedAudioConstraintsIfNecessary(true)
                .build()
        }

        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                2_500,  // minBufferMs — fast radio start
                12_000, // maxBufferMs
                500,    // bufferForPlaybackMs — instant audio
                1_200
            )
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()

        val audioAttrs = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        return ExoPlayer.Builder(context)
            .setBandwidthMeter(bandwidthMeter)
            .setTrackSelector(trackSelector)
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
            val buffering = playbackState == Player.STATE_BUFFERING
            _state.value = _state.value.copy(
                isBuffering = buffering,
                errorMessage = if (playbackState == Player.STATE_READY) null else _state.value.errorMessage
            )
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (exoPlayer == null) return
            val station = _state.value.activeStation
            val localAudio = _state.value.activeLocalAudio
            _state.value = _state.value.copy(
                isPlaying = isPlaying,
                isBuffering = if (isPlaying) false else _state.value.isBuffering
            )
            when {
                station != null -> {
                    ActivePlaybackBridge.updateState(
                        title = station.name,
                        subtitle = "${station.frequency} • Live FM Radio",
                        streamUrl = station.streamUrl,
                        isPlaying = isPlaying,
                        isLive = true,
                        backgroundPlayEnabled = true
                    )
                    val ctx = appContext
                    if (ctx != null) {
                        if (isPlaying) {
                            PlaybackBackgroundService.startOrUpdate(
                                context = ctx,
                                title = station.name,
                                subtitle = "${station.frequency} • ${station.tagline}",
                                isPlaying = true,
                                isLive = true
                            )
                        } else {
                            PlaybackBackgroundService.stop(ctx)
                        }
                    }
                }
                localAudio != null -> {
                    ActivePlaybackBridge.updateState(
                        title = localAudio.title,
                        subtitle = "${localAudio.artist} • Local Audio File",
                        streamUrl = localAudio.contentUri,
                        isPlaying = isPlaying,
                        isLive = false,
                        backgroundPlayEnabled = true
                    )
                    val ctx = appContext
                    if (ctx != null) {
                        if (isPlaying) {
                            PlaybackBackgroundService.startOrUpdate(
                                context = ctx,
                                title = localAudio.title,
                                subtitle = "${localAudio.artist} • Local Audio File",
                                isPlaying = true,
                                isLive = false
                            )
                        } else {
                            PlaybackBackgroundService.stop(ctx)
                        }
                    }
                }
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            val active = _state.value.activeStation
            val player = exoPlayer
            if (active != null && player != null) {
                failedUrlsForActiveStation.add(active.streamUrl)
                val backupUrl = LiveRadioRepository.getFallbackUrls(
                    stationName = active.name,
                    currentStreamUrl = active.streamUrl
                ).firstOrNull { it !in failedUrlsForActiveStation }
                if (backupUrl != null) {
                    val updatedStation = active.copy(streamUrl = backupUrl)
                    _state.value = _state.value.copy(
                        activeStation = updatedStation,
                        isPlaying = false,
                        isBuffering = true,
                        errorMessage = null
                    )
                    runCatching {
                        player.setMediaItem(MediaItem.fromUri(backupUrl))
                        player.prepare()
                        player.playWhenReady = true
                    }
                    return
                }
            }
            _state.value = _state.value.copy(
                isPlaying = false,
                isBuffering = false,
                errorMessage = "Station stream offline right now. Try another station or tap Retry."
            )
            appContext?.let { PlaybackBackgroundService.stop(it) }
        }
    }

    private fun registerRadioBridge(station: RadioStation, isPlayingNow: Boolean) {
        ActivePlaybackBridge.registerPlayer(
            title = station.name,
            subtitle = "${station.frequency} • Live FM Radio",
            streamUrl = station.streamUrl,
            isPlaying = isPlayingNow,
            isLive = true,
            backgroundPlayEnabled = true,
            positionProvider = { 0L },
            onPauseLocal = { runCatching { exoPlayer?.pause() } },
            onTogglePlayPause = { togglePlayPause() },
            onSecondaryAction = { toggleMute() },
            onStopPlayback = { stop() }
        )
    }
}
