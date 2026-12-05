package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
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
import com.example.model.LiveSessionParticipant
import com.example.model.StageRole
import com.example.ui.theme.AmberPrimary
import com.example.ui.theme.CoralError
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.EmeraldMatch
import com.example.ui.theme.VioletGlow
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.BroadcastTower
import compose.icons.fontawesomeicons.solid.CheckCircle
import compose.icons.fontawesomeicons.solid.Microphone
import compose.icons.fontawesomeicons.solid.MicrophoneAlt
import compose.icons.fontawesomeicons.solid.Star
import compose.icons.fontawesomeicons.solid.SyncAlt
import compose.icons.fontawesomeicons.solid.Times
import compose.icons.fontawesomeicons.solid.Users
import compose.icons.fontawesomeicons.solid.Video
import compose.icons.fontawesomeicons.solid.VolumeMute
import java.util.Locale

fun liveFormatAccent(format: LiveSessionFormat): Color = when (format) {
    LiveSessionFormat.PODCAST_DESK -> AmberPrimary
    LiveSessionFormat.HD_VIDEO_CAST -> EmeraldMatch
    LiveSessionFormat.ROUNDTABLE -> VioletGlow
    LiveSessionFormat.MEETING_ROOM -> ElectricBlue
}

fun liveFormatIcon(format: LiveSessionFormat): ImageVector = when (format) {
    LiveSessionFormat.PODCAST_DESK -> FontAwesomeIcons.Solid.MicrophoneAlt
    LiveSessionFormat.HD_VIDEO_CAST -> FontAwesomeIcons.Solid.Video
    LiveSessionFormat.ROUNDTABLE -> FontAwesomeIcons.Solid.Users
    LiveSessionFormat.MEETING_ROOM -> FontAwesomeIcons.Solid.BroadcastTower
}

@Composable
fun AcousticHarmonicStageCanvas(
    session: LiveSession,
    micLevel: Float,
    spectrumBands: List<Float>,
    isMuted: Boolean,
    hasAudioPermission: Boolean,
    modifier: Modifier = Modifier
) {
    val accent = liveFormatAccent(session.format)
    val transition = rememberInfiniteTransition(label = "acoustic_stage")
    val ambientPulse by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.85f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "ambient_pulse"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        accent.copy(alpha = if (isMuted) 0.10f else 0.22f),
                        MaterialTheme.colorScheme.surfaceContainerLow,
                        MaterialTheme.colorScheme.background
                    )
                )
            )
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val bands = if (spectrumBands.isEmpty()) List(28) { 0.08f } else spectrumBands
            val count = bands.size
            val slotW = (w * 0.82f) / count.coerceAtLeast(1)
            val barW = (slotW * 0.56f).coerceAtLeast(3f)
            val startX = (w - slotW * count) / 2f
            val centerY = h * 0.54f
            val maxBarHeight = h * 0.48f

            bands.forEachIndexed { idx, rawAmp ->
                val amp = if (isMuted) {
                    0.07f + 0.04f * ambientPulse * ((idx % 3) * 0.35f)
                } else {
                    rawAmp.coerceIn(0.08f, 1f)
                }
                val barH = (maxBarHeight * amp).coerceAtLeast(8f)
                val x = startX + idx * slotW + (slotW - barW) / 2f
                val topY = centerY - barH / 2f
                val alpha = if (isMuted) 0.35f else (0.55f + 0.45f * amp)

                drawRoundRect(
                    color = accent.copy(alpha = alpha),
                    topLeft = Offset(x, topY),
                    size = Size(barW, barH),
                    cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                )
            }
        }

        // Top HUD metadata bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.84f),
                border = BorderStroke(0.75.dp, accent.copy(alpha = 0.45f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = liveFormatIcon(session.format),
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(11.dp)
                    )
                    Text(
                        text = "${session.qualityPreset.specBadge} • ACOUSTIC DESK",
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = accent
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.84f)
            ) {
                Text(
                    text = when {
                        isMuted -> "MIC MUTED"
                        !hasAudioPermission -> "STANDBY"
                        else -> "INPUT ${(micLevel * 100).toInt()}%"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isMuted) MaterialTheme.colorScheme.onSurfaceVariant else EmeraldMatch,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }

        // Bottom caption
        Text(
            text = session.description.ifBlank { session.format.tagline },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(horizontal = 14.dp, vertical = 10.dp)
        )
    }
}

