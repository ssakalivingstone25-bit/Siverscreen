package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.model.LiveMatchChannel
import com.example.ui.theme.CardSurface
import com.example.ui.theme.CharcoalBorder
import com.example.ui.theme.ElevatedSurface
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.LiveGreen
import com.example.ui.theme.PrimaryBackground
import com.example.ui.theme.PrimaryGold
import com.example.ui.theme.PrimaryText
import com.example.ui.theme.SecondaryBackground
import com.example.ui.theme.SecondaryText
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.BroadcastTower
import compose.icons.fontawesomeicons.solid.Edit
import compose.icons.fontawesomeicons.solid.Eye
import compose.icons.fontawesomeicons.solid.EyeSlash
import compose.icons.fontawesomeicons.solid.Play
import compose.icons.fontawesomeicons.solid.Plus
import compose.icons.fontawesomeicons.solid.Trash
import compose.icons.fontawesomeicons.solid.Tv

@Composable
fun LiveChannelsStudioCard(
    channels: List<LiveMatchChannel>,
    onAddChannel: () -> Unit,
    onTestPlayChannel: (LiveMatchChannel) -> Unit,
    onEditChannel: (LiveMatchChannel) -> Unit,
    onToggleActive: (LiveMatchChannel) -> Unit,
    onDeleteChannel: (LiveMatchChannel) -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = CardSurface),
        border = BorderStroke(1.dp, CharcoalBorder)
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
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = FontAwesomeIcons.Solid.Tv,
                        contentDescription = null,
                        tint = LiveGreen,
                        modifier = Modifier.size(16.dp)
                    )
                    Column {
                        Text(
                            text = "Live Broadcast Channels",
                            style = MaterialTheme.typography.titleMedium,
                            color = PrimaryText
                        )
                        Text(
                            text = "${channels.count { it.active }} live in Discover & Football Hub • ${channels.size} total",
                            style = MaterialTheme.typography.labelSmall,
                            color = SecondaryText
                        )
                    }
                }
                Button(
                    onClick = onAddChannel,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = LiveGreen,
                        contentColor = PrimaryBackground
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("studio_add_live_channel_button")
                ) {
                    Icon(
                        imageVector = FontAwesomeIcons.Solid.Plus,
                        contentDescription = null,
                        modifier = Modifier.size(12.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Add Broadcast", fontWeight = FontWeight.Bold)
                }
            }

            if (channels.isEmpty()) {
                Text(
                    text = "Add a live HLS (.m3u8), DASH (.mpd), or MP4 stream URL so viewers can watch it immediately in Discover → Live Broadcasts and Football Hub.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SecondaryText
                )
            } else {
                channels.forEach { channel ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = SecondaryBackground,
                        border = BorderStroke(
                            1.dp,
                            if (channel.active) LiveGreen.copy(alpha = 0.5f)
                            else CharcoalBorder
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = if (channel.active && channel.liveNow) LiveGreen else ElevatedSurface
                                ) {
                                    Text(
                                        text = when {
                                            channel.active && channel.liveNow -> "LIVE NOW"
                                            channel.active -> "ACTIVE"
                                            else -> "HIDDEN"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (channel.active && channel.liveNow) PrimaryBackground else SecondaryText,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                    )
                                }
                                Text(
                                    text = channel.competition,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = PrimaryGold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Text(
                                text = channel.matchTitle,
                                style = MaterialTheme.typography.titleSmall,
                                color = PrimaryText,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = channel.streamUrl,
                                style = MaterialTheme.typography.bodySmall,
                                color = SecondaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedButton(
                                    onClick = { onTestPlayChannel(channel) },
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, CharcoalBorder),
                                    contentPadding = PaddingValues(horizontal = 10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                ) {
                                    Icon(
                                        imageVector = FontAwesomeIcons.Solid.Play,
                                        contentDescription = null,
                                        modifier = Modifier.size(11.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Test", maxLines = 1)
                                }

                                OutlinedButton(
                                    onClick = { onToggleActive(channel) },
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, CharcoalBorder),
                                    contentPadding = PaddingValues(horizontal = 10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                ) {
                                    Icon(
                                        imageVector = if (channel.active) FontAwesomeIcons.Solid.EyeSlash else FontAwesomeIcons.Solid.Eye,
                                        contentDescription = null,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(if (channel.active) "Hide" else "Go Live", maxLines = 1)
                                }

                                IconButton(
                                    onClick = { onEditChannel(channel) },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(
                                        imageVector = FontAwesomeIcons.Solid.Edit,
                                        contentDescription = "Edit channel",
                                        tint = PrimaryText,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }

                                IconButton(
                                    onClick = { onDeleteChannel(channel) },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(
                                        imageVector = FontAwesomeIcons.Solid.Trash,
                                        contentDescription = "Delete channel",
                                        tint = ErrorRed,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun LiveMatchChannelEditorDialog(
    initial: LiveMatchChannel?,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        matchTitle: String,
        competition: String,
        homeTeam: String,
        awayTeam: String,
        streamUrl: String,
        qualityLabel: String,
        kickoffInfo: String,
        liveNow: Boolean,
        active: Boolean
    ) -> Unit
) {
    var matchTitle by remember(initial?.id) { mutableStateOf(initial?.matchTitle.orEmpty()) }
    var competition by remember(initial?.id) { mutableStateOf(initial?.competition ?: "Uganda Premier League") }
    var homeTeam by remember(initial?.id) { mutableStateOf(initial?.homeTeam.orEmpty()) }
    var awayTeam by remember(initial?.id) { mutableStateOf(initial?.awayTeam.orEmpty()) }
    var streamUrl by remember(initial?.id) { mutableStateOf(initial?.streamUrl.orEmpty()) }
    var qualityLabel by remember(initial?.id) { mutableStateOf(initial?.qualityLabel ?: "HD Live") }
    var kickoffInfo by remember(initial?.id) { mutableStateOf(initial?.kickoffInfo ?: "LIVE NOW") }
    var liveNow by remember(initial?.id) { mutableStateOf(initial?.liveNow ?: true) }
    var active by remember(initial?.id) { mutableStateOf(initial?.active ?: true) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            shape = RoundedCornerShape(20.dp),
            color = SecondaryBackground,
            border = BorderStroke(1.dp, CharcoalBorder)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = FontAwesomeIcons.Solid.BroadcastTower,
                        contentDescription = null,
                        tint = LiveGreen,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (initial == null) "Add Live Broadcast Channel" else "Edit Live Broadcast Channel",
                        style = MaterialTheme.typography.titleLarge,
                        color = PrimaryText
                    )
                }

                OutlinedTextField(
                    value = matchTitle,
                    onValueChange = { matchTitle = it },
                    label = { Text("Broadcast / Match Title *") },
                    placeholder = { Text("e.g. Weekend Premier Live or NBS Sport") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = competition,
                    onValueChange = { competition = it },
                    label = { Text("Category / Competition *") },
                    placeholder = { Text("e.g. Live TV, Sports, UPL, Champions League") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = homeTeam,
                        onValueChange = { homeTeam = it },
                        label = { Text("Home / Host (Optional)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = awayTeam,
                        onValueChange = { awayTeam = it },
                        label = { Text("Away / Guest (Optional)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                OutlinedTextField(
                    value = streamUrl,
                    onValueChange = { streamUrl = it },
                    label = { Text("HTTPS Stream URL (.m3u8 / .mpd / .mp4) *") },
                    placeholder = { Text("https://...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = qualityLabel,
                        onValueChange = { qualityLabel = it },
                        label = { Text("Quality") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = kickoffInfo,
                        onValueChange = { kickoffInfo = it },
                        label = { Text("Status / Kickoff") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Mark as Live Now", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Highlights channel with a green LIVE badge",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = liveNow, onCheckedChange = { liveNow = it })
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Visible to Viewers", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Shows immediately in Discover → Live Broadcasts & Football Hub",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = active, onCheckedChange = { active = it })
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Cancel")
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        enabled = !isSaving && matchTitle.isNotBlank() && streamUrl.isNotBlank(),
                        onClick = {
                            onSave(
                                matchTitle,
                                competition,
                                homeTeam,
                                awayTeam,
                                streamUrl,
                                qualityLabel,
                                kickoffInfo,
                                liveNow,
                                active
                            )
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = LiveGreen,
                            contentColor = PrimaryBackground
                        ),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text(if (isSaving) "Saving..." else "Save Channel", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
