package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.FootballHighlight
import com.example.model.FootballMatch
import com.example.model.FootballMatchDetailHelpers
import com.example.model.FootballMatchSummary
import com.example.model.LiveMatchChannel
import com.example.model.MatchDetailTab
import com.example.model.MatchDetailUiState
import com.example.model.MatchStatusPhase
import com.example.model.WatchPartyReaction
import com.example.ui.theme.CardSurface
import com.example.ui.theme.CharcoalBorder
import com.example.ui.theme.ElevatedSurface
import com.example.ui.theme.GoldContainer
import com.example.ui.theme.LiveGreen
import com.example.ui.theme.LiveGreenContainer
import com.example.ui.theme.PrimaryBackground
import com.example.ui.theme.PrimaryGold
import com.example.ui.theme.PrimaryText
import com.example.ui.theme.SecondaryText
import com.example.ui.theme.SubtleGold
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Regular
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.regular.Bell as RegularBell
import compose.icons.fontawesomeicons.solid.ArrowLeft
import compose.icons.fontawesomeicons.solid.Bell
import compose.icons.fontawesomeicons.solid.Futbol
import compose.icons.fontawesomeicons.solid.Play
import compose.icons.fontawesomeicons.solid.SyncAlt
import compose.icons.fontawesomeicons.solid.Trophy
import compose.icons.fontawesomeicons.solid.Tv
import compose.icons.fontawesomeicons.solid.Video

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FootballMatchDetailScreen(
    uiState: MatchDetailUiState,
    liveChannels: List<LiveMatchChannel> = emptyList(),
    isReminderArmed: Boolean = false,
    isSignedIn: Boolean = false,
    currentUserName: String = "",
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onSelectTab: (MatchDetailTab) -> Unit,
    onToggleReminder: (FootballMatch) -> Unit = {},
    onWatchLiveChannel: (LiveMatchChannel) -> Unit = {},
    onWatchHighlight: (FootballHighlight) -> Unit = {},
    onSendWatchPartyMessage: (String, WatchPartyReaction) -> Unit = { _, _ -> },
    onCheerWatchPartyMessage: (String) -> Unit = {},
    onPromptSignIn: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val activeMatch = uiState.summary?.match ?: uiState.match
    if (activeMatch == null) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .windowInsetsPadding(WindowInsets.statusBars),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                Button(onClick = onBack) {
                    Text("Back to Football Hub")
                }
            }
        }
        return
    }

    val summary = uiState.summary ?: FootballMatchSummary(match = activeMatch)
    val visibleTabs = remember(activeMatch.phase) {
        FootballMatchDetailHelpers.visibleTabsForMatch(activeMatch)
    }
    val selectedTab = if (uiState.selectedTab in visibleTabs) uiState.selectedTab else MatchDetailTab.SUMMARY
    val matchingChannel = remember(activeMatch, liveChannels) {
        findMatchingLiveChannel(activeMatch, liveChannels)
    }

    PullToRefreshBox(
        isRefreshing = uiState.isRefreshing,
        onRefresh = onRefresh,
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.navigationBars)
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("match_detail_list"),
            contentPadding = PaddingValues(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(key = "match_detail_top_bar") {
                MatchDetailTopBar(
                    leagueName = activeMatch.leagueName,
                    isUpcoming = activeMatch.phase == MatchStatusPhase.UPCOMING && activeMatch.kickoffEpochMillis > 0L,
                    isReminderArmed = isReminderArmed,
                    isRefreshing = uiState.isRefreshing,
                    onBack = onBack,
                    onToggleReminder = { onToggleReminder(activeMatch) },
                    onRefresh = onRefresh
                )
            }

            item(key = "match_detail_scoreboard") {
                MatchScoreboardHeroCard(
                    match = activeMatch,
                    summary = summary,
                    matchingChannel = matchingChannel,
                    onWatchLiveChannel = onWatchLiveChannel,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }

            if (uiState.errorMessage != null) {
                item(key = "match_detail_error_banner") {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                    ) {
                        Text(
                            text = uiState.errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }

            item(key = "match_detail_tabs") {
                MatchDetailTabRow(
                    tabs = visibleTabs,
                    selectedTab = selectedTab,
                    match = activeMatch,
                    summary = summary,
                    onSelectTab = onSelectTab
                )
            }

            item(key = "match_detail_active_content") {
                when (selectedTab) {
                    MatchDetailTab.SUMMARY -> MatchSummaryTabContent(
                        match = activeMatch,
                        summary = summary,
                        isLoading = uiState.isLoading,
                        watchPartyMessages = uiState.watchPartyMessages,
                        isSignedIn = isSignedIn,
                        currentUserName = currentUserName,
                        onSendWatchPartyMessage = onSendWatchPartyMessage,
                        onCheerWatchPartyMessage = onCheerWatchPartyMessage,
                        onPromptSignIn = onPromptSignIn,
                        onJumpToLineups = { onSelectTab(MatchDetailTab.LINEUPS) },
                        onJumpToHighlights = { onSelectTab(MatchDetailTab.HIGHLIGHTS) }
                    )
                    MatchDetailTab.LINEUPS -> MatchLineupsTabContent(
                        match = activeMatch,
                        summary = summary,
                        isLoading = uiState.isLoading
                    )
                    MatchDetailTab.HIGHLIGHTS -> MatchHighlightsTabContent(
                        match = activeMatch,
                        highlights = summary.relatedHighlights,
                        isExactMatch = summary.isExactHighlightMatch,
                        onWatchHighlight = onWatchHighlight
                    )
                    MatchDetailTab.STANDINGS -> MatchStandingsTabContent(
                        match = activeMatch,
                        standings = summary.standings,
                        isLoading = uiState.isLoading
                    )
                }
            }
        }
    }
}

@Composable
private fun MatchDetailTopBar(
    leagueName: String,
    isUpcoming: Boolean,
    isReminderArmed: Boolean,
    isRefreshing: Boolean,
    onBack: () -> Unit,
    onToggleReminder: () -> Unit,
    onRefresh: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("match_detail_back")
            ) {
                Icon(
                    imageVector = FontAwesomeIcons.Solid.ArrowLeft,
                    contentDescription = "Back to Football Hub",
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(18.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Match Center",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = leagueName,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            if (isUpcoming) {
                IconButton(
                    onClick = onToggleReminder,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("match_detail_remind_button")
                ) {
                    Icon(
                        imageVector = if (isReminderArmed) FontAwesomeIcons.Solid.Bell else FontAwesomeIcons.Regular.RegularBell,
                        contentDescription = if (isReminderArmed) "Remove match alert" else "Set match alert",
                        tint = if (isReminderArmed) PrimaryGold else SecondaryText,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
            IconButton(
                onClick = onRefresh,
                enabled = !isRefreshing,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("match_detail_refresh")
            ) {
                if (isRefreshing) {
                    CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                } else {
                    Icon(
                        imageVector = FontAwesomeIcons.Solid.SyncAlt,
                        contentDescription = "Refresh match",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun MatchScoreboardHeroCard(
    match: FootballMatch,
    summary: FootballMatchSummary,
    matchingChannel: LiveMatchChannel?,
    onWatchLiveChannel: (LiveMatchChannel) -> Unit,
    modifier: Modifier = Modifier
) {
    val isLive = match.phase == MatchStatusPhase.LIVE
    val isUpcoming = match.phase == MatchStatusPhase.UPCOMING
    val isPreMatchLineup = FootballMatchDetailHelpers.isPreMatchLineupWindow(match)
    val minsToKickoff = FootballMatchDetailHelpers.minutesUntilKickoff(match)

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = CardSurface),
        border = BorderStroke(
            width = if (isLive) 1.5.dp else 1.dp,
            color = if (isLive) LiveGreen.copy(alpha = 0.78f) else CharcoalBorder
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            if (isLive) LiveGreen.copy(alpha = 0.14f) else PrimaryGold.copy(alpha = 0.06f),
                            Color.Transparent
                        )
                    )
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = when {
                            isLive -> LiveGreenContainer
                            isPreMatchLineup -> GoldContainer
                            isUpcoming -> ElevatedSurface
                            else -> ElevatedSurface
                        },
                        border = BorderStroke(
                            1.dp,
                            when {
                                isLive -> LiveGreen.copy(alpha = 0.7f)
                                isPreMatchLineup -> SubtleGold
                                else -> CharcoalBorder
                            }
                        )
                    ) {
                        val badgeLabel = when {
                            isLive && match.clockLabel.isNotBlank() -> "LIVE • ${match.clockLabel}"
                            isLive -> "LIVE NOW"
                            isPreMatchLineup && minsToKickoff != null -> "LINEUPS IN • ${minsToKickoff}m TO KO"
                            else -> match.statusLabel
                        }
                        Text(
                            text = badgeLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = when {
                                isLive -> LiveGreen
                                isPreMatchLineup -> PrimaryGold
                                isUpcoming -> PrimaryGold
                                else -> SecondaryText
                            },
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }

                    if (match.broadcastLabel.isNotBlank()) {
                        Text(
                            text = "TV: ${match.broadcastLabel}",
                            style = MaterialTheme.typography.labelSmall,
                            color = SecondaryText
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ClubCrestSmall(
                            logoUrl = match.homeLogoUrl,
                            shortCode = match.homeShort,
                            sizeDp = 48
                        )
                        Text(
                            text = match.homeName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = PrimaryText,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = ElevatedSurface,
                        border = BorderStroke(
                            1.dp,
                            if (isLive) LiveGreen.copy(alpha = 0.65f) else CharcoalBorder
                        ),
                        modifier = Modifier.padding(horizontal = 10.dp)
                    ) {
                        Text(
                            text = if (isUpcoming) "VS" else "${match.homeScore}  :  ${match.awayScore}",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (isLive) LiveGreen else PrimaryText,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                        )
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ClubCrestSmall(
                            logoUrl = match.awayLogoUrl,
                            shortCode = match.awayShort,
                            sizeDp = 48
                        )
                        Text(
                            text = match.awayName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = PrimaryText,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                val metaParts = listOfNotNull(
                    match.venueName.takeIf { it.isNotBlank() },
                    summary.referee.takeIf { it.isNotBlank() }?.let { "Ref: $it" },
                    summary.attendance.takeIf { it.isNotBlank() }?.let { "Att: $it" }
                )
                if (metaParts.isNotEmpty()) {
                    Text(
                        text = metaParts.joinToString(" • "),
                        style = MaterialTheme.typography.labelSmall,
                        color = SecondaryText,
                        textAlign = TextAlign.Center
                    )
                }

                if (matchingChannel != null) {
                    Button(
                        onClick = { onWatchLiveChannel(matchingChannel) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = LiveGreen,
                            contentColor = PrimaryBackground
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Icon(
                            imageVector = FontAwesomeIcons.Solid.Tv,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Watch Live on ${matchingChannel.matchTitle}",
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = FontAwesomeIcons.Solid.Play,
                            contentDescription = null,
                            modifier = Modifier.size(11.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MatchDetailTabRow(
    tabs: List<MatchDetailTab>,
    selectedTab: MatchDetailTab,
    match: FootballMatch,
    summary: FootballMatchSummary,
    onSelectTab: (MatchDetailTab) -> Unit
) {
    LazyRow(
        modifier = Modifier.testTag("match_detail_tab_row"),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(tabs, key = { it.name }) { tab ->
            val selected = tab == selectedTab
            val icon = when (tab) {
                MatchDetailTab.SUMMARY -> FontAwesomeIcons.Solid.Futbol
                MatchDetailTab.LINEUPS -> FontAwesomeIcons.Solid.Tv
                MatchDetailTab.HIGHLIGHTS -> FontAwesomeIcons.Solid.Video
                MatchDetailTab.STANDINGS -> FontAwesomeIcons.Solid.Trophy
            }
            val badge = when (tab) {
                MatchDetailTab.SUMMARY -> summary.keyEvents.size.takeIf { it > 0 }?.toString()
                MatchDetailTab.LINEUPS -> if (summary.homeLineup != null || summary.awayLineup != null) "XI" else null
                MatchDetailTab.HIGHLIGHTS -> summary.relatedHighlights.size.takeIf { it > 0 }?.toString()
                MatchDetailTab.STANDINGS -> summary.standings.size.takeIf { it > 0 }?.toString()
            }
            val tag = when (tab) {
                MatchDetailTab.SUMMARY -> "match_tab_summary"
                MatchDetailTab.LINEUPS -> "match_tab_lineups"
                MatchDetailTab.HIGHLIGHTS -> "match_tab_highlights"
                MatchDetailTab.STANDINGS -> "match_tab_standings"
            }

            Surface(
                onClick = { onSelectTab(tab) },
                shape = RoundedCornerShape(12.dp),
                color = if (selected) PrimaryGold else CardSurface,
                border = BorderStroke(
                    width = 1.dp,
                    color = if (selected) PrimaryGold else CharcoalBorder
                ),
                modifier = Modifier
                    .height(48.dp)
                    .testTag(tag)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(horizontal = 13.dp)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (selected) PrimaryBackground else PrimaryGold,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = tab.label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) PrimaryBackground else PrimaryText
                    )
                    if (badge != null) {
                        Surface(
                            shape = CircleShape,
                            color = if (selected) PrimaryBackground.copy(alpha = 0.22f) else ElevatedSurface
                        ) {
                            Text(
                                text = badge,
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (selected) PrimaryBackground else PrimaryGold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun findMatchingLiveChannel(
    match: FootballMatch,
    channels: List<LiveMatchChannel>
): LiveMatchChannel? {
    val home = match.homeName.trim().lowercase()
    val away = match.awayName.trim().lowercase()
    return channels.firstOrNull { ch ->
        if (!ch.active) return@firstOrNull false
        val hay = "${ch.matchTitle} ${ch.homeTeam} ${ch.awayTeam}".lowercase()
        (home.length >= 4 && home in hay) || (away.length >= 4 && away in hay)
    }
}
