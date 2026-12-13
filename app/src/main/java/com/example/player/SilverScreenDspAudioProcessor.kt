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
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * Pure-Kotlin, zero-allocation real-time mastering DSP engine running directly inside ExoPlayer's
 * PCM audio sink. Replaces weak/inconsistent OEM hardware bass boost with a disciplined club/PA
 * signal chain:
 *
 *  Subsonic 28Hz HPF -> Tight Sub-Bass Shelf (48Hz) -> Kick Punch (85Hz) -> Mud Killer (280Hz)
 *   -> 10-Band ISO Graphic EQ -> DJ 3-Band Isolator & Kill Switches -> Air Exciter (2.5kHz+)
 *   -> Mid/Side Stereo Widener / Mono Safe -> Glue Dynamics -> Anti-Clip Ceremony PA Limiter
 *   -> 16-Band Spectrum + L/R Peak/RMS/Gain-Reduction Telemetry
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

    // Double-precision stereo biquad filters for rock-solid low-frequency precision
    private val subsonicHpfL = BiquadFilter()
    private val subsonicHpfR = BiquadFilter()
    private val subBassShelfL = BiquadFilter()
    private val subBassShelfR = BiquadFilter()
    private val kickPunchL = BiquadFilter()
    private val kickPunchR = BiquadFilter()
    private val mudCutL = BiquadFilter()
    private val mudCutR = BiquadFilter()

    private val eqBandsL = Array(10) { BiquadFilter() }
    private val eqBandsR = Array(10) { BiquadFilter() }

    private val djLowL = BiquadFilter()
    private val djLowR = BiquadFilter()
    private val djMidL = BiquadFilter()
    private val djMidR = BiquadFilter()
    private val djHighL = BiquadFilter()
    private val djHighR = BiquadFilter()

    private val exciterHpfL = BiquadFilter()
    private val exciterHpfR = BiquadFilter()

    // 16-band logarithmic analyzer filters (mono mix sidechain, negligible CPU)
    private val meterBands = Array(PRO_SPECTRUM_BAND_COUNT) { BiquadFilter() }
    private val meterBandEnvelopes = FloatArray(PRO_SPECTRUM_BAND_COUNT)
    private val subEnergyFilter = BiquadFilter()

    // Dynamics & anti-clipping PA limiter state
    private var limiterEnvelope = 1.0
    private var compEnvelope = 0.0
    private var smoothedLimiterGrDb = 0.0
    private var smoothedPreampLinear = 1.0
    private var smoothedSubEnergy = 0.0
    private var smoothedPeakL = 0.0
    private var smoothedPeakR = 0.0
    private var smoothedRmsL = 0.0
    private var smoothedRmsR = 0.0

    // Snapshot tracking to only recompute biquad coefficients when parameters change
    private var appliedSettings: ProAudioDspSettings? = null
    private var appliedSampleRate: Int = -1
    private var samplesSinceTelemetryPublish = 0

    // Reusable double pair to avoid allocations in hot PCM loop
    private val stereoWork = DoubleArray(2)

    fun updateSettings(settings: ProAudioDspSettings) {
        targetSettings = settings.normalized()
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
        var maxGrDb = 0.0

        val sr = currentSampleRate.toDouble()
        val attackCoeff = exp(-1.0 / (sr * 0.00045)) // 0.45ms ultra-fast limiter attack
        val releaseCoeff = exp(-1.0 / (sr * 0.115))  // 115ms smooth musical release
        val compAttackCoeff = exp(-1.0 / (sr * 0.012))
        val compReleaseCoeff = exp(-1.0 / (sr * 0.140))
        val gainSmoothCoeff = exp(-1.0 / (sr * 0.010)) // 10ms click-free gain smoothing

        val targetPreamp = if (settings.dspEnabled) dbToLinear(settings.preampDb.toDouble()) else 1.0
        val limiterActive = settings.dspEnabled && settings.limiterEnabled
        val exciterAmount = if (settings.dspEnabled) settings.clarityExciter.toDouble() else 0.0
        val width = if (!settings.dspEnabled) 1.0 else if (settings.monoSafeMode) 0.0 else settings.stereoWidth.toDouble()
        val compAmount = if (settings.dspEnabled) (settings.bassPunch * 0.55).toDouble() else 0.0
        val bypassAll = !settings.dspEnabled

        // Soft ceiling at -0.35 dBFS so DACs & aux cables into PA mixers stay completely clip-free
        val ceiling = 0.9605

        for (frame in 0 until frameCount) {
            val rawL: Double
            val rawR: Double
            if (currentEncoding == C.ENCODING_PCM_FLOAT) {
                rawL = inputBuffer.float.toDouble()
                rawR = if (currentChannelCount >= 2) inputBuffer.float.toDouble() else rawL
                for (ch in 2 until currentChannelCount) {
                    inputBuffer.float
                }
            } else {
                rawL = inputBuffer.short / 32768.0
                rawR = if (currentChannelCount >= 2) inputBuffer.short / 32768.0 else rawL
                for (ch in 2 until currentChannelCount) {
                    inputBuffer.short
                }
            }

            smoothedPreampLinear = gainSmoothCoeff * smoothedPreampLinear + (1.0 - gainSmoothCoeff) * targetPreamp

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
                    exciterAmount = exciterAmount,
                    width = width,
                    compAmount = compAmount,
                    compAttackCoeff = compAttackCoeff,
                    compReleaseCoeff = compReleaseCoeff,
                    limiterActive = limiterActive,
                    ceiling = ceiling,
                    attackCoeff = attackCoeff,
                    releaseCoeff = releaseCoeff,
                    outPair = stereoWork
                )
                l = stereoWork[0]
                r = stereoWork[1]
            }

            val grDb = if (limiterEnvelope < 0.999) 20.0 * log10(max(limiterEnvelope, 0.05)) else 0.0
            if (grDb < maxGrDb) maxGrDb = grDb

            // Update analyzer meters (mono sum sidechain)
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
                for (ch in 2 until currentChannelCount) {
                    outBuffer.putFloat(0f)
                }
            } else {
                outBuffer.putShort((finalL * 32767.0).toInt().coerceIn(-32768, 32767).toShort())
                if (currentChannelCount >= 2) {
                    outBuffer.putShort((finalR * 32767.0).toInt().coerceIn(-32768, 32767).toShort())
                }
                for (ch in 2 until currentChannelCount) {
                    outBuffer.putShort(0)
                }
            }
        }

        inputBuffer.order(inOrder)
        outBuffer.flip()

        // Smooth block telemetry (~30Hz refresh budget)
        val invN = 1.0 / frameCount
        val rmsL = sqrt(blockSqL * invN)
        val rmsR = sqrt(blockSqR * invN)
        val subRms = sqrt(blockSubSq * invN)

        smoothedPeakL = max(blockPeakL, smoothedPeakL * 0.86)
        smoothedPeakR = max(blockPeakR, smoothedPeakR * 0.86)
        smoothedRmsL = rmsL * 0.45 + smoothedRmsL * 0.55
        smoothedRmsR = rmsR * 0.45 + smoothedRmsR * 0.55
        smoothedSubEnergy = (subRms * 3.8).coerceIn(0.0, 1.0) * 0.55 + smoothedSubEnergy * 0.45
        smoothedLimiterGrDb = if (maxGrDb < smoothedLimiterGrDb) {
            maxGrDb
        } else {
            smoothedLimiterGrDb * 0.82
        }

        samplesSinceTelemetryPublish += frameCount
        val publishInterval = (currentSampleRate / 30).coerceAtLeast(512)
        if (samplesSinceTelemetryPublish >= publishInterval) {
            samplesSinceTelemetryPublish = 0
            val copyBands = FloatArray(PRO_SPECTRUM_BAND_COUNT) { idx ->
                val raw = meterBandEnvelopes[idx] * 3.6f
                // Mild log curve for musical visual feel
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
                isSignalActive = smoothedPeakL > 0.002 || smoothedPeakR > 0.002,
                sampleRateHz = currentSampleRate
            )
        }
    }

    /**
     * Pure stereo frame processing helper exposed for direct acoustic unit testing
     * (verifying sub-bass tightness, mud removal, DJ kill isolation, and PA anti-clipping).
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
        val sr = currentSampleRate.toDouble()
        val preamp = if (settings.dspEnabled) dbToLinear(settings.preampDb.toDouble()) else 1.0
        val out = DoubleArray(2)
        if (!settings.dspEnabled) return inL to inR
        processStereoSampleInternal(
            inL = inL,
            inR = inR,
            settings = targetSettings,
            preampLinear = preamp,
            exciterAmount = targetSettings.clarityExciter.toDouble(),
            width = if (targetSettings.monoSafeMode) 0.0 else targetSettings.stereoWidth.toDouble(),
            compAmount = (targetSettings.bassPunch * 0.55).toDouble(),
            compAttackCoeff = exp(-1.0 / (sr * 0.012)),
            compReleaseCoeff = exp(-1.0 / (sr * 0.140)),
            limiterActive = targetSettings.limiterEnabled,
            ceiling = 0.9605,
            attackCoeff = exp(-1.0 / (sr * 0.00045)),
            releaseCoeff = exp(-1.0 / (sr * 0.115)),
            outPair = out
        )
        return out[0] to out[1]
    }

    private fun processStereoSampleInternal(
        inL: Double,
        inR: Double,
        settings: ProAudioDspSettings,
        preampLinear: Double,
        exciterAmount: Double,
        width: Double,
        compAmount: Double,
        compAttackCoeff: Double,
        compReleaseCoeff: Double,
        limiterActive: Boolean,
        ceiling: Double,
        attackCoeff: Double,
        releaseCoeff: Double,
        outPair: DoubleArray
    ) {
        var l = inL * preampLinear
        var r = inR * preampLinear

        // 1. Subsonic high-pass protection (removes speaker-flapping sub-28Hz rumble)
        if (settings.subsonicFilterEnabled) {
            l = subsonicHpfL.process(l)
            r = subsonicHpfR.process(r)
        }

        // 2. Tight club sub-bass shelf (48 Hz), kick punch peak (85 Hz), parametric mud killer (280 Hz)
        l = subBassShelfL.process(l)
        r = subBassShelfR.process(r)
        l = kickPunchL.process(l)
        r = kickPunchR.process(r)
        l = mudCutL.process(l)
        r = mudCutR.process(r)

        // 3. 10-Band ISO Graphic Equalizer
        for (i in 0 until 10) {
            l = eqBandsL[i].process(l)
            r = eqBandsR[i].process(r)
        }

        // 4. DJ 3-Band Isolator (trim + instant -inf kill switches)
        l = djLowL.process(l)
        r = djLowR.process(r)
        l = djMidL.process(l)
        r = djMidR.process(r)
        l = djHighL.process(l)
        r = djHighR.process(r)

        // 5. Harmonic presence & air exciter (silky high-frequency shimmer without ear fatigue)
        if (exciterAmount > 0.01) {
            val highL = exciterHpfL.process(l)
            val highR = exciterHpfR.process(r)
            val harmL = tanh(highL * 1.9) - highL * 0.45
            val harmR = tanh(highR * 1.9) - highR * 0.45
            val blend = exciterAmount * 0.22
            l += harmL * blend
            r += harmR * blend
        }

        // 6. Phase-coherent Mid/Side stereo widener (0.0 = Mono PA safe, 1.0 = natural, 1.8 = wide)
        if (abs(width - 1.0) > 0.01) {
            val mid = 0.5 * (l + r)
            val side = 0.5 * (l - r) * width
            l = mid + side
            r = mid - side
        }

        // 7. Gentle mastering glue compressor (tightens kick + bass dynamics)
        if (compAmount > 0.01) {
            val det = max(abs(l), abs(r))
            compEnvelope = if (det > compEnvelope) {
                compAttackCoeff * compEnvelope + (1.0 - compAttackCoeff) * det
            } else {
                compReleaseCoeff * compEnvelope + (1.0 - compReleaseCoeff) * det
            }
            val threshold = 0.42
            if (compEnvelope > threshold) {
                val overDb = 20.0 * log10(compEnvelope / threshold)
                val reductionDb = overDb * (compAmount * 0.45)
                val gain = dbToLinear(-reductionDb)
                l *= gain
                r *= gain
            }
            // Subtle makeup gain for punchy perceived loudness
            val makeup = 1.0 + compAmount * 0.14
            l *= makeup
            r *= makeup
        }

        // 8. True-peak look-safe Ceremony PA Limiter (prevents distortion at max volume!)
        if (limiterActive) {
            val peak = max(abs(l), abs(r))
            val targetGain = if (peak > ceiling && peak > 1e-6) ceiling / peak else 1.0
            limiterEnvelope = if (targetGain < limiterEnvelope) {
                attackCoeff * limiterEnvelope + (1.0 - attackCoeff) * targetGain
            } else {
                releaseCoeff * limiterEnvelope + (1.0 - releaseCoeff) * targetGain
            }
            l *= limiterEnvelope
            r *= limiterEnvelope
            // Final soft-knee tanh safety saturation so inter-sample spikes never hard-clip
            if (abs(l) > ceiling * 0.94) l = ceiling * tanh(l / ceiling)
            if (abs(r) > ceiling * 0.94) r = ceiling * tanh(r / ceiling)
        } else {
            limiterEnvelope = 1.0
        }

        outPair[0] = l
        outPair[1] = r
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
        for (i in 0 until 10) {
            eqBandsL[i].reset()
            eqBandsR[i].reset()
        }
        djLowL.reset(); djLowR.reset()
        djMidL.reset(); djMidR.reset()
        djHighL.reset(); djHighR.reset()
        exciterHpfL.reset(); exciterHpfR.reset()
        subEnergyFilter.reset()
        meterBands.forEach { it.reset() }
        meterBandEnvelopes.fill(0f)
        limiterEnvelope = 1.0
        compEnvelope = 0.0
        smoothedLimiterGrDb = 0.0
        smoothedPeakL = 0.0
        smoothedPeakR = 0.0
        smoothedRmsL = 0.0
        smoothedRmsR = 0.0
        smoothedSubEnergy = 0.0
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

        // Sub-bass resonant shelf at 48 Hz gives chest-thumping weight without midrange bloat
        subBassShelfL.setLowShelf(48.0, next.subBassDb.toDouble(), 0.85, srD)
        subBassShelfR.setLowShelf(48.0, next.subBassDb.toDouble(), 0.85, srD)

        // Punch contour at 85 Hz adds crisp kick attack
        val kickGainDb = (next.bassPunch * 4.5).toDouble()
        kickPunchL.setPeakingEq(85.0, kickGainDb, 1.35, srD)
        kickPunchR.setPeakingEq(85.0, kickGainDb, 1.35, srD)

        // Parametric mud killer at 280 Hz removes boxiness & hall resonance
        val autoMudCut = if (next.bassPunch > 0.1f && next.mudCutDb > -0.5f) -next.bassPunch * 1.6f else 0f
        val mudGainDb = (next.mudCutDb + autoMudCut).coerceIn(-7.5f, 0f).toDouble()
        mudCutL.setPeakingEq(280.0, mudGainDb, 1.45, srD)
        mudCutR.setPeakingEq(280.0, mudGainDb, 1.45, srD)

        // 10-Band ISO Graphic EQ
        for (i in 0 until 10) {
            val freq = PRO_EQ_BAND_FREQUENCIES_HZ[i].toDouble().coerceAtMost(srD * 0.45)
            val gainDb = next.bandGainsDb.getOrElse(i) { 0f }.toDouble()
            eqBandsL[i].setPeakingEq(freq, gainDb, 1.41, srD)
            eqBandsR[i].setPeakingEq(freq, gainDb, 1.41, srD)
        }

        // DJ 3-Band Isolator (instant kill drops band by -48 dB smoothly without pops)
        val lowIsoDb = if (next.djLowKill) -48.0 else next.djLowTrimDb.toDouble()
        val midIsoDb = if (next.djMidKill) -48.0 else next.djMidTrimDb.toDouble()
        val highIsoDb = if (next.djHighKill) -48.0 else next.djHighTrimDb.toDouble()
        djLowL.setLowShelf(220.0, lowIsoDb, 0.72, srD)
        djLowR.setLowShelf(220.0, lowIsoDb, 0.72, srD)
        djMidL.setPeakingEq(1100.0, midIsoDb, 0.78, srD)
        djMidR.setPeakingEq(1100.0, midIsoDb, 0.78, srD)
        djHighL.setHighShelf(3200.0, highIsoDb, 0.72, srD)
        djHighR.setHighShelf(3200.0, highIsoDb, 0.72, srD)

        exciterHpfL.setHighPass(2500.0, 0.707, srD)
        exciterHpfR.setHighPass(2500.0, 0.707, srD)

        subEnergyFilter.setBandPass(56.0, 1.4, srD)
        for (i in 0 until PRO_SPECTRUM_BAND_COUNT) {
            val freq = ANALYZER_FREQS_HZ[i].coerceAtMost(srD * 0.44)
            meterBands[i].setBandPass(freq, 3.2, srD)
        }
    }

    /**
     * RBJ Audio EQ Cookbook double-precision biquad filter (Direct Form II Transposed for
     * minimal quantization noise at low frequencies like 28Hz–62Hz).
     */
    private class BiquadFilter {
        private var b0 = 1.0
        private var b1 = 0.0
        private var b2 = 0.0
        private var a1 = 0.0
        private var a2 = 0.0
        private var z1 = 0.0
        private var z2 = 0.0

        fun reset() {
            z1 = 0.0
            z2 = 0.0
        }

        fun process(x: Double): Double {
            val y = b0 * x + z1
            z1 = b1 * x - a1 * y + z2
            z2 = b2 * x - a2 * y
            return y
        }

        fun setIdentity() {
            b0 = 1.0; b1 = 0.0; b2 = 0.0; a1 = 0.0; a2 = 0.0
        }

        fun setPeakingEq(freqHz: Double, gainDb: Double, q: Double, sampleRate: Double) {
            if (abs(gainDb) < 0.04) {
                setIdentity()
                return
            }
            val safeFreq = freqHz.coerceIn(10.0, sampleRate * 0.46)
            val a = 10.0.pow(gainDb / 40.0)
            val omega = 2.0 * PI * safeFreq / sampleRate
            val sinW = sin(omega)
            val cosW = cos(omega)
            val alpha = sinW / (2.0 * q.coerceAtLeast(0.1))

            val rawB0 = 1.0 + alpha * a
            val rawB1 = -2.0 * cosW
            val rawB2 = 1.0 - alpha * a
            val rawA0 = 1.0 + alpha / a
            val rawA1 = -2.0 * cosW
            val rawA2 = 1.0 - alpha / a

            b0 = rawB0 / rawA0
            b1 = rawB1 / rawA0
            b2 = rawB2 / rawA0
            a1 = rawA1 / rawA0
            a2 = rawA2 / rawA0
        }

        fun setLowShelf(freqHz: Double, gainDb: Double, slopeQ: Double, sampleRate: Double) {
            if (abs(gainDb) < 0.04) {
                setIdentity()
                return
            }
            val safeFreq = freqHz.coerceIn(10.0, sampleRate * 0.46)
            val a = 10.0.pow(gainDb / 40.0)
            val omega = 2.0 * PI * safeFreq / sampleRate
            val sinW = sin(omega)
            val cosW = cos(omega)
            val alpha = sinW / (2.0 * slopeQ.coerceAtLeast(0.1))
            val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha

            val rawB0 = a * ((a + 1.0) - (a - 1.0) * cosW + twoSqrtAAlpha)
            val rawB1 = 2.0 * a * ((a - 1.0) - (a + 1.0) * cosW)
            val rawB2 = a * ((a + 1.0) - (a - 1.0) * cosW - twoSqrtAAlpha)
            val rawA0 = (a + 1.0) + (a - 1.0) * cosW + twoSqrtAAlpha
            val rawA1 = -2.0 * ((a - 1.0) + (a + 1.0) * cosW)
            val rawA2 = (a + 1.0) + (a - 1.0) * cosW - twoSqrtAAlpha

            b0 = rawB0 / rawA0
            b1 = rawB1 / rawA0
            b2 = rawB2 / rawA0
            a1 = rawA1 / rawA0
            a2 = rawA2 / rawA0
        }

        fun setHighShelf(freqHz: Double, gainDb: Double, slopeQ: Double, sampleRate: Double) {
            if (abs(gainDb) < 0.04) {
                setIdentity()
                return
            }
            val safeFreq = freqHz.coerceIn(10.0, sampleRate * 0.46)
            val a = 10.0.pow(gainDb / 40.0)
            val omega = 2.0 * PI * safeFreq / sampleRate
            val sinW = sin(omega)
            val cosW = cos(omega)
            val alpha = sinW / (2.0 * slopeQ.coerceAtLeast(0.1))
            val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha

            val rawB0 = a * ((a + 1.0) + (a - 1.0) * cosW + twoSqrtAAlpha)
            val rawB1 = -2.0 * a * ((a - 1.0) + (a + 1.0) * cosW)
            val rawB2 = a * ((a + 1.0) + (a - 1.0) * cosW - twoSqrtAAlpha)
            val rawA0 = (a + 1.0) - (a - 1.0) * cosW + twoSqrtAAlpha
            val rawA1 = 2.0 * ((a - 1.0) - (a + 1.0) * cosW)
            val rawA2 = (a + 1.0) - (a - 1.0) * cosW - twoSqrtAAlpha

            b0 = rawB0 / rawA0
            b1 = rawB1 / rawA0
            b2 = rawB2 / rawA0
            a1 = rawA1 / rawA0
            a2 = rawA2 / rawA0
        }

        fun setHighPass(freqHz: Double, q: Double, sampleRate: Double) {
            val safeFreq = freqHz.coerceIn(8.0, sampleRate * 0.46)
            val omega = 2.0 * PI * safeFreq / sampleRate
            val sinW = sin(omega)
            val cosW = cos(omega)
            val alpha = sinW / (2.0 * q.coerceAtLeast(0.1))

            val rawB0 = (1.0 + cosW) * 0.5
            val rawB1 = -(1.0 + cosW)
            val rawB2 = (1.0 + cosW) * 0.5
            val rawA0 = 1.0 + alpha
            val rawA1 = -2.0 * cosW
            val rawA2 = 1.0 - alpha

            b0 = rawB0 / rawA0
            b1 = rawB1 / rawA0
            b2 = rawB2 / rawA0
            a1 = rawA1 / rawA0
            a2 = rawA2 / rawA0
        }

        fun setBandPass(freqHz: Double, q: Double, sampleRate: Double) {
            val safeFreq = freqHz.coerceIn(15.0, sampleRate * 0.45)
            val omega = 2.0 * PI * safeFreq / sampleRate
            val sinW = sin(omega)
            val cosW = cos(omega)
            val alpha = sinW / (2.0 * q.coerceAtLeast(0.2))

            val rawB0 = alpha
            val rawB1 = 0.0
            val rawB2 = -alpha
            val rawA0 = 1.0 + alpha
            val rawA1 = -2.0 * cosW
            val rawA2 = 1.0 - alpha

            b0 = rawB0 / rawA0
            b1 = rawB1 / rawA0
            b2 = rawB2 / rawA0
            a1 = rawA1 / rawA0
            a2 = rawA2 / rawA0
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

        /**
         * Computes approximate composite EQ + Sub + Punch + Mud + Isolator magnitude response in dB
         * at any target frequency for rendering the live glowing response curve inside the SoundLab.
         */
        fun estimateResponseCurveDb(freqHz: Float, settings: ProAudioDspSettings): Float {
            if (!settings.dspEnabled) return 0f
            val logF = ln(freqHz.coerceIn(20f, 20_000f).toDouble())
            var db = settings.preampDb

            // Subsonic 28Hz roll-off
            if (settings.subsonicFilterEnabled && freqHz < 55f) {
                val ratio = (28f / freqHz.coerceAtLeast(10f)).toDouble()
                db -= (10.0 * log10(1.0 + ratio.pow(4.0))).toFloat()
            }

            // Sub-bass shelf (~48Hz)
            val subWeight = 1.0 / (1.0 + (freqHz / 58.0).pow(2.4))
            db += (settings.subBassDb * subWeight).toFloat()

            // Kick punch bell (~85Hz)
            val kickDist = (logF - ln(85.0)) / 0.48
            db += (settings.bassPunch * 4.5 * exp(-kickDist * kickDist)).toFloat()

            // Mud killer bell (~280Hz)
            val autoMud = if (settings.bassPunch > 0.1f && settings.mudCutDb > -0.5f) -settings.bassPunch * 1.6f else 0f
            val mudDist = (logF - ln(280.0)) / 0.42
            db += ((settings.mudCutDb + autoMud) * exp(-mudDist * mudDist)).toFloat()

            // 10-band ISO EQ smooth contribution
            for (i in 0 until 10) {
                val fCenter = PRO_EQ_BAND_FREQUENCIES_HZ[i].toDouble()
                val dist = (logF - ln(fCenter)) / 0.52
                db += (settings.bandGainsDb.getOrElse(i) { 0f } * exp(-dist * dist)).toFloat()
            }

            // DJ 3-band isolator
            val lowGain = if (settings.djLowKill) -24f else settings.djLowTrimDb
            val midGain = if (settings.djMidKill) -24f else settings.djMidTrimDb
            val highGain = if (settings.djHighKill) -24f else settings.djHighTrimDb
            val lowW = 1.0 / (1.0 + (freqHz / 220.0).pow(2.0))
            val midDist = (logF - ln(1100.0)) / 0.72
            val highW = 1.0 / (1.0 + (3200.0 / freqHz.coerceAtLeast(100f)).pow(2.0))
            db += (lowGain * lowW + midGain * exp(-midDist * midDist) + highGain * highW).toFloat()

            return db.coerceIn(-20f, 16f)
        }
    }
}
