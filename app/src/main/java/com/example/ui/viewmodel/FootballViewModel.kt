package com.example.ui.viewmodel

import android.content.Context
import android.os.Build
import android.os.PowerManager
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.repository.FootballHighlightsParser
import com.example.data.repository.FootballHighlightsRepository
import com.example.data.repository.FootballRepository
import com.example.data.repository.LiveMatchChannelRepository
import com.example.data.repository.WatchPartyRepository
import com.example.model.FootballHighlight
import com.example.model.FootballLeagueOption
import com.example.model.FootballMatch
import com.example.model.FootballMatchDetailHelpers
import com.example.model.FootballMatchSummary
import com.example.model.FootballStandingRow
import com.example.model.HighlightFilter
import com.example.model.LiveMatchChannel
import com.example.model.MatchDetailTab
import com.example.model.MatchDetailUiState
import com.example.model.MatchStatusPhase
import com.example.model.WatchPartyMessage
import com.example.model.WatchPartyReaction
import com.example.notifications.FootballLiveGoalService
import com.example.notifications.FootballMatchReminderScheduler
import com.example.notifications.FootballMatchReminderStore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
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
import kotlinx.coroutines.withContext

enum class FootballSubTab(val label: String) {
    MATCHES_AND_LIVE("Matches & Live"),
    HIGHLIGHTS("Highlights"),
    STANDINGS("League Table")
}

data class FootballUiState(
    val selectedLeague: FootballLeagueOption = FootballLeagueOption.TOP_MATCHES,
    val selectedSubTab: FootballSubTab = FootballSubTab.MATCHES_AND_LIVE,
    val liveChannels: List<LiveMatchChannel> = emptyList(),
    val matches: List<FootballMatch> = emptyList(),
    val standings: List<FootballStandingRow> = emptyList(),
    val highlights: List<FootballHighlight> = emptyList(),
    val selectedHighlightFilter: HighlightFilter = HighlightFilter.ALL,
    val isLoadingHighlights: Boolean = false,
    val highlightsError: String? = null,
    val autoMatchAlertsEnabled: Boolean = true,
    val autoAlertLeagueCodes: Set<String> = FootballMatchReminderStore.DEFAULT_AUTO_LEAGUE_CODES,
    val goalSoundEnabled: Boolean = true,
    val goalVibrationEnabled: Boolean = true,
    val inAppGoalPopupEnabled: Boolean = true,
    val isIgnoringBatteryOptimizations: Boolean = false,
    val activeReminderMatchKeys: Set<String> = emptySet(),
    val armedOfflineReminderCount: Int = 0,
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val lastUpdatedMillis: Long = 0L,
    val errorMessage: String? = null
)

