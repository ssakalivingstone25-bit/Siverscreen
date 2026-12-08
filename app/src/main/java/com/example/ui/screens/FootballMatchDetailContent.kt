package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import com.example.data.repository.NewsRepository
import com.example.model.FootballHighlight
import com.example.model.FootballMatch
import com.example.model.FootballMatchDetailHelpers
import com.example.model.FootballMatchSummary
import com.example.model.FootballStandingRow
import com.example.model.MatchEventType
import com.example.model.MatchKeyEvent
import com.example.model.MatchPlayerSlot
import com.example.model.MatchStatPair
import com.example.model.MatchStatusPhase
import com.example.model.StandingTeamSide
import com.example.model.TeamMatchLineup
import com.example.model.WatchPartyMessage
import com.example.model.WatchPartyReaction
import com.example.notifications.FootballMatchReminderStore
import com.example.ui.components.WatchPartyChatCard
import com.example.ui.theme.AmberPrimary
import com.example.ui.theme.EmeraldMatch
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.PrimaryGold
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.Clock
import compose.icons.fontawesomeicons.solid.ExclamationTriangle
import compose.icons.fontawesomeicons.solid.Futbol
import compose.icons.fontawesomeicons.solid.Play
import compose.icons.fontawesomeicons.solid.SyncAlt
import compose.icons.fontawesomeicons.solid.Trophy
import compose.icons.fontawesomeicons.solid.Video

@Composable
internal fun MatchSummaryTabContent(
    match: FootballMatch,
    summary: FootballMatchSummary,
    isLoading: Boolean,
    watchPartyMessages: List<WatchPartyMessage> = emptyList(),
    isSignedIn: Boolean = false,
    currentUserName: String = "",
    onSendWatchPartyMessage: (String, WatchPartyReaction) -> Unit = { _, _ -> },
    onCheerWatchPartyMessage: (String) -> Unit = {},
    onPromptSignIn: () -> Unit = {},
    onJumpToLineups: () -> Unit,
    onJumpToHighlights: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (match.phase == MatchStatusPhase.FINISHED) {
            Surface(
                onClick = onJumpToHighlights,
                shape = MaterialTheme.shapes.medium,
                color = EmeraldMatch.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, EmeraldMatch.copy(alpha = 0.65f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("match_post_highlights_cta")
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = EmeraldMatch,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = FontAwesomeIcons.Solid.Video,
                                contentDescription = null,
                                tint = Color.Black,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Full-Time Match Highlights Ready",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (summary.isExactHighlightMatch) {
                                "Tap to watch official ${match.homeShort} vs ${match.awayShort} video recaps"
                            } else {
                                "Tap to view ${match.leagueName} match highlights"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = "Watch →",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = EmeraldMatch
                    )
                }
            }
        }

        if (match.phase == MatchStatusPhase.UPCOMING) {
            val minsLeft = FootballMatchDetailHelpers.minutesUntilKickoff(match)
            val lineupReady = summary.homeLineup != null || summary.awayLineup != null
            Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                border = BorderStroke(1.dp, AmberPrimary.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = FontAwesomeIcons.Solid.Clock,
                            contentDescription = null,
                            tint = AmberPrimary,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = when {
                                minsLeft != null && minsLeft <= 60L -> "Pre-Match Window • ${minsLeft}m to Kickoff"
                                else -> "Pre-Match Preview"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = AmberPrimary
                        )
                    }
                    Text(
                        text = if (lineupReady) {
                            "Confirmed starting lineups and tactical formations are ready for inspection."
                        } else {
                            "Live goal scorers, cards, and key events appear here as soon as the match kicks off. Starting lineups auto-open 45–60 minutes before kickoff."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = onJumpToLineups,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AmberPrimary,
                            contentColor = Color.Black
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Text(
                            text = if (lineupReady) "View Starting Lineups & Pitch →" else "Check Lineups & Squads",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // Key Match Events (Goal Scorers, Cards, Substitutions)
        Card(
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("match_summary_events_card")
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (match.phase == MatchStatusPhase.LIVE) "Live Match Timeline" else "Goals, Cards & Key Events",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (summary.keyEvents.isNotEmpty()) {
                        Text(
                            text = "${summary.keyEvents.size} events",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                if (summary.keyEvents.isEmpty()) {
                    Text(
                        text = when {
                            isLoading -> "Syncing live goal scorers, cards, and match incidents..."
                            match.phase == MatchStatusPhase.UPCOMING -> "No match events yet. Live goal scorers and cards stream automatically from kickoff."
                            else -> "No official goal or card timeline entries reported for this fixture."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    summary.keyEvents.forEachIndexed { idx, event ->
                        MatchKeyEventRow(
                            event = event,
                            homeShort = match.homeShort,
                            awayShort = match.awayShort
                        )
                        if (idx < summary.keyEvents.lastIndex) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                        }
                    }
                }
            }
        }

        // Team Statistics Comparison
        if (summary.teamStats.isNotEmpty()) {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("match_summary_stats_card")
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = match.homeShort,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = AmberPrimary
                        )
                        Text(
                            text = "Team Stats",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = match.awayShort,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = EmeraldMatch
                        )
                    }
                    summary.teamStats.forEach { stat ->
                        StatComparisonBar(stat = stat)
                    }
                }
            }
        }

        WatchPartyChatCard(
            roomId = WatchPartyMessage.matchRoomId(FootballMatchReminderStore.stableMatchKey(match)),
            targetTitle = "${match.homeShort} vs ${match.awayShort}",
            messages = watchPartyMessages,
            isSignedIn = isSignedIn,
            currentUserName = currentUserName,
            onSendMessage = onSendWatchPartyMessage,
            onCheerMessage = onCheerWatchPartyMessage,
            onPromptSignIn = onPromptSignIn
        )
    }
}

