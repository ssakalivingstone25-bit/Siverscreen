package com.example.model

import androidx.compose.runtime.Immutable
import java.util.Locale

@Immutable
data class LocalAudioItem(
    val id: String,
    val title: String,
    val artist: String,
    val contentUri: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val createdAtMs: Long,
    val sourceLabel: String = "Device Audio"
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
