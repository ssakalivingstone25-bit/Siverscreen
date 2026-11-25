package com.example.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.model.FootballLeagueOption
import com.example.model.FootballMatch
import com.example.model.LiveMatchChannel
import com.example.model.LiveNewsBroadcast
import com.example.model.MatchStatusPhase
import com.example.model.NewsArticle
import com.example.model.NewsCategory
import com.example.ui.components.SilverScreenModeTab
import com.example.ui.components.SilverScreenModeTabs
import com.example.ui.viewmodel.FootballSubTab
import com.example.ui.viewmodel.FootballUiState
import com.example.ui.viewmodel.NewsUiState
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.Futbol
import compose.icons.fontawesomeicons.solid.Newspaper

enum class PulseHubTab(val id: String, val label: String) {
    HEADLINES("headlines", "Daily News"),
    FOOTBALL("football", "Football Hub")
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
    onRefreshFootball: () -> Unit,
    onWatchLiveChannel: (LiveMatchChannel) -> Unit,
    onOpenManageChannels: () -> Unit,
    onToggleAutoMatchAlerts: () -> Unit = {},
    onToggleMatchReminder: (FootballMatch) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val liveMatchesCount = footballUiState.matches.count { it.phase == MatchStatusPhase.LIVE } +
        footballUiState.liveChannels.count { it.liveNow }

    Column(modifier = modifier.fillMaxSize()) {
        SilverScreenModeTabs(
            tabs = listOf(
                SilverScreenModeTab(
                    id = PulseHubTab.HEADLINES.id,
                    label = PulseHubTab.HEADLINES.label,
                    icon = FontAwesomeIcons.Solid.Newspaper,
                    badgeText = when {
                        newsUiState.liveBroadcasts.isNotEmpty() -> "${newsUiState.liveBroadcasts.size} LIVE"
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
                        liveMatchesCount > 0 -> "$liveMatchesCount LIVE"
                        footballUiState.liveChannels.isNotEmpty() -> "${footballUiState.liveChannels.size}"
                        else -> null
                    },
                    isLiveBadge = liveMatchesCount > 0,
                    testTag = "pulse_tab_football"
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
                    onRefresh = onRefreshFootball,
                    onWatchLiveChannel = onWatchLiveChannel,
                    onOpenManageChannels = onOpenManageChannels,
                    onToggleAutoMatchAlerts = onToggleAutoMatchAlerts,
                    onToggleMatchReminder = onToggleMatchReminder,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}