@Composable
private fun MatchKeyEventRow(
    event: MatchKeyEvent,
    homeShort: String,
    awayShort: String
) {
    val eventColor = when (event.type) {
        MatchEventType.GOAL, MatchEventType.PENALTY_GOAL -> EmeraldMatch
        MatchEventType.OWN_GOAL -> MaterialTheme.colorScheme.error
        MatchEventType.YELLOW_CARD -> AmberPrimary
        MatchEventType.RED_CARD -> MaterialTheme.colorScheme.error
        MatchEventType.SUBSTITUTION -> MaterialTheme.colorScheme.primary
        MatchEventType.VAR, MatchEventType.OTHER -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val typeBadge = when (event.type) {
        MatchEventType.GOAL -> "GOAL"
        MatchEventType.PENALTY_GOAL -> "PEN"
        MatchEventType.OWN_GOAL -> "OG"
        MatchEventType.YELLOW_CARD -> "YC"
        MatchEventType.RED_CARD -> "RC"
        MatchEventType.SUBSTITUTION -> "SUB"
        MatchEventType.VAR -> "VAR"
        MatchEventType.OTHER -> "INFO"
    }
    val teamBadge = if (event.isHomeTeam) homeShort else awayShort

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(6.dp),
            color = eventColor.copy(alpha = 0.16f),
            border = BorderStroke(1.dp, eventColor.copy(alpha = 0.5f)),
            modifier = Modifier.width(48.dp)
        ) {
            Text(
                text = event.minuteLabel,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.ExtraBold,
                color = eventColor,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(vertical = 4.dp, horizontal = 4.dp)
            )
        }

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                EventIndicatorChip(type = event.type, badgeText = typeBadge, color = eventColor)
                Text(
                    text = event.primaryPlayer,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
            }
            val subLine = buildString {
                append(teamBadge)
                if (event.secondaryPlayer.isNotBlank()) {
                    val relation = if (event.type == MatchEventType.SUBSTITUTION) "Off" else "Assist"
                    append(" • $relation: ${event.secondaryPlayer}")
                } else if (event.detailText.isNotBlank() && event.detailText != event.primaryPlayer) {
                    append(" • ${event.detailText}")
                }
            }
            Text(
                text = subLine,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun EventIndicatorChip(
    type: MatchEventType,
    badgeText: String,
    color: Color
) {
    when (type) {
        MatchEventType.YELLOW_CARD, MatchEventType.RED_CARD -> {
            Box(
                modifier = Modifier
                    .width(10.dp)
                    .height(14.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(color)
            )
        }
        MatchEventType.GOAL, MatchEventType.PENALTY_GOAL, MatchEventType.OWN_GOAL -> {
            Icon(
                imageVector = FontAwesomeIcons.Solid.Futbol,
                contentDescription = badgeText,
                tint = color,
                modifier = Modifier.size(13.dp)
            )
        }
        MatchEventType.SUBSTITUTION -> {
            Icon(
                imageVector = FontAwesomeIcons.Solid.SyncAlt,
                contentDescription = badgeText,
                tint = color,
                modifier = Modifier.size(12.dp)
            )
        }
        else -> {
            Surface(
                shape = RoundedCornerShape(4.dp),
                color = color.copy(alpha = 0.2f)
            ) {
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    color = color,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                )
            }
        }
    }
}

@Composable
private fun StatComparisonBar(stat: MatchStatPair) {
    val homeNum = stat.homeValue.replace("%", "").trim().toFloatOrNull() ?: 0f
    val awayNum = stat.awayValue.replace("%", "").trim().toFloatOrNull() ?: 0f
    val total = (homeNum + awayNum).takeIf { it > 0f } ?: 1f
    val homeFraction = (homeNum / total).coerceIn(0.08f, 0.92f)

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stat.homeValue,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = stat.label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = stat.awayValue,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainer),
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Box(
                modifier = Modifier
                    .weight(homeFraction)
                    .fillMaxSize()
                    .background(AmberPrimary)
            )
            Box(
                modifier = Modifier
                    .weight((1f - homeFraction).coerceAtLeast(0.08f))
                    .fillMaxSize()
                    .background(EmeraldMatch)
            )
        }
    }
}

