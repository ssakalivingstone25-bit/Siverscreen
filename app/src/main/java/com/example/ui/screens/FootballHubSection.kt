package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import com.example.data.repository.LiveMatchChannelRepository
import com.example.data.repository.NewsRepository
import androidx.compose.foundation.clickable
import com.example.model.FootballHighlight
import com.example.model.FootballLeagueOption
import com.example.model.FootballMatch
import com.example.model.FootballStandingRow
import com.example.model.HighlightFilter
import com.example.model.LiveMatchChannel
import com.example.model.MatchStatusPhase
import com.example.notifications.FootballMatchReminderStore
import com.example.ui.components.ErrorStateCard
import com.example.ui.components.HighlightPlayerDialog
import com.example.ui.components.SectionHeader
import com.example.ui.components.ShimmerBox
import com.example.ui.components.SilverScreenModeTab
import com.example.ui.components.SilverScreenModeTabs
import com.example.ui.theme.AmberPrimary
import com.example.ui.theme.CinemaBrandFontFamily
import com.example.ui.theme.EmeraldMatch
import com.example.ui.viewmodel.FootballSubTab
import com.example.ui.viewmodel.FootballUiState
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Regular
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.regular.Bell as RegularBell
import compose.icons.fontawesomeicons.solid.Bell
import compose.icons.fontawesomeicons.solid.BellSlash
import compose.icons.fontawesomeicons.solid.BroadcastTower
import compose.icons.fontawesomeicons.solid.Futbol
import compose.icons.fontawesomeicons.solid.Play
import compose.icons.fontawesomeicons.solid.Plus
import compose.icons.fontawesomeicons.solid.SyncAlt
import compose.icons.fontawesomeicons.solid.Trophy
import compose.icons.fontawesomeicons.solid.Tv
import compose.icons.fontawesomeicons.solid.Video

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FootballHubSection(
    uiState: FootballUiState,
    isCuratorAdmin: Boolean,
    onSelectLeague: (FootballLeagueOption) -> Unit,
    onSelectSubTab: (FootballSubTab) -> Unit,
    onSelectHighlightFilter: (HighlightFilter) -> Unit = {},
    onRefreshHighlights: () -> Unit = {},
    onRefresh: () -> Unit,
    onWatchLiveChannel: (LiveMatchChannel) -> Unit,
    onOpenManageChannels: () -> Unit,
    onToggleAutoMatchAlerts: () -> Unit = {},
    onToggleMatchReminder: (FootballMatch) -> Unit = {},
    onSelectMatch: (FootballMatch) -> Unit = {},
    onWatchHighlight: ((FootballHighlight) -> Unit)? = null,
    headerSlot: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val liveMatchCount = uiState.matches.count { it.phase == MatchStatusPhase.LIVE } +
        uiState.liveChannels.count { it.liveNow }
    var activeHighlight by remember { mutableStateOf<FootballHighlight?>(null) }

    activeHighlight?.let { highlight ->
        HighlightPlayerDialog(
            highlight = highlight,
            onDismiss = { activeHighlight = null }
        )
    }

    PullToRefreshBox(
        isRefreshing = uiState.isRefreshing,
        onRefresh = onRefresh,
        modifier = modifier.fillMaxSize()
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("football_hub_list"),
            contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (headerSlot != null) {
                item(key = "football_top_mode_tabs") {
                    headerSlot()
                }
            }

            item(key = "football_header") {
                FootballCommandBar(
                    leagueLabel = uiState.selectedLeague.label,
                    liveCount = liveMatchCount,
                    matchCount = uiState.matches.size,
                    lastUpdatedMillis = uiState.lastUpdatedMillis,
                    isRefreshing = uiState.isRefreshing,
                    autoAlertsEnabled = uiState.autoMatchAlertsEnabled,
                    armedOfflineCount = uiState.armedOfflineReminderCount,
                    onToggleAutoAlerts = onToggleAutoMatchAlerts,
                    onRefresh = onRefresh
                )
            }

            item(key = "football_sub_tabs") {
                val tabs = buildList {
                    add(
                        SilverScreenModeTab(
                            id = FootballSubTab.MATCHES_AND_LIVE.name,
                            label = FootballSubTab.MATCHES_AND_LIVE.label,
                            icon = FontAwesomeIcons.Solid.Futbol,
                            badgeText = uiState.matches.size.takeIf { it > 0 }?.toString(),
                            testTag = "football_tab_matches"
                        )
                    )
                    if (uiState.selectedLeague.supportsStandings) {
                        add(
                            SilverScreenModeTab(
                                id = FootballSubTab.STANDINGS.name,
                                label = FootballSubTab.STANDINGS.label,
                                icon = FontAwesomeIcons.Solid.Trophy,
                                testTag = "football_tab_standings"
                            )
                        )
                    }
                    add(
                        SilverScreenModeTab(
                            id = FootballSubTab.HIGHLIGHTS.name,
                            label = FootballSubTab.HIGHLIGHTS.label,
                            icon = FontAwesomeIcons.Solid.Video,
                            badgeText = uiState.highlights.size.takeIf { it > 0 }?.toString(),
                            testTag = "football_tab_highlights"
                        )
                    )
                }
                SilverScreenModeTabs(
                    tabs = tabs,
                    selectedTabId = uiState.selectedSubTab.name,
                    onSelectTab = { id ->
                        val target = FootballSubTab.entries.firstOrNull { it.name == id }
                            ?: FootballSubTab.MATCHES_AND_LIVE
                        onSelectSubTab(target)
                    },
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }

            if (uiState.selectedSubTab != FootballSubTab.HIGHLIGHTS) {
                item(key = "football_league_chips") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(FootballLeagueOption.entries, key = { it.apiCode }) { league ->
                            val selected = uiState.selectedLeague == league
                            FilterChip(
                                selected = selected,
                                onClick = { onSelectLeague(league) },
                                label = { Text(league.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                modifier = Modifier.testTag("football_league_${league.apiCode}")
                            )
                        }
                    }
                }
            }

            if (uiState.selectedSubTab == FootballSubTab.MATCHES_AND_LIVE) {
                item(key = "football_live_channels_section") {
                    LiveWatchChannelsSection(
                        channels = uiState.liveChannels,
                        isCuratorAdmin = isCuratorAdmin,
                        onWatchChannel = onWatchLiveChannel,
                        onManageChannels = onOpenManageChannels
                    )
                }
            }

            if (uiState.selectedSubTab == FootballSubTab.HIGHLIGHTS) {
                item(key = "football_highlight_filters") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(HighlightFilter.entries, key = { it.id }) { filter ->
                            val selected = uiState.selectedHighlightFilter == filter
                            FilterChip(
                                selected = selected,
                                onClick = { onSelectHighlightFilter(filter) },
                                label = { Text(filter.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = EmeraldMatch,
                                    selectedLabelColor = Color.Black
                                ),
                                modifier = Modifier.testTag("highlight_filter_${filter.id}")
                            )
                        }
                    }
                }
                when {
                    uiState.isLoadingHighlights -> {
                        items(3) {
                            ShimmerBox(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(210.dp)
                                    .padding(horizontal = 16.dp)
                                    .clip(MaterialTheme.shapes.large)
                            )
                        }
                    }
                    uiState.highlightsError != null && uiState.highlights.isEmpty() -> {
                        item(key = "football_highlights_error") {
                            ErrorStateCard(
                                message = uiState.highlightsError,
                                onRetry = onRefreshHighlights,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                        }
                    }
                    uiState.highlights.isEmpty() -> {
                        item(key = "football_highlights_empty") {
                            EmptyFootballCard(
                                title = "No highlights in this filter yet",
                                subtitle = "Switch filter above or pull to refresh for latest match recaps."
                            )
                        }
                    }
                    else -> {
                        items(uiState.highlights.distinctBy { it.id }, key = { it.id }) { highlight ->
                            FootballHighlightCard(
                                highlight = highlight,
                                onWatchHighlight = {
                                    if (onWatchHighlight != null) {
                                        onWatchHighlight(highlight)
                                    } else {
                                        activeHighlight = highlight
                                    }
                                },
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                        }
                    }
                }
            } else {
                when {
                    uiState.isLoading -> {
                        items(4) {
                            ShimmerBox(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(106.dp)
                                    .padding(horizontal = 16.dp)
                                    .clip(MaterialTheme.shapes.medium)
                            )
                        }
                    }
                    uiState.errorMessage != null && uiState.matches.isEmpty() -> {
                        item(key = "football_error") {
                            ErrorStateCard(
                                message = uiState.errorMessage,
                                onRetry = onRefresh,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                        }
                    }
                    uiState.selectedSubTab == FootballSubTab.STANDINGS && uiState.selectedLeague.supportsStandings -> {
                        item(key = "football_standings_header") {
                            SectionHeader(
                                title = "${uiState.selectedLeague.label} Table",
                                subtitle = "Live club standings & goal difference"
                            )
                        }
                        if (uiState.standings.isEmpty()) {
                            item(key = "football_standings_empty") {
                                EmptyFootballCard(
                                    title = "Standings unavailable",
                                    subtitle = "Pull to refresh or switch leagues for updated tables."
                                )
                            }
                        } else {
                            item(key = "football_standings_table") {
                                StandingsTableCard(
                                    rows = uiState.standings,
                                    modifier = Modifier.padding(horizontal = 16.dp)
                                )
                            }
                        }
                    }
                    uiState.matches.isEmpty() -> {
                        item(key = "football_matches_empty") {
                            EmptyFootballCard(
                                title = "No fixtures scheduled right now",
                                subtitle = "Switch leagues above (e.g. Top Matches, Champions League, Uganda PL) or pull to refresh."
                            )
                        }
                    }
                    else -> {
                        val dedupedMatches = uiState.matches.distinctBy { "${it.leagueCode}_${it.id}" }
                        val liveMatches = dedupedMatches.filter { it.phase == MatchStatusPhase.LIVE }
                        val upcomingMatches = dedupedMatches.filter { it.phase == MatchStatusPhase.UPCOMING }
                        val finishedMatches = dedupedMatches.filter { it.phase == MatchStatusPhase.FINISHED }

                        if (liveMatches.isNotEmpty()) {
                            item(key = "football_live_header") {
                                SectionHeader(
                                    title = "Live Now (${liveMatches.size})",
                                    subtitle = "Tap any match for goal scorers, cards, live lineups & table"
                                )
                            }
                            items(liveMatches, key = { "live_${it.leagueCode}_${it.id}" }) { match ->
                                val matchKey = FootballMatchReminderStore.stableMatchKey(match)
                                FootballMatchCard(
                                    match = match,
                                    isReminderArmed = matchKey in uiState.activeReminderMatchKeys,
                                    onToggleReminder = { onToggleMatchReminder(match) },
                                    onClick = { onSelectMatch(match) },
                                    modifier = Modifier.padding(horizontal = 16.dp)
                                )
                            }
                        }

                        if (upcomingMatches.isNotEmpty()) {
                            item(key = "football_upcoming_header") {
                                SectionHeader(
                                    title = "Upcoming Fixtures",
                                    subtitle = "Lineups auto-open 45–60 mins before kickoff"
                                )
                            }
                            items(upcomingMatches, key = { "up_${it.leagueCode}_${it.id}" }) { match ->
                                val matchKey = FootballMatchReminderStore.stableMatchKey(match)
                                FootballMatchCard(
                                    match = match,
                                    isReminderArmed = matchKey in uiState.activeReminderMatchKeys,
                                    onToggleReminder = { onToggleMatchReminder(match) },
                                    onClick = { onSelectMatch(match) },
                                    modifier = Modifier.padding(horizontal = 16.dp)
                                )
                            }
                        }

                        if (finishedMatches.isNotEmpty()) {
                            item(key = "football_finished_header") {
                                SectionHeader(
                                    title = "Full-Time & Highlights",
                                    subtitle = "Tap any finished fixture for summary, lineups, highlights & table"
                                )
                            }
                            items(finishedMatches, key = { "fin_${it.leagueCode}_${it.id}" }) { match ->
                                val matchKey = FootballMatchReminderStore.stableMatchKey(match)
                                FootballMatchCard(
                                    match = match,
                                    isReminderArmed = matchKey in uiState.activeReminderMatchKeys,
                                    onToggleReminder = { onToggleMatchReminder(match) },
                                    onClick = { onSelectMatch(match) },
                                    modifier = Modifier.padding(horizontal = 16.dp)
                                )
                            }
                        }
                    }
                }
            }

        }
    }
}

@Composable
private fun FootballCommandBar(
    leagueLabel: String,
    liveCount: Int,
    matchCount: Int,
    lastUpdatedMillis: Long,
    isRefreshing: Boolean,
    autoAlertsEnabled: Boolean,
    armedOfflineCount: Int,
    onToggleAutoAlerts: () -> Unit,
    onRefresh: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, EmeraldMatch.copy(alpha = 0.4f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Football Hub",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (liveCount > 0) {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = EmeraldMatch.copy(alpha = 0.18f),
                            border = BorderStroke(1.dp, EmeraldMatch.copy(alpha = 0.5f))
                        ) {
                            Text(
                                text = "$liveCount LIVE",
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = EmeraldMatch,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
                val refreshed = if (lastUpdatedMillis > 0L) {
                    NewsRepository.formatRelativeTime(lastUpdatedMillis)
                } else {
                    "Live"
                }
                val alertMeta = if (autoAlertsEnabled && armedOfflineCount > 0) {
                    " • $armedOfflineCount alerts"
                } else {
                    ""
                }
                Text(
                    text = "$leagueLabel • $matchCount fixtures$alertMeta • $refreshed",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Surface(
                    onClick = onToggleAutoAlerts,
                    shape = RoundedCornerShape(10.dp),
                    color = if (autoAlertsEnabled) AmberPrimary.copy(alpha = 0.18f)
                    else MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(
                        1.dp,
                        if (autoAlertsEnabled) AmberPrimary.copy(alpha = 0.65f) else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("football_auto_alerts_toggle")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = if (autoAlertsEnabled) FontAwesomeIcons.Solid.Bell
                            else FontAwesomeIcons.Solid.BellSlash,
                            contentDescription = if (autoAlertsEnabled) "Match alerts ON" else "Match alerts OFF",
                            tint = if (autoAlertsEnabled) AmberPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = if (autoAlertsEnabled) "ON" else "OFF",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (autoAlertsEnabled) AmberPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                IconButton(
                    onClick = onRefresh,
                    enabled = !isRefreshing,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("football_refresh_button")
                ) {
                    if (isRefreshing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.primary
                        )
                    } else {
                        Icon(
                            imageVector = FontAwesomeIcons.Solid.SyncAlt,
                            contentDescription = "Refresh matches",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
        }
    }
}

private enum class FootballChannelFilter(val label: String) {
    ALL("All Channels"),
    UGANDA("Uganda FTA"),
    GLOBAL("Global Sports")
}

@Composable
private fun LiveWatchChannelsSection(
    channels: List<LiveMatchChannel>,
    isCuratorAdmin: Boolean,
    onWatchChannel: (LiveMatchChannel) -> Unit,
    onManageChannels: () -> Unit
) {
    val ugandaChannels = remember(channels) {
        channels.filter { LiveMatchChannelRepository.isUgandaSportsChannel(it) }
    }
    val globalChannels = remember(channels) {
        channels.filterNot { LiveMatchChannelRepository.isUgandaSportsChannel(it) }
    }
    var channelFilter by remember { mutableStateOf(FootballChannelFilter.ALL) }
    val effectiveFilter = when {
        channelFilter == FootballChannelFilter.UGANDA && ugandaChannels.isEmpty() -> FootballChannelFilter.ALL
        channelFilter == FootballChannelFilter.GLOBAL && globalChannels.isEmpty() -> FootballChannelFilter.ALL
        else -> channelFilter
    }
    val visibleChannels = when (effectiveFilter) {
        FootballChannelFilter.ALL -> channels
        FootballChannelFilter.UGANDA -> ugandaChannels
        FootballChannelFilter.GLOBAL -> globalChannels
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionHeader(
            title = "Live Match & Ugandan Sports TV",
            subtitle = if (channels.isNotEmpty()) {
                "${ugandaChannels.size} Ugandan FTA & ${globalChannels.size} global sports broadcasts • In-app PiP"
            } else {
                "Official free sports and matchday streams appear here"
            }
        )

        if (channels.isEmpty()) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(42.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = FontAwesomeIcons.Solid.Tv,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "No Match Broadcast Live Right Now",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Live video streams added in Curator Studio will appear here automatically.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (isCuratorAdmin) {
                        OutlinedButton(
                            onClick = onManageChannels,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("football_manage_channels_cta")
                        ) {
                            Icon(
                                imageVector = FontAwesomeIcons.Solid.Plus,
                                contentDescription = null,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Add")
                        }
                    }
                }
            }
        } else {
            val tabs = listOf(
                FootballChannelFilter.ALL to channels.size,
                FootballChannelFilter.UGANDA to ugandaChannels.size,
                FootballChannelFilter.GLOBAL to globalChannels.size
            ).filter { it.second > 0 }

            if (tabs.size > 1) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(tabs, key = { it.first.name }) { (filter, count) ->
                        val selected = effectiveFilter == filter
                        FilterChip(
                            selected = selected,
                            onClick = { channelFilter = filter },
                            label = {
                                Text(
                                    text = "${filter.label} ($count)",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = if (filter == FootballChannelFilter.UGANDA) AmberPrimary else MaterialTheme.colorScheme.primary,
                                selectedLabelColor = if (filter == FootballChannelFilter.UGANDA) Color.Black else MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier.testTag("football_channel_filter_${filter.name.lowercase()}")
                        )
                    }
                }
            }

            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(visibleChannels.distinctBy { it.id }, key = { it.id }) { channel ->
                    val isUganda = LiveMatchChannelRepository.isUgandaSportsChannel(channel)
                    Card(
                        modifier = Modifier
                            .width(244.dp)
                            .testTag("live_channel_card_${channel.id}"),
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        border = BorderStroke(
                            1.2.dp,
                            if (isUganda) AmberPrimary.copy(alpha = 0.72f)
                            else if (channel.liveNow) EmeraldMatch.copy(alpha = 0.7f)
                            else MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(11.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = if (channel.liveNow) EmeraldMatch else MaterialTheme.colorScheme.primaryContainer
                                    ) {
                                        Text(
                                            text = if (channel.liveNow) "LIVE" else channel.kickoffInfo,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = if (channel.liveNow) Color.Black else MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                        )
                                    }
                                    if (isUganda) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = AmberPrimary.copy(alpha = 0.18f),
                                            border = BorderStroke(1.dp, AmberPrimary.copy(alpha = 0.6f))
                                        ) {
                                            Text(
                                                text = "UG FTA",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = AmberPrimary,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = channel.qualityLabel.ifBlank { "HD" },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }

                            Text(
                                text = channel.matchTitle,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )

                            Text(
                                text = channel.competition,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )

                            Button(
                                onClick = { onWatchChannel(channel) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (channel.liveNow) EmeraldMatch else MaterialTheme.colorScheme.primary,
                                    contentColor = if (channel.liveNow) Color.Black else MaterialTheme.colorScheme.onPrimary
                                ),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(42.dp)
                                    .testTag("watch_live_channel_${channel.id}")
                            ) {
                                Icon(
                                    imageVector = FontAwesomeIcons.Solid.Play,
                                    contentDescription = null,
                                    modifier = Modifier.size(11.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Watch Live", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FootballMatchCard(
    match: FootballMatch,
    isReminderArmed: Boolean = false,
    onToggleReminder: () -> Unit = {},
    onClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val isLive = match.phase == MatchStatusPhase.LIVE
    val isUpcoming = match.phase == MatchStatusPhase.UPCOMING
    val isFinished = match.phase == MatchStatusPhase.FINISHED
    val isPreMatchLineup = com.example.model.FootballMatchDetailHelpers.isPreMatchLineupWindow(match)
    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .testTag("football_match_card_${match.id}"),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        border = BorderStroke(
            width = if (isLive) 1.3.dp else 1.dp,
            color = if (isLive) EmeraldMatch.copy(alpha = 0.7f) else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = match.leagueName,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = when (match.phase) {
                        MatchStatusPhase.LIVE -> EmeraldMatch.copy(alpha = 0.2f)
                        MatchStatusPhase.UPCOMING -> MaterialTheme.colorScheme.primaryContainer
                        MatchStatusPhase.FINISHED -> MaterialTheme.colorScheme.surfaceContainer
                    }
                ) {
                    Text(
                        text = if (isLive && match.clockLabel.isNotBlank()) "LIVE ${match.clockLabel}" else match.statusLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = when (match.phase) {
                            MatchStatusPhase.LIVE -> EmeraldMatch
                            MatchStatusPhase.UPCOMING -> MaterialTheme.colorScheme.primary
                            MatchStatusPhase.FINISHED -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                TeamBadgeName(
                    name = match.homeName,
                    shortCode = match.homeShort,
                    logoUrl = match.homeLogoUrl,
                    alignEnd = false,
                    modifier = Modifier.weight(1f)
                )

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(
                        1.dp,
                        if (isLive) EmeraldMatch.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier.padding(horizontal = 8.dp)
                ) {
                    Text(
                        text = if (isUpcoming) {
                            "vs"
                        } else {
                            "${match.homeScore}  -  ${match.awayScore}"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (isLive) EmeraldMatch else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }

                TeamBadgeName(
                    name = match.awayName,
                    shortCode = match.awayShort,
                    logoUrl = match.awayLogoUrl,
                    alignEnd = true,
                    modifier = Modifier.weight(1f)
                )
            }

            val meta = listOfNotNull(
                match.venueName.takeIf { it.isNotBlank() },
                match.broadcastLabel.takeIf { it.isNotBlank() }?.let { "TV: $it" }
            ).joinToString(" • ")

            val flowCue = when {
                isLive -> "Summary, Lineups & Table →"
                isFinished -> "Summary, Highlights & Table →"
                isPreMatchLineup -> "Confirmed Lineups Ready →"
                else -> "Lineups & Standings →"
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    if (meta.isNotBlank()) {
                        Text(
                            text = meta,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = flowCue,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = when {
                            isLive || isFinished -> EmeraldMatch
                            isPreMatchLineup -> AmberPrimary
                            else -> MaterialTheme.colorScheme.primary
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (isUpcoming && match.kickoffEpochMillis > 0L) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Surface(
                        onClick = onToggleReminder,
                        shape = RoundedCornerShape(8.dp),
                        color = if (isReminderArmed) AmberPrimary.copy(alpha = 0.18f)
                        else MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(
                            1.dp,
                            if (isReminderArmed) AmberPrimary else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("football_remind_btn_${match.id}")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                imageVector = if (isReminderArmed) FontAwesomeIcons.Solid.Bell
                                else FontAwesomeIcons.Regular.RegularBell,
                                contentDescription = if (isReminderArmed) "Alert armed" else "Remind me",
                                tint = if (isReminderArmed) AmberPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isReminderArmed) "Alert Set" else "Remind Me",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (isReminderArmed) AmberPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TeamBadgeName(
    name: String,
    shortCode: String,
    logoUrl: String,
    alignEnd: Boolean,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (alignEnd) Arrangement.End else Arrangement.Start
    ) {
        if (!alignEnd) {
            ClubCrest(logoUrl = logoUrl, shortCode = shortCode)
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(
            text = name,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = if (alignEnd) TextAlign.End else TextAlign.Start,
            modifier = Modifier.weight(1f, fill = false)
        )
        if (alignEnd) {
            Spacer(modifier = Modifier.width(8.dp))
            ClubCrest(logoUrl = logoUrl, shortCode = shortCode)
        }
    }
}

@Composable
private fun ClubCrest(logoUrl: String, shortCode: String) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.size(30.dp)
    ) {
        if (logoUrl.isNotBlank()) {
            SubcomposeAsyncImage(
                model = logoUrl,
                contentDescription = shortCode,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(4.dp),
                error = {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = shortCode.take(3),
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            )
        } else {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = shortCode.take(3),
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun StandingsTableCard(
    rows: List<FootballStandingRow>,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("#", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.width(24.dp))
                Text("Club", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
                Text("P", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.width(26.dp))
                Text("W", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.width(26.dp))
                Text("GD", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.width(34.dp))
                Text("PTS", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.End, modifier = Modifier.width(34.dp))
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            rows.forEachIndexed { index, row ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${row.rank}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (row.rank <= 4) FontWeight.Bold else FontWeight.Normal,
                        color = if (row.rank == 1) EmeraldMatch else if (row.rank <= 4) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.width(24.dp)
                    )
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ClubCrest(logoUrl = row.teamLogoUrl, shortCode = row.teamShort)
                        Text(
                            text = row.teamName,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text("${row.played}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.width(26.dp))
                    Text("${row.won}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.width(26.dp))
                    Text(row.goalDiff, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.width(34.dp))
                    Text(
                        text = "${row.points}",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.End,
                        modifier = Modifier.width(34.dp)
                    )
                }
                if (index < rows.lastIndex) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                }
            }
        }
    }
}

@Composable
private fun EmptyFootballCard(
    title: String,
    subtitle: String
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = FontAwesomeIcons.Solid.Futbol,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(28.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun FootballHighlightCard(
    highlight: FootballHighlight,
    onWatchHighlight: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable { onWatchHighlight() }
            .testTag("football_highlight_card_${highlight.id}"),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        border = BorderStroke(1.dp, EmeraldMatch.copy(alpha = 0.45f))
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(156.dp)
                    .background(Color.Black)
            ) {
                if (highlight.thumbnailUrl.isNotBlank()) {
                    SubcomposeAsyncImage(
                        model = highlight.thumbnailUrl,
                        contentDescription = highlight.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f))
                            )
                        )
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = EmeraldMatch,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp)
                ) {
                    Text(
                        text = highlight.competition,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.Black,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.78f),
                    border = BorderStroke(1.5.dp, EmeraldMatch),
                    modifier = Modifier
                        .size(48.dp)
                        .align(Alignment.Center)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = FontAwesomeIcons.Solid.Play,
                            contentDescription = "Play match highlight",
                            tint = EmeraldMatch,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = highlight.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                val timeMeta = if (highlight.publishedAtMillis > 0L) {
                    "${highlight.sourceName} • ${NewsRepository.formatRelativeTime(highlight.publishedAtMillis)}"
                } else {
                    highlight.sourceName
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = timeMeta,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "Watch Recap →",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = EmeraldMatch
                    )
                }
            }
        }
    }
}
