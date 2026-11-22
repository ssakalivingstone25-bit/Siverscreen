package com.example.model

import androidx.compose.runtime.Immutable

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(
        val message: String,
        val isMissingApiKey: Boolean = false
    ) : UiState<Nothing>
}

@Immutable
data class GenreItem(
    val id: Int,
    val name: String
)

@Immutable
data class MovieSummary(
    val id: Int,
    val title: String,
    val overview: String,
    val posterPath: String,
    val backdropPath: String,
    val releaseDate: String,
    val voteAverage: Double,
    val voteCount: Int,
    val popularity: Double,
    val genreIds: List<Int>
) {
    val releaseYear: String
        get() = releaseDate.take(4)

    val posterUrl: String?
        get() = posterPath.takeIf { it.isNotBlank() }?.let { path ->
            if (path.startsWith("http://") || path.startsWith("https://")) path
            else "https://image.tmdb.org/t/p/w500$path"
        }

    val backdropUrl: String?
        get() = backdropPath.takeIf { it.isNotBlank() }?.let { path ->
            if (path.startsWith("http://") || path.startsWith("https://")) path
            else "https://image.tmdb.org/t/p/w780$path"
        } ?: posterUrl
}

@Immutable
data class CastMember(
    val id: Int,
    val name: String,
    val character: String,
    val profilePath: String
) {
    val profileUrl: String?
        get() = profilePath.takeIf { it.isNotBlank() }?.let { "https://image.tmdb.org/t/p/w185$it" }
}

@Immutable
data class VideoTrailer(
    val id: String,
    val name: String,
    val key: String,
    val site: String,
    val type: String,
    val official: Boolean
) {
    val youtubeUrl: String
        get() = "https://www.youtube.com/watch?v=$key"
}

@Immutable
data class MovieDetail(
    val id: Int,
    val title: String,
    val tagline: String,
    val overview: String,
    val posterPath: String,
    val backdropPath: String,
    val releaseDate: String,
    val runtimeMinutes: Int,
    val voteAverage: Double,
    val voteCount: Int,
    val genres: List<GenreItem>,
    val cast: List<CastMember>,
    val trailers: List<VideoTrailer>,
    val similarMovies: List<MovieSummary>
) {
    val releaseYear: String
        get() = releaseDate.take(4)

    val posterUrl: String?
        get() = posterPath.takeIf { it.isNotBlank() }?.let { path ->
            if (path.startsWith("http://") || path.startsWith("https://")) path
            else "https://image.tmdb.org/t/p/w500$path"
        }

    val backdropUrl: String?
        get() = backdropPath.takeIf { it.isNotBlank() }?.let { path ->
            if (path.startsWith("http://") || path.startsWith("https://")) path
            else "https://image.tmdb.org/t/p/w780$path"
        } ?: posterUrl

    val primaryTrailer: VideoTrailer?
        get() = trailers
            .filter { it.site.equals("YouTube", ignoreCase = true) && it.key.isNotBlank() }
            .sortedWith(
                compareByDescending<VideoTrailer> { it.type.equals("Trailer", ignoreCase = true) }
                    .thenByDescending { it.official }
            )
            .firstOrNull()

    fun toSummary(): MovieSummary = MovieSummary(
        id = id,
        title = title,
        overview = overview,
        posterPath = posterPath,
        backdropPath = backdropPath,
        releaseDate = releaseDate,
        voteAverage = voteAverage,
        voteCount = voteCount,
        popularity = 100.0,
        genreIds = genres.map { it.id }
    )
}

enum class MoodPreset(
    val label: String,
    val subtitle: String,
    val targetGenreIds: Set<Int>
) {
    ALL("All Vibes", "Balanced mix of everything", emptySet()),
    ADRENALINE("Adrenaline", "High-stakes action & thrillers", setOf(28, 12, 53, 80)),
    MIND_BENDER("Mind-Bender", "Sci-fi, mystery & twists", setOf(878, 9648, 53)),
    HEARTFELT("Heartfelt", "Moving dramas & romance", setOf(18, 10749, 10402)),
    CHILL_NIGHT("Chill Night", "Comedy, animation & family", setOf(35, 16, 10751)),
    CULT_CLASSIC("Cult Classic", "Timeless cinema & crime", setOf(80, 18, 36, 14));

    companion object {
        fun fromRaw(raw: String?): MoodPreset =
            entries.firstOrNull { it.name == raw } ?: ALL
    }
}

enum class SortOption(
    val label: String,
    val tmdbValue: String
) {
    POPULARITY("Most Popular", "popularity.desc"),
    TOP_RATED("Highest Rated", "vote_average.desc"),
    NEWEST("Newest Releases", "primary_release_date.desc"),
    TASTE_DNA("Taste DNA Match", "popularity.desc")
}

@Immutable
data class SearchFilterState(
    val query: String = "",
    val selectedGenreIds: Set<Int> = emptySet(),
    val minRating: Float = 0f,
    val minYear: Int = 1980,
    val maxYear: Int = 2026,
    val sortOption: SortOption = SortOption.POPULARITY,
    val onlyVjPicks: Boolean = false
) {
    val activeFilterCount: Int
        get() = (if (selectedGenreIds.isNotEmpty()) 1 else 0) +
            (if (minRating > 0f) 1 else 0) +
            (if (minYear > 1980 || maxYear < 2026) 1 else 0) +
            (if (sortOption != SortOption.POPULARITY) 1 else 0) +
            (if (onlyVjPicks) 1 else 0)
}