@Composable
internal fun MatchLineupsTabContent(
    match: FootballMatch,
    summary: FootballMatchSummary,
    isLoading: Boolean,
    modifier: Modifier = Modifier
) {
    val hasHome = summary.homeLineup != null
    val hasAway = summary.awayLineup != null
    var showHomeSelected by remember(match.id, hasHome, hasAway) {
        mutableStateOf(hasHome || !hasAway)
    }

    val activeLineup: TeamMatchLineup? = if (showHomeSelected) {
        summary.homeLineup ?: summary.awayLineup
    } else {
        summary.awayLineup ?: summary.homeLineup
    }
    val activeAccent = if (showHomeSelected) AmberPrimary else EmeraldMatch

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (activeLineup == null) {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("match_lineups_pending_card")
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = FontAwesomeIcons.Solid.Clock,
                        contentDescription = null,
                        tint = AmberPrimary,
                        modifier = Modifier.size(26.dp)
                    )
                    Text(
                        text = if (isLoading) "Loading Official Lineups..." else "Lineups Not Announced Yet",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "Official starting XIs, visual pitch formation, and substitutes are published 45–60 minutes before kickoff and stay accessible throughout the match and full-time.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
            return
        }

        // Team Switcher Header with Formations
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val homeLabel = summary.homeLineup?.let { "${it.teamShort} (${it.formation})" }
                ?: match.homeShort
            val awayLabel = summary.awayLineup?.let { "${it.teamShort} (${it.formation})" }
                ?: match.awayShort

            LineupTeamSelectorChip(
                label = homeLabel,
                selected = showHomeSelected,
                accentColor = AmberPrimary,
                enabled = summary.homeLineup != null,
                onClick = { showHomeSelected = true },
                modifier = Modifier
                    .weight(1f)
                    .testTag("match_lineup_home_tab")
            )
            LineupTeamSelectorChip(
                label = awayLabel,
                selected = !showHomeSelected,
                accentColor = EmeraldMatch,
                enabled = summary.awayLineup != null,
                onClick = { showHomeSelected = false },
                modifier = Modifier
                    .weight(1f)
                    .testTag("match_lineup_away_tab")
            )
        }

        // Visual Pitch Formation Board
        PitchFormationBoard(
            lineup = activeLineup,
            accentColor = activeAccent,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("match_lineup_pitch_board")
        )

        if (activeLineup.coachName.isNotBlank()) {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Head Coach",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = activeLineup.coachName,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        // Bench / Substitutes List
        Card(
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("match_lineup_bench_list")
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${activeLineup.teamName} Substitutes",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${activeLineup.bench.size} on bench",
                        style = MaterialTheme.typography.labelSmall,
                        color = activeAccent,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                if (activeLineup.bench.isEmpty()) {
                    Text(
                        text = "Substitutes list unavailable for this team.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    activeLineup.bench.forEachIndexed { idx, player ->
                        BenchPlayerRow(player = player, accentColor = activeAccent)
                        if (idx < activeLineup.bench.lastIndex) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LineupTeamSelectorChip(
    label: String,
    selected: Boolean,
    accentColor: Color,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) accentColor.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) accentColor else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = modifier.height(48.dp)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 10.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun PitchFormationBoard(
    lineup: TeamMatchLineup,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val rows = remember(lineup.formation, lineup.starters) {
        FootballMatchDetailHelpers.arrangeFormationRows(lineup.formation, lineup.starters)
    }

    Card(
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, EmeraldMatch.copy(alpha = 0.55f)),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF0E2B1E)),
        modifier = modifier
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF0A2016))
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${lineup.teamName} • Starting XI",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = accentColor.copy(alpha = 0.2f),
                    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.7f))
                ) {
                    Text(
                        text = lineup.formation,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = accentColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(370.dp)
            ) {
                val widthDp = maxWidth
                val heightDp = maxHeight

                // Pitch markings Canvas
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val stripeCount = 8
                    val stripeH = size.height / stripeCount
                    for (s in 0 until stripeCount) {
                        drawRect(
                            color = if (s % 2 == 0) Color(0xFF133A28) else Color(0xFF103122),
                            topLeft = Offset(0f, s * stripeH),
                            size = Size(size.width, stripeH)
                        )
                    }

                    val lineColor = Color.White.copy(alpha = 0.28f)
                    val stroke = Stroke(width = 2.dp.toPx())
                    val inset = 12.dp.toPx()

                    // Outer touchline
                    drawRoundRect(
                        color = lineColor,
                        topLeft = Offset(inset, inset),
                        size = Size(size.width - inset * 2f, size.height - inset * 2f),
                        cornerRadius = CornerRadius(6.dp.toPx()),
                        style = stroke
                    )

                    // Top halfway line + half center circle (attacking towards top)
                    drawCircle(
                        color = lineColor,
                        radius = 44.dp.toPx(),
                        center = Offset(size.width / 2f, inset),
                        style = stroke
                    )

                    // Bottom 18-yard penalty area (defending goal at bottom)
                    val boxW = size.width * 0.52f
                    val boxH = size.height * 0.16f
                    drawRect(
                        color = lineColor,
                        topLeft = Offset((size.width - boxW) / 2f, size.height - inset - boxH),
                        size = Size(boxW, boxH),
                        style = stroke
                    )

                    // 6-yard goal area
                    val sixW = size.width * 0.24f
                    val sixH = size.height * 0.065f
                    drawRect(
                        color = lineColor,
                        topLeft = Offset((size.width - sixW) / 2f, size.height - inset - sixH),
                        size = Size(sixW, sixH),
                        style = stroke
                    )
                }

                // Players laid out from GK at bottom (row 0) up to Forwards at top (row lastIndex)
                val rowCount = rows.size.coerceAtLeast(1)
                rows.forEachIndexed { rowIdx, rowPlayers ->
                    // Reverse vertical ratio so GK (row 0) sits near bottom (0.86) and Forwards near top (0.14)
                    val yFraction = if (rowCount == 1) {
                        0.5f
                    } else {
                        0.86f - (rowIdx.toFloat() / (rowCount - 1).toFloat()) * 0.72f
                    }
                    val colCount = rowPlayers.size.coerceAtLeast(1)
                    rowPlayers.forEachIndexed { colIdx, player ->
                        val xFraction = (colIdx + 0.5f) / colCount.toFloat()
                        val nodeW = 68.dp
                        val nodeH = 54.dp
                        val xOffset = (widthDp * xFraction) - (nodeW / 2)
                        val yOffset = (heightDp * yFraction) - (nodeH / 2)

                        PitchPlayerBadge(
                            player = player,
                            accentColor = if (rowIdx == 0) PrimaryGold else accentColor,
                            modifier = Modifier
                                .offset(x = xOffset, y = yOffset)
                                .width(nodeW)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PitchPlayerBadge(
    player: MatchPlayerSlot,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Surface(
                shape = CircleShape,
                color = Color(0xFF0A1410),
                border = BorderStroke(2.dp, accentColor),
                modifier = Modifier.size(34.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = player.jerseyNumber.ifBlank { player.positionCode.take(2) },
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White
                    )
                }
            }
            if (player.goalsCount > 0) {
                Surface(
                    shape = CircleShape,
                    color = EmeraldMatch,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(14.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = if (player.goalsCount > 1) "${player.goalsCount}" else "G",
                            fontSize = 8.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.Black
                        )
                    }
                }
            } else if (player.redCard || player.yellowCard) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .width(8.dp)
                        .height(11.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(if (player.redCard) ErrorRed else AmberPrimary)
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(4.dp),
            color = Color.Black.copy(alpha = 0.72f)
        ) {
            val label = if (player.isCaptain) "${player.shortName} (C)" else player.shortName
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
            )
        }
    }
}

