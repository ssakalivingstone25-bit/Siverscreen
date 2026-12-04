package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.repository.ArchiveMediaRepository
import com.example.data.repository.AudiusRepository
import com.example.model.AudiusTrack
import com.example.model.MusicGenreFilter
import com.example.model.MusicSubTabMode
import com.example.model.MusicVideoItem
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class MusicUiState(
    val tracks: List<AudiusTrack> = emptyList(),
    val featuredTracks: List<AudiusTrack> = emptyList(),
    val musicVideos: List<MusicVideoItem> = emptyList(),
    val selectedSubTab: MusicSubTabMode = MusicSubTabMode.ALL,
    val selectedGenre: MusicGenreFilter = MusicGenreFilter.TRENDING,
    val searchQuery: String = "",
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val errorMessage: String? = null
)

class MusicViewModel(
    private val repository: AudiusRepository = AudiusRepository(),
    private val archiveRepository: ArchiveMediaRepository = ArchiveMediaRepository()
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

    fun selectSubTab(subTab: MusicSubTabMode) {
        if (_uiState.value.selectedSubTab == subTab) return
        _uiState.update { it.copy(selectedSubTab = subTab) }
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
                    isLoading = isInitial && current.tracks.isEmpty() && current.musicVideos.isEmpty(),
                    isRefreshing = isRefresh,
                    errorMessage = null
                )
            }

            val query = _uiState.value.searchQuery.trim()
            val genre = _uiState.value.selectedGenre

            coroutineScope {
                val audiusDeferred = async {
                    if (query.isNotBlank()) {
                        repository.searchTracks(query = query)
                    } else {
                        repository.fetchTrendingTracks(genreParam = genre.audiusGenreParam)
                    }
                }
                val archiveAudioDeferred = async {
                    runCatching {
                        if (query.isNotBlank()) {
                            archiveRepository.searchAudioTracks(query = query)
                        } else {
                            archiveRepository.fetchAudioByGenre(genre = genre)
                        }
                    }.getOrDefault(emptyList())
                }
                val archiveVideosDeferred = async {
                    runCatching {
                        val videoQuery = when {
                            query.isNotBlank() -> query
                            genre == MusicGenreFilter.COUNTRY -> "country music"
                            genre == MusicGenreFilter.GOSPEL -> "gospel music"
                            genre == MusicGenreFilter.REGGAE -> "reggae"
                            genre == MusicGenreFilter.AFROBEATS -> "afrobeat"
                            else -> ""
                        }
                        archiveRepository.fetchMusicVideos(query = videoQuery)
                    }.getOrDefault(emptyList())
                }

                val audiusResult = audiusDeferred.await()
                val archiveTracks = archiveAudioDeferred.await()
                val archiveVideos = archiveVideosDeferred.await()
                val audiusTracks = audiusResult.getOrDefault(emptyList())

                val mergedTracks = when {
                    query.isNotBlank() -> (archiveTracks + audiusTracks).distinctBy { it.id }
                    genre == MusicGenreFilter.COUNTRY ||
                        genre == MusicGenreFilter.GOSPEL ||
                        genre == MusicGenreFilter.REGGAE ->
                        (archiveTracks + audiusTracks).distinctBy { it.id }
                    else -> interleaveTracks(audiusTracks, archiveTracks).distinctBy { it.id }
                }

                val failureMsg = if (mergedTracks.isEmpty() && archiveVideos.isEmpty()) {
                    audiusResult.exceptionOrNull()?.localizedMessage
                        ?: "Unable to connect to music feed. Check internet and tap Retry."
                } else {
                    null
                }

                _uiState.update { state ->
                    state.copy(
                        tracks = mergedTracks,
                        featuredTracks = mergedTracks.take(5),
                        musicVideos = archiveVideos,
                        isLoading = false,
                        isRefreshing = false,
                        errorMessage = failureMsg
                    )
                }
            }
        }
    }

    private fun interleaveTracks(
        primary: List<AudiusTrack>,
        secondary: List<AudiusTrack>
    ): List<AudiusTrack> {
        if (primary.isEmpty()) return secondary
        if (secondary.isEmpty()) return primary
        val result = ArrayList<AudiusTrack>(primary.size + secondary.size)
        val maxSize = maxOf(primary.size, secondary.size)
        for (i in 0 until maxSize) {
            if (i < primary.size) result.add(primary[i])
            if (i < secondary.size) result.add(secondary[i])
        }
        return result
    }
}
