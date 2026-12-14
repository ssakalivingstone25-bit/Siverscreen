package com.example.model

import androidx.compose.runtime.Immutable

val PRO_EQ_BAND_FREQUENCIES_HZ: List<Float> = listOf(
    31f, 62f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f, 16000f
)

val PRO_EQ_BAND_LABELS: List<String> = listOf(
    "31", "62", "125", "250", "500", "1K", "2K", "4K", "8K", "16K"
)

const val PRO_SPECTRUM_BAND_COUNT: Int = 16

@Immutable
data class ProAudioDspSettings(
    val dspEnabled: Boolean = true,
    val preset: AudioEqPreset = AudioEqPreset.FLAT,
    val bandGainsDb: List<Float> = List(10) { 0f },
    val subBassDb: Float = 0f,
    val subHarmonicSynth: Float = 0f,
    val bassPunch: Float = 0f,
    val multibandAmount: Float = 0f,
    val mudCutDb: Float = 0f,
    val clarityExciter: Float = 0f,
    val stereoWidth: Float = 1.0f,
    val djLowTrimDb: Float = 0f,
    val djMidTrimDb: Float = 0f,
    val djHighTrimDb: Float = 0f,
    val djLowKill: Boolean = false,
    val djMidKill: Boolean = false,
    val djHighKill: Boolean = false,
    // Live DJ Performance FX (run directly on decoded PCM stream)
    val colorFilter: Float = 0f,      // -1.0 = LPF, 0.0 = flat, +1.0 = HPF
    val echoMix: Float = 0f,          // 0.0..1.0 wet mix
    val echoTimeMs: Float = 375f,     // 120..900 ms
    val echoFeedback: Float = 0.42f,  // 0.0..0.78
    val reverbMix: Float = 0f,        // 0.0..1.0 club hall wet mix
    val flangerMix: Float = 0f,       // 0.0..1.0 jet sweep wet mix
    // Ceremony / MC utility
    val talkoverDucking: Boolean = false,
    val preampDb: Float = 0f,
    val limiterEnabled: Boolean = true,
    val subsonicFilterEnabled: Boolean = true,
    val monoSafeMode: Boolean = false
) {
    fun normalized(): ProAudioDspSettings {
        val safeBands = if (bandGainsDb.size == 10) {
            bandGainsDb.map { it.coerceIn(-12f, 12f) }
        } else {
            List(10) { idx -> bandGainsDb.getOrElse(idx) { 0f }.coerceIn(-12f, 12f) }
        }
        return copy(
            bandGainsDb = safeBands,
            subBassDb = subBassDb.coerceIn(0f, 10f),
            subHarmonicSynth = subHarmonicSynth.coerceIn(0f, 1f),
            bassPunch = bassPunch.coerceIn(0f, 1f),
            multibandAmount = multibandAmount.coerceIn(0f, 1f),
            mudCutDb = mudCutDb.coerceIn(-6f, 0f),
            clarityExciter = clarityExciter.coerceIn(0f, 1f),
            stereoWidth = stereoWidth.coerceIn(0f, 1.8f),
            djLowTrimDb = djLowTrimDb.coerceIn(-24f, 6f),
            djMidTrimDb = djMidTrimDb.coerceIn(-24f, 6f),
            djHighTrimDb = djHighTrimDb.coerceIn(-24f, 6f),
            colorFilter = colorFilter.coerceIn(-1f, 1f),
            echoMix = echoMix.coerceIn(0f, 1f),
            echoTimeMs = echoTimeMs.coerceIn(120f, 900f),
            echoFeedback = echoFeedback.coerceIn(0f, 0.78f),
            reverbMix = reverbMix.coerceIn(0f, 1f),
            flangerMix = flangerMix.coerceIn(0f, 1f),
            preampDb = preampDb.coerceIn(-6f, 9f)
        )
    }

    val hasActiveFx: Boolean
        get() = kotlin.math.abs(colorFilter) > 0.03f ||
            echoMix > 0.02f ||
            reverbMix > 0.02f ||
            flangerMix > 0.02f

    val hasActiveProcessing: Boolean
        get() {
            if (!dspEnabled) return false
            return preset != AudioEqPreset.FLAT ||
                subBassDb > 0.05f ||
                subHarmonicSynth > 0.02f ||
                bassPunch > 0.02f ||
                multibandAmount > 0.02f ||
                mudCutDb < -0.05f ||
                clarityExciter > 0.02f ||
                kotlin.math.abs(stereoWidth - 1.0f) > 0.02f ||
                kotlin.math.abs(djLowTrimDb) > 0.05f ||
                kotlin.math.abs(djMidTrimDb) > 0.05f ||
                kotlin.math.abs(djHighTrimDb) > 0.05f ||
                djLowKill || djMidKill || djHighKill ||
                hasActiveFx ||
                talkoverDucking ||
                kotlin.math.abs(preampDb) > 0.05f ||
                monoSafeMode ||
                bandGainsDb.any { kotlin.math.abs(it) > 0.05f }
        }

    companion object {
        fun forPreset(
            preset: AudioEqPreset,
            current: ProAudioDspSettings = ProAudioDspSettings()
        ): ProAudioDspSettings {
            val base = current.copy(
                dspEnabled = true,
                preset = preset,
                djLowKill = false,
                djMidKill = false,
                djHighKill = false,
                djLowTrimDb = 0f,
                djMidTrimDb = 0f,
                djHighTrimDb = 0f,
                colorFilter = 0f
            )
            return when (preset) {
                AudioEqPreset.FLAT -> base.copy(
                    bandGainsDb = List(10) { 0f },
                    subBassDb = 0f,
                    subHarmonicSynth = 0f,
                    bassPunch = 0f,
                    multibandAmount = 0f,
                    mudCutDb = 0f,
                    clarityExciter = 0f,
                    stereoWidth = 1.0f,
                    echoMix = 0f,
                    reverbMix = 0f,
                    flangerMix = 0f,
                    talkoverDucking = false,
                    preampDb = 0f,
                    limiterEnabled = true,
                    subsonicFilterEnabled = true
                )
                AudioEqPreset.BASS_BOOST -> base.copy(
                    // Disciplined low-end weight + harmonic sub punch without crushing vocals
                    bandGainsDb = listOf(2.5f, 3.0f, 1.5f, -1.5f, -0.5f, 0.0f, 0.8f, 1.2f, 1.8f, 1.5f),
                    subBassDb = 4.5f,
                    subHarmonicSynth = 0.48f,
                    bassPunch = 0.62f,
                    multibandAmount = 0.50f,
                    mudCutDb = -2.4f,
                    clarityExciter = 0.24f,
                    stereoWidth = 1.10f,
                    preampDb = 0.5f,
                    limiterEnabled = true,
                    subsonicFilterEnabled = true
                )
                AudioEqPreset.DJ_CLUB -> base.copy(
                    // Calibrated club mastering chain (NO wideband pumping!): deep tight sub + crystal hats
                    bandGainsDb = listOf(3.0f, 3.5f, 1.5f, -2.0f, -0.5f, 0.5f, 1.5f, 2.2f, 2.8f, 2.5f),
                    subBassDb = 5.5f,
                    subHarmonicSynth = 0.62f,
                    bassPunch = 0.78f,
                    multibandAmount = 0.68f,
                    mudCutDb = -3.2f,
                    clarityExciter = 0.40f,
                    stereoWidth = 1.24f,
                    preampDb = 1.0f,
                    limiterEnabled = true,
                    subsonicFilterEnabled = true
                )
                AudioEqPreset.CEREMONY_PA -> base.copy(
                    // Tuned for live weddings, graduations & halls straight from phone -> PA speakers
                    bandGainsDb = listOf(2.0f, 2.8f, 1.2f, -2.2f, -0.5f, 1.5f, 2.4f, 2.0f, 2.2f, 2.0f),
                    subBassDb = 4.0f,
                    subHarmonicSynth = 0.45f,
                    bassPunch = 0.66f,
                    multibandAmount = 0.72f,
                    mudCutDb = -3.4f,
                    clarityExciter = 0.46f,
                    stereoWidth = 1.08f,
                    preampDb = 1.8f,
                    limiterEnabled = true,
                    subsonicFilterEnabled = true
                )
                AudioEqPreset.OUTDOOR_WEDDING -> base.copy(
                    // Big lawn projection, warm chest bass, sparkling vocals & wide stereo dispersion
                    bandGainsDb = listOf(2.5f, 3.2f, 1.5f, -1.8f, 0.5f, 1.8f, 2.8f, 2.5f, 3.0f, 2.8f),
                    subBassDb = 4.5f,
                    subHarmonicSynth = 0.54f,
                    bassPunch = 0.64f,
                    multibandAmount = 0.70f,
                    mudCutDb = -3.0f,
                    clarityExciter = 0.50f,
                    stereoWidth = 1.32f,
                    preampDb = 2.0f,
                    limiterEnabled = true,
                    subsonicFilterEnabled = true
                )
                AudioEqPreset.AFROBEAT -> base.copy(
                    // Deep log-drum snap, crisp shakers, punchy percussive mids & gleaming vocals
                    bandGainsDb = listOf(2.5f, 3.5f, 2.0f, -1.2f, 0.5f, 1.0f, 2.0f, 2.8f, 3.2f, 2.5f),
                    subBassDb = 4.8f,
                    subHarmonicSynth = 0.56f,
                    bassPunch = 0.76f,
                    multibandAmount = 0.62f,
                    mudCutDb = -2.2f,
                    clarityExciter = 0.36f,
                    stereoWidth = 1.18f,
                    preampDb = 0.8f,
                    limiterEnabled = true,
                    subsonicFilterEnabled = true
                )
                AudioEqPreset.VOCAL -> base.copy(
                    // Ultra-clean MC, podcast, gospel & announcement intelligibility
                    bandGainsDb = listOf(-3.0f, -2.0f, -1.0f, -1.8f, 1.8f, 3.8f, 4.2f, 2.8f, 2.0f, 1.0f),
                    subBassDb = 0f,
                    subHarmonicSynth = 0f,
                    bassPunch = 0.1f,
                    multibandAmount = 0.58f,
                    mudCutDb = -2.5f,
                    clarityExciter = 0.35f,
                    stereoWidth = 1.0f,
                    preampDb = 1.2f,
                    limiterEnabled = true,
                    subsonicFilterEnabled = true
                )
                AudioEqPreset.CINEMA -> base.copy(
                    // Wide theater stage with controlled LFE weight and crisp dialogue
                    bandGainsDb = listOf(3.2f, 3.0f, 1.0f, -1.5f, 0.5f, 1.8f, 2.4f, 2.0f, 2.8f, 3.2f),
                    subBassDb = 5.0f,
                    subHarmonicSynth = 0.44f,
                    bassPunch = 0.52f,
                    multibandAmount = 0.54f,
                    mudCutDb = -2.0f,
                    clarityExciter = 0.30f,
                    stereoWidth = 1.40f,
                    preampDb = 1.0f,
                    limiterEnabled = true,
                    subsonicFilterEnabled = true
                )
                AudioEqPreset.STUDIO_MASTER -> base.copy(
                    // Audiophile reference mastering: balanced low extension, open mids, silky top air
                    bandGainsDb = listOf(1.5f, 1.8f, 0.8f, -0.8f, 0.0f, 0.2f, 0.6f, 1.0f, 1.8f, 2.2f),
                    subBassDb = 2.2f,
                    subHarmonicSynth = 0.22f,
                    bassPunch = 0.38f,
                    multibandAmount = 0.42f,
                    mudCutDb = -1.2f,
                    clarityExciter = 0.26f,
                    stereoWidth = 1.14f,
                    preampDb = 0.4f,
                    limiterEnabled = true,
                    subsonicFilterEnabled = true
                )
                AudioEqPreset.CUSTOM -> base
            }.normalized()
        }
    }
}

class AudioTelemetrySnapshot(
    val bandLevels: FloatArray = FloatArray(PRO_SPECTRUM_BAND_COUNT),
    val peakLeftDb: Float = -60f,
    val peakRightDb: Float = -60f,
    val rmsLeftDb: Float = -60f,
    val rmsRightDb: Float = -60f,
    val subBassEnergy: Float = 0f,
    val limiterGainReductionDb: Float = 0f,
    val lowBandGrDb: Float = 0f,
    val midBandGrDb: Float = 0f,
    val highBandGrDb: Float = 0f,
    val isSignalActive: Boolean = false,
    val sampleRateHz: Int = 48_000
) {
    val peakNormalizedLeft: Float
        get() = dbToMeterFraction(peakLeftDb)
    val peakNormalizedRight: Float
        get() = dbToMeterFraction(peakRightDb)
    val isClippingPrevented: Boolean
        get() = limiterGainReductionDb < -0.4f

    companion object {
        val SILENT = AudioTelemetrySnapshot()

        fun dbToMeterFraction(db: Float): Float {
            return ((db + 48f) / 48f).coerceIn(0f, 1f)
        }
    }
}
