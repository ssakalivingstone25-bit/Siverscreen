package com.example.model

import androidx.compose.runtime.Immutable

@Immutable
data class SeriesSummary(
    val seriesTitle: String,
    val seasonCount: Int,
    val episodeCount: Int,
    val seasonNumbers: List<Int>
) {
    val formattedBadge: String
        get() = buildString {
            append("SERIES • ")
            if (seasonCount > 1) {
                append("$seasonCount Seasons • ")
            } else {
                append("Season ${seasonNumbers.firstOrNull() ?: 1} • ")
            }
            append("$episodeCount ")
            append(if (episodeCount == 1) "Ep" else "Eps")
        }

    val compactBadge: String
        get() = if (seasonCount > 1) {
            "SERIES • ${seasonCount}S • ${episodeCount}E"
        } else {
            "SERIES • S${seasonNumbers.firstOrNull() ?: 1} • ${episodeCount}E"
        }
}

@Immutable
data class SeriesSeasonGroup(
    val seasonNumber: Int,
    val episodes: List<PublishedMovie>
)

data class CatalogGroupingResult(
    val catalogItems: List<PublishedMovie>,
    val seriesSummariesByMovieId: Map<String, SeriesSummary>
)

object SeriesGrouping {

    fun normalizeTitle(title: String): String =
        title.trim().replace(Regex("\\s+"), " ").lowercase()

    fun collapseForCatalog(movies: List<PublishedMovie>): CatalogGroupingResult {
        if (movies.isEmpty()) {
            return CatalogGroupingResult(emptyList(), emptyMap())
        }

        val seriesBuckets = LinkedHashMap<String, MutableList<PublishedMovie>>()
        movies.forEach { movie ->
            if (movie.isSeries) {
                val key = normalizeTitle(movie.title).ifBlank { movie.id }
                seriesBuckets.getOrPut(key) { mutableListOf() }.add(movie)
            }
        }

        val representativeByKey = HashMap<String, PublishedMovie>(seriesBuckets.size)
        val summaryByMovieId = HashMap<String, SeriesSummary>(seriesBuckets.size)

        seriesBuckets.forEach { (key, episodes) ->
            val sortedEpisodes = episodes.sortedWith(
                compareBy<PublishedMovie> { it.seasonNumber }
                    .thenBy { it.episodeNumber }
            )
            val baseRep = sortedEpisodes.first()
            val fallbackPoster = baseRep.posterUrl.ifBlank {
                sortedEpisodes.firstNotNullOfOrNull { ep -> ep.posterUrl.takeIf { it.isNotBlank() } }.orEmpty()
            }
            val fallbackBackdrop = baseRep.backdropUrl.ifBlank {
                sortedEpisodes.firstNotNullOfOrNull { ep -> ep.backdropUrl.takeIf { it.isNotBlank() } }.orEmpty()
            }
            val fallbackOverview = baseRep.overview.ifBlank {
                sortedEpisodes.firstNotNullOfOrNull { ep -> ep.overview.takeIf { it.isNotBlank() } }.orEmpty()
            }
            val rep = baseRep.copy(
                posterUrl = fallbackPoster,
                backdropUrl = fallbackBackdrop,
                overview = fallbackOverview
            )

            val seasons = sortedEpisodes.map { it.seasonNumber }.distinct().sorted()
            val summary = SeriesSummary(
                seriesTitle = rep.title.trim(),
                seasonCount = seasons.size,
                episodeCount = sortedEpisodes.size,
                seasonNumbers = seasons
            )

            representativeByKey[key] = rep
            summaryByMovieId[rep.id] = summary
            sortedEpisodes.forEach { ep ->
                summaryByMovieId[ep.id] = summary
            }
        }

        val seenSeriesKeys = HashSet<String>()
        val collapsed = ArrayList<PublishedMovie>(movies.size)

        movies.forEach { movie ->
            if (!movie.isSeries) {
                collapsed.add(movie)
            } else {
                val key = normalizeTitle(movie.title).ifBlank { movie.id }
                if (seenSeriesKeys.add(key)) {
                    representativeByKey[key]?.let { collapsed.add(it) }
                }
            }
        }

        return CatalogGroupingResult(
            catalogItems = collapsed,
            seriesSummariesByMovieId = summaryByMovieId
        )
    }

    fun buildSeasonsForSeries(
        allLiveMovies: List<PublishedMovie>,
        targetMovie: PublishedMovie
    ): List<SeriesSeasonGroup> {
        if (!targetMovie.isSeries) return emptyList()
        val targetKey = normalizeTitle(targetMovie.title)
        val matchingEpisodes = allLiveMovies
            .filter { it.isSeries && normalizeTitle(it.title) == targetKey }
            .ifEmpty { listOf(targetMovie) }

        return matchingEpisodes
            .groupBy { it.seasonNumber.coerceAtLeast(1) }
            .entries
            .sortedBy { it.key }
            .map { (seasonNum, eps) ->
                SeriesSeasonGroup(
                    seasonNumber = seasonNum,
                    episodes = eps.sortedWith(
                        compareBy<PublishedMovie> { it.episodeNumber }
                            .thenBy { it.id }
                    )
                )
            }
    }
}
