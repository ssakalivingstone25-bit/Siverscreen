package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.repository.LiveRadioRepository
import com.example.model.RadioCategory
import com.example.model.RadioStation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class RadioUiState(
    val stations: List<RadioStation> = emptyList(),
    val selectedCategory: RadioCategory = RadioCategory.ALL,
    val searchQuery: String = "",
    val isRefreshing: Boolean = false,
    val ugandaCount: Int = 0
)

class RadioViewModel(
    private val repository: LiveRadioRepository
) : ViewModel() {

    private val _allStations = MutableStateFlow(LiveRadioRepository.builtInStations())
    private val _selectedCategory = MutableStateFlow(RadioCategory.ALL)
    private val _searchQuery = MutableStateFlow("")
    private val _isRefreshing = MutableStateFlow(false)

    val uiState: StateFlow<RadioUiState> = combine(
        _allStations,
        _selectedCategory,
        _searchQuery,
        _isRefreshing
    ) { all, category, query, refreshing ->
        val trimmedQuery = query.trim().lowercase()
        val filtered = all.filter { station ->
            val matchesCategory = when (category) {
                RadioCategory.ALL -> true
                RadioCategory.UGANDA_FM -> station.isUgandan
                RadioCategory.MUSIC -> station.category == RadioCategory.MUSIC
                RadioCategory.TALK_NEWS -> station.category == RadioCategory.TALK_NEWS
            }
            val matchesQuery = trimmedQuery.isBlank() ||
                station.name.lowercase().contains(trimmedQuery) ||
                station.tagline.lowercase().contains(trimmedQuery) ||
                station.country.lowercase().contains(trimmedQuery) ||
                station.frequency.lowercase().contains(trimmedQuery)
            matchesCategory && matchesQuery
        }
        RadioUiState(
            stations = filtered.distinctBy { it.id },
            selectedCategory = category,
            searchQuery = query,
            isRefreshing = refreshing,
            ugandaCount = all.count { it.isUgandan }
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = RadioUiState(
            stations = LiveRadioRepository.builtInStations(),
            ugandaCount = LiveRadioRepository.builtInStations().count { it.isUgandan }
        )
    )

    private var hasSyncedDirectory = false

    fun ensureLoaded() {
        if (hasSyncedDirectory) return
        hasSyncedDirectory = true
        refresh(forceRefresh = false)
    }

    fun selectCategory(category: RadioCategory) {
        _selectedCategory.value = category
    }

    fun onSearchQueryChange(query: String) {
        _searchQuery.value = query
    }

    fun refresh(forceRefresh: Boolean = true) {
        if (_isRefreshing.value) return
        hasSyncedDirectory = true
        viewModelScope.launch {
            _isRefreshing.value = true
            runCatching {
                repository.getStations(forceRefresh = forceRefresh)
            }.onSuccess { stations ->
                if (stations.isNotEmpty()) {
                    _allStations.value = stations
                }
            }
            _isRefreshing.value = false
        }
    }
}
