package com.example.ui.screens

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import com.example.data.repository.KibandaRepository
import com.example.data.repository.LiveMatchChannelRepository
import com.example.model.FootballMatch
import com.example.model.KibandaReactionType
import com.example.model.KibandaRoomIds
import com.example.model.LiveMatchChannel
import com.example.model.MatchStatusPhase
import com.example.player.PipWindowHelper
import com.example.player.SilverScreenCastManager
import com.example.ui.components.CastDeviceDialog
import com.example.ui.components.KibandaChatBottomSheet
import com.example.ui.components.KibandaReactionStrip
import com.example.ui.components.SilverScreenVideoSurface
import com.example.ui.components.SystemImmersiveFullscreenEffect
import com.example.ui.components.findPlayerActivity
import com.example.ui.components.rememberIsInPipMode
import com.example.ui.components.rememberSilverScreenPlayerController
import com.example.ui.components.setLandscapeFullscreen
import com.example.ui.components.trackPipVideoBounds
import com.example.ui.theme.AmberPrimary
import com.example.ui.theme.CinemaBrandFontFamily
import com.example.ui.theme.EmeraldMatch
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.ArrowLeft
import compose.icons.fontawesomeicons.solid.BroadcastTower
import compose.icons.fontawesomeicons.solid.Compress
import compose.icons.fontawesomeicons.solid.Expand
import compose.icons.fontawesomeicons.solid.Futbol
import compose.icons.fontawesomeicons.solid.Headphones
import compose.icons.fontawesomeicons.solid.Lock
import compose.icons.fontawesomeicons.solid.Pause
import compose.icons.fontawesomeicons.solid.Play
import compose.icons.fontawesomeicons.solid.SlidersH
import compose.icons.fontawesomeicons.solid.SyncAlt
import compose.icons.fontawesomeicons.solid.Tv
import compose.icons.fontawesomeicons.solid.Unlock
import compose.icons.fontawesomeicons.solid.Video
import compose.icons.fontawesomeicons.solid.VolumeMute
import compose.icons.fontawesomeicons.solid.VolumeUp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

