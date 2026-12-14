package com.example.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.data.repository.AudioDramaCategory
import com.example.data.repository.AudioDramaEpisode
import com.example.data.repository.AudioDramaShow
import com.example.data.repository.AudioDramasUiState
import com.example.model.FootballHighlight
import com.example.model.FootballLeagueOption
import com.example.model.FootballMatch
import com.example.model.HighlightFilter
import com.example.model.LiveMatchChannel
import com.example.model.LiveNewsBroadcast
import com.example.model.MatchStatusPhase
import com.example.model.NewsArticle
import com.example.model.NewsCategory
import com.example.model.RadioCategory
import com.example.model.RadioStation
import com.example.player.RadioPlaybackState
import com.example.ui.components.SilverScreenModeTab
import com.example.ui.components.SilverScreenModeTabs
import com.example.ui.viewmodel.FootballSubTab
import com.example.ui.viewmodel.FootballUiState
import com.example.ui.viewmodel.NewsUiState
import com.example.ui.viewmodel.RadioUiState
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.BroadcastTower
import compose.icons.fontawesomeicons.solid.Futbol
import compose.icons.fontawesomeicons.solid.Headphones
import compose.icons.fontawesomeicons.solid.Newspaper

enum class PulseHubTab(val id: String, val label: String) {
    HEADLINES("headlines", "News"),
    FOOTBALL("football", "Football"),
    RADIO("radio", "Radio"),
    DRAMAS("dramas", "Dramas")
}

