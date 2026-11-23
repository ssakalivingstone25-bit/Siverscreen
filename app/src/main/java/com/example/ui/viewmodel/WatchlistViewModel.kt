package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.repository.MovieRepository
import com.example.data.repository.WatchlistRepository
import com.example.domain.TasteDnaEngine
import com.example.domain.UserTasteStats
import com.example.model.MoodPreset
import com.example.model.UiState
import com.example.model.WatchlistMovie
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
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class WatchlistUiModel(
    val wantToWatch: List<WatchlistMovie>,
    val watched: List<WatchlistMovie>,
    val tasteStats: UserTasteStats,
    val genreNameLookup: Map<Int, String>
)

class WatchlistViewModel(
    private val watchlistRepository: WatchlistRepository,
    private val movieRepository: MovieRepository,
    private val currentUserId: String
) : ViewModel() {

    private val genresMapState = MutableStateFlow<Map<Int, String>>(DEFAULT_GENRE_NAMES)
    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val events: SharedFlow<String> = _events.asSharedFlow()

    private val watchlistSafeFlow = watchlistRepository.observeWatchlist(currentUserId)
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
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

    val uiState: StateFlow<UiState<WatchlistUiModel>> = combine(
        watchlistSafeFlow,
        followedVjsSafeFlow,
        tasteProfileSafeFlow,
        genresMapState
    ) { watchlist, followedVjs, profile, genreLookup ->
        val mood = profile?.moodPreset ?: MoodPreset.ALL
        val stats = TasteDnaEngine.computeUserStats(
            watchlist = watchlist,
            followedVjIds = followedVjs.map { it.vjId }.toSet(),
            activeMood = mood
        )
        WatchlistUiModel(
            wantToWatch = watchlist.filter { it.statusEnum == WatchlistStatus.WANT_TO_WATCH },
            watched = watchlist.filter { it.statusEnum == WatchlistStatus.WATCHED },
            tasteStats = stats,
            genreNameLookup = genreLookup
        )
    }
        .map<WatchlistUiModel, UiState<WatchlistUiModel>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing watchlist", rootError)
            emit(UiState.Error(rootError.message ?: "Failed to load watchlist"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    init {
        viewModelScope.launch {
            try {
                val list = movieRepository.getGenres()
                if (list.isNotEmpty()) {
                    genresMapState.value = list.associate { it.id to it.name }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Keep DEFAULT_GENRE_NAMES when TMDb genres cannot be fetched
            }
        }
    }

    fun toggleWatchedStatus(item: WatchlistMovie) {
        viewModelScope.launch {
            val next = if (item.statusEnum == WatchlistStatus.WATCHED) {
                WatchlistStatus.WANT_TO_WATCH
            } else {
                WatchlistStatus.WATCHED
            }
            val result = watchlistRepository.updateWatchlistStatus(
                userId = currentUserId,
                movieId = item.movieId.toInt(),
                status = next
            )
            result.onSuccess {
                _events.tryEmit("Moved ${item.title} to ${next.label}")
            }.onFailure { err ->
                _events.tryEmit(err.localizedMessage ?: "Failed to update movie")
            }
        }
    }

    fun removeMovie(item: WatchlistMovie) {
        viewModelScope.launch {
            val result = watchlistRepository.removeFromWatchlist(
                userId = currentUserId,
                movieId = item.movieId.toInt()
            )
            result.onSuccess {
                _events.tryEmit("Removed ${item.title} from Watchlist")
            }.onFailure { err ->
                _events.tryEmit(err.localizedMessage ?: "Failed to remove movie")
            }
        }
    }

    fun selectMood(mood: MoodPreset) {
        viewModelScope.launch {
            watchlistRepository.saveMoodPreset(
                userId = currentUserId,
                mood = mood,
                preferredGenreIds = mood.targetGenreIds.toList()
            ).onSuccess {
                _events.tryEmit("Taste DNA mood set to ${mood.label}")
            }
        }
    }

    private companion object {
        const val TAG = "WatchlistVM"
        val DEFAULT_GENRE_NAMES = mapOf(
            28 to "Action",
            12 to "Adventure",
            16 to "Animation",
            35 to "Comedy",
            80 to "Crime",
            99 to "Documentary",
            18 to "Drama",
            10751 to "Family",
            14 to "Fantasy",
            36 to "History",
            27 to "Horror",
            10402 to "Music",
            9648 to "Mystery",
            10749 to "Romance",
            878 to "Sci-Fi",
            53 to "Thriller"
        )
    }
}
