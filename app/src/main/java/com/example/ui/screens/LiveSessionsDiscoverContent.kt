package com.example.ui.screens

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import com.example.R
import com.example.model.LiveSession
import com.example.model.LiveSessionFormat
import com.example.model.LiveSessionStatus
import com.example.model.LocalStudioRecording
import com.example.ui.components.SectionHeader
import com.example.ui.components.liveFormatAccent
import com.example.ui.components.liveFormatIcon
import com.example.ui.theme.AmberPrimary
import com.example.ui.theme.EmeraldMatch
import com.example.ui.theme.VioletGlow
import com.example.ui.viewmodel.LiveSessionsLobbyUiState
import com.example.util.MediaShareHelper
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.BroadcastTower
import compose.icons.fontawesomeicons.solid.Play
import compose.icons.fontawesomeicons.solid.ShareAlt
import compose.icons.fontawesomeicons.solid.Trash
import compose.icons.fontawesomeicons.solid.Users
import compose.icons.fontawesomeicons.solid.Video
import java.util.Locale

@Composable
fun LiveSessionsDiscoverContent(
    lobbyState: LiveSessionsLobbyUiState,
    currentUserId: String,
    activeSessionId: String?,
    onSelectFormatFilter: (LiveSessionFormat?) -> Unit,
    onOpenStartSessionSheet: (LiveSessionFormat?) -> Unit,
    onEnterSession: (LiveSession) -> Unit,
    onDeleteSession: (LiveSession) -> Unit,
    onPlayLocalTake: (LocalStudioRecording) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val playableReplays = lobbyState.replaySessions.filter { it.hasPlayableBroadcastStream }
    val showQuickFormatGrid = lobbyState.liveNowSessions.isEmpty() && lobbyState.upcomingSessions.isEmpty()

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("live_stage_lobby_list"),
        contentPadding = PaddingValues(top = 6.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item(key = "live_stage_hero") {
            LiveStageStudioHeroCard(
                liveCount = lobbyState.liveNowSessions.size,
                takesCount = lobbyState.localTakes.size,
                isSignedIn = lobbyState.isSignedIn,
                onStartBroadcastClick = { onOpenStartSessionSheet(lobbyState.selectedFormatFilter) }
            )
        }

        item(key = "live_format_filters") {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item(key = "filter_all") {
                    val selected = lobbyState.selectedFormatFilter == null
                    FormatFilterChip(
                        label = "All Stages",
                        selected = selected,
                        accent = MaterialTheme.colorScheme.primary,
                        onClick = { onSelectFormatFilter(null) },
                        testTag = "live_filter_all"
                    )
                }
                items(LiveSessionFormat.entries, key = { it.id }) { format ->
                    FormatFilterChip(
                        label = format.label,
                        selected = lobbyState.selectedFormatFilter == format,
                        accent = liveFormatAccent(format),
                        onClick = { onSelectFormatFilter(format) },
                        testTag = "live_filter_${format.id}"
                    )
                }
            }
        }

        if (lobbyState.liveNowSessions.isNotEmpty()) {
            item(key = "hdr_on_air") {
                SectionHeader(
                    title = "ON AIR NOW",
                    subtitle = "${lobbyState.liveNowSessions.size} live studio ${if (lobbyState.liveNowSessions.size == 1) "broadcast" else "broadcasts"}"
                )
            }
            items(lobbyState.liveNowSessions, key = { "live_${it.id}" }) { session ->
                LiveSessionLobbyCard(
                    session = session,
                    isHost = currentUserId.isNotBlank() && session.hostId == currentUserId,
                    isCurrentlyJoined = activeSessionId == session.id,
                    onEnter = { onEnterSession(session) },
                    onDelete = { onDeleteSession(session) }
                )
            }
        }

        if (lobbyState.upcomingSessions.isNotEmpty()) {
            item(key = "hdr_upcoming") {
                SectionHeader(
                    title = "SCHEDULED BRIEFINGS",
                    subtitle = "Tap to prep stage or queue agenda topics"
                )
            }
            items(lobbyState.upcomingSessions, key = { "sched_${it.id}" }) { session ->
                LiveSessionLobbyCard(
                    session = session,
                    isHost = currentUserId.isNotBlank() && session.hostId == currentUserId,
                    isCurrentlyJoined = activeSessionId == session.id,
                    onEnter = { onEnterSession(session) },
                    onDelete = { onDeleteSession(session) }
                )
            }
        }

        if (showQuickFormatGrid) {
            item(key = "hdr_studio_formats") {
                SectionHeader(
                    title = "STUDIO FORMATS",
                    subtitle = "Tap a template to open your stage pre-configured"
                )
            }
            item(key = "studio_format_grid") {
                StudioQuickLaunchGrid(
                    selectedFilter = lobbyState.selectedFormatFilter,
                    onLaunchFormat = { format -> onOpenStartSessionSheet(format) }
                )
            }
        }

        if (lobbyState.localTakes.isNotEmpty()) {
            item(key = "hdr_studio_takes") {
                SectionHeader(
                    title = "SAVED STUDIO BROADCASTS",
                    subtitle = "1080p & 720p filtered MP4 takes saved on device"
                )
            }
            items(lobbyState.localTakes, key = { "take_${it.id}" }) { take ->
                LocalStudioTakeCard(
                    take = take,
                    onPlay = { onPlayLocalTake(take) },
                    onShare = {
                        MediaShareHelper.shareLocalMedia(
                            context = context,
                            title = take.title,
                            rawUriString = take.contentUri,
                            isPhoto = false
                        )
                    }
                )
            }
        }

        if (playableReplays.isNotEmpty()) {
            item(key = "hdr_replays") {
                SectionHeader(
                    title = "RECENT REPLAYS",
                    subtitle = "Watch past HD broadcasts & live lounge discussions"
                )
            }
            items(playableReplays, key = { "replay_${it.id}" }) { session ->
                LiveSessionLobbyCard(
                    session = session,
                    isHost = currentUserId.isNotBlank() && session.hostId == currentUserId,
                    isCurrentlyJoined = activeSessionId == session.id,
                    onEnter = { onEnterSession(session) },
                    onDelete = { onDeleteSession(session) }
                )
            }
        }
    }
}

