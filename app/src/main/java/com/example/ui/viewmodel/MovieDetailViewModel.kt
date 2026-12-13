package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.repository.FavoritesRepository
import com.example.data.repository.MovieRatingsRepository
import com.example.data.repository.MovieStatsRepository
import com.example.data.repository.PublishedMovieRepository
import com.example.data.repository.WatchPartyRepository
import com.example.model.GenreCatalog
import com.example.model.GenreItem
import com.example.model.MovieRatingStats
import com.example.model.PublishedMovie
import com.example.model.SeriesGrouping
import com.example.model.SeriesSeasonGroup
import com.example.model.SeriesSummary
import com.example.model.UiState
import com.example.model.WatchPartyMessage
import com.example.model.WatchPartyReaction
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
    val relatedSeriesSummariesByMovieId: Map<String, SeriesSummary> = emptyMap(),
    val watchPartyMessages: List<WatchPartyMessage> = emptyList(),
    val isSubmittingRating: Boolean = false,
    val viewCount: Long = 0L,
    val relatedViewCountsByMovieId: Map<String, Long> = emptyMap()
)

class MovieDetailViewModel(
    private val publishedDocId: String,
    private val fallbackNumericId: Int,
    private val publishedMovieRepository: PublishedMovieRepository,
    private val movieRatingsRepository: MovieRatingsRepository,
    private val favoritesRepository: FavoritesRepository,
    private val currentUserId: String,
    private val watchPartyRepository: WatchPartyRepository = WatchPartyRepository(null),
    private val movieStatsRepository: MovieStatsRepository = MovieStatsRepository(null)
) : ViewModel() {

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val events: SharedFlow<String> = _events.asSharedFlow()

    private val _isSubmittingRating = MutableStateFlow(false)
    private val _optimisticUserRating = MutableStateFlow<Int?>(null)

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

    private val ratingActionFlow = combine(_isSubmittingRating, _optimisticUserRating) { busy, opt ->
        busy to opt
    }

    private val resolvedRoomKey = publishedDocId.ifBlank { "id_$fallbackNumericId" }
    private val watchPartyRoomId = WatchPartyMessage.movieRoomId(resolvedRoomKey)

    private val watchPartyMessagesFlow = watchPartyRepository.observeMessages(
        roomId = watchPartyRoomId,
        isSignedIn = currentUserId.isNotBlank()
    ).catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        emit(emptyList())
    }

    private val viewCountsFlow = movieStatsRepository.observeAllViewCounts()
        .catch { error ->
            if (error is CancellationException) throw error
            emit(emptyMap())
        }

    private val interactionFlow = combine(
        favoritesFlow,
        ratingActionFlow,
        watchPartyMessagesFlow
    ) { favorites, ratingPair, watchPartyMessages ->
        Triple(favorites, ratingPair, watchPartyMessages)
    }

    val uiState: StateFlow<UiState<MovieDetailUiModel>> = combine(
        singleMovieFlow,
        liveMoviesFlow,
        ratingsFlow,
        interactionFlow,
        viewCountsFlow
    ) { directDoc, allLive, rawRatings, (favorites, ratingPair, watchPartyMessages), viewCounts ->
        val (isSubmittingRating, optimisticRating) = ratingPair
        val movie = directDoc
            ?: allLive.firstOrNull { it.id == publishedDocId }
            ?: allLive.firstOrNull { fallbackNumericId > 0 && it.stableNumericId == fallbackNumericId }

        if (movie == null) {
            UiState.Error("This movie is not currently available.")
        } else {
            val allStats = MovieRatingsRepository.aggregateRatings(rawRatings, currentUserId)
            val baseStats = allStats[movie.id] ?: MovieRatingStats()
            val stats = applyOptimisticRating(baseStats, optimisticRating)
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
                    relatedSeriesSummariesByMovieId = collapsedRelated.seriesSummariesByMovieId,
                    watchPartyMessages = watchPartyMessages,
                    isSubmittingRating = isSubmittingRating,
                    viewCount = viewCounts[movie.id] ?: 0L,
                    relatedViewCountsByMovieId = viewCounts
                )
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = UiState.Loading
    )

    fun postWatchPartyMessage(
        senderName: String,
        text: String,
        reaction: WatchPartyReaction
    ) {
        viewModelScope.launch {
            watchPartyRepository.postMessage(
                roomId = watchPartyRoomId,
                userId = currentUserId,
                senderName = senderName,
                reactionType = reaction,
                text = text
            ).onFailure { err ->
                _events.tryEmit(err.localizedMessage ?: "Unable to post message.")
            }
        }
    }

    fun cheerWatchPartyMessage(messageId: String) {
        viewModelScope.launch {
            watchPartyRepository.cheerMessage(
                roomId = watchPartyRoomId,
                messageId = messageId
            ).onFailure { err ->
                _events.tryEmit(err.localizedMessage ?: "Unable to cheer message.")
            }
        }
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
                    _events.tryEmit(err.localizedMessage ?: "Failed to update favorites")
                }
        }
    }

    fun submitRating(movieId: String, title: String, stars: Int) {
        if (_isSubmittingRating.value) return
        val clamped = stars.coerceIn(1, 5)
        viewModelScope.launch {
            _isSubmittingRating.value = true
            _optimisticUserRating.value = clamped
            try {
                movieRatingsRepository.submitRating(movieId, clamped)
                    .onSuccess {
                        _events.tryEmit("Rated \"$title\" $clamped ★")
                    }
                    .onFailure { err ->
                        _events.tryEmit(friendlyRatingError(err))
                    }
            } finally {
                _optimisticUserRating.value = null
                _isSubmittingRating.value = false
            }
        }
    }

    fun removeRating(movieId: String, title: String) {
        if (_isSubmittingRating.value) return
        viewModelScope.launch {
            _isSubmittingRating.value = true
            _optimisticUserRating.value = 0
            try {
                movieRatingsRepository.removeRating(movieId)
                    .onSuccess {
                        _events.tryEmit("Removed your rating for \"$title\"")
                    }
                    .onFailure { err ->
                        _events.tryEmit(friendlyRatingError(err))
                    }
            } finally {
                _optimisticUserRating.value = null
                _isSubmittingRating.value = false
            }
        }
    }

    private fun applyOptimisticRating(
        base: MovieRatingStats,
        optimistic: Int?
    ): MovieRatingStats {
        if (optimistic == null) return base
        val prev = base.userRating
        if (optimistic == 0) {
            if (prev == null) return base.copy(userRating = null)
            return if (base.ratingCount <= 1) {
                MovieRatingStats(averageRating = 0.0, ratingCount = 0, userRating = null)
            } else {
                val nextCount = base.ratingCount - 1
                val nextAvg = ((base.averageRating * base.ratingCount) - prev) / nextCount
                MovieRatingStats(averageRating = nextAvg, ratingCount = nextCount, userRating = null)
            }
        }
        val target = optimistic.coerceIn(1, 5)
        if (prev == target) return base
        return if (prev == null) {
            val nextCount = base.ratingCount + 1
            val nextAvg = ((base.averageRating * base.ratingCount) + target) / nextCount
            MovieRatingStats(averageRating = nextAvg, ratingCount = nextCount, userRating = target)
        } else {
            val count = base.ratingCount.coerceAtLeast(1)
            val nextAvg = ((base.averageRating * count) - prev + target) / count
            MovieRatingStats(averageRating = nextAvg, ratingCount = count, userRating = target)
        }
    }

    private fun friendlyRatingError(err: Throwable): String {
        val firestoreErr = generateSequence(err) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        return when (firestoreErr?.code) {
            FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                "Please sign in with your verified Google account to rate movies."
            FirebaseFirestoreException.Code.UNAVAILABLE ->
                "Unable to reach SilverScreen servers. Check your internet connection and try again."
            else -> err.localizedMessage ?: "Failed to save rating. Please try again."
        }
    }

    private companion object {
        const val TAG = "MovieDetailVM"
    }
}
