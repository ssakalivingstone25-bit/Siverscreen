package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.example.R
import com.example.model.CameraBoothCaptureMode
import com.example.model.CameraBoothFilter
import com.example.model.CameraEmojiLens
import com.example.model.LiveSession
import com.example.model.LiveSessionParticipant
import com.example.model.LiveSessionStatus
import com.example.model.LocalStudioRecording
import com.example.model.StageRole
import com.example.model.WatchPartyReaction
import com.example.ui.components.AcousticHarmonicStageCanvas
import com.example.ui.components.CameraBoothFxStrip
import com.example.ui.components.FaceTrackedEmojiOverlay
import com.example.ui.components.OrbitalPodiumRow
import com.example.ui.components.TikTokEmojiFountainOverlay
import com.example.ui.components.ViewfinderHudOverlay
import com.example.ui.components.WatchPartyChatCard
import com.example.ui.components.liveFormatAccent
import com.example.ui.theme.CardSurface
import com.example.ui.theme.CharcoalBorder
import com.example.ui.theme.ElevatedSurface
import com.example.ui.theme.ErrorContainer
import com.example.ui.theme.ErrorOnContainer
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.GoldContainer
import com.example.ui.theme.LiveGreen
import com.example.ui.theme.LiveGreenContainer
import com.example.ui.theme.PrimaryBackground
import com.example.ui.theme.PrimaryGold
import com.example.ui.theme.PrimaryText
import com.example.ui.theme.SecondaryBackground
import com.example.ui.theme.SecondaryText
import com.example.ui.viewmodel.ActiveLiveStageUiState
import com.example.util.MediaShareHelper
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.BroadcastTower
import compose.icons.fontawesomeicons.solid.Camera
import compose.icons.fontawesomeicons.solid.CheckCircle
import compose.icons.fontawesomeicons.solid.ChevronDown
import compose.icons.fontawesomeicons.solid.ChevronUp
import compose.icons.fontawesomeicons.solid.CloudUploadAlt
import compose.icons.fontawesomeicons.solid.Compress
import compose.icons.fontawesomeicons.solid.Lock
import compose.icons.fontawesomeicons.solid.Microphone
import compose.icons.fontawesomeicons.solid.Play
import compose.icons.fontawesomeicons.solid.ShareAlt
import compose.icons.fontawesomeicons.solid.Times
import compose.icons.fontawesomeicons.solid.Video
import compose.icons.fontawesomeicons.solid.VolumeMute

private enum class RoomConsoleTab(val label: String, val tag: String) {
    LOUNGE("Live Lounge", "room_tab_lounge"),
    STAGE_QUEUE("Stage & Queue", "room_tab_queue"),
    AGENDA_TAKES("Agenda & Takes", "room_tab_agenda")
}