@Composable
fun PulseHubScreen(
    selectedTab: PulseHubTab,
    onSelectTab: (PulseHubTab) -> Unit,
    newsUiState: NewsUiState,
    onSelectNewsCategory: (NewsCategory) -> Unit,
    onNewsSearchQueryChange: (String) -> Unit,
    onRefreshNews: () -> Unit,
    onToggleExpandArticle: (NewsArticle) -> Unit,
    onWatchLiveBroadcast: (LiveNewsBroadcast) -> Unit = {},
    footballUiState: FootballUiState,
    isCuratorAdmin: Boolean,
    onSelectLeague: (FootballLeagueOption) -> Unit,
    onSelectFootballSubTab: (FootballSubTab) -> Unit,
    onSelectHighlightFilter: (HighlightFilter) -> Unit = {},
    onRefreshHighlights: () -> Unit = {},
    onRefreshFootball: () -> Unit,
    onWatchLiveChannel: (LiveMatchChannel) -> Unit,
    onOpenManageChannels: () -> Unit,
    onToggleAutoMatchAlerts: () -> Unit = {},
    onToggleAutoAlertLeague: (String) -> Unit = {},
    onEnableAllTopLeagues: () -> Unit = {},
    onSetGoalSoundEnabled: (Boolean) -> Unit = {},
    onSetGoalVibrationEnabled: (Boolean) -> Unit = {},
    onSetInAppGoalPopupEnabled: (Boolean) -> Unit = {},
    onSendTestGoalAlert: () -> Unit = {},
    onRefreshBatteryStatus: () -> Unit = {},
    onToggleMatchReminder: (FootballMatch) -> Unit = {},
    onSelectMatch: (FootballMatch) -> Unit = {},
    onWatchHighlight: ((FootballHighlight) -> Unit)? = null,
    radioUiState: RadioUiState = RadioUiState(),
    radioPlaybackState: RadioPlaybackState = RadioPlaybackState(),
    onSelectRadioCategory: (RadioCategory) -> Unit = {},
    onRadioSearchQueryChange: (String) -> Unit = {},
    onRefreshRadio: () -> Unit = {},
    onPlayOrToggleRadio: (RadioStation) -> Unit = {},
    onToggleRadioMute: () -> Unit = {},
    audioDramasUiState: AudioDramasUiState = AudioDramasUiState(),
    onSelectDramaCategory: (AudioDramaCategory) -> Unit = {},
    onDramaSearchQueryChange: (String) -> Unit = {},
    onRefreshDramas: () -> Unit = {},
    onOpenDramaShow: (AudioDramaShow) -> Unit = {},
    onCloseDramaShow: () -> Unit = {},
    onPlayDramaEpisode: (AudioDramaEpisode, List<AudioDramaEpisode>) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    val liveMatchesCount = footballUiState.matches.count { it.phase == MatchStatusPhase.LIVE } +
        footballUiState.liveChannels.count { it.liveNow }
    val isDramaPlaying = radioPlaybackState.isPlaying &&
        radioPlaybackState.activeLocalAudio?.sourceLabel?.contains("Audio Drama") == true

    Column(modifier = modifier.fillMaxSize()) {
        SilverScreenModeTabs(
            tabs = listOf(
                SilverScreenModeTab(
                    id = PulseHubTab.HEADLINES.id,
                    label = PulseHubTab.HEADLINES.label,
                    icon = FontAwesomeIcons.Solid.Newspaper,
                    badgeText = when {
                        newsUiState.liveBroadcasts.isNotEmpty() -> "${newsUiState.liveBroadcasts.size}"
                        newsUiState.totalCount > 0 -> "${newsUiState.totalCount}"
                        else -> null
                    },
                    isLiveBadge = newsUiState.liveBroadcasts.isNotEmpty(),
                    testTag = "pulse_tab_news"
                ),
                SilverScreenModeTab(
                    id = PulseHubTab.FOOTBALL.id,
                    label = PulseHubTab.FOOTBALL.label,
                    icon = FontAwesomeIcons.Solid.Futbol,
                    badgeText = when {
                        liveMatchesCount > 0 -> "$liveMatchesCount"
                        footballUiState.liveChannels.isNotEmpty() -> "${footballUiState.liveChannels.size}"
                        else -> null
                    },
                    isLiveBadge = liveMatchesCount > 0,
                    testTag = "pulse_tab_football"
                ),
                SilverScreenModeTab(
                    id = PulseHubTab.RADIO.id,
                    label = PulseHubTab.RADIO.label,
                    icon = FontAwesomeIcons.Solid.BroadcastTower,
                    badgeText = when {
                        radioPlaybackState.isPlaying && !isDramaPlaying -> "ON"
                        radioUiState.stations.isNotEmpty() -> "${radioUiState.stations.size}"
                        else -> null
                    },
                    isLiveBadge = radioPlaybackState.isPlaying && !isDramaPlaying,
                    testTag = "pulse_tab_radio"
                ),
                SilverScreenModeTab(
                    id = PulseHubTab.DRAMAS.id,
                    label = PulseHubTab.DRAMAS.label,
                    icon = FontAwesomeIcons.Solid.Headphones,
                    badgeText = if (isDramaPlaying) "ON" else null,
                    isLiveBadge = isDramaPlaying,
                    testTag = "pulse_tab_dramas"
                )
            ),
            selectedTabId = selectedTab.id,
            onSelectTab = { id ->
                val next = PulseHubTab.entries.firstOrNull { it.id == id } ?: PulseHubTab.HEADLINES
                onSelectTab(next)
            },
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp)
        )

        when (selectedTab) {
            PulseHubTab.HEADLINES -> {
                NewsScreen(
                    uiState = newsUiState,
                    onSelectCategory = onSelectNewsCategory,
                    onSearchQueryChange = onNewsSearchQueryChange,
                    onRefresh = onRefreshNews,
                    onToggleExpandArticle = onToggleExpandArticle,
                    onWatchLiveBroadcast = onWatchLiveBroadcast,
                    modifier = Modifier.weight(1f)
                )
            }
            PulseHubTab.FOOTBALL -> {
                FootballHubSection(
                    uiState = footballUiState,
                    isCuratorAdmin = isCuratorAdmin,
                    onSelectLeague = onSelectLeague,
                    onSelectSubTab = onSelectFootballSubTab,
                    onSelectHighlightFilter = onSelectHighlightFilter,
                    onRefreshHighlights = onRefreshHighlights,
                    onRefresh = onRefreshFootball,
                    onWatchLiveChannel = onWatchLiveChannel,
                    onOpenManageChannels = onOpenManageChannels,
                    onToggleAutoMatchAlerts = onToggleAutoMatchAlerts,
                    onToggleAutoAlertLeague = onToggleAutoAlertLeague,
                    onEnableAllTopLeagues = onEnableAllTopLeagues,
                    onSetGoalSoundEnabled = onSetGoalSoundEnabled,
                    onSetGoalVibrationEnabled = onSetGoalVibrationEnabled,
                    onSetInAppGoalPopupEnabled = onSetInAppGoalPopupEnabled,
                    onSendTestGoalAlert = onSendTestGoalAlert,
                    onRefreshBatteryStatus = onRefreshBatteryStatus,
                    onToggleMatchReminder = onToggleMatchReminder,
                    onSelectMatch = onSelectMatch,
                    onWatchHighlight = onWatchHighlight,
                    modifier = Modifier.weight(1f)
                )
            }
            PulseHubTab.RADIO -> {
                RadioScreen(
                    uiState = radioUiState,
                    playbackState = radioPlaybackState,
                    onSelectCategory = onSelectRadioCategory,
                    onSearchQueryChange = onRadioSearchQueryChange,
                    onRefresh = onRefreshRadio,
                    onPlayOrToggleStation = onPlayOrToggleRadio,
                    onToggleMute = onToggleRadioMute,
                    modifier = Modifier.weight(1f)
                )
            }
            PulseHubTab.DRAMAS -> {
                AudioDramasScreen(
                    uiState = audioDramasUiState,
                    playbackState = radioPlaybackState,
                    onSelectCategory = onSelectDramaCategory,
                    onSearchQueryChange = onDramaSearchQueryChange,
                    onRefresh = onRefreshDramas,
                    onOpenShow = onOpenDramaShow,
                    onCloseShow = onCloseDramaShow,
                    onPlayEpisode = onPlayDramaEpisode,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}
