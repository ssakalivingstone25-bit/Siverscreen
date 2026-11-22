package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.repository.MovieRepository
import com.example.data.repository.PublishedMovieRepository
import com.example.data.repository.VjRepository
import com.example.data.repository.WatchlistRepository
import com.example.domain.TasteDnaEngine
import com.example.domain.TasteDnaMatch
import com.example.model.MoodPreset
import com.example.model.MovieDetail
import com.example.model.MovieSummary
import com.example.model.PublishedMovie
import com.example.model.UiState
import com.example.model.VjMoviePick
import com.example.model.VjProfile
import com.example.model.WatchlistMovie
import com.example.model.WatchlistStatus
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class MovieDetailUiModel(
    val detail: MovieDetail,
    val publishedMovie: PublishedMovie?,
    val tasteMatch: TasteDnaMatch,
    val vjPick: VjMoviePick?,
    val vjProfile: VjProfile?,
    val savedEntry: WatchlistMovie?,
    val savedMovieIds: Set<Int>
)

class MovieDetailViewModel(
    private val movieId: Int,
    private val publishedDocId: String = "",
    private val movieRepository: MovieRepository,
    private val watchlistRepository: WatchlistRepository,
    private val publishedMovieRepository: PublishedMovieRepository,
    private val vjRepository: VjRepository,
    private val currentUserId: String
) : ViewModel() {

    private val detailState = MutableStateFlow<UiState<MovieDetail>>(UiState.Loading)
    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val events: SharedFlow<String> = _events.asSharedFlow()

    private val watchlistSafeFlow = watchlistRepository.observeWatchlist(currentUserId)
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            Log.w(TAG, "Watchlist fallback in Detail", firestoreError ?: error)
            emit(emptyList())
        }

    private val followedVjsSafeFlow = watchlistRepository.observeFollowedVjs(currentUserId)
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            emit(emptyList())
        }

    private val tasteProfileSafeFlow = watchlistRepository.observeTasteProfile(currentUserId)
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            emit(null)
        }

    private val publishedMovieFlow: Flow<PublishedMovie?> = when {
        publishedDocId.isNotBlank() -> publishedMovieRepository.observeById(publishedDocId)
        movieId >= 10_000_000 -> publishedMovieRepository.observeLiveMovies()
            .map { list -> list.firstOrNull { it.stableNumericId == movieId } }
        else -> publishedMovieRepository.observeByTmdbId(movieId)
    }.catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        emit(null)
    }

    val uiState: StateFlow<UiState<MovieDetailUiModel>> = combine(
        detailState,
        publishedMovieFlow,
        watchlistSafeFlow,
        followedVjsSafeFlow,
        tasteProfileSafeFlow
    ) { rawDetail, publishedMovie, watchlist, followedVjs, profile ->
        val resolvedDetail: MovieDetail? = when (rawDetail) {
            is UiState.Success -> rawDetail.data
            else -> publishedMovie?.toMovieDetail()
        }

        when {
            resolvedDetail != null -> {
                val vjPick = vjRepository.getPickForMovie(resolvedDetail.id)
                val vjProfile = vjPick?.let { pick ->
                    vjRepository.getAllVjs().firstOrNull { it.id == pick.vjId }
                }
                val mood = profile?.moodPreset ?: MoodPreset.ALL
                val prefGenres = profile?.preferredGenreIds?.map { it.toInt() }?.toSet().orEmpty()
                val followedIds = followedVjs.map { it.vjId }.toSet()
                val genreLookup = resolvedDetail.genres.associate { it.id to it.name }

                val match = TasteDnaEngine.scoreMovie(
                    movie = resolvedDetail.toSummary(),
                    watchlist = watchlist,
                    followedVjIds = followedIds,
                    activeMood = mood,
                    preferredGenreIds = prefGenres,
                    vjPick = vjPick,
                    genreNameLookup = genreLookup
                )

                UiState.Success(
                    MovieDetailUiModel(
                        detail = resolvedDetail,
                        publishedMovie = publishedMovie,
                        tasteMatch = match,
                        vjPick = vjPick,
                        vjProfile = vjProfile,
                        savedEntry = watchlist.firstOrNull { it.movieId.toInt() == resolvedDetail.id },
                        savedMovieIds = watchlist.map { it.movieId.toInt() }.toSet()
                    )
                )
            }
            rawDetail is UiState.Error -> rawDetail
            else -> UiState.Loading
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = UiState.Loading
    )

    init {
        refresh()
    }

    fun refresh() {
        if (movieId <= 0 || movieId >= 10_000_000) {
            detailState.value = UiState.Error("Loading published film...")
            return
        }
        viewModelScope.launch {
            detailState.value = UiState.Loading
            try {
                val detail = movieRepository.getMovieDetail(movieId)
                detailState.value = UiState.Success(detail)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val (msg, missingKey) = movieRepository.mapErrorMessage(e)
                detailState.value = UiState.Error(msg, isMissingApiKey = missingKey)
            }
        }
    }

    fun toggleWatchlist(detail: MovieDetail, isCurrentlySaved: Boolean) {
        toggleSummaryWatchlist(detail.toSummary(), isCurrentlySaved)
    }

    fun toggleSummaryWatchlist(movie: MovieSummary, isCurrentlySaved: Boolean) {
        viewModelScope.launch {
            val vjId = vjRepository.getPickForMovie(movie.id)?.vjId
            val result = if (isCurrentlySaved) {
                watchlistRepository.removeFromWatchlist(currentUserId, movie.id)
            } else {
                watchlistRepository.addToWatchlist(
                    userId = currentUserId,
                    movie = movie,
                    status = WatchlistStatus.WANT_TO_WATCH,
                    vjId = vjId
                )
            }
            result.onSuccess {
                _events.tryEmit(
                    if (isCurrentlySaved) "Removed from Watchlist"
                    else "Added ${movie.title} to Watchlist"
                )
            }.onFailure { err ->
                _events.tryEmit(err.localizedMessage ?: "Failed to update watchlist")
            }
        }
    }

    fun toggleWatched(detail: MovieDetail, currentlyWatched: Boolean) {
        viewModelScope.launch {
            val newStatus = if (currentlyWatched) WatchlistStatus.WANT_TO_WATCH else WatchlistStatus.WATCHED
            val vjId = vjRepository.getPickForMovie(detail.id)?.vjId
            val result = watchlistRepository.addToWatchlist(
                userId = currentUserId,
                movie = detail.toSummary(),
                status = newStatus,
                vjId = vjId
            )
            result.onSuccess {
                _events.tryEmit(
                    if (currentlyWatched) "Moved back to Want to Watch"
                    else "Marked ${detail.title} as Watched"
                )
            }.onFailure { err ->
                _events.tryEmit(err.localizedMessage ?: "Failed to update status")
            }
        }
    }

    fun rateMovie(detail: MovieDetail, rating: Double) {
        viewModelScope.launch {
            val result = watchlistRepository.updateMovieRating(
                userId = currentUserId,
                movie = detail.toSummary(),
                rating = rating
            )
            result.onSuccess {
                _events.tryEmit("Rated ${detail.title} ${rating.toInt()}/10")
            }.onFailure { err ->
                _events.tryEmit(err.localizedMessage ?: "Failed to save rating")
            }
        }
    }

    private companion object {
        const val TAG = "MovieDetailVM"
    }
}