@Composable
fun LiveSessionRoomScreen(
    stageState: ActiveLiveStageUiState,
    onMinimize: () -> Unit,
    onLeaveOrEnd: (endForEveryone: Boolean) -> Unit,
    onToggleMute: () -> Unit,
    onSyncMicMonitor: (Boolean) -> Unit = {},
    onSetCameraEnabled: (Boolean) -> Unit,
    onBindCameraPreview: (androidx.lifecycle.LifecycleOwner, PreviewView, Boolean) -> Unit,
    onUnbindCamera: () -> Unit = {},
    onFlipCamera: (androidx.lifecycle.LifecycleOwner, PreviewView) -> Unit,
    onToggleTorch: () -> Unit,
    onToggleHdRecording: () -> Unit,
    onSelectZoom: (Float) -> Unit = {},
    onSelectCaptureMode: (CameraBoothCaptureMode) -> Unit = {},
    onToggleRaiseHand: () -> Unit,
    onPromoteToCoHost: (LiveSessionParticipant) -> Unit,
    onMoveToAudience: (LiveSessionParticipant) -> Unit,
    onToggleMuteParticipant: (LiveSessionParticipant) -> Unit,
    onSelectAgendaChapter: (Int) -> Unit,
    onGoLiveFromScheduled: () -> Unit,
    onSendLoungeMessage: (String, WatchPartyReaction) -> Unit,
    onCheerLoungeMessage: (String) -> Unit,
    onPlayLocalTake: (LocalStudioRecording) -> Unit,
    onUploadTakeAsReplay: (LocalStudioRecording) -> Unit = {},
    onPromptSignIn: () -> Unit,
    onSelectBoothFilter: (CameraBoothFilter) -> Unit = {},
    onFilterIntensityChange: (Float) -> Unit = {},
    onSelectEmojiLens: (CameraEmojiLens) -> Unit = {},
    onTriggerEmojiBurst: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    BackHandler { onMinimize() }

    val session = stageState.session
    if (session == null) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .statusBarsPadding()
                .navigationBarsPadding(),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(24.dp)
            ) {
                Text(
                    text = "Stage Session Closed",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Button(onClick = onMinimize) {
                    Text("Return to Live Stage")
                }
            }
        }
        return
    }

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var selectedConsoleTabIndex by rememberSaveable(session.id) { mutableIntStateOf(0) }
    var showRoomBoothFx by rememberSaveable(session.id) { mutableStateOf(false) }
    val consoleTab = RoomConsoleTab.entries[selectedConsoleTabIndex]
    val accent = liveFormatAccent(session.format)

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

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        hasCameraPerm = grants[Manifest.permission.CAMERA] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        hasAudioPerm = grants[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
    }

    LaunchedEffect(stageState.isCameraOn, hasCameraPerm, previewViewRef) {
        if (stageState.isCameraOn && !hasCameraPerm) {
            permissionLauncher.launch(
                arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
            )
        } else if (stageState.isCameraOn && hasCameraPerm) {
            val view = previewViewRef
            if (view != null) {
                onBindCameraPreview(lifecycleOwner, view, stageState.hardwareState.useFrontCamera)
            }
        }
    }

    LaunchedEffect(
        hasAudioPerm,
        stageState.isMuted,
        stageState.isCameraOn,
        stageState.hardwareState.isVideoRecording
    ) {
        onSyncMicMonitor(hasAudioPerm)
    }

    DisposableEffect(Unit) {
        onDispose {
            onUnbindCamera()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("live_session_room_screen")
    ) {
        // 1. Top Studio Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            IconButton(
                onClick = onMinimize,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("room_minimize_button")
            ) {
                Icon(
                    imageVector = FontAwesomeIcons.Solid.Compress,
                    contentDescription = stringResource(R.string.cd_minimize_stage),
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(16.dp)
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (session.status == LiveSessionStatus.LIVE) {
                            LiveGreenContainer
                        } else {
                            GoldContainer
                        }
                    ) {
                        Text(
                            text = session.status.badgeText,
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (session.status == LiveSessionStatus.LIVE) LiveGreen else PrimaryGold,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                    if (!session.isPublic) {
                        Icon(
                            imageVector = FontAwesomeIcons.Solid.Lock,
                            contentDescription = "Private Stage",
                            tint = SecondaryText,
                            modifier = Modifier.size(11.dp)
                        )
                    }
                    Text(
                        text = session.format.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = accent,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = session.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = PrimaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (stageState.isHost && session.status == LiveSessionStatus.SCHEDULED) {
                Button(
                    onClick = onGoLiveFromScheduled,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = LiveGreen,
                        contentColor = PrimaryBackground
                    ),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp),
                    modifier = Modifier
                        .height(40.dp)
                        .testTag("room_start_broadcast_button")
                ) {
                    Text("Go On Air", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                }
            }

            Surface(
                onClick = { onLeaveOrEnd(stageState.isHost) },
                shape = RoundedCornerShape(10.dp),
                color = ErrorContainer,
                border = BorderStroke(0.75.dp, ErrorRed.copy(alpha = 0.65f)),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("room_leave_end_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = FontAwesomeIcons.Solid.Times,
                        contentDescription = stringResource(R.string.cd_leave_stage),
                        tint = ErrorOnContainer,
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = if (stageState.isHost) "End" else "Leave",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = ErrorOnContainer
                    )
                }
            }
        }

        // 2. Upper Broadcast Spotlight (CameraX 1080p Viewfinder / Remote HTTPS Stream / Acoustic Harmonic Desk)
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .height(if (stageState.isCameraOn && hasCameraPerm && showRoomBoothFx) 188.dp else 212.dp)
                .testTag("room_spotlight_viewport"),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = SecondaryBackground),
            border = BorderStroke(1.dp, accent.copy(alpha = 0.55f))
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                when {
                    stageState.isCameraOn && hasCameraPerm -> {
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
                                }
                            },
                            update = { view ->
                                if (previewViewRef !== view) {
                                    previewViewRef = view
                                }
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                        FaceTrackedEmojiOverlay(
                            trackedFaces = stageState.hardwareState.trackedFaces,
                            previewWidthPx = stageState.hardwareState.previewWidthPx,
                            previewHeightPx = stageState.hardwareState.previewHeightPx,
                            activeEmojiLens = stageState.hardwareState.activeEmojiLens,
                            activeFilter = stageState.hardwareState.activeFilter,
                            filterIntensity = stageState.hardwareState.filterIntensity
                        )
                        ViewfinderHudOverlay(
                            qualityBadge = "${session.qualityPreset.specBadge} • ${stageState.hardwareState.activeFilter.displayName}",
                            isRecording = stageState.hardwareState.isVideoRecording,
                            recordingSeconds = stageState.hardwareState.recordingElapsedSeconds,
                            hasTorchUnit = stageState.hardwareState.hasTorchUnit,
                            torchEnabled = stageState.hardwareState.torchEnabled,
                            linearZoom = stageState.hardwareState.linearZoom,
                            captureMode = stageState.hardwareState.captureMode,
                            isBakingFilter = stageState.hardwareState.isBakingVideoFilter,
                            onSelectZoom = onSelectZoom,
                            onSelectCaptureMode = onSelectCaptureMode,
                            onFlipCamera = { previewViewRef?.let { onFlipCamera(lifecycleOwner, it) } },
                            onToggleTorch = onToggleTorch
                        )
                    }

                    stageState.isCameraOn && !hasCameraPerm -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = FontAwesomeIcons.Solid.Video,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(28.dp)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Camera & Studio Mic Permission Needed",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Allow camera and microphone access to broadcast crisp 1080p video or switch back to Acoustic Audio mode.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { onSetCameraEnabled(false) }) {
                                    Text("Acoustic Desk")
                                }
                                Button(
                                    onClick = {
                                        permissionLauncher.launch(
                                            arrayOf(
                                                Manifest.permission.CAMERA,
                                                Manifest.permission.RECORD_AUDIO
                                            )
                                        )
                                    },
                                    modifier = Modifier.testTag("grant_camera_perm_button")
                                ) {
                                    Text("Grant Camera")
                                }
                            }
                        }
                    }

                    session.hasPlayableBroadcastStream -> {
                        LiveStageRemoteStreamViewport(
                            streamUrl = session.playableVideoUrl,
                            qualityBadge = session.qualityPreset.specBadge
                        )
                    }

                    else -> {
                        AcousticHarmonicStageCanvas(
                            session = session,
                            micLevel = stageState.hardwareState.micLevel,
                            spectrumBands = stageState.hardwareState.spectrumBands,
                            isMuted = stageState.isMuted,
                            hasAudioPermission = hasAudioPerm
                        )
                    }
                }

                // Real-time TikTok-style Floating Emoji Fountains over Spotlight
                TikTokEmojiFountainOverlay(bursts = stageState.floatingBursts)
            }
        }

        val statusBanner = stageState.hardwareState.hardwareError ?: stageState.hardwareState.lastRecordingMessage
        val isHardwareErr = stageState.hardwareState.hardwareError != null
        if (!statusBanner.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                shape = RoundedCornerShape(10.dp),
                color = if (isHardwareErr) {
                    ErrorContainer
                } else {
                    LiveGreenContainer
                },
                border = BorderStroke(
                    0.75.dp,
                    if (isHardwareErr) ErrorRed else LiveGreen
                )
            ) {
                Text(
                    text = statusBanner,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isHardwareErr) ErrorOnContainer else LiveGreen,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }

        // Collapsible 2025 CameraBooth FX & Emoji AR Bar when Studio Camera is live
        if (stageState.isCameraOn && hasCameraPerm && showRoomBoothFx) {
            Spacer(modifier = Modifier.height(8.dp))
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                shape = RoundedCornerShape(14.dp),
                color = SecondaryBackground.copy(alpha = 0.94f),
                border = BorderStroke(0.75.dp, accent.copy(alpha = 0.55f))
            ) {
                Box(modifier = Modifier.padding(vertical = 10.dp)) {
                    CameraBoothFxStrip(
                        selectedFilter = stageState.hardwareState.activeFilter,
                        filterIntensity = stageState.hardwareState.filterIntensity,
                        selectedEmojiLens = stageState.hardwareState.activeEmojiLens,
                        onSelectFilter = onSelectBoothFilter,
                        onFilterIntensityChange = onFilterIntensityChange,
                        onSelectEmojiLens = onSelectEmojiLens
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // 3. Asymmetric Orbital Speaker Podium
        OrbitalPodiumRow(
            session = session,
            participants = stageState.participants
        )

        // 4. Synced Agenda Chapter Ticker (if agenda items exist)
        if (session.agendaItems.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            AgendaChapterTicker(
                session = session,
                isHost = stageState.isHost,
                onSelectChapter = onSelectAgendaChapter,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        // 5. Lower 3-Tab Studio Console Selector
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            RoomConsoleTab.entries.forEachIndexed { idx, tab ->
                val selected = idx == selectedConsoleTabIndex
                val queueBadge = if (tab == RoomConsoleTab.STAGE_QUEUE) {
                    val raisedCount = stageState.participants.count { it.handRaised }
                    if (raisedCount > 0) " ($raisedCount)" else " (${stageState.participants.size})"
                } else ""

                Surface(
                    onClick = { selectedConsoleTabIndex = idx },
                    shape = RoundedCornerShape(10.dp),
                    color = if (selected) accent.copy(alpha = 0.16f) else CardSurface,
                    border = BorderStroke(
                        width = if (selected) 1.dp else 0.75.dp,
                        color = if (selected) accent else CharcoalBorder
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag(tab.tag)
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 9.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "${tab.label}$queueBadge",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) accent else SecondaryText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // 6. Active Console Tab Content
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        ) {
            when (consoleTab) {
                RoomConsoleTab.LOUNGE -> {
                    WatchPartyChatCard(
                        roomId = session.kibandaChatRoomId,
                        targetTitle = "${session.format.label}: ${session.title}",
                        messages = stageState.loungeMessages,
                        isSignedIn = stageState.isSignedIn,
                        currentUserName = stageState.selfParticipant?.displayName
                            ?: session.hostName,
                        onSendMessage = onSendLoungeMessage,
                        onCheerMessage = onCheerLoungeMessage,
                        onPromptSignIn = onPromptSignIn,
                        fillAvailableHeight = true,
                        headerEyebrow = "STAGE LIVE LOUNGE",
                        signedOutHint = "Sign in with Google to join the live stage conversation and drop emoji bursts.",
                        emptyStateHint = "Live lounge is open — greet speakers or drop a reaction!",
                        signInButtonText = "Sign in with Google to Join Lounge",
                        modifier = Modifier.fillMaxSize()
                    )
                }

                RoomConsoleTab.STAGE_QUEUE -> {
                    StageAndQueuePanel(
                        session = session,
                        participants = stageState.participants,
                        isHost = stageState.isHost,
                        onPromoteToCoHost = onPromoteToCoHost,
                        onMoveToAudience = onMoveToAudience,
                        onToggleMuteParticipant = onToggleMuteParticipant
                    )
                }

                RoomConsoleTab.AGENDA_TAKES -> {
                    AgendaAndTakesPanel(
                        session = session,
                        isHost = stageState.isHost,
                        localTakes = stageState.localTakes,
                        uploadingTakeId = stageState.uploadingTakeId,
                        replayUploadProgress = stageState.replayUploadProgress,
                        onSelectAgendaChapter = onSelectAgendaChapter,
                        onPlayLocalTake = onPlayLocalTake,
                        onUploadTakeAsReplay = onUploadTakeAsReplay
                    )
                }
            }
        }

        // Quick Floating Emoji Burst Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf("🔥", "😍", "🫶", "🤩", "🥳", "💯", "👏").forEach { emoji ->
                Surface(
                    onClick = { onTriggerEmojiBurst(emoji) },
                    shape = CircleShape,
                    color = CardSurface,
                    border = BorderStroke(0.75.dp, CharcoalBorder),
                    modifier = Modifier
                        .weight(1f)
                        .height(34.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(text = emoji, fontSize = 15.sp)
                    }
                }
            }
        }

        // 7. Bottom Tactile Broadcast Control Dock
        BroadcastControlDock(
            stageState = stageState,
            hasAudioPermission = hasAudioPerm,
            showBoothFx = showRoomBoothFx,
            onRequestAudioAndCamera = {
                permissionLauncher.launch(
                    arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
                )
            },
            onToggleMute = onToggleMute,
            onToggleCamera = { onSetCameraEnabled(!stageState.isCameraOn) },
            onToggleHdRecording = onToggleHdRecording,
            onToggleRaiseHand = onToggleRaiseHand,
            onToggleBoothFx = { showRoomBoothFx = !showRoomBoothFx }
        )
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun LiveStageRemoteStreamViewport(
    streamUrl: String,
    qualityBadge: String
) {
    val context = LocalContext.current
    var streamError by remember(streamUrl) { mutableStateOf<String?>(null) }

    val player = remember(streamUrl) {
        ExoPlayer.Builder(context)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .build(),
                true
            )
            .build()
            .apply {
                setMediaItem(MediaItem.fromUri(streamUrl))
                prepare()
                playWhenReady = true
            }
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                streamError = "Unable to connect to live video feed."
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) {
                    streamError = null
                }
            }
        }
        player.addListener(listener)
        onDispose {
            runCatching {
                player.removeListener(listener)
                player.stop()
                player.release()
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = true
                    this.player = player
                }
            },
            update = { view ->
                if (view.player != player) view.player = player
            },
            modifier = Modifier.fillMaxSize()
        )
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = PrimaryBackground.copy(alpha = 0.8f),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(10.dp)
        ) {
            Text(
                text = "HD FEED • $qualityBadge",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = LiveGreen,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
        streamError?.let { errText ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(SecondaryBackground.copy(alpha = 0.94f))
                    .padding(16.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = errText,
                        style = MaterialTheme.typography.labelLarge,
                        color = ErrorRed,
                        fontWeight = FontWeight.Bold
                    )
                    OutlinedButton(
                        onClick = {
                            streamError = null
                            player.setMediaItem(MediaItem.fromUri(streamUrl))
                            player.prepare()
                            player.playWhenReady = true
                        },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, CharcoalBorder)
                    ) {
                        Text("Retry Stream")
                    }
                }
            }
        }
    }
}