@Composable
fun LiveFootballPlayerContainer(
    initialTitle: String,
    initialCompetition: String,
    initialQualityLabel: String,
    initialStreamUrl: String,
    initialChannelId: String,
    liveChannels: List<LiveMatchChannel>,
    liveMatches: List<FootballMatch>,
    kibandaRepository: KibandaRepository? = null,
    currentUserId: String = "",
    currentUserDisplayName: String = "",
    isCuratorAdmin: Boolean = false,
    isSignedIn: Boolean = false,
    onRequestSignIn: () -> Unit = {},
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findPlayerActivity() }
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val isInPipMode = rememberIsInPipMode()
    val pipSupported = remember(context) { PipWindowHelper.isPipSupported(context) }

    var activeChannelId by remember(initialChannelId) { mutableStateOf(initialChannelId) }
    var activeTitle by remember(initialTitle) { mutableStateOf(initialTitle) }
    var activeCompetition by remember(initialCompetition) { mutableStateOf(initialCompetition) }
    var activeQuality by remember(initialQualityLabel) { mutableStateOf(initialQualityLabel) }
    var activeStreamUrl by remember(initialStreamUrl) { mutableStateOf(initialStreamUrl) }
    var failedStreamUrls by remember(activeChannelId) { mutableStateOf(emptySet<String>()) }

    val exitPlayer: () -> Unit = {
        activity.setLandscapeFullscreen(false)
        onBack()
    }

    val controller = rememberSilverScreenPlayerController(
        streamUrl = activeStreamUrl,
        isLiveStream = true,
        title = activeTitle,
        subtitle = activeCompetition,
        onExitPlayer = exitPlayer
    )

    LaunchedEffect(controller.playbackError, activeChannelId, activeStreamUrl) {
        if (controller.playbackError != null) {
            val nextBackup = LiveMatchChannelRepository.getFallbackUrls(
                channelId = activeChannelId,
                title = activeTitle,
                currentStreamUrl = activeStreamUrl
            ).firstOrNull { candidate -> candidate !in failedStreamUrls }
            if (nextBackup != null) {
                failedStreamUrls = failedStreamUrls + activeStreamUrl
                activeStreamUrl = nextBackup
            }
        }
    }

    var isFullscreen by remember { mutableStateOf(false) }
    var isLocked by remember { mutableStateOf(false) }
    var controlsVisible by remember { mutableStateOf(true) }
    var interactionTick by remember { mutableIntStateOf(0) }
    var showCastSheet by remember { mutableStateOf(false) }
    var showKibandaSheet by remember { mutableStateOf(false) }
    var isPostingKibanda by remember { mutableStateOf(false) }
    var kibandaError by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val castState by SilverScreenCastManager.state.collectAsStateWithLifecycle()

    val kibandaRoomId = remember(activeChannelId, activeTitle) {
        KibandaRoomIds.forLiveMatch(activeChannelId, activeTitle)
    }
    val kibandaFlow = remember(kibandaRepository, kibandaRoomId, isSignedIn) {
        if (kibandaRepository != null && isSignedIn) {
            kibandaRepository.observeMessages(kibandaRoomId)
        } else {
            flowOf(emptyList())
        }
    }
    val kibandaMessages by kibandaFlow.collectAsStateWithLifecycle(initialValue = emptyList())

    val postKibandaMessage: (KibandaReactionType, String) -> Unit = { reaction, text ->
        if (!isSignedIn || kibandaRepository == null) {
            onRequestSignIn()
        } else if (!isPostingKibanda) {
            scope.launch {
                isPostingKibanda = true
                kibandaError = null
                kibandaRepository.postMessage(
                    roomId = kibandaRoomId,
                    senderName = currentUserDisplayName,
                    reactionType = reaction,
                    messageText = text
                ).onFailure { err ->
                    kibandaError = err.localizedMessage ?: "Unable to post reaction right now."
                }
                isPostingKibanda = false
            }
        }
    }

    val effectiveFullscreen = isFullscreen || isLandscape

    SystemImmersiveFullscreenEffect(isFullscreen = effectiveFullscreen && !isInPipMode)

    LaunchedEffect(controlsVisible, controller.isPlaying, isLocked, interactionTick) {
        if (controlsVisible && controller.isPlaying && !isLocked) {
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

    val liveResolutionLabel = controller.detectedResolutionLabel.takeIf { it.isNotBlank() }
        ?: activeQuality.ifBlank { "HD" }
    val qualityHudText = if (controller.detectedResolutionLabel.isNotBlank() &&
        controller.qualityPreset.shortLabel != controller.detectedResolutionLabel
    ) {
        "${controller.qualityPreset.shortLabel} • ${controller.detectedResolutionLabel}"
    } else {
        controller.qualityPreset.shortLabel
    }

    if (isInPipMode) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            SilverScreenVideoSurface(
                controller = controller,
                loadingLabel = "Connecting...",
                errorTitle = "Broadcast Interrupted",
                retryLabel = "Reconnect",
                accentColor = EmeraldMatch,
                onSurfaceTap = {},
                modifier = Modifier.fillMaxSize(),
                overlayContent = {}
            )
        }
        return
    }

    if (showCastSheet) {
        CastDeviceDialog(
            mediaTitle = activeTitle.ifBlank { "Live Football Broadcast" },
            mediaSubtitle = activeCompetition,
            streamUrl = activeStreamUrl,
            isLiveStream = true,
            startPositionMs = 0L,
            onDismiss = { showCastSheet = false }
        )
    }

    if (showKibandaSheet) {
        KibandaChatBottomSheet(
            roomTitle = activeTitle.ifBlank { "Live Football Broadcast" },
            roomSubtitle = activeCompetition,
            messages = kibandaMessages,
            currentUserId = currentUserId,
            isCuratorAdmin = isCuratorAdmin,
            accentColor = EmeraldMatch,
            isPosting = isPostingKibanda,
            errorMessage = kibandaError,
            onPostMessage = postKibandaMessage,
            onCheerMessage = { msg ->
                if (!isSignedIn || kibandaRepository == null) {
                    onRequestSignIn()
                } else {
                    scope.launch { kibandaRepository.cheerMessage(kibandaRoomId, msg.id) }
                }
            },
            onDeleteMessage = { msg ->
                if (kibandaRepository != null && isSignedIn) {
                    scope.launch { kibandaRepository.deleteMessage(kibandaRoomId, msg.id) }
                }
            },
            onDismiss = { showKibandaSheet = false }
        )
    }

    val broadcastStage: @Composable (Modifier) -> Unit = { stageMod ->
        SilverScreenVideoSurface(
            controller = controller,
            loadingLabel = "Connecting to live broadcast...",
            errorTitle = "Broadcast Interrupted",
            retryLabel = "Reconnect Live",
            accentColor = EmeraldMatch,
            onSurfaceTap = {
                controlsVisible = !controlsVisible
                interactionTick++
            },
            modifier = stageMod.trackPipVideoBounds(enabled = !isInPipMode),
            isControlsOverlayVisible = controlsVisible
        ) {
            // Persistent subtle corner LIVE badge even when HUD fades out in fullscreen
            if (!controlsVisible && !controller.isBuffering && controller.playbackError == null) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = Color.Black.copy(alpha = 0.68f),
                    border = BorderStroke(1.dp, EmeraldMatch.copy(alpha = 0.7f)),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .then(
                            if (effectiveFullscreen) Modifier.windowInsetsPadding(WindowInsets.statusBars)
                            else Modifier
                        )
                        .padding(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .background(EmeraldMatch, CircleShape)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "LIVE • $liveResolutionLabel",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = EmeraldMatch
                        )
                    }
                }
            }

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
                            color = Color.Black.copy(alpha = 0.72f),
                            border = BorderStroke(1.dp, EmeraldMatch.copy(alpha = 0.7f)),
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
                                    .testTag("live_player_unlock_button")
                            ) {
                                Icon(
                                    imageVector = FontAwesomeIcons.Solid.Lock,
                                    contentDescription = "Unlock broadcast controls",
                                    tint = EmeraldMatch,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.22f))
                    ) {
                        // Broadcast Top Overlay
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(Color.Black.copy(alpha = 0.86f), Color.Transparent)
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
                                        tint = Color.White,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }

                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = EmeraldMatch,
                                    modifier = Modifier.padding(end = 8.dp)
                                ) {
                                    Text(
                                        text = "LIVE",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color.Black,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                    )
                                }

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = activeTitle.ifBlank { "Live Football" },
                                        style = MaterialTheme.typography.titleSmall,
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = activeCompetition.ifBlank { "Matchday Broadcast" },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = EmeraldMatch,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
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
                                        .testTag("live_player_cast_button")
                                ) {
                                    Icon(
                                        imageVector = FontAwesomeIcons.Solid.Video,
                                        contentDescription = "Cast to TV",
                                        tint = EmeraldMatch,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                                if (pipSupported) {
                                    IconButton(
                                        onClick = enterMiniWindow,
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("live_player_pip_button")
                                    ) {
                                        Icon(
                                            imageVector = FontAwesomeIcons.Solid.Tv,
                                            contentDescription = "Floating mini window",
                                            tint = EmeraldMatch,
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
                                        .testTag("live_player_lock_button")
                                ) {
                                    Icon(
                                        imageVector = FontAwesomeIcons.Solid.Unlock,
                                        contentDescription = "Lock controls",
                                        tint = Color.White,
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
                                        tint = Color.White,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            }
                        }

                        // Center Play/Pause + Reconnect
                        if (!controller.isBuffering && controller.playbackError == null) {
                            Row(
                                modifier = Modifier.align(Alignment.Center),
                                horizontalArrangement = Arrangement.spacedBy(20.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = EmeraldMatch,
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
                                            contentDescription = if (controller.isPlaying) "Pause broadcast" else "Resume broadcast",
                                            tint = Color.Black,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }

                                Surface(
                                    shape = CircleShape,
                                    color = Color.Black.copy(alpha = 0.6f),
                                    border = BorderStroke(1.dp, EmeraldMatch.copy(alpha = 0.55f))
                                ) {
                                    IconButton(
                                        onClick = {
                                            controller.retry()
                                            interactionTick++
                                        },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("live_player_reconnect_icon")
                                    ) {
                                        Icon(
                                            imageVector = FontAwesomeIcons.Solid.SyncAlt,
                                            contentDescription = "Reconnect stream",
                                            tint = Color.White,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }

                        // Bottom Live Broadcast Bar
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.88f))
                                    )
                                )
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                                .align(Alignment.BottomCenter),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                onClick = {
                                    controller.jumpToLiveEdge()
                                    interactionTick++
                                },
                                shape = RoundedCornerShape(8.dp),
                                color = if (controller.isAtLiveEdge) {
                                    EmeraldMatch.copy(alpha = 0.22f)
                                } else {
                                    EmeraldMatch
                                },
                                border = BorderStroke(1.dp, EmeraldMatch),
                                modifier = Modifier.testTag("live_edge_pill")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(7.dp)
                                            .background(
                                                if (controller.isAtLiveEdge) EmeraldMatch else Color.Black,
                                                CircleShape
                                            )
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = if (controller.isAtLiveEdge) "AT LIVE EDGE" else "GO LIVE",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (controller.isAtLiveEdge) EmeraldMatch else Color.Black
                                    )
                                }
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                HudActionChip(
                                    label = if (controller.isAudioOnly) "Audio" else "Video",
                                    onClick = {
                                        controller.toggleAudioOnly()
                                        interactionTick++
                                    },
                                    testTag = "live_audio_only_chip",
                                    accentColor = if (controller.isAudioOnly) EmeraldMatch else Color.White
                                )
                                HudActionChip(
                                    label = qualityHudText,
                                    onClick = {
                                        controller.cycleQualityPreset()
                                        interactionTick++
                                    },
                                    testTag = "live_quality_chip",
                                    accentColor = AmberPrimary
                                )
                                HudActionChip(
                                    label = controller.resizeOption.label,
                                    onClick = {
                                        controller.cycleResizeMode()
                                        interactionTick++
                                    },
                                    testTag = "live_resize_chip"
                                )
                                IconButton(
                                    onClick = {
                                        controller.toggleMute()
                                        interactionTick++
                                    },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("live_mute_button")
                                ) {
                                    Icon(
                                        imageVector = if (controller.isMuted) {
                                            FontAwesomeIcons.Solid.VolumeMute
                                        } else {
                                            FontAwesomeIcons.Solid.VolumeUp
                                        },
                                        contentDescription = "Toggle match audio",
                                        tint = if (controller.isMuted) MaterialTheme.colorScheme.error else Color.White,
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

    if (effectiveFullscreen) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            broadcastStage(Modifier.fillMaxSize())
        }
        return
    }

    // Portrait Stadium Broadcast Container + Matchday Companion Deck
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            shape = RoundedCornerShape(18.dp),
            color = Color.Black,
            border = BorderStroke(1.5.dp, EmeraldMatch.copy(alpha = 0.72f)),
            shadowElevation = 10.dp
        ) {
            broadcastStage(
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
            // Broadcast Header Card
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                border = BorderStroke(1.dp, EmeraldMatch.copy(alpha = 0.45f))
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
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = EmeraldMatch.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, EmeraldMatch.copy(alpha = 0.55f))
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Icon(
                                    imageVector = FontAwesomeIcons.Solid.BroadcastTower,
                                    contentDescription = null,
                                    tint = EmeraldMatch,
                                    modifier = Modifier.size(11.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (controller.isPlaying) "LIVE BROADCAST ACTIVE" else "MATCH STREAM READY",
                                    fontFamily = CinemaBrandFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp,
                                    letterSpacing = 1.1.sp,
                                    color = EmeraldMatch
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = liveResolutionLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Text(
                        text = activeTitle.ifBlank { "Live Football Broadcast" },
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = activeCompetition.ifBlank { "Matchday Live" },
                        style = MaterialTheme.typography.bodyMedium,
                        color = EmeraldMatch,
                        fontWeight = FontWeight.Medium
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { controller.retry() },
                            contentPadding = PaddingValues(horizontal = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Icon(
                                imageVector = FontAwesomeIcons.Solid.SyncAlt,
                                contentDescription = null,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Reconnect", maxLines = 1)
                        }
                        Button(
                            onClick = toggleFullscreen,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = EmeraldMatch,
                                contentColor = Color.Black
                            ),
                            contentPadding = PaddingValues(horizontal = 10.dp),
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
                            Text("Stadium View", fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { controller.cycleQualityPreset() },
                            contentPadding = PaddingValues(horizontal = 8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("live_player_quality_toggle")
                        ) {
                            Icon(
                                imageVector = FontAwesomeIcons.Solid.SlidersH,
                                contentDescription = null,
                                tint = AmberPrimary,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(controller.qualityPreset.shortLabel, maxLines = 1)
                        }

                        if (pipSupported) {
                            OutlinedButton(
                                onClick = enterMiniWindow,
                                contentPadding = PaddingValues(horizontal = 8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("live_player_mini_window_button")
                            ) {
                                Icon(
                                    imageVector = FontAwesomeIcons.Solid.Tv,
                                    contentDescription = null,
                                    tint = EmeraldMatch,
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text("Mini Window", maxLines = 1)
                            }
                        }

                        OutlinedButton(
                            onClick = { controller.toggleBackgroundPlay() },
                            contentPadding = PaddingValues(horizontal = 8.dp),
                            border = BorderStroke(
                                1.dp,
                                if (controller.backgroundPlayEnabled) EmeraldMatch.copy(alpha = 0.7f)
                                else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("live_player_background_play_toggle")
                        ) {
                            Icon(
                                imageVector = FontAwesomeIcons.Solid.VolumeUp,
                                contentDescription = null,
                                tint = if (controller.backgroundPlayEnabled) EmeraldMatch else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = if (controller.backgroundPlayEnabled) "Bg: ON" else "Bg: OFF",
                                color = if (controller.backgroundPlayEnabled) EmeraldMatch else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = { controller.toggleAudioOnly() },
                            contentPadding = PaddingValues(horizontal = 10.dp),
                            border = BorderStroke(
                                1.dp,
                                if (controller.isAudioOnly) EmeraldMatch else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("live_player_audio_only_toggle")
                        ) {
                            Icon(
                                imageVector = FontAwesomeIcons.Solid.Headphones,
                                contentDescription = null,
                                tint = if (controller.isAudioOnly) EmeraldMatch else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (controller.isAudioOnly) "Audio-Only: ON" else "Audio-Only Mode",
                                color = if (controller.isAudioOnly) EmeraldMatch else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Text(
                                text = DataUsageEstimator.formatHourlyEstimate(
                                    controller.qualityPreset,
                                    controller.isAudioOnly
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (controller.isAudioOnly || controller.autoDataSaverApplied) {
                                    EmeraldMatch
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 14.dp)
                            )
                        }
                    }
                }
            }

            if (kibandaRepository != null) {
                KibandaReactionStrip(
                    title = activeTitle.ifBlank { "Live Match" },
                    messages = kibandaMessages,
                    accentColor = EmeraldMatch,
                    isSignedIn = isSignedIn,
                    isPosting = isPostingKibanda,
                    onQuickReact = { reaction -> postKibandaMessage(reaction, "") },
                    onOpenLoungeSheet = {
                        if (!isSignedIn) {
                            onRequestSignIn()
                        } else {
                            showKibandaSheet = true
                        }
                    }
                )
            }

            // Switch Broadcast Channel Strip
            if (liveChannels.size > 1) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = FontAwesomeIcons.Solid.Tv,
                            contentDescription = null,
                            tint = EmeraldMatch,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "Switch Live Match Channel",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(liveChannels.distinctBy { it.id }, key = { it.id }) { channel ->
                            val selected = channel.id == activeChannelId || channel.streamUrl == activeStreamUrl
                            Card(
                                modifier = Modifier
                                    .width(216.dp)
                                    .clickable {
                                        activeChannelId = channel.id
                                        activeTitle = channel.matchTitle
                                        activeCompetition = channel.competition
                                        activeQuality = channel.qualityLabel
                                        activeStreamUrl = channel.streamUrl
                                    }
                                    .testTag("switch_channel_${channel.id}"),
                                shape = MaterialTheme.shapes.medium,
                                colors = CardDefaults.cardColors(
                                    containerColor = if (selected) {
                                        EmeraldMatch.copy(alpha = 0.14f)
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant
                                    }
                                ),
                                border = BorderStroke(
                                    width = if (selected) 1.4.dp else 1.dp,
                                    color = if (selected) EmeraldMatch else MaterialTheme.colorScheme.outlineVariant
                                )
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = if (selected) "WATCHING NOW" else channel.kickoffInfo.ifBlank { "LIVE" },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (selected) EmeraldMatch else MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = channel.matchTitle,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = channel.competition,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Live Scoreboard Ticker while watching
            val highlightMatches = remember(liveMatches) {
                liveMatches
                    .sortedBy {
                        when (it.phase) {
                            MatchStatusPhase.LIVE -> 0
                            MatchStatusPhase.UPCOMING -> 1
                            MatchStatusPhase.FINISHED -> 2
                        }
                    }
                    .take(8)
            }
            if (highlightMatches.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = FontAwesomeIcons.Solid.Futbol,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "Live Matchday Scores",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    highlightMatches.forEach { match ->
                        val isLive = match.phase == MatchStatusPhase.LIVE
                        Card(
                            shape = MaterialTheme.shapes.medium,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                            border = BorderStroke(
                                1.dp,
                                if (isLive) EmeraldMatch.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outlineVariant
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${match.homeShort} vs ${match.awayShort}",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = match.leagueName,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = "${match.homeScore} - ${match.awayScore}",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isLive) EmeraldMatch else MaterialTheme.colorScheme.onSurface
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = if (isLive) EmeraldMatch.copy(alpha = 0.18f)
                                        else MaterialTheme.colorScheme.surfaceContainer
                                    ) {
                                        Text(
                                            text = if (isLive && match.clockLabel.isNotBlank()) match.clockLabel else match.statusLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isLive) EmeraldMatch else MaterialTheme.colorScheme.onSurfaceVariant,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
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
