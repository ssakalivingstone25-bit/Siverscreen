package com.example.model

enum class PlayerMode(val routeValue: String) {
    CINEMA("cinema"),
    ORIGINAL("original"),
    LIVE_FOOTBALL("live_football");

    companion object {
        fun fromRoute(raw: String?): PlayerMode =
            entries.firstOrNull { it.routeValue.equals(raw, ignoreCase = true) } ?: CINEMA
    }
}

enum class VideoResizeOption(val label: String) {
    FIT("Fit"),
    FILL("Fill"),
    ZOOM("Zoom");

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
    val preferHighestBitrate: Boolean
) {
    AUTO_HD(
        label = "Auto HD",
        shortLabel = "Auto HD",
        maxWidth = Int.MAX_VALUE,
        maxHeight = Int.MAX_VALUE,
        preferHighestBitrate = false
    ),
    FULL_HD_1080(
        label = "1080p Full HD",
        shortLabel = "1080p",
        maxWidth = 1920,
        maxHeight = 1080,
        preferHighestBitrate = true
    ),
    HD_720(
        label = "720p HD",
        shortLabel = "720p",
        maxWidth = 1280,
        maxHeight = 720,
        preferHighestBitrate = false
    ),
    DATA_SAVER_480(
        label = "480p Smooth",
        shortLabel = "480p",
        maxWidth = 854,
        maxHeight = 480,
        preferHighestBitrate = false
    );

    fun next(): VideoQualityPreset = when (this) {
        AUTO_HD -> FULL_HD_1080
        FULL_HD_1080 -> HD_720
        HD_720 -> DATA_SAVER_480
        DATA_SAVER_480 -> AUTO_HD
    }
}

fun formatMediaTimestamp(ms: Long): String {
    if (ms <= 0L) return "0:00"
    val totalSeconds = ms / 1000L
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        String.format(java.util.Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(java.util.Locale.US, "%d:%02d", minutes, seconds)
    }
}
