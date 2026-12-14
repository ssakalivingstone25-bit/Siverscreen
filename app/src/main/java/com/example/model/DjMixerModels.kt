package com.example.model

import androidx.compose.runtime.Immutable
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class DjDeckId { A, B }

enum class CrossfaderCurve(val label: String) {
    SMOOTH_BLEND("Blend"),
    CONSTANT_POWER("Power"),
    SHARP_SCRATCH("Cut")
}

enum class EchoBeatSync(val label: String, val beatMultiplier: Float?) {
    FREE("FREE", null),
    QUARTER("1/4B", 0.25f),
    HALF("1/2B", 0.5f),
    THREE_QUARTER("3/4B", 0.75f),
    ONE("1B", 1.0f)
}

@Immutable
data class DjDeckState(
    val deckId: DjDeckId,
    val track: LocalAudioItem? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val bpm: Float = 120f,
    val isBpmDetected: Boolean = false,
    val pitchSpeed: Float = 1.0f,         // 0.75x..1.50x
    val nudgeDeltaSpeed: Float = 0f,      // Momentary beat-match pitch bend (-0.08..+0.08)
    val channelGain: Float = 1.0f,        // 0.0..1.25
    val lowTrimDb: Float = 0f,            // -24..+6 dB
    val midTrimDb: Float = 0f,
    val highTrimDb: Float = 0f,
    val lowKill: Boolean = false,
    val midKill: Boolean = false,
    val highKill: Boolean = false,
    val colorFilter: Float = 0f,          // -1 LPF <-> 0 <-> +1 HPF
    val pflEnabled: Boolean = false,      // Headphone pre-fader cue (used in Split-Cue mode)
    val hotCuesMs: List<Long?> = listOf(null, null, null, null),
    val loopActive: Boolean = false,
    val loopBeats: Float = 4f,
    val loopStartMs: Long = 0L,
    val loopEndMs: Long = 0L,
    val cuePointMs: Long = 0L,
    val waveformPeaks: List<Float> = emptyList(),
    val effectiveOutputGain: Float = 1.0f,
    val peakLevel: Float = 0f,
    val errorMessage: String? = null
) {
    val appliedPlaybackSpeed: Float
        get() = (pitchSpeed + nudgeDeltaSpeed).coerceIn(0.65f, 1.60f)

    val effectiveBpm: Float
        get() = (bpm * pitchSpeed).coerceIn(40f, 240f)

    val progressFraction: Float
        get() = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
}

