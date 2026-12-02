package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.repository.AudiusRepository
import com.example.model.AudiusTrack
import com.example.model.MusicGenreFilter
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class MusicUiState(
    val tracks: List<AudiusTrack> = emptyList(),
    val featuredTracks: List<AudiusTrack> = emptyList(),
    val selectedGenre: MusicGenreFilter = MusicGenreFilter.TRENDING,
    val searchQuery: String = "",
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val errorMessage: String? = null
)

class MusicViewModel(
    private val repository: AudiusRepository = AudiusRepository()
) : ViewModel() {

    private val _uiState = MutableStateFlow(MusicUiState())
    val uiState: StateFlow<MusicUiState> = _uiState.asStateFlow()

    private var hasInitialized = false
    private var fetchJob: Job? = null
    private var searchDebounceJob: Job? = null

    fun ensureLoaded() {
        if (!hasInitialized) {
            hasInitialized = true
            loadTracks(isInitial = true, isRefresh = false)
        }
    }

    fun selectGenre(genre: MusicGenreFilter) {
        if (_uiState.value.selectedGenre == genre && _uiState.value.tracks.isNotEmpty()) return
        searchDebounceJob?.cancel()
        _uiState.update {
            it.copy(
                selectedGenre = genre,
                searchQuery = "",
                errorMessage = null
            )
        }
        hasInitialized = true
        loadTracks(isInitial = _uiState.value.tracks.isEmpty(), isRefresh = false)
    }

    fun onSearchQueryChange(query: String) {
        _uiState.update { it.copy(searchQuery = query, errorMessage = null) }
        searchDebounceJob?.cancel()
        searchDebounceJob = viewModelScope.launch {
            delay(350L)
            hasInitialized = true
            loadTracks(isInitial = _uiState.value.tracks.isEmpty(), isRefresh = false)
        }
    }

    fun refresh() {
        hasInitialized = true
        loadTracks(isInitial = false, isRefresh = true)
    }

    fun retry() {
        hasInitialized = true
        loadTracks(isInitial = true, isRefresh = false)
    }

    private fun loadTracks(isInitial: Boolean, isRefresh: Boolean) {
        fetchJob?.cancel()
        fetchJob = viewModelScope.launch {
            val current = _uiState.value
            _uiState.update {
                it.copy(
                    isLoading = isInitial && current.tracks.isEmpty(),
                    isRefreshing = isRefresh,
                    errorMessage = null
                )
            }

            val query = _uiState.value.searchQuery.trim()
            val genre = _uiState.value.selectedGenre
            val result = if (query.isNotBlank()) {
                repository.searchTracks(query = query)
            } else {
                repository.fetchTrendingTracks(genreParam = genre.audiusGenreParam)
            }

            result.onSuccess { fetched ->
                _uiState.update { state ->
                    state.copy(
                        tracks = fetched,
                        featuredTracks = fetched.take(5),
                        isLoading = false,
                        isRefreshing = false,
                        errorMessage = null
                    )
                }
            }.onFailure { err ->
                _uiState.update { state ->
                    state.copy(
                        isLoading = false,
                        isRefreshing = false,
                        errorMessage = err.localizedMessage ?: "Unable to connect to Audius music feed."
                    )
                }
            }
        }
    }
}
