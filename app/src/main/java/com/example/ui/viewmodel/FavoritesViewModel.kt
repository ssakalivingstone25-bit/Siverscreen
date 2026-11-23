package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.repository.FavoritesRepository
import com.example.data.repository.MovieRatingsRepository
import com.example.data.repository.PublishedMovieRepository
import com.example.model.FavoriteMovie
import com.example.model.MovieRatingStats
import com.example.model.PublishedMovie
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

data class FavoritesUiModel(
    val favorites: List<PublishedMovie>,
    val ratingStatsByMovieId: Map<String, MovieRatingStats>
)

class FavoritesViewModel(
    private val favoritesRepository: FavoritesRepository,
    private val publishedMovieRepository: PublishedMovieRepository,
    private val movieRatingsRepository: MovieRatingsRepository,
    private val currentUserId: String
) : ViewModel() {

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val events: SharedFlow<String> = _events.asSharedFlow()

    private val favoritesSafeFlow = favoritesRepository.observeFavorites(currentUserId)
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            Log.w(TAG, "observeFavorites fallback", firestoreError ?: error)
            emit(emptyList())
        }

    private val liveMoviesFlow = publishedMovieRepository.observeLiveMovies()
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            emit(emptyList())
        }

    private val ratingsFlow = movieRatingsRepository.observeAllRatings()
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            emit(emptyList())
        }

    val uiState: StateFlow<UiState<FavoritesUiModel>> = combine(
        favoritesSafeFlow,
        liveMoviesFlow,
        ratingsFlow
    ) { favorites: List<FavoriteMovie>, liveMovies: List<PublishedMovie>, rawRatings ->
        val liveById = liveMovies.associateBy { it.id }
        val resolvedFavorites = favorites.map { fav ->
            val id = fav.movieId.ifBlank { fav.id }
            liveById[id] ?: fav.toPublishedMovie()
        }
        val ratingStats = MovieRatingsRepository.aggregateRatings(rawRatings, currentUserId)
        UiState.Success(
            FavoritesUiModel(
                favorites = resolvedFavorites,
                ratingStatsByMovieId = ratingStats
            )
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = UiState.Loading
    )

    fun removeFavorite(movie: PublishedMovie) {
        viewModelScope.launch {
            favoritesRepository.removeFavorite(movie.id)
                .onSuccess { _events.tryEmit("Removed \"${movie.title}\" from Favorites") }
                .onFailure { err -> _events.tryEmit(err.localizedMessage ?: "Failed to remove favorite") }
        }
    }

    private companion object {
        const val TAG = "FavoritesVM"
    }
}
