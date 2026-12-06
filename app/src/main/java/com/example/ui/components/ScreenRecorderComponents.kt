package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.animateColor
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.recorder.NormalizedCropRect
import com.example.recorder.ScreenRecordAudioSource
import com.example.recorder.ScreenRecordMode
import com.example.recorder.ScreenRecorderManager
import com.example.recorder.ScreenRecorderState
import com.example.recorder.ScreenRecordingConfig
import com.example.recorder.ScreenRecordingItem
import com.example.ui.theme.AmberPrimary
import com.example.ui.theme.EmeraldMatch
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Regular
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.regular.CheckCircle
import compose.icons.fontawesomeicons.solid.Check
import compose.icons.fontawesomeicons.solid.Crop
import compose.icons.fontawesomeicons.solid.ExclamationTriangle
import compose.icons.fontawesomeicons.solid.Expand
import compose.icons.fontawesomeicons.solid.Microphone
import compose.icons.fontawesomeicons.solid.MicrophoneSlash
import compose.icons.fontawesomeicons.solid.Play
import compose.icons.fontawesomeicons.solid.ShareAlt
import compose.icons.fontawesomeicons.solid.Stop
import compose.icons.fontawesomeicons.solid.Times
import compose.icons.fontawesomeicons.solid.Video
import java.io.File
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScreenRecorderLauncherSheet(
    isOpen: Boolean,
    onDismiss: () -> Unit,
    onStartProjectionCapture: (ScreenRecordingConfig) -> Unit,
    onOpenRegionSelector: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (!isOpen) return

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val savedCropRect by ScreenRecorderManager.selectedRegionRect.collectAsStateWithLifecycle()
    var selectedMode by remember(savedCropRect) {
        mutableStateOf(
            if (savedCropRect != null) ScreenRecordMode.REGION else ScreenRecordMode.FULL_SCREEN
        )
    }
    var recordAudio by remember { mutableStateOf(true) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        dragHandle = null,
        modifier = modifier.testTag("screen_recorder_launcher_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 22.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = FontAwesomeIcons.Solid.Video,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Column {
                        Text(
                            text = "Screen & Region Recorder",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Capture video & sound seamlessly on any phone",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("recorder_launcher_close_button")
                ) {
                    Icon(
                        imageVector = FontAwesomeIcons.Solid.Times,
                        contentDescription = "Close screen recorder",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            Text(
                text = "1. CHOOSE RECORDING AREA",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Card(
                    onClick = { selectedMode = ScreenRecordMode.FULL_SCREEN },
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (selectedMode == ScreenRecordMode.FULL_SCREEN) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        }
                    ),
                    border = BorderStroke(
                        width = if (selectedMode == ScreenRecordMode.FULL_SCREEN) 1.5.dp else 0.5.dp,
                        color = if (selectedMode == ScreenRecordMode.FULL_SCREEN) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        }
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("record_mode_full_screen")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = FontAwesomeIcons.Solid.Expand,
                                contentDescription = null,
                                tint = if (selectedMode == ScreenRecordMode.FULL_SCREEN) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Full Screen",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Text(
                            text = "Entire display at full HD resolution",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2
                        )
                    }
                }

                Card(
                    onClick = {
                        selectedMode = ScreenRecordMode.REGION
                        if (savedCropRect == null) {
                            onOpenRegionSelector()
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (selectedMode == ScreenRecordMode.REGION) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        }
                    ),
                    border = BorderStroke(
                        width = if (selectedMode == ScreenRecordMode.REGION) 1.5.dp else 0.5.dp,
                        color = if (selectedMode == ScreenRecordMode.REGION) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        }
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("record_mode_region")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = FontAwesomeIcons.Solid.Crop,
                                contentDescription = null,
                                tint = if (selectedMode == ScreenRecordMode.REGION) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Selected Area",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Text(
                            text = "Drag & frame only the exact portion you want",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2
                        )
                    }
                }
            }

            if (selectedMode == ScreenRecordMode.REGION) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                text = if (savedCropRect != null) {
                                    val wPct = (savedCropRect!!.widthRatio * 100).roundToInt()
                                    val hPct = (savedCropRect!!.heightRatio * 100).roundToInt()
                                    "Custom Area Selected ($wPct% × $hPct%)"
                                } else {
                                    "Default Center Frame (75% × 60%)"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Only this framed section will be exported",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        OutlinedButton(
                            onClick = onOpenRegionSelector,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("adjust_region_bounds_button")
                        ) {
                            Text(if (savedCropRect != null) "Adjust" else "Select")
                        }
                    }
                }
            }

            Text(
                text = "2. AUDIO SETTINGS",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )

            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = if (recordAudio) FontAwesomeIcons.Solid.Microphone else FontAwesomeIcons.Solid.MicrophoneSlash,
                            contentDescription = null,
                            tint = if (recordAudio) AmberPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                        Column {
                            Text(
                                text = if (recordAudio) "Sound & Microphone Audio" else "Muted (Silent Video)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (recordAudio) {
                                    "Captures speaker audio, movie dialogue & commentary"
                                } else {
                                    "Video will be recorded without sound"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = recordAudio,
                        onCheckedChange = { recordAudio = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = MaterialTheme.colorScheme.primary,
                            checkedTrackColor = MaterialTheme.colorScheme.primaryContainer
                        ),
                        modifier = Modifier.testTag("toggle_recorder_audio_switch")
                    )
                }
            }

            Button(
                onClick = {
                    val finalCrop = if (selectedMode == ScreenRecordMode.REGION) {
                        savedCropRect ?: NormalizedCropRect(0.125f, 0.2f, 0.875f, 0.8f)
                    } else null

                    val config = ScreenRecordingConfig(
                        mode = selectedMode,
                        audioSource = if (recordAudio) ScreenRecordAudioSource.MIC_AND_DEVICE else ScreenRecordAudioSource.MUTED,
                        cropRect = finalCrop
                    )
                    onStartProjectionCapture(config)
                },
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = AmberPrimary,
                    contentColor = Color.Black
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("start_screen_recording_button")
            ) {
                Icon(
                    imageVector = FontAwesomeIcons.Solid.Video,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = if (selectedMode == ScreenRecordMode.REGION) {
                        "Start Recording Selected Area"
                    } else {
                        "Start Full Screen Recording"
                    },
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
            }
        }
    }
}

