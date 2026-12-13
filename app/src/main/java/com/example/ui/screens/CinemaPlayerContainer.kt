package com.example.ui.screens

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.rememberCoroutineScope
import com.example.data.local.DataUsageEstimator
import com.example.model.PlayerMode
import com.example.model.formatMediaTimestamp
import com.example.player.PipWindowHelper
import com.example.player.RadioAudioManager
import com.example.player.SilverScreenCastManager
import com.example.ui.components.CastDeviceDialog
import com.example.ui.components.SilverScreenSoundLabSheet
import com.example.ui.components.SilverScreenVideoSurface
import com.example.ui.components.SystemImmersiveFullscreenEffect
import com.example.ui.components.findPlayerActivity
import com.example.ui.components.rememberIsInPipMode
import com.example.ui.components.rememberSilverScreenPlayerController
import com.example.ui.components.setLandscapeFullscreen
import com.example.ui.components.trackPipVideoBounds
import com.example.ui.theme.CardSurface
import com.example.ui.theme.CharcoalBorder
import com.example.ui.theme.CinemaBrandFontFamily
import com.example.ui.theme.ElevatedSurface
import com.example.ui.theme.GoldContainer
import com.example.ui.theme.LiveGreen
import com.example.ui.theme.LiveGreenContainer
import com.example.ui.theme.PrimaryBackground
import com.example.ui.theme.PrimaryGold
import com.example.ui.theme.PrimaryText
import com.example.ui.theme.SecondaryBackground
import com.example.ui.theme.SecondaryText
import com.example.ui.theme.SubtleGold
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.ArrowLeft
import compose.icons.fontawesomeicons.solid.CheckCircle
import compose.icons.fontawesomeicons.solid.Compress
import compose.icons.fontawesomeicons.solid.Expand
import compose.icons.fontawesomeicons.solid.Film
import compose.icons.fontawesomeicons.solid.Headphones
import compose.icons.fontawesomeicons.solid.Lock
import compose.icons.fontawesomeicons.solid.MicrophoneAlt
import compose.icons.fontawesomeicons.solid.Pause
import compose.icons.fontawesomeicons.solid.Play
import compose.icons.fontawesomeicons.solid.Redo
import compose.icons.fontawesomeicons.solid.SlidersH
import compose.icons.fontawesomeicons.solid.TachometerAlt
import compose.icons.fontawesomeicons.solid.Tv
import compose.icons.fontawesomeicons.solid.Undo
import compose.icons.fontawesomeicons.solid.Unlock
import compose.icons.fontawesomeicons.solid.Video
import compose.icons.fontawesomeicons.solid.VolumeMute
import compose.icons.fontawesomeicons.solid.VolumeUp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.TextButton
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.draw.clip
import com.example.model.PublishedMovie
import com.example.ui.components.SubtitleTrackOption
import compose.icons.fontawesomeicons.solid.FileAlt
import compose.icons.fontawesomeicons.solid.Times

