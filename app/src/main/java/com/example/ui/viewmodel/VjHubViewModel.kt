package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.repository.MovieRepository
import com.example.data.repository.VjRepository
import com.example.data.repository.VjWithMovies
import com.example.data.repository.WatchlistRepository
import com.example.model.MovieSummary
import com.example.model.UiState
import com.example.model.VjProfile
import com.example.model.WatchlistStatus
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class VjHubUiModel(
    val vjs: List<VjWithMovies>,
    val selectedVjId: String,
    val followedVjIds: Set<String>,
    val savedMovieIds: Set<Int>
)

class VjHubViewModel(
    private val vjRepository: VjRepository,
    private val movieRepository: MovieRepository,
    private val watchlistRepository: WatchlistRepository,
    private val currentUserId: String
) : ViewModel() {

    private val showcaseState = MutableStateFlow<UiState<List<VjWithMovies>>>(UiState.Loading)
    private val selectedVjId = MutableStateFlow(vjRepository.getAllVjs().first().id)

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val events: SharedFlow<String> = _events.asSharedFlow()

    private val followedVjsSafeFlow = watchlistRepository.observeFollowedVjs(currentUserId)
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            Log.w(TAG, "FollowedVJs fallback", firestoreError ?: error)
            emit(emptyList())
        }

    private val watchlistSafeFlow = watchlistRepository.observeWatchlist(currentUserId)
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            Log.w(TAG, "Watchlist fallback in VJ Hub", firestoreError ?: error)
            emit(emptyList())
        }

    val uiState: StateFlow<UiState<VjHubUiModel>> = combine(
        showcaseState,
        selectedVjId,
        followedVjsSafeFlow,
        watchlistSafeFlow
    ) { showcase, activeVjId, followed, watchlist ->
        when (showcase) {
            is UiState.Loading -> UiState.Loading
            is UiState.Error -> showcase
            is UiState.Success -> UiState.Success(
                VjHubUiModel(
                    vjs = showcase.data,
                    selectedVjId = activeVjId,
                    followedVjIds = followed.map { it.vjId }.toSet(),
                    savedMovieIds = watchlist.map { it.movieId.toInt() }.toSet()
                )
            )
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
        viewModelScope.launch {
            showcaseState.value = UiState.Loading
            try {
                val list = vjRepository.loadVjShowcase()
                showcaseState.value = UiState.Success(list)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val (msg, missingKey) = movieRepository.mapErrorMessage(e)
                showcaseState.value = UiState.Error(msg, isMissingApiKey = missingKey)
            }
        }
    }

    fun selectVj(vjId: String) {
        selectedVjId.value = vjId
    }

    fun toggleFollowVj(vj: VjProfile, currentlyFollowing: Boolean) {
        viewModelScope.launch {
            val result = watchlistRepository.toggleFollowVj(
                userId = currentUserId,
                vjId = vj.id,
                vjName = vj.name,
                currentlyFollowing = currentlyFollowing
            )
            result.onSuccess {
                _events.tryEmit(
                    if (currentlyFollowing) "Unfollowed ${vj.name}"
                    else "Following ${vj.name} — Taste DNA boosted!"
                )
            }.onFailure { err ->
                _events.tryEmit(err.localizedMessage ?: "Could not update VJ follow status")
            }
        }
    }

    fun toggleWatchlist(movie: MovieSummary, vjId: String, isCurrentlySaved: Boolean) {
        viewModelScope.launch {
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
                    if (isCurrentlySaved) "Removed ${movie.title} from Watchlist"
                    else "Saved ${movie.title} to Watchlist"
                )
            }.onFailure { err ->
                _events.tryEmit(err.localizedMessage ?: "Watchlist update failed")
            }
        }
    }

    private companion object {
        const val TAG = "VjHubVM"
    }
}
