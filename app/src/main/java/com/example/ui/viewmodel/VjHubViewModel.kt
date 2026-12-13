package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.repository.FavoritesRepository
import com.example.data.repository.MovieRatingsRepository
import com.example.data.repository.MovieStatsRepository
import com.example.data.repository.PublishedMovieRepository
import com.example.model.MovieRatingStats
import com.example.model.PublishedMovie
import com.example.model.SeriesGrouping
import com.example.model.SeriesSummary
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
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class VjNarratorGroup(
    val vjName: String,
    val movies: List<PublishedMovie>
)

data class VjHubUiModel(
    val groups: List<VjNarratorGroup>,
    val selectedVjName: String?,
    val ratingStatsByMovieId: Map<String, MovieRatingStats>,
    val favoriteMovieIds: Set<String>,
    val seriesSummariesByMovieId: Map<String, SeriesSummary> = emptyMap(),
    val viewCountsByMovieId: Map<String, Long> = emptyMap()
)

@OptIn(ExperimentalCoroutinesApi::class)
class VjHubViewModel(
    private val publishedMovieRepository: PublishedMovieRepository,
    private val movieRatingsRepository: MovieRatingsRepository,
    private val favoritesRepository: FavoritesRepository,
    private val currentUserId: String,
    private val movieStatsRepository: MovieStatsRepository = MovieStatsRepository(null)
) : ViewModel() {

    private val selectedVjName = MutableStateFlow<String?>(null)
    private val retryTick = MutableStateFlow(0)
    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val events: SharedFlow<String> = _events.asSharedFlow()

    private fun safePublishedMoviesFlow() = publishedMovieRepository.observeLiveMovies()
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            Log.w(TAG, "PublishedMovies fallback in VJ Hub", firestoreError ?: error)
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

    private fun safeViewCountsFlow() = movieStatsRepository.observeAllViewCounts()
        .catch { error ->
            if (error is CancellationException) throw error
            emit(emptyMap())
        }

    val uiState: StateFlow<UiState<VjHubUiModel>> = retryTick.flatMapLatest {
        combine(
            safePublishedMoviesFlow(),
            safeRatingsFlow(),
            safeFavoritesFlow(),
            selectedVjName,
            safeViewCountsFlow()
        ) { liveMovies, rawRatings, favorites, requestedVj, viewCounts ->
            val ratingStats = MovieRatingsRepository.aggregateRatings(rawRatings, currentUserId)
            val favIds = favorites.map { it.movieId.ifBlank { it.id } }.toSet()
            val summaryMap = HashMap<String, SeriesSummary>()

            val groups = liveMovies
                .filter { it.vjName.isNotBlank() }
                .groupBy { it.vjName.trim() }
                .entries
                .map { (name, movies) ->
                    val collapsed = SeriesGrouping.collapseForCatalog(movies)
                    summaryMap.putAll(collapsed.seriesSummariesByMovieId)
                    VjNarratorGroup(vjName = name, movies = collapsed.catalogItems.distinctBy { it.id })
                }
                .distinctBy { it.vjName.lowercase() }
                .sortedByDescending { it.movies.size }

            val activeName = groups.firstOrNull { it.vjName.equals(requestedVj, ignoreCase = true) }?.vjName
                ?: groups.firstOrNull()?.vjName

            UiState.Success(
                VjHubUiModel(
                    groups = groups,
                    selectedVjName = activeName,
                    ratingStatsByMovieId = ratingStats,
                    favoriteMovieIds = favIds,
                    seriesSummariesByMovieId = summaryMap,
                    viewCountsByMovieId = viewCounts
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

    fun selectVj(vjName: String) {
        selectedVjName.value = vjName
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
        const val TAG = "VjHubVM"
    }
}