@Composable
fun InteractiveRegionSelectorOverlay(
    isVisible: Boolean,
    onConfirmRegion: (NormalizedCropRect) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (!isVisible) return

    val density = LocalDensity.current
    val initialRect by ScreenRecorderManager.selectedRegionRect.collectAsStateWithLifecycle()

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .testTag("interactive_region_selector_overlay")
    ) {
        val totalWidthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val totalHeightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)

        var normLeft by remember(initialRect) { mutableFloatStateOf(initialRect?.left ?: 0.1f) }
        var normTop by remember(initialRect) { mutableFloatStateOf(initialRect?.top ?: 0.22f) }
        var normRight by remember(initialRect) { mutableFloatStateOf(initialRect?.right ?: 0.9f) }
        var normBottom by remember(initialRect) { mutableFloatStateOf(initialRect?.bottom ?: 0.68f) }

        val rectLeftPx = normLeft * totalWidthPx
        val rectTopPx = normTop * totalHeightPx
        val rectRightPx = normRight * totalWidthPx
        val rectBottomPx = normBottom * totalHeightPx
        val rectWidthPx = (rectRightPx - rectLeftPx).coerceAtLeast(80f)
        val rectHeightPx = (rectBottomPx - rectTopPx).coerceAtLeast(80f)

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {}
        ) {
            // Top darkened band
            drawRect(
                color = Color.Black.copy(alpha = 0.65f),
                topLeft = Offset(0f, 0f),
                size = Size(totalWidthPx, rectTopPx)
            )
            // Bottom darkened band
            drawRect(
                color = Color.Black.copy(alpha = 0.65f),
                topLeft = Offset(0f, rectBottomPx),
                size = Size(totalWidthPx, (totalHeightPx - rectBottomPx).coerceAtLeast(0f))
            )
            // Left darkened band
            drawRect(
                color = Color.Black.copy(alpha = 0.65f),
                topLeft = Offset(0f, rectTopPx),
                size = Size(rectLeftPx, rectHeightPx)
            )
            // Right darkened band
            drawRect(
                color = Color.Black.copy(alpha = 0.65f),
                topLeft = Offset(rectRightPx, rectTopPx),
                size = Size((totalWidthPx - rectRightPx).coerceAtLeast(0f), rectHeightPx)
            )

            // Selected area border
            drawRect(
                color = AmberPrimary,
                topLeft = Offset(rectLeftPx, rectTopPx),
                size = Size(rectWidthPx, rectHeightPx),
                style = Stroke(
                    width = 3.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(24f, 16f), 0f)
                )
            )
        }

        Box(
            modifier = Modifier
                .offset { IntOffset(rectLeftPx.roundToInt(), rectTopPx.roundToInt()) }
                .size(
                    width = with(density) { rectWidthPx.toDp() },
                    height = with(density) { rectHeightPx.toDp() }
                )
                .pointerInput(totalWidthPx, totalHeightPx) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        val deltaXNorm = dragAmount.x / totalWidthPx
                        val deltaYNorm = dragAmount.y / totalHeightPx
                        val widthNorm = normRight - normLeft
                        val heightNorm = normBottom - normTop

                        val newLeft = (normLeft + deltaXNorm).coerceIn(0f, (1f - widthNorm).coerceAtLeast(0f))
                        val newTop = (normTop + deltaYNorm).coerceIn(0.03f, (0.90f - heightNorm).coerceAtLeast(0.03f))
                        normLeft = newLeft
                        normRight = (newLeft + widthNorm).coerceAtMost(1f)
                        normTop = newTop
                        normBottom = (newTop + heightNorm).coerceAtMost(0.95f)
                    }
                }
                .testTag("crop_drag_viewport")
        ) {
            val pixelW = ((normRight - normLeft) * totalWidthPx).roundToInt()
            val pixelH = ((normBottom - normTop) * totalHeightPx).roundToInt()
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = Color.Black.copy(alpha = 0.82f),
                border = BorderStroke(0.5.dp, AmberPrimary),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(8.dp)
            ) {
                Text(
                    text = "RECORD AREA: $pixelW × $pixelH px",
                    color = AmberPrimary,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }

            // Bottom-Right Resize Handle
            Surface(
                shape = CircleShape,
                color = AmberPrimary,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = 12.dp, y = 12.dp)
                    .size(32.dp)
                    .pointerInput(totalWidthPx, totalHeightPx) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            val deltaXNorm = dragAmount.x / totalWidthPx
                            val deltaYNorm = dragAmount.y / totalHeightPx
                            normRight = (normRight + deltaXNorm).coerceIn(normLeft + 0.15f, 1f)
                            normBottom = (normBottom + deltaYNorm).coerceIn(normTop + 0.15f, 0.92f)
                        }
                    }
                    .testTag("crop_resize_bottom_right_handle")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = FontAwesomeIcons.Solid.Crop,
                        contentDescription = "Resize bottom right corner",
                        tint = Color.Black,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }

            // Top-Left Resize Handle
            Surface(
                shape = CircleShape,
                color = AmberPrimary,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset(x = (-12).dp, y = (-12).dp)
                    .size(32.dp)
                    .pointerInput(totalWidthPx, totalHeightPx) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            val deltaXNorm = dragAmount.x / totalWidthPx
                            val deltaYNorm = dragAmount.y / totalHeightPx
                            normLeft = (normLeft + deltaXNorm).coerceIn(0f, normRight - 0.15f)
                            normTop = (normTop + deltaYNorm).coerceIn(0.03f, normBottom - 0.15f)
                        }
                    }
                    .testTag("crop_resize_top_left_handle")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = FontAwesomeIcons.Solid.Crop,
                        contentDescription = "Resize top left corner",
                        tint = Color.Black,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Drag center to move. Drag corner handles to resize area.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = false,
                        onClick = {
                            val w = 0.88f
                            val h = (w * (totalWidthPx / totalHeightPx) * (9f / 16f)).coerceIn(0.18f, 0.72f)
                            normLeft = 0.06f
                            normRight = 0.94f
                            normTop = (0.42f - h / 2f).coerceIn(0.04f, 0.72f)
                            normBottom = (normTop + h).coerceIn(normTop + 0.15f, 0.85f)
                        },
                        label = { Text("16:9 Cinema") },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("preset_16_9_button")
                    )
                    FilterChip(
                        selected = false,
                        onClick = {
                            val w = 0.75f
                            val h = (w * (totalWidthPx / totalHeightPx)).coerceIn(0.2f, 0.72f)
                            normLeft = 0.125f
                            normRight = 0.875f
                            normTop = (0.44f - h / 2f).coerceIn(0.04f, 0.72f)
                            normBottom = (normTop + h).coerceIn(normTop + 0.15f, 0.85f)
                        },
                        label = { Text("1:1 Square") },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("preset_1_1_button")
                    )
                    FilterChip(
                        selected = false,
                        onClick = {
                            normLeft = 0.18f
                            normRight = 0.82f
                            normTop = 0.08f
                            normBottom = 0.78f
                        },
                        label = { Text("Vertical") },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("preset_vertical_button")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = onCancel,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("cancel_region_selection_button")
                    ) {
                        Text("Cancel")
                    }
                    Button(
                        onClick = {
                            val left = normLeft.coerceIn(0f, 0.9f)
                            val top = normTop.coerceIn(0f, 0.9f)
                            val right = normRight.coerceIn(left + 0.1f, 1f)
                            val bottom = normBottom.coerceIn(top + 0.1f, 1f)
                            onConfirmRegion(
                                NormalizedCropRect(
                                    left = left,
                                    top = top,
                                    right = right,
                                    bottom = bottom
                                )
                            )
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AmberPrimary,
                            contentColor = Color.Black
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("confirm_region_selection_button")
                    ) {
                        Icon(
                            imageVector = FontAwesomeIcons.Solid.Check,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Confirm Area", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
fun FloatingScreenRecordingHud(
    recordingState: ScreenRecorderState.Recording,
    onStopRecording: () -> Unit,
    modifier: Modifier = Modifier
) {
    val durationSeconds = recordingState.durationSeconds
    val config = recordingState.config

    val infiniteTransition = rememberInfiniteTransition(label = "pulse_rec")
    val dotColor by infiniteTransition.animateColor(
        initialValue = Color.Red,
        targetValue = Color.Red.copy(alpha = 0.2f),
        animationSpec = infiniteRepeatable(
            animation = tween(600),
            repeatMode = RepeatMode.Reverse
        ),
        label = "rec_dot_color"
    )

    var dragOffsetX by remember { mutableFloatStateOf(0f) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }

    val minutes = durationSeconds / 60
    val seconds = durationSeconds % 60
    val timeFormatted = "%02d:%02d".format(minutes, seconds)

    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(top = 44.dp, end = 16.dp),
        contentAlignment = Alignment.TopEnd
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color.Black.copy(alpha = 0.88f),
            border = BorderStroke(1.2.dp, AmberPrimary),
            shadowElevation = 8.dp,
            modifier = Modifier
                .offset { IntOffset(dragOffsetX.roundToInt(), dragOffsetY.roundToInt()) }
                .pointerInput(Unit) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        dragOffsetX += dragAmount.x
                        dragOffsetY += dragAmount.y
                    }
                }
                .testTag("floating_recording_hud")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .background(dotColor, CircleShape)
                )

                Text(
                    text = "REC $timeFormatted",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    letterSpacing = 0.5.sp
                )

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (config.mode == ScreenRecordMode.REGION) {
                        AmberPrimary.copy(alpha = 0.25f)
                    } else {
                        Color.White.copy(alpha = 0.15f)
                    }
                ) {
                    Text(
                        text = if (config.mode == ScreenRecordMode.REGION) "Area" else "Full",
                        color = if (config.mode == ScreenRecordMode.REGION) AmberPrimary else Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }

                Icon(
                    imageVector = if (config.audioSource == ScreenRecordAudioSource.MIC_AND_DEVICE) {
                        FontAwesomeIcons.Solid.Microphone
                    } else {
                        FontAwesomeIcons.Solid.MicrophoneSlash
                    },
                    contentDescription = null,
                    tint = if (config.audioSource == ScreenRecordAudioSource.MIC_AND_DEVICE) EmeraldMatch else Color.Gray,
                    modifier = Modifier.size(12.dp)
                )

                Surface(
                    onClick = onStopRecording,
                    shape = RoundedCornerShape(8.dp),
                    color = Color.Red,
                    modifier = Modifier
                        .size(32.dp)
                        .testTag("hud_stop_recording_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = FontAwesomeIcons.Solid.Stop,
                            contentDescription = "Stop recording",
                            tint = Color.White,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ScreenRecordingProcessingDialog(
    message: String,
    modifier: Modifier = Modifier
) {
    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false)
    ) {
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, AmberPrimary.copy(alpha = 0.5f)),
            modifier = modifier.testTag("recording_processing_dialog")
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                CircularProgressIndicator(
                    color = AmberPrimary,
                    modifier = Modifier.size(42.dp)
                )
                Text(
                    text = "Finalizing Video",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
fun ScreenRecordingCompletedDialog(
    item: ScreenRecordingItem,
    onPlayRecording: (ScreenRecordingItem) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, EmeraldMatch.copy(alpha = 0.6f)),
            modifier = modifier.testTag("recording_completed_dialog")
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    shape = CircleShape,
                    color = EmeraldMatch.copy(alpha = 0.15f),
                    modifier = Modifier.size(54.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = FontAwesomeIcons.Regular.CheckCircle,
                            contentDescription = null,
                            tint = EmeraldMatch,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }

                Text(
                    text = "Screen Recording Ready!",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Text(
                    text = "Saved in your phone Gallery (Movies/SilverScreen) and available under Favorites -> Downloads.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Duration: ${item.formattedDuration}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "Size: ${item.formattedSize}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = "Resolution: ${item.width} × ${item.height} ${if (item.isCroppedRegion) "(Cropped Area)" else "(Full Screen)"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = AmberPrimary
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { shareVideoItem(context, item) },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("share_recording_button")
                    ) {
                        Icon(
                            imageVector = FontAwesomeIcons.Solid.ShareAlt,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Share")
                    }

                    Button(
                        onClick = {
                            onDismiss()
                            onPlayRecording(item)
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AmberPrimary,
                            contentColor = Color.Black
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("watch_recording_button")
                    ) {
                        Icon(
                            imageVector = FontAwesomeIcons.Solid.Play,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Play Clip", fontWeight = FontWeight.Bold)
                    }
                }

                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("close_recording_dialog_button")
                ) {
                    Text("Done")
                }
            }
        }
    }
}

@Composable
fun ScreenRecordingErrorDialog(
    reason: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f)),
            modifier = modifier.testTag("recording_error_dialog")
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = FontAwesomeIcons.Solid.ExclamationTriangle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(30.dp)
                )
                Text(
                    text = "Screen Recording Issue",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = reason,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Button(
                    onClick = onDismiss,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("dismiss_recording_error_button")
                ) {
                    Text("OK")
                }
            }
        }
    }
}

private fun shareVideoItem(context: Context, item: ScreenRecordingItem) {
    try {
        val file = File(item.absoluteFilePath)
        val uri: Uri = if (file.exists()) {
            FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
        } else {
            Uri.parse(item.fileUriString)
        }

        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "video/mp4"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(shareIntent, "Share Screen Recording"))
    } catch (e: Exception) {
        Toast.makeText(context, "Could not open share sheet: ${e.message}", Toast.LENGTH_SHORT).show()
    }
}
