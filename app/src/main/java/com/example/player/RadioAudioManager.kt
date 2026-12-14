package com.example.player

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.AdaptiveTrackSelection
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import com.example.data.download.MovieDownloadState
import com.example.data.repository.LiveRadioRepository
import com.example.model.AudioEqPreset
import com.example.model.AudioRepeatMode
import com.example.model.AudioSleepTimerOption
import com.example.model.AudioTelemetrySnapshot
import com.example.model.LocalAudioItem
import com.example.model.LowBandwidthAbrConfig
import com.example.model.ProAudioDspSettings
import com.example.model.PublishedMovie
import com.example.model.RadioStation
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale
import kotlin.random.Random

data class RadioPlaybackState(
    val activeStation: RadioStation? = null,
    val activeLocalAudio: LocalAudioItem? = null,
    val audioQueue: List<LocalAudioItem> = emptyList(),
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val isMuted: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val repeatMode: AudioRepeatMode = AudioRepeatMode.OFF,
    val isShuffleEnabled: Boolean = false,
    val playbackSpeed: Float = 1.0f,
    val eqPreset: AudioEqPreset = AudioEqPreset.FLAT,
    val dspSettings: ProAudioDspSettings = ProAudioDspSettings(),
    val sleepTimerOption: AudioSleepTimerOption = AudioSleepTimerOption.OFF,
    val sleepTimerRemainingMs: Long = 0L,
    val errorMessage: String? = null
) {
    val isRepeatOne: Boolean
        get() = repeatMode == AudioRepeatMode.ONE
}

@OptIn(UnstableApi::class)
object RadioAudioManager {

    enum class DjIsolatorBand { LOW, MID, HIGH }

    private const val AUDIO_PREFS_NAME = "silverscreen_audio_prefs"
    private const val KEY_SHUFFLE_ENABLED = "audio_shuffle_enabled"
    private const val KEY_REPEAT_MODE = "audio_repeat_mode"

    private var appContext: Context? = null
    private var exoPlayer: ExoPlayer? = null
    private val dspProcessor = SilverScreenDspAudioProcessor()
    private val externalDspProcessors = mutableSetOf<SilverScreenDspAudioProcessor>()
    private val failedUrlsForActiveStation = HashSet<String>()
    private val managerScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var positionPollingJob: Job? = null
    private var sleepTimerJob: Job? = null
    @Volatile
    private var prefsLoaded = false

    private val _state = MutableStateFlow(RadioPlaybackState())
    val state: StateFlow<RadioPlaybackState> = _state.asStateFlow()

