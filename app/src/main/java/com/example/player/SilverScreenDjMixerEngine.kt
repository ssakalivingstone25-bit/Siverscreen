package com.example.player

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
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
import com.example.model.AudioTelemetrySnapshot
import com.example.model.CrossfaderCurve
import com.example.model.DjDeckId
import com.example.model.DjDeckState
import com.example.model.DjMixerState
import com.example.model.EchoBeatSync
import com.example.model.LocalAudioItem
import com.example.model.ProAudioDspSettings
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
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Real Dual-Deck DJ Mixing Engine (Deck A + Deck B running simultaneously).
 *
 * Each deck has its own independent ExoPlayer + real-time SilverScreenDspAudioProcessor executing:
 *  - Independent Channel Gain, 3-Band Isolator EQ (Low/Mid/High + Instant Kills) & Resonant Filter
 *  - Real Crossfader Curves (Smooth Blend, Constant Power, Sharp Scratch Cut)
 *  - Simultaneous Playback + Seamless Beat Looping (1/2, 1, 2, 4, 8 beats) + 4 Hot Cues (A–D)
 *  - Real Onset-Energy BPM Detection + Tap BPM + Mathematical Tempo/Pitch SYNC
 *  - Real Smooth Auto-Mix / Auto-Crossfade (4s / 8s / 12s) + MC Talkover (-12 dB ducking)
 *  - Shared Master SoundLab Rack (Sub-Harmonic Bass Synth, 3-Band Multiband Dynamics, 10-Band EQ,
 *    Ping-Pong Beat Echo, Club Hall Reverb, Jet Flanger, and True-Peak Anti-Clip PA Limiter)
 */
@OptIn(UnstableApi::class)
object SilverScreenDjMixerEngine {

    private var appContext: Context? = null
    private var playerA: ExoPlayer? = null
    private var playerB: ExoPlayer? = null
    private val dspA = SilverScreenDspAudioProcessor()
    private val dspB = SilverScreenDspAudioProcessor()

    private val tapHistoryA = ArrayDeque<Long>()
    private val tapHistoryB = ArrayDeque<Long>()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var pollingJob: Job? = null
    private var autoMixJob: Job? = null
    private var bpmJobA: Job? = null
    private var bpmJobB: Job? = null

    private val _state = MutableStateFlow(DjMixerState())
    val state: StateFlow<DjMixerState> = _state.asStateFlow()

    fun attachMasterDspSync() {
        applyDspToDeck(DjDeckId.A)
        applyDspToDeck(DjDeckId.B)
    }

    fun loadTrack(context: Context, deckId: DjDeckId, track: LocalAudioItem, autoPlay: Boolean = false) {
        val ctx = context.applicationContext
        appContext = ctx
        val player = runCatching { ensureDeckPlayer(ctx, deckId) }.getOrNull() ?: return

        val initial = currentDeck(deckId).copy(
            track = track,
            isPlaying = false,
            isBuffering = true,
            positionMs = 0L,
            durationMs = track.durationMs.coerceAtLeast(0L),
            isBpmDetected = false,
            nudgeDeltaSpeed = 0f,
            hotCuesMs = listOf(null, null, null, null),
            loopActive = false,
            loopStartMs = 0L,
            loopEndMs = 0L,
            cuePointMs = 0L,
            waveformPeaks = emptyList(),
            errorMessage = null
        )
        updateDeck(deckId) { initial }
        applyDspToDeck(deckId)
        applyEffectiveVolumes()

        val uri = toPlayableUri(track.contentUri)
        runCatching {
            player.playbackParameters = PlaybackParameters(initial.appliedPlaybackSpeed)
            player.setMediaItem(MediaItem.fromUri(uri))
            player.prepare()
            player.playWhenReady = autoPlay
            if (autoPlay) {
                RadioAudioManager.pauseForDjTakeover()
                startPolling()
            }
        }.onFailure {
            updateDeck(deckId) { it.copy(isPlaying = false, isBuffering = false, errorMessage = "Unable to load track on Deck ${deckId.name}.") }
        }

        // Kick off lightweight background energy-onset BPM + real 64-bar waveform analysis
        val analysisJob = scope.launch {
            val analysis = analyzeTrackBpmAndWaveform(ctx, track.contentUri)
            if (currentDeck(deckId).track?.id == track.id) {
                updateDeck(deckId) { d ->
                    d.copy(
                        bpm = analysis.bpm ?: d.bpm,
                        isBpmDetected = analysis.bpm != null || d.isBpmDetected,
                        waveformPeaks = analysis.waveformPeaks
                    )
                }
                if (_state.value.echoBeatSync != EchoBeatSync.FREE) {
                    applyDspToDeck(DjDeckId.A)
                    applyDspToDeck(DjDeckId.B)
                }
            }
        }
        if (deckId == DjDeckId.A) {
            bpmJobA?.cancel(); bpmJobA = analysisJob
        } else {
            bpmJobB?.cancel(); bpmJobB = analysisJob
        }
    }

