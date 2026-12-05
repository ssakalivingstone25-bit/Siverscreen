package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.ChatEmojiCatalog
import com.example.model.ChatEmojiCategory
import com.example.model.WatchPartyMessage
import com.example.model.WatchPartyReaction
import com.example.ui.theme.AmberHighlight
import com.example.ui.theme.AmberPrimary
import com.example.ui.theme.EmeraldMatch
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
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
    fillAvailableHeight: Boolean = false,
    headerEyebrow: String = "KIBANDA LIVE WATCH PARTY",
    signedOutHint: String = "Sign in with Google to view live Kibanda reactions and chat with fellow fans.",
    emptyStateHint: String = "Room is open — write a message or drop an emoji!",
    signInButtonText: String = "Sign in with Google to Join Watch Party",
    modifier: Modifier = Modifier
) {
    var textInput by remember(roomId) { mutableStateOf("") }
    var showEmojiPicker by remember(roomId) { mutableStateOf(false) }
    var selectedCategory by remember(roomId) { mutableStateOf(ChatEmojiCategory.REACTIONS) }

    val appendEmoji: (String) -> Unit = { emoji ->
        if (textInput.length + emoji.length <= 280) {
            textInput += emoji
        }
    }

    val canSend = textInput.trim().isNotEmpty()

    Card(
        modifier = modifier
            .fillMaxWidth()
            .then(if (fillAvailableHeight) Modifier.fillMaxSize() else Modifier)
            .testTag("watch_party_chat_card"),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (fillAvailableHeight) Modifier.fillMaxSize() else Modifier)
                .padding(if (fillAvailableHeight) 12.dp else 16.dp),
            verticalArrangement = Arrangement.spacedBy(if (fillAvailableHeight) 8.dp else 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = headerEyebrow,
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
                    .then(
                        if (fillAvailableHeight) Modifier.weight(1f)
                        else Modifier.height(170.dp)
                    )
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
                                text = signedOutHint,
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
                                text = emptyStateHint,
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
                        text = signInButtonText,
                        fontWeight = FontWeight.Bold
                    )
                }
            } else {
                // Quick Real Unicode Emoji Strip (tapping inserts directly into the message)
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("watch_party_quick_emojis"),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    items(ChatEmojiCatalog.quickBarEmojis, key = { it }) { emoji ->
                        Surface(
                            onClick = { appendEmoji(emoji) },
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .size(width = 44.dp, height = 38.dp)
                                .semantics { contentDescription = "Insert emoji $emoji" }
                                .testTag("watch_party_quick_emoji_$emoji")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = emoji,
                                    fontSize = 18.sp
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
                            Text("Message as $hintName...", fontSize = 13.sp)
                        },
                        trailingIcon = {
                            IconButton(
                                onClick = { showEmojiPicker = !showEmojiPicker },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("watch_party_emoji_toggle")
                            ) {
                                Text(
                                    text = if (showEmojiPicker) "⌨️" else "😀",
                                    fontSize = 18.sp
                                )
                            }
                        },
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("watch_party_input_field"),
                        maxLines = 3,
                        textStyle = MaterialTheme.typography.bodyMedium
                    )
                    IconButton(
                        enabled = canSend,
                        onClick = {
                            val trimmed = textInput.trim()
                            if (trimmed.isNotEmpty()) {
                                val inferredReaction = WatchPartyReaction.inferFromText(trimmed)
                                onSendMessage(trimmed, inferredReaction)
                                textInput = ""
                                showEmojiPicker = false
                            }
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(
                                if (canSend) EmeraldMatch else MaterialTheme.colorScheme.surfaceContainerHigh,
                                CircleShape
                            )
                            .testTag("watch_party_send_button")
                    ) {
                        Icon(
                            imageVector = FontAwesomeIcons.Solid.PaperPlane,
                            contentDescription = "Send watch party message",
                            tint = if (canSend) Color.Black else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                // Expandable Real Emoji Picker Drawer (below input row like native messaging apps)
                AnimatedVisibility(
                    visible = showEmojiPicker,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("watch_party_emoji_picker")
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                ChatEmojiCategory.entries.forEach { category ->
                                    val selected = selectedCategory == category
                                    Surface(
                                        onClick = { selectedCategory = category },
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (selected) AmberPrimary.copy(alpha = 0.2f) else Color.Transparent,
                                        border = BorderStroke(
                                            width = if (selected) 1.dp else 0.5.dp,
                                            color = if (selected) AmberPrimary else MaterialTheme.colorScheme.outlineVariant
                                        ),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
                                            horizontalArrangement = Arrangement.Center,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "${category.iconEmoji} ${category.label}",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                color = if (selected) AmberHighlight else MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }

                            WrappingFlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalSpacing = 4.dp,
                                verticalSpacing = 4.dp,
                                centerRows = true
                            ) {
                                ChatEmojiCatalog.emojisFor(selectedCategory).forEach { emoji ->
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable { appendEmoji(emoji) }
                                            .semantics { contentDescription = "Pick emoji $emoji" }
                                            .testTag("watch_party_picker_emoji_$emoji")
                                    ) {
                                        Text(
                                            text = emoji,
                                            fontSize = 22.sp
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
                        Text(
                            text = reaction.emoji,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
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
                        Text(
                            text = "❤️",
                            fontSize = 11.sp
                        )
                        Text(
                            text = if (message.cheersCount > 0) "${message.cheersCount}" else "Like",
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

private fun reactionAccentColor(reaction: WatchPartyReaction): Color = when (reaction) {
    WatchPartyReaction.CHAT -> AmberHighlight
    WatchPartyReaction.GOAL -> EmeraldMatch
    WatchPartyReaction.FIRE -> AmberPrimary
    WatchPartyReaction.VJ_CLASSIC -> AmberHighlight
    WatchPartyReaction.LAUGH -> AmberPrimary
    WatchPartyReaction.CLAP -> EmeraldMatch
}