@Composable
private fun AgendaChapterTicker(
    session: LiveSession,
    isHost: Boolean,
    onSelectChapter: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val total = session.agendaItems.size
    val idx = session.activeAgendaIndex.coerceIn(0, (total - 1).coerceAtLeast(0))
    val currentTitle = session.agendaItems.getOrNull(idx).orEmpty()

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = CardSurface,
        border = BorderStroke(0.75.dp, CharcoalBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "CH ${idx + 1}/$total",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.ExtraBold,
                color = PrimaryGold
            )
            Text(
                text = currentTitle,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = PrimaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (isHost && total > 1) {
                IconButton(
                    enabled = idx > 0,
                    onClick = { onSelectChapter(idx - 1) },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        imageVector = FontAwesomeIcons.Solid.ChevronUp,
                        contentDescription = "Previous agenda chapter",
                        modifier = Modifier.size(12.dp)
                    )
                }
                IconButton(
                    enabled = idx < total - 1,
                    onClick = { onSelectChapter(idx + 1) },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        imageVector = FontAwesomeIcons.Solid.ChevronDown,
                        contentDescription = "Next agenda chapter",
                        modifier = Modifier.size(12.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun StageAndQueuePanel(
    session: LiveSession,
    participants: List<LiveSessionParticipant>,
    isHost: Boolean,
    onPromoteToCoHost: (LiveSessionParticipant) -> Unit,
    onMoveToAudience: (LiveSessionParticipant) -> Unit,
    onToggleMuteParticipant: (LiveSessionParticipant) -> Unit
) {
    val ordered = remember(participants) {
        participants.sortedWith(
            compareByDescending<LiveSessionParticipant> { it.role == StageRole.HOST }
                .thenByDescending { it.handRaised }
                .thenByDescending { it.role == StageRole.CO_HOST }
        )
    }

    if (ordered.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = "Participants joining this ${session.format.label} will appear here in real time.",
                style = MaterialTheme.typography.bodySmall,
                color = SecondaryText
            )
        }
        return
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("room_participants_list"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(bottom = 8.dp)
    ) {
        items(ordered, key = { it.userId }) { p ->
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = CardSurface,
                border = BorderStroke(
                    width = if (p.handRaised) 1.25.dp else 0.75.dp,
                    color = if (p.handRaised) PrimaryGold else CharcoalBorder
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = p.displayName.ifBlank { "Member" },
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = PrimaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = p.role.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (p.role == StageRole.LISTENER) SecondaryText else LiveGreen
                            )
                        }
                        if (p.handRaised) {
                            Text(
                                text = "✋ Hand raised to speak",
                                style = MaterialTheme.typography.labelSmall,
                                color = PrimaryGold,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    if (isHost && p.role != StageRole.HOST) {
                        if (p.role == StageRole.LISTENER) {
                            Button(
                                onClick = { onPromoteToCoHost(p) },
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = PrimaryGold,
                                    contentColor = PrimaryBackground
                                ),
                                contentPadding = PaddingValues(horizontal = 10.dp),
                                modifier = Modifier
                                    .height(40.dp)
                                    .testTag("promote_cohost_${p.userId}")
                            ) {
                                Text("Invite to Stage", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                            }
                        } else {
                            IconButton(
                                onClick = { onToggleMuteParticipant(p) },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = if (p.muted) FontAwesomeIcons.Solid.VolumeMute else FontAwesomeIcons.Solid.Microphone,
                                    contentDescription = "Mute or unmute speaker",
                                    tint = if (p.muted) SecondaryText else LiveGreen,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                            OutlinedButton(
                                onClick = { onMoveToAudience(p) },
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, CharcoalBorder),
                                contentPadding = PaddingValues(horizontal = 10.dp),
                                modifier = Modifier.height(40.dp)
                            ) {
                                Text("Audience", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AgendaAndTakesPanel(
    session: LiveSession,
    isHost: Boolean,
    localTakes: List<LocalStudioRecording>,
    uploadingTakeId: String?,
    replayUploadProgress: Int,
    onSelectAgendaChapter: (Int) -> Unit,
    onPlayLocalTake: (LocalStudioRecording) -> Unit,
    onUploadTakeAsReplay: (LocalStudioRecording) -> Unit
) {
    val takeContext = LocalContext.current
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(bottom = 8.dp)
    ) {
        if (session.replayUrl.isNotBlank()) {
            item(key = "cloud_replay_active_banner") {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = LiveGreenContainer,
                    border = BorderStroke(1.dp, LiveGreen.copy(alpha = 0.65f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = FontAwesomeIcons.Solid.CheckCircle,
                            contentDescription = null,
                            tint = LiveGreen,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "Cloud Replay Published — Audience can stream this stage replay anytime.",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = LiveGreen
                        )
                    }
                }
            }
        }

        if (session.agendaItems.isNotEmpty()) {
            item(key = "agenda_section_title") {
                Text(
                    text = "LIVE CHAPTERS",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = PrimaryGold
                )
            }
            itemsIndexed(session.agendaItems, key = { idx, item -> "ch_${idx}_$item" }) { idx, chapter ->
                val isCurrent = idx == session.activeAgendaIndex
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isCurrent) LiveGreenContainer else CardSurface,
                    border = BorderStroke(
                        0.75.dp,
                        if (isCurrent) LiveGreen else CharcoalBorder
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .let { mod ->
                            if (isHost) mod.clickable { onSelectAgendaChapter(idx) } else mod
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "${idx + 1}.",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (isCurrent) LiveGreen else SecondaryText
                        )
                        Text(
                            text = chapter,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                            color = PrimaryText,
                            modifier = Modifier.weight(1f)
                        )
                        if (isCurrent) {
                            Icon(
                                imageVector = FontAwesomeIcons.Solid.CheckCircle,
                                contentDescription = "Active chapter",
                                tint = LiveGreen,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }
        }

        if (localTakes.isNotEmpty()) {
            item(key = "takes_section_title") {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "STUDIO HD RECORDINGS",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = PrimaryGold
                )
            }
            items(localTakes, key = { it.id }) { take ->
                val isUploadingThis = uploadingTakeId == take.id
                Surface(
                    onClick = { onPlayLocalTake(take) },
                    shape = RoundedCornerShape(10.dp),
                    color = CardSurface,
                    border = BorderStroke(0.75.dp, CharcoalBorder)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = FontAwesomeIcons.Solid.Play,
                            contentDescription = null,
                            tint = LiveGreen,
                            modifier = Modifier.size(13.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = take.title,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = PrimaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (isUploadingThis) {
                                    "Uploading cloud replay... $replayUploadProgress%"
                                } else {
                                    "${take.qualityLabel} • ${take.formattedDuration} • ${take.formattedSize}"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isUploadingThis) PrimaryGold else SecondaryText
                            )
                        }
                        if (isHost) {
                            IconButton(
                                onClick = { onUploadTakeAsReplay(take) },
                                enabled = uploadingTakeId == null,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("room_upload_take_replay_${take.id}")
                            ) {
                                if (isUploadingThis) {
                                    CircularProgressIndicator(
                                        color = PrimaryGold,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(16.dp)
                                    )
                                } else {
                                    Icon(
                                        imageVector = FontAwesomeIcons.Solid.CloudUploadAlt,
                                        contentDescription = "Publish replay to cloud",
                                        tint = LiveGreen,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            }
                        }
                        IconButton(
                            onClick = {
                                MediaShareHelper.shareLocalMedia(
                                    context = takeContext,
                                    title = take.title,
                                    rawUriString = take.contentUri,
                                    isPhoto = false
                                )
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("room_share_take_${take.id}")
                        ) {
                            Icon(
                                imageVector = FontAwesomeIcons.Solid.ShareAlt,
                                contentDescription = stringResource(R.string.cd_share_take),
                                tint = PrimaryGold,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BroadcastControlDock(
    stageState: ActiveLiveStageUiState,
    hasAudioPermission: Boolean,
    showBoothFx: Boolean,
    onRequestAudioAndCamera: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleCamera: () -> Unit,
    onToggleHdRecording: () -> Unit,
    onToggleRaiseHand: () -> Unit,
    onToggleBoothFx: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 8.dp),
        shape = RoundedCornerShape(18.dp),
        color = SecondaryBackground,
        border = BorderStroke(0.75.dp, CharcoalBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (stageState.canBroadcastOnStage) {
                DockActionPill(
                    icon = if (stageState.isMuted) FontAwesomeIcons.Solid.VolumeMute else FontAwesomeIcons.Solid.Microphone,
                    label = if (stageState.isMuted) "Unmute" else "Mic Live",
                    highlighted = !stageState.isMuted,
                    highlightColor = LiveGreen,
                    contentDesc = stringResource(R.string.cd_mic_toggle),
                    testTag = "dock_mic_button",
                    onClick = {
                        if (!hasAudioPermission && stageState.isMuted) {
                            onRequestAudioAndCamera()
                        } else {
                            onToggleMute()
                        }
                    },
                    modifier = Modifier.weight(1f)
                )

                DockActionPill(
                    icon = FontAwesomeIcons.Solid.Video,
                    label = if (stageState.isCameraOn) "Cam On" else "Camera",
                    highlighted = stageState.isCameraOn,
                    highlightColor = PrimaryGold,
                    contentDesc = stringResource(R.string.cd_camera_toggle),
                    testTag = "dock_camera_button",
                    onClick = onToggleCamera,
                    modifier = Modifier.weight(1f)
                )

                if (stageState.isCameraOn) {
                    DockActionPill(
                        icon = FontAwesomeIcons.Solid.Camera,
                        label = if (showBoothFx) "Hide FX" else "FX Filters",
                        highlighted = showBoothFx || stageState.hardwareState.activeFilter != CameraBoothFilter.NATURAL ||
                            stageState.hardwareState.activeEmojiLens != CameraEmojiLens.NONE,
                        highlightColor = PrimaryGold,
                        contentDesc = "Toggle live stage video filters and emoji AR",
                        testTag = "dock_booth_fx_button",
                        onClick = onToggleBoothFx,
                        modifier = Modifier.weight(1f)
                    )
                }

                DockActionPill(
                    icon = FontAwesomeIcons.Solid.BroadcastTower,
                    label = when {
                        stageState.hardwareState.isVideoRecording -> "Stop"
                        stageState.hardwareState.isBakingVideoFilter -> "Saving"
                        stageState.isCameraOn -> "REC"
                        else -> "REC HD"
                    },
                    highlighted = stageState.hardwareState.isVideoRecording ||
                        stageState.hardwareState.isBakingVideoFilter,
                    highlightColor = if (stageState.hardwareState.isBakingVideoFilter) {
                        PrimaryGold
                    } else {
                        ErrorRed
                    },
                    contentDesc = stringResource(R.string.cd_record_toggle),
                    testTag = "dock_record_button",
                    onClick = onToggleHdRecording,
                    modifier = Modifier.weight(1f)
                )
            } else {
                DockActionPill(
                    icon = FontAwesomeIcons.Solid.Microphone,
                    label = if (stageState.handRaised) "Hand Up ✋" else "Raise Hand",
                    highlighted = stageState.handRaised,
                    highlightColor = PrimaryGold,
                    contentDesc = stringResource(R.string.cd_raise_hand),
                    testTag = "dock_raise_hand_button",
                    onClick = onToggleRaiseHand,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun DockActionPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    highlighted: Boolean,
    highlightColor: androidx.compose.ui.graphics.Color,
    contentDesc: String,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (highlighted) highlightColor.copy(alpha = 0.18f) else CardSurface,
        border = BorderStroke(
            width = if (highlighted) 1.dp else 0.75.dp,
            color = if (highlighted) highlightColor else CharcoalBorder
        ),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDesc,
                tint = if (highlighted) highlightColor else PrimaryText,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontSize = 11.sp,
                fontWeight = if (highlighted) FontWeight.Bold else FontWeight.Medium,
                color = if (highlighted) highlightColor else PrimaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