    fun togglePlayPause(context: Context, deckId: DjDeckId) {
        val ctx = context.applicationContext
        appContext = ctx
        val deck = currentDeck(deckId)
        if (deck.track == null) return
        val player = runCatching { ensureDeckPlayer(ctx, deckId) }.getOrNull() ?: return

        runCatching {
            if (player.isPlaying) {
                player.pause()
                updateDeck(deckId) { it.copy(isPlaying = false) }
            } else {
                RadioAudioManager.pauseForDjTakeover()
                if (player.playbackState == Player.STATE_ENDED) {
                    player.seekTo(0L)
                } else if (player.playbackState == Player.STATE_IDLE) {
                    player.setMediaItem(MediaItem.fromUri(toPlayableUri(deck.track.contentUri)))
                    player.prepare()
                }
                player.playbackParameters = PlaybackParameters(deck.appliedPlaybackSpeed)
                player.play()
                updateDeck(deckId) { it.copy(isPlaying = true) }
                applyEffectiveVolumes()
                startPolling()
                syncMediaBridge()
            }
        }
    }

    fun pauseAllDecks() {
        runCatching { playerA?.pause() }
        runCatching { playerB?.pause() }
        autoMixJob?.cancel()
        autoMixJob = null
        _state.value = _state.value.copy(
            deckA = _state.value.deckA.copy(isPlaying = false),
            deckB = _state.value.deckB.copy(isPlaying = false),
            isAutoMixActive = false
        )
    }

    fun seekTo(deckId: DjDeckId, positionMs: Long) {
        val deck = currentDeck(deckId)
        val total = deck.durationMs.takeIf { it > 0L } ?: Long.MAX_VALUE
        val clamped = positionMs.coerceIn(0L, total)
        runCatching { playerFor(deckId)?.seekTo(clamped) }
        updateDeck(deckId) { it.copy(positionMs = clamped) }
    }

    fun cueDeck(deckId: DjDeckId) {
        val deck = currentDeck(deckId)
        val player = playerFor(deckId) ?: return
        if (deck.isPlaying) {
            runCatching {
                player.pause()
                player.seekTo(deck.cuePointMs)
            }
            updateDeck(deckId) { it.copy(isPlaying = false, positionMs = deck.cuePointMs) }
        } else {
            val newCue = deck.positionMs.coerceAtLeast(0L)
            updateDeck(deckId) { it.copy(cuePointMs = newCue) }
        }
    }

    fun triggerHotCue(deckId: DjDeckId, slotIndex: Int) {
        if (slotIndex !in 0..3) return
        val deck = currentDeck(deckId)
        val existing = deck.hotCuesMs.getOrNull(slotIndex)
        if (existing == null) {
            val updated = deck.hotCuesMs.toMutableList().apply { this[slotIndex] = deck.positionMs.coerceAtLeast(0L) }
            updateDeck(deckId) { it.copy(hotCuesMs = updated) }
        } else {
            seekTo(deckId, existing)
        }
    }

    fun clearHotCue(deckId: DjDeckId, slotIndex: Int) {
        if (slotIndex !in 0..3) return
        val updated = currentDeck(deckId).hotCuesMs.toMutableList().apply { this[slotIndex] = null }
        updateDeck(deckId) { it.copy(hotCuesMs = updated) }
    }

    fun toggleBeatLoop(deckId: DjDeckId, beats: Float) {
        val deck = currentDeck(deckId)
        if (deck.loopActive && abs(deck.loopBeats - beats) < 0.05f) {
            updateDeck(deckId) { it.copy(loopActive = false) }
            return
        }
        val loopLenMs = DjMixerState.computeLoopDurationMs(deck.effectiveBpm, beats)
        val start = deck.positionMs.coerceAtLeast(0L)
        val end = if (deck.durationMs > 0L) (start + loopLenMs).coerceAtMost(deck.durationMs) else start + loopLenMs
        updateDeck(deckId) {
            it.copy(
                loopActive = true,
                loopBeats = beats,
                loopStartMs = start,
                loopEndMs = end
            )
        }
        startPolling()
    }

    fun scaleBeatLoop(deckId: DjDeckId, factor: Float) {
        val deck = currentDeck(deckId)
        if (!deck.loopActive) return
        val nextBeats = (deck.loopBeats * factor).coerceIn(0.25f, 16f)
        val loopLenMs = DjMixerState.computeLoopDurationMs(deck.effectiveBpm, nextBeats)
        val start = deck.loopStartMs.coerceAtLeast(0L)
        val end = if (deck.durationMs > 0L) (start + loopLenMs).coerceAtMost(deck.durationMs) else start + loopLenMs
        updateDeck(deckId) {
            it.copy(loopBeats = nextBeats, loopEndMs = end)
        }
    }

    fun setPitchSpeed(deckId: DjDeckId, speed: Float) {
        val clamped = speed.coerceIn(0.75f, 1.50f)
        updateDeck(deckId) { it.copy(pitchSpeed = clamped) }
        val applied = currentDeck(deckId).appliedPlaybackSpeed
        runCatching { playerFor(deckId)?.playbackParameters = PlaybackParameters(applied) }
        if (_state.value.echoBeatSync != EchoBeatSync.FREE) {
            applyDspToDeck(DjDeckId.A)
            applyDspToDeck(DjDeckId.B)
        }
    }