@Composable
fun ViewfinderHudOverlay(
    qualityBadge: String,
    isRecording: Boolean,
    recordingSeconds: Long,
    hasTorchUnit: Boolean,
    torchEnabled: Boolean,
    linearZoom: Float = 0f,
    captureMode: com.example.model.CameraBoothCaptureMode = com.example.model.CameraBoothCaptureMode.CONTINUOUS,
    isBakingFilter: Boolean = false,
    onSelectZoom: (Float) -> Unit = {},
    onSelectCaptureMode: (com.example.model.CameraBoothCaptureMode) -> Unit = {},
    onFlipCamera: () -> Unit,
    onToggleTorch: () -> Unit,
    modifier: Modifier = Modifier
) {
    val formattedRec = String.format(
        Locale.US,
        "%02d:%02d",
        recordingSeconds / 60L,
        recordingSeconds % 60L
    )
    val recTransition = rememberInfiniteTransition(label = "rec_dot_pulse")
    val recAlpha by recTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(650, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "rec_alpha"
    )

    Box(modifier = modifier.fillMaxSize()) {
        // Subtle top & bottom gradient scrims for crisp legibility over live video
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Black.copy(alpha = 0.68f), Color.Transparent)
                    )
                )
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.68f))
                    )
                )
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f)
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color.Black.copy(alpha = 0.68f),
                    border = BorderStroke(0.75.dp, EmeraldMatch.copy(alpha = 0.65f))
                ) {
                    Text(
                        text = qualityBadge,
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = EmeraldMatch,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }

                if (isRecording) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = CoralError.copy(alpha = 0.92f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = recAlpha))
                            )
                            Text(
                                text = "REC $formattedRec",
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White
                            )
                        }
                    }
                } else if (isBakingFilter) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = AmberPrimary.copy(alpha = 0.90f)
                    ) {
                        Text(
                            text = "SAVING FX...",
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.Black,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // Top-right camera lens flip + torch
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (hasTorchUnit) {
                    Surface(
                        onClick = onToggleTorch,
                        shape = CircleShape,
                        color = if (torchEnabled) AmberPrimary else Color.Black.copy(alpha = 0.62f),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("studio_torch_button")
                    ) {
                        Box(
                            modifier = Modifier.size(36.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = FontAwesomeIcons.Solid.Star,
                                contentDescription = "Toggle camera flash light",
                                tint = if (torchEnabled) Color.Black else Color.White,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }

                Surface(
                    onClick = onFlipCamera,
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.62f),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("studio_flip_camera_button")
                ) {
                    Box(
                        modifier = Modifier.size(36.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = FontAwesomeIcons.Solid.SyncAlt,
                            contentDescription = stringResource(R.string.cd_flip_camera),
                            tint = Color.White,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }

        // Bottom camera studio controls: Zoom presets + Recording Clip Length selector
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                val zoomPresets = listOf(0f to "1x", 0.35f to "1.5x", 0.7f to "2x")
                zoomPresets.forEach { (zoomVal, label) ->
                    val active = kotlin.math.abs(linearZoom - zoomVal) < 0.16f
                    Surface(
                        onClick = { onSelectZoom(zoomVal) },
                        shape = CircleShape,
                        color = if (active) AmberPrimary else Color.Black.copy(alpha = 0.62f),
                        border = BorderStroke(
                            0.75.dp,
                            if (active) AmberPrimary else Color.White.copy(alpha = 0.28f)
                        ),
                        modifier = Modifier.testTag("studio_zoom_$label")
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (active) Color.Black else Color.White,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            if (!isRecording) {
                Surface(
                    onClick = {
                        val entries = com.example.model.CameraBoothCaptureMode.entries
                        val next = entries[(entries.indexOf(captureMode) + 1) % entries.size]
                        onSelectCaptureMode(next)
                    },
                    shape = RoundedCornerShape(8.dp),
                    color = Color.Black.copy(alpha = 0.65f),
                    border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.30f)),
                    modifier = Modifier.testTag("studio_capture_mode_pill")
                ) {
                    Text(
                        text = captureMode.label,
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun OrbitalPodiumRow(
    session: LiveSession,
    participants: List<LiveSessionParticipant>,
    modifier: Modifier = Modifier
) {
    val hostParticipant = participants.firstOrNull { it.role == StageRole.HOST }
    val coHosts = participants.filter { it.role == StageRole.CO_HOST }
    val listenerCount = participants.count { it.role == StageRole.LISTENER }
    val raisedCount = participants.count { it.handRaised }
    val accent = liveFormatAccent(session.format)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "STAGE PODIUM",
                style = MaterialTheme.typography.labelSmall,
                fontSize = 10.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Surface(
                shape = CircleShape,
                color = accent.copy(alpha = 0.12f)
            ) {
                Text(
                    text = buildString {
                        append("${session.participantCount.coerceAtLeast(participants.size)} tuned in")
                        if (listenerCount > 0) append(" • $listenerCount audience")
                        if (raisedCount > 0) append(" • $raisedCount raised")
                    },
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 10.sp,
                    color = accent,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(vertical = 2.dp)
        ) {
            item(key = "podium_host_${session.hostId}") {
                PodiumSpeakerChip(
                    displayName = hostParticipant?.displayName?.ifBlank { session.hostName } ?: session.hostName,
                    photoUrl = hostParticipant?.photoUrl?.ifBlank { session.hostPhotoUrl } ?: session.hostPhotoUrl,
                    roleLabel = "HOST",
                    accentColor = accent,
                    isMuted = hostParticipant?.muted ?: false,
                    isSpeaking = hostParticipant?.speaking ?: true,
                    isCameraOn = session.cameraActive
                )
            }

            items(coHosts, key = { "cohost_${it.userId}" }) { coHost ->
                PodiumSpeakerChip(
                    displayName = coHost.displayName.ifBlank { "Speaker" },
                    photoUrl = coHost.photoUrl,
                    roleLabel = "SPEAKER",
                    accentColor = EmeraldMatch,
                    isMuted = coHost.muted,
                    isSpeaking = coHost.speaking,
                    isCameraOn = coHost.cameraOn
                )
            }
        }
    }
}

@Composable
private fun PodiumSpeakerChip(
    displayName: String,
    photoUrl: String,
    roleLabel: String,
    accentColor: Color,
    isMuted: Boolean,
    isSpeaking: Boolean,
    isCameraOn: Boolean
) {
    val activeVoice = isSpeaking && !isMuted
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            width = if (activeVoice) 1.25.dp else 0.75.dp,
            color = if (activeVoice) accentColor else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(accentColor.copy(alpha = 0.16f))
                    .border(
                        width = if (activeVoice) 1.5.dp else 1.dp,
                        color = if (activeVoice) EmeraldMatch else accentColor.copy(alpha = 0.6f),
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (photoUrl.startsWith("https://")) {
                    SubcomposeAsyncImage(
                        model = photoUrl,
                        contentDescription = displayName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Text(
                        text = displayName.trim().take(1).uppercase(Locale.US).ifBlank { "S" },
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = accentColor
                    )
                }
            }

            Column {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = displayName.ifBlank { "Host" },
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (isCameraOn) {
                        Icon(
                            imageVector = FontAwesomeIcons.Solid.Video,
                            contentDescription = "Camera active",
                            tint = EmeraldMatch,
                            modifier = Modifier.size(10.dp)
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = roleLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = accentColor
                    )
                    Icon(
                        imageVector = if (isMuted) FontAwesomeIcons.Solid.VolumeMute else FontAwesomeIcons.Solid.Microphone,
                        contentDescription = if (isMuted) "Muted" else "Live Mic",
                        tint = if (isMuted) MaterialTheme.colorScheme.onSurfaceVariant else EmeraldMatch,
                        modifier = Modifier.size(9.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun LiveSessionMiniBar(
    session: LiveSession,
    isMuted: Boolean,
    canBroadcast: Boolean,
    onReturnToStage: () -> Unit,
    onToggleMute: () -> Unit,
    onLeaveStage: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = liveFormatAccent(session.format)
    Surface(
        onClick = onReturnToStage,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .testTag("live_session_mini_bar"),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.55f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = accent.copy(alpha = 0.18f),
                modifier = Modifier.size(34.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = liveFormatIcon(session.format),
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = session.status.badgeText,
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = EmeraldMatch
                    )
                    Text(
                        text = "• ${session.format.label}",
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 10.sp,
                        color = accent,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Text(
                    text = session.title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (canBroadcast) {
                IconButton(
                    onClick = onToggleMute,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("mini_stage_mic_button")
                ) {
                    Icon(
                        imageVector = if (isMuted) FontAwesomeIcons.Solid.VolumeMute else FontAwesomeIcons.Solid.Microphone,
                        contentDescription = stringResource(R.string.cd_mic_toggle),
                        tint = if (isMuted) MaterialTheme.colorScheme.onSurfaceVariant else EmeraldMatch,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }

            IconButton(
                onClick = onLeaveStage,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("mini_stage_leave_button")
            ) {
                Icon(
                    imageVector = FontAwesomeIcons.Solid.Times,
                    contentDescription = stringResource(R.string.cd_leave_stage),
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(15.dp)
                )
            }
        }
    }
}
