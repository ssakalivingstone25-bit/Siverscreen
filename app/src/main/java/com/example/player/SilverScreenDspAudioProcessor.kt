package com.example.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.example.model.AudioTelemetrySnapshot
import com.example.model.PRO_EQ_BAND_FREQUENCIES_HZ
import com.example.model.PRO_SPECTRUM_BAND_COUNT
import com.example.model.ProAudioDspSettings
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * Real-time, zero-allocation broadcast & club mastering DSP engine running directly inside
 * ExoPlayer's PCM audio sink:
 *
 *  Subsonic 28Hz HPF -> Sub-Harmonic Bass Synthesizer (MaxxBass/DBX 120A style)
 *   -> Tight Sub Shelf (48Hz) -> Kick Punch (85Hz) -> Mud Killer (280Hz)
 *   -> 10-Band ISO Graphic EQ -> DJ 3-Band Isolator & Kill Switches
 *   -> Live DJ Performance FX (Bipolar Resonant LPF/HPF, Stereo Ping-Pong Echo, Club Hall Reverb, Flanger)
 *   -> Harmonic Air Exciter -> Mid/Side Stereo Widener / Mono Safe
 *   -> 3-Band Linkwitz-Riley-Style Multiband Dynamics (bass NEVER squashes vocals!)
 *   -> MC Talkover Smooth Ducking (-12dB) -> True-Peak Ceremony PA Anti-Clip Limiter
 *   -> 16-Band Spectrum + L/R Peak/RMS + Per-Band Gain-Reduction Telemetry
 */
