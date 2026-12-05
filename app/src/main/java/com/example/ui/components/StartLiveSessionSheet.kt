package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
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
import com.example.ui.theme.AmberPrimary
import com.example.ui.theme.EmeraldMatch
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.BroadcastTower
import compose.icons.fontawesomeicons.solid.Clock

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StartLiveSessionSheet(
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
    var selectedFormat by remember { mutableStateOf(LiveSessionFormat.PODCAST_DESK) }
    var selectedQuality by remember { mutableStateOf(LiveQualityPreset.FHD_1080P) }
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var agendaText by remember { mutableStateOf("Opening Remarks\nMain Discussion\nAudience Q&A") }
    var streamUrl by remember { mutableStateOf("") }
    var enableCameraOnStart by remember { mutableStateOf(true) }
    var isPublicRoom by remember { mutableStateOf(true) }

    val cleanStreamUrl = streamUrl.trim()
    val streamUrlValid = cleanStreamUrl.isBlank() || cleanStreamUrl.startsWith("https://")
    val canSubmit = title.trim().isNotBlank() && streamUrlValid

    val parseAgenda: () -> List<String> = {
        agendaText
            .split('\n', ',')
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .take(8)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = EmeraldMatch.copy(alpha = 0.16f)
                ) {
                    Icon(
                        imageVector = FontAwesomeIcons.Solid.BroadcastTower,
                        contentDescription = null,
                        tint = EmeraldMatch,
                        modifier = Modifier
                            .padding(10.dp)
                            .size(18.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Launch Studio Broadcast",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Free forever • 1080p Studio Camera, Podcast Desk & Live Lounge",
                        style = MaterialTheme.typography.labelSmall,
                        color = EmeraldMatch,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Text(
                text = "STAGE FORMAT",
                style = MaterialTheme.typography.labelSmall,
                fontSize = 10.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.sp,
                color = MaterialTheme.colorScheme.primary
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
                                    selectedFormat = format
                                    if (format == LiveSessionFormat.HD_VIDEO_CAST) {
                                        enableCameraOnStart = true
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) accent.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(
                                    width = if (selected) 1.25.dp else 0.75.dp,
                                    color = if (selected) accent else MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("sheet_format_${format.id}")
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = liveFormatIcon(format),
                                            contentDescription = null,
                                            tint = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Text(
                                            text = format.label,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = if (selected) accent else MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Text(
                                        text = format.tagline,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Text(
                text = "BROADCAST QUALITY",
                style = MaterialTheme.typography.labelSmall,
                fontSize = 10.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.sp,
                color = MaterialTheme.colorScheme.primary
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
                        color = if (selected) AmberPrimary.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(
                            width = if (selected) 1.25.dp else 0.75.dp,
                            color = if (selected) AmberPrimary else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("sheet_quality_${preset.id}")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 9.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = preset.specBadge,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (selected) AmberPrimary else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Session Title *") },
                placeholder = { Text("e.g., Kampala Creators Late Night Desk") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("sheet_title_input")
            )

            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text("Topic / Briefing Summary") },
                placeholder = { Text("What will speakers and audience discuss?") },
                minLines = 2,
                maxLines = 3,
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
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = streamUrl,
                onValueChange = { streamUrl = it },
                label = { Text("Optional External HLS/MP4 Feed (https://)") },
                placeholder = { Text("Leave blank to use CameraX & Acoustic Mic") },
                isError = !streamUrlValid,
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Start with 1080p Studio Camera",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Turn off for Acoustic Audio Podcast mode",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = enableCameraOnStart,
                            onCheckedChange = { enableCameraOnStart = it },
                            modifier = Modifier.testTag("sheet_camera_switch")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Public Stage",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Visible in SilverScreen Live Stage lobby",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = isPublicRoom,
                            onCheckedChange = { isPublicRoom = it },
                            modifier = Modifier.testTag("sheet_public_switch")
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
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
                    colors = ButtonDefaults.buttonColors(
                        containerColor = EmeraldMatch,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .weight(1.3f)
                        .height(48.dp)
                        .testTag("sheet_go_live_button")
                ) {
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
