package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.repository.FavoritesRepository
import com.example.data.repository.MovieRatingsRepository
import com.example.data.repository.PublishedMovieRepository
import com.example.model.GenreCatalog
import com.example.model.GenreItem
import com.example.model.MovieRatingStats
import com.example.model.PublishedMovie
import com.example.model.SeriesGrouping
import com.example.model.SeriesSeasonGroup
import com.example.model.SeriesSummary
import com.example.model.UiState
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class MovieDetailUiModel(
    val movie: PublishedMovie,
    val ratingStats: MovieRatingStats,
    val genres: List<GenreItem>,
    val isFavorite: Boolean,
    val relatedMovies: List<PublishedMovie>,
    val ratingStatsByMovieId: Map<String, MovieRatingStats>,
    val favoriteMovieIds: Set<String>,
    val seasonGroups: List<SeriesSeasonGroup> = emptyList(),
    val seriesSummary: SeriesSummary? = null,
    val relatedSeriesSummariesByMovieId: Map<String, SeriesSummary> = emptyMap()
)

class MovieDetailViewModel(
    private val publishedDocId: String,
    private val fallbackNumericId: Int,
    private val publishedMovieRepository: PublishedMovieRepository,
    private val movieRatingsRepository: MovieRatingsRepository,
    private val favoritesRepository: FavoritesRepository,
    private val currentUserId: String
) : ViewModel() {

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val events: SharedFlow<String> = _events.asSharedFlow()

    private val liveMoviesFlow = publishedMovieRepository.observeLiveMovies()
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            Log.w(TAG, "observeLiveMovies fallback in Detail", firestoreError ?: error)
            emit(emptyList())
        }

    private val singleMovieFlow = publishedMovieRepository.observeById(publishedDocId)
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            emit(null)
        }

    private val ratingsFlow = movieRatingsRepository.observeAllRatings()
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            emit(emptyList())
        }

    private val favoritesFlow = favoritesRepository.observeFavorites(currentUserId)
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            emit(emptyList())
        }

    val uiState: StateFlow<UiState<MovieDetailUiModel>> = combine(
        singleMovieFlow,
        liveMoviesFlow,
        ratingsFlow,
        favoritesFlow
    ) { directDoc, allLive, rawRatings, favorites ->
        val movie = directDoc
            ?: allLive.firstOrNull { it.id == publishedDocId }
            ?: allLive.firstOrNull { fallbackNumericId > 0 && it.stableNumericId == fallbackNumericId }

        if (movie == null) {
            UiState.Error("This movie is not currently available.")
        } else {
            val allStats = MovieRatingsRepository.aggregateRatings(rawRatings, currentUserId)
            val stats = allStats[movie.id] ?: MovieRatingStats()
            val favIds = favorites.map { it.movieId.ifBlank { it.id } }.toSet()
            val movieGenres = GenreCatalog.itemsFor(movie.genreIds)
            val genreSet = movie.genreIds.toSet()

            val seasonGroups = SeriesGrouping.buildSeasonsForSeries(allLive, movie)
            val seriesSummary = if (seasonGroups.isNotEmpty()) {
                SeriesSummary(
                    seriesTitle = movie.title.trim(),
                    seasonCount = seasonGroups.size,
                    episodeCount = seasonGroups.sumOf { it.episodes.size },
                    seasonNumbers = seasonGroups.map { it.seasonNumber }
                )
            } else {
                null
            }

            val currentSeriesKey = if (movie.isSeries) SeriesGrouping.normalizeTitle(movie.title) else null
            val otherMoviesRaw = allLive.filter { other ->
                other.id != movie.id && (
                    currentSeriesKey == null ||
                        !other.isSeries ||
                        SeriesGrouping.normalizeTitle(other.title) != currentSeriesKey
                    )
            }
            val collapsedRelated = SeriesGrouping.collapseForCatalog(otherMoviesRaw)
            val related = collapsedRelated.catalogItems
                .sortedByDescending { other ->
                    other.genreIds.count { it in genreSet }
                }
                .take(8)

            UiState.Success(
                MovieDetailUiModel(
                    movie = movie,
                    ratingStats = stats,
                    genres = movieGenres,
                    isFavorite = movie.id in favIds,
                    relatedMovies = related,
                    ratingStatsByMovieId = allStats,
                    favoriteMovieIds = favIds,
                    seasonGroups = seasonGroups,
                    seriesSummary = seriesSummary,
                    relatedSeriesSummariesByMovieId = collapsedRelated.seriesSummariesByMovieId
                )
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = UiState.Loading
    )

    fun toggleFavorite(movie: PublishedMovie, isCurrentlyFavorite: Boolean) {
        viewModelScope.launch {
            favoritesRepository.toggleFavorite(movie, isCurrentlyFavorite)
                .onSuccess { nowFav ->
                    _events.tryEmit(
                        if (nowFav) "Added \"${movie.title}\" to Favorites"
                        else "Removed \"${movie.title}\" from Favorites"
                    )
                }
                .onFailure { err ->
                    _events.tryEmit(err.localizedMessage ?: "Failed to update favorites")
                }
        }
    }

    fun submitRating(movieId: String, title: String, stars: Int) {
        viewModelScope.launch {
            movieRatingsRepository.submitRating(movieId, stars)
                .onSuccess {
                    _events.tryEmit("Rated \"$title\" $stars ★")
                }
                .onFailure { err ->
                    _events.tryEmit(err.localizedMessage ?: "Failed to submit rating")
                }
        }
    }

    private companion object {
        const val TAG = "MovieDetailVM"
    }
}
