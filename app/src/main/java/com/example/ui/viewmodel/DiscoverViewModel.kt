package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.repository.FavoritesRepository
import com.example.data.repository.MovieRatingsRepository
import com.example.data.repository.MovieStatsRepository
import com.example.data.repository.PublishedMovieRepository
import com.example.notifications.ParentalControlStore
import com.example.model.GenreCatalog
import com.example.model.GenreItem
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

data class GenreShelf(
    val genre: GenreItem,
    val movies: List<PublishedMovie>
)

data class DiscoverUiModel(
    val publishedMovies: List<PublishedMovie>,
    val featuredMovies: List<PublishedMovie>,
    val topRatedMovies: List<PublishedMovie>,
    val availableGenres: List<GenreItem>,
    val selectedQuickGenreId: Int?,
    val filteredMovies: List<PublishedMovie>,
    val genreShelves: List<GenreShelf>,
    val vjNarrators: List<String>,
    val ratingStatsByMovieId: Map<String, MovieRatingStats>,
    val favoriteMovieIds: Set<String>,
    val isCuratorAdmin: Boolean,
    val seriesSummariesByMovieId: Map<String, SeriesSummary> = emptyMap(),
    val allLiveMovies: List<PublishedMovie> = emptyList(),
    val curatorMusicReleases: List<PublishedMovie> = emptyList(),
    val isKidsMode: Boolean = false,
    val viewCountsByMovieId: Map<String, Long> = emptyMap()
)

@OptIn(ExperimentalCoroutinesApi::class)
class DiscoverViewModel(
    private val publishedMovieRepository: PublishedMovieRepository,
    private val movieRatingsRepository: MovieRatingsRepository,
    private val favoritesRepository: FavoritesRepository,
    private val currentUserId: String,
    private val currentUserEmail: String?,
    private val movieStatsRepository: MovieStatsRepository = MovieStatsRepository(null)
) : ViewModel() {

    private val selectedQuickGenreId = MutableStateFlow<Int?>(null)
    private val retryTick = MutableStateFlow(0)
    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val events: SharedFlow<String> = _events.asSharedFlow()

    private fun safePublishedMoviesFlow() = publishedMovieRepository.observeLiveMovies()
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            Log.w(TAG, "PublishedMovies stream fallback in Discover", firestoreError ?: error)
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

    private fun safeCuratorAccessFlow() = publishedMovieRepository
        .observeCuratorAccess(currentUserId, currentUserEmail)
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            emit(false)
        }

    private fun safeViewCountsFlow() = movieStatsRepository.observeAllViewCounts()
        .catch { error ->
            if (error is CancellationException) throw error
            emit(emptyMap())
        }

    val uiState: StateFlow<UiState<DiscoverUiModel>> = retryTick.flatMapLatest {
        val moviesAndFiltersFlow = combine(
            safePublishedMoviesFlow(),
            selectedQuickGenreId,
            ParentalControlStore.isKidsModeFlow
        ) { liveMovies, quickGenreId, isKidsMode ->
            Triple(liveMovies, quickGenreId, isKidsMode)
        }

        combine(
            moviesAndFiltersFlow,
            safeRatingsFlow(),
            safeFavoritesFlow(),
            safeCuratorAccessFlow(),
            safeViewCountsFlow()
        ) { (liveMovies, quickGenreId, isKidsMode), rawRatings, favorites, isCurator, viewCounts ->
            val ratingStats = MovieRatingsRepository.aggregateRatings(rawRatings, currentUserId)
            val favIds = favorites.map { it.movieId.ifBlank { it.id } }.toSet()

            val grouped = SeriesGrouping.collapseForCatalog(liveMovies)
            val rawCatalog = grouped.catalogItems.distinctBy { it.id }
            val kidsFilteredCatalog = if (isKidsMode) {
                rawCatalog.filter { ParentalControlStore.isKidsSafe(it) }
            } else {
                rawCatalog
            }
            val catalogItems = kidsFilteredCatalog

            val activeGenreIds = catalogItems
                .flatMap { it.genreIds }
                .map { it.toInt() }
                .toSet()
            val availableGenres = GenreCatalog.allGenres
                .filter { it.id in activeGenreIds }
                .distinctBy { it.id }

            val validQuickGenre = quickGenreId?.takeIf { it in activeGenreIds }
            val filteredMovies = if (validQuickGenre != null) {
                catalogItems.filter { movie -> validQuickGenre.toLong() in movie.genreIds }
            } else {
                emptyList()
            }

            val topRated = catalogItems
                .filter { (ratingStats[it.id]?.ratingCount ?: 0) > 0 }
                .sortedWith(
                    compareByDescending<PublishedMovie> { ratingStats[it.id]?.averageRating ?: 0.0 }
                        .thenByDescending { ratingStats[it.id]?.ratingCount ?: 0 }
                )
                .take(12)

            val genreShelves = availableGenres.mapNotNull { genre ->
                val items = catalogItems.filter { genre.id.toLong() in it.genreIds }
                if (items.isEmpty()) null else GenreShelf(genre = genre, movies = items)
            }.distinctBy { it.genre.id }

            val vjNarrators = catalogItems
                .map { it.vjName.trim() }
                .filter { it.isNotBlank() }
                .distinctBy { it.lowercase() }

            UiState.Success(
                DiscoverUiModel(
                    publishedMovies = catalogItems,
                    featuredMovies = catalogItems.take(5),
                    topRatedMovies = topRated,
                    availableGenres = availableGenres,
                    selectedQuickGenreId = validQuickGenre,
                    filteredMovies = filteredMovies,
                    genreShelves = genreShelves,
                    vjNarrators = vjNarrators,
                    ratingStatsByMovieId = ratingStats,
                    favoriteMovieIds = favIds,
                    isCuratorAdmin = isCurator,
                    seriesSummariesByMovieId = grouped.seriesSummariesByMovieId,
                    allLiveMovies = liveMovies,
                    curatorMusicReleases = emptyList(),
                    isKidsMode = isKidsMode,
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

    fun selectQuickGenre(genreId: Int?) {
        selectedQuickGenreId.value = genreId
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
        const val TAG = "DiscoverVM"
    }
}
