package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.repository.DiscoverBundle
import com.example.data.repository.MovieRepository
import com.example.data.repository.PublishedMovieRepository
import com.example.data.repository.VjRepository
import com.example.data.repository.WatchlistRepository
import com.example.domain.RankedMovie
import com.example.domain.TasteDnaEngine
import com.example.model.FollowedVj
import com.example.model.GenreItem
import com.example.model.MoodPreset
import com.example.model.MovieSummary
import com.example.model.PublishedMovie
import com.example.model.TasteProfile
import com.example.model.UiState
import com.example.model.VjProfile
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
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class DiscoverUiModel(
    val publishedMovies: List<PublishedMovie>,
    val isCuratorAdmin: Boolean,
    val heroMovies: List<RankedMovie>,
    val tasteDnaForYou: List<RankedMovie>,
    val featuredVjs: List<VjProfile>,
    val genres: List<GenreItem>,
    val genreNameLookup: Map<Int, String>,
    val selectedMood: MoodPreset,
    val selectedQuickGenreId: Int?,
    val quickGenreMovies: List<RankedMovie>,
    val actionMovies: List<RankedMovie>,
    val sciFiMovies: List<RankedMovie>,
    val dramaMovies: List<RankedMovie>,
    val comedyAnimationMovies: List<RankedMovie>,
    val topRatedMovies: List<RankedMovie>,
    val savedMovieIds: Set<Int>,
    val followedVjIds: Set<String>,
    val tmdbErrorMessage: String? = null,
    val isTmdbMissingKey: Boolean = false
)

