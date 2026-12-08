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
import com.example.data.local.DataUsageEstimator
import com.example.data.repository.LiveNewsBroadcastRepository
import com.example.model.LiveNewsBroadcast
import com.example.player.PipWindowHelper
import com.example.player.SilverScreenCastManager
import com.example.ui.components.CastDeviceDialog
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
import com.example.ui.theme.PrimaryBackground
import com.example.ui.theme.PrimaryGold
import com.example.ui.theme.PrimaryText
import com.example.ui.theme.SecondaryText
import com.example.ui.theme.SubtleGold
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.ArrowLeft
import compose.icons.fontawesomeicons.solid.BroadcastTower
import compose.icons.fontawesomeicons.solid.Compress
import compose.icons.fontawesomeicons.solid.Expand
import compose.icons.fontawesomeicons.solid.GlobeAfrica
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

@Composable
fun LiveNewsPlayerContainer(
    initialTitle: String,
    initialCategory: String,
    initialQualityLabel: String,
    initialStreamUrl: String,
    initialBroadcastId: String,
    liveBroadcasts: List<LiveNewsBroadcast>,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findPlayerActivity() }
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val isInPipMode = rememberIsInPipMode()
    val pipSupported = remember(context) { PipWindowHelper.isPipSupported(context) }

    var activeBroadcastId by remember(initialBroadcastId) { mutableStateOf(initialBroadcastId) }
    var activeTitle by remember(initialTitle) { mutableStateOf(initialTitle) }
    var activeCategory by remember(initialCategory) { mutableStateOf(initialCategory) }
    var activeQuality by remember(initialQualityLabel) { mutableStateOf(initialQualityLabel) }
    var activeStreamUrl by remember(initialStreamUrl) { mutableStateOf(initialStreamUrl) }
    var failedStreamUrls by remember(activeBroadcastId) { mutableStateOf(emptySet<String>()) }

    val exitPlayer: () -> Unit = {
        activity.setLandscapeFullscreen(false)
        onBack()
    }

    val controller = rememberSilverScreenPlayerController(
        streamUrl = activeStreamUrl,
        isLiveStream = true,
        title = activeTitle,
        subtitle = activeCategory,
        onExitPlayer = exitPlayer
    )

    LaunchedEffect(controller.playbackError, activeBroadcastId, activeStreamUrl) {
        if (controller.playbackError != null) {
            val nextBackup = LiveNewsBroadcastRepository.getFallbackUrls(
                broadcastId = activeBroadcastId,
                titleOrName = activeTitle,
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
    val castState by SilverScreenCastManager.state.collectAsStateWithLifecycle()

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
                .background(PrimaryBackground)
        ) {
            SilverScreenVideoSurface(
                controller = controller,
                loadingLabel = "Connecting stream...",
                errorTitle = "Broadcast Interrupted",
                retryLabel = "Reconnect",
                accentColor = PrimaryGold,
                onSurfaceTap = {},
                modifier = Modifier.fillMaxSize(),
                overlayContent = {}
            )
        }
        return
    }

    if (showCastSheet) {
        CastDeviceDialog(
            mediaTitle = activeTitle.ifBlank { "Live News Broadcast" },
            mediaSubtitle = activeCategory,
            streamUrl = activeStreamUrl,
            isLiveStream = true,
            startPositionMs = 0L,
            onDismiss = { showCastSheet = false }
        )
    }

    val broadcastStage: @Composable (Modifier) -> Unit = { stageMod ->
        SilverScreenVideoSurface(
            controller = controller,
            loadingLabel = "Connecting to live news broadcast...",
            errorTitle = "Broadcast Interrupted",
            retryLabel = "Reconnect Stream",
            accentColor = PrimaryGold,
            onSurfaceTap = {
                controlsVisible = !controlsVisible
                interactionTick++
            },
            modifier = stageMod.trackPipVideoBounds(enabled = !isInPipMode),
            isControlsOverlayVisible = controlsVisible
        ) {
            if (!controlsVisible && !controller.isBuffering && controller.playbackError == null) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = PrimaryBackground.copy(alpha = 0.78f),
                    border = BorderStroke(1.dp, PrimaryGold.copy(alpha = 0.7f)),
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
                                .background(PrimaryGold, CircleShape)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "LIVE NEWS • $liveResolutionLabel",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = PrimaryGold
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
                                    .testTag("news_player_unlock_button")
                            ) {
                                Icon(
                                    imageVector = FontAwesomeIcons.Solid.Lock,
                                    contentDescription = "Unlock controls",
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
                        // Top Bar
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

                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = PrimaryGold,
                                    modifier = Modifier.padding(end = 8.dp)
                                ) {
                                    Text(
                                        text = "LIVE",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = PrimaryBackground,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                    )
                                }

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = activeTitle.ifBlank { "Live News Broadcast" },
                                        style = MaterialTheme.typography.titleSmall,
                                        color = PrimaryText,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = activeCategory.ifBlank { "Newsroom Live Stream" },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = PrimaryGold,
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
                                        .testTag("news_player_cast_button")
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
                                            .testTag("news_player_pip_button")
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
                                        .testTag("news_player_lock_button")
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

                        // Center Play / Reconnect
                        if (!controller.isBuffering && controller.playbackError == null) {
                            Row(
                                modifier = Modifier.align(Alignment.Center),
                                horizontalArrangement = Arrangement.spacedBy(20.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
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
                                    color = PrimaryBackground.copy(alpha = 0.72f),
                                    border = BorderStroke(1.dp, PrimaryGold.copy(alpha = 0.55f))
                                ) {
                                    IconButton(
                                        onClick = {
                                            controller.retry()
                                            interactionTick++
                                        },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("news_player_reconnect_icon")
                                    ) {
                                        Icon(
                                            imageVector = FontAwesomeIcons.Solid.SyncAlt,
                                            contentDescription = "Reconnect",
                                            tint = PrimaryText,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }

                        // Bottom HUD Bar
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(Color.Transparent, PrimaryBackground.copy(alpha = 0.9f))
                                    )
                                )
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                                .align(Alignment.BottomCenter),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = GoldContainer,
                                border = BorderStroke(1.dp, PrimaryGold)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(7.dp)
                                            .background(PrimaryGold, CircleShape)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "BROADCAST STREAM",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = PrimaryGold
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
                                    testTag = "news_audio_only_chip",
                                    accentColor = if (controller.isAudioOnly) PrimaryGold else PrimaryText
                                )
                                HudActionChip(
                                    label = qualityHudText,
                                    onClick = {
                                        controller.cycleQualityPreset()
                                        interactionTick++
                                    },
                                    testTag = "news_quality_chip",
                                    accentColor = PrimaryGold
                                )
                                HudActionChip(
                                    label = controller.resizeOption.label,
                                    onClick = {
                                        controller.cycleResizeMode()
                                        interactionTick++
                                    },
                                    testTag = "news_resize_chip"
                                )
                                IconButton(
                                    onClick = {
                                        controller.toggleMute()
                                        interactionTick++
                                    },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("news_mute_button")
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
    }

    if (effectiveFullscreen) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(PrimaryBackground)
        ) {
            broadcastStage(Modifier.fillMaxSize())
        }
        return
    }

    // Portrait Live Newsroom Container & Stream Switcher Deck
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(PrimaryBackground)
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            shape = RoundedCornerShape(18.dp),
            color = PrimaryBackground,
            border = BorderStroke(1.2.dp, SubtleGold),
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
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = CardSurface),
                border = BorderStroke(1.dp, CharcoalBorder)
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
                            color = GoldContainer,
                            border = BorderStroke(1.dp, SubtleGold)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Icon(
                                    imageVector = FontAwesomeIcons.Solid.GlobeAfrica,
                                    contentDescription = null,
                                    tint = PrimaryGold,
                                    modifier = Modifier.size(11.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "LIVE NEWSROOM BROADCAST",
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
                            color = ElevatedSurface,
                            border = BorderStroke(1.dp, CharcoalBorder)
                        ) {
                            Text(
                                text = liveResolutionLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = PrimaryGold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Text(
                        text = activeTitle.ifBlank { "Live News Broadcast" },
                        style = MaterialTheme.typography.headlineSmall,
                        color = PrimaryText,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = activeCategory.ifBlank { "Live News Stream" },
                        style = MaterialTheme.typography.bodyMedium,
                        color = PrimaryGold,
                        fontWeight = FontWeight.Medium
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { controller.retry() },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, CharcoalBorder),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = ElevatedSurface,
                                contentColor = PrimaryText
                            ),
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
                                containerColor = PrimaryGold,
                                contentColor = PrimaryBackground
                            ),
                            shape = RoundedCornerShape(12.dp),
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
                            Text("Theater View", fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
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
                                .testTag("news_player_quality_toggle")
                        ) {
                            Icon(
                                imageVector = FontAwesomeIcons.Solid.SlidersH,
                                contentDescription = null,
                                tint = PrimaryGold,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(controller.qualityPreset.shortLabel, maxLines = 1)
                        }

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
                                    .testTag("news_player_mini_window_button")
                            ) {
                                Icon(
                                    imageVector = FontAwesomeIcons.Solid.Tv,
                                    contentDescription = null,
                                    tint = PrimaryGold,
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text("Mini Window", maxLines = 1)
                            }
                        }

                        OutlinedButton(
                            onClick = { controller.toggleBackgroundPlay() },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = ElevatedSurface,
                                contentColor = if (controller.backgroundPlayEnabled) PrimaryGold else SecondaryText
                            ),
                            contentPadding = PaddingValues(horizontal = 8.dp),
                            border = BorderStroke(
                                1.dp,
                                if (controller.backgroundPlayEnabled) SubtleGold
                                else CharcoalBorder
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("news_player_background_play_toggle")
                        ) {
                            Icon(
                                imageVector = FontAwesomeIcons.Solid.VolumeUp,
                                contentDescription = null,
                                tint = if (controller.backgroundPlayEnabled) PrimaryGold else SecondaryText,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = if (controller.backgroundPlayEnabled) "Bg: ON" else "Bg: OFF",
                                color = if (controller.backgroundPlayEnabled) PrimaryGold else SecondaryText,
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
                                .testTag("news_player_audio_only_toggle")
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
                            Text(
                                text = DataUsageEstimator.formatHourlyEstimate(
                                    controller.qualityPreset,
                                    controller.isAudioOnly
                                ),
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

            if (liveBroadcasts.size > 1) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = FontAwesomeIcons.Solid.BroadcastTower,
                            contentDescription = null,
                            tint = PrimaryGold,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "Switch Live News Broadcasts",
                            style = MaterialTheme.typography.titleSmall,
                            color = PrimaryText
                        )
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(liveBroadcasts.distinctBy { it.id }, key = { it.id }) { broadcast ->
                            val selected = broadcast.id == activeBroadcastId || broadcast.streamUrl == activeStreamUrl
                            Card(
                                modifier = Modifier
                                    .width(220.dp)
                                    .clickable {
                                        activeBroadcastId = broadcast.id
                                        activeTitle = broadcast.title
                                        activeCategory = broadcast.category
                                        activeQuality = broadcast.qualityLabel
                                        activeStreamUrl = broadcast.streamUrl
                                    }
                                    .testTag("switch_broadcast_${broadcast.id}"),
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = if (selected) GoldContainer else CardSurface
                                ),
                                border = BorderStroke(
                                    width = if (selected) 1.4.dp else 1.dp,
                                    color = if (selected) PrimaryGold else CharcoalBorder
                                )
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = if (selected) "WATCHING NOW" else broadcast.broadcasterName.ifBlank { "LIVE" },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = PrimaryGold,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = broadcast.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = PrimaryText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = broadcast.category,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = SecondaryText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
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
