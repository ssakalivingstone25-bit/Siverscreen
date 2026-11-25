package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.repository.FootballRepository
import com.example.data.repository.LiveMatchChannelRepository
import com.example.model.FootballLeagueOption
import com.example.model.FootballMatch
import com.example.model.FootballStandingRow
import com.example.model.LiveMatchChannel
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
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

enum class FootballSubTab(val label: String) {
    MATCHES_AND_LIVE("Matches & Live"),
    STANDINGS("League Table")
}

data class FootballUiState(
    val selectedLeague: FootballLeagueOption = FootballLeagueOption.TOP_MATCHES,
    val selectedSubTab: FootballSubTab = FootballSubTab.MATCHES_AND_LIVE,
    val liveChannels: List<LiveMatchChannel> = emptyList(),
    val matches: List<FootballMatch> = emptyList(),
    val standings: List<FootballStandingRow> = emptyList(),
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val lastUpdatedMillis: Long = 0L,
    val errorMessage: String? = null
)

class FootballViewModel(
    private val footballRepository: FootballRepository,
    private val liveChannelRepository: LiveMatchChannelRepository
) : ViewModel() {

    private val _selectedLeague = MutableStateFlow(FootballLeagueOption.TOP_MATCHES)
    private val _selectedSubTab = MutableStateFlow(FootballSubTab.MATCHES_AND_LIVE)
    private val _matches = MutableStateFlow<List<FootballMatch>>(emptyList())
    private val _standings = MutableStateFlow<List<FootballStandingRow>>(emptyList())
    private val _isLoading = MutableStateFlow(true)
    private val _isRefreshing = MutableStateFlow(false)
    private val _lastUpdatedMillis = MutableStateFlow(0L)
    private val _errorMessage = MutableStateFlow<String?>(null)

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val events: SharedFlow<String> = _events.asSharedFlow()

    private var loadJob: Job? = null

    private val liveChannelsSafeFlow = liveChannelRepository.observeActiveChannels()
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            Log.w(TAG, "Live match channels fallback", firestoreError ?: error)
            emit(emptyList())
        }

    private val headerSelectionFlow = combine(
        _selectedLeague,
        _selectedSubTab
    ) { league, subTab -> league to subTab }

    private val statusFlow = combine(
        _isLoading,
        _isRefreshing,
        _lastUpdatedMillis,
        _errorMessage
    ) { loading, refreshing, updatedAt, err ->
        FootballStatusSnapshot(loading, refreshing, updatedAt, err)
    }

    private val feedDataFlow = combine(
        liveChannelsSafeFlow,
        _matches,
        _standings
    ) { channels, matches, standings ->
        Triple(channels, matches, standings)
    }

    val uiState: StateFlow<FootballUiState> = combine(
        headerSelectionFlow,
        feedDataFlow,
        statusFlow
    ) { selection, feedData, status ->
        val (league, subTab) = selection
        val (channels, matches, standings) = feedData
        FootballUiState(
            selectedLeague = league,
            selectedSubTab = subTab,
            liveChannels = channels,
            matches = matches,
            standings = standings,
            isLoading = status.isLoading && matches.isEmpty() && channels.isEmpty(),
            isRefreshing = status.isRefreshing,
            lastUpdatedMillis = status.lastUpdatedMillis,
            errorMessage = if (matches.isEmpty() && channels.isEmpty()) status.errorMessage else null
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = FootballUiState()
    )

    init {
        loadLeague(forceRefresh = false)
    }

    fun selectLeague(league: FootballLeagueOption) {
        if (_selectedLeague.value == league && _matches.value.isNotEmpty()) return
        _selectedLeague.value = league
        if (!league.supportsStandings && _selectedSubTab.value == FootballSubTab.STANDINGS) {
            _selectedSubTab.value = FootballSubTab.MATCHES_AND_LIVE
        }
        loadLeague(forceRefresh = false)
    }

    fun selectSubTab(subTab: FootballSubTab) {
        _selectedSubTab.value = subTab
    }

    fun refresh() {
        loadLeague(forceRefresh = true)
    }

    private fun loadLeague(forceRefresh: Boolean) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            val league = _selectedLeague.value
            if (_matches.value.isEmpty() || !forceRefresh) {
                _isLoading.value = true
            }
            if (forceRefresh) {
                _isRefreshing.value = true
            }
            _errorMessage.value = null

            footballRepository.getLeagueData(league = league, forceRefresh = forceRefresh)
                .onSuccess { snapshot ->
                    _matches.value = snapshot.matches
                    _standings.value = snapshot.standings
                    _lastUpdatedMillis.value = snapshot.fetchedAtMillis
                    _errorMessage.value = null
                    if (forceRefresh) {
                        _events.tryEmit("Updated ${league.label} match center")
                    }
                }
                .onFailure { err ->
                    val msg = err.localizedMessage
                        ?: "Could not load live match scores right now."
                    _errorMessage.value = msg
                    if (_matches.value.isNotEmpty()) {
                        _events.tryEmit("Showing cached scores — live refresh failed.")
                    }
                }

            _isLoading.value = false
            _isRefreshing.value = false
        }
    }

    private data class FootballStatusSnapshot(
        val isLoading: Boolean,
        val isRefreshing: Boolean,
        val lastUpdatedMillis: Long,
        val errorMessage: String?
    )

    private companion object {
        const val TAG = "FootballVM"
    }
}