    fun setNudge(deckId: DjDeckId, deltaSpeed: Float) {
        val clamped = deltaSpeed.coerceIn(-0.08f, 0.08f)
        updateDeck(deckId) { it.copy(nudgeDeltaSpeed = clamped) }
        val applied = currentDeck(deckId).appliedPlaybackSpeed
        runCatching { playerFor(deckId)?.playbackParameters = PlaybackParameters(applied) }
    }

    fun toggleDeckPfl(deckId: DjDeckId) {
        updateDeck(deckId) { it.copy(pflEnabled = !it.pflEnabled) }
        applyEffectiveVolumes()
    }

    fun toggleSplitCue() {
        _state.value = _state.value.copy(splitCueEnabled = !_state.value.splitCueEnabled)
        applyEffectiveVolumes()
    }

    fun toggleAutoCrossfade() {
        _state.value = _state.value.copy(autoCrossfadeEnabled = !_state.value.autoCrossfadeEnabled)
        if (_state.value.autoCrossfadeEnabled) startPolling()
    }

    fun setMasterGain(gain: Float) {
        _state.value = _state.value.copy(masterGain = gain.coerceIn(0f, 1f))
        applyEffectiveVolumes()
    }

    fun setEchoBeatSync(sync: EchoBeatSync) {
        val activeDeck = if (_state.value.crossfader <= 0f) _state.value.deckA else _state.value.deckB
        val syncedMs = DjMixerState.computeSyncedEchoTimeMs(
            bpm = activeDeck.effectiveBpm,
            sync = sync,
            fallbackMs = _state.value.masterEchoTimeMs
        )
        _state.value = _state.value.copy(echoBeatSync = sync, masterEchoTimeMs = syncedMs)
        applyDspToDeck(DjDeckId.A)
        applyDspToDeck(DjDeckId.B)
    }

    fun addToCrate(items: List<LocalAudioItem>) {
        if (items.isEmpty()) return
        val existing = _state.value.djCrate
        val merged = (existing + items).distinctBy { it.contentUri }
        _state.value = _state.value.copy(djCrate = merged)
    }

    fun removeFromCrate(trackId: String) {
        _state.value = _state.value.copy(djCrate = _state.value.djCrate.filterNot { it.id == trackId })
    }

    fun loadCrateTrackToDeck(context: Context, deckId: DjDeckId, track: LocalAudioItem, autoPlay: Boolean = false) {
        loadTrack(context, deckId, track, autoPlay = autoPlay)
    }

    fun tapBpm(deckId: DjDeckId, nowMs: Long = System.currentTimeMillis()) {
        val history = if (deckId == DjDeckId.A) tapHistoryA else tapHistoryB
        val last = history.lastOrNull()
        if (last != null && nowMs - last > 2_500L) {
            history.clear()
        }
        history.addLast(nowMs)
        while (history.size > 8) history.removeFirst()
        DjMixerState.computeBpmFromTapIntervals(history.toList())?.let { newBpm ->
            updateDeck(deckId) { it.copy(bpm = newBpm, isBpmDetected = true) }
        }
    }

    fun syncDeckToOther(slaveId: DjDeckId) {
        val masterId = if (slaveId == DjDeckId.A) DjDeckId.B else DjDeckId.A
        val master = currentDeck(masterId)
        val slave = currentDeck(slaveId)
        val syncedSpeed = DjMixerState.computeSyncPitchSpeed(
            slaveBpm = slave.bpm,
            masterEffectiveBpm = master.effectiveBpm
        )
        setPitchSpeed(slaveId, syncedSpeed)
    }

    fun setChannelGain(deckId: DjDeckId, gain: Float) {
        updateDeck(deckId) { it.copy(channelGain = gain.coerceIn(0f, 1.25f)) }
        applyEffectiveVolumes()
    }

    fun setDeckEq(
        deckId: DjDeckId,
        lowDb: Float = currentDeck(deckId).lowTrimDb,
        midDb: Float = currentDeck(deckId).midTrimDb,
        highDb: Float = currentDeck(deckId).highTrimDb
    ) {
        updateDeck(deckId) {
            it.copy(
                lowTrimDb = lowDb.coerceIn(-24f, 6f),
                midTrimDb = midDb.coerceIn(-24f, 6f),
                highTrimDb = highDb.coerceIn(-24f, 6f)
            )
        }
        applyDspToDeck(deckId)
    }

    fun toggleDeckKill(deckId: DjDeckId, band: RadioAudioManager.DjIsolatorBand) {
        updateDeck(deckId) { d ->
            when (band) {
                RadioAudioManager.DjIsolatorBand.LOW -> d.copy(lowKill = !d.lowKill)
                RadioAudioManager.DjIsolatorBand.MID -> d.copy(midKill = !d.midKill)
                RadioAudioManager.DjIsolatorBand.HIGH -> d.copy(highKill = !d.highKill)
            }
        }
        applyDspToDeck(deckId)
    }