    val availableSpeeds: List<Float> = listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f)

    fun isAudioMediaUri(uriOrUrl: String?): Boolean {
        val raw = uriOrUrl?.trim().orEmpty()
        if (raw.isBlank()) return false
        val pathOnly = raw.substringBefore('?').substringBefore('#').lowercase(Locale.US)
        return pathOnly.endsWith(".mp3") ||
            pathOnly.endsWith(".m4a") ||
            pathOnly.endsWith(".aac") ||
            pathOnly.endsWith(".ogg") ||
            pathOnly.endsWith(".wav") ||
            pathOnly.endsWith(".flac") ||
            pathOnly.endsWith(".opus") ||
            pathOnly.endsWith(".weba") ||
            pathOnly.contains("/v1/tracks/") ||
            raw.contains("audius", ignoreCase = true)
    }

    fun playDownloadedAudio(
        context: Context,
        download: MovieDownloadState,
        queue: List<LocalAudioItem> = emptyList()
    ) {
        val targetUri = download.localUri?.takeIf { it.isNotBlank() } ?: download.streamUrl
        if (targetUri.isBlank()) return
        val item = LocalAudioItem(
            id = "dl_audio_${download.movieId}",
            title = download.title.ifBlank { "Offline Audio" },
            artist = "Downloaded Audio",
            contentUri = targetUri,
            durationMs = (download.runtimeMinutes * 60_000L).coerceAtLeast(0L),
            sizeBytes = 0L,
            createdAtMs = System.currentTimeMillis(),
            sourceLabel = "Offline Download"
        )
        val mergedQueue = (listOf(item) + queue + LocalAudioDeviceLoader.localAudioList.value)
            .distinctBy { it.contentUri }
        playOrToggleLocalAudio(context, item, mergedQueue)
    }

    fun playOnlineAudioTrack(context: Context, movie: PublishedMovie) {
        val cleanUrl = movie.streamUrl.trim()
        if (cleanUrl.isBlank()) return
        val item = LocalAudioItem(
            id = "stream_audio_${movie.id}",
            title = movie.title.ifBlank { "Audio Track" },
            artist = movie.vjName.takeIf { it.isNotBlank() } ?: "SilverScreen Audio",
            contentUri = cleanUrl,
            durationMs = (movie.runtimeMinutes * 60_000L).coerceAtLeast(0L),
            sizeBytes = 0L,
            createdAtMs = System.currentTimeMillis(),
            sourceLabel = "Audio Stream",
            album = movie.releaseYear.ifBlank { "Online Catalog" }
        )
        playOrToggleLocalAudio(context, item, listOf(item))
    }

    fun playOrToggleLocalAudio(
        context: Context,
        audio: LocalAudioItem,
        queue: List<LocalAudioItem> = LocalAudioDeviceLoader.localAudioList.value
    ) {
        val ctx = context.applicationContext
        appContext = ctx
        ensurePrefsLoaded(ctx)
        val current = _state.value

        val resolvedQueue = if (queue.any { it.id == audio.id || it.contentUri == audio.contentUri }) {
            queue
        } else {
            (listOf(audio) + queue).distinctBy { it.contentUri }
        }

        if (current.activeLocalAudio?.id == audio.id && exoPlayer != null) {
            _state.value = current.copy(audioQueue = resolvedQueue)
            togglePlayPause()
            return
        }

        val cleanUri = audio.contentUri.trim()
        if (cleanUri.isBlank()) return
        SilverScreenDjMixerEngine.pauseAllDecks()

        val player = runCatching { ensurePlayer(ctx) }.getOrNull() ?: return
        val initialDuration = audio.durationMs.coerceAtLeast(0L)
        _state.value = RadioPlaybackState(
            activeStation = null,
            activeLocalAudio = audio,
            audioQueue = resolvedQueue,
            isPlaying = false,
            isBuffering = true,
            isMuted = current.isMuted,
            positionMs = 0L,
            durationMs = initialDuration,
            repeatMode = current.repeatMode,
            isShuffleEnabled = current.isShuffleEnabled,
            playbackSpeed = current.playbackSpeed,
            eqPreset = current.eqPreset,
            dspSettings = current.dspSettings,
            sleepTimerOption = current.sleepTimerOption,
            sleepTimerRemainingMs = current.sleepTimerRemainingMs,
            errorMessage = null
        )

        registerLocalAudioBridge(player, audio, isPlayingNow = false)

        val playableUri = toPlayableUri(cleanUri)
        runCatching {
            player.repeatMode = if (current.repeatMode == AudioRepeatMode.ONE && !current.sleepTimerOption.isEndOfTrack) {
                Player.REPEAT_MODE_ONE
            } else {
                Player.REPEAT_MODE_OFF
            }
            player.volume = if (current.isMuted) 0f else 1f
            player.playbackParameters = PlaybackParameters(current.playbackSpeed)
            player.setMediaItem(MediaItem.fromUri(playableUri))
            player.prepare()
            player.playWhenReady = true
            applyAudioEffects(player.audioSessionId, current.eqPreset)
            startPositionPolling()
        }.onFailure {
            _state.value = _state.value.copy(
                isPlaying = false,
                isBuffering = false,
                errorMessage = "Unable to play audio track from device storage."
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

        stopPositionPolling()
        SilverScreenDjMixerEngine.pauseAllDecks()
        failedUrlsForActiveStation.clear()
        val player = runCatching { ensurePlayer(ctx) }.getOrNull() ?: return
        _state.value = RadioPlaybackState(
            activeStation = station,
            activeLocalAudio = null,
            audioQueue = emptyList(),
            isPlaying = false,
            isBuffering = true,
            isMuted = current.isMuted,
            positionMs = 0L,
            durationMs = 0L,
            repeatMode = current.repeatMode,
            isShuffleEnabled = current.isShuffleEnabled,
            playbackSpeed = 1.0f,
            eqPreset = current.eqPreset,
            dspSettings = current.dspSettings,
            sleepTimerOption = current.sleepTimerOption,
            sleepTimerRemainingMs = current.sleepTimerRemainingMs,
            errorMessage = null
        )

        registerRadioBridge(station, isPlayingNow = false)

        runCatching {
            player.repeatMode = Player.REPEAT_MODE_OFF
            player.playbackParameters = PlaybackParameters.DEFAULT
            player.volume = if (current.isMuted) 0f else 1f
            player.setMediaItem(MediaItem.fromUri(cleanUrl))
            player.prepare()
            player.playWhenReady = true
            applyAudioEffects(player.audioSessionId, current.eqPreset)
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
        val current = _state.value
        val station = current.activeStation
        val localAudio = current.activeLocalAudio

        if (station == null && localAudio == null) return

        runCatching {
            if (player.isPlaying) {
                player.pause()
            } else {
                when {
                    localAudio != null -> {
                        when (player.playbackState) {
                            Player.STATE_ENDED -> player.seekTo(0L)
                            Player.STATE_IDLE -> {
                                player.setMediaItem(MediaItem.fromUri(toPlayableUri(localAudio.contentUri)))
                                player.prepare()
                            }
                        }
                        player.play()
                        startPositionPolling()
                    }
                    station != null -> {
                        if (player.playbackState == Player.STATE_IDLE || player.playbackState == Player.STATE_ENDED) {
                            player.setMediaItem(MediaItem.fromUri(station.streamUrl))
                            player.prepare()
                        }
                        player.play()
                    }
                }
            }
        }
    }

    fun seekTo(positionMs: Long) {
        val current = _state.value
        if (current.activeLocalAudio == null) return
        val player = exoPlayer ?: return
        val total = current.durationMs.takeIf { it > 0L }
            ?: runCatching { player.duration.takeIf { it != C.TIME_UNSET && it > 0L } }.getOrNull()
            ?: Long.MAX_VALUE
        val clamped = positionMs.coerceIn(0L, total)
        runCatching {
            player.seekTo(clamped)
            if (player.playbackState == Player.STATE_ENDED && clamped < total) {
                player.play()
            }
        }
        _state.value = current.copy(positionMs = clamped)
    }

    fun seekBy(deltaMs: Long) {
        val current = _state.value
        if (current.activeLocalAudio == null) return
        val playerPos = runCatching { exoPlayer?.currentPosition }.getOrNull()?.takeIf { it >= 0L }
            ?: current.positionMs
        seekTo(playerPos + deltaMs)
    }

    fun ensurePrefsLoaded(context: Context) {
        val ctx = context.applicationContext
        appContext = ctx
        if (prefsLoaded) return
        val prefs = ctx.getSharedPreferences(AUDIO_PREFS_NAME, Context.MODE_PRIVATE)
        val savedShuffle = prefs.getBoolean(KEY_SHUFFLE_ENABLED, false)
        val savedRepeatName = prefs.getString(KEY_REPEAT_MODE, AudioRepeatMode.OFF.name)
        val savedRepeat = runCatching { AudioRepeatMode.valueOf(savedRepeatName ?: AudioRepeatMode.OFF.name) }
            .getOrDefault(AudioRepeatMode.OFF)
        val savedDsp = ProAudioDspStore.load(ctx)
        dspProcessor.updateSettings(savedDsp)
        externalDspProcessors.forEach { it.updateSettings(savedDsp) }
        prefsLoaded = true
        _state.value = _state.value.copy(
            isShuffleEnabled = savedShuffle,
            repeatMode = savedRepeat,
            eqPreset = savedDsp.preset,
            dspSettings = savedDsp
        )
    }

    private fun persistPlaybackModes() {
        val ctx = appContext ?: return
        val current = _state.value
        ctx.getSharedPreferences(AUDIO_PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_SHUFFLE_ENABLED, current.isShuffleEnabled)
            .putString(KEY_REPEAT_MODE, current.repeatMode.name)
            .apply()
    }

    fun cycleRepeatMode() {
        val next = when (_state.value.repeatMode) {
            AudioRepeatMode.OFF -> AudioRepeatMode.ALL
            AudioRepeatMode.ALL -> AudioRepeatMode.ONE
            AudioRepeatMode.ONE -> AudioRepeatMode.OFF
        }
        runCatching {
            exoPlayer?.repeatMode = if (next == AudioRepeatMode.ONE && !_state.value.sleepTimerOption.isEndOfTrack) {
                Player.REPEAT_MODE_ONE
            } else {
                Player.REPEAT_MODE_OFF
            }
        }
        _state.value = _state.value.copy(repeatMode = next)
        persistPlaybackModes()
    }

    fun toggleRepeatOne() {
        val next = if (_state.value.repeatMode == AudioRepeatMode.ONE) {
            AudioRepeatMode.OFF
        } else {
            AudioRepeatMode.ONE
        }
        runCatching {
            exoPlayer?.repeatMode = if (next == AudioRepeatMode.ONE && !_state.value.sleepTimerOption.isEndOfTrack) {
                Player.REPEAT_MODE_ONE
            } else {
                Player.REPEAT_MODE_OFF
            }
        }
        _state.value = _state.value.copy(repeatMode = next)
        persistPlaybackModes()
    }

    fun toggleShuffle() {
        _state.value = _state.value.copy(isShuffleEnabled = !_state.value.isShuffleEnabled)
        persistPlaybackModes()
    }

    fun setSleepTimer(context: Context? = appContext, option: AudioSleepTimerOption) {
        if (context != null) appContext = context.applicationContext
        sleepTimerJob?.cancel()
        sleepTimerJob = null

        if (option == AudioSleepTimerOption.OFF) {
            _state.value = _state.value.copy(
                sleepTimerOption = AudioSleepTimerOption.OFF,
                sleepTimerRemainingMs = 0L
            )
            runCatching {
                exoPlayer?.repeatMode = if (_state.value.repeatMode == AudioRepeatMode.ONE) {
                    Player.REPEAT_MODE_ONE
                } else {
                    Player.REPEAT_MODE_OFF
                }
            }
            return
        }

        if (option.isEndOfTrack) {
            runCatching { exoPlayer?.repeatMode = Player.REPEAT_MODE_OFF }
            _state.value = _state.value.copy(
                sleepTimerOption = option,
                sleepTimerRemainingMs = -1L
            )
            return
        }

        val initialMs = option.durationMs ?: 0L
        _state.value = _state.value.copy(
            sleepTimerOption = option,
            sleepTimerRemainingMs = initialMs
        )
        sleepTimerJob = managerScope.launch {
            var remaining = initialMs
            while (isActive && remaining > 0L) {
                delay(1_000L)
                remaining = (remaining - 1_000L).coerceAtLeast(0L)
                _state.value = _state.value.copy(sleepTimerRemainingMs = remaining)
            }
            if (isActive && remaining <= 0L) {
                pauseForSleepTimer()
            }
        }
    }

    fun cancelSleepTimer() {
        setSleepTimer(appContext, AudioSleepTimerOption.OFF)
    }

    private fun pauseForSleepTimer() {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        runCatching { exoPlayer?.pause() }
        appContext?.let { PlaybackBackgroundService.stop(it) }
        _state.value = _state.value.copy(
            isPlaying = false,
            sleepTimerOption = AudioSleepTimerOption.OFF,
            sleepTimerRemainingMs = 0L
        )
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        val currentQueue = effectiveQueue(emptyList()).toMutableList()
        if (fromIndex !in currentQueue.indices || toIndex !in currentQueue.indices || fromIndex == toIndex) return
        val item = currentQueue.removeAt(fromIndex)
        currentQueue.add(toIndex, item)
        _state.value = _state.value.copy(audioQueue = currentQueue)
    }

    fun removeFromQueue(trackId: String) {
        val currentQueue = effectiveQueue(emptyList()).filterNot { it.id == trackId }
        _state.value = _state.value.copy(audioQueue = currentQueue)
    }

    fun replaceQueueAndPlay(context: Context, tracks: List<LocalAudioItem>, startIndex: Int = 0) {
        val clean = tracks.distinctBy { it.contentUri }
        if (clean.isEmpty()) return
        val first = clean.getOrElse(startIndex.coerceIn(0, clean.lastIndex)) { clean.first() }
        playOrToggleLocalAudio(context, first, clean)
    }

    fun setPlaybackSpeed(speed: Float) {
        val valid = speed.coerceIn(0.5f, 2.5f)
        runCatching { exoPlayer?.playbackParameters = PlaybackParameters(valid) }
        _state.value = _state.value.copy(playbackSpeed = valid)
    }

    fun cyclePlaybackSpeed() {
        val current = _state.value.playbackSpeed
        val idx = availableSpeeds.indexOfFirst { kotlin.math.abs(it - current) < 0.05f }
        val next = availableSpeeds[(idx + 1) % availableSpeeds.size]
        setPlaybackSpeed(next)
    }

    fun selectEqPreset(preset: AudioEqPreset) {
        val next = ProAudioDspSettings.forPreset(preset, _state.value.dspSettings)
        updateDspSettings(next, persist = true)
    }

    fun updateDspSettings(settings: ProAudioDspSettings, persist: Boolean = true) {
        val clean = settings.normalized()
        dspProcessor.updateSettings(clean)
        externalDspProcessors.forEach { it.updateSettings(clean) }
        SilverScreenDjMixerEngine.attachMasterDspSync()
        _state.value = _state.value.copy(
            eqPreset = clean.preset,
            dspSettings = clean
        )
        if (persist) {
            appContext?.let { ProAudioDspStore.save(it, clean) }
        }
    }

    fun pauseForDjTakeover() {
        runCatching { exoPlayer?.pause() }
        _state.value = _state.value.copy(isPlaying = false)
    }

    fun setSubHarmonicSynth(amount: Float) {
        val current = _state.value.dspSettings
        updateDspSettings(current.copy(dspEnabled = true, preset = AudioEqPreset.CUSTOM, subHarmonicSynth = amount.coerceIn(0f, 1f)))
    }

    fun setMultibandAmount(amount: Float) {
        val current = _state.value.dspSettings
        updateDspSettings(current.copy(dspEnabled = true, preset = AudioEqPreset.CUSTOM, multibandAmount = amount.coerceIn(0f, 1f)))
    }

    fun setColorFilter(value: Float) {
        val current = _state.value.dspSettings
        updateDspSettings(current.copy(dspEnabled = true, colorFilter = value.coerceIn(-1f, 1f)), persist = false)
    }

    fun setEchoFx(mix: Float = _state.value.dspSettings.echoMix, timeMs: Float = _state.value.dspSettings.echoTimeMs, feedback: Float = _state.value.dspSettings.echoFeedback) {
        val current = _state.value.dspSettings
        updateDspSettings(
            current.copy(
                dspEnabled = true,
                echoMix = mix.coerceIn(0f, 1f),
                echoTimeMs = timeMs.coerceIn(120f, 900f),
                echoFeedback = feedback.coerceIn(0f, 0.78f)
            ),
            persist = false
        )
    }

    fun setReverbMix(mix: Float) {
        val current = _state.value.dspSettings
        updateDspSettings(current.copy(dspEnabled = true, reverbMix = mix.coerceIn(0f, 1f)), persist = false)
    }

    fun setFlangerMix(mix: Float) {
        val current = _state.value.dspSettings
        updateDspSettings(current.copy(dspEnabled = true, flangerMix = mix.coerceIn(0f, 1f)), persist = false)
    }

    fun toggleTalkoverDucking() {
        val current = _state.value.dspSettings
        updateDspSettings(current.copy(dspEnabled = true, talkoverDucking = !current.talkoverDucking), persist = false)
    }

    fun resetLiveFx() {
        val current = _state.value.dspSettings
        updateDspSettings(
            current.copy(
                colorFilter = 0f,
                echoMix = 0f,
                reverbMix = 0f,
                flangerMix = 0f,
                talkoverDucking = false
            ),
            persist = false
        )
    }

    fun setEqBandGain(bandIndex: Int, gainDb: Float) {
        val current = _state.value.dspSettings
        if (bandIndex !in 0..9) return
        val updatedBands = current.bandGainsDb.toMutableList().apply {
            while (size < 10) add(0f)
            this[bandIndex] = gainDb.coerceIn(-12f, 12f)
        }
        updateDspSettings(
            current.copy(
                dspEnabled = true,
                preset = AudioEqPreset.CUSTOM,
                bandGainsDb = updatedBands
            )
        )
    }

    fun setSubBassDb(db: Float) {
        val current = _state.value.dspSettings
        updateDspSettings(current.copy(dspEnabled = true, preset = AudioEqPreset.CUSTOM, subBassDb = db.coerceIn(0f, 12f)))
    }

    fun setBassPunch(amount: Float) {
        val current = _state.value.dspSettings
        updateDspSettings(current.copy(dspEnabled = true, preset = AudioEqPreset.CUSTOM, bassPunch = amount.coerceIn(0f, 1f)))
    }

    fun setMudCutDb(db: Float) {
        val current = _state.value.dspSettings
        updateDspSettings(current.copy(dspEnabled = true, preset = AudioEqPreset.CUSTOM, mudCutDb = db.coerceIn(-6f, 0f)))
    }

    fun setClarityExciter(amount: Float) {
        val current = _state.value.dspSettings
        updateDspSettings(current.copy(dspEnabled = true, preset = AudioEqPreset.CUSTOM, clarityExciter = amount.coerceIn(0f, 1f)))
    }

    fun setStereoWidth(width: Float) {
        val current = _state.value.dspSettings
        updateDspSettings(current.copy(dspEnabled = true, preset = AudioEqPreset.CUSTOM, stereoWidth = width.coerceIn(0f, 1.8f)))
    }

    fun setPreampDb(db: Float) {
        val current = _state.value.dspSettings
        updateDspSettings(current.copy(dspEnabled = true, preampDb = db.coerceIn(-6f, 9f)))
    }

    fun setDjIsolatorTrim(
        lowDb: Float = _state.value.dspSettings.djLowTrimDb,
        midDb: Float = _state.value.dspSettings.djMidTrimDb,
        highDb: Float = _state.value.dspSettings.djHighTrimDb
    ) {
        val current = _state.value.dspSettings
        updateDspSettings(
            current.copy(
                dspEnabled = true,
                djLowTrimDb = lowDb.coerceIn(-24f, 6f),
                djMidTrimDb = midDb.coerceIn(-24f, 6f),
                djHighTrimDb = highDb.coerceIn(-24f, 6f)
            ),
            persist = false
        )
    }

    fun toggleDjKill(band: DjIsolatorBand) {
        val current = _state.value.dspSettings
        val updated = when (band) {
            DjIsolatorBand.LOW -> current.copy(dspEnabled = true, djLowKill = !current.djLowKill)
            DjIsolatorBand.MID -> current.copy(dspEnabled = true, djMidKill = !current.djMidKill)
            DjIsolatorBand.HIGH -> current.copy(dspEnabled = true, djHighKill = !current.djHighKill)
        }
        updateDspSettings(updated, persist = false)
    }

    fun toggleDspBypass() {
        val current = _state.value.dspSettings
        updateDspSettings(current.copy(dspEnabled = !current.dspEnabled))
    }

    fun toggleLimiter() {
        val current = _state.value.dspSettings
        updateDspSettings(current.copy(limiterEnabled = !current.limiterEnabled))
    }

    fun toggleSubsonicFilter() {
        val current = _state.value.dspSettings
        updateDspSettings(current.copy(subsonicFilterEnabled = !current.subsonicFilterEnabled))
    }

    fun toggleMonoSafeMode() {
        val current = _state.value.dspSettings
        updateDspSettings(current.copy(monoSafeMode = !current.monoSafeMode))
    }

    fun resetDspFlat() {
        updateDspSettings(ProAudioDspSettings.forPreset(AudioEqPreset.FLAT), persist = true)
    }

    fun attachExternalDspProcessor(processor: SilverScreenDspAudioProcessor) {
        externalDspProcessors.add(processor)
        processor.updateSettings(_state.value.dspSettings)
    }

    fun detachExternalDspProcessor(processor: SilverScreenDspAudioProcessor) {
        externalDspProcessors.remove(processor)
    }

    fun getLiveTelemetry(): AudioTelemetrySnapshot {
        val dj = SilverScreenDjMixerEngine.getCombinedMasterTelemetry()
        if (dj.isSignalActive) return dj
        val primary = dspProcessor.getTelemetry()
        if (primary.isSignalActive) return primary
        return externalDspProcessors.firstOrNull { it.getTelemetry().isSignalActive }?.getTelemetry()
            ?: primary
    }

    fun getAudioDspProcessorForTests(): SilverScreenDspAudioProcessor = dspProcessor

    fun playNextLocalAudio(
        context: Context,
        explicitQueue: List<LocalAudioItem> = emptyList()
    ) {
        val queue = effectiveQueue(explicitQueue)
        if (queue.isEmpty()) return
        val current = _state.value
        val currentId = current.activeLocalAudio?.id
        val idx = queue.indexOfFirst { it.id == currentId }
        val nextIdx = if (current.isShuffleEnabled && queue.size > 1) {
            val candidates = queue.indices.filter { it != idx }
            candidates[Random.nextInt(candidates.size)]
        } else if (idx < 0) {
            0
        } else {
            (idx + 1) % queue.size
        }
        playOrToggleLocalAudio(context, queue[nextIdx], queue)
    }

    fun playPreviousLocalAudio(
        context: Context,
        explicitQueue: List<LocalAudioItem> = emptyList()
    ) {
        val current = _state.value
        val currentPos = runCatching { exoPlayer?.currentPosition }.getOrNull() ?: current.positionMs
        if (current.activeLocalAudio != null && currentPos > 3_500L) {
            seekTo(0L)
            return
        }
        val queue = effectiveQueue(explicitQueue)
        if (queue.isEmpty()) return
        val currentId = current.activeLocalAudio?.id
        val idx = queue.indexOfFirst { it.id == currentId }
        val prevIdx = if (idx <= 0) queue.lastIndex else idx - 1
        playOrToggleLocalAudio(context, queue[prevIdx], queue)
    }

    fun toggleMute() {
        val nextMuted = !_state.value.isMuted
        runCatching { exoPlayer?.volume = if (nextMuted) 0f else 1f }
        _state.value = _state.value.copy(isMuted = nextMuted)
    }

    fun stop() {
        stopPositionPolling()
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        releaseAudioEffects()
        val ctx = appContext
        val currentPlayer = exoPlayer
        exoPlayer = null
        currentPlayer?.runCatching {
            removeListener(playerListener)
            stop()
            clearMediaItems()
            release()
        }
        if (_state.value.activeStation != null || _state.value.activeLocalAudio != null) {
            ActivePlaybackBridge.unregisterPlayer()
        }
        ctx?.let { PlaybackBackgroundService.stop(it) }
        val preservedShuffle = _state.value.isShuffleEnabled
        val preservedRepeat = _state.value.repeatMode
        _state.value = RadioPlaybackState(
            isShuffleEnabled = preservedShuffle,
            repeatMode = preservedRepeat
        )
    }

    internal fun resetForTests() {
        stop()
        prefsLoaded = false
        dspProcessor.updateSettings(ProAudioDspSettings())
        dspProcessor.reset()
        externalDspProcessors.clear()
        _state.value = RadioPlaybackState()
    }

    private fun effectiveQueue(explicitQueue: List<LocalAudioItem>): List<LocalAudioItem> {
        return when {
            explicitQueue.isNotEmpty() -> explicitQueue
            _state.value.audioQueue.isNotEmpty() -> _state.value.audioQueue
            else -> LocalAudioDeviceLoader.localAudioList.value
        }
    }

    private fun applyAudioEffects(audioSessionId: Int, preset: AudioEqPreset) {
        // Real-time studio DSP runs directly inside SilverScreenDspAudioProcessor on the PCM stream.
        // Do NOT stack coarse OEM Android Equalizer/BassBoost on top or bass becomes muddy.
        dspProcessor.updateSettings(_state.value.dspSettings)
    }

    private fun releaseAudioEffects() {
        dspProcessor.reset()
    }

    private fun toPlayableUri(rawUri: String): Uri {
        val trimmed = rawUri.trim()
        return if (trimmed.contains("://")) {
            Uri.parse(trimmed)
        } else {
            Uri.fromFile(File(trimmed))
        }
    }

    private fun startPositionPolling() {
        stopPositionPolling()
        positionPollingJob = managerScope.launch {
            while (isActive) {
                val player = exoPlayer
                val current = _state.value
                if (player == null || current.activeLocalAudio == null) break
                val rawPos = runCatching { player.currentPosition }.getOrDefault(current.positionMs).coerceAtLeast(0L)
                val rawDur = runCatching { player.duration }.getOrDefault(C.TIME_UNSET)
                val resolvedDur = if (rawDur != C.TIME_UNSET && rawDur > 0L) rawDur else current.durationMs
                val updatedAudio = if (resolvedDur > 0L && current.activeLocalAudio.durationMs != resolvedDur) {
                    current.activeLocalAudio.copy(durationMs = resolvedDur)
                } else {
                    current.activeLocalAudio
                }
                if (rawPos != current.positionMs ||
                    resolvedDur != current.durationMs ||
                    updatedAudio != current.activeLocalAudio
                ) {
                    _state.value = current.copy(
                        activeLocalAudio = updatedAudio,
                        positionMs = rawPos.coerceAtMost(if (resolvedDur > 0L) resolvedDur else Long.MAX_VALUE),
                        durationMs = resolvedDur
                    )
                }
                delay(250L)
            }
        }
    }

    private fun stopPositionPolling() {
        positionPollingJob?.cancel()
        positionPollingJob = null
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
            .setUserAgent("Mozilla/5.0 (Linux; Android 14) SilverScreenAudio/1.2")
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
                2_500,
                12_000,
                500,
                1_200
            )
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()

        val audioAttrs = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        dspProcessor.updateSettings(_state.value.dspSettings)
        val renderersFactory = object : DefaultRenderersFactory(context) {
            override fun buildAudioSink(
                ctx: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                return DefaultAudioSink.Builder(ctx)
                    .setEnableFloatOutput(enableFloatOutput)
                    .setEnableAudioTrackPlaybackParams(false)
                    .setAudioProcessors(arrayOf(dspProcessor))
                    .build()
            }
        }

        return ExoPlayer.Builder(context, renderersFactory)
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
        override fun onAudioSessionIdChanged(audioSessionId: Int) {
            applyAudioEffects(audioSessionId, _state.value.eqPreset)
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val player = exoPlayer ?: return
            val buffering = playbackState == Player.STATE_BUFFERING
            val current = _state.value

            val rawDur = runCatching { player.duration }.getOrDefault(C.TIME_UNSET)
            val resolvedDur = if (rawDur != C.TIME_UNSET && rawDur > 0L) rawDur else current.durationMs
            val updatedAudio = if (current.activeLocalAudio != null &&
                resolvedDur > 0L &&
                current.activeLocalAudio.durationMs != resolvedDur
            ) {
                current.activeLocalAudio.copy(durationMs = resolvedDur)
            } else {
                current.activeLocalAudio
            }

            _state.value = current.copy(
                activeLocalAudio = updatedAudio,
                isBuffering = buffering,
                durationMs = resolvedDur,
                errorMessage = if (playbackState == Player.STATE_READY) null else current.errorMessage
            )

            if (playbackState == Player.STATE_ENDED && current.activeLocalAudio != null) {
                if (current.sleepTimerOption.isEndOfTrack) {
                    _state.value = _state.value.copy(
                        isPlaying = false,
                        isBuffering = false,
                        positionMs = resolvedDur,
                        sleepTimerOption = AudioSleepTimerOption.OFF,
                        sleepTimerRemainingMs = 0L
                    )
                    appContext?.let { PlaybackBackgroundService.stop(it) }
                } else if (current.repeatMode != AudioRepeatMode.ONE) {
                    val queue = effectiveQueue(emptyList())
                    val idx = queue.indexOfFirst { it.id == current.activeLocalAudio.id }
                    val ctx = appContext
                    val hasNextLinear = idx >= 0 && idx + 1 < queue.size
                    val shouldLoopAll = current.repeatMode == AudioRepeatMode.ALL && queue.isNotEmpty()
                    if (ctx != null && (hasNextLinear || shouldLoopAll || (current.isShuffleEnabled && queue.size > 1))) {
                        playNextLocalAudio(ctx, queue)
                    } else {
                        _state.value = _state.value.copy(
                            isPlaying = false,
                            isBuffering = false,
                            positionMs = resolvedDur
                        )
                        appContext?.let { PlaybackBackgroundService.stop(it) }
                    }
                }
            }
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
                        artworkUri = "",
                        isPlaying = isPlaying,
                        isLive = true,
                        isAudioPlayer = false,
                        backgroundPlayEnabled = true
                    )
                    appContext?.let { ctx ->
                        PlaybackBackgroundService.startOrUpdate(
                            context = ctx,
                            title = station.name,
                            subtitle = "${station.frequency} • ${station.tagline}",
                            isPlaying = isPlaying,
                            isLive = true
                        )
                    }
                }
                localAudio != null -> {
                    if (isPlaying) {
                        startPositionPolling()
                    }
                    ActivePlaybackBridge.updateState(
                        title = localAudio.title,
                        subtitle = "${localAudio.artist} • SilverScreen Audio",
                        streamUrl = localAudio.contentUri,
                        artworkUri = localAudio.contentUri,
                        isPlaying = isPlaying,
                        isLive = false,
                        isAudioPlayer = true,
                        backgroundPlayEnabled = true
                    )
                    appContext?.let { ctx ->
                        PlaybackBackgroundService.startOrUpdate(
                            context = ctx,
                            title = localAudio.title,
                            subtitle = "${localAudio.artist} • SilverScreen Audio",
                            isPlaying = isPlaying,
                            isLive = false
                        )
                    }
                }
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            val active = _state.value.activeStation
            val activeLocal = _state.value.activeLocalAudio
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
            val message = if (activeLocal != null) {
                "Unable to play \"${activeLocal.title}\". Check that the audio file still exists or re-pick it."
            } else {
                "Station stream offline right now. Try another station or tap Retry."
            }
            _state.value = _state.value.copy(
                isPlaying = false,
                isBuffering = false,
                errorMessage = message
            )
            appContext?.let { PlaybackBackgroundService.stop(it) }
        }
    }

    private fun registerLocalAudioBridge(
        player: ExoPlayer,
        audio: LocalAudioItem,
        isPlayingNow: Boolean
    ) {
        ActivePlaybackBridge.registerPlayer(
            title = audio.title,
            subtitle = "${audio.artist} • SilverScreen Audio",
            streamUrl = audio.contentUri,
            artworkUri = audio.contentUri,
            isPlaying = isPlayingNow,
            isLive = false,
            isAudioPlayer = true,
            backgroundPlayEnabled = true,
            positionProvider = { runCatching { player.currentPosition }.getOrDefault(0L) },
            durationProvider = {
                _state.value.durationMs.takeIf { it > 0L }
                    ?: runCatching { player.duration.takeIf { it != C.TIME_UNSET && it > 0L } ?: 0L }
                        .getOrDefault(0L)
            },
            playbackSpeedProvider = { _state.value.playbackSpeed },
            onPauseLocal = { runCatching { player.pause() } },
            onTogglePlayPause = { togglePlayPause() },
            onSkipPrevious = { appContext?.let { playPreviousLocalAudio(it) } },
            onSkipNext = { appContext?.let { playNextLocalAudio(it) } },
            onSeekTo = { positionMs -> seekTo(positionMs) },
            onSecondaryAction = { toggleMute() },
            onStopPlayback = { stop() }
        )
    }

    private fun registerRadioBridge(station: RadioStation, isPlayingNow: Boolean) {
        ActivePlaybackBridge.registerPlayer(
            title = station.name,
            subtitle = "${station.frequency} • Live FM Radio",
            streamUrl = station.streamUrl,
            artworkUri = "",
            isPlaying = isPlayingNow,
            isLive = true,
            isAudioPlayer = false,
            backgroundPlayEnabled = true,
            positionProvider = { 0L },
            durationProvider = { 0L },
            playbackSpeedProvider = { 1.0f },
            onPauseLocal = { runCatching { exoPlayer?.pause() } },
            onTogglePlayPause = { togglePlayPause() },
            onSecondaryAction = { toggleMute() },
            onStopPlayback = { stop() }
        )
    }
}
