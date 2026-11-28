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
import com.example.model.SearchFilterState
import com.example.model.SeriesGrouping
import com.example.model.SeriesSummary
import com.example.model.SortOption
import com.example.model.UiState
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SearchUiModel(
    val results: List<PublishedMovie>,
    val genres: List<GenreItem>,
    val ratingStatsByMovieId: Map<String, MovieRatingStats>,
    val favoriteMovieIds: Set<String>,
    val seriesSummariesByMovieId: Map<String, SeriesSummary> = emptyMap()
)

@OptIn(ExperimentalCoroutinesApi::class)
class SearchFilterViewModel(
    private val publishedMovieRepository: PublishedMovieRepository,
    private val movieRatingsRepository: MovieRatingsRepository,
    private val favoritesRepository: FavoritesRepository,
    private val currentUserId: String
) : ViewModel() {

    private val _filterState = MutableStateFlow(SearchFilterState())
    val filterState: StateFlow<SearchFilterState> = _filterState.asStateFlow()

    private val retryTick = MutableStateFlow(0)
    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val events: SharedFlow<String> = _events.asSharedFlow()

    private fun safePublishedMoviesFlow() = publishedMovieRepository.observeLiveMovies()
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            Log.w(TAG, "PublishedMovies fallback in Search", firestoreError ?: error)
            emit(emptyList())
        }

    private fun safeRatingsFlow() = movieRatingsRepository.observeAllRatings()
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            emit(emptyList())
        }

    private fun safeFavoritesFlow() = favoritesRepository.observeFavorites(currentUserId)
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            emit(emptyList())
        }

    val uiState: StateFlow<UiState<SearchUiModel>> = retryTick.flatMapLatest {
        combine(
            safePublishedMoviesFlow(),
            safeRatingsFlow(),
            safeFavoritesFlow(),
            _filterState
        ) { liveMovies, rawRatings, favorites, filter ->
            val ratingStats = MovieRatingsRepository.aggregateRatings(rawRatings, currentUserId)
            val favIds = favorites.map { it.movieId.ifBlank { it.id } }.toSet()
            val grouped = SeriesGrouping.collapseForCatalog(liveMovies)
            val catalogItems = grouped.catalogItems.distinctBy { it.id }
            val activeGenreIds = catalogItems.flatMap { it.genreIds }.map { it.toInt() }.toSet()
            val availableGenres = GenreCatalog.allGenres
                .filter { it.id in activeGenreIds }
                .distinctBy { it.id }

            val queryLower = filter.query.trim().lowercase()
            val filtered = catalogItems.filter { movie ->
                val queryOk = queryLower.isBlank() ||
                    movie.title.lowercase().contains(queryLower) ||
                    movie.overview.lowercase().contains(queryLower) ||
                    movie.vjName.lowercase().contains(queryLower)

                val genreOk = filter.selectedGenreIds.isEmpty() ||
                    filter.selectedGenreIds.any { it.toLong() in movie.genreIds }

                val avgRating = ratingStats[movie.id]?.averageRating ?: 0.0
                val ratingOk = filter.minRating <= 0f || avgRating >= filter.minRating

                val yearInt = movie.releaseYear.take(4).toIntOrNull()
                val yearOk = yearInt == null || (yearInt in filter.minYear..filter.maxYear)

                val vjOk = !filter.onlyVjPicks || movie.vjName.isNotBlank()

                queryOk && genreOk && ratingOk && yearOk && vjOk
            }

            val sorted = when (filter.sortOption) {
                SortOption.POPULARITY -> filtered.sortedByDescending { it.updatedAt?.seconds ?: 0L }
                SortOption.TOP_RATED -> filtered.sortedWith(
                    compareByDescending<PublishedMovie> { ratingStats[it.id]?.averageRating ?: 0.0 }
                        .thenByDescending { ratingStats[it.id]?.ratingCount ?: 0 }
                )
                SortOption.NEWEST -> filtered.sortedByDescending { it.releaseYear }
                SortOption.TITLE_AZ -> filtered.sortedBy { it.title.lowercase() }
            }

            UiState.Success(
                SearchUiModel(
                    results = sorted,
                    genres = availableGenres,
                    ratingStatsByMovieId = ratingStats,
                    favoriteMovieIds = favIds,
                    seriesSummariesByMovieId = grouped.seriesSummariesByMovieId
                )
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = UiState.Loading
    )

    fun retry() {
        retryTick.value += 1
    }

    fun onQueryChange(newQuery: String) {
        _filterState.value = _filterState.value.copy(query = newQuery)
    }

    fun toggleQuickGenre(genreId: Int) {
        val current = _filterState.value.selectedGenreIds
        val updated = if (genreId in current) current - genreId else current + genreId
        _filterState.value = _filterState.value.copy(selectedGenreIds = updated)
    }

    fun applyFilters(updated: SearchFilterState) {
        _filterState.value = updated
    }

    fun clearFilters() {
        _filterState.value = SearchFilterState(query = _filterState.value.query)
    }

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
                    _events.tryEmit(err.localizedMessage ?: "Could not update favorites")
                }
        }
    }

    private companion object {
        const val TAG = "SearchFilterVM"
    }
}