@Composable
fun CinemaPlayerContainer(
    mode: PlayerMode,
    movieId: String = "",
    title: String,
    subtitle: String,
    streamUrl: String,
    overview: String,
    runtimeMinutes: Long = 0L,
    startPositionMs: Long = 0L,
    nextEpisode: PublishedMovie? = null,
    currentUserId: String = "",
    currentUserDisplayName: String = "",
    isCuratorAdmin: Boolean = false,
    isSignedIn: Boolean = false,
    onRequestSignIn: () -> Unit = {},
    onSaveWatchProgress: (positionMs: Long, durationMs: Long) -> Unit = { _, _ -> },
    onPlayNextEpisode: (PublishedMovie) -> Unit = {},
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findPlayerActivity() }
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val isInPipMode = rememberIsInPipMode()
    val pipSupported = remember(context) { PipWindowHelper.isPipSupported(context) }

    val exitPlayer: () -> Unit = {
        activity.setLandscapeFullscreen(false)
        onBack()
    }

    val controller = rememberSilverScreenPlayerController(
        streamUrl = streamUrl,
        isLiveStream = false,
        title = title,
        subtitle = subtitle,
        initialStartPositionMs = startPositionMs,
        onExitPlayer = exitPlayer
    )

    val latestSaveProgress by rememberUpdatedState(onSaveWatchProgress)
    val latestPlayNext by rememberUpdatedState(onPlayNextEpisode)
    var latestPosMs by remember(streamUrl) { mutableStateOf(startPositionMs) }
    var latestDurMs by remember(streamUrl) { mutableStateOf(0L) }
    LaunchedEffect(controller.currentPositionMs, controller.durationMs) {
        if (controller.currentPositionMs > 0L) latestPosMs = controller.currentPositionMs
        if (controller.durationMs > 0L) latestDurMs = controller.durationMs
    }

    // Save watch progress every 5 seconds during active playback and cleanly on exit
    LaunchedEffect(controller, streamUrl) {
        while (true) {
            delay(5_000L)
            if (controller.currentPositionMs > 0L) {
                latestSaveProgress(controller.currentPositionMs, controller.durationMs)
            }
        }
    }
    DisposableEffect(streamUrl) {
        onDispose {
            if (latestPosMs > 0L) {
                latestSaveProgress(latestPosMs, latestDurMs)
            }
        }
    }

    var upNextDismissed by remember(streamUrl, nextEpisode?.id) { mutableStateOf(false) }
    var upNextCountdownSec by remember(streamUrl, nextEpisode?.id) { mutableIntStateOf(5) }
    val remainingToEndMs = (controller.durationMs - controller.currentPositionMs).coerceAtLeast(0L)
    val showUpNextOverlay = nextEpisode != null &&
        !upNextDismissed &&
        controller.playbackError == null &&
        (controller.isEnded || (controller.durationMs > 20_000L && remainingToEndMs in 1L..10_000L))

    LaunchedEffect(showUpNextOverlay, controller.isEnded, nextEpisode?.id) {
        val targetNext = nextEpisode ?: return@LaunchedEffect
        if (showUpNextOverlay && controller.isEnded) {
            upNextCountdownSec = 5
            while (upNextCountdownSec > 0) {
                delay(1_000L)
                upNextCountdownSec -= 1
            }
            latestSaveProgress(controller.durationMs.coerceAtLeast(1L), controller.durationMs.coerceAtLeast(1L))
            latestPlayNext(targetNext)
        }
    }

    var isFullscreen by remember { mutableStateOf(false) }
    var isLocked by remember { mutableStateOf(false) }
    var controlsVisible by remember { mutableStateOf(true) }
    var interactionTick by remember { mutableIntStateOf(0) }
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubPositionFraction by remember { mutableFloatStateOf(0f) }
    var showCastSheet by remember { mutableStateOf(false) }
    var showSubtitleDialog by remember { mutableStateOf(false) }
    var showSoundLabSheet by remember { mutableStateOf(false) }
    val audioDspState by RadioAudioManager.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val castState by SilverScreenCastManager.state.collectAsStateWithLifecycle()

    val subtitlePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            var displayName: String? = null
            runCatching {
                context.contentResolver.query(
                    uri,
                    arrayOf(OpenableColumns.DISPLAY_NAME),
                    null,
                    null,
                    null
                )?.use { c ->
                    if (c.moveToFirst()) {
                        val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) displayName = c.getString(idx)
                    }
                }
            }
            controller.attachExternalSubtitle(context, uri, displayName)
            showSubtitleDialog = false
        }
    }

    val effectiveFullscreen = isFullscreen || isLandscape
    val isOffline = streamUrl.startsWith("file://") || streamUrl.startsWith("content://")
    val badgeLabel = when {
        isOffline -> "OFFLINE COPY"
        mode == PlayerMode.ORIGINAL -> "ORIGINAL AUDIO"
        else -> "VJ TRANSLATED"
    }

    SystemImmersiveFullscreenEffect(isFullscreen = effectiveFullscreen && !isInPipMode)

    LaunchedEffect(controlsVisible, controller.isPlaying, isLocked, isScrubbing, interactionTick) {
        if (controlsVisible && controller.isPlaying && !isLocked && !isScrubbing) {
            delay(3600L)
            controlsVisible = false
        }
    }

    BackHandler(enabled = !isInPipMode) {
        if (isLocked) {
            controlsVisible = true
        } else if (isFullscreen) {
            isFullscreen = false
            activity.setLandscapeFullscreen(false)
        } else {
            exitPlayer()
        }
    }

    val toggleFullscreen: () -> Unit = {
        val next = !effectiveFullscreen
        isFullscreen = next
        activity.setLandscapeFullscreen(next)
        interactionTick++
    }

    val enterMiniWindow: () -> Unit = {
        controlsVisible = false
        PipWindowHelper.enterPipWindow(activity)
    }

    if (isInPipMode) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(PrimaryBackground)
        ) {
            SilverScreenVideoSurface(
                controller = controller,
                loadingLabel = "Buffering...",
                errorTitle = "Playback Interrupted",
                retryLabel = "Retry",
                accentColor = PrimaryGold,
                onSurfaceTap = {},
                enableSwipeGestures = false,
                modifier = Modifier.fillMaxSize(),
                overlayContent = {}
            )
        }
        return
    }

    if (showCastSheet) {
        CastDeviceDialog(
            mediaTitle = title.ifBlank { "SilverScreen Cinema" },
            mediaSubtitle = subtitle,
            streamUrl = streamUrl,
            isLiveStream = false,
            startPositionMs = controller.currentPositionMs,
            onDismiss = { showCastSheet = false }
        )
    }

    if (showSubtitleDialog) {
        CinemaSubtitleSelectorDialog(
            tracks = controller.availableSubtitleTracks,
            subtitlesEnabled = controller.subtitlesEnabled,
            selectedTrackId = controller.selectedSubtitleTrackId,
            externalSubtitleLabel = controller.externalSubtitleLabel,
            onSelectTrack = { opt ->
                controller.selectSubtitleTrack(opt)
                showSubtitleDialog = false
            },
            onPickSubtitleFile = {
                subtitlePickerLauncher.launch(
                    arrayOf("application/x-subrip", "text/vtt", "text/plain", "*/*")
                )
            },
            onDismiss = { showSubtitleDialog = false }
        )
    }

    if (showSoundLabSheet) {
        SilverScreenSoundLabSheet(
            isPlaying = controller.isPlaying,
            playbackSpeed = controller.playbackSpeed,
            onDismiss = { showSoundLabSheet = false }
        )
    }

    val videoViewport: @Composable (Modifier) -> Unit = { viewportMod ->
        SilverScreenVideoSurface(
            controller = controller,
            loadingLabel = "Buffering cinema stream...",
            errorTitle = "Playback Interrupted",
            retryLabel = "Retry Stream",
            accentColor = PrimaryGold,
            onSurfaceTap = {
                controlsVisible = !controlsVisible
                interactionTick++
            },
            modifier = viewportMod.trackPipVideoBounds(enabled = !isInPipMode),
            isControlsOverlayVisible = controlsVisible,
            enableSwipeGestures = true,
            isGestureLocked = isLocked
        ) {
            AnimatedVisibility(
                visible = controlsVisible,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.fillMaxSize()
            ) {
                if (isLocked) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        Surface(
                            shape = CircleShape,
                            color = PrimaryBackground.copy(alpha = 0.78f),
                            border = BorderStroke(1.dp, PrimaryGold.copy(alpha = 0.7f)),
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .padding(end = 16.dp)
                        ) {
                            IconButton(
                                onClick = {
                                    isLocked = false
                                    controlsVisible = true
                                    interactionTick++
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("player_unlock_button")
                            ) {
                                Icon(
                                    imageVector = FontAwesomeIcons.Solid.Lock,
                                    contentDescription = "Unlock player controls",
                                    tint = PrimaryGold,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(PrimaryBackground.copy(alpha = 0.24f))
                    ) {
                        // Top HUD Bar
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(PrimaryBackground.copy(alpha = 0.88f), Color.Transparent)
                                    )
                                )
                                .then(
                                    if (effectiveFullscreen) Modifier.windowInsetsPadding(WindowInsets.statusBars)
                                    else Modifier
                                )
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                                .align(Alignment.TopCenter),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                IconButton(
                                    onClick = exitPlayer,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("player_back_button")
                                ) {
                                    Icon(
                                        imageVector = FontAwesomeIcons.Solid.ArrowLeft,
                                        contentDescription = "Back",
                                        tint = PrimaryText,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = title.ifBlank { "SilverScreen Cinema" },
                                        style = MaterialTheme.typography.titleSmall,
                                        color = PrimaryText,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (subtitle.isNotBlank()) {
                                        Text(
                                            text = subtitle,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = PrimaryGold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = {
                                        showCastSheet = true
                                        interactionTick++
                                    },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("player_cast_button")
                                ) {
                                    Icon(
                                        imageVector = FontAwesomeIcons.Solid.Video,
                                        contentDescription = "Cast to TV",
                                        tint = if (castState.connectedRouteName != null) LiveGreen else PrimaryGold,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                                if (pipSupported) {
                                    IconButton(
                                        onClick = enterMiniWindow,
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("player_pip_button")
                                    ) {
                                        Icon(
                                            imageVector = FontAwesomeIcons.Solid.Tv,
                                            contentDescription = "Floating mini window",
                                            tint = PrimaryGold,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = {
                                        isLocked = true
                                        interactionTick++
                                    },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("player_lock_button")
                                ) {
                                    Icon(
                                        imageVector = FontAwesomeIcons.Solid.Unlock,
                                        contentDescription = "Lock controls",
                                        tint = PrimaryText,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                                IconButton(
                                    onClick = toggleFullscreen,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("player_fullscreen_toggle")
                                ) {
                                    Icon(
                                        imageVector = if (effectiveFullscreen) {
                                            FontAwesomeIcons.Solid.Compress
                                        } else {
                                            FontAwesomeIcons.Solid.Expand
                                        },
                                        contentDescription = "Toggle fullscreen",
                                        tint = PrimaryText,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            }
                        }

                        // Center Transport Cluster
                        if (!controller.isBuffering && controller.playbackError == null) {
                            Row(
                                modifier = Modifier.align(Alignment.Center),
                                horizontalArrangement = Arrangement.spacedBy(24.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = PrimaryBackground.copy(alpha = 0.68f),
                                    border = BorderStroke(1.dp, PrimaryText.copy(alpha = 0.25f))
                                ) {
                                    IconButton(
                                        onClick = {
                                            controller.seekBy(-10_000L)
                                            interactionTick++
                                        },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("player_rewind_10s")
                                    ) {
                                        Icon(
                                            imageVector = FontAwesomeIcons.Solid.Undo,
                                            contentDescription = "Rewind 10 seconds",
                                            tint = PrimaryText,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }

                                Surface(
                                    shape = CircleShape,
                                    color = PrimaryGold,
                                    shadowElevation = 6.dp
                                ) {
                                    IconButton(
                                        onClick = {
                                            controller.togglePlayPause()
                                            interactionTick++
                                        },
                                        modifier = Modifier
                                            .size(58.dp)
                                            .testTag("player_play_pause_button")
                                    ) {
                                        Icon(
                                            imageVector = if (controller.isPlaying) {
                                                FontAwesomeIcons.Solid.Pause
                                            } else {
                                                FontAwesomeIcons.Solid.Play
                                            },
                                            contentDescription = if (controller.isPlaying) "Pause" else "Play",
                                            tint = PrimaryBackground,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }

                                Surface(
                                    shape = CircleShape,
                                    color = PrimaryBackground.copy(alpha = 0.68f),
                                    border = BorderStroke(1.dp, PrimaryText.copy(alpha = 0.25f))
                                ) {
                                    IconButton(
                                        onClick = {
                                            controller.seekBy(10_000L)
                                            interactionTick++
                                        },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("player_forward_10s")
                                    ) {
                                        Icon(
                                            imageVector = FontAwesomeIcons.Solid.Redo,
                                            contentDescription = "Forward 10 seconds",
                                            tint = PrimaryText,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }

                        // Bottom Timeline & Utility HUD
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(Color.Transparent, PrimaryBackground.copy(alpha = 0.9f))
                                    )
                                )
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                                .align(Alignment.BottomCenter)
                        ) {
                            val totalMs = controller.durationMs.coerceAtLeast(1L)
                            val displayFraction = if (isScrubbing) {
                                scrubPositionFraction
                            } else {
                                (controller.currentPositionMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
                            }
                            val displayTimeMs = (displayFraction * totalMs).toLong()

                            Slider(
                                value = displayFraction,
                                onValueChange = { fraction ->
                                    isScrubbing = true
                                    scrubPositionFraction = fraction
                                    interactionTick++
                                },
                                onValueChangeFinished = {
                                    val target = (scrubPositionFraction * totalMs).toLong()
                                    controller.seekTo(target)
                                    isScrubbing = false
                                    interactionTick++
                                },
                                colors = SliderDefaults.colors(
                                    thumbColor = PrimaryGold,
                                    activeTrackColor = PrimaryGold,
                                    inactiveTrackColor = PrimaryText.copy(alpha = 0.28f)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(28.dp)
                                    .testTag("player_seek_slider")
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${formatMediaTimestamp(displayTimeMs)} / ${formatMediaTimestamp(controller.durationMs)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = PrimaryText,
                                    fontWeight = FontWeight.Medium
                                )

                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (!isOffline) {
                                        HudActionChip(
                                            label = if (controller.isAudioOnly) "Audio" else "Video",
                                            onClick = {
                                                controller.toggleAudioOnly()
                                                interactionTick++
                                            },
                                            testTag = "cinema_audio_only_chip",
                                            accentColor = if (controller.isAudioOnly) PrimaryGold else PrimaryText
                                        )
                                        HudActionChip(
                                            label = controller.qualityPreset.shortLabel,
                                            onClick = {
                                                controller.cycleQualityPreset()
                                                interactionTick++
                                            },
                                            testTag = "player_quality_chip",
                                            accentColor = PrimaryGold
                                        )
                                    }
                                    HudActionChip(
                                        label = if (audioDspState.dspSettings.hasActiveProcessing) "DSP" else "Sound",
                                        onClick = {
                                            showSoundLabSheet = true
                                            interactionTick++
                                        },
                                        testTag = "player_soundlab_chip",
                                        accentColor = if (audioDspState.dspSettings.hasActiveProcessing) PrimaryGold else PrimaryText
                                    )
                                    HudActionChip(
                                        label = if (controller.subtitlesEnabled) "CC ON" else "CC",
                                        onClick = {
                                            showSubtitleDialog = true
                                            interactionTick++
                                        },
                                        testTag = "player_cc_chip",
                                        accentColor = if (controller.subtitlesEnabled) LiveGreen else PrimaryText
                                    )
                                    HudActionChip(
                                        label = "${controller.playbackSpeed}x",
                                        onClick = {
                                            controller.cyclePlaybackSpeed()
                                            interactionTick++
                                        },
                                        testTag = "player_speed_chip"
                                    )
                                    HudActionChip(
                                        label = controller.resizeOption.label,
                                        onClick = {
                                            controller.cycleResizeMode()
                                            interactionTick++
                                        },
                                        testTag = "player_resize_chip"
                                    )
                                    IconButton(
                                        onClick = {
                                            controller.toggleMute()
                                            interactionTick++
                                        },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("player_mute_button")
                                    ) {
                                        Icon(
                                            imageVector = if (controller.isMuted) {
                                                FontAwesomeIcons.Solid.VolumeMute
                                            } else {
                                                FontAwesomeIcons.Solid.VolumeUp
                                            },
                                            contentDescription = "Toggle audio",
                                            tint = if (controller.isMuted) MaterialTheme.colorScheme.error else PrimaryText,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Sleek "Up Next Episode" overlay in final 10s or when episode finishes
            if (showUpNextOverlay && nextEpisode != null) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = SecondaryBackground.copy(alpha = 0.94f),
                    border = BorderStroke(1.2.dp, PrimaryGold.copy(alpha = 0.75f)),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(horizontal = 14.dp, vertical = 14.dp)
                        .width(268.dp)
                        .testTag("player_up_next_overlay")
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
                            Text(
                                text = if (controller.isEnded) {
                                    "UP NEXT IN ${upNextCountdownSec}S"
                                } else {
                                    "UP NEXT • S${nextEpisode.seasonNumber} E${nextEpisode.episodeNumber}"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Black,
                                color = PrimaryGold
                            )
                            IconButton(
                                onClick = { upNextDismissed = true },
                                modifier = Modifier
                                    .size(28.dp)
                                    .testTag("player_up_next_cancel")
                            ) {
                                Icon(
                                    imageVector = FontAwesomeIcons.Solid.Times,
                                    contentDescription = "Cancel auto-play",
                                    tint = SecondaryText,
                                    modifier = Modifier.size(12.dp)
                                )
                            }
                        }
                        Text(
                            text = nextEpisode.episodeTitle.ifBlank {
                                "S${nextEpisode.seasonNumber} E${nextEpisode.episodeNumber} • ${nextEpisode.title}"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = PrimaryText,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (controller.isEnded) {
                            LinearProgressIndicator(
                                progress = { ((5 - upNextCountdownSec).coerceIn(0, 5)) / 5f },
                                color = PrimaryGold,
                                trackColor = ElevatedSurface,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(2.dp))
                            )
                        }
                        Button(
                            onClick = {
                                latestSaveProgress(controller.durationMs.coerceAtLeast(1L), controller.durationMs.coerceAtLeast(1L))
                                latestPlayNext(nextEpisode)
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = PrimaryGold,
                                contentColor = PrimaryBackground
                            ),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(40.dp)
                                .testTag("player_up_next_play_now")
                        ) {
                            Icon(
                                imageVector = FontAwesomeIcons.Solid.Play,
                                contentDescription = null,
                                modifier = Modifier.size(11.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Play Next Episode", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }

    if (effectiveFullscreen) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(PrimaryBackground)
        ) {
            videoViewport(Modifier.fillMaxSize())
        }
        return
    }

    // Portrait Cinema Theater Container + Companion Panel
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(PrimaryBackground)
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars)
    ) {
        // Framed Cinema Theater Stage
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            shape = RoundedCornerShape(18.dp),
            color = PrimaryBackground,
            border = BorderStroke(1.dp, SubtleGold),
            shadowElevation = 10.dp
        ) {
            videoViewport(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = GoldContainer,
                    border = BorderStroke(1.dp, SubtleGold)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            imageVector = if (mode == PlayerMode.ORIGINAL) FontAwesomeIcons.Solid.Film
                            else FontAwesomeIcons.Solid.MicrophoneAlt,
                            contentDescription = null,
                            tint = PrimaryGold,
                            modifier = Modifier.size(11.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = badgeLabel,
                            fontFamily = CinemaBrandFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp,
                            letterSpacing = 1.1.sp,
                            color = PrimaryGold
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = LiveGreenContainer,
                    border = BorderStroke(1.dp, LiveGreen.copy(alpha = 0.55f))
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            imageVector = FontAwesomeIcons.Solid.CheckCircle,
                            contentDescription = null,
                            tint = LiveGreen,
                            modifier = Modifier.size(10.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = if (isOffline) "Offline Storage" else "HD Stream",
                            style = MaterialTheme.typography.labelSmall,
                            color = LiveGreen,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = title.ifBlank { "Now Playing" },
                    style = MaterialTheme.typography.headlineSmall,
                    color = PrimaryText,
                    fontWeight = FontWeight.Bold
                )
                if (subtitle.isNotBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = PrimaryGold
                    )
                }
            }

            // One-Hand Cinema Deck Controls
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = CardSurface),
                border = BorderStroke(1.dp, CharcoalBorder)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Theater Controls",
                        style = MaterialTheme.typography.labelLarge,
                        color = SecondaryText
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { controller.seekBy(-10_000L) },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, CharcoalBorder),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = ElevatedSurface,
                                contentColor = PrimaryText
                            ),
                            contentPadding = PaddingValues(horizontal = 8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Icon(
                                imageVector = FontAwesomeIcons.Solid.Undo,
                                contentDescription = null,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("-10s", maxLines = 1)
                        }

                        Button(
                            onClick = { controller.togglePlayPause() },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = PrimaryGold,
                                contentColor = PrimaryBackground
                            ),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp),
                            modifier = Modifier
                                .weight(1.3f)
                                .height(48.dp)
                        ) {
                            Icon(
                                imageVector = if (controller.isPlaying) FontAwesomeIcons.Solid.Pause
                                else FontAwesomeIcons.Solid.Play,
                                contentDescription = null,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (controller.isPlaying) "Pause" else "Play",
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }

                        OutlinedButton(
                            onClick = { controller.seekBy(10_000L) },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, CharcoalBorder),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = ElevatedSurface,
                                contentColor = PrimaryText
                            ),
                            contentPadding = PaddingValues(horizontal = 8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Icon(
                                imageVector = FontAwesomeIcons.Solid.Redo,
                                contentDescription = null,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("+10s", maxLines = 1)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { controller.cyclePlaybackSpeed() },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, CharcoalBorder),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = ElevatedSurface,
                                contentColor = PrimaryText
                            ),
                            contentPadding = PaddingValues(horizontal = 8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Icon(
                                imageVector = FontAwesomeIcons.Solid.TachometerAlt,
                                contentDescription = null,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("${controller.playbackSpeed}x", maxLines = 1)
                        }
                        if (!isOffline) {
                            OutlinedButton(
                                onClick = { controller.cycleQualityPreset() },
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, CharcoalBorder),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = ElevatedSurface,
                                    contentColor = PrimaryText
                                ),
                                contentPadding = PaddingValues(horizontal = 8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("player_quality_button")
                            ) {
                                Icon(
                                    imageVector = FontAwesomeIcons.Solid.SlidersH,
                                    contentDescription = null,
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(controller.qualityPreset.shortLabel, maxLines = 1)
                            }
                        }
                        Button(
                            onClick = toggleFullscreen,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = GoldContainer,
                                contentColor = PrimaryGold
                            ),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Icon(
                                imageVector = FontAwesomeIcons.Solid.Expand,
                                contentDescription = null,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Fullscreen", maxLines = 1)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (pipSupported) {
                            OutlinedButton(
                                onClick = enterMiniWindow,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, CharcoalBorder),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = ElevatedSurface,
                                    contentColor = PrimaryText
                                ),
                                contentPadding = PaddingValues(horizontal = 8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("player_mini_window_button")
                            ) {
                                Icon(
                                    imageVector = FontAwesomeIcons.Solid.Tv,
                                    contentDescription = null,
                                    tint = PrimaryGold,
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Mini Window", maxLines = 1)
                            }
                        }
                        OutlinedButton(
                            onClick = { showSubtitleDialog = true },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = ElevatedSurface,
                                contentColor = if (controller.subtitlesEnabled) PrimaryGold else PrimaryText
                            ),
                            contentPadding = PaddingValues(horizontal = 8.dp),
                            border = BorderStroke(
                                1.dp,
                                if (controller.subtitlesEnabled) PrimaryGold else CharcoalBorder
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("player_subtitles_button")
                        ) {
                            Icon(
                                imageVector = FontAwesomeIcons.Solid.FileAlt,
                                contentDescription = null,
                                tint = if (controller.subtitlesEnabled) PrimaryGold else SecondaryText,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (controller.subtitlesEnabled) "CC: ON" else "Subtitles",
                                color = if (controller.subtitlesEnabled) PrimaryGold else PrimaryText,
                                maxLines = 1
                            )
                        }
                        OutlinedButton(
                            onClick = { controller.toggleBackgroundPlay() },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = ElevatedSurface,
                                contentColor = if (controller.backgroundPlayEnabled) LiveGreen else SecondaryText
                            ),
                            contentPadding = PaddingValues(horizontal = 8.dp),
                            border = BorderStroke(
                                1.dp,
                                if (controller.backgroundPlayEnabled) LiveGreen.copy(alpha = 0.7f)
                                else CharcoalBorder
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("player_background_play_toggle")
                        ) {
                            Icon(
                                imageVector = FontAwesomeIcons.Solid.VolumeUp,
                                contentDescription = null,
                                tint = if (controller.backgroundPlayEnabled) LiveGreen else SecondaryText,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (controller.backgroundPlayEnabled) "Bg Play: ON" else "Bg Play: OFF",
                                color = if (controller.backgroundPlayEnabled) LiveGreen else SecondaryText,
                                maxLines = 1
                            )
                        }
                    }

                    if (!isOffline) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = { controller.toggleAudioOnly() },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = ElevatedSurface,
                                    contentColor = if (controller.isAudioOnly) PrimaryGold else PrimaryText
                                ),
                                contentPadding = PaddingValues(horizontal = 10.dp),
                                border = BorderStroke(
                                    1.dp,
                                    if (controller.isAudioOnly) PrimaryGold else CharcoalBorder
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("cinema_player_audio_only_toggle")
                            ) {
                                Icon(
                                    imageVector = FontAwesomeIcons.Solid.Headphones,
                                    contentDescription = null,
                                    tint = if (controller.isAudioOnly) PrimaryGold else SecondaryText,
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (controller.isAudioOnly) "Audio-Only: ON" else "Audio-Only Mode",
                                    color = if (controller.isAudioOnly) PrimaryGold else PrimaryText,
                                    maxLines = 1
                                )
                            }

                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = ElevatedSurface,
                                border = BorderStroke(1.dp, CharcoalBorder)
                            ) {
                                val usageLabel = buildString {
                                    append(
                                        DataUsageEstimator.formatHourlyEstimate(
                                            controller.qualityPreset,
                                            controller.isAudioOnly
                                        )
                                    )
                                    if (runtimeMinutes > 0L && !controller.isAudioOnly) {
                                        append(" • ${DataUsageEstimator.formatMovieEstimate(runtimeMinutes, controller.qualityPreset)}")
                                    }
                                }
                                Text(
                                    text = usageLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (controller.isAudioOnly || controller.autoDataSaverApplied) {
                                        LiveGreen
                                    } else {
                                        SecondaryText
                                    },
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 14.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (nextEpisode != null) {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = CardSurface),
                    border = BorderStroke(1.dp, SubtleGold),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("cinema_player_next_episode_card")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = "UP NEXT • S${nextEpisode.seasonNumber} E${nextEpisode.episodeNumber}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = PrimaryGold
                            )
                            Text(
                                text = nextEpisode.episodeTitle.ifBlank { nextEpisode.title },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = PrimaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Button(
                            onClick = { onPlayNextEpisode(nextEpisode) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = PrimaryGold,
                                contentColor = PrimaryBackground
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("cinema_player_next_episode_btn")
                        ) {
                            Icon(
                                imageVector = FontAwesomeIcons.Solid.Play,
                                contentDescription = null,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Next Ep", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            if (overview.isNotBlank()) {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = CardSurface),
                    border = BorderStroke(1.dp, CharcoalBorder)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "About This Film",
                            style = MaterialTheme.typography.titleSmall,
                            color = PrimaryText
                        )
                        Text(
                            text = overview,
                            style = MaterialTheme.typography.bodyMedium,
                            color = SecondaryText
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun HudActionChip(
    label: String,
    onClick: () -> Unit,
    testTag: String,
    accentColor: Color = PrimaryText
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        color = PrimaryBackground.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.4f)),
        modifier = Modifier.testTag(testTag)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = accentColor,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun CinemaSubtitleSelectorDialog(
    tracks: List<SubtitleTrackOption>,
    subtitlesEnabled: Boolean,
    selectedTrackId: String?,
    externalSubtitleLabel: String?,
    onSelectTrack: (SubtitleTrackOption?) -> Unit,
    onPickSubtitleFile: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ElevatedSurface,
        titleContentColor = PrimaryText,
        textContentColor = SecondaryText,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = FontAwesomeIcons.Solid.FileAlt,
                    contentDescription = null,
                    tint = PrimaryGold,
                    modifier = Modifier.size(17.dp)
                )
                Text(
                    text = "Subtitles (.SRT / .VTT)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!externalSubtitleLabel.isNullOrBlank()) {
                    Text(
                        text = "Loaded external: $externalSubtitleLabel",
                        style = MaterialTheme.typography.labelSmall,
                        color = LiveGreen
                    )
                }
                Surface(
                    onClick = { onSelectTrack(null) },
                    shape = RoundedCornerShape(10.dp),
                    color = if (!subtitlesEnabled) GoldContainer else CardSurface,
                    border = BorderStroke(1.dp, if (!subtitlesEnabled) PrimaryGold else CharcoalBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("subtitle_option_off")
                ) {
                    Text(
                        text = "Off (No Subtitles)",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (!subtitlesEnabled) FontWeight.Bold else FontWeight.Medium,
                        color = if (!subtitlesEnabled) PrimaryGold else PrimaryText,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    )
                }
                tracks.forEach { opt ->
                    val isSelected = subtitlesEnabled && selectedTrackId == opt.id
                    Surface(
                        onClick = { onSelectTrack(opt) },
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSelected) GoldContainer else CardSurface,
                        border = BorderStroke(1.dp, if (isSelected) PrimaryGold else CharcoalBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("subtitle_option_${opt.id}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = opt.label,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) PrimaryGold else PrimaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            if (opt.isExternal) {
                                Text(
                                    text = "FILE",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LiveGreen,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
                HorizontalDivider(color = CharcoalBorder)
                Button(
                    onClick = onPickSubtitleFile,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PrimaryGold,
                        contentColor = PrimaryBackground
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .testTag("pick_subtitle_file_button")
                ) {
                    Icon(FontAwesomeIcons.Solid.FileAlt, contentDescription = null, modifier = Modifier.size(13.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Load .SRT / .VTT Subtitle File", fontWeight = FontWeight.Bold)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Done", color = PrimaryGold, fontWeight = FontWeight.Bold)
            }
        }
    )
}