    fun setDeckColorFilter(deckId: DjDeckId, value: Float) {
        updateDeck(deckId) { it.copy(colorFilter = value.coerceIn(-1f, 1f)) }
        applyDspToDeck(deckId)
    }

    fun setCrossfader(value: Float) {
        _state.value = _state.value.copy(crossfader = value.coerceIn(-1f, 1f))
        applyEffectiveVolumes()
    }

    fun setCrossfaderCurve(curve: CrossfaderCurve) {
        _state.value = _state.value.copy(crossfaderCurve = curve)
        applyEffectiveVolumes()
    }

    fun setMasterFx(
        echoMix: Float = _state.value.masterEchoMix,
        echoTimeMs: Float = _state.value.masterEchoTimeMs,
        reverbMix: Float = _state.value.masterReverbMix,
        flangerMix: Float = _state.value.masterFlangerMix,
        colorFilter: Float = _state.value.masterColorFilter
    ) {
        _state.value = _state.value.copy(
            masterEchoMix = echoMix.coerceIn(0f, 1f),
            masterEchoTimeMs = echoTimeMs.coerceIn(120f, 900f),
            masterReverbMix = reverbMix.coerceIn(0f, 1f),
            masterFlangerMix = flangerMix.coerceIn(0f, 1f),
            masterColorFilter = colorFilter.coerceIn(-1f, 1f)
        )
        applyDspToDeck(DjDeckId.A)
        applyDspToDeck(DjDeckId.B)
    }

    fun toggleTalkover() {
        _state.value = _state.value.copy(masterTalkover = !_state.value.masterTalkover)
        applyDspToDeck(DjDeckId.A)
        applyDspToDeck(DjDeckId.B)
        applyEffectiveVolumes()
    }

    fun setAutoMixDuration(seconds: Int) {
        _state.value = _state.value.copy(autoMixDurationSec = seconds.coerceIn(2, 24))
    }

    fun triggerAutoMix(context: Context) {
        val st = _state.value
        if (st.isAutoMixActive) {
            autoMixJob?.cancel()
            autoMixJob = null
            _state.value = st.copy(isAutoMixActive = false)
            return
        }
        val targetB = st.crossfader < 0.0f
        val targetDeckId = if (targetB) DjDeckId.B else DjDeckId.A
        val targetDeck = currentDeck(targetDeckId)
        if (targetDeck.track != null && !targetDeck.isPlaying) {
            togglePlayPause(context, targetDeckId)
        }
        val startX = st.crossfader
        val endX = if (targetB) 1.0f else -1.0f
        val durationMs = (st.autoMixDurationSec * 1000L).coerceAtLeast(2_000L)
        _state.value = _state.value.copy(isAutoMixActive = true)
        autoMixJob?.cancel()
        autoMixJob = scope.launch {
            val steps = (durationMs / 60L).toInt().coerceAtLeast(20)
            for (step in 1..steps) {
                val t = step.toFloat() / steps.toFloat()
                // Smooth cosine easing for effortless ceremony/club transitions
                val eased = (0.5 - 0.5 * kotlin.math.cos(t * Math.PI)).toFloat()
                setCrossfader(startX + (endX - startX) * eased)
                delay(60L)
            }
            setCrossfader(endX)
            val oldDeckId = if (targetB) DjDeckId.A else DjDeckId.B
            if (currentDeck(oldDeckId).isPlaying) {
                runCatching { playerFor(oldDeckId)?.pause() }
                updateDeck(oldDeckId) { it.copy(isPlaying = false) }
            }
            _state.value = _state.value.copy(isAutoMixActive = false)
        }
    }

    fun getDeckTelemetry(deckId: DjDeckId): AudioTelemetrySnapshot {
        return if (deckId == DjDeckId.A) dspA.getTelemetry() else dspB.getTelemetry()
    }

    fun getCombinedMasterTelemetry(): AudioTelemetrySnapshot {
        val a = dspA.getTelemetry()
        val b = dspB.getTelemetry()
        val bands = FloatArray(a.bandLevels.size) { idx ->
            max(a.bandLevels.getOrElse(idx) { 0f }, b.bandLevels.getOrElse(idx) { 0f })
        }
        return AudioTelemetrySnapshot(
            bandLevels = bands,
            peakLeftDb = max(a.peakLeftDb, b.peakLeftDb),
            peakRightDb = max(a.peakRightDb, b.peakRightDb),
            rmsLeftDb = max(a.rmsLeftDb, b.rmsLeftDb),
            rmsRightDb = max(a.rmsRightDb, b.rmsRightDb),
            subBassEnergy = max(a.subBassEnergy, b.subBassEnergy),
            limiterGainReductionDb = kotlin.math.min(a.limiterGainReductionDb, b.limiterGainReductionDb),
            lowBandGrDb = kotlin.math.min(a.lowBandGrDb, b.lowBandGrDb),
            midBandGrDb = kotlin.math.min(a.midBandGrDb, b.midBandGrDb),
            highBandGrDb = kotlin.math.min(a.highBandGrDb, b.highBandGrDb),
            isSignalActive = a.isSignalActive || b.isSignalActive
        )
    }

