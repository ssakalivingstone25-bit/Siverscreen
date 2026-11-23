package com.example.data.repository

import com.example.data.remote.MissingTmdbApiKeyException
import com.example.data.remote.TmdbApiService
import com.example.model.GenreItem
import com.example.model.MovieDetail
import com.example.model.MovieSummary
import com.example.model.SearchFilterState
import com.example.model.SortOption
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import retrofit2.HttpException

data class DiscoverBundle(
    val genres: List<GenreItem>,
    val trending: List<MovieSummary>,
    val nowPlaying: List<MovieSummary>,
    val topRated: List<MovieSummary>,
    val actionMovies: List<MovieSummary>,
    val sciFiMovies: List<MovieSummary>,
    val dramaMovies: List<MovieSummary>,
    val comedyAnimationMovies: List<MovieSummary>
)

class MovieRepository(
    private val api: TmdbApiService = TmdbApiService.create(),
    private val hasApiKeyConfigured: () -> Boolean = { TmdbApiService.hasConfiguredApiKey() }
) {
    private var cachedGenres: List<GenreItem> = emptyList()

    private fun ensureApiKeyConfigured() {
        if (!hasApiKeyConfigured()) {
            throw MissingTmdbApiKeyException()
        }
    }

    suspend fun getGenres(): List<GenreItem> {
        ensureApiKeyConfigured()
        if (cachedGenres.isNotEmpty()) return cachedGenres
        val loaded = api.getGenres().genres.map { it.toDomain() }
        cachedGenres = loaded
        return loaded
    }

    suspend fun loadDiscoverBundle(): DiscoverBundle = coroutineScope {
        ensureApiKeyConfigured()
        val genresDeferred = async { getGenres() }
        val trendingDeferred = async { api.getTrendingMovies().results.map { it.toDomain() } }
        val nowPlayingDeferred = async { api.getNowPlayingMovies().results.map { it.toDomain() } }
        val topRatedDeferred = async { api.getTopRatedMovies().results.map { it.toDomain() } }
        val actionDeferred = async { api.discoverMovies(withGenres = "28,12").results.map { it.toDomain() } }
        val sciFiDeferred = async { api.discoverMovies(withGenres = "878,9648").results.map { it.toDomain() } }
        val dramaDeferred = async { api.discoverMovies(withGenres = "18").results.map { it.toDomain() } }
        val comedyDeferred = async { api.discoverMovies(withGenres = "35,16").results.map { it.toDomain() } }

        DiscoverBundle(
            genres = genresDeferred.await(),
            trending = trendingDeferred.await(),
            nowPlaying = nowPlayingDeferred.await(),
            topRated = topRatedDeferred.await(),
            actionMovies = actionDeferred.await(),
            sciFiMovies = sciFiDeferred.await(),
            dramaMovies = dramaDeferred.await(),
            comedyAnimationMovies = comedyDeferred.await()
        )
    }

    suspend fun searchAndFilter(
        filter: SearchFilterState,
        vjPickMovieIds: Set<Int>
    ): List<MovieSummary> {
        ensureApiKeyConfigured()
        val trimmedQuery = filter.query.trim()
        val rawResults = if (trimmedQuery.isNotEmpty()) {
            // TMDb /search/movie ignores discover params, so we fetch 2 pages and apply client filters cleanly
            coroutineScope {
                val p1 = async { api.searchMovies(query = trimmedQuery, page = 1).results.map { it.toDomain() } }
                val p2 = async {
                    runCatching { api.searchMovies(query = trimmedQuery, page = 2).results.map { it.toDomain() } }
                        .getOrDefault(emptyList())
                }
                (p1.await() + p2.await()).distinctBy { it.id }
            }
        } else {
            val genreParam = filter.selectedGenreIds
                .takeIf { it.isNotEmpty() }
                ?.joinToString(",")
            val releaseGte = if (filter.minYear > 1980) "${filter.minYear}-01-01" else null
            val releaseLte = if (filter.maxYear < 2026) "${filter.maxYear}-12-31" else null
            val minVotes = if (filter.sortOption == SortOption.TOP_RATED) 300 else 50
            api.discoverMovies(
                withGenres = genreParam,
                sortBy = filter.sortOption.tmdbValue,
                voteAverageGte = filter.minRating.takeIf { it > 0f },
                voteCountGte = minVotes,
                releaseDateGte = releaseGte,
                releaseDateLte = releaseLte
            ).results.map { it.toDomain() }
        }

        val filtered = rawResults.filter { movie ->
            val genreOk = filter.selectedGenreIds.isEmpty() ||
                filter.selectedGenreIds.any { it in movie.genreIds }
            val ratingOk = movie.voteAverage >= filter.minRating
            val yearInt = movie.releaseYear.toIntOrNull()
            val yearOk = yearInt == null || (yearInt in filter.minYear..filter.maxYear)
            val vjOk = !filter.onlyVjPicks || movie.id in vjPickMovieIds
            genreOk && ratingOk && yearOk && vjOk
        }

        return when (filter.sortOption) {
            SortOption.POPULARITY -> filtered.sortedByDescending { it.popularity }
            SortOption.TOP_RATED -> filtered.sortedByDescending { it.voteAverage }
            SortOption.NEWEST -> filtered.sortedByDescending { it.releaseDate }
            SortOption.TASTE_DNA -> filtered // Ranked downstream by TasteDnaEngine
        }
    }

    suspend fun getMovieDetail(movieId: Int): MovieDetail {
        ensureApiKeyConfigured()
        return api.getMovieDetail(movieId).toDomain()
    }

    suspend fun getMoviesByIds(movieIds: List<Int>): List<MovieSummary> = coroutineScope {
        ensureApiKeyConfigured()
        movieIds.distinct().map { id ->
            async {
                runCatching { api.getMovieDetail(id).toDomain().toSummary() }.getOrNull()
            }
        }.awaitAll().filterNotNull()
    }

    fun mapErrorMessage(error: Throwable): Pair<String, Boolean> {
        val causes = generateSequence(error) { it.cause }.toList()
        val missingKeyError = causes.firstOrNull { it is MissingTmdbApiKeyException }
        if (missingKeyError != null) {
            return "Add your TMDB_API_KEY in the AI Studio Secrets panel to load real-time movies, search filters, and trailers." to true
        }
        val httpError = causes.filterIsInstance<HttpException>().firstOrNull()
        if (httpError != null) {
            return when (httpError.code()) {
                401 -> "TMDb rejected the API key (HTTP 401). Please verify TMDB_API_KEY in AI Studio Secrets." to true
                404 -> "The requested movie could not be found on TMDb." to false
                429 -> "TMDb rate limit reached. Please wait a moment and retry." to false
                else -> "TMDb service error (HTTP ${httpError.code()}). Please try again." to false
            }
        }
        return (error.localizedMessage ?: "Unable to connect to TMDb. Check your network and retry.") to false
    }
}