@Composable
private fun BenchPlayerRow(
    player: MatchPlayerSlot,
    accentColor: Color
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            shape = CircleShape,
            color = accentColor.copy(alpha = 0.16f),
            border = BorderStroke(1.dp, accentColor.copy(alpha = 0.5f)),
            modifier = Modifier.size(30.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = player.jerseyNumber.ifBlank { "-" },
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = accentColor
                )
            }
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = player.name,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val meta = listOfNotNull(
                player.positionCode.takeIf { it.isNotBlank() },
                player.subbedMinute.takeIf { it.isNotBlank() }?.let { "Subbed on $it" }
            ).joinToString(" • ")
            if (meta.isNotBlank()) {
                Text(
                    text = meta,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (player.goalsCount > 0) {
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = EmeraldMatch.copy(alpha = 0.18f)
            ) {
                Text(
                    text = "${player.goalsCount} Goal",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = EmeraldMatch,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                )
            }
        }
    }
}

@Composable
internal fun MatchHighlightsTabContent(
    match: FootballMatch,
    highlights: List<FootballHighlight>,
    isExactMatch: Boolean,
    onWatchHighlight: (FootballHighlight) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .testTag("match_highlights_list"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceVariant,
            border = BorderStroke(1.dp, EmeraldMatch.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = FontAwesomeIcons.Solid.Video,
                    contentDescription = null,
                    tint = EmeraldMatch,
                    modifier = Modifier.size(16.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isExactMatch) {
                            "${match.homeShort} vs ${match.awayShort} Official Highlights"
                        } else {
                            "Latest ${match.leagueName} Recaps"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (isExactMatch) {
                            "Post-match video highlights matched to this fixture."
                        } else {
                            "Full-match highlight reel pending broadcaster upload — enjoy related ${match.leagueName} highlights."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (highlights.isEmpty()) {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = FontAwesomeIcons.Solid.ExclamationTriangle,
                        contentDescription = null,
                        tint = AmberPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = "Highlights Uploading Soon",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Broadcasters usually publish official post-match recaps shortly after full time.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            highlights.forEach { highlight ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onWatchHighlight(highlight) }
                        .testTag("match_highlight_item_${highlight.id}"),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    border = BorderStroke(1.dp, EmeraldMatch.copy(alpha = 0.55f))
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp)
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
                                color = if (isExactMatch) EmeraldMatch else AmberPrimary,
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(10.dp)
                            ) {
                                Text(
                                    text = if (isExactMatch) "POST-MATCH RECAP" else highlight.competition,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.Black,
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
                                        contentDescription = "Play highlight",
                                        tint = EmeraldMatch,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                        Column(
                            modifier = Modifier.padding(12.dp),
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
                            val meta = if (highlight.publishedAtMillis > 0L) {
                                "${highlight.sourceName} • ${NewsRepository.formatRelativeTime(highlight.publishedAtMillis)}"
                            } else {
                                highlight.sourceName
                            }
                            Text(
                                text = meta,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun MatchStandingsTabContent(
    match: FootballMatch,
    standings: List<FootballStandingRow>,
    isLoading: Boolean,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (standings.isEmpty()) {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = FontAwesomeIcons.Solid.Trophy,
                        contentDescription = null,
                        tint = AmberPrimary,
                        modifier = Modifier.size(26.dp)
                    )
                    Text(
                        text = if (isLoading) "Loading Live League Standings..." else "League Table Unavailable",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Standings appear for supported league competitions (Premier League, UCL, Uganda PL, La Liga, Serie A, Bundesliga).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
            return
        }

        val homeStanding = standings.firstOrNull {
            FootballMatchDetailHelpers.matchStandingSide(it, match) == StandingTeamSide.HOME
        }
        val awayStanding = standings.firstOrNull {
            FootballMatchDetailHelpers.matchStandingSide(it, match) == StandingTeamSide.AWAY
        }

        if (homeStanding != null || awayStanding != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                homeStanding?.let { row ->
                    HighlightedTeamSummaryPill(
                        sideLabel = "HOME",
                        row = row,
                        accentColor = AmberPrimary,
                        modifier = Modifier.weight(1f)
                    )
                }
                awayStanding?.let { row ->
                    HighlightedTeamSummaryPill(
                        sideLabel = "AWAY",
                        row = row,
                        accentColor = EmeraldMatch,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("match_standings_table"),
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

                standings.forEachIndexed { index, row ->
                    val side = FootballMatchDetailHelpers.matchStandingSide(row, match)
                    val highlightColor = when (side) {
                        StandingTeamSide.HOME -> AmberPrimary
                        StandingTeamSide.AWAY -> EmeraldMatch
                        StandingTeamSide.NONE -> Color.Transparent
                    }
                    val rowModifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .let { mod ->
                            if (side != StandingTeamSide.NONE) {
                                mod.background(highlightColor.copy(alpha = 0.14f))
                            } else mod
                        }
                        .padding(vertical = 8.dp, horizontal = 4.dp)
                        .let { mod ->
                            when (side) {
                                StandingTeamSide.HOME -> mod.testTag("match_standing_row_home")
                                StandingTeamSide.AWAY -> mod.testTag("match_standing_row_away")
                                StandingTeamSide.NONE -> mod
                            }
                        }

                    Row(
                        modifier = rowModifier,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${row.rank}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (side != StandingTeamSide.NONE || row.rank <= 4) FontWeight.Bold else FontWeight.Normal,
                            color = when {
                                side != StandingTeamSide.NONE -> highlightColor
                                row.rank == 1 -> EmeraldMatch
                                row.rank <= 4 -> MaterialTheme.colorScheme.primary
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.width(24.dp)
                        )
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ClubCrestSmall(logoUrl = row.teamLogoUrl, shortCode = row.teamShort)
                            Text(
                                text = row.teamName,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = if (side != StandingTeamSide.NONE) FontWeight.Bold else FontWeight.Medium,
                                color = if (side != StandingTeamSide.NONE) highlightColor else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (side != StandingTeamSide.NONE) {
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = highlightColor.copy(alpha = 0.25f)
                                ) {
                                    Text(
                                        text = if (side == StandingTeamSide.HOME) "H" else "A",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = highlightColor,
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                    )
                                }
                            }
                        }
                        Text("${row.played}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.width(26.dp))
                        Text("${row.won}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.width(26.dp))
                        Text(row.goalDiff, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.width(34.dp))
                        Text(
                            text = "${row.points}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold,
                            color = if (side != StandingTeamSide.NONE) highlightColor else MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.End,
                            modifier = Modifier.width(34.dp)
                        )
                    }
                    if (index < standings.lastIndex) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                    }
                }
            }
        }
    }
}

@Composable
private fun HighlightedTeamSummaryPill(
    sideLabel: String,
    row: FootballStandingRow,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = accentColor.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.55f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = "$sideLabel • #${row.rank} IN TABLE",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.ExtraBold,
                color = accentColor
            )
            Text(
                text = row.teamName,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${row.points} pts • GD ${row.goalDiff} • ${row.played} P",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
internal fun ClubCrestSmall(logoUrl: String, shortCode: String, sizeDp: Int = 28) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.size(sizeDp.dp)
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
