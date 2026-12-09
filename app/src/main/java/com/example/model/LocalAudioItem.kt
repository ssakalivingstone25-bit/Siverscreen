package com.example.model

import androidx.compose.runtime.Immutable
import java.util.Locale

enum class AudioRepeatMode(val label: String) {
    OFF("Repeat Off"),
    ALL("Repeat All"),
    ONE("Repeat One")
}

enum class AudioEqPreset(
    val id: String,
    val label: String,
    val bassBoostStrength: Short,
    val bandOffsetsDb: List<Int>
) {
    FLAT("flat", "Flat", 0, listOf(0, 0, 0, 0, 0)),
    BASS_BOOST("bass", "Bass Boost", 750, listOf(6, 4, 0, 1, 2)),
    AFROBEAT("afrobeat", "Afrobeat", 600, listOf(5, 3, 2, 4, 4)),
    VOCAL("vocal", "Vocal Clarity", 150, listOf(-2, 1, 5, 4, 2)),
    CINEMA("cinema", "Cinema Deep", 650, listOf(4, 2, 1, 3, 5))
}

enum class AudioSleepTimerOption(
    val id: String,
    val label: String,
    val durationMs: Long?,
    val isEndOfTrack: Boolean = false
) {
    OFF("off", "Off", null),
    MIN_15("15m", "15 min", 15 * 60_000L),
    MIN_30("30m", "30 min", 30 * 60_000L),
    MIN_45("45m", "45 min", 45 * 60_000L),
    MIN_60("60m", "60 min", 60 * 60_000L),
    END_OF_TRACK("eot", "End of Track", null, isEndOfTrack = true)
}

@Immutable
data class LocalAudioItem(
    val id: String,
    val title: String,
    val artist: String,
    val contentUri: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val createdAtMs: Long,
    val sourceLabel: String = "Device Audio",
    val album: String = "",
    val bitrateKbps: Int = 0,
    val folderName: String = ""
) {
    val formattedDuration: String
        get() = formatAudioTimeMs(durationMs)

    val formattedSize: String
        get() {
            if (sizeBytes <= 0L) return ""
            val mb = sizeBytes / (1024.0 * 1024.0)
            return if (mb >= 1.0) String.format(Locale.US, "%.1f MB", mb)
            else "${(sizeBytes / 1024L).coerceAtLeast(1L)} KB"
        }
}

@Immutable
data class AudioPlaylist(
    val id: String,
    val name: String,
    val tracks: List<LocalAudioItem>,
    val createdAtMs: Long = System.currentTimeMillis()
)

fun formatAudioTimeMs(durationMs: Long): String {
    val totalSecs = (durationMs / 1000L).coerceAtLeast(0L)
    val hours = totalSecs / 3600L
    val mins = (totalSecs % 3600L) / 60L
    val secs = totalSecs % 60L
    return if (hours > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", hours, mins, secs)
    } else {
        String.format(Locale.US, "%02d:%02d", mins, secs)
    }
}