class FootballViewModel(
    private val footballRepository: FootballRepository,
    private val liveChannelRepository: LiveMatchChannelRepository,
    private val highlightsRepository: FootballHighlightsRepository = FootballHighlightsRepository(),
    private val watchPartyRepository: WatchPartyRepository = WatchPartyRepository(null),
    appContext: Context? = null
) : ViewModel() {

    private val appCtx = appContext?.applicationContext
    private val reminderStore = appCtx?.let { FootballMatchReminderStore(it) }

    private val _selectedLeague = MutableStateFlow(FootballLeagueOption.TOP_MATCHES)
    private val _selectedSubTab = MutableStateFlow(FootballSubTab.MATCHES_AND_LIVE)
    private val _matches = MutableStateFlow<List<FootballMatch>>(emptyList())
    private val _standings = MutableStateFlow<List<FootballStandingRow>>(emptyList())
    private val _allHighlights = MutableStateFlow<List<FootballHighlight>>(emptyList())
    private val _selectedHighlightFilter = MutableStateFlow(HighlightFilter.ALL)
    private val _isLoadingHighlights = MutableStateFlow(false)
    private val _highlightsError = MutableStateFlow<String?>(null)
    private val _autoMatchAlertsEnabled = MutableStateFlow(
        reminderStore?.isAutoLeagueAlertsEnabled() ?: true
    )
    private val _autoAlertLeagueCodes = MutableStateFlow(
        reminderStore?.getAutoAlertLeagueCodes() ?: FootballMatchReminderStore.DEFAULT_AUTO_LEAGUE_CODES
    )
    private val _goalSoundEnabled = MutableStateFlow(
        reminderStore?.isGoalSoundEnabled() ?: true
    )
    private val _goalVibrationEnabled = MutableStateFlow(
        reminderStore?.isGoalVibrationEnabled() ?: true
    )
    private val _inAppGoalPopupEnabled = MutableStateFlow(
        reminderStore?.isInAppGoalPopupEnabled() ?: true
    )
    private val _isIgnoringBatteryOptimizations = MutableStateFlow(
        checkBatteryUnrestricted(appCtx)
    )
    private val _activeReminderKeys = MutableStateFlow<Set<String>>(emptySet())
    private val _armedOfflineCount = MutableStateFlow(0)
    private val _isLoading = MutableStateFlow(true)
    private val _isRefreshing = MutableStateFlow(false)
    private val _lastUpdatedMillis = MutableStateFlow(0L)
    private val _errorMessage = MutableStateFlow<String?>(null)

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val events: SharedFlow<String> = _events.asSharedFlow()

    private val _matchDetailState = MutableStateFlow(MatchDetailUiState())
    val matchDetailState: StateFlow<MatchDetailUiState> = _matchDetailState.asStateFlow()

    private var loadJob: Job? = null
    private var highlightsJob: Job? = null
    private var matchDetailJob: Job? = null
    private var watchPartyJob: Job? = null
    private var liveTickerJob: Job? = null
    private var isWatchPartySignedIn: Boolean = false
    private var hasInitialized = false
    private var hasLoadedHighlights = false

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

    private val radarPrefsFlow = combine(
        _autoAlertLeagueCodes,
        _goalSoundEnabled,
        _goalVibrationEnabled,
        _inAppGoalPopupEnabled,
        _isIgnoringBatteryOptimizations
    ) { leagueCodes, sound, vibration, inAppPopup, unrestricted ->
        GoalRadarPrefsSnapshot(
            leagueCodes = leagueCodes,
            soundEnabled = sound,
            vibrationEnabled = vibration,
            inAppPopupEnabled = inAppPopup,
            isBatteryUnrestricted = unrestricted
        )
    }

    private val reminderStateFlow = combine(
        _autoMatchAlertsEnabled,
        _activeReminderKeys,
        _armedOfflineCount,
        radarPrefsFlow
    ) { autoEnabled, keys, armedCount, radarPrefs ->
        ReminderStateSnapshot(
            autoEnabled = autoEnabled,
            activeKeys = keys,
            armedCount = armedCount,
            radarPrefs = radarPrefs
        )
    }

    private val statusFlow = combine(
        _isLoading,
        _isRefreshing,
        _lastUpdatedMillis,
        _errorMessage
    ) { loading, refreshing, updatedAt, err ->
        FootballStatusSnapshot(loading, refreshing, updatedAt, err)
    }

    private val highlightsFeedFlow = combine(
        _allHighlights,
        _selectedHighlightFilter,
        _isLoadingHighlights,
        _highlightsError
    ) { allHighlights, filter, loadingHighlights, errHighlights ->
        val filtered = allHighlights
            .filter { FootballHighlightsParser.matchesFilter(it, filter) }
            .distinctBy { it.id }
        HighlightsSnapshot(
            highlights = filtered,
            filter = filter,
            isLoading = loadingHighlights,
            error = errHighlights
        )
    }

    private val feedDataFlow = combine(
        liveChannelsSafeFlow,
        _matches,
        _standings,
        highlightsFeedFlow
    ) { channels, matches, standings, highlightsSnapshot ->
        FootballFeedSnapshot(
            channels = channels.distinctBy { it.id },
            matches = matches.distinctBy { "${it.leagueCode}_${it.id}" },
            standings = standings,
            highlightsSnapshot = highlightsSnapshot
        )
    }

    val uiState: StateFlow<FootballUiState> = combine(
        headerSelectionFlow,
        feedDataFlow,
        reminderStateFlow,
        statusFlow
    ) { selection, feedData, reminderState, status ->
        val (league, subTab) = selection
        val hSnap = feedData.highlightsSnapshot
        FootballUiState(
            selectedLeague = league,
            selectedSubTab = subTab,
            liveChannels = feedData.channels,
            matches = feedData.matches,
            standings = feedData.standings,
            highlights = hSnap.highlights,
            selectedHighlightFilter = hSnap.filter,
            isLoadingHighlights = hSnap.isLoading && hSnap.highlights.isEmpty(),
            highlightsError = if (hSnap.highlights.isEmpty()) hSnap.error else null,
            autoMatchAlertsEnabled = reminderState.autoEnabled,
            autoAlertLeagueCodes = reminderState.radarPrefs.leagueCodes,
            goalSoundEnabled = reminderState.radarPrefs.soundEnabled,
            goalVibrationEnabled = reminderState.radarPrefs.vibrationEnabled,
            inAppGoalPopupEnabled = reminderState.radarPrefs.inAppPopupEnabled,
            isIgnoringBatteryOptimizations = reminderState.radarPrefs.isBatteryUnrestricted,
            activeReminderMatchKeys = reminderState.activeKeys,
            armedOfflineReminderCount = reminderState.armedCount,
            isLoading = status.isLoading && feedData.matches.isEmpty() && feedData.channels.isEmpty(),
            isRefreshing = status.isRefreshing,
            lastUpdatedMillis = status.lastUpdatedMillis,
            errorMessage = if (feedData.matches.isEmpty() && feedData.channels.isEmpty()) status.errorMessage else null
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = FootballUiState()
    )

    fun ensureLoaded() {
        if (hasInitialized) return
        hasInitialized = true
        loadLeague(forceRefresh = false)
        syncPriorityCompetitionsInBackground()
        startRealTimeGoalTicker()
    }

    fun ensureLiveMonitorRunning() {
        startRealTimeGoalTicker()
        val ctx = appCtx ?: return
        viewModelScope.launch(Dispatchers.IO) {
            FootballMatchReminderScheduler.pollActiveLeaguesForGoals(ctx, footballRepository)
            refreshReminderSnapshot()
            FootballLiveGoalService.startIfNeeded(ctx)
        }
    }

    fun ensureHighlightsLoaded() {
        if (hasLoadedHighlights && _allHighlights.value.isNotEmpty()) return
        hasLoadedHighlights = true
        loadHighlights(forceRefresh = false)
    }

    fun selectLeague(league: FootballLeagueOption) {
        if (_selectedLeague.value == league && _matches.value.isNotEmpty()) return
        hasInitialized = true
        _selectedLeague.value = league
        if (!league.supportsStandings && _selectedSubTab.value == FootballSubTab.STANDINGS) {
            _selectedSubTab.value = FootballSubTab.MATCHES_AND_LIVE
        }
        loadLeague(forceRefresh = false)
    }

    fun selectLeagueByCode(leagueCode: String, targetMatchId: String = "") {
        val target = FootballLeagueOption.entries.firstOrNull {
            it.apiCode.equals(leagueCode, ignoreCase = true)
        } ?: FootballLeagueOption.TOP_MATCHES
        hasInitialized = true
        _selectedLeague.value = target
        _selectedSubTab.value = FootballSubTab.MATCHES_AND_LIVE
        loadLeague(forceRefresh = true, openMatchIdOnLoad = targetMatchId)
    }

    fun selectSubTab(subTab: FootballSubTab) {
        _selectedSubTab.value = subTab
        if (subTab == FootballSubTab.HIGHLIGHTS) {
            ensureHighlightsLoaded()
        }
    }

    fun selectHighlightFilter(filter: HighlightFilter) {
        _selectedHighlightFilter.value = filter
    }

    fun refreshHighlights() {
        hasLoadedHighlights = true
        loadHighlights(forceRefresh = true)
    }

    fun openMatchDetail(match: FootballMatch) {
        val initialTab = FootballMatchDetailHelpers.resolveInitialDetailTab(match)
        val cachedPool = _allHighlights.value.ifEmpty { FootballHighlightsRepository.SEED_HIGHLIGHTS }
        val (matchedHighlights, exactMatch) = FootballMatchDetailHelpers.matchHighlightsForFixture(
            match = match,
            allHighlights = cachedPool
        )
        val initialSummary = FootballMatchSummary(
            match = match,
            standings = if (!match.leagueCode.equals("all", ignoreCase = true)) _standings.value else emptyList(),
            relatedHighlights = matchedHighlights,
            isExactHighlightMatch = exactMatch
        )
        _matchDetailState.value = MatchDetailUiState(
            match = match,
            summary = initialSummary,
            selectedTab = initialTab,
            watchPartyMessages = emptyList(),
            isLoading = true,
            isRefreshing = false,
            errorMessage = null
        )
        if (match.phase == MatchStatusPhase.FINISHED) {
            ensureHighlightsLoaded()
        }
        startWatchPartyObserver(match)
        loadMatchDetailInternal(match = match, forceRefresh = false)
    }

    fun updateWatchPartySignedInState(isSignedIn: Boolean) {
        if (isWatchPartySignedIn == isSignedIn) return
        isWatchPartySignedIn = isSignedIn
        val active = _matchDetailState.value.match
        if (active != null) {
            startWatchPartyObserver(active)
        } else if (!isSignedIn) {
            watchPartyJob?.cancel()
            _matchDetailState.value = _matchDetailState.value.copy(watchPartyMessages = emptyList())
        }
    }

    fun postMatchWatchPartyMessage(
        userId: String,
        senderName: String,
        text: String,
        reaction: WatchPartyReaction
    ) {
        val activeMatch = _matchDetailState.value.summary?.match ?: _matchDetailState.value.match ?: return
        val roomId = WatchPartyMessage.matchRoomId(FootballMatchReminderStore.stableMatchKey(activeMatch))
        viewModelScope.launch {
            watchPartyRepository.postMessage(
                roomId = roomId,
                userId = userId,
                senderName = senderName,
                reactionType = reaction,
                text = text
            ).onFailure { err ->
                _events.tryEmit(err.localizedMessage ?: "Unable to post Watch Party message.")
            }
        }
    }

    fun cheerMatchWatchPartyMessage(messageId: String) {
        val activeMatch = _matchDetailState.value.summary?.match ?: _matchDetailState.value.match ?: return
        val roomId = WatchPartyMessage.matchRoomId(FootballMatchReminderStore.stableMatchKey(activeMatch))
        viewModelScope.launch {
            watchPartyRepository.cheerMessage(roomId = roomId, messageId = messageId)
                .onFailure { err ->
                    _events.tryEmit(err.localizedMessage ?: "Unable to send cheer.")
                }
        }
    }

    private fun startWatchPartyObserver(match: FootballMatch) {
        watchPartyJob?.cancel()
        if (!isWatchPartySignedIn) {
            _matchDetailState.value = _matchDetailState.value.copy(watchPartyMessages = emptyList())
            return
        }
        val roomId = WatchPartyMessage.matchRoomId(FootballMatchReminderStore.stableMatchKey(match))
        watchPartyJob = viewModelScope.launch {
            watchPartyRepository.observeMessages(roomId = roomId, isSignedIn = true)
                .catch { emit(emptyList()) }
                .collect { msgs ->
                    _matchDetailState.value = _matchDetailState.value.copy(watchPartyMessages = msgs)
                }
        }
    }

    fun refreshMatchDetail() {
        val currentMatch = _matchDetailState.value.match ?: return
        if (currentMatch.phase == MatchStatusPhase.FINISHED) {
            loadHighlights(forceRefresh = true)
        }
        loadMatchDetailInternal(match = currentMatch, forceRefresh = true)
    }

    fun selectMatchDetailTab(tab: MatchDetailTab) {
        val current = _matchDetailState.value
        val activeMatch = current.match ?: return
        val allowed = FootballMatchDetailHelpers.visibleTabsForMatch(activeMatch)
        if (tab in allowed) {
            _matchDetailState.value = current.copy(selectedTab = tab)
        }
    }

    fun closeMatchDetail() {
        matchDetailJob?.cancel()
        watchPartyJob?.cancel()
        _matchDetailState.value = MatchDetailUiState()
    }

    private fun loadMatchDetailInternal(match: FootballMatch, forceRefresh: Boolean) {
        matchDetailJob?.cancel()
        matchDetailJob = viewModelScope.launch {
            _matchDetailState.value = _matchDetailState.value.copy(
                isLoading = !forceRefresh && _matchDetailState.value.summary == null,
                isRefreshing = forceRefresh,
                errorMessage = null
            )
            footballRepository.getMatchSummary(
                match = match,
                cachedStandings = _standings.value,
                forceRefresh = forceRefresh
            ).onSuccess { parsed ->
                val highlightPool = _allHighlights.value.ifEmpty { FootballHighlightsRepository.SEED_HIGHLIGHTS }
                val (matched, exact) = FootballMatchDetailHelpers.matchHighlightsForFixture(
                    match = parsed.match,
                    allHighlights = highlightPool
                )
                val enriched = parsed.copy(
                    relatedHighlights = matched,
                    isExactHighlightMatch = exact
                )
                val current = _matchDetailState.value
                val validTabs = FootballMatchDetailHelpers.visibleTabsForMatch(parsed.match)
                val resolvedTab = if (current.selectedTab in validTabs) {
                    current.selectedTab
                } else {
                    FootballMatchDetailHelpers.resolveInitialDetailTab(parsed.match)
                }
                _matchDetailState.value = current.copy(
                    match = parsed.match,
                    summary = enriched,
                    selectedTab = resolvedTab,
                    isLoading = false,
                    isRefreshing = false,
                    errorMessage = null
                )
            }.onFailure { err ->
                val current = _matchDetailState.value
                _matchDetailState.value = current.copy(
                    isLoading = false,
                    isRefreshing = false,
                    errorMessage = err.localizedMessage ?: "Unable to load live match center details."
                )
            }
        }
    }

    fun refresh() {
        hasInitialized = true
        liveChannelRepository.refreshChannels()
        loadLeague(forceRefresh = true)
        if (_selectedSubTab.value == FootballSubTab.HIGHLIGHTS || _allHighlights.value.isNotEmpty()) {
            hasLoadedHighlights = true
            loadHighlights(forceRefresh = true)
        }
        syncPriorityCompetitionsInBackground()
    }

    fun toggleAutoMatchAlerts() {
        val store = reminderStore ?: return
        val ctx = appCtx ?: return
        val next = !store.isAutoLeagueAlertsEnabled()
        store.setAutoLeagueAlertsEnabled(next)
        _autoMatchAlertsEnabled.value = next

        viewModelScope.launch(Dispatchers.IO) {
            if (next) {
                FootballMatchReminderScheduler.processSyncedMatches(
                    context = ctx,
                    matches = _matches.value,
                    allowImmediateDispatch = false
                )
                syncPriorityLeagueList(ctx)
                FootballLiveGoalService.startIfNeeded(ctx)
            } else {
                // Cancel alarms for auto-tracked priority matches that aren't explicitly pinned
                val followed = store.getFollowedMatchIds()
                store.getSavedMatches().forEach { entry ->
                    if (entry.matchKey !in followed) {
                        FootballMatchReminderScheduler.cancelMatchAlarms(ctx, entry.matchKey)
                    }
                }
                if (followed.isEmpty()) {
                    FootballLiveGoalService.stop(ctx)
                }
            }
            refreshReminderSnapshot()
        }

        _events.tryEmit(
            if (next) {
                "Real-time 4s goal alerts enabled (active even when closed)."
            } else {
                "Automatic competition goal alerts paused."
            }
        )
    }

    fun toggleAutoAlertLeague(apiCode: String) {
        val store = reminderStore ?: return
        val ctx = appCtx ?: return
        val updated = store.toggleAutoAlertLeague(apiCode)
        _autoAlertLeagueCodes.value = updated
        viewModelScope.launch(Dispatchers.IO) {
            FootballMatchReminderScheduler.pollActiveLeaguesForGoals(ctx, footballRepository)
            refreshReminderSnapshot()
            FootballLiveGoalService.startIfNeeded(ctx)
        }
    }

    fun enableAllTopLeagueAlerts() {
        val store = reminderStore ?: return
        val ctx = appCtx ?: return
        val allCodes = store.enableAllTopLeagues()
        _autoAlertLeagueCodes.value = allCodes
        _autoMatchAlertsEnabled.value = true
        viewModelScope.launch(Dispatchers.IO) {
            FootballMatchReminderScheduler.pollActiveLeaguesForGoals(ctx, footballRepository)
            refreshReminderSnapshot()
            FootballLiveGoalService.startIfNeeded(ctx)
        }
        _events.tryEmit("Real-time goal alerts enabled for all top leagues!")
    }

    fun setGoalSoundEnabled(enabled: Boolean) {
        val store = reminderStore ?: return
        store.setGoalSoundEnabled(enabled)
        _goalSoundEnabled.value = enabled
    }

    fun setGoalVibrationEnabled(enabled: Boolean) {
        val store = reminderStore ?: return
        store.setGoalVibrationEnabled(enabled)
        _goalVibrationEnabled.value = enabled
    }

    fun setInAppGoalPopupEnabled(enabled: Boolean) {
        val store = reminderStore ?: return
        store.setInAppGoalPopupEnabled(enabled)
        _inAppGoalPopupEnabled.value = enabled
    }

    fun sendTestGoalAlert() {
        val ctx = appCtx ?: return
        FootballMatchReminderScheduler.triggerTestGoalAlert(ctx)
        _events.tryEmit("Test goal pop-up fired!")
    }

    fun refreshBatteryOptimizationStatus() {
        _isIgnoringBatteryOptimizations.value = checkBatteryUnrestricted(appCtx)
    }

    fun toggleMatchReminder(match: FootballMatch) {
        val store = reminderStore ?: return
        val ctx = appCtx ?: return
        val activeNow = store.toggleMatchReminder(match)
        val key = FootballMatchReminderStore.stableMatchKey(match)

        viewModelScope.launch(Dispatchers.IO) {
            if (activeNow) {
                FootballMatchReminderScheduler.processSyncedMatches(
                    context = ctx,
                    matches = listOf(match),
                    allowImmediateDispatch = true
                )
                FootballLiveGoalService.startIfNeeded(ctx)
            } else {
                FootballMatchReminderScheduler.cancelMatchAlarms(ctx, key)
                if (!store.hasLiveOrImminentMatchWindow()) {
                    FootballLiveGoalService.stop(ctx)
                }
            }
            refreshReminderSnapshot()
        }

        val matchup = "${match.homeShort} vs ${match.awayShort}"
        _events.tryEmit(
            if (activeNow) {
                "Goal & kickoff alert armed for $matchup (works even when app is closed)."
            } else {
                "Removed match alert for $matchup."
            }
        )
    }

    private fun startRealTimeGoalTicker() {
        if (liveTickerJob?.isActive == true) return
        val ctx = appCtx ?: return
        liveTickerJob = viewModelScope.launch(Dispatchers.IO) {
            while (isActive) {
                val store = reminderStore ?: break
                val hasActiveLive = _matches.value.any { it.phase == MatchStatusPhase.LIVE } ||
                    store.hasLiveOrImminentMatchWindow()
                val alertsWanted = store.isAutoLeagueAlertsEnabled() || store.getFollowedMatchIds().isNotEmpty()

                if (hasActiveLive || alertsWanted) {
                    val synced = FootballMatchReminderScheduler.pollActiveLeaguesForGoals(
                        context = ctx,
                        repository = footballRepository
                    )
                    if (synced.isNotEmpty()) {
                        val currentLeague = _selectedLeague.value
                        val matchingLeague = synced.filter {
                            it.leagueCode.equals(currentLeague.apiCode, ignoreCase = true)
                        }
                        if (matchingLeague.isNotEmpty()) {
                            _matches.value = matchingLeague
                            _lastUpdatedMillis.value = System.currentTimeMillis()
                        }
                        val detailCurrent = _matchDetailState.value
                        val detailMatch = detailCurrent.match
                        if (detailMatch != null) {
                            val fresher = synced.firstOrNull {
                                FootballMatchReminderStore.stableMatchKey(it) ==
                                    FootballMatchReminderStore.stableMatchKey(detailMatch)
                            }
                            if (fresher != null) {
                                _matchDetailState.value = detailCurrent.copy(
                                    match = fresher,
                                    summary = detailCurrent.summary?.copy(match = fresher)
                                )
                            }
                        }
                    }
                    refreshReminderSnapshot()
                    if (hasActiveLive && alertsWanted) {
                        FootballLiveGoalService.startIfNeeded(ctx)
                    }
                }
                delay(if (hasActiveLive) 4_000L else 20_000L)
            }
        }
    }

    private fun loadLeague(forceRefresh: Boolean, openMatchIdOnLoad: String = "") {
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
                    appCtx?.let { ctx ->
                        withContext(Dispatchers.IO) {
                            FootballMatchReminderScheduler.processSyncedMatches(
                                context = ctx,
                                matches = snapshot.matches,
                                allowImmediateDispatch = true
                            )
                            refreshReminderSnapshot()
                            FootballLiveGoalService.startIfNeeded(ctx)
                        }
                    }
                    if (openMatchIdOnLoad.isNotBlank()) {
                        snapshot.matches.firstOrNull { it.id == openMatchIdOnLoad }?.let { found ->
                            openMatchDetail(found)
                        }
                    }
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

    private fun syncPriorityCompetitionsInBackground() {
        val ctx = appCtx ?: return
        viewModelScope.launch(Dispatchers.IO) {
            syncPriorityLeagueList(ctx)
            refreshReminderSnapshot()
            FootballLiveGoalService.startIfNeeded(ctx)
        }
    }

    private suspend fun syncPriorityLeagueList(ctx: Context) {
        val combined = FootballMatchReminderScheduler.pollActiveLeaguesForGoals(
            context = ctx,
            repository = footballRepository
        )
        if (combined.isEmpty()) {
            FootballMatchReminderScheduler.scheduleAlarmsFromSavedMatches(ctx)
        }
    }

    private fun refreshReminderSnapshot() {
        val store = reminderStore ?: return
        val currentMatches = _matches.value
        val activeKeys = currentMatches
            .filter { it.phase != MatchStatusPhase.FINISHED && store.isMatchReminderActive(it) }
            .map { FootballMatchReminderStore.stableMatchKey(it) }
            .toSet()
        _activeReminderKeys.value = activeKeys
        _armedOfflineCount.value = store.getSavedMatches()
            .count { it.kickoffEpochMillis > System.currentTimeMillis() - 15 * 60_000L }
    }

    private fun loadHighlights(forceRefresh: Boolean) {
        highlightsJob?.cancel()
        highlightsJob = viewModelScope.launch {
            if (_allHighlights.value.isEmpty() || !forceRefresh) {
                _isLoadingHighlights.value = true
            }
            _highlightsError.value = null
            highlightsRepository.getHighlights(forceRefresh = forceRefresh)
                .onSuccess { items ->
                    _allHighlights.value = items
                    _highlightsError.value = null
                    val currentDetail = _matchDetailState.value
                    val detailMatch = currentDetail.match
                    if (detailMatch != null && currentDetail.summary != null) {
                        val (matched, exact) = FootballMatchDetailHelpers.matchHighlightsForFixture(
                            match = detailMatch,
                            allHighlights = items
                        )
                        _matchDetailState.value = currentDetail.copy(
                            summary = currentDetail.summary.copy(
                                relatedHighlights = matched,
                                isExactHighlightMatch = exact
                            )
                        )
                    }
                }
                .onFailure { err ->
                    _highlightsError.value = err.localizedMessage
                        ?: "Match highlights temporarily unreachable."
                }
            _isLoadingHighlights.value = false
        }
    }

    private data class FootballStatusSnapshot(
        val isLoading: Boolean,
        val isRefreshing: Boolean,
        val lastUpdatedMillis: Long,
        val errorMessage: String?
    )

    private data class HighlightsSnapshot(
        val highlights: List<FootballHighlight>,
        val filter: HighlightFilter,
        val isLoading: Boolean,
        val error: String?
    )

    private data class FootballFeedSnapshot(
        val channels: List<LiveMatchChannel>,
        val matches: List<FootballMatch>,
        val standings: List<FootballStandingRow>,
        val highlightsSnapshot: HighlightsSnapshot
    )

    private data class GoalRadarPrefsSnapshot(
        val leagueCodes: Set<String>,
        val soundEnabled: Boolean,
        val vibrationEnabled: Boolean,
        val inAppPopupEnabled: Boolean,
        val isBatteryUnrestricted: Boolean
    )

    private data class ReminderStateSnapshot(
        val autoEnabled: Boolean,
        val activeKeys: Set<String>,
        val armedCount: Int,
        val radarPrefs: GoalRadarPrefsSnapshot
    )

    private companion object {
        const val TAG = "FootballVM"

        fun checkBatteryUnrestricted(context: Context?): Boolean {
            if (context == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return true
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return false
            return runCatching { pm.isIgnoringBatteryOptimizations(context.packageName) }.getOrDefault(false)
        }
    }
}
