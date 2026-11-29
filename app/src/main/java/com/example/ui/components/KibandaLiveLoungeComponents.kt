package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.KibandaMessage
import com.example.model.KibandaReactionType
import com.example.ui.theme.AmberHighlight
import com.example.ui.theme.AmberPrimary
import com.example.ui.theme.EmeraldMatch
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Regular
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.regular.TrashAlt
import compose.icons.fontawesomeicons.solid.Bolt
import compose.icons.fontawesomeicons.solid.Comments
import compose.icons.fontawesomeicons.solid.Fire
import compose.icons.fontawesomeicons.solid.Futbol
import compose.icons.fontawesomeicons.solid.Heart
import compose.icons.fontawesomeicons.solid.LaughBeam
import compose.icons.fontawesomeicons.solid.MicrophoneAlt
import compose.icons.fontawesomeicons.solid.PaperPlane
import compose.icons.fontawesomeicons.solid.ThumbsUp
import kotlinx.coroutines.launch

@Composable
fun KibandaReactionStrip(
    title: String,
    messages: List<KibandaMessage>,
    accentColor: Color,
    isSignedIn: Boolean,
    isPosting: Boolean,
    onQuickReact: (KibandaReactionType) -> Unit,
    onOpenLoungeSheet: () -> Unit,
    modifier: Modifier = Modifier
) {
    val quickReactions = remember {
        listOf(
            KibandaReactionType.GOAL,
            KibandaReactionType.FIRE,
            KibandaReactionType.VJ_CLASSIC,
            KibandaReactionType.LAUGH,
            KibandaReactionType.CLAP
        )
    }
    val recentPreview = remember(messages) { messages.takeLast(2) }

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.48f)),
        modifier = modifier.fillMaxWidth()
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
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = FontAwesomeIcons.Solid.Comments,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(16.dp)
                    )
                    Column {
                        Text(
                            text = "Kibanda Live Lounge",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (messages.isEmpty()) {
                                "React & cheer live with fans watching $title"
                            } else {
                                "${messages.size} live fan reactions in room"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                OutlinedButton(
                    onClick = onOpenLoungeSheet,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    border = BorderStroke(1.dp, accentColor),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("open_kibanda_lounge_button")
                ) {
                    Text(
                        text = if (messages.isNotEmpty()) "Chat (${messages.size})" else "Open Lounge",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = accentColor
                    )
                }
            }

            // Quick 1-Tap Kibanda Reaction Chips
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(quickReactions, key = { it.code }) { reaction ->
                    Surface(
                        onClick = { if (!isPosting) onQuickReact(reaction) },
                        shape = RoundedCornerShape(10.dp),
                        color = accentColor.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .height(40.dp)
                            .testTag("kibanda_quick_${reaction.code}")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(horizontal = 10.dp)
                        ) {
                            Icon(
                                imageVector = reactionIcon(reaction),
                                contentDescription = null,
                                tint = accentColor,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = reaction.badgeLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            if (recentPreview.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    recentPreview.forEach { msg ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    MaterialTheme.colorScheme.surfaceContainer,
                                    RoundedCornerShape(8.dp)
                                )
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = msg.senderName,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = accentColor
                            )
                            Text(
                                text = msg.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            if (msg.cheersCount > 0L) {
                                Text(
                                    text = "+${msg.cheersCount}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = EmeraldMatch
                                )
                            }
                        }
                    }
                }
            } else if (!isSignedIn) {
                Text(
                    text = "Sign in with Google to drop live match & VJ reactions.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun KibandaChatBottomSheet(
    roomTitle: String,
    roomSubtitle: String,
    messages: List<KibandaMessage>,
    currentUserId: String,
    isCuratorAdmin: Boolean,
    accentColor: Color,
    isPosting: Boolean,
    errorMessage: String?,
    onPostMessage: (KibandaReactionType, String) -> Unit,
    onCheerMessage: (KibandaMessage) -> Unit,
    onDeleteMessage: (KibandaMessage) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var inputText by remember { mutableStateOf("") }
    var selectedTag by remember { mutableStateOf(KibandaReactionType.CHAT) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val quickTags = remember {
        listOf(
            KibandaReactionType.GOAL,
            KibandaReactionType.FIRE,
            KibandaReactionType.VJ_CLASSIC,
            KibandaReactionType.LAUGH,
            KibandaReactionType.CLAP
        )
    }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            scope.launch {
                listState.animateScrollToItem(messages.size - 1)
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.82f)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .imePadding()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Kibanda Live Lounge",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = listOf(roomTitle, roomSubtitle).filter { it.isNotBlank() }.joinToString(" • "),
                        style = MaterialTheme.typography.bodySmall,
                        color = accentColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = accentColor.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.5f))
                ) {
                    Text(
                        text = "${messages.size} live",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = accentColor,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            // One-Tap Kibanda Reactions Row
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                quickTags.forEach { reaction ->
                    val tagged = selectedTag == reaction
                    Surface(
                        onClick = {
                            if (inputText.isBlank()) {
                                onPostMessage(reaction, "")
                            } else {
                                selectedTag = if (tagged) KibandaReactionType.CHAT else reaction
                            }
                        },
                        shape = RoundedCornerShape(10.dp),
                        color = if (tagged) accentColor else MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.55f)),
                        modifier = Modifier.testTag("sheet_react_${reaction.code}")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                imageVector = reactionIcon(reaction),
                                contentDescription = null,
                                tint = if (tagged) Color.Black else accentColor,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = reaction.badgeLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (tagged) Color.Black else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            if (!errorMessage.isNullOrBlank()) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (messages.isEmpty()) {
                    item(key = "kibanda_empty") {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = FontAwesomeIcons.Solid.Bolt,
                                    contentDescription = null,
                                    tint = accentColor,
                                    modifier = Modifier.size(22.dp)
                                )
                                Text(
                                    text = "Start the Kibanda vibe",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Tap any quick reaction above or post a comment as you watch together.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    items(messages.distinctBy { it.id }, key = { it.id }) { msg ->
                        val isMine = currentUserId.isNotBlank() && msg.userId == currentUserId
                        val canDelete = isMine || isCuratorAdmin
                        val timeText = remember(msg.createdAt) {
                            val millis = msg.createdAt?.toDate()?.time
                            if (millis != null) {
                                android.text.format.DateFormat.format("HH:mm", millis).toString()
                            } else {
                                "now"
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isMine) {
                                accentColor.copy(alpha = 0.12f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            },
                            border = BorderStroke(
                                1.dp,
                                if (isMine) accentColor.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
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
                                        Text(
                                            text = msg.senderName.ifBlank { "Fan" },
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isMine) accentColor else AmberHighlight,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (msg.reactionEnum != KibandaReactionType.CHAT) {
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = accentColor.copy(alpha = 0.18f)
                                            ) {
                                                Text(
                                                    text = msg.reactionEnum.badgeLabel,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = accentColor,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        text = timeText,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = msg.message,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedButton(
                                        onClick = { onCheerMessage(msg) },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                        border = BorderStroke(1.dp, EmeraldMatch.copy(alpha = 0.5f)),
                                        modifier = Modifier
                                            .height(34.dp)
                                            .testTag("cheer_message_${msg.id}")
                                    ) {
                                        Icon(
                                            imageVector = FontAwesomeIcons.Solid.ThumbsUp,
                                            contentDescription = "Cheer reaction",
                                            tint = EmeraldMatch,
                                            modifier = Modifier.size(11.dp)
                                        )
                                        Spacer(modifier = Modifier.width(5.dp))
                                        Text(
                                            text = if (msg.cheersCount > 0L) "${msg.cheersCount}" else "Cheer",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = EmeraldMatch
                                        )
                                    }
                                    if (canDelete) {
                                        Spacer(modifier = Modifier.width(4.dp))
                                        IconButton(
                                            onClick = { onDeleteMessage(msg) },
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .testTag("delete_kibanda_msg_${msg.id}")
                                        ) {
                                            Icon(
                                                imageVector = FontAwesomeIcons.Regular.TrashAlt,
                                                contentDescription = "Delete message",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { if (it.length <= KibandaMessage.MAX_MESSAGE_LEN) inputText = it },
                    placeholder = { Text("Cheer, react, or shout out your team...") },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("kibanda_chat_input"),
                    shape = RoundedCornerShape(24.dp),
                    singleLine = true
                )
                Button(
                    onClick = {
                        if (inputText.isNotBlank() && !isPosting) {
                            onPostMessage(selectedTag, inputText)
                            inputText = ""
                            selectedTag = KibandaReactionType.CHAT
                        }
                    },
                    enabled = inputText.isNotBlank() && !isPosting,
                    shape = CircleShape,
                    contentPadding = PaddingValues(0.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accentColor,
                        contentColor = Color.Black
                    ),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("kibanda_send_button")
                ) {
                    Icon(
                        imageVector = FontAwesomeIcons.Solid.PaperPlane,
                        contentDescription = "Send Kibanda reaction",
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
        }
    }
}

private fun reactionIcon(reaction: KibandaReactionType) = when (reaction) {
    KibandaReactionType.GOAL -> FontAwesomeIcons.Solid.Futbol
    KibandaReactionType.FIRE -> FontAwesomeIcons.Solid.Fire
    KibandaReactionType.VJ_CLASSIC -> FontAwesomeIcons.Solid.MicrophoneAlt
    KibandaReactionType.LAUGH -> FontAwesomeIcons.Solid.LaughBeam
    KibandaReactionType.CLAP -> FontAwesomeIcons.Solid.Heart
    KibandaReactionType.CHAT -> FontAwesomeIcons.Solid.Comments
}
