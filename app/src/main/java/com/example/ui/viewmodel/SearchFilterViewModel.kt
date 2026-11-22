package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.repository.MovieRepository
import com.example.data.repository.VjRepository
import com.example.data.repository.WatchlistRepository
import com.example.domain.RankedMovie
import com.example.domain.TasteDnaEngine
import com.example.model.GenreItem
import com.example.model.MoodPreset
import com.example.model.MovieSummary
import com.example.model.SearchFilterState
import com.example.model.SortOption
import com.example.model.UiState
import com.example.model.WatchlistStatus
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SearchUiModel(
    val results: List<RankedMovie>,
    val genres: List<GenreItem>,
    val savedMovieIds: Set<Int>
)

class SearchFilterViewModel(
    private val movieRepository: MovieRepository,
    private val watchlistRepository: WatchlistRepository,
    private val vjRepository: VjRepository,
    private val currentUserId: String
) : ViewModel() {

    private val _filterState = MutableStateFlow(SearchFilterState())
    val filterState: StateFlow<SearchFilterState> = _filterState.asStateFlow()

    private val rawMoviesState = MutableStateFlow<UiState<List<MovieSummary>>>(UiState.Loading)
    private val genresState = MutableStateFlow<List<GenreItem>>(emptyList())

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val events: SharedFlow<String> = _events.asSharedFlow()

    private var searchJob: Job? = null

    private val watchlistSafeFlow = watchlistRepository.observeWatchlist(currentUserId)
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            Log.w(TAG, "Watchlist fallback in Search", firestoreError ?: error)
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

    val uiState: StateFlow<UiState<SearchUiModel>> = combine(
        rawMoviesState,
        genresState,
        _filterState,
        watchlistSafeFlow,
        combine(followedVjsSafeFlow, tasteProfileSafeFlow) { vjs, prof -> vjs to prof }
    ) { rawState, genres, filter, watchlist, (followedVjs, profile) ->
        when (rawState) {
            is UiState.Loading -> UiState.Loading
            is UiState.Error -> rawState
            is UiState.Success -> {
                val genreLookup = genres.associate { it.id to it.name }
                val mood = profile?.moodPreset ?: MoodPreset.ALL
                val prefGenres = profile?.preferredGenreIds?.map { it.toInt() }?.toSet().orEmpty()
                val followedIds = followedVjs.map { it.vjId }.toSet()
                val vjPicks = vjRepository.getAllPicksByMovieId()

                val ranked = rawState.data.map { movie ->
                    val pick = vjPicks[movie.id]
                    val match = TasteDnaEngine.scoreMovie(
                        movie = movie,
                        watchlist = watchlist,
                        followedVjIds = followedIds,
                        activeMood = mood,
                        preferredGenreIds = prefGenres,
                        vjPick = pick,
                        genreNameLookup = genreLookup
                    )
                    RankedMovie(movie = movie, tasteMatch = match, vjPick = pick)
                }.let { list ->
                    if (filter.sortOption == SortOption.TASTE_DNA) {
                        list.sortedByDescending { it.tasteMatch.scorePercent }
                    } else {
                        list
                    }
                }

                UiState.Success(
                    SearchUiModel(
                        results = ranked,
                        genres = genres,
                        savedMovieIds = watchlist.map { it.movieId.toInt() }.toSet()
                    )
                )
            }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = UiState.Loading
    )

    init {
        loadGenresAndSearch(immediate = true)
    }

    fun onQueryChange(newQuery: String) {
        _filterState.value = _filterState.value.copy(query = newQuery)
        loadGenresAndSearch(immediate = false)
    }

    fun toggleQuickGenre(genreId: Int) {
        val current = _filterState.value.selectedGenreIds
        val updated = if (genreId in current) current - genreId else current + genreId
        _filterState.value = _filterState.value.copy(selectedGenreIds = updated)
        loadGenresAndSearch(immediate = true)
    }

    fun applyFilters(updated: SearchFilterState) {
        _filterState.value = updated
        loadGenresAndSearch(immediate = true)
    }

    fun clearFilters() {
        _filterState.value = SearchFilterState(query = _filterState.value.query)
        loadGenresAndSearch(immediate = true)
    }

    fun retry() {
        loadGenresAndSearch(immediate = true)
    }

    private fun loadGenresAndSearch(immediate: Boolean) {
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            if (!immediate) delay(350L)
            rawMoviesState.value = UiState.Loading
            try {
                if (genresState.value.isEmpty()) {
                    genresState.value = movieRepository.getGenres()
                }
                val vjIds = vjRepository.getAllPicksByMovieId().keys
                val movies = movieRepository.searchAndFilter(_filterState.value, vjIds)
                rawMoviesState.value = UiState.Success(movies)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val (msg, missingKey) = movieRepository.mapErrorMessage(e)
                rawMoviesState.value = UiState.Error(msg, isMissingApiKey = missingKey)
            }
        }
    }

    fun toggleWatchlist(movie: MovieSummary, isCurrentlySaved: Boolean) {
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
                    if (isCurrentlySaved) "Removed ${movie.title} from Watchlist"
                    else "Saved ${movie.title} to Watchlist"
                )
            }.onFailure { err ->
                _events.tryEmit(err.localizedMessage ?: "Watchlist update failed")
            }
        }
    }

    private companion object {
        const val TAG = "SearchFilterVM"
    }
}
