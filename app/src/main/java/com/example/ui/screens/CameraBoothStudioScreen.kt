package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.SubcomposeAsyncImage
import com.example.R
import com.example.model.CameraBoothCaptureMode
import com.example.model.CameraBoothFilter
import com.example.model.CameraEmojiLens
import com.example.model.FloatingEmojiBurst
import com.example.model.LocalStudioRecording
import com.example.player.StudioHardwareState
import com.example.util.MediaShareHelper
import com.example.ui.components.CameraBoothFxStrip
import com.example.ui.components.FaceTrackedEmojiOverlay
import com.example.ui.components.TikTokEmojiFountainOverlay
import com.example.ui.theme.AmberPrimary
import com.example.ui.theme.CoralError
import com.example.ui.theme.EmeraldMatch
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.Camera
import compose.icons.fontawesomeicons.solid.Clock
import compose.icons.fontawesomeicons.solid.Play
import compose.icons.fontawesomeicons.solid.ShareAlt
import compose.icons.fontawesomeicons.solid.Star
import compose.icons.fontawesomeicons.solid.SyncAlt
import compose.icons.fontawesomeicons.solid.Times
import compose.icons.fontawesomeicons.solid.Video
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

private val BOOTH_QUICK_REACT_EMOJIS = listOf("🔥", "😍", "🫶", "🤩", "🥳", "💯", "😂", "✨")
private val BOOTH_ZOOM_PRESETS = listOf(0f to "1x", 0.35f to "1.5x", 0.65f to "2x", 1f to "3x")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CameraBoothStudioScreen(
    hardwareState: StudioHardwareState,
    localTakes: List<LocalStudioRecording>,
    floatingBursts: List<FloatingEmojiBurst>,
    onClose: () -> Unit,
    onBindCameraPreview: (LifecycleOwner, PreviewView, Boolean) -> Unit,
    onUnbindCamera: () -> Unit,
    onFlipCamera: (LifecycleOwner, PreviewView) -> Unit,
    onToggleTorch: () -> Unit,
    onSelectFilter: (CameraBoothFilter) -> Unit,
    onFilterIntensityChange: (Float) -> Unit,
    onSelectEmojiLens: (CameraEmojiLens) -> Unit,
    onSelectCaptureMode: (CameraBoothCaptureMode, LifecycleOwner, PreviewView?) -> Unit,
    onSetZoom: (Float) -> Unit,
    onSnapPhoto: () -> Unit,
    onToggleRecordVideo: () -> Unit,
    onTriggerEmojiBurst: (String) -> Unit,
    onPlayVideoTake: (LocalStudioRecording) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onClose() }

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val coroutineScope = rememberCoroutineScope()

    var hasCameraPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var hasAudioPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }
    var timerSeconds by remember { mutableIntStateOf(0) }
    var countdownRemaining by remember { mutableIntStateOf(0) }
    var showGallerySheet by remember { mutableStateOf(false) }
    var inspectingPhoto by remember { mutableStateOf<LocalStudioRecording?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        hasCameraPerm = grants[Manifest.permission.CAMERA] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        hasAudioPerm = grants[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

        if (hasCameraPerm) {
            previewViewRef?.let { view ->
                onBindCameraPreview(lifecycleOwner, view, hardwareState.useFrontCamera)
            }
        }
    }

    LaunchedEffect(hasCameraPerm) {
        if (!hasCameraPerm) {
            permissionLauncher.launch(
                arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
            )
        } else {
            previewViewRef?.let { view ->
                onBindCameraPreview(lifecycleOwner, view, hardwareState.useFrontCamera)
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            onUnbindCamera()
        }
    }

    val performShutterAction: () -> Unit = {
        val doCapture = {
            if (hardwareState.captureMode == CameraBoothCaptureMode.PHOTO) {
                onSnapPhoto()
            } else {
                onToggleRecordVideo()
            }
        }
        if (timerSeconds > 0 && !hardwareState.isVideoRecording && countdownRemaining == 0) {
            coroutineScope.launch {
                countdownRemaining = timerSeconds
                while (countdownRemaining > 0) {
                    delay(1000L)
                    countdownRemaining -= 1
                }
                doCapture()
            }
        } else if (countdownRemaining == 0) {
            doCapture()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .testTag("camera_booth_studio_screen")
    ) {
        if (hasCameraPerm) {
            AndroidView(
                factory = { ctx ->
                    PreviewView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        scaleType = PreviewView.ScaleType.FILL_CENTER
                        implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                        previewViewRef = this
                        onBindCameraPreview(lifecycleOwner, this, hardwareState.useFrontCamera)
                    }
                },
                update = { view -> previewViewRef = view },
                modifier = Modifier.fillMaxSize()
            )

            FaceTrackedEmojiOverlay(
                trackedFaces = hardwareState.trackedFaces,
                previewWidthPx = hardwareState.previewWidthPx,
                previewHeightPx = hardwareState.previewHeightPx,
                activeEmojiLens = hardwareState.activeEmojiLens,
                activeFilter = hardwareState.activeFilter,
                filterIntensity = hardwareState.filterIntensity
            )

            TikTokEmojiFountainOverlay(bursts = floatingBursts)
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = FontAwesomeIcons.Solid.Camera,
                    contentDescription = null,
                    tint = EmeraldMatch,
                    modifier = Modifier.size(44.dp)
                )
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = "Real CameraBooth Requires Camera Access",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Grant camera & microphone permissions for live 2025 filters, ML Kit face-tracked Emoji AR, and 1080p MP4/photo capture.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.78f)
                )
                Spacer(modifier = Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = onClose) {
                        Text("Back", color = Color.White)
                    }
                    Button(
                        onClick = {
                            permissionLauncher.launch(
                                arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
                            )
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = EmeraldMatch,
                            contentColor = Color.Black
                        )
                    ) {
                        Text("Allow Camera & Mic", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Top gradient + studio header
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.72f), Color.Transparent))
                )
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .background(Color.Black.copy(alpha = 0.5f), CircleShape)
                        .testTag("booth_close_button")
                ) {
                    Icon(
                        imageVector = FontAwesomeIcons.Solid.Times,
                        contentDescription = "Close CameraBooth",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }

                // Live status badges (Filter + Face Lock + REC timer / Baking progress)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (hardwareState.isVideoRecording) {
                        val fmt = String.format(
                            Locale.US,
                            "%02d:%02d",
                            hardwareState.recordingElapsedSeconds / 60L,
                            hardwareState.recordingElapsedSeconds % 60L
                        )
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = CoralError
                        ) {
                            Text(
                                text = "● REC $fmt",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    } else if (hardwareState.isBakingVideoFilter || hardwareState.isCapturingPhoto) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color.Black.copy(alpha = 0.74f),
                            border = BorderStroke(1.dp, EmeraldMatch)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(12.dp),
                                    strokeWidth = 2.dp,
                                    color = EmeraldMatch
                                )
                                Text(
                                    text = if (hardwareState.isBakingVideoFilter) "Baking 2025 Filter..." else "Saving HD...",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    } else {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color.Black.copy(alpha = 0.6f),
                            border = BorderStroke(0.75.dp, Color(hardwareState.activeFilter.swatchHex))
                        ) {
                            Text(
                                text = "${hardwareState.activeFilter.emoji} ${hardwareState.activeFilter.displayName}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }

                        if (hardwareState.trackedFaces.isNotEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = EmeraldMatch.copy(alpha = 0.24f),
                                border = BorderStroke(0.75.dp, EmeraldMatch)
                            ) {
                                Text(
                                    text = "👤 ${hardwareState.trackedFaces.size} Face",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = EmeraldMatch,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.width(40.dp))
            }

            // Last capture toast / status chip
            AnimatedVisibility(visible = hardwareState.lastRecordingMessage != null || hardwareState.hardwareError != null) {
                val errMsg = hardwareState.hardwareError
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (errMsg != null) CoralError.copy(alpha = 0.9f) else Color.Black.copy(alpha = 0.72f),
                    border = BorderStroke(0.75.dp, if (errMsg != null) CoralError else EmeraldMatch),
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                ) {
                    Text(
                        text = errMsg ?: hardwareState.lastRecordingMessage.orEmpty(),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }

        // Self-timer center countdown overlay
        if (countdownRemaining > 0) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = countdownRemaining.toString(),
                    fontSize = 84.sp,
                    fontWeight = FontWeight.Black,
                    color = Color.White
                )
            }
        }

        // Right vertical TikTok Studio Control Rail
        if (hasCameraPerm) {
            Column(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                BoothRailButton(
                    label = "Flip",
                    icon = FontAwesomeIcons.Solid.SyncAlt,
                    active = false,
                    onClick = { previewViewRef?.let { onFlipCamera(lifecycleOwner, it) } },
                    testTag = "booth_rail_flip"
                )
                if (hardwareState.hasTorchUnit) {
                    BoothRailButton(
                        label = if (hardwareState.torchEnabled) "Flash On" else "Flash",
                        icon = FontAwesomeIcons.Solid.Star,
                        active = hardwareState.torchEnabled,
                        onClick = onToggleTorch,
                        testTag = "booth_rail_torch"
                    )
                }
                Surface(
                    onClick = {
                        timerSeconds = when (timerSeconds) {
                            0 -> 3
                            3 -> 5
                            else -> 0
                        }
                    },
                    shape = CircleShape,
                    color = if (timerSeconds > 0) AmberPrimary.copy(alpha = 0.9f) else Color.Black.copy(alpha = 0.56f),
                    modifier = Modifier
                        .size(46.dp)
                        .testTag("booth_rail_timer")
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = FontAwesomeIcons.Solid.Clock,
                            contentDescription = "Self timer",
                            tint = if (timerSeconds > 0) Color.Black else Color.White,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = if (timerSeconds == 0) "Off" else "${timerSeconds}s",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (timerSeconds > 0) Color.Black else Color.White
                        )
                    }
                }

                // Zoom toggle cycle
                val nextZoomPair = remember(hardwareState.linearZoom) {
                    val currentIdx = BOOTH_ZOOM_PRESETS.indexOfFirst {
                        kotlin.math.abs(it.first - hardwareState.linearZoom) < 0.1f
                    }.coerceAtLeast(0)
                    currentIdx to BOOTH_ZOOM_PRESETS[(currentIdx + 1) % BOOTH_ZOOM_PRESETS.size]
                }
                Surface(
                    onClick = { onSetZoom(nextZoomPair.second.first) },
                    shape = CircleShape,
                    color = if (hardwareState.linearZoom > 0.05f) EmeraldMatch.copy(alpha = 0.85f) else Color.Black.copy(alpha = 0.56f),
                    modifier = Modifier
                        .size(46.dp)
                        .testTag("booth_rail_zoom")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = BOOTH_ZOOM_PRESETS[nextZoomPair.first].second,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (hardwareState.linearZoom > 0.05f) Color.Black else Color.White
                        )
                    }
                }
            }
        }

        // Bottom Studio Controls & TikTok FX Carousel
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.84f), Color.Black)
                    )
                )
                .navigationBarsPadding()
                .padding(bottom = 14.dp, top = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Interactive Real Emoji Fountain Burst Bar
            LazyRow(
                contentPadding = PaddingValues(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.testTag("booth_quick_emoji_burst_row")
            ) {
                items(BOOTH_QUICK_REACT_EMOJIS, key = { it }) { emoji ->
                    Surface(
                        onClick = { onTriggerEmojiBurst(emoji) },
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.55f),
                        border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.25f)),
                        modifier = Modifier.size(38.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(text = emoji, fontSize = 18.sp)
                        }
                    }
                }
            }

            CameraBoothFxStrip(
                selectedFilter = hardwareState.activeFilter,
                filterIntensity = hardwareState.filterIntensity,
                selectedEmojiLens = hardwareState.activeEmojiLens,
                onSelectFilter = onSelectFilter,
                onFilterIntensityChange = onFilterIntensityChange,
                onSelectEmojiLens = onSelectEmojiLens
            )

            // Mode selector row: Photo Booth | 15s Reel | 60s Studio
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                CameraBoothCaptureMode.entries.forEach { mode ->
                    val selected = hardwareState.captureMode == mode
                    Surface(
                        onClick = { onSelectCaptureMode(mode, lifecycleOwner, previewViewRef) },
                        shape = CircleShape,
                        color = if (selected) Color.White else Color.Transparent,
                        modifier = Modifier
                            .padding(horizontal = 4.dp)
                            .testTag("booth_mode_${mode.id}")
                    ) {
                        Text(
                            text = mode.label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
                            color = if (selected) Color.Black else Color.White.copy(alpha = 0.78f),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            // Shutter Row + Gallery Pill
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Active Studio Quality Pill
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color.White.copy(alpha = 0.12f),
                    modifier = Modifier.width(80.dp)
                ) {
                    Text(
                        text = if (hardwareState.captureMode == CameraBoothCaptureMode.PHOTO) "HD JPEG" else hardwareState.activeQualityLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp)
                    )
                }

                // Tactile TikTok Shutter / Record Button
                val isPhoto = hardwareState.captureMode == CameraBoothCaptureMode.PHOTO
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(76.dp)
                        .clip(CircleShape)
                        .border(
                            width = 4.dp,
                            color = if (hardwareState.isVideoRecording) CoralError else Color.White,
                            shape = CircleShape
                        )
                        .clickable(enabled = hasCameraPerm) { performShutterAction() }
                        .testTag("booth_shutter_button")
                ) {
                    Box(
                        modifier = Modifier
                            .size(if (hardwareState.isVideoRecording) 30.dp else 58.dp)
                            .clip(if (hardwareState.isVideoRecording) RoundedCornerShape(8.dp) else CircleShape)
                            .background(
                                when {
                                    isPhoto -> Color.White
                                    hardwareState.isVideoRecording -> CoralError
                                    else -> CoralError
                                }
                            )
                    )
                }

                // Booth Gallery Preview Pill
                val latest = localTakes.firstOrNull()
                Surface(
                    onClick = { showGallerySheet = true },
                    shape = RoundedCornerShape(12.dp),
                    color = Color.White.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .width(80.dp)
                        .height(44.dp)
                        .testTag("booth_gallery_button")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        if (latest != null && latest.isPhoto) {
                            SubcomposeAsyncImage(
                                model = latest.contentUri,
                                contentDescription = latest.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(RoundedCornerShape(6.dp))
                            )
                        } else {
                            Icon(
                                imageVector = FontAwesomeIcons.Solid.Video,
                                contentDescription = null,
                                tint = EmeraldMatch,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        Text(
                            text = "${localTakes.size}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White
                        )
                    }
                }
            }
        }
    }

    if (showGallerySheet) {
        ModalBottomSheet(
            onDismissRequest = { showGallerySheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Booth Gallery & Studio Takes (${localTakes.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                if (localTakes.isEmpty()) {
                    Text(
                        text = "Snap an HD Booth photo or record a filtered 1080p clip to view and share it here.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.height(340.dp)
                    ) {
                        items(localTakes, key = { it.id }) { item ->
                            Surface(
                                onClick = {
                                    showGallerySheet = false
                                    if (item.isPhoto) inspectingPhoto = item else onPlayVideoTake(item)
                                },
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    if (item.isPhoto) {
                                        SubcomposeAsyncImage(
                                            model = item.contentUri,
                                            contentDescription = item.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(48.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                        )
                                    } else {
                                        Box(
                                            modifier = Modifier
                                                .size(48.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(EmeraldMatch.copy(alpha = 0.16f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = FontAwesomeIcons.Solid.Play,
                                                contentDescription = null,
                                                tint = EmeraldMatch,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.title,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${item.qualityLabel} • ${item.formattedDuration} • ${item.formattedSize}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            MediaShareHelper.shareLocalMedia(
                                                context = context,
                                                title = item.title,
                                                rawUriString = item.contentUri,
                                                isPhoto = item.isPhoto
                                            )
                                        },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("booth_gallery_share_${item.id}")
                                    ) {
                                        Icon(
                                            imageVector = FontAwesomeIcons.Solid.ShareAlt,
                                            contentDescription = "Share media",
                                            tint = AmberPrimary,
                                            modifier = Modifier.size(16.dp)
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

    inspectingPhoto?.let { photo ->
        ModalBottomSheet(
            onDismissRequest = { inspectingPhoto = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = Color.Black
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                SubcomposeAsyncImage(
                    model = photo.contentUri,
                    contentDescription = photo.title,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(380.dp)
                        .clip(RoundedCornerShape(14.dp))
                )
                Text(
                    text = photo.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Button(
                    onClick = {
                        MediaShareHelper.shareLocalMedia(
                            context = context,
                            title = photo.title,
                            rawUriString = photo.contentUri,
                            isPhoto = true
                        )
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = EmeraldMatch,
                        contentColor = Color.Black
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Share HD Booth Photo", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun BoothRailButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    active: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (active) AmberPrimary.copy(alpha = 0.9f) else Color.Black.copy(alpha = 0.56f),
        modifier = Modifier
            .size(46.dp)
            .testTag(testTag)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (active) Color.Black else Color.White,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = label,
                fontSize = 8.sp,
                fontWeight = FontWeight.Bold,
                color = if (active) Color.Black else Color.White,
                maxLines = 1
            )
        }
    }
}
