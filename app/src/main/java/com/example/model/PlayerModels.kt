package com.example.model

import java.util.Locale

enum class PlayerMode(val routeValue: String) {
    CINEMA("cinema"),
    ORIGINAL("original"),
    LIVE_FOOTBALL("live_football"),
    LIVE_NEWS("live_news");

    companion object {
        fun fromRoute(raw: String?): PlayerMode =
            entries.firstOrNull { it.routeValue.equals(raw, ignoreCase = true) } ?: CINEMA
    }
}

enum class VideoResizeOption(val label: String, val shortLabel: String) {
    FIT("Fit to Screen", "Fit"),
    FILL("Fill Screen", "Fill"),
    ZOOM("Zoomed", "Zoom");

    fun next(): VideoResizeOption = when (this) {
        FIT -> FILL
        FILL -> ZOOM
        ZOOM -> FIT
    }
}

enum class VideoQualityPreset(
    val label: String,
    val shortLabel: String,
    val maxWidth: Int,
    val maxHeight: Int,
    val preferHighestBitrate: Boolean,
    val maxBitrateBps: Int
) {
    AUTO_HD("Auto (Smooth HD)", "Auto", 1280, 720, false, 3_500_000),
    HIGH_1080P("1080p Full HD", "1080p", 1920, 1080, false, 8_500_000),
    HD_720P("720p HD", "720p", 1280, 720, false, 3_200_000),
    SD_480P("480p SD", "480p", 854, 480, false, 1_500_000),
    DATA_SAVER_360P("360p Fast", "360p", 640, 360, false, 850_000);

    fun next(): VideoQualityPreset = when (this) {
        AUTO_HD -> HIGH_1080P
        HIGH_1080P -> HD_720P
        HD_720P -> SD_480P
        SD_480P -> DATA_SAVER_360P
        DATA_SAVER_360P -> AUTO_HD
    }
}

fun formatMediaTimestamp(millis: Long): String {
    if (millis <= 0L || millis == Long.MAX_VALUE) return "00:00"
    val totalSeconds = (millis / 1000).coerceAtLeast(0L)
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
}
