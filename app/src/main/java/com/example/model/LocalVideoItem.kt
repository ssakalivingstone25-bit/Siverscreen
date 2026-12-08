package com.example.model

import androidx.compose.runtime.Immutable
import java.util.Locale

@Immutable
data class LocalVideoItem(
    val id: String,
    val title: String,
    val contentUri: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val width: Int = 0,
    val height: Int = 0,
    val createdAtMs: Long,
    val sourceLabel: String = "Picked Video"
) {
    val formattedDuration: String
        get() = formatAudioTimeMs(durationMs)

    val resolutionLabel: String
        get() = when {
            height >= 2160 -> "4K"
            height >= 1080 -> "1080p"
            height >= 720 -> "720p"
            height > 0 -> "${height}p"
            else -> "Local Video"
        }

    val formattedSize: String
        get() {
            if (sizeBytes <= 0L) return ""
            val mb = sizeBytes / (1024.0 * 1024.0)
            return if (mb >= 1.0) String.format(Locale.US, "%.1f MB", mb)
            else "${(sizeBytes / 1024L).coerceAtLeast(1L)} KB"
        }
}