@Immutable
data class DjMixerState(
    val deckA: DjDeckState = DjDeckState(deckId = DjDeckId.A, bpm = 120f),
    val deckB: DjDeckState = DjDeckState(deckId = DjDeckId.B, bpm = 120f),
    val crossfader: Float = 0.0f,         // -1.0 = Full A, 0.0 = Center, +1.0 = Full B
    val crossfaderCurve: CrossfaderCurve = CrossfaderCurve.CONSTANT_POWER,
    val isAutoMixActive: Boolean = false,
    val autoCrossfadeEnabled: Boolean = false, // Ceremony Auto-Pilot: auto-crossfade before track end
    val autoMixDurationSec: Int = 8,
    val splitCueEnabled: Boolean = false,      // L = Master PA, R = Headphone PFL Cue
    val masterTalkover: Boolean = false,
    val masterEchoMix: Float = 0f,
    val masterEchoTimeMs: Float = 375f,
    val echoBeatSync: EchoBeatSync = EchoBeatSync.FREE,
    val masterReverbMix: Float = 0f,
    val masterFlangerMix: Float = 0f,
    val masterColorFilter: Float = 0f,
    val masterGain: Float = 1.0f,
    val linkedHeadroomScale: Float = 1.0f,
    val djCrate: List<LocalAudioItem> = emptyList()
) {
    val isAnyDeckPlaying: Boolean
        get() = deckA.isPlaying || deckB.isPlaying

    companion object {
        /**
         * Returns exact (deckAGain, deckBGain) multipliers for the real crossfader position
         * (-1 = Full A, 0 = Center, +1 = Full B) using club-standard mixer curves.
         */
        fun computeCrossfaderGains(
            crossfader: Float,
            curve: CrossfaderCurve
        ): Pair<Float, Float> {
            val x = ((crossfader.coerceIn(-1f, 1f) + 1f) * 0.5f) // 0.0 = A, 1.0 = B
            return when (curve) {
                CrossfaderCurve.SMOOTH_BLEND -> {
                    (1f - x) to x
                }
                CrossfaderCurve.CONSTANT_POWER -> {
                    val angle = x * (PI / 2.0)
                    cos(angle).toFloat().coerceIn(0f, 1f) to
                        sin(angle).toFloat().coerceIn(0f, 1f)
                }
                CrossfaderCurve.SHARP_SCRATCH -> {
                    val gainA = if (x <= 0.88f) 1f else ((1f - x) / 0.12f).coerceIn(0f, 1f)
                    val gainB = if (x >= 0.12f) 1f else (x / 0.12f).coerceIn(0f, 1f)
                    gainA to gainB
                }
            }
        }

        /**
         * Cooperative shared-bus headroom factor so two simultaneous full-level decks
         * NEVER sum past 0 dBFS into Android's mixer when playing together.
         */
        fun computeSharedBusHeadroomScale(
            deckAActive: Boolean,
            deckBActive: Boolean,
            effectiveGainA: Float,
            effectiveGainB: Float
        ): Float {
            if (!deckAActive || !deckBActive) return 1.0f
            val sumGain = (effectiveGainA.coerceAtLeast(0f) + effectiveGainB.coerceAtLeast(0f))
            return if (sumGain > 1.0f) (1.0f / sumGain).coerceIn(0.45f, 1.0f) else 1.0f
        }

        /**
         * Computes beat-locked echo delay time in ms from the active deck BPM.
         */
        fun computeSyncedEchoTimeMs(bpm: Float, sync: EchoBeatSync, fallbackMs: Float): Float {
            val mult = sync.beatMultiplier ?: return fallbackMs.coerceIn(120f, 900f)
            val safeBpm = bpm.coerceIn(60f, 200f)
            return ((60_000f / safeBpm) * mult).coerceIn(120f, 900f)
        }

        /**
         * Computes the playback speed multiplier needed for [slaveBpm] to beatmatch [masterEffectiveBpm].
         */
        fun computeSyncPitchSpeed(
            slaveBpm: Float,
            masterEffectiveBpm: Float
        ): Float {
            if (slaveBpm <= 10f || masterEffectiveBpm <= 10f) return 1.0f
            var ratio = masterEffectiveBpm / slaveBpm
            // Support half-time / double-time automatic octave alignment (e.g. 70 BPM <-> 140 BPM)
            if (ratio < 0.72f) ratio *= 2f
            if (ratio > 1.45f) ratio *= 0.5f
            return ratio.coerceIn(0.75f, 1.50f)
        }

        fun computeLoopDurationMs(bpm: Float, beats: Float): Long {
            val safeBpm = bpm.coerceIn(50f, 220f)
            val msPerBeat = 60_000f / safeBpm
            return (msPerBeat * beats.coerceAtLeast(0.25f)).toLong().coerceAtLeast(150L)
        }

        fun computeBpmFromTapIntervals(tapTimestampsMs: List<Long>): Float? {
            if (tapTimestampsMs.size < 2) return null
            val intervals = tapTimestampsMs.zipWithNext { a, b -> b - a }
                .filter { it in 220L..1_500L }
            if (intervals.isEmpty()) return null
            val avgMs = intervals.average()
            return (60_000.0 / avgMs).toFloat().coerceIn(55f, 200f)
        }
    }
}
