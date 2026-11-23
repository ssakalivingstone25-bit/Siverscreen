package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.remote.StreamCheckState
import com.example.data.remote.StreamUrlValidator
import com.example.data.repository.PublishedMovieRepository
import com.example.model.GenreCatalog
import com.example.model.GenreItem
import com.example.model.PublishedMovie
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
    val genres: List<GenreItem> = GenreCatalog.allGenres,
    val isSaving: Boolean = false,
    val streamCheckState: StreamCheckState = StreamCheckState.Idle
)

class CuratorStudioViewModel(
    private val publishedMovieRepository: PublishedMovieRepository,
    private val publisherId: String
) : ViewModel() {

    private val isSaving = MutableStateFlow(false)
    private val streamCheckState = MutableStateFlow<StreamCheckState>(StreamCheckState.Idle)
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
        isSaving,
        streamCheckState
    ) { movies, saving, checkState ->
        CuratorStudioUiModel(
            studioMovies = movies,
            genres = GenreCatalog.allGenres,
            isSaving = saving,
            streamCheckState = checkState
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = CuratorStudioUiModel()
    )

    fun verifyStreamUrl(url: String) {
        if (url.isBlank()) {
            streamCheckState.value = StreamCheckState.Failed("Enter a stream URL first.")
            return
        }
        viewModelScope.launch {
            streamCheckState.value = StreamCheckState.Checking
            streamCheckState.value = StreamUrlValidator.verifyRemoteStream(url)
        }
    }

    fun resetStreamCheck() {
        streamCheckState.value = StreamCheckState.Idle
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
        isPublished: Boolean,
        onSaved: () -> Unit
    ) {
        if (title.isBlank()) {
            _events.tryEmit("Please enter a movie title.")
            return
        }
        val cleanStream = streamUrl.trim()
        val analysis = StreamUrlValidator.analyzeUrl(cleanStream)
        if (analysis.isBlockingError) {
            _events.tryEmit(analysis.message)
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
                tmdbId = 0,
                isPublished = isPublished
            )
            isSaving.value = false
            result.onSuccess {
                streamCheckState.value = StreamCheckState.Idle
                _events.tryEmit(
                    if (isPublished) "Published \"$title\" — now live for viewers!"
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
