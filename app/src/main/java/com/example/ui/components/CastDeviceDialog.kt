package com.example.ui.components

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.player.ActivePlaybackBridge
import com.example.player.CastMediaRequest
import com.example.player.SilverScreenCastManager
import com.example.ui.theme.CardSurface
import com.example.ui.theme.CharcoalBorder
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
import com.example.ui.theme.SubtleGold
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.BroadcastTower
import compose.icons.fontawesomeicons.solid.ExclamationTriangle
import compose.icons.fontawesomeicons.solid.ExternalLinkAlt
import compose.icons.fontawesomeicons.solid.Pause
import compose.icons.fontawesomeicons.solid.Play
import compose.icons.fontawesomeicons.solid.Redo
import compose.icons.fontawesomeicons.solid.SyncAlt
import compose.icons.fontawesomeicons.solid.Undo
import compose.icons.fontawesomeicons.solid.Video
import compose.icons.fontawesomeicons.solid.Wifi
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CastDeviceDialog(
    mediaTitle: String,
    mediaSubtitle: String = "",
    streamUrl: String = "",
    isLiveStream: Boolean = false,
    startPositionMs: Long = 0L,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val castState by SilverScreenCastManager.state.collectAsStateWithLifecycle()

    val effectiveUrl = streamUrl.ifBlank { ActivePlaybackBridge.streamUrl }
    val effectiveTitle = when {
        streamUrl.isNotBlank() && mediaTitle.isNotBlank() -> mediaTitle
        ActivePlaybackBridge.title.isNotBlank() -> ActivePlaybackBridge.title
        else -> mediaTitle.ifBlank { "SilverScreen" }
    }
    val effectiveSubtitle = when {
        mediaSubtitle.isNotBlank() -> mediaSubtitle
        ActivePlaybackBridge.subtitle.isNotBlank() -> ActivePlaybackBridge.subtitle
        else -> if (isLiveStream || ActivePlaybackBridge.isLive) "Live Broadcast" else "Cinema Stream"
    }
    val effectiveIsLive = if (streamUrl.isNotBlank()) isLiveStream else ActivePlaybackBridge.isLive
    val effectivePositionMs = if (streamUrl.isNotBlank()) startPositionMs else ActivePlaybackBridge.currentPositionMs()

    val activeRequest = effectiveUrl.takeIf { it.isNotBlank() }?.let { url ->
        CastMediaRequest(
            title = effectiveTitle,
            subtitle = effectiveSubtitle,
            streamUrl = url,
            isLive = effectiveIsLive,
            startPositionMs = effectivePositionMs
        )
    }

    DisposableEffect(context) {
        SilverScreenCastManager.startDiscovery(context)
        onDispose {
            SilverScreenCastManager.stopDiscovery()
        }
    }

    LaunchedEffect(castState.isScanning) {
        if (castState.isScanning) {
            delay(4500L)
            SilverScreenCastManager.finishInitialScanWindow()
        }
    }

    val openSystemWirelessCast: () -> Unit = {
        val openedCast = runCatching {
            context.startActivity(
                Intent(Settings.ACTION_CAST_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            true
        }.getOrDefault(false)
        if (!openedCast) {
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_DISPLAY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = SecondaryBackground,
        contentColor = PrimaryText,
        modifier = Modifier.testTag("cast_device_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = if (castState.connectedRouteName != null) LiveGreenContainer else GoldContainer,
                    border = BorderStroke(
                        1.dp,
                        if (castState.connectedRouteName != null) LiveGreen.copy(alpha = 0.6f) else SubtleGold
                    ),
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = FontAwesomeIcons.Solid.Video,
                            contentDescription = "Cast to Smart TV",
                            tint = if (castState.connectedRouteName != null) LiveGreen else PrimaryGold,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (castState.connectedRouteName != null) {
                            "Connected to TV"
                        } else {
                            "Cast to Smart TV"
                        },
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = PrimaryText
                    )
                    Text(
                        text = if (activeRequest != null) {
                            "Ready to cast: ${activeRequest.title}"
                        } else {
                            "Connect a TV first, or open a movie / live TV stream"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = SecondaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                OutlinedButton(
                    onClick = { SilverScreenCastManager.startDiscovery(context) },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, CharcoalBorder),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier
                        .height(40.dp)
                        .testTag("cast_rescan_button")
                ) {
                    Icon(
                        imageVector = FontAwesomeIcons.Solid.SyncAlt,
                        contentDescription = "Rescan Wi-Fi",
                        modifier = Modifier.size(12.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Scan", style = MaterialTheme.typography.labelMedium)
                }
            }

            castState.errorMessage?.takeIf { it.isNotBlank() }?.let { err ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = ErrorContainer,
                    border = BorderStroke(1.dp, ErrorRed.copy(alpha = 0.65f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("cast_error_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = FontAwesomeIcons.Solid.ExclamationTriangle,
                            contentDescription = "Cast error",
                            tint = ErrorRed,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = ErrorOnContainer,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(
                            onClick = {
                                SilverScreenCastManager.clearError()
                                SilverScreenCastManager.startDiscovery(context)
                            },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, ErrorRed.copy(alpha = 0.55f)),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.height(36.dp)
                        ) {
                            Text("Retry", style = MaterialTheme.typography.labelSmall, color = ErrorOnContainer)
                        }
                    }
                }
            }

            castState.statusMessage?.takeIf { it.isNotBlank() }?.let { msg ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = CardSurface,
                    border = BorderStroke(1.dp, CharcoalBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = SecondaryText,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            val connectedName = castState.connectedRouteName
            if (connectedName != null) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = CardSurface,
                    border = BorderStroke(1.dp, LiveGreen.copy(alpha = 0.65f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = FontAwesomeIcons.Solid.BroadcastTower,
                                contentDescription = null,
                                tint = LiveGreen,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = connectedName,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = PrimaryText
                            )
                        }

                        castState.activeCastTitle?.let { activeTitle ->
                            Text(
                                text = "Now on TV: $activeTitle",
                                style = MaterialTheme.typography.bodySmall,
                                color = SecondaryText
                            )
                        }

                        if (activeRequest != null && activeRequest.streamUrl != castState.activeCastUrl) {
                            Button(
                                onClick = { SilverScreenCastManager.castMedia(activeRequest) },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = PrimaryGold,
                                    contentColor = PrimaryBackground
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("cast_send_current_stream_button")
                            ) {
                                Icon(
                                    imageVector = FontAwesomeIcons.Solid.Play,
                                    contentDescription = null,
                                    modifier = Modifier.size(12.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Play \"${activeRequest.title}\" on TV", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (castState.activeCastUrl != null) {
                                if (!castState.activeCastIsLive) {
                                    OutlinedButton(
                                        onClick = { SilverScreenCastManager.seekRemoteBy(-15_000L) },
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, CharcoalBorder),
                                        contentPadding = PaddingValues(horizontal = 10.dp),
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("cast_remote_rewind_button")
                                    ) {
                                        Icon(
                                            imageVector = FontAwesomeIcons.Solid.Undo,
                                            contentDescription = "Rewind TV 15 seconds",
                                            modifier = Modifier.size(12.dp)
                                        )
                                    }
                                }
                                OutlinedButton(
                                    onClick = { SilverScreenCastManager.toggleRemotePlayPause() },
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, CharcoalBorder),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("cast_remote_play_pause_button")
                                ) {
                                    Icon(
                                        imageVector = if (castState.isRemotePlaying) FontAwesomeIcons.Solid.Pause else FontAwesomeIcons.Solid.Play,
                                        contentDescription = null,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        when {
                                            castState.isRemoteBuffering -> "Buffering..."
                                            castState.isRemotePlaying -> "Pause TV"
                                            else -> "Play TV"
                                        }
                                    )
                                }
                                if (!castState.activeCastIsLive) {
                                    OutlinedButton(
                                        onClick = { SilverScreenCastManager.seekRemoteBy(15_000L) },
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, CharcoalBorder),
                                        contentPadding = PaddingValues(horizontal = 10.dp),
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("cast_remote_forward_button")
                                    ) {
                                        Icon(
                                            imageVector = FontAwesomeIcons.Solid.Redo,
                                            contentDescription = "Forward TV 15 seconds",
                                            modifier = Modifier.size(12.dp)
                                        )
                                    }
                                }
                            }

                            Button(
                                onClick = { SilverScreenCastManager.disconnect() },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ErrorContainer,
                                    contentColor = ErrorOnContainer
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("cast_disconnect_button")
                            ) {
                                Text("Disconnect", fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            } else {
                when {
                    castState.isScanning && castState.routes.isEmpty() -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(130.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                CircularProgressIndicator(color = PrimaryGold)
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = "Scanning Wi-Fi for real Chromecast & Google TV devices...",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = SecondaryText
                                )
                            }
                        }
                    }

                    castState.routes.isNotEmpty() -> {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Nearby Chromecast / Google TV Devices:",
                                style = MaterialTheme.typography.labelMedium,
                                color = SecondaryText
                            )
                            castState.routes.forEach { route ->
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = CardSurface,
                                    border = BorderStroke(1.dp, CharcoalBorder),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(enabled = !castState.isSessionConnecting) {
                                            SilverScreenCastManager.connectToRoute(route.id, activeRequest)
                                        }
                                        .testTag("cast_route_item_${route.id}")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(16.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(
                                                imageVector = FontAwesomeIcons.Solid.Wifi,
                                                contentDescription = null,
                                                tint = PrimaryGold,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Column {
                                                Text(
                                                    text = route.name,
                                                    style = MaterialTheme.typography.bodyLarge,
                                                    fontWeight = FontWeight.Bold,
                                                    color = PrimaryText
                                                )
                                                Text(
                                                    text = route.description,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = SecondaryText
                                                )
                                            }
                                        }
                                        Text(
                                            text = if (route.isConnecting || castState.isSessionConnecting) "Connecting..." else "Connect",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = PrimaryGold
                                        )
                                    }
                                }
                            }
                        }
                    }

                    else -> {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = CardSurface,
                            border = BorderStroke(1.dp, CharcoalBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "No Chromecast or Google TV devices found on this Wi-Fi.",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = PrimaryText
                                )
                                Text(
                                    text = "Make sure your phone and TV are connected to the same Wi-Fi network, or use Android Wireless Display below for Miracast / Smart View TVs.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SecondaryText
                                )
                            }
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = openSystemWirelessCast,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, CharcoalBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("cast_wireless_display_button")
            ) {
                Icon(
                    imageVector = FontAwesomeIcons.Solid.ExternalLinkAlt,
                    contentDescription = null,
                    modifier = Modifier.size(13.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Open Phone Wireless Display / Smart View")
            }

            Spacer(modifier = Modifier.height(14.dp))
        }
    }
}
