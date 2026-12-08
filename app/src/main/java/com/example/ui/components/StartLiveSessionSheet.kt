package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.unit.sp
import com.example.model.LiveQualityPreset
import com.example.model.LiveSessionFormat
import com.example.ui.theme.CardSurface
import com.example.ui.theme.CharcoalBorder
import com.example.ui.theme.ErrorContainer
import com.example.ui.theme.ErrorOnContainer
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.GoldContainer
import com.example.ui.theme.LiveGreen
import com.example.ui.theme.PrimaryBackground
import com.example.ui.theme.PrimaryGold
import com.example.ui.theme.PrimaryText
import com.example.ui.theme.SecondaryBackground
import com.example.ui.theme.SecondaryText
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.BroadcastTower
import compose.icons.fontawesomeicons.solid.ChevronDown
import compose.icons.fontawesomeicons.solid.ChevronUp
import compose.icons.fontawesomeicons.solid.Clock

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StartLiveSessionSheet(
    initialFormat: LiveSessionFormat = LiveSessionFormat.PODCAST_DESK,
    isSubmitting: Boolean = false,
    submitError: String? = null,
    onClearError: () -> Unit = {},
    onDismiss: () -> Unit,
    onCreateSession: (
        title: String,
        description: String,
        format: LiveSessionFormat,
        qualityPreset: LiveQualityPreset,
        streamUrl: String,
        agendaItems: List<String>,
        isPublic: Boolean,
        enableCameraOnStart: Boolean,
        startScheduled: Boolean
    ) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedFormat by remember(initialFormat) { mutableStateOf(initialFormat) }
    var selectedQuality by remember(initialFormat) {
        mutableStateOf(
            if (initialFormat == LiveSessionFormat.PODCAST_DESK) LiveQualityPreset.FHD_1080P
            else LiveQualityPreset.FHD_1080P
        )
    }
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var agendaText by remember(initialFormat) {
        mutableStateOf(
            when (initialFormat) {
                LiveSessionFormat.MEETING_ROOM -> "Roll Call & Welcome\nKey Agenda Updates\nAction Items & Q&A"
                LiveSessionFormat.ROUNDTABLE -> "Opening Topic\nGuest Perspectives\nAudience Open Floor"
                else -> "Welcome & Intro\nMain Studio Segment\nAudience Q&A"
            }
        )
    }
    var streamUrl by remember { mutableStateOf("") }
    var showAdvancedSource by remember { mutableStateOf(false) }
    var enableCameraOnStart by remember(initialFormat) {
        mutableStateOf(initialFormat == LiveSessionFormat.HD_VIDEO_CAST || initialFormat == LiveSessionFormat.ROUNDTABLE)
    }
    var isPublicRoom by remember(initialFormat) {
        mutableStateOf(initialFormat != LiveSessionFormat.MEETING_ROOM)
    }

    val cleanStreamUrl = streamUrl.trim()
    val streamUrlValid = cleanStreamUrl.isBlank() || cleanStreamUrl.startsWith("https://")
    val canSubmit = !isSubmitting && title.trim().isNotBlank() && streamUrlValid

    val parseAgenda: () -> List<String> = {
        agendaText
            .split('\n', ',')
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .take(8)
    }

    ModalBottomSheet(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        sheetState = sheetState,
        containerColor = SecondaryBackground,
        contentColor = PrimaryText
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Studio Launch Header
            val headerAccent = liveFormatAccent(selectedFormat)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = headerAccent.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, headerAccent.copy(alpha = 0.45f)),
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = liveFormatIcon(selectedFormat),
                            contentDescription = null,
                            tint = headerAccent,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Configure Live Broadcast",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = PrimaryText
                    )
                    Text(
                        text = "1080p Studio Camera • Real Mic Desk • Live Lounge",
                        style = MaterialTheme.typography.labelSmall,
                        color = headerAccent,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            if (!submitError.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = ErrorContainer,
                    border = BorderStroke(0.75.dp, ErrorRed.copy(alpha = 0.65f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = submitError,
                        style = MaterialTheme.typography.bodySmall,
                        color = ErrorOnContainer,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            // Stage Format Selector
            Text(
                text = "STAGE FORMAT",
                style = MaterialTheme.typography.labelSmall,
                fontSize = 10.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.sp,
                color = PrimaryGold
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LiveSessionFormat.entries.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        pair.forEach { format ->
                            val selected = selectedFormat == format
                            val accent = liveFormatAccent(format)
                            Surface(
                                onClick = {
                                    onClearError()
                                    selectedFormat = format
                                    when (format) {
                                        LiveSessionFormat.HD_VIDEO_CAST -> enableCameraOnStart = true
                                        LiveSessionFormat.PODCAST_DESK -> enableCameraOnStart = false
                                        LiveSessionFormat.ROUNDTABLE -> enableCameraOnStart = true
                                        LiveSessionFormat.MEETING_ROOM -> Unit
                                    }
                                },
                                shape = RoundedCornerShape(14.dp),
                                color = if (selected) accent.copy(alpha = 0.16f) else CardSurface,
                                border = BorderStroke(
                                    width = if (selected) 1.25.dp else 0.75.dp,
                                    color = if (selected) accent else CharcoalBorder
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("sheet_format_${format.id}")
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = liveFormatIcon(format),
                                            contentDescription = null,
                                            tint = if (selected) accent else SecondaryText,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Text(
                                            text = format.label,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = if (selected) accent else PrimaryText,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Text(
                                        text = format.tagline,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SecondaryText,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Broadcast Quality
            Text(
                text = "BROADCAST QUALITY",
                style = MaterialTheme.typography.labelSmall,
                fontSize = 10.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.sp,
                color = PrimaryGold
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LiveQualityPreset.entries.forEach { preset ->
                    val selected = selectedQuality == preset
                    Surface(
                        onClick = { selectedQuality = preset },
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) GoldContainer else CardSurface,
                        border = BorderStroke(
                            width = if (selected) 1.25.dp else 0.75.dp,
                            color = if (selected) PrimaryGold else CharcoalBorder
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("sheet_quality_${preset.id}")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = preset.specBadge,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (selected) PrimaryGold else PrimaryText,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = title,
                onValueChange = {
                    onClearError()
                    title = it
                },
                label = { Text("Session Title *") },
                placeholder = { Text("e.g., Kampala Creators Late Night Desk") },
                singleLine = true,
                enabled = !isSubmitting,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("sheet_title_input")
            )

            OutlinedTextField(
                value = description,
                onValueChange = {
                    onClearError()
                    description = it
                },
                label = { Text("Topic / Briefing Summary") },
                placeholder = { Text("What will speakers and audience discuss?") },
                minLines = 2,
                maxLines = 3,
                enabled = !isSubmitting,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("sheet_description_input")
            )

            OutlinedTextField(
                value = agendaText,
                onValueChange = { agendaText = it },
                label = { Text("Live Agenda Chapters (one per line)") },
                minLines = 2,
                maxLines = 4,
                enabled = !isSubmitting,
                modifier = Modifier.fillMaxWidth()
            )

            // Studio Controls Card
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = CardSurface,
                border = BorderStroke(1.dp, CharcoalBorder)
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "1080p Studio Camera",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = PrimaryText
                            )
                            Text(
                                text = if (enableCameraOnStart) {
                                    "Opens with live camera, 2025 filters & emoji AR"
                                } else {
                                    "Opens in Acoustic Audio Podcast Desk mode"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = SecondaryText
                            )
                        }
                        Switch(
                            checked = enableCameraOnStart,
                            onCheckedChange = { enableCameraOnStart = it },
                            enabled = !isSubmitting,
                            modifier = Modifier.testTag("sheet_camera_switch")
                        )
                    }

                    HorizontalDivider(
                        color = CharcoalBorder,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Public Stage",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = PrimaryText
                            )
                            Text(
                                text = if (isPublicRoom) {
                                    "Visible in SilverScreen Live Stage lobby"
                                } else {
                                    "Private room — visible only to you unless shared"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = SecondaryText
                            )
                        }
                        Switch(
                            checked = isPublicRoom,
                            onCheckedChange = { isPublicRoom = it },
                            enabled = !isSubmitting,
                            modifier = Modifier.testTag("sheet_public_switch")
                        )
                    }

                    HorizontalDivider(
                        color = CharcoalBorder,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showAdvancedSource = !showAdvancedSource }
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Optional External HLS/MP4 Video Feed",
                            style = MaterialTheme.typography.labelMedium,
                            color = SecondaryText,
                            fontWeight = FontWeight.Medium
                        )
                        Icon(
                            imageVector = if (showAdvancedSource) FontAwesomeIcons.Solid.ChevronUp else FontAwesomeIcons.Solid.ChevronDown,
                            contentDescription = "Toggle external feed URL",
                            tint = SecondaryText,
                            modifier = Modifier.size(12.dp)
                        )
                    }

                    AnimatedVisibility(
                        visible = showAdvancedSource,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        OutlinedTextField(
                            value = streamUrl,
                            onValueChange = { streamUrl = it },
                            label = { Text("HTTPS Stream URL (optional)") },
                            placeholder = { Text("https://example.com/live.m3u8") },
                            isError = !streamUrlValid,
                            supportingText = if (!streamUrlValid) {
                                { Text("Must start with https:// or leave blank") }
                            } else null,
                            singleLine = true,
                            enabled = !isSubmitting,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 6.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    enabled = canSubmit,
                    onClick = {
                        onCreateSession(
                            title.trim(),
                            description.trim(),
                            selectedFormat,
                            selectedQuality,
                            cleanStreamUrl,
                            parseAgenda(),
                            isPublicRoom,
                            enableCameraOnStart,
                            true
                        )
                    },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, CharcoalBorder),
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("sheet_schedule_button")
                ) {
                    Icon(
                        imageVector = FontAwesomeIcons.Solid.Clock,
                        contentDescription = null,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Schedule", fontWeight = FontWeight.SemiBold)
                }

                Button(
                    enabled = canSubmit,
                    onClick = {
                        onCreateSession(
                            title.trim(),
                            description.trim(),
                            selectedFormat,
                            selectedQuality,
                            cleanStreamUrl,
                            parseAgenda(),
                            isPublicRoom,
                            enableCameraOnStart,
                            false
                        )
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = LiveGreen,
                        contentColor = PrimaryBackground
                    ),
                    modifier = Modifier
                        .weight(1.35f)
                        .height(48.dp)
                        .testTag("sheet_go_live_button")
                ) {
                    if (isSubmitting) {
                        CircularProgressIndicator(
                            color = PrimaryBackground,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Launching...", fontWeight = FontWeight.Bold)
                    } else {
                        Icon(
                            imageVector = FontAwesomeIcons.Solid.BroadcastTower,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(7.dp))
                        Text("Go On Air", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