class DiscoverViewModel(
    private val movieRepository: MovieRepository,
    private val watchlistRepository: WatchlistRepository,
    private val publishedMovieRepository: PublishedMovieRepository,
    private val vjRepository: VjRepository,
    private val currentUserId: String,
    private val currentUserEmail: String?
) : ViewModel() {

    private val tmdbBundleState = MutableStateFlow<UiState<DiscoverBundle>>(UiState.Loading)
    private val selectedQuickGenreId = MutableStateFlow<Int?>(null)
    private val quickGenreState = MutableStateFlow<List<MovieSummary>>(emptyList())
    private val guestMoodState = MutableStateFlow(MoodPreset.ALL)

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val events: SharedFlow<String> = _events.asSharedFlow()

    private val watchlistSafeFlow = watchlistRepository.observeWatchlist(currentUserId)
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            Log.w(TAG, "Watchlist stream fallback in Discover", firestoreError ?: error)
            emit(emptyList())
        }

    private val followedVjsSafeFlow = watchlistRepository.observeFollowedVjs(currentUserId)
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            Log.w(TAG, "FollowedVJs stream fallback in Discover", firestoreError ?: error)
            emit(emptyList())
        }

    private val tasteProfileSafeFlow = watchlistRepository.observeTasteProfile(currentUserId)
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            Log.w(TAG, "TasteProfile stream fallback in Discover", firestoreError ?: error)
            emit(null)
        }

    private val publishedMoviesSafeFlow = publishedMovieRepository.observeLiveMovies()
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            Log.w(TAG, "PublishedMovies stream fallback in Discover", firestoreError ?: error)
            emit(emptyList())
        }

    private val curatorAccessSafeFlow = publishedMovieRepository
        .observeCuratorAccess(currentUserId, currentUserEmail)
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            emit(false)
        }

    private data class UserContext(
        val watchlist: List<WatchlistMovie>,
        val followedVjs: List<FollowedVj>,
        val tasteProfile: TasteProfile?,
        val quickGenreId: Int?,
        val quickMovies: List<MovieSummary>
    )

    private val userContextFlow = combine(
        watchlistSafeFlow,
        followedVjsSafeFlow,
        tasteProfileSafeFlow,
        selectedQuickGenreId,
        quickGenreState
    ) { watchlist, vjs, profile, quickId, quickMovies ->
        UserContext(watchlist, vjs, profile, quickId, quickMovies)
    }

    val uiState: StateFlow<UiState<DiscoverUiModel>> = combine(
        tmdbBundleState,
        userContextFlow,
        publishedMoviesSafeFlow,
        curatorAccessSafeFlow,
        guestMoodState
    ) { bundleState, userCtx, livePublished, isCurator, guestMood ->
        val mood = if (currentUserId.isBlank()) {
            guestMood
        } else {
            userCtx.tasteProfile?.moodPreset ?: MoodPreset.ALL
        }
        val followedIds = userCtx.followedVjs.map { it.vjId }.toSet()
        val savedIds = userCtx.watchlist.map { it.movieId.toInt() }.toSet()

        when (bundleState) {
            is UiState.Loading -> {
                if (livePublished.isNotEmpty()) {
                    UiState.Success(
                        DiscoverUiModel(
                            publishedMovies = livePublished,
                            isCuratorAdmin = isCurator,
                            heroMovies = emptyList(),
                            tasteDnaForYou = emptyList(),
                            featuredVjs = vjRepository.getAllVjs(),
                            genres = emptyList(),
                            genreNameLookup = emptyMap(),
                            selectedMood = mood,
                            selectedQuickGenreId = userCtx.quickGenreId,
                            quickGenreMovies = emptyList(),
                            actionMovies = emptyList(),
                            sciFiMovies = emptyList(),
                            dramaMovies = emptyList(),
                            comedyAnimationMovies = emptyList(),
                            topRatedMovies = emptyList(),
                            savedMovieIds = savedIds,
                            followedVjIds = followedIds
                        )
                    )
                } else {
                    UiState.Loading
                }
            }
            is UiState.Error -> {
                if (livePublished.isNotEmpty() || isCurator) {
                    UiState.Success(
                        DiscoverUiModel(
                            publishedMovies = livePublished,
                            isCuratorAdmin = isCurator,
                            heroMovies = emptyList(),
                            tasteDnaForYou = emptyList(),
                            featuredVjs = vjRepository.getAllVjs(),
                            genres = emptyList(),
                            genreNameLookup = emptyMap(),
                            selectedMood = mood,
                            selectedQuickGenreId = userCtx.quickGenreId,
                            quickGenreMovies = emptyList(),
                            actionMovies = emptyList(),
                            sciFiMovies = emptyList(),
                            dramaMovies = emptyList(),
                            comedyAnimationMovies = emptyList(),
                            topRatedMovies = emptyList(),
                            savedMovieIds = savedIds,
                            followedVjIds = followedIds,
                            tmdbErrorMessage = bundleState.message,
                            isTmdbMissingKey = bundleState.isMissingApiKey
                        )
                    )
                } else {
                    bundleState
                }
            }
            is UiState.Success -> {
                val bundle = bundleState.data
                val genreLookup = bundle.genres.associate { it.id to it.name }
                val prefGenres = userCtx.tasteProfile?.preferredGenreIds?.map { it.toInt() }?.toSet().orEmpty()
                val vjPicks = vjRepository.getAllPicksByMovieId()

                fun rank(list: List<MovieSummary>, excludeSaved: Boolean = false): List<RankedMovie> =
                    TasteDnaEngine.rankMovies(
                        movies = list,
                        watchlist = userCtx.watchlist,
                        followedVjIds = followedIds,
                        activeMood = mood,
                        preferredGenreIds = prefGenres,
                        vjPicksByMovieId = vjPicks,
                        genreNameLookup = genreLookup,
                        excludeSavedIds = excludeSaved
                    )

                val candidatePool = (bundle.trending + bundle.nowPlaying + bundle.topRated).distinctBy { it.id }
                val rankedForYou = rank(candidatePool, excludeSaved = candidatePool.size > savedIds.size + 6)

                UiState.Success(
                    DiscoverUiModel(
                        publishedMovies = livePublished,
                        isCuratorAdmin = isCurator,
                        heroMovies = rank(bundle.trending.take(6)),
                        tasteDnaForYou = rankedForYou.take(15),
                        featuredVjs = vjRepository.getAllVjs(),
                        genres = bundle.genres,
                        genreNameLookup = genreLookup,
                        selectedMood = mood,
                        selectedQuickGenreId = userCtx.quickGenreId,
                        quickGenreMovies = rank(userCtx.quickMovies),
                        actionMovies = rank(bundle.actionMovies),
                        sciFiMovies = rank(bundle.sciFiMovies),
                        dramaMovies = rank(bundle.dramaMovies),
                        comedyAnimationMovies = rank(bundle.comedyAnimationMovies),
                        topRatedMovies = rank(bundle.topRated),
                        savedMovieIds = savedIds,
                        followedVjIds = followedIds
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
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            tmdbBundleState.value = UiState.Loading
            try {
                val bundle = movieRepository.loadDiscoverBundle()
                tmdbBundleState.value = UiState.Success(bundle)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val (msg, missingKey) = movieRepository.mapErrorMessage(e)
                tmdbBundleState.value = UiState.Error(msg, isMissingApiKey = missingKey)
            }
        }
    }

    fun selectMood(mood: MoodPreset) {
        if (currentUserId.isBlank()) {
            guestMoodState.value = mood
            _events.tryEmit("Taste DNA tuned to ${mood.label}")
            return
        }
        viewModelScope.launch {
            val result = watchlistRepository.saveMoodPreset(
                userId = currentUserId,
                mood = mood,
                preferredGenreIds = mood.targetGenreIds.toList()
            )
            result.onSuccess {
                _events.tryEmit("Taste DNA tuned to ${mood.label}")
            }.onFailure { err ->
                _events.tryEmit(err.localizedMessage ?: "Couldn't save mood preference")
            }
        }
    }

    fun selectQuickGenre(genreId: Int?) {
        selectedQuickGenreId.value = genreId
        if (genreId == null) {
            quickGenreState.value = emptyList()
            return
        }
        viewModelScope.launch {
            try {
                val results = movieRepository.searchAndFilter(
                    filter = com.example.model.SearchFilterState(selectedGenreIds = setOf(genreId)),
                    vjPickMovieIds = vjRepository.getAllPicksByMovieId().keys
                )
                quickGenreState.value = results
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val (msg, _) = movieRepository.mapErrorMessage(e)
                _events.tryEmit(msg)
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
        const val TAG = "DiscoverVM"
    }
}
