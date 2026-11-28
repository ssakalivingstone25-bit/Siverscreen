package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.OriginalBookmarksStore
import com.example.data.repository.UntranslatedCinemaRepository
import com.example.model.OriginalCinemaCategory
import com.example.model.OriginalCinemaFilm
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class OriginalCinemaUiState(
    val selectedCategory: OriginalCinemaCategory = OriginalCinemaCategory.FEATURED,
    val searchQuery: String = "",
    val films: List<OriginalCinemaFilm> = emptyList(),
    val bookmarkedIds: Set<String> = emptySet(),
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val errorMessage: String? = null
)

class OriginalCinemaViewModel(
    private val repository: UntranslatedCinemaRepository,
    private val bookmarksStore: OriginalBookmarksStore
) : ViewModel() {

    private val _selectedCategory = MutableStateFlow(OriginalCinemaCategory.FEATURED)
    private val _searchQuery = MutableStateFlow("")
    private val _films = MutableStateFlow<List<OriginalCinemaFilm>>(emptyList())
    private val _isLoading = MutableStateFlow(true)
    private val _isRefreshing = MutableStateFlow(false)
    private val _errorMessage = MutableStateFlow<String?>(null)

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val events: SharedFlow<String> = _events.asSharedFlow()

    private var fetchJob: Job? = null
    private var hasInitialized = false

    private val filterSnapshotFlow = combine(
        _selectedCategory,
        _searchQuery
    ) { cat, query -> cat to query }

    private val statusFlow = combine(
        _isLoading,
        _isRefreshing,
        _errorMessage
    ) { loading, refreshing, error -> Triple(loading, refreshing, error) }

    val uiState: StateFlow<OriginalCinemaUiState> = combine(
        filterSnapshotFlow,
        _films,
        bookmarksStore.bookmarks,
        statusFlow
    ) { filter, films, bookmarks, status ->
        val (category, query) = filter
        val (loading, refreshing, error) = status
        val bookmarkedIds = bookmarks.map { it.id }.toSet()
        OriginalCinemaUiState(
            selectedCategory = category,
            searchQuery = query,
            films = films,
            bookmarkedIds = bookmarkedIds,
            isLoading = loading && films.isEmpty(),
            isRefreshing = refreshing,
            errorMessage = if (films.isEmpty()) error else null
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = OriginalCinemaUiState()
    )

    fun ensureLoaded() {
        if (hasInitialized && _films.value.isNotEmpty()) return
        hasInitialized = true
        loadCatalog(forceRefresh = false)
    }

    fun selectCategory(category: OriginalCinemaCategory) {
        if (_selectedCategory.value == category && _films.value.isNotEmpty() && _searchQuery.value.isBlank()) {
            return
        }
        hasInitialized = true
        _selectedCategory.value = category
        _searchQuery.value = ""
        loadCatalog(forceRefresh = false)
    }

    fun onSearchQueryChange(query: String) {
        _searchQuery.value = query
        fetchJob?.cancel()
        fetchJob = viewModelScope.launch {
            delay(420L)
            loadCatalogInternal(forceRefresh = false)
        }
    }

    fun refresh() {
        loadCatalog(forceRefresh = true)
    }

    fun toggleBookmark(film: OriginalCinemaFilm) {
        val added = bookmarksStore.toggleBookmark(film)
        _events.tryEmit(
            if (added) "Saved \"${film.title}\" to Original Bookmarks"
            else "Removed \"${film.title}\" from Original Bookmarks"
        )
    }

    private fun loadCatalog(forceRefresh: Boolean) {
        fetchJob?.cancel()
        fetchJob = viewModelScope.launch {
            loadCatalogInternal(forceRefresh = forceRefresh)
        }
    }

    private suspend fun loadCatalogInternal(forceRefresh: Boolean) {
        val category = _selectedCategory.value
        val query = _searchQuery.value
        if (_films.value.isEmpty() || !forceRefresh) {
            _isLoading.value = true
        }
        if (forceRefresh) {
            _isRefreshing.value = true
        }
        _errorMessage.value = null

        repository.getCatalog(
            category = category,
            searchQuery = query,
            forceRefresh = forceRefresh
        ).onSuccess { list ->
            _films.value = list.distinctBy { it.id }
            _errorMessage.value = null
            if (forceRefresh && list.isNotEmpty()) {
                _events.tryEmit("Refreshed ${list.size} Original Cinema titles")
            }
        }.onFailure { err ->
            val msg = err.localizedMessage
                ?: "Unable to load Original Cinema right now. Check your connection and retry."
            _errorMessage.value = msg
            if (_films.value.isNotEmpty()) {
                _events.tryEmit("Showing cached movies — refresh failed.")
            }
        }

        _isLoading.value = false
        _isRefreshing.value = false
    }
}
