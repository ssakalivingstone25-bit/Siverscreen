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
    val bassPunch: Float = 0f,
    val mudCutDb: Float = 0f,
    val clarityExciter: Float = 0f,
    val stereoWidth: Float = 1.0f,
    val djLowTrimDb: Float = 0f,
    val djMidTrimDb: Float = 0f,
    val djHighTrimDb: Float = 0f,
    val djLowKill: Boolean = false,
    val djMidKill: Boolean = false,
    val djHighKill: Boolean = false,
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
            subBassDb = subBassDb.coerceIn(0f, 12f),
            bassPunch = bassPunch.coerceIn(0f, 1f),
            mudCutDb = mudCutDb.coerceIn(-6f, 0f),
            clarityExciter = clarityExciter.coerceIn(0f, 1f),
            stereoWidth = stereoWidth.coerceIn(0f, 1.8f),
            djLowTrimDb = djLowTrimDb.coerceIn(-24f, 6f),
            djMidTrimDb = djMidTrimDb.coerceIn(-24f, 6f),
            djHighTrimDb = djHighTrimDb.coerceIn(-24f, 6f),
            preampDb = preampDb.coerceIn(-6f, 9f)
        )
    }

    val hasActiveProcessing: Boolean
        get() {
            if (!dspEnabled) return false
            return preset != AudioEqPreset.FLAT ||
                subBassDb > 0.05f ||
                bassPunch > 0.02f ||
                mudCutDb < -0.05f ||
                clarityExciter > 0.02f ||
                kotlin.math.abs(stereoWidth - 1.0f) > 0.02f ||
                kotlin.math.abs(djLowTrimDb) > 0.05f ||
                kotlin.math.abs(djMidTrimDb) > 0.05f ||
                kotlin.math.abs(djHighTrimDb) > 0.05f ||
                djLowKill || djMidKill || djHighKill ||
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
                djHighTrimDb = 0f
            )
            return when (preset) {
                AudioEqPreset.FLAT -> base.copy(
                    bandGainsDb = List(10) { 0f },
                    subBassDb = 0f,
                    bassPunch = 0f,
                    mudCutDb = 0f,
                    clarityExciter = 0f,
                    stereoWidth = 1.0f,
                    preampDb = 0f,
                    limiterEnabled = true,
                    subsonicFilterEnabled = true
                )
                AudioEqPreset.BASS_BOOST -> base.copy(
                    // Tight sub-bass punch with parametric mud cut so low-end hits hard without booming
                    bandGainsDb = listOf(4.5f, 5.5f, 2.5f, -1.5f, -0.5f, 0.0f, 1.0f, 1.5f, 2.0f, 1.5f),
                    subBassDb = 6.5f,
                    bassPunch = 0.65f,
                    mudCutDb = -2.5f,
                    clarityExciter = 0.22f,
                    stereoWidth = 1.08f,
                    preampDb = 1.0f,
                    limiterEnabled = true,
                    subsonicFilterEnabled = true
                )
                AudioEqPreset.DJ_CLUB -> base.copy(
                    // Heavy, disciplined club subwoofer weight + crisp hi-hats + carved 280Hz mud
                    bandGainsDb = listOf(6.0f, 6.5f, 3.0f, -2.5f, -1.0f, 0.0f, 1.5f, 2.5f, 3.5f, 3.0f),
                    subBassDb = 9.0f,
                    bassPunch = 0.88f,
                    mudCutDb = -3.8f,
                    clarityExciter = 0.42f,
                    stereoWidth = 1.24f,
                    preampDb = 2.0f,
                    limiterEnabled = true,
                    subsonicFilterEnabled = true
                )
                AudioEqPreset.CEREMONY_PA -> base.copy(
                    // Tuned for live weddings, graduations & outdoor halls directly from phone -> speakers
                    bandGainsDb = listOf(3.0f, 4.5f, 2.0f, -2.0f, -0.5f, 1.5f, 2.5f, 2.0f, 2.5f, 2.0f),
                    subBassDb = 5.5f,
                    bassPunch = 0.72f,
                    mudCutDb = -3.5f,
                    clarityExciter = 0.48f,
                    stereoWidth = 1.06f,
                    preampDb = 3.0f,
                    limiterEnabled = true,
                    subsonicFilterEnabled = true
                )
                AudioEqPreset.OUTDOOR_WEDDING -> base.copy(
                    // Warm celebratory low end, strong vocal projection, open tent/lawn dispersion
                    bandGainsDb = listOf(3.5f, 5.0f, 2.5f, -1.5f, 0.5f, 2.0f, 3.0f, 2.5f, 3.5f, 3.0f),
                    subBassDb = 6.0f,
                    bassPunch = 0.68f,
                    mudCutDb = -3.0f,
                    clarityExciter = 0.52f,
                    stereoWidth = 1.32f,
                    preampDb = 3.5f,
                    limiterEnabled = true,
                    subsonicFilterEnabled = true
                )
                AudioEqPreset.AFROBEAT -> base.copy(
                    // Deep log-drum/kick snap, tight percussive mids, gleaming shakers & vocals
                    bandGainsDb = listOf(4.0f, 5.5f, 3.0f, -1.0f, 0.5f, 1.0f, 2.0f, 3.0f, 3.5f, 2.5f),
                    subBassDb = 6.5f,
                    bassPunch = 0.78f,
                    mudCutDb = -2.2f,
                    clarityExciter = 0.36f,
                    stereoWidth = 1.18f,
                    preampDb = 1.5f,
                    limiterEnabled = true,
                    subsonicFilterEnabled = true
                )
                AudioEqPreset.VOCAL -> base.copy(
                    // Ultra-clean MC, podcast, gospel & announcement intelligibility
                    bandGainsDb = listOf(-3.0f, -2.0f, -1.0f, -1.5f, 2.0f, 4.0f, 4.5f, 3.0f, 2.0f, 1.0f),
                    subBassDb = 0f,
                    bassPunch = 0.1f,
                    mudCutDb = -2.5f,
                    clarityExciter = 0.35f,
                    stereoWidth = 1.0f,
                    preampDb = 1.5f,
                    limiterEnabled = true,
                    subsonicFilterEnabled = true
                )
                AudioEqPreset.CINEMA -> base.copy(
                    // Wide atmospheric theater stage with controlled LFE rumble and crisp dialogue
                    bandGainsDb = listOf(5.0f, 4.5f, 1.5f, -1.5f, 0.5f, 2.0f, 2.5f, 2.0f, 3.0f, 3.5f),
                    subBassDb = 7.0f,
                    bassPunch = 0.55f,
                    mudCutDb = -2.0f,
                    clarityExciter = 0.30f,
                    stereoWidth = 1.42f,
                    preampDb = 1.5f,
                    limiterEnabled = true,
                    subsonicFilterEnabled = true
                )
                AudioEqPreset.STUDIO_MASTER -> base.copy(
                    // Audiophile reference refinement: delicate lows, flat mids, silky top air
                    bandGainsDb = listOf(2.0f, 2.5f, 1.0f, -0.5f, 0.0f, 0.0f, 0.5f, 1.0f, 2.0f, 2.5f),
                    subBassDb = 3.0f,
                    bassPunch = 0.40f,
                    mudCutDb = -1.2f,
                    clarityExciter = 0.25f,
                    stereoWidth = 1.15f,
                    preampDb = 0.5f,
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