    internal fun resetForTests() {
        autoMixJob?.cancel(); autoMixJob = null
        pollingJob?.cancel(); pollingJob = null
        bpmJobA?.cancel(); bpmJobA = null
        bpmJobB?.cancel(); bpmJobB = null
        runCatching { playerA?.release() }
        runCatching { playerB?.release() }
        playerA = null
        playerB = null
        dspA.reset()
        dspB.reset()
        tapHistoryA.clear()
        tapHistoryB.clear()
        _state.value = DjMixerState()
    }

    private fun applyEffectiveVolumes() {
        val st = _state.value
        val (xfA, xfB) = DjMixerState.computeCrossfaderGains(st.crossfader, st.crossfaderCurve)
        val rawA = (xfA * st.deckA.channelGain * st.masterGain).coerceIn(0f, 1f)
        val rawB = (xfB * st.deckB.channelGain * st.masterGain).coerceIn(0f, 1f)
        val headroom = DjMixerState.computeSharedBusHeadroomScale(
            deckAActive = st.deckA.isPlaying,
            deckBActive = st.deckB.isPlaying,
            effectiveGainA = rawA,
            effectiveGainB = rawB
        )
        if (st.splitCueEnabled) {
            // In Split-Cue mode keep ExoPlayer unity gain so DSP routes L=PA Master / R=Headphone PFL
            runCatching { playerA?.volume = 1f }
            runCatching { playerB?.volume = 1f }
            val cueA = if (st.deckA.pflEnabled) st.deckA.channelGain.coerceIn(0f, 1f) else 0f
            val cueB = if (st.deckB.pflEnabled) st.deckB.channelGain.coerceIn(0f, 1f) else 0f
            val cueHeadroom = if (st.deckA.pflEnabled && st.deckB.pflEnabled) 0.65f else 1f
            dspA.setBusRouting(
                headroomScale = 1f,
                splitCueEnabled = true,
                masterOutGain = (rawA * headroom).coerceIn(0f, 1f),
                cueOutGain = (cueA * cueHeadroom).coerceIn(0f, 1f)
            )
            dspB.setBusRouting(
                headroomScale = 1f,
                splitCueEnabled = true,
                masterOutGain = (rawB * headroom).coerceIn(0f, 1f),
                cueOutGain = (cueB * cueHeadroom).coerceIn(0f, 1f)
            )
        } else {
            runCatching { playerA?.volume = rawA }
            runCatching { playerB?.volume = rawB }
            dspA.setBusRouting(
                headroomScale = headroom,
                splitCueEnabled = false,
                masterOutGain = 1f,
                cueOutGain = 0f
            )
            dspB.setBusRouting(
                headroomScale = headroom,
                splitCueEnabled = false,
                masterOutGain = 1f,
                cueOutGain = 0f
            )
        }
        if (st.linkedHeadroomScale != headroom ||
            st.deckA.effectiveOutputGain != rawA ||
            st.deckB.effectiveOutputGain != rawB
        ) {
            _state.value = st.copy(
                linkedHeadroomScale = headroom,
                deckA = st.deckA.copy(effectiveOutputGain = rawA),
                deckB = st.deckB.copy(effectiveOutputGain = rawB)
            )
        }
    }

    private fun applyDspToDeck(deckId: DjDeckId) {
        val master = RadioAudioManager.state.value.dspSettings
        val mixer = _state.value
        val deck = currentDeck(deckId)
        val combinedFilter = (deck.colorFilter + mixer.masterColorFilter).coerceIn(-1f, 1f)
        val activeDeckForBpm = if (mixer.crossfader <= 0f) mixer.deckA else mixer.deckB
        val syncedEchoMs = DjMixerState.computeSyncedEchoTimeMs(
            bpm = activeDeckForBpm.effectiveBpm,
            sync = mixer.echoBeatSync,
            fallbackMs = mixer.masterEchoTimeMs
        )
        val merged: ProAudioDspSettings = master.copy(
            djLowTrimDb = (master.djLowTrimDb + deck.lowTrimDb).coerceIn(-24f, 6f),
            djMidTrimDb = (master.djMidTrimDb + deck.midTrimDb).coerceIn(-24f, 6f),
            djHighTrimDb = (master.djHighTrimDb + deck.highTrimDb).coerceIn(-24f, 6f),
            djLowKill = master.djLowKill || deck.lowKill,
            djMidKill = master.djMidKill || deck.midKill,
            djHighKill = master.djHighKill || deck.highKill,
            colorFilter = combinedFilter,
            echoMix = max(master.echoMix, mixer.masterEchoMix),
            echoTimeMs = syncedEchoMs,
            reverbMix = max(master.reverbMix, mixer.masterReverbMix),
            flangerMix = max(master.flangerMix, mixer.masterFlangerMix),
            talkoverDucking = master.talkoverDucking || mixer.masterTalkover
        )
        if (deckId == DjDeckId.A) dspA.updateSettings(merged) else dspB.updateSettings(merged)
    }

