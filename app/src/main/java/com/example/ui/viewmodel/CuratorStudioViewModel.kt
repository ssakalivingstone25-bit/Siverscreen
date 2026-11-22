package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.repository.MovieRepository
import com.example.data.repository.PublishedMovieRepository
import com.example.model.GenreItem
import com.example.model.MovieSummary
import com.example.model.PublishedMovie
import com.example.model.SearchFilterState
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

data class CuratorStudioUiModel(
    val studioMovies: List<PublishedMovie> = emptyList(),
    val genres: List<GenreItem> = emptyList(),
    val tmdbLookupQuery: String = "",
    val tmdbLookupResults: List<MovieSummary> = emptyList(),
    val isSearchingTmdb: Boolean = false,
    val isSaving: Boolean = false
)

class CuratorStudioViewModel(
    private val publishedMovieRepository: PublishedMovieRepository,
    private val movieRepository: MovieRepository,
    private val publisherId: String
) : ViewModel() {

    private val tmdbQuery = MutableStateFlow("")
    private val tmdbResults = MutableStateFlow<List<MovieSummary>>(emptyList())
    private val genresState = MutableStateFlow<List<GenreItem>>(emptyList())
    private val isSearchingTmdb = MutableStateFlow(false)
    private val isSaving = MutableStateFlow(false)

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val events: SharedFlow<String> = _events.asSharedFlow()

    private val studioMoviesSafeFlow = publishedMovieRepository.observeStudioMovies(publisherId)
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            Log.w(TAG, "Studio movies observer fallback", firestoreError ?: error)
            emit(emptyList())
        }

    val uiState: StateFlow<CuratorStudioUiModel> = combine(
        studioMoviesSafeFlow,
        genresState,
        tmdbQuery,
        tmdbResults,
        isSearchingTmdb,
        isSaving
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        CuratorStudioUiModel(
            studioMovies = values[0] as List<PublishedMovie>,
            genres = values[1] as List<GenreItem>,
            tmdbLookupQuery = values[2] as String,
            tmdbLookupResults = values[3] as List<MovieSummary>,
            isSearchingTmdb = values[4] as Boolean,
            isSaving = values[5] as Boolean
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = CuratorStudioUiModel()
    )

    init {
        viewModelScope.launch {
            runCatching { movieRepository.getGenres() }
                .onSuccess { genresState.value = it }
        }
    }

    fun onTmdbQueryChange(query: String) {
        tmdbQuery.value = query
    }

    fun searchTmdbCatalog() {
        val q = tmdbQuery.value.trim()
        if (q.length < 2) {
            tmdbResults.value = emptyList()
            return
        }
        viewModelScope.launch {
            isSearchingTmdb.value = true
            try {
                val results = movieRepository.searchAndFilter(
                    filter = SearchFilterState(query = q),
                    vjPickMovieIds = emptySet()
                )
                tmdbResults.value = results.take(8)
                if (results.isEmpty()) {
                    _events.tryEmit("No TMDb matches for \"$q\". You can still enter details manually.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val (msg, _) = movieRepository.mapErrorMessage(e)
                _events.tryEmit(msg)
            } finally {
                isSearchingTmdb.value = false
            }
        }
    }

    fun clearTmdbSearch() {
        tmdbQuery.value = ""
        tmdbResults.value = emptyList()
    }

    fun saveMovie(
        existingId: String?,
        title: String,
        overview: String,
        streamUrl: String,
        posterUrl: String,
        backdropUrl: String,
        releaseYear: String,
        runtimeMinutes: Int,
        genreIds: List<Int>,
        vjName: String,
        vjNote: String,
        tmdbId: Int,
        isPublished: Boolean,
        onSaved: () -> Unit
    ) {
        if (title.isBlank()) {
            _events.tryEmit("Please enter a movie title.")
            return
        }
        val cleanStream = streamUrl.trim()
        if (!cleanStream.startsWith("https://")) {
            _events.tryEmit("Stream URL must start with https:// (e.g. direct .mp4 or .m3u8 link).")
            return
        }
        viewModelScope.launch {
            isSaving.value = true
            val result = publishedMovieRepository.saveMovie(
                existingId = existingId,
                publisherId = publisherId,
                title = title,
                overview = overview,
                streamUrl = cleanStream,
                posterUrl = posterUrl,
                backdropUrl = backdropUrl,
                releaseYear = releaseYear,
                runtimeMinutes = runtimeMinutes,
                genreIds = genreIds,
                vjName = vjName,
                vjNote = vjNote,
                tmdbId = tmdbId,
                isPublished = isPublished
            )
            isSaving.value = false
            result.onSuccess {
                _events.tryEmit(
                    if (isPublished) "Published \"$title\" — now live for users!"
                    else "Saved \"$title\" as draft"
                )
                onSaved()
            }.onFailure { err ->
                _events.tryEmit(err.localizedMessage ?: "Failed to save movie")
            }
        }
    }

    fun togglePublished(movie: PublishedMovie) {
        viewModelScope.launch {
            val next = !movie.isPublished
            publishedMovieRepository.togglePublished(movie.id, next)
                .onSuccess {
                    _events.tryEmit(
                        if (next) "${movie.title} is now Live for viewers"
                        else "${movie.title} moved to Drafts"
                    )
                }
                .onFailure { err ->
                    _events.tryEmit(err.localizedMessage ?: "Failed to update visibility")
                }
        }
    }

    fun deleteMovie(movie: PublishedMovie) {
        viewModelScope.launch {
            publishedMovieRepository.deleteMovie(movie.id)
                .onSuccess { _events.tryEmit("Deleted ${movie.title}") }
                .onFailure { err -> _events.tryEmit(err.localizedMessage ?: "Failed to delete movie") }
        }
    }

    private companion object {
        const val TAG = "CuratorStudioVM"
    }
}
