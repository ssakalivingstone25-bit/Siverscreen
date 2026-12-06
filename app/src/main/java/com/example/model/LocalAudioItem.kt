package com.example.model

import androidx.compose.runtime.Immutable

@Immutable
data class LocalAudioItem(
    val id: String,
    val title: String,
    val artist: String,
    val contentUri: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val createdAtMs: Long
) {
    val formattedDuration: String
        get() {
            val totalSecs = (durationMs / 1000L).coerceAtLeast(0L)
            val mins = totalSecs / 60L
            val secs = totalSecs % 60L
            return String.format(java.util.Locale.US, "%02d:%02d", mins, secs)
        }

    val formattedSize: String
        get() {
            val mb = sizeBytes / (1024.0 * 1024.0)
            return if (mb >= 1.0) String.format(java.util.Locale.US, "%.1f MB", mb)
            else "${(sizeBytes / 1024L).coerceAtLeast(1L)} KB"
        }
}