    private fun ensureDeckPlayer(context: Context, deckId: DjDeckId): ExoPlayer {
        val existing = if (deckId == DjDeckId.A) playerA else playerB
        if (existing != null) return existing

        val processor = if (deckId == DjDeckId.A) dspA else dspB
        val httpFactory = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setUserAgent("Mozilla/5.0 (Linux; Android 14) SilverScreenDJ/2.0")
        val mediaSourceFactory = DefaultMediaSourceFactory(DefaultDataSource.Factory(context, httpFactory))
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(2_000, 10_000, 400, 900)
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()

        val audioAttrs = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val renderersFactory = object : DefaultRenderersFactory(context) {
            override fun buildAudioSink(
                ctx: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                return DefaultAudioSink.Builder(ctx)
                    .setEnableFloatOutput(enableFloatOutput)
                    .setEnableAudioTrackPlaybackParams(false)
                    .setAudioProcessors(arrayOf(processor))
                    .build()
            }
        }

        // Request audio focus ONLY on Deck A so BOTH decks play simultaneously without interrupting each other
        val handleFocus = (deckId == DjDeckId.A)
        return ExoPlayer.Builder(context, renderersFactory)
            .setLoadControl(loadControl)
            .setMediaSourceFactory(mediaSourceFactory)
            .setAudioAttributes(audioAttrs, handleFocus)
            .setHandleAudioBecomingNoisy(deckId == DjDeckId.A)
            .build()
            .also { player ->
                player.addListener(createDeckListener(deckId))
                if (deckId == DjDeckId.A) playerA = player else playerB = player
            }
    }

    private fun createDeckListener(deckId: DjDeckId) = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            val player = playerFor(deckId) ?: return
            val rawDur = runCatching { player.duration }.getOrDefault(C.TIME_UNSET)
            updateDeck(deckId) { d ->
                val dur = if (rawDur != C.TIME_UNSET && rawDur > 0L) rawDur else d.durationMs
                d.copy(
                    isBuffering = playbackState == Player.STATE_BUFFERING,
                    durationMs = dur,
                    isPlaying = if (playbackState == Player.STATE_ENDED) false else d.isPlaying
                )
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            updateDeck(deckId) { it.copy(isPlaying = isPlaying) }
            if (isPlaying) startPolling()
            syncMediaBridge()
        }