@Composable
private fun LiveStageStudioHeroCard(
    liveCount: Int,
    takesCount: Int,
    isSignedIn: Boolean,
    onStartBroadcastClick: () -> Unit
) {
    val pulseTransition = rememberInfiniteTransition(label = "hero_live_pulse")
    val liveDotAlpha by pulseTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(950, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "live_dot"
    )

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(
            width = 1.dp,
            brush = Brush.linearGradient(
                colors = listOf(
                    EmeraldMatch.copy(alpha = 0.55f),
                    AmberPrimary.copy(alpha = 0.45f)
                )
            )
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            EmeraldMatch.copy(alpha = 0.14f),
                            VioletGlow.copy(alpha = 0.08f),
                            MaterialTheme.colorScheme.surfaceContainerLow
                        )
                    )
                )
                .padding(18.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = CircleShape,
                        color = EmeraldMatch.copy(alpha = 0.16f),
                        border = BorderStroke(0.75.dp, EmeraldMatch.copy(alpha = 0.55f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .alpha(if (liveCount > 0) liveDotAlpha else 1f)
                                    .clip(CircleShape)
                                    .background(EmeraldMatch)
                            )
                            Text(
                                text = if (liveCount > 0) "$liveCount ON AIR NOW" else "1080p HD BROADCAST STUDIO",
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.6.sp,
                                color = EmeraldMatch
                            )
                        }
                    }

                    Text(
                        text = "$takesCount Saved ${if (takesCount == 1) "Take" else "Takes"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = AmberPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(R.string.live_stage_headline),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.live_stage_subheadline),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Studio Capabilities Strip
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("1080p Cam", "48kHz Mic", "2025 FX & AR").forEach { spec ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier.padding(vertical = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = spec,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                Button(
                    onClick = onStartBroadcastClick,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isSignedIn) EmeraldMatch else AmberPrimary,
                        contentColor = Color.Black
                    ),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("live_stage_go_live_button")
                ) {
                    Icon(
                        imageVector = FontAwesomeIcons.Solid.BroadcastTower,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(
                            if (isSignedIn) R.string.action_go_live else R.string.action_sign_in_go_live
                        ),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun StudioQuickLaunchGrid(
    selectedFilter: LiveSessionFormat?,
    onLaunchFormat: (LiveSessionFormat) -> Unit
) {
    val formatsToShow = if (selectedFilter != null) {
        listOf(selectedFilter)
    } else {
        LiveSessionFormat.entries
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        formatsToShow.chunked(2).forEach { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                pair.forEach { format ->
                    val accent = liveFormatAccent(format)
                    Surface(
                        onClick = { onLaunchFormat(format) },
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(0.75.dp, accent.copy(alpha = 0.42f)),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("studio_quick_launch_${format.id}")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            accent.copy(alpha = 0.12f),
                                            Color.Transparent
                                        )
                                    )
                                )
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = accent.copy(alpha = 0.18f),
                                    border = BorderStroke(0.75.dp, accent.copy(alpha = 0.5f)),
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = liveFormatIcon(format),
                                            contentDescription = null,
                                            tint = accent,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = "Launch",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = accent
                                )
                            }

                            Text(
                                text = format.label,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )

                            Text(
                                text = format.tagline,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                lineHeight = 15.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                if (pair.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun FormatFilterChip(
    label: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (selected) accent.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(
            width = if (selected) 1.dp else 0.75.dp,
            color = if (selected) accent else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier.testTag(testTag)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
        )
    }
}

@Composable
private fun LiveSessionLobbyCard(
    session: LiveSession,
    isHost: Boolean,
    isCurrentlyJoined: Boolean,
    onEnter: () -> Unit,
    onDelete: () -> Unit
) {
    val accent = liveFormatAccent(session.format)
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .testTag("live_session_card_${session.id}"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(
            width = if (isCurrentlyJoined) 1.5.dp else 0.85.dp,
            color = if (isCurrentlyJoined) EmeraldMatch else accent.copy(alpha = 0.42f)
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (session.status == LiveSessionStatus.LIVE) {
                            EmeraldMatch.copy(alpha = 0.18f)
                        } else {
                            AmberPrimary.copy(alpha = 0.16f)
                        }
                    ) {
                        Text(
                            text = session.status.badgeText,
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (session.status == LiveSessionStatus.LIVE) EmeraldMatch else AmberPrimary,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = accent.copy(alpha = 0.14f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = liveFormatIcon(session.format),
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(10.dp)
                            )
                            Text(
                                text = session.format.label,
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = accent
                            )
                        }
                    }
                    Text(
                        text = session.qualityPreset.specBadge,
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (isHost) {
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("delete_session_${session.id}")
                    ) {
                        Icon(
                            imageVector = FontAwesomeIcons.Solid.Trash,
                            contentDescription = "Delete stage session",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = session.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (session.description.isNotBlank()) {
                    Text(
                        text = session.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (session.agendaItems.isNotEmpty()) {
                val activeChapter = session.agendaItems.getOrNull(session.activeAgendaIndex)
                    ?: session.agendaItems.first()
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = accent.copy(alpha = 0.10f)
                ) {
                    Text(
                        text = "Topic ${session.activeAgendaIndex + 1}/${session.agendaItems.size}: $activeChapter",
                        style = MaterialTheme.typography.labelSmall,
                        color = accent,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(accent.copy(alpha = 0.18f))
                            .border(0.75.dp, accent.copy(alpha = 0.5f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        if (session.hostPhotoUrl.startsWith("https://")) {
                            SubcomposeAsyncImage(
                                model = session.hostPhotoUrl,
                                contentDescription = session.hostName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Text(
                                text = session.hostName.trim().take(1).uppercase(Locale.US).ifBlank { "H" },
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = accent
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = session.hostName.ifBlank { "SilverScreen Host" },
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = FontAwesomeIcons.Solid.Users,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(10.dp)
                            )
                            Text(
                                text = "${session.participantCount} on stage",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Button(
                    onClick = onEnter,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isCurrentlyJoined) EmeraldMatch else accent,
                        contentColor = Color.Black
                    ),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    modifier = Modifier
                        .height(42.dp)
                        .testTag("enter_session_${session.id}")
                ) {
                    Text(
                        text = if (isCurrentlyJoined) {
                            "Rejoin"
                        } else if (session.status == LiveSessionStatus.ENDED) {
                            "Watch Replay"
                        } else {
                            stringResource(R.string.action_join_stage)
                        },
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun LocalStudioTakeCard(
    take: LocalStudioRecording,
    onPlay: () -> Unit,
    onShare: () -> Unit
) {
    Surface(
        onClick = onPlay,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .testTag("local_take_${take.id}"),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = EmeraldMatch.copy(alpha = 0.16f),
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = FontAwesomeIcons.Solid.Video,
                        contentDescription = null,
                        tint = EmeraldMatch,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = take.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${take.qualityLabel} • ${take.formattedDuration} • ${take.formattedSize}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(
                onClick = onShare,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("share_take_${take.id}")
            ) {
                Icon(
                    imageVector = FontAwesomeIcons.Solid.ShareAlt,
                    contentDescription = stringResource(R.string.cd_share_take),
                    tint = AmberPrimary,
                    modifier = Modifier.size(15.dp)
                )
            }
            Surface(
                shape = RoundedCornerShape(9.dp),
                color = EmeraldMatch.copy(alpha = 0.18f)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = FontAwesomeIcons.Solid.Play,
                        contentDescription = null,
                        tint = EmeraldMatch,
                        modifier = Modifier.size(11.dp)
                    )
                    Text(
                        text = "Watch",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = EmeraldMatch
                    )
                }
            }
        }
    }
}