@OptIn(UnstableApi::class)
class SilverScreenDspAudioProcessor(
    initialSettings: ProAudioDspSettings = ProAudioDspSettings()
) : BaseAudioProcessor() {

    @Volatile
    private var targetSettings: ProAudioDspSettings = initialSettings.normalized()

    @Volatile
    private var activeTelemetry: AudioTelemetrySnapshot = AudioTelemetrySnapshot.SILENT

    private var currentSampleRate: Int = 48_000
    private var currentChannelCount: Int = 2
    private var currentEncoding: Int = C.ENCODING_PCM_16BIT

    // Subsonic & Tone shaping double-precision biquads
    private val subsonicHpfL = BiquadFilter()
    private val subsonicHpfR = BiquadFilter()
    private val subBassShelfL = BiquadFilter()
    private val subBassShelfR = BiquadFilter()
    private val kickPunchL = BiquadFilter()
    private val kickPunchR = BiquadFilter()
    private val mudCutL = BiquadFilter()
    private val mudCutR = BiquadFilter()

    // Sub-Harmonic Bass Synthesizer (extracts 45–115Hz fundamental -> generates clean 2nd harmonic)
    private val subSynthExtractL = BiquadFilter()
    private val subSynthExtractR = BiquadFilter()
    private val subSynthShapeL = BiquadFilter()
    private val subSynthShapeR = BiquadFilter()

    // 10-Band ISO Graphic EQ
    private val eqBandsL = Array(10) { BiquadFilter() }
    private val eqBandsR = Array(10) { BiquadFilter() }

    // DJ 3-Band Isolator + Kill Switches
    private val djLowL = BiquadFilter()
    private val djLowR = BiquadFilter()
    private val djMidL = BiquadFilter()
    private val djMidR = BiquadFilter()
    private val djHighL = BiquadFilter()
    private val djHighR = BiquadFilter()

    // Live DJ Bipolar Resonant Color Filter (24dB/oct dual cascade)
    private val colorFilterL1 = BiquadFilter()
    private val colorFilterL2 = BiquadFilter()
    private val colorFilterR1 = BiquadFilter()
    private val colorFilterR2 = BiquadFilter()

    // Harmonic Air Exciter
    private val exciterHpfL = BiquadFilter()
    private val exciterHpfR = BiquadFilter()

    // 3-Band Crossover Splits for Multiband Dynamics (160Hz & 3.2kHz)
    private val xoverLowL = BiquadFilter()
    private val xoverLowR = BiquadFilter()
    private val xoverHighL = BiquadFilter()
    private val xoverHighR = BiquadFilter()

    // Multiband Dynamics Envelopes
    private var mbLowEnv = 0.0
    private var mbMidEnv = 0.0
    private var mbHighEnv = 0.0
    private var smoothedLowGrDb = 0.0
    private var smoothedMidGrDb = 0.0
    private var smoothedHighGrDb = 0.0

    // Pre-allocated Stereo Ping-Pong Beat Echo Delay Buffer (max 1.05s at 48kHz)
    private val echoMaxSamples = 52_000
    private val echoBufL = FloatArray(echoMaxSamples)
    private val echoBufR = FloatArray(echoMaxSamples)
    private var echoWriteIdx = 0

    // Pre-allocated Stereo Club Hall Reverb (4 parallel Schroeder combs + 2 all-pass diffusers per channel)
    private val combDelaysL = intArrayOf(1557, 1617, 1491, 1422)
    private val combDelaysR = intArrayOf(1580, 1640, 1514, 1445)
    private val combBufsL = Array(4) { FloatArray(combDelaysL[it]) }
    private val combBufsR = Array(4) { FloatArray(combDelaysR[it]) }
    private val combIdxL = IntArray(4)
    private val combIdxR = IntArray(4)
    private val combStoreL = FloatArray(4)
    private val combStoreR = FloatArray(4)
    private val allPassDelaysL = intArrayOf(225, 556)
    private val allPassDelaysR = intArrayOf(248, 579)
    private val allPassBufsL = Array(2) { FloatArray(allPassDelaysL[it]) }
    private val allPassBufsR = Array(2) { FloatArray(allPassDelaysR[it]) }
    private val allPassIdxL = IntArray(2)
    private val allPassIdxR = IntArray(2)

    // Pre-allocated Stereo Jet Flanger Buffer
    private val flangerBufSize = 2048
    private val flangerBufL = FloatArray(flangerBufSize)
    private val flangerBufR = FloatArray(flangerBufSize)
    private var flangerWriteIdx = 0
    private var flangerLfoPhase = 0.0

    // 16-band logarithmic spectrum analyzer filters
    private val meterBands = Array(PRO_SPECTRUM_BAND_COUNT) { BiquadFilter() }
    private val meterBandEnvelopes = FloatArray(PRO_SPECTRUM_BAND_COUNT)
    private val subEnergyFilter = BiquadFilter()

    // Dynamics & anti-clipping PA limiter state
    private var limiterEnvelope = 1.0
    private var smoothedLimiterGrDb = 0.0
    private var smoothedPreampLinear = 1.0
    private var smoothedTalkoverGain = 1.0
    private var smoothedSubEnergy = 0.0
    private var smoothedPeakL = 0.0
    private var smoothedPeakR = 0.0
    private var smoothedRmsL = 0.0
    private var smoothedRmsR = 0.0

    private var appliedSettings: ProAudioDspSettings? = null
    private var appliedSampleRate: Int = -1
    private var samplesSinceTelemetryPublish = 0

    @Volatile
    private var busHeadroomScale: Float = 1.0f

    @Volatile
    private var splitCueActive: Boolean = false

    @Volatile
    private var splitMasterGain: Float = 1.0f

    @Volatile
    private var splitCueGain: Float = 0.0f

    private var smoothedHeadroomScale = 1.0
    private var smoothedSplitMasterGain = 1.0
    private var smoothedSplitCueGain = 0.0

    private val stereoWork = DoubleArray(2)

    fun updateSettings(settings: ProAudioDspSettings) {
        targetSettings = settings.normalized()
    }

    /**
     * Configures cooperative dual-deck shared master bus headroom and optional
     * Split-Mono Headphone Pre-Cue (Left = PA Master, Right = Headphone PFL Cue).
     */
    fun setBusRouting(
        headroomScale: Float,
        splitCueEnabled: Boolean,
        masterOutGain: Float,
        cueOutGain: Float
    ) {
        busHeadroomScale = headroomScale.coerceIn(0.35f, 1.0f)
        splitCueActive = splitCueEnabled
        splitMasterGain = masterOutGain.coerceIn(0f, 1.0f)
        splitCueGain = cueOutGain.coerceIn(0f, 1.0f)
    }

    fun getSettings(): ProAudioDspSettings = targetSettings

    fun getTelemetry(): AudioTelemetrySnapshot = activeTelemetry

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        val supportedEncoding = inputAudioFormat.encoding == C.ENCODING_PCM_16BIT ||
            inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT
        if (!supportedEncoding || inputAudioFormat.channelCount !in 1..8) {
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
        currentSampleRate = inputAudioFormat.sampleRate.coerceAtLeast(8_000)
        currentChannelCount = inputAudioFormat.channelCount
        currentEncoding = inputAudioFormat.encoding
        reconfigureFiltersIfNeeded(force = true)
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        reconfigureFiltersIfNeeded(force = false)
        val settings = targetSettings
        val bytesPerSample = if (currentEncoding == C.ENCODING_PCM_FLOAT) 4 else 2
        val frameSize = currentChannelCount * bytesPerSample
        val frameCount = remaining / frameSize
        if (frameCount <= 0) {
            inputBuffer.position(inputBuffer.limit())
            return
        }

        val outBuffer = replaceOutputBuffer(frameCount * frameSize)
        outBuffer.order(ByteOrder.nativeOrder())
        val inOrder = inputBuffer.order()
        inputBuffer.order(ByteOrder.nativeOrder())

        var blockPeakL = 0.0
        var blockPeakR = 0.0
        var blockSqL = 0.0
        var blockSqR = 0.0
        var blockSubSq = 0.0
        var maxLimGrDb = 0.0
        var maxLowGrDb = 0.0
        var maxMidGrDb = 0.0
        var maxHighGrDb = 0.0

        val sr = currentSampleRate.toDouble()
        val limAttack = exp(-1.0 / (sr * 0.00035))
        val limRelease = exp(-1.0 / (sr * 0.095))
        val lowAttack = exp(-1.0 / (sr * 0.014))
        val lowRelease = exp(-1.0 / (sr * 0.130))
        val midAttack = exp(-1.0 / (sr * 0.008))
        val midRelease = exp(-1.0 / (sr * 0.085))
        val highAttack = exp(-1.0 / (sr * 0.003))
        val highRelease = exp(-1.0 / (sr * 0.060))
        val gainSmooth = exp(-1.0 / (sr * 0.012))

        val targetPreamp = if (settings.dspEnabled) dbToLinear(settings.preampDb.toDouble()) else 1.0
        val targetTalkover = if (settings.dspEnabled && settings.talkoverDucking) dbToLinear(-12.0) else 1.0
        val limiterActive = settings.dspEnabled && settings.limiterEnabled
        val subSynthAmount = if (settings.dspEnabled) settings.subHarmonicSynth.toDouble() else 0.0
        val multibandAmount = if (settings.dspEnabled) max(settings.multibandAmount, settings.bassPunch * 0.65f).toDouble() else 0.0
        val exciterAmount = if (settings.dspEnabled) settings.clarityExciter.toDouble() else 0.0
        val width = if (!settings.dspEnabled) 1.0 else if (settings.monoSafeMode) 0.0 else settings.stereoWidth.toDouble()
        val bypassAll = !settings.dspEnabled

        // Echo delay in samples (clamped to buffer size)
        val echoDelaySamples = ((settings.echoTimeMs / 1000.0) * sr).toInt().coerceIn(64, echoMaxSamples - 2)
        val echoMix = if (bypassAll) 0.0 else settings.echoMix.toDouble()
        val echoFeedback = settings.echoFeedback.toDouble().coerceIn(0.0, 0.78)
        val reverbMix = if (bypassAll) 0.0 else settings.reverbMix.toDouble()
        val flangerMix = if (bypassAll) 0.0 else settings.flangerMix.toDouble()
        val filterActive = !bypassAll && abs(settings.colorFilter) > 0.03f
        val flangerLfoStep = 2.0 * PI * 0.35 / sr

        // True-peak safe ceiling at -0.35 dBFS so aux cables/DACs into PA mixers stay crystal clean
        val ceiling = 0.9605

        for (frame in 0 until frameCount) {
            val rawL: Double
            val rawR: Double
            if (currentEncoding == C.ENCODING_PCM_FLOAT) {
                rawL = inputBuffer.float.toDouble()
                rawR = if (currentChannelCount >= 2) inputBuffer.float.toDouble() else rawL
                for (ch in 2 until currentChannelCount) inputBuffer.float
            } else {
                rawL = inputBuffer.short / 32768.0
                rawR = if (currentChannelCount >= 2) inputBuffer.short / 32768.0 else rawL
                for (ch in 2 until currentChannelCount) inputBuffer.short
            }

            smoothedPreampLinear = gainSmooth * smoothedPreampLinear + (1.0 - gainSmooth) * targetPreamp
            smoothedTalkoverGain = gainSmooth * smoothedTalkoverGain + (1.0 - gainSmooth) * targetTalkover
            smoothedHeadroomScale = gainSmooth * smoothedHeadroomScale + (1.0 - gainSmooth) * busHeadroomScale.toDouble()
            smoothedSplitMasterGain = gainSmooth * smoothedSplitMasterGain + (1.0 - gainSmooth) * splitMasterGain.toDouble()
            smoothedSplitCueGain = gainSmooth * smoothedSplitCueGain + (1.0 - gainSmooth) * splitCueGain.toDouble()

            var l: Double
            var r: Double
            if (bypassAll) {
                l = rawL
                r = rawR
            } else {
                processStereoSampleInternal(
                    inL = rawL,
                    inR = rawR,
                    settings = settings,
                    preampLinear = smoothedPreampLinear,
                    talkoverGain = smoothedTalkoverGain,
                    subSynthAmount = subSynthAmount,
                    multibandAmount = multibandAmount,
                    exciterAmount = exciterAmount,
                    width = width,
                    filterActive = filterActive,
                    echoMix = echoMix,
                    echoDelaySamples = echoDelaySamples,
                    echoFeedback = echoFeedback,
                    reverbMix = reverbMix,
                    flangerMix = flangerMix,
                    flangerLfoStep = flangerLfoStep,
                    lowAttack = lowAttack,
                    lowRelease = lowRelease,
                    midAttack = midAttack,
                    midRelease = midRelease,
                    highAttack = highAttack,
                    highRelease = highRelease,
                    limiterActive = limiterActive,
                    ceiling = ceiling,
                    limAttack = limAttack,
                    limRelease = limRelease,
                    outPair = stereoWork
                )
                l = stereoWork[0]
                r = stereoWork[1]
            }

            val limGrDb = if (limiterEnvelope < 0.999) 20.0 * log10(max(limiterEnvelope, 0.05)) else 0.0
            if (limGrDb < maxLimGrDb) maxLimGrDb = limGrDb
            if (lastLowGrDb < maxLowGrDb) maxLowGrDb = lastLowGrDb
            if (lastMidGrDb < maxMidGrDb) maxMidGrDb = lastMidGrDb
            if (lastHighGrDb < maxHighGrDb) maxHighGrDb = lastHighGrDb

            val mono = 0.5 * (l + r)
            val subOut = subEnergyFilter.process(mono)
            blockSubSq += subOut * subOut
            for (b in 0 until PRO_SPECTRUM_BAND_COUNT) {
                val bp = abs(meterBands[b].process(mono))
                val prev = meterBandEnvelopes[b]
                meterBandEnvelopes[b] = if (bp > prev) {
                    prev * 0.58f + bp.toFloat() * 0.42f
                } else {
                    prev * 0.99945f + bp.toFloat() * 0.00055f
                }
            }

            if (splitCueActive) {
                val mono = 0.5 * (l + r)
                l = mono * smoothedSplitMasterGain
                r = mono * smoothedSplitCueGain
            } else {
                l *= smoothedHeadroomScale
                r *= smoothedHeadroomScale
            }

            val absL = abs(l)
            val absR = abs(r)
            if (absL > blockPeakL) blockPeakL = absL
            if (absR > blockPeakR) blockPeakR = absR
            blockSqL += l * l
            blockSqR += r * r

            val finalL = l.coerceIn(-1.0, 1.0)
            val finalR = r.coerceIn(-1.0, 1.0)

            if (currentEncoding == C.ENCODING_PCM_FLOAT) {
                outBuffer.putFloat(finalL.toFloat())
                if (currentChannelCount >= 2) outBuffer.putFloat(finalR.toFloat())
                for (ch in 2 until currentChannelCount) outBuffer.putFloat(0f)
            } else {
                outBuffer.putShort((finalL * 32767.0).toInt().coerceIn(-32768, 32767).toShort())
                if (currentChannelCount >= 2) {
                    outBuffer.putShort((finalR * 32767.0).toInt().coerceIn(-32768, 32767).toShort())
                }
                for (ch in 2 until currentChannelCount) outBuffer.putShort(0)
            }
        }

        inputBuffer.order(inOrder)
        outBuffer.flip()

        val invN = 1.0 / frameCount
        val rmsL = sqrt(blockSqL * invN)
        val rmsR = sqrt(blockSqR * invN)
        val subRms = sqrt(blockSubSq * invN)

        smoothedPeakL = max(blockPeakL, smoothedPeakL * 0.86)
        smoothedPeakR = max(blockPeakR, smoothedPeakR * 0.86)
        smoothedRmsL = rmsL * 0.45 + smoothedRmsL * 0.55
        smoothedRmsR = rmsR * 0.45 + smoothedRmsR * 0.55
        smoothedSubEnergy = (subRms * 3.8).coerceIn(0.0, 1.0) * 0.55 + smoothedSubEnergy * 0.45
        smoothedLimiterGrDb = if (maxLimGrDb < smoothedLimiterGrDb) maxLimGrDb else smoothedLimiterGrDb * 0.82
        smoothedLowGrDb = if (maxLowGrDb < smoothedLowGrDb) maxLowGrDb else smoothedLowGrDb * 0.82
        smoothedMidGrDb = if (maxMidGrDb < smoothedMidGrDb) maxMidGrDb else smoothedMidGrDb * 0.82
        smoothedHighGrDb = if (maxHighGrDb < smoothedHighGrDb) maxHighGrDb else smoothedHighGrDb * 0.82

        samplesSinceTelemetryPublish += frameCount
        val publishInterval = (currentSampleRate / 30).coerceAtLeast(512)
        if (samplesSinceTelemetryPublish >= publishInterval) {
            samplesSinceTelemetryPublish = 0
            val copyBands = FloatArray(PRO_SPECTRUM_BAND_COUNT) { idx ->
                val raw = meterBandEnvelopes[idx] * 3.6f
                (ln(1f + raw * 6.0f) / ln(7.0f)).coerceIn(0.02f, 1.0f)
            }
            activeTelemetry = AudioTelemetrySnapshot(
                bandLevels = copyBands,
                peakLeftDb = linearToDb(smoothedPeakL),
                peakRightDb = linearToDb(smoothedPeakR),
                rmsLeftDb = linearToDb(smoothedRmsL),
                rmsRightDb = linearToDb(smoothedRmsR),
                subBassEnergy = smoothedSubEnergy.toFloat().coerceIn(0f, 1f),
                limiterGainReductionDb = smoothedLimiterGrDb.toFloat().coerceIn(-18f, 0f),
                lowBandGrDb = smoothedLowGrDb.toFloat().coerceIn(-18f, 0f),
                midBandGrDb = smoothedMidGrDb.toFloat().coerceIn(-18f, 0f),
                highBandGrDb = smoothedHighGrDb.toFloat().coerceIn(-18f, 0f),
                isSignalActive = smoothedPeakL > 0.002 || smoothedPeakR > 0.002,
                sampleRateHz = currentSampleRate
            )
        }
    }

    private var lastLowGrDb = 0.0
    private var lastMidGrDb = 0.0
    private var lastHighGrDb = 0.0

    /**
     * Direct stereo frame processor exposed for acoustic unit tests verifying sub-harmonic bass
     * synthesis, 3-band multiband vocal preservation, resonant LPF/HPF filter sweeps, ping-pong
     * beat echo repeats, club hall reverb tails, and anti-clip limiting.
     */
    internal fun processStereoFrameForTests(
        inL: Double,
        inR: Double,
        sampleRateHz: Int = 48_000,
        settings: ProAudioDspSettings = targetSettings
    ): Pair<Double, Double> {
        targetSettings = settings.normalized()
        currentSampleRate = sampleRateHz.coerceAtLeast(8_000)
        reconfigureFiltersIfNeeded(force = false)
        if (!targetSettings.dspEnabled) return inL to inR
        val sr = currentSampleRate.toDouble()
        val out = DoubleArray(2)
        processStereoSampleInternal(
            inL = inL,
            inR = inR,
            settings = targetSettings,
            preampLinear = dbToLinear(targetSettings.preampDb.toDouble()),
            talkoverGain = if (targetSettings.talkoverDucking) dbToLinear(-12.0) else 1.0,
            subSynthAmount = targetSettings.subHarmonicSynth.toDouble(),
            multibandAmount = max(targetSettings.multibandAmount, targetSettings.bassPunch * 0.65f).toDouble(),
            exciterAmount = targetSettings.clarityExciter.toDouble(),
            width = if (targetSettings.monoSafeMode) 0.0 else targetSettings.stereoWidth.toDouble(),
            filterActive = abs(targetSettings.colorFilter) > 0.03f,
            echoMix = targetSettings.echoMix.toDouble(),
            echoDelaySamples = ((targetSettings.echoTimeMs / 1000.0) * sr).toInt().coerceIn(64, echoMaxSamples - 2),
            echoFeedback = targetSettings.echoFeedback.toDouble().coerceIn(0.0, 0.78),
            reverbMix = targetSettings.reverbMix.toDouble(),
            flangerMix = targetSettings.flangerMix.toDouble(),
            flangerLfoStep = 2.0 * PI * 0.35 / sr,
            lowAttack = exp(-1.0 / (sr * 0.014)),
            lowRelease = exp(-1.0 / (sr * 0.130)),
            midAttack = exp(-1.0 / (sr * 0.008)),
            midRelease = exp(-1.0 / (sr * 0.085)),
            highAttack = exp(-1.0 / (sr * 0.003)),
            highRelease = exp(-1.0 / (sr * 0.060)),
            limiterActive = targetSettings.limiterEnabled,
            ceiling = 0.9605,
            limAttack = exp(-1.0 / (sr * 0.00035)),
            limRelease = exp(-1.0 / (sr * 0.095)),
            outPair = out
        )
        return if (splitCueActive) {
            val mono = 0.5 * (out[0] + out[1])
            (mono * splitMasterGain.toDouble()).coerceIn(-1.0, 1.0) to
                (mono * splitCueGain.toDouble()).coerceIn(-1.0, 1.0)
        } else {
            (out[0] * busHeadroomScale.toDouble()).coerceIn(-1.0, 1.0) to
                (out[1] * busHeadroomScale.toDouble()).coerceIn(-1.0, 1.0)
        }
    }

    private fun processStereoSampleInternal(
        inL: Double,
        inR: Double,
        settings: ProAudioDspSettings,
        preampLinear: Double,
        talkoverGain: Double,
        subSynthAmount: Double,
        multibandAmount: Double,
        exciterAmount: Double,
        width: Double,
        filterActive: Boolean,
        echoMix: Double,
        echoDelaySamples: Int,
        echoFeedback: Double,
        reverbMix: Double,
        flangerMix: Double,
        flangerLfoStep: Double,
        lowAttack: Double,
        lowRelease: Double,
        midAttack: Double,
        midRelease: Double,
        highAttack: Double,
        highRelease: Double,
        limiterActive: Boolean,
        ceiling: Double,
        limAttack: Double,
        limRelease: Double,
        outPair: DoubleArray
    ) {
        var l = inL * preampLinear
        var r = inR * preampLinear

        // 1. Subsonic high-pass protection (removes speaker-flapping sub-28Hz rumble)
        if (settings.subsonicFilterEnabled) {
            l = subsonicHpfL.process(l)
            r = subsonicHpfR.process(r)
        }

        // 2. Sub-Harmonic Bass Synthesizer (MaxxBass / DBX 120A style)
        // Generates phase-tight 2nd/3rd harmonics from 45–115Hz so ANY speaker feels massive bass
        if (subSynthAmount > 0.01) {
            val fundL = subSynthExtractL.process(l)
            val fundR = subSynthExtractR.process(r)
            val rectL = abs(fundL) * 2.4 - fundL * 0.12
            val rectR = abs(fundR) * 2.4 - fundR * 0.12
            val harmL = tanh(subSynthShapeL.process(rectL) * 3.0)
            val harmR = tanh(subSynthShapeR.process(rectR) * 3.0)
            val blend = subSynthAmount * 0.62
            l += harmL * blend
            r += harmR * blend
        }

        // 3. Tight club sub-bass shelf (48Hz), kick punch (85Hz), mud killer (280Hz)
        l = subBassShelfL.process(l)
        r = subBassShelfR.process(r)
        l = kickPunchL.process(l)
        r = kickPunchR.process(r)
        l = mudCutL.process(l)
        r = mudCutR.process(r)

        // 4. 10-Band ISO Graphic EQ
        for (i in 0 until 10) {
            l = eqBandsL[i].process(l)
            r = eqBandsR[i].process(r)
        }

        // 5. DJ 3-Band Isolator (trim + smooth -48dB kills)
        l = djLowL.process(l)
        r = djLowR.process(r)
        l = djMidL.process(l)
        r = djMidR.process(r)
        l = djHighL.process(l)
        r = djHighR.process(r)

        // 6. Live DJ Bipolar Resonant Color Filter (24dB/oct LPF <-> Flat <-> HPF)
        if (filterActive) {
            l = colorFilterL2.process(colorFilterL1.process(l))
            r = colorFilterR2.process(colorFilterR1.process(r))
        }

        // 7. Live Stereo Jet Flanger (modulated fractional delay line)
        if (flangerMix > 0.01) {
            flangerBufL[flangerWriteIdx] = l.toFloat()
            flangerBufR[flangerWriteIdx] = r.toFloat()
            val mod = 0.5 * (1.0 + sin(flangerLfoPhase))
            flangerLfoPhase += flangerLfoStep
            if (flangerLfoPhase > 2.0 * PI) flangerLfoPhase -= 2.0 * PI
            val delaySampL = 18.0 + mod * 165.0
            val delaySampR = 18.0 + (1.0 - mod) * 165.0
            val readL = readCircularInterpolated(flangerBufL, flangerWriteIdx, delaySampL, flangerBufSize)
            val readR = readCircularInterpolated(flangerBufR, flangerWriteIdx, delaySampR, flangerBufSize)
            flangerWriteIdx = (flangerWriteIdx + 1) % flangerBufSize
            l = l * (1.0 - flangerMix * 0.45) + readL * (flangerMix * 0.65)
            r = r * (1.0 - flangerMix * 0.45) + readR * (flangerMix * 0.65)
        }

        // 8. Live Stereo Ping-Pong Beat Echo / Delay
        if (echoMix > 0.01) {
            val readIdx = (echoWriteIdx - echoDelaySamples + echoMaxSamples) % echoMaxSamples
            val dL = echoBufL[readIdx].toDouble()
            val dR = echoBufR[readIdx].toDouble()
            // Cross-feed L <-> R for spacious ping-pong club echo
            echoBufL[echoWriteIdx] = tanh(l + dR * echoFeedback).toFloat()
            echoBufR[echoWriteIdx] = tanh(r + dL * echoFeedback).toFloat()
            echoWriteIdx = (echoWriteIdx + 1) % echoMaxSamples
            l += dL * echoMix * 0.72
            r += dR * echoMix * 0.72
        } else {
            // Drain delay tail cleanly so disabling echo never leaves stale artifacts
            val prevIdx = echoWriteIdx
            echoBufL[prevIdx] *= 0.85f
            echoBufR[prevIdx] *= 0.85f
            echoWriteIdx = (echoWriteIdx + 1) % echoMaxSamples
        }

        // 9. Live Stereo Club Hall Reverb (Schroeder 4-comb + 2 all-pass diffuser)
        if (reverbMix > 0.01) {
            val monoIn = (l + r) * 0.018
            var outRevL = 0.0
            var outRevR = 0.0
            for (c in 0 until 4) {
                val iL = combIdxL[c]
                val bufL = combBufsL[c]
                val yL = bufL[iL].toDouble()
                combStoreL[c] = (yL * 0.78 + combStoreL[c] * 0.22).toFloat()
                bufL[iL] = (monoIn + combStoreL[c] * 0.84).toFloat()
                combIdxL[c] = (iL + 1) % bufL.size
                outRevL += yL

                val iR = combIdxR[c]
                val bufR = combBufsR[c]
                val yR = bufR[iR].toDouble()
                combStoreR[c] = (yR * 0.78 + combStoreR[c] * 0.22).toFloat()
                bufR[iR] = (monoIn + combStoreR[c] * 0.84).toFloat()
                combIdxR[c] = (iR + 1) % bufR.size
                outRevR += yR
            }
            for (a in 0 until 2) {
                val aL = allPassIdxL[a]
                val abL = allPassBufsL[a]
                val boL = abL[aL].toDouble()
                abL[aL] = (outRevL + boL * 0.5).toFloat()
                outRevL = boL - outRevL
                allPassIdxL[a] = (aL + 1) % abL.size

                val aR = allPassIdxR[a]
                val abR = allPassBufsR[a]
                val boR = abR[aR].toDouble()
                abR[aR] = (outRevR + boR * 0.5).toFloat()
                outRevR = boR - outRevR
                allPassIdxR[a] = (aR + 1) % abR.size
            }
            l += outRevL * reverbMix * 1.15
            r += outRevR * reverbMix * 1.15
        }

        // 10. Harmonic Presence & Air Exciter
        if (exciterAmount > 0.01) {
            val highL = exciterHpfL.process(l)
            val highR = exciterHpfR.process(r)
            val harmL = tanh(highL * 1.8) - highL * 0.42
            val harmR = tanh(highR * 1.8) - highR * 0.42
            val blend = exciterAmount * 0.22
            l += harmL * blend
            r += harmR * blend
        }

        // 11. Phase-coherent Mid/Side stereo widener (0.0 = Mono PA safe)
        if (abs(width - 1.0) > 0.01) {
            val mid = 0.5 * (l + r)
            val side = 0.5 * (l - r) * width
            l = mid + side
            r = mid - side
        }

        // 12. Real 3-Band Multiband Compressor (bass hits NEVER squash vocals!)
        lastLowGrDb = 0.0
        lastMidGrDb = 0.0
        lastHighGrDb = 0.0
        if (multibandAmount > 0.01) {
            val lowL = xoverLowL.process(l)
            val lowR = xoverLowR.process(r)
            val highL = xoverHighL.process(l)
            val highR = xoverHighR.process(r)
            val midL = l - lowL - highL
            val midR = r - lowR - highR

            val lowGain = computeBandGain(
                det = max(abs(lowL), abs(lowR)),
                prevEnv = mbLowEnv,
                attack = lowAttack,
                release = lowRelease,
                threshold = 0.34,
                ratio = 1.0 + multibandAmount * 2.8,
                makeup = 1.0 + multibandAmount * 0.16,
                setEnv = { mbLowEnv = it },
                setGrDb = { lastLowGrDb = it }
            )
            val midGain = computeBandGain(
                det = max(abs(midL), abs(midR)),
                prevEnv = mbMidEnv,
                attack = midAttack,
                release = midRelease,
                threshold = 0.46,
                ratio = 1.0 + multibandAmount * 1.8,
                makeup = 1.0 + multibandAmount * 0.08,
                setEnv = { mbMidEnv = it },
                setGrDb = { lastMidGrDb = it }
            )
            val highGain = computeBandGain(
                det = max(abs(highL), abs(highR)),
                prevEnv = mbHighEnv,
                attack = highAttack,
                release = highRelease,
                threshold = 0.42,
                ratio = 1.0 + multibandAmount * 2.2,
                makeup = 1.0 + multibandAmount * 0.10,
                setEnv = { mbHighEnv = it },
                setGrDb = { lastHighGrDb = it }
            )

            l = lowL * lowGain + midL * midGain + highL * highGain
            r = lowR * lowGain + midR * midGain + highR * highGain
        } else {
            mbLowEnv = 0.0; mbMidEnv = 0.0; mbHighEnv = 0.0
        }

        // 13. Smooth MC Talkover Ducking (-12 dB)
        l *= talkoverGain
        r *= talkoverGain

        // 14. True-Peak Ceremony PA Anti-Clip Limiter
        if (limiterActive) {
            val peak = max(abs(l), abs(r))
            val targetGain = if (peak > ceiling && peak > 1e-6) ceiling / peak else 1.0
            limiterEnvelope = if (targetGain < limiterEnvelope) {
                limAttack * limiterEnvelope + (1.0 - limAttack) * targetGain
            } else {
                limRelease * limiterEnvelope + (1.0 - limRelease) * targetGain
            }
            l *= limiterEnvelope
            r *= limiterEnvelope
            if (abs(l) > ceiling * 0.94) l = ceiling * tanh(l / ceiling)
            if (abs(r) > ceiling * 0.94) r = ceiling * tanh(r / ceiling)
        } else {
            limiterEnvelope = 1.0
        }

        outPair[0] = l
        outPair[1] = r
    }

    private inline fun computeBandGain(
        det: Double,
        prevEnv: Double,
        attack: Double,
        release: Double,
        threshold: Double,
        ratio: Double,
        makeup: Double,
        setEnv: (Double) -> Unit,
        setGrDb: (Double) -> Unit
    ): Double {
        val env = if (det > prevEnv) attack * prevEnv + (1.0 - attack) * det else release * prevEnv + (1.0 - release) * det
        setEnv(env)
        if (env > threshold) {
            val overDb = 20.0 * log10(env / threshold)
            val reductionDb = overDb * (1.0 - 1.0 / ratio)
            setGrDb(-reductionDb)
            return dbToLinear(-reductionDb) * makeup
        }
        setGrDb(0.0)
        return makeup
    }

    private fun readCircularInterpolated(buf: FloatArray, writeIdx: Int, delaySamples: Double, size: Int): Double {
        val rPos = writeIdx - delaySamples
        val idx0 = (((rPos.toInt()) % size) + size) % size
        val idx1 = (idx0 + 1) % size
        val frac = rPos - kotlin.math.floor(rPos)
        return buf[idx0] * (1.0 - frac) + buf[idx1] * frac
    }

    override fun onFlush() {
        resetFilterStates()
        activeTelemetry = AudioTelemetrySnapshot.SILENT
    }

    override fun onReset() {
        resetFilterStates()
        appliedSettings = null
        appliedSampleRate = -1
        activeTelemetry = AudioTelemetrySnapshot.SILENT
    }

    private fun resetFilterStates() {
        subsonicHpfL.reset(); subsonicHpfR.reset()
        subBassShelfL.reset(); subBassShelfR.reset()
        kickPunchL.reset(); kickPunchR.reset()
        mudCutL.reset(); mudCutR.reset()
        subSynthExtractL.reset(); subSynthExtractR.reset()
        subSynthShapeL.reset(); subSynthShapeR.reset()
        for (i in 0 until 10) {
            eqBandsL[i].reset()
            eqBandsR[i].reset()
        }
        djLowL.reset(); djLowR.reset()
        djMidL.reset(); djMidR.reset()
        djHighL.reset(); djHighR.reset()
        colorFilterL1.reset(); colorFilterL2.reset()
        colorFilterR1.reset(); colorFilterR2.reset()
        exciterHpfL.reset(); exciterHpfR.reset()
        xoverLowL.reset(); xoverLowR.reset()
        xoverHighL.reset(); xoverHighR.reset()
        echoBufL.fill(0f); echoBufR.fill(0f); echoWriteIdx = 0
        combBufsL.forEach { it.fill(0f) }; combBufsR.forEach { it.fill(0f) }
        combStoreL.fill(0f); combStoreR.fill(0f)
        combIdxL.fill(0); combIdxR.fill(0)
        allPassBufsL.forEach { it.fill(0f) }; allPassBufsR.forEach { it.fill(0f) }
        allPassIdxL.fill(0); allPassIdxR.fill(0)
        flangerBufL.fill(0f); flangerBufR.fill(0f); flangerWriteIdx = 0
        subEnergyFilter.reset()
        meterBands.forEach { it.reset() }
        meterBandEnvelopes.fill(0f)
        limiterEnvelope = 1.0
        mbLowEnv = 0.0; mbMidEnv = 0.0; mbHighEnv = 0.0
        smoothedLimiterGrDb = 0.0
        smoothedLowGrDb = 0.0; smoothedMidGrDb = 0.0; smoothedHighGrDb = 0.0
        smoothedPeakL = 0.0; smoothedPeakR = 0.0
        smoothedRmsL = 0.0; smoothedRmsR = 0.0
        smoothedSubEnergy = 0.0
        smoothedHeadroomScale = busHeadroomScale.toDouble()
        smoothedSplitMasterGain = splitMasterGain.toDouble()
        smoothedSplitCueGain = splitCueGain.toDouble()
    }

    private fun reconfigureFiltersIfNeeded(force: Boolean) {
        val next = targetSettings
        val sr = currentSampleRate
        if (!force && appliedSampleRate == sr && appliedSettings == next) return
        appliedSettings = next
        appliedSampleRate = sr

        val srD = sr.toDouble()
        subsonicHpfL.setHighPass(28.0, 0.707, srD)
        subsonicHpfR.setHighPass(28.0, 0.707, srD)

        // Sub-Harmonic synthesizer filters (extract 45–115Hz fundamental, focus 2nd harmonic 85–190Hz)
        subSynthExtractL.setBandPass(65.0, 0.72, srD)
        subSynthExtractR.setBandPass(65.0, 0.72, srD)
        subSynthShapeL.setBandPass(118.0, 0.85, srD)
        subSynthShapeR.setBandPass(118.0, 0.85, srD)

        subBassShelfL.setLowShelf(48.0, next.subBassDb.toDouble(), 0.85, srD)
        subBassShelfR.setLowShelf(48.0, next.subBassDb.toDouble(), 0.85, srD)

        val kickGainDb = (next.bassPunch * 3.8).toDouble()
        kickPunchL.setPeakingEq(85.0, kickGainDb, 1.35, srD)
        kickPunchR.setPeakingEq(85.0, kickGainDb, 1.35, srD)

        val autoMudCut = if (next.bassPunch > 0.1f && next.mudCutDb > -0.5f) -next.bassPunch * 1.4f else 0f
        val mudGainDb = (next.mudCutDb + autoMudCut).coerceIn(-7.0f, 0f).toDouble()
        mudCutL.setPeakingEq(280.0, mudGainDb, 1.45, srD)
        mudCutR.setPeakingEq(280.0, mudGainDb, 1.45, srD)

        for (i in 0 until 10) {
            val freq = PRO_EQ_BAND_FREQUENCIES_HZ[i].toDouble().coerceAtMost(srD * 0.45)
            val gainDb = next.bandGainsDb.getOrElse(i) { 0f }.toDouble()
            eqBandsL[i].setPeakingEq(freq, gainDb, 1.41, srD)
            eqBandsR[i].setPeakingEq(freq, gainDb, 1.41, srD)
        }

        val lowIsoDb = if (next.djLowKill) -48.0 else next.djLowTrimDb.toDouble()
        val midIsoDb = if (next.djMidKill) -48.0 else next.djMidTrimDb.toDouble()
        val highIsoDb = if (next.djHighKill) -48.0 else next.djHighTrimDb.toDouble()
        djLowL.setLowShelf(220.0, lowIsoDb, 0.72, srD)
        djLowR.setLowShelf(220.0, lowIsoDb, 0.72, srD)
        djMidL.setPeakingEq(1100.0, midIsoDb, 0.78, srD)
        djMidR.setPeakingEq(1100.0, midIsoDb, 0.78, srD)
        djHighL.setHighShelf(3200.0, highIsoDb, 0.72, srD)
        djHighR.setHighShelf(3200.0, highIsoDb, 0.72, srD)

        // Bipolar DJ Color Filter (LPF sweep 18kHz -> 210Hz, HPF sweep 40Hz -> 5.8kHz)
        val cf = next.colorFilter
        when {
            cf < -0.03f -> {
                val t = (-cf).coerceIn(0f, 1f).toDouble()
                val cutoff = 18_000.0 * (210.0 / 18_000.0).pow(t)
                val q = 0.78 + t * 1.15
                colorFilterL1.setLowPass(cutoff, q, srD)
                colorFilterL2.setLowPass(cutoff, 0.707, srD)
                colorFilterR1.setLowPass(cutoff, q, srD)
                colorFilterR2.setLowPass(cutoff, 0.707, srD)
            }
            cf > 0.03f -> {
                val t = cf.coerceIn(0f, 1f).toDouble()
                val cutoff = 45.0 * (5_800.0 / 45.0).pow(t)
                val q = 0.78 + t * 1.15
                colorFilterL1.setHighPass(cutoff, q, srD)
                colorFilterL2.setHighPass(cutoff, 0.707, srD)
                colorFilterR1.setHighPass(cutoff, q, srD)
                colorFilterR2.setHighPass(cutoff, 0.707, srD)
            }
            else -> {
                colorFilterL1.setIdentity(); colorFilterL2.setIdentity()
                colorFilterR1.setIdentity(); colorFilterR2.setIdentity()
            }
        }

        exciterHpfL.setHighPass(2500.0, 0.707, srD)
        exciterHpfR.setHighPass(2500.0, 0.707, srD)

        xoverLowL.setLowPass(160.0, 0.707, srD)
        xoverLowR.setLowPass(160.0, 0.707, srD)
        xoverHighL.setHighPass(3200.0, 0.707, srD)
        xoverHighR.setHighPass(3200.0, 0.707, srD)

        subEnergyFilter.setBandPass(56.0, 1.4, srD)
        for (i in 0 until PRO_SPECTRUM_BAND_COUNT) {
            val freq = ANALYZER_FREQS_HZ[i].coerceAtMost(srD * 0.44)
            meterBands[i].setBandPass(freq, 3.2, srD)
        }
    }

    private class BiquadFilter {
        private var b0 = 1.0
        private var b1 = 0.0
        private var b2 = 0.0
        private var a1 = 0.0
        private var a2 = 0.0
        private var z1 = 0.0
        private var z2 = 0.0

        fun reset() { z1 = 0.0; z2 = 0.0 }

        fun process(x: Double): Double {
            val y = b0 * x + z1
            z1 = b1 * x - a1 * y + z2
            z2 = b2 * x - a2 * y
            return y
        }

        fun setIdentity() { b0 = 1.0; b1 = 0.0; b2 = 0.0; a1 = 0.0; a2 = 0.0 }

        fun setPeakingEq(freqHz: Double, gainDb: Double, q: Double, sampleRate: Double) {
            if (abs(gainDb) < 0.04) { setIdentity(); return }
            val safeFreq = freqHz.coerceIn(10.0, sampleRate * 0.46)
            val a = 10.0.pow(gainDb / 40.0)
            val omega = 2.0 * PI * safeFreq / sampleRate
            val sinW = sin(omega); val cosW = cos(omega)
            val alpha = sinW / (2.0 * q.coerceAtLeast(0.1))
            val rawB0 = 1.0 + alpha * a
            val rawB1 = -2.0 * cosW
            val rawB2 = 1.0 - alpha * a
            val rawA0 = 1.0 + alpha / a
            b0 = rawB0 / rawA0; b1 = rawB1 / rawA0; b2 = rawB2 / rawA0
            a1 = rawB1 / rawA0; a2 = (1.0 - alpha / a) / rawA0
        }

        fun setLowShelf(freqHz: Double, gainDb: Double, slopeQ: Double, sampleRate: Double) {
            if (abs(gainDb) < 0.04) { setIdentity(); return }
            val safeFreq = freqHz.coerceIn(10.0, sampleRate * 0.46)
            val a = 10.0.pow(gainDb / 40.0)
            val omega = 2.0 * PI * safeFreq / sampleRate
            val sinW = sin(omega); val cosW = cos(omega)
            val alpha = sinW / (2.0 * slopeQ.coerceAtLeast(0.1))
            val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha
            val rawB0 = a * ((a + 1.0) - (a - 1.0) * cosW + twoSqrtAAlpha)
            val rawB1 = 2.0 * a * ((a - 1.0) - (a + 1.0) * cosW)
            val rawB2 = a * ((a + 1.0) - (a - 1.0) * cosW - twoSqrtAAlpha)
            val rawA0 = (a + 1.0) + (a - 1.0) * cosW + twoSqrtAAlpha
            b0 = rawB0 / rawA0; b1 = rawB1 / rawA0; b2 = rawB2 / rawA0
            a1 = (-2.0 * ((a - 1.0) + (a + 1.0) * cosW)) / rawA0
            a2 = ((a + 1.0) + (a - 1.0) * cosW - twoSqrtAAlpha) / rawA0
        }

        fun setHighShelf(freqHz: Double, gainDb: Double, slopeQ: Double, sampleRate: Double) {
            if (abs(gainDb) < 0.04) { setIdentity(); return }
            val safeFreq = freqHz.coerceIn(10.0, sampleRate * 0.46)
            val a = 10.0.pow(gainDb / 40.0)
            val omega = 2.0 * PI * safeFreq / sampleRate
            val sinW = sin(omega); val cosW = cos(omega)
            val alpha = sinW / (2.0 * slopeQ.coerceAtLeast(0.1))
            val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha
            val rawB0 = a * ((a + 1.0) + (a - 1.0) * cosW + twoSqrtAAlpha)
            val rawB1 = -2.0 * a * ((a - 1.0) + (a + 1.0) * cosW)
            val rawB2 = a * ((a + 1.0) + (a - 1.0) * cosW - twoSqrtAAlpha)
            val rawA0 = (a + 1.0) - (a - 1.0) * cosW + twoSqrtAAlpha
            b0 = rawB0 / rawA0; b1 = rawB1 / rawA0; b2 = rawB2 / rawA0
            a1 = (2.0 * ((a - 1.0) - (a + 1.0) * cosW)) / rawA0
            a2 = ((a + 1.0) - (a - 1.0) * cosW - twoSqrtAAlpha) / rawA0
        }

        fun setLowPass(freqHz: Double, q: Double, sampleRate: Double) {
            val safeFreq = freqHz.coerceIn(20.0, sampleRate * 0.46)
            val omega = 2.0 * PI * safeFreq / sampleRate
            val sinW = sin(omega); val cosW = cos(omega)
            val alpha = sinW / (2.0 * q.coerceAtLeast(0.1))
            val rawB0 = (1.0 - cosW) * 0.5
            val rawB1 = 1.0 - cosW
            val rawB2 = (1.0 - cosW) * 0.5
            val rawA0 = 1.0 + alpha
            b0 = rawB0 / rawA0; b1 = rawB1 / rawA0; b2 = rawB2 / rawA0
            a1 = (-2.0 * cosW) / rawA0; a2 = (1.0 - alpha) / rawA0
        }

        fun setHighPass(freqHz: Double, q: Double, sampleRate: Double) {
            val safeFreq = freqHz.coerceIn(8.0, sampleRate * 0.46)
            val omega = 2.0 * PI * safeFreq / sampleRate
            val sinW = sin(omega); val cosW = cos(omega)
            val alpha = sinW / (2.0 * q.coerceAtLeast(0.1))
            val rawB0 = (1.0 + cosW) * 0.5
            val rawB1 = -(1.0 + cosW)
            val rawB2 = (1.0 + cosW) * 0.5
            val rawA0 = 1.0 + alpha
            b0 = rawB0 / rawA0; b1 = rawB1 / rawA0; b2 = rawB2 / rawA0
            a1 = (-2.0 * cosW) / rawA0; a2 = (1.0 - alpha) / rawA0
        }

        fun setBandPass(freqHz: Double, q: Double, sampleRate: Double) {
            val safeFreq = freqHz.coerceIn(15.0, sampleRate * 0.45)
            val omega = 2.0 * PI * safeFreq / sampleRate
            val sinW = sin(omega); val cosW = cos(omega)
            val alpha = sinW / (2.0 * q.coerceAtLeast(0.2))
            val rawA0 = 1.0 + alpha
            b0 = alpha / rawA0; b1 = 0.0; b2 = -alpha / rawA0
            a1 = (-2.0 * cosW) / rawA0; a2 = (1.0 - alpha) / rawA0
        }
    }

    companion object {
        private val ANALYZER_FREQS_HZ = doubleArrayOf(
            36.0, 52.0, 75.0, 108.0, 155.0, 225.0, 325.0, 470.0,
            680.0, 980.0, 1420.0, 2050.0, 3000.0, 4400.0, 6800.0, 11800.0
        )

        fun dbToLinear(db: Double): Double = 10.0.pow(db / 20.0)

        fun linearToDb(linear: Double): Float {
            if (linear <= 1e-6) return -60f
            return (20.0 * log10(linear)).toFloat().coerceIn(-60f, 0f)
        }

        fun estimateResponseCurveDb(freqHz: Float, settings: ProAudioDspSettings): Float {
            if (!settings.dspEnabled) return 0f
            val logF = ln(freqHz.coerceIn(20f, 20_000f).toDouble())
            var db = settings.preampDb

            if (settings.subsonicFilterEnabled && freqHz < 55f) {
                val ratio = (28f / freqHz.coerceAtLeast(10f)).toDouble()
                db -= (10.0 * log10(1.0 + ratio.pow(4.0))).toFloat()
            }

            val subWeight = 1.0 / (1.0 + (freqHz / 58.0).pow(2.4))
            db += (settings.subBassDb * subWeight).toFloat()

            // Visualize harmonic sub-synth reinforcement around 70–160Hz
            val synthDist = (logF - ln(115.0)) / 0.55
            db += (settings.subHarmonicSynth * 3.8 * exp(-synthDist * synthDist)).toFloat()

            val kickDist = (logF - ln(85.0)) / 0.48
            db += (settings.bassPunch * 3.8 * exp(-kickDist * kickDist)).toFloat()

            val autoMud = if (settings.bassPunch > 0.1f && settings.mudCutDb > -0.5f) -settings.bassPunch * 1.4f else 0f
            val mudDist = (logF - ln(280.0)) / 0.42
            db += ((settings.mudCutDb + autoMud) * exp(-mudDist * mudDist)).toFloat()

            for (i in 0 until 10) {
                val fCenter = PRO_EQ_BAND_FREQUENCIES_HZ[i].toDouble()
                val dist = (logF - ln(fCenter)) / 0.52
                db += (settings.bandGainsDb.getOrElse(i) { 0f } * exp(-dist * dist)).toFloat()
            }

            val lowGain = if (settings.djLowKill) -24f else settings.djLowTrimDb
            val midGain = if (settings.djMidKill) -24f else settings.djMidTrimDb
            val highGain = if (settings.djHighKill) -24f else settings.djHighTrimDb
            val lowW = 1.0 / (1.0 + (freqHz / 220.0).pow(2.0))
            val midDist = (logF - ln(1100.0)) / 0.72
            val highW = 1.0 / (1.0 + (3200.0 / freqHz.coerceAtLeast(100f)).pow(2.0))
            db += (lowGain * lowW + midGain * exp(-midDist * midDist) + highGain * highW).toFloat()

            // Show live DJ color filter rolloff
            if (settings.colorFilter < -0.03f) {
                val t = (-settings.colorFilter).coerceIn(0f, 1f).toDouble()
                val cutoff = 18_000.0 * (210.0 / 18_000.0).pow(t)
                if (freqHz > cutoff) db -= (18.0 * log10((freqHz / cutoff).coerceAtLeast(1.0))).toFloat()
            } else if (settings.colorFilter > 0.03f) {
                val t = settings.colorFilter.coerceIn(0f, 1f).toDouble()
                val cutoff = 45.0 * (5_800.0 / 45.0).pow(t)
                if (freqHz < cutoff) db -= (18.0 * log10((cutoff / freqHz.coerceAtLeast(15f)).coerceAtLeast(1.0))).toFloat()
            }

            return db.coerceIn(-20f, 16f)
        }
    }
}