        override fun onPlayerError(error: PlaybackException) {
            updateDeck(deckId) {
                it.copy(
                    isPlaying = false,
                    isBuffering = false,
                    errorMessage = "Deck ${deckId.name} playback error. Try re-selecting this file."
                )
            }
        }
    }

    private fun syncMediaBridge() {
        val st = _state.value
        val activeDeck = when {
            st.deckA.isPlaying && st.deckB.isPlaying -> if (st.crossfader <= 0f) st.deckA else st.deckB
            st.deckA.isPlaying -> st.deckA
            st.deckB.isPlaying -> st.deckB
            else -> return
        }
        val track = activeDeck.track ?: return
        ActivePlaybackBridge.registerPlayer(
            title = "${track.title} (DJ Deck ${activeDeck.deckId.name})",
            subtitle = "${track.artist} • SilverScreen DJ Mixer",
            streamUrl = track.contentUri,
            artworkUri = track.contentUri,
            isPlaying = true,
            isLive = false,
            isAudioPlayer = true,
            backgroundPlayEnabled = true,
            positionProvider = { activeDeck.positionMs },
            durationProvider = { activeDeck.durationMs },
            playbackSpeedProvider = { activeDeck.pitchSpeed },
            onPauseLocal = { pauseAllDecks() },
            onTogglePlayPause = {
                val ctx = appContext ?: return@registerPlayer
                if (_state.value.isAnyDeckPlaying) pauseAllDecks()
                else togglePlayPause(ctx, activeDeck.deckId)
            },
            onSecondaryAction = { toggleTalkover() },
            onStopPlayback = { pauseAllDecks() }
        )
        appContext?.let { ctx ->
            PlaybackBackgroundService.startOrUpdate(
                context = ctx,
                title = "DJ Live • ${track.title}",
                subtitle = "${track.artist} • SilverScreen Dual-Deck",
                isPlaying = true,
                isLive = false
            )
        }
    }

    private fun startPolling() {
        if (pollingJob?.isActive == true) return
        pollingJob = scope.launch {
            while (isActive) {
                val st = _state.value
                val pA = playerA
                val pB = playerB
                if (pA == null && pB == null) break

                val telA = dspA.getTelemetry()
                val telB = dspB.getTelemetry()

                var nextA = st.deckA
                var nextB = st.deckB

                if (pA != null && nextA.track != null) {
                    val pos = runCatching { pA.currentPosition }.getOrDefault(nextA.positionMs).coerceAtLeast(0L)
                    if (nextA.loopActive && nextA.loopEndMs > nextA.loopStartMs && pos >= nextA.loopEndMs) {
                        runCatching { pA.seekTo(nextA.loopStartMs) }
                        nextA = nextA.copy(positionMs = nextA.loopStartMs, peakLevel = max(telA.peakNormalizedLeft, telA.peakNormalizedRight))
                    } else {
                        nextA = nextA.copy(positionMs = pos, peakLevel = max(telA.peakNormalizedLeft, telA.peakNormalizedRight))
                    }
                }

                if (pB != null && nextB.track != null) {
                    val pos = runCatching { pB.currentPosition }.getOrDefault(nextB.positionMs).coerceAtLeast(0L)
                    if (nextB.loopActive && nextB.loopEndMs > nextB.loopStartMs && pos >= nextB.loopEndMs) {
                        runCatching { pB.seekTo(nextB.loopStartMs) }
                        nextB = nextB.copy(positionMs = nextB.loopStartMs, peakLevel = max(telB.peakNormalizedLeft, telB.peakNormalizedRight))
                    } else {
                        nextB = nextB.copy(positionMs = pos, peakLevel = max(telB.peakNormalizedLeft, telB.peakNormalizedRight))
                    }
                }

                _state.value = st.copy(deckA = nextA, deckB = nextB)
                applyEffectiveVolumes()

                // Ceremony Auto-Pilot: auto-trigger smooth crossfade when active deck nears track end
                val ctx = appContext
                if (ctx != null && st.autoCrossfadeEnabled && !st.isAutoMixActive) {
                    val activeId = if (st.crossfader <= 0f) DjDeckId.A else DjDeckId.B
                    val otherId = if (activeId == DjDeckId.A) DjDeckId.B else DjDeckId.A
                    val activeDeck = if (activeId == DjDeckId.A) nextA else nextB
                    val otherDeck = if (otherId == DjDeckId.A) nextA else nextB
                    val remainingMs = activeDeck.durationMs - activeDeck.positionMs
                    val triggerWindowMs = ((st.autoMixDurationSec + 2) * 1000L).coerceAtLeast(6_000L)
                    if (activeDeck.isPlaying && activeDeck.durationMs > 15_000L && remainingMs in 1_000L..triggerWindowMs) {
                        if (otherDeck.track == null && st.djCrate.isNotEmpty()) {
                            val nextCrateTrack = st.djCrate.firstOrNull { it.contentUri != activeDeck.track?.contentUri }
                            if (nextCrateTrack != null) {
                                removeFromCrate(nextCrateTrack.id)
                                loadTrack(ctx, otherId, nextCrateTrack, autoPlay = true)
                                triggerAutoMix(ctx)
                            }
                        } else if (otherDeck.track != null) {
                            triggerAutoMix(ctx)
                        }
                    }
                }

                val hasActiveLoop = (nextA.isPlaying && nextA.loopActive) || (nextB.isPlaying && nextB.loopActive)
                val pollDelayMs = when {
                    hasActiveLoop -> 16L
                    nextA.isPlaying || nextB.isPlaying || st.isAutoMixActive -> 50L
                    else -> 200L
                }
                delay(pollDelayMs)
            }
        }
    }

    private data class TrackAnalysisResult(
        val bpm: Float?,
        val waveformPeaks: List<Float>
    )

    private suspend fun analyzeTrackBpmAndWaveform(context: Context, uriString: String): TrackAnalysisResult = withContext(Dispatchers.IO) {
        if (uriString.startsWith("http://") || uriString.startsWith("https://")) {
            return@withContext TrackAnalysisResult(null, emptyList())
        }
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(context, toPlayableUri(uriString), null)
            var audioTrackIndex = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    format = f
                    break
                }
            }
            if (audioTrackIndex < 0 || format == null) return@withContext TrackAnalysisResult(null, emptyList())
            extractor.selectTrack(audioTrackIndex)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: return@withContext TrackAnalysisResult(null, emptyList())
            var sampleRate = if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                format.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceAtLeast(8_000)
            } else 44_100
            var channels = if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                format.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 8)
            } else 2
            var isFloatPcm = false

            // Skip intro when track is long enough and sample ~18s for beat onset & waveform
            val durationUs = if (format.containsKey(MediaFormat.KEY_DURATION)) {
                format.getLong(MediaFormat.KEY_DURATION)
            } else 0L
            if (durationUs > 20_000_000L) {
                extractor.seekTo(12_000_000L, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
            }
            codec = MediaCodec.createDecoderByType(mime).apply {
                configure(format, null, null, 0)
                start()
            }

            var windowSamples = (sampleRate * 0.025).toInt().coerceAtLeast(128) // 25ms energy windows
            val energies = ArrayList<Double>(800)
            var accSq = 0.0
            var accCount = 0
            val info = MediaCodec.BufferInfo()
            var sawEos = false
            val targetWindows = 720 // ~18 seconds
            val deadlineMs = System.currentTimeMillis() + 6_000L

            while (!sawEos && energies.size < targetWindows && System.currentTimeMillis() < deadlineMs) {
                val inIdx = codec.dequeueInputBuffer(5_000L)
                if (inIdx >= 0) {
                    val inBuf = codec.getInputBuffer(inIdx)
                    if (inBuf != null) {
                        inBuf.clear()
                        val size = extractor.readSampleData(inBuf, 0)
                        if (size < 0) {
                            codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            sawEos = true
                        } else {
                            codec.queueInputBuffer(inIdx, 0, size, extractor.sampleTime.coerceAtLeast(0L), 0)
                            extractor.advance()
                        }
                    }
                }
                val outIdx = codec.dequeueOutputBuffer(info, 5_000L)
                if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val outFmt = runCatching { codec.outputFormat }.getOrNull()
                    if (outFmt != null) {
                        if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            sampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceAtLeast(8_000)
                            windowSamples = (sampleRate * 0.025).toInt().coerceAtLeast(128)
                        }
                        if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            channels = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 8)
                        }
                        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.N &&
                            outFmt.containsKey(MediaFormat.KEY_PCM_ENCODING)
                        ) {
                            isFloatPcm = outFmt.getInteger(MediaFormat.KEY_PCM_ENCODING) ==
                                android.media.AudioFormat.ENCODING_PCM_FLOAT
                        }
                    }
                } else if (outIdx >= 0) {
                    val outBuf = codec.getOutputBuffer(outIdx)
                    if (outBuf != null && info.size > 0 && info.offset >= 0 && info.offset + info.size <= outBuf.capacity()) {
                        outBuf.position(info.offset)
                        outBuf.limit(info.offset + info.size)
                        outBuf.order(java.nio.ByteOrder.nativeOrder())
                        val frameThreshold = (windowSamples * channels).coerceAtLeast(128)
                        if (isFloatPcm) {
                            val floatBuf = outBuf.asFloatBuffer()
                            while (floatBuf.hasRemaining() && energies.size < targetWindows) {
                                val raw = floatBuf.get().toDouble()
                                val s = if (raw.isFinite()) raw.coerceIn(-1.0, 1.0) else 0.0
                                accSq += s * s
                                accCount++
                                if (accCount >= frameThreshold) {
                                    energies.add(sqrt(accSq / accCount))
                                    accSq = 0.0
                                    accCount = 0
                                }
                            }
                        } else {
                            val shortBuf = outBuf.asShortBuffer()
                            while (shortBuf.hasRemaining() && energies.size < targetWindows) {
                                val s = shortBuf.get() / 32768.0
                                accSq += s * s
                                accCount++
                                if (accCount >= frameThreshold) {
                                    energies.add(sqrt(accSq / accCount))
                                    accSq = 0.0
                                    accCount = 0
                                }
                            }
                        }
                    }
                    codec.releaseOutputBuffer(outIdx, false)
                    if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) sawEos = true
                }
            }
            if (energies.isEmpty()) return@withContext TrackAnalysisResult(null, emptyList())

            // Downsample real decoded RMS energy into 64 crisp visual waveform bars
            val barCount = 64
            val maxEnergy = energies.maxOrNull()?.takeIf { it > 0.001 } ?: 1.0
            val waveform = List(barCount) { barIdx ->
                val startIdx = (barIdx * energies.size) / barCount
                val endIdx = (((barIdx + 1) * energies.size) / barCount).coerceAtLeast(startIdx + 1).coerceAtMost(energies.size)
                var peak = 0.0
                for (k in startIdx until endIdx) {
                    if (energies[k] > peak) peak = energies[k]
                }
                (peak / maxEnergy).toFloat().coerceIn(0.08f, 1.0f)
            }

            if (energies.size < 160) return@withContext TrackAnalysisResult(null, waveform)

            // Spectral/energy onset flux -> normalized autocorrelation over 75..170 BPM
            val flux = DoubleArray(energies.size - 1) { idx ->
                max(0.0, energies[idx + 1] - energies[idx])
            }
            var bestLag = -1
            var bestScore = 0.0
            val minLag = (60.0 / (170.0 * 0.025)).toInt().coerceAtLeast(8)
            val maxLag = (60.0 / (75.0 * 0.025)).toInt().coerceAtMost(flux.size / 2)
            for (lag in minLag..maxLag) {
                var score = 0.0
                for (i in 0 until flux.size - lag) {
                    score += flux[i] * flux[i + lag]
                }
                if (score > bestScore) {
                    bestScore = score
                    bestLag = lag
                }
            }
            val detected = if (bestLag > 0) (60.0 / (bestLag * 0.025)).toFloat().takeIf { it in 70f..175f } else null
            TrackAnalysisResult(detected, waveform)
        } catch (_: Exception) {
            TrackAnalysisResult(null, emptyList())
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    private fun playerFor(deckId: DjDeckId): ExoPlayer? = if (deckId == DjDeckId.A) playerA else playerB
    private fun currentDeck(deckId: DjDeckId): DjDeckState = if (deckId == DjDeckId.A) _state.value.deckA else _state.value.deckB

    private fun updateDeck(deckId: DjDeckId, transform: (DjDeckState) -> DjDeckState) {
        val st = _state.value
        _state.value = if (deckId == DjDeckId.A) {
            st.copy(deckA = transform(st.deckA))
        } else {
            st.copy(deckB = transform(st.deckB))
        }
    }

    private fun toPlayableUri(rawUri: String): Uri {
        val trimmed = rawUri.trim()
        return if (trimmed.contains("://")) Uri.parse(trimmed) else Uri.fromFile(File(trimmed))
    }
}
