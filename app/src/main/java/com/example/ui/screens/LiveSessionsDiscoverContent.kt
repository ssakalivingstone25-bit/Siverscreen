package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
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
import com.example.util.MediaShareHelper
import com.example.ui.components.SectionHeader
import com.example.ui.components.liveFormatAccent
import com.example.ui.components.liveFormatIcon
import com.example.ui.theme.AmberPrimary
import com.example.ui.theme.EmeraldMatch
import com.example.ui.viewmodel.LiveSessionsLobbyUiState
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.BroadcastTower
import compose.icons.fontawesomeicons.solid.Camera
import compose.icons.fontawesomeicons.solid.Clock
import compose.icons.fontawesomeicons.solid.Play
import compose.icons.fontawesomeicons.solid.Trash
import compose.icons.fontawesomeicons.solid.Users
import compose.icons.fontawesomeicons.solid.Video

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiveSessionsDiscoverContent(
    lobbyState: LiveSessionsLobbyUiState,
    currentUserId: String,
    activeSessionId: String?,
    onSelectFormatFilter: (LiveSessionFormat?) -> Unit,
    onOpenStartSessionSheet: () -> Unit,
    onOpenCameraBooth: () -> Unit = {},
    onEnterSession: (LiveSession) -> Unit,
    onDeleteSession: (LiveSession) -> Unit,
    onPlayLocalTake: (LocalStudioRecording) -> Unit,
    modifier: Modifier = Modifier
) {
    var inspectingPhoto by remember { mutableStateOf<LocalStudioRecording?>(null) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("live_stage_lobby_list"),
        contentPadding = PaddingValues(top = 6.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item(key = "live_stage_hero") {
            LiveStageStudioHeroCard(
                liveCount = lobbyState.liveNowSessions.size,
                takesCount = lobbyState.localTakes.size,
                onStartBroadcastClick = onOpenStartSessionSheet,
                onOpenCameraBoothClick = onOpenCameraBooth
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

        if (lobbyState.localTakes.isNotEmpty()) {
            item(key = "hdr_studio_takes") {
                SectionHeader(
                    title = "BOOTH GALLERY & STUDIO TAKES",
                    subtitle = "1080p filtered MP4 clips & HD Booth photos saved on device"
                )
            }
            items(lobbyState.localTakes, key = { "take_${it.id}" }) { take ->
                LocalStudioTakeCard(
                    take = take,
                    onPlay = {
                        if (take.isPhoto) inspectingPhoto = take else onPlayLocalTake(take)
                    }
                )
            }
        }

        val playableReplays = lobbyState.replaySessions.filter { it.hasPlayableBroadcastStream }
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

        if (lobbyState.liveNowSessions.isEmpty() &&
            lobbyState.upcomingSessions.isEmpty() &&
            lobbyState.localTakes.isEmpty()
        ) {
            item(key = "empty_live_stage") {
                EmptyLiveStageCard(onStartBroadcastClick = onOpenStartSessionSheet)
            }
        }
    }

    inspectingPhoto?.let { photo ->
        val ctx = LocalContext.current
        ModalBottomSheet(
            onDismissRequest = { inspectingPhoto = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                SubcomposeAsyncImage(
                    model = photo.contentUri,
                    contentDescription = photo.title,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(360.dp)
                        .clip(RoundedCornerShape(14.dp))
                )
                Text(
                    text = photo.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${photo.qualityLabel} • ${photo.formattedSize}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                    onClick = {
                        MediaShareHelper.shareLocalMedia(
                            context = ctx,
                            title = photo.title,
                            rawUriString = photo.contentUri,
                            isPhoto = true
                        )
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = EmeraldMatch,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("discover_share_photo_button")
                ) {
                    Text("Share HD Booth Photo", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun LiveStageStudioHeroCard(
    liveCount: Int,
    takesCount: Int,
    onStartBroadcastClick: () -> Unit,
    onOpenCameraBoothClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, EmeraldMatch.copy(alpha = 0.45f))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            EmeraldMatch.copy(alpha = 0.16f),
                            AmberPrimary.copy(alpha = 0.10f),
                            MaterialTheme.colorScheme.surfaceContainerLow
                        )
                    )
                )
                .padding(18.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = EmeraldMatch.copy(alpha = 0.2f),
                        border = BorderStroke(0.75.dp, EmeraldMatch.copy(alpha = 0.6f))
                    ) {
                        Text(
                            text = "FREE FOREVER • 1080p STUDIO",
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = EmeraldMatch,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }

                    Text(
                        text = "$liveCount On Air • $takesCount Takes",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Text(
                    text = stringResource(R.string.live_stage_headline),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Text(
                    text = stringResource(R.string.live_stage_subheadline),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onStartBroadcastClick,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = EmeraldMatch,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("live_stage_go_live_button")
                    ) {
                        Icon(
                            imageVector = FontAwesomeIcons.Solid.BroadcastTower,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.action_go_live),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }

                    OutlinedButton(
                        onClick = onOpenCameraBoothClick,
                        border = BorderStroke(1.25.dp, AmberPrimary),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("live_stage_open_camerabooth_button")
                    ) {
                        Icon(
                            imageVector = FontAwesomeIcons.Solid.Camera,
                            contentDescription = null,
                            tint = AmberPrimary,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "CameraBooth 2025",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = AmberPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FormatFilterChip(
    label: String,
    selected: Boolean,
    accent: androidx.compose.ui.graphics.Color,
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
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(
            width = if (isCurrentlyJoined) 1.25.dp else 0.75.dp,
            color = if (isCurrentlyJoined) EmeraldMatch else accent.copy(alpha = 0.4f)
        )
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
                Text(
                    text = "Agenda: $activeChapter (${session.agendaItems.size} chapters)",
                    style = MaterialTheme.typography.labelSmall,
                    color = accent,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = FontAwesomeIcons.Solid.Users,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = "${session.hostName.ifBlank { "Host" }} • ${session.participantCount} on stage",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Button(
                    onClick = onEnter,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isCurrentlyJoined) EmeraldMatch else accent,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    shape = MaterialTheme.shapes.small,
                    contentPadding = PaddingValues(horizontal = 14.dp),
                    modifier = Modifier
                        .height(40.dp)
                        .testTag("enter_session_${session.id}")
                ) {
                    Text(
                        text = if (isCurrentlyJoined) {
                            "Rejoin Stage"
                        } else if (session.status == LiveSessionStatus.ENDED) {
                            stringResource(R.string.action_watch_replay)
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
    onPlay: () -> Unit
) {
    Surface(
        onClick = onPlay,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .testTag("local_take_${take.id}"),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (take.isPhoto) {
                SubcomposeAsyncImage(
                    model = take.contentUri,
                    contentDescription = take.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(8.dp))
                )
            } else {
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
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = EmeraldMatch.copy(alpha = 0.16f)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = if (take.isPhoto) FontAwesomeIcons.Solid.Camera else FontAwesomeIcons.Solid.Play,
                        contentDescription = null,
                        tint = EmeraldMatch,
                        modifier = Modifier.size(11.dp)
                    )
                    Text(
                        text = if (take.isPhoto) "View" else stringResource(R.string.action_watch_replay),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = EmeraldMatch
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyLiveStageCard(
    onStartBroadcastClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(48.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = FontAwesomeIcons.Solid.Clock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Text(
                text = "No Live Stages On Air Yet",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Be the first to open a 1080p Studio Podcast, Roundtable, or Meeting Room with live chapters & emoji lounge.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(2.dp))
            Button(
                onClick = onStartBroadcastClick,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier.height(44.dp)
            ) {
                Text("Open First Stage", fontWeight = FontWeight.Bold)
            }
        }
    }
}
