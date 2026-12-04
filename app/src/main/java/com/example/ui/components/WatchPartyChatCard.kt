package com.example.ui.components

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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.WatchPartyMessage
import com.example.model.WatchPartyReaction
import com.example.ui.theme.AmberHighlight
import com.example.ui.theme.AmberPrimary
import com.example.ui.theme.EmeraldMatch
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.CommentDots
import compose.icons.fontawesomeicons.solid.Fire
import compose.icons.fontawesomeicons.solid.Futbol
import compose.icons.fontawesomeicons.solid.Hands
import compose.icons.fontawesomeicons.solid.Heart
import compose.icons.fontawesomeicons.solid.LaughBeam
import compose.icons.fontawesomeicons.solid.MicrophoneAlt
import compose.icons.fontawesomeicons.solid.PaperPlane

@Composable
fun WatchPartyChatCard(
    roomId: String,
    targetTitle: String,
    messages: List<WatchPartyMessage>,
    isSignedIn: Boolean,
    currentUserName: String,
    onSendMessage: (text: String, reaction: WatchPartyReaction) -> Unit,
    onCheerMessage: (messageId: String) -> Unit = {},
    onPromptSignIn: () -> Unit,
    modifier: Modifier = Modifier
) {
    var textInput by remember(roomId) { mutableStateOf("") }
    var selectedReaction by remember(roomId) { mutableStateOf(WatchPartyReaction.CHAT) }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("watch_party_chat_card"),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "KIBANDA LIVE WATCH PARTY",
                        style = MaterialTheme.typography.labelSmall,
                        letterSpacing = 1.sp,
                        fontWeight = FontWeight.Bold,
                        color = EmeraldMatch
                    )
                    Text(
                        text = targetTitle.ifBlank { "Live Room" },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = EmeraldMatch.copy(alpha = 0.14f),
                    border = BorderStroke(0.75.dp, EmeraldMatch.copy(alpha = 0.45f))
                ) {
                    Text(
                        text = "${messages.size} live",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = EmeraldMatch,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .padding(10.dp)
            ) {
                when {
                    !isSignedIn -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Sign in with Google to view live Kibanda reactions and chat with fellow fans.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    messages.isEmpty() -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Room is open — drop the first reaction or comment!",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    else -> {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("watch_party_messages_list"),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(vertical = 2.dp)
                        ) {
                            items(
                                items = messages,
                                key = { it.id.ifBlank { "${it.userId}_${it.createdAt?.seconds}_${it.message}" } }
                            ) { msg ->
                                WatchPartyMessageBubble(
                                    message = msg,
                                    onCheer = {
                                        if (msg.id.isNotBlank()) onCheerMessage(msg.id)
                                    }
                                )
                            }
                        }
                    }
                }
            }

            if (!isSignedIn) {
                Button(
                    onClick = onPromptSignIn,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AmberPrimary,
                        contentColor = Color.Black
                    ),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("watch_party_signin_button")
                ) {
                    Text(
                        text = "Sign in with Google to Join Watch Party",
                        fontWeight = FontWeight.Bold
                    )
                }
            } else {
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    items(WatchPartyReaction.entries, key = { it.code }) { reaction ->
                        val isSelected = selectedReaction == reaction
                        val accent = reactionAccentColor(reaction)
                        Surface(
                            onClick = { selectedReaction = reaction },
                            shape = RoundedCornerShape(10.dp),
                            color = if (isSelected) accent.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(
                                width = if (isSelected) 1.dp else 0.5.dp,
                                color = if (isSelected) accent else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier.height(34.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier.padding(horizontal = 10.dp)
                            ) {
                                Icon(
                                    imageVector = reactionIcon(reaction),
                                    contentDescription = null,
                                    tint = if (isSelected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = reaction.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSelected) accent else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = textInput,
                        onValueChange = { if (it.length <= 280) textInput = it },
                        placeholder = {
                            val hintName = currentUserName.trim().takeIf { it.isNotBlank() } ?: "Fan"
                            Text("Comment as $hintName...", fontSize = 13.sp)
                        },
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("watch_party_input_field"),
                        maxLines = 2,
                        textStyle = MaterialTheme.typography.bodyMedium
                    )
                    IconButton(
                        onClick = {
                            val trimmed = textInput.trim()
                            val outboundText = trimmed.ifBlank { selectedReaction.defaultQuickMessage }
                            onSendMessage(outboundText, selectedReaction)
                            textInput = ""
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(48.dp)
                            .background(EmeraldMatch, CircleShape)
                            .testTag("watch_party_send_button")
                    ) {
                        Icon(
                            imageVector = FontAwesomeIcons.Solid.PaperPlane,
                            contentDescription = "Send watch party message",
                            tint = Color.Black,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WatchPartyMessageBubble(
    message: WatchPartyMessage,
    onCheer: () -> Unit
) {
    val reaction = WatchPartyReaction.fromCode(message.reactionType)
    val accent = reactionAccentColor(reaction)
    val initials = message.senderName.trim()
        .split(" ")
        .filter { it.isNotBlank() }
        .take(2)
        .joinToString("") { it.first().uppercaseChar().toString() }
        .ifBlank { "FF" }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Top
    ) {
        Surface(
            shape = CircleShape,
            color = accent.copy(alpha = 0.16f),
            border = BorderStroke(0.5.dp, accent.copy(alpha = 0.45f)),
            modifier = Modifier.size(30.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = initials,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = accent
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = message.senderName.ifBlank { "Film Fan" },
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = AmberHighlight,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (reaction != WatchPartyReaction.CHAT) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = accent.copy(alpha = 0.14f)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Icon(
                                imageVector = reactionIcon(reaction),
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(10.dp)
                            )
                            Text(
                                text = reaction.label,
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = accent
                            )
                        }
                    }
                }
            }
            if (message.message.isNotBlank()) {
                Text(
                    text = message.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                Surface(
                    onClick = onCheer,
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Icon(
                            imageVector = FontAwesomeIcons.Solid.Heart,
                            contentDescription = "Cheer message",
                            tint = AmberPrimary,
                            modifier = Modifier.size(10.dp)
                        )
                        Text(
                            text = if (message.cheersCount > 0) "${message.cheersCount}" else "Cheer",
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

private fun reactionIcon(reaction: WatchPartyReaction): ImageVector = when (reaction) {
    WatchPartyReaction.CHAT -> FontAwesomeIcons.Solid.CommentDots
    WatchPartyReaction.GOAL -> FontAwesomeIcons.Solid.Futbol
    WatchPartyReaction.FIRE -> FontAwesomeIcons.Solid.Fire
    WatchPartyReaction.VJ_CLASSIC -> FontAwesomeIcons.Solid.MicrophoneAlt
    WatchPartyReaction.LAUGH -> FontAwesomeIcons.Solid.LaughBeam
    WatchPartyReaction.CLAP -> FontAwesomeIcons.Solid.Hands
}

private fun reactionAccentColor(reaction: WatchPartyReaction): Color = when (reaction) {
    WatchPartyReaction.CHAT -> AmberHighlight
    WatchPartyReaction.GOAL -> EmeraldMatch
    WatchPartyReaction.FIRE -> AmberPrimary
    WatchPartyReaction.VJ_CLASSIC -> AmberHighlight
    WatchPartyReaction.LAUGH -> AmberPrimary
    WatchPartyReaction.CLAP -> EmeraldMatch
}
