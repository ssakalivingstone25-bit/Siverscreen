package com.example.model

import androidx.compose.runtime.Immutable

@Immutable
data class WatchProgressEntry(
    val key: String,
    val movieId: String,
    val title: String,
    val subtitle: String,
    val posterUrl: String,
    val streamUrl: String,
    val overview: String = "",
    val vjName: String = "",
    val isOriginal: Boolean = false,
    val isSeries: Boolean = false,
    val seasonNumber: Int = 1,
    val episodeNumber: Int = 1,
    val episodeTitle: String = "",
    val positionMs: Long,
    val durationMs: Long,
    val updatedAtMs: Long
) {
    val progressFraction: Float
        get() = if (durationMs > 0L) {
            (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
        } else {
            0.05f
        }

    val remainingLabel: String
        get() = WatchProgressRules.remainingTimeLabel(positionMs, durationMs)

    fun toPublishedMovie(): PublishedMovie = PublishedMovie(
        id = movieId.ifBlank { key },
        title = title,
        overview = overview,
        streamUrl = streamUrl,
        posterUrl = posterUrl,
        backdropUrl = posterUrl,
        vjName = if (isOriginal && vjName.isBlank()) "Original Audio" else vjName,
        isPublished = true,
        isSeries = isSeries,
        seasonNumber = seasonNumber,
        episodeNumber = episodeNumber,
        episodeTitle = episodeTitle
    )
}

object WatchProgressRules {
    const val MIN_SAVE_POSITION_MS = 5_000L
    const val COMPLETION_THRESHOLD_RATIO = 0.95f

    fun stableKey(movieId: String, streamUrl: String): String =
        movieId.trim().ifBlank { streamUrl.trim() }

    fun isCompleted(positionMs: Long, durationMs: Long): Boolean {
        if (durationMs <= 0L) return false
        return (positionMs.toFloat() / durationMs.toFloat()) >= COMPLETION_THRESHOLD_RATIO
    }

    fun shouldPersistProgress(positionMs: Long, durationMs: Long): Boolean {
        if (positionMs < MIN_SAVE_POSITION_MS) return false
        return !isCompleted(positionMs, durationMs)
    }

    fun remainingTimeLabel(positionMs: Long, durationMs: Long): String {
        if (durationMs <= 0L || durationMs <= positionMs) return "Resume"
        val remainingSec = ((durationMs - positionMs) / 1000L).coerceAtLeast(0L)
        val totalMin = (remainingSec / 60L).toInt()
        return when {
            totalMin >= 60 -> "${totalMin / 60}h ${totalMin % 60}m left"
            totalMin >= 1 -> "${totalMin}m left"
            else -> "<1m left"
        }
    }

    fun resolveNextEpisode(
        allLiveMovies: List<PublishedMovie>,
        currentMovieId: String,
        currentStreamUrl: String,
        currentTitle: String
    ): PublishedMovie? {
        if (allLiveMovies.isEmpty()) return null
        val current = allLiveMovies.firstOrNull { movie ->
            (currentMovieId.isNotBlank() && movie.id == currentMovieId) ||
                (currentStreamUrl.isNotBlank() && movie.streamUrl == currentStreamUrl)
        } ?: allLiveMovies.firstOrNull { movie ->
            movie.isSeries && SeriesGrouping.normalizeTitle(movie.title) == SeriesGrouping.normalizeTitle(currentTitle)
        } ?: return null

        if (!current.isSeries) return null

        val seasons = SeriesGrouping.buildSeasonsForSeries(allLiveMovies, current)
        val orderedEpisodes = seasons.flatMap { it.episodes }
        if (orderedEpisodes.size <= 1) return null

        val idx = orderedEpisodes.indexOfFirst { ep ->
            ep.id == current.id || (current.streamUrl.isNotBlank() && ep.streamUrl == current.streamUrl)
        }
        if (idx < 0 || idx >= orderedEpisodes.lastIndex) return null
        return orderedEpisodes[idx + 1]
    }
}
