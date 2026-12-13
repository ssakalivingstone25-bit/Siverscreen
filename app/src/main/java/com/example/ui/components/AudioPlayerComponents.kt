package com.example.ui.components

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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.LocalAudioItem
import com.example.model.LocalVideoItem
import com.example.model.formatAudioTimeMs
import com.example.player.RadioPlaybackState
import com.example.ui.theme.CardSurface
import com.example.ui.theme.CharcoalBorder
import com.example.ui.theme.ElevatedSurface
import com.example.ui.theme.GoldContainer
import com.example.ui.theme.LiveGreen
import com.example.ui.theme.LiveGreenContainer
import com.example.ui.theme.PrimaryBackground
import com.example.ui.theme.PrimaryGold
import com.example.ui.theme.PrimaryText
import com.example.ui.theme.SecondaryText
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Regular
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.regular.TrashAlt
import compose.icons.fontawesomeicons.solid.Backward
import compose.icons.fontawesomeicons.solid.ExpandAlt
import compose.icons.fontawesomeicons.solid.Film
import compose.icons.fontawesomeicons.solid.Forward
import compose.icons.fontawesomeicons.solid.Headphones
import compose.icons.fontawesomeicons.solid.Music
import compose.icons.fontawesomeicons.solid.Pause
import compose.icons.fontawesomeicons.solid.Play
import compose.icons.fontawesomeicons.solid.Redo
import compose.icons.fontawesomeicons.solid.StepBackward
import compose.icons.fontawesomeicons.solid.StepForward
import compose.icons.fontawesomeicons.solid.Stop
import compose.icons.fontawesomeicons.solid.Times
import compose.icons.fontawesomeicons.solid.VolumeMute
import compose.icons.fontawesomeicons.solid.VolumeUp

@Composable
fun DedicatedAudioPlayerCard(
    playbackState: RadioPlaybackState,
    hasQueueNavigation: Boolean,
    onOpenFullPlayer: () -> Unit = {},
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSeekBy: (Long) -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onToggleRepeat: () -> Unit,
    onToggleMute: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier
) {
    val audio = playbackState.activeLocalAudio ?: return
    val durationMs = playbackState.durationMs.takeIf { it > 0L } ?: audio.durationMs.coerceAtLeast(0L)
    val currentPosMs = playbackState.positionMs.coerceIn(0L, durationMs.coerceAtLeast(1L))
    var isScrubbing by remember(audio.id) { mutableStateOf(false) }
    var scrubFraction by remember(audio.id) { mutableFloatStateOf(0f) }

    val progressFraction = if (isScrubbing) {
        scrubFraction
    } else if (durationMs > 0L) {
        (currentPosMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    val displayedPosMs = if (isScrubbing && durationMs > 0L) {
        (scrubFraction * durationMs).toLong()
    } else {
        currentPosMs
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = CardSurface),
        border = BorderStroke(1.25.dp, LiveGreen.copy(alpha = 0.75f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("dedicated_audio_player_card")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            LiveGreenContainer.copy(alpha = 0.55f),
                            CardSurface
                        )
                    )
                )
                .padding(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // Header: Dedicated Audio Player badge + Mute & Stop
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onOpenFullPlayer() }
                            .testTag("open_full_audio_player_header")
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = LiveGreen,
                            modifier = Modifier.size(42.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = FontAwesomeIcons.Solid.Headphones,
                                    contentDescription = "Open Full Audio Player",
                                    tint = PrimaryBackground,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            val headerLabel = if (playbackState.dspSettings.hasActiveProcessing) {
                                "PRO AUDIO • ${playbackState.dspSettings.preset.label.uppercase()}"
                            } else {
                                "AUDIO PLAYER • ${audio.sourceLabel.uppercase()}"
                            }
                            Text(
                                text = headerLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (playbackState.dspSettings.hasActiveProcessing) PrimaryGold else LiveGreen,
                                letterSpacing = 0.8.sp,
                                maxLines = 1
                            )
                            Text(
                                text = audio.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = PrimaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = audio.artist,
                                style = MaterialTheme.typography.bodySmall,
                                color = SecondaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onOpenFullPlayer,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("audio_player_expand_button")
                        ) {
                            Icon(
                                imageVector = FontAwesomeIcons.Solid.ExpandAlt,
                                contentDescription = "Open full screen audio player",
                                tint = LiveGreen,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                        IconButton(
                            onClick = onToggleRepeat,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("audio_player_repeat_button")
                        ) {
                            Icon(
                                imageVector = FontAwesomeIcons.Solid.Redo,
                                contentDescription = if (playbackState.isRepeatOne) "Repeat track on" else "Repeat track off",
                                tint = if (playbackState.isRepeatOne) LiveGreen else SecondaryText,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                        IconButton(
                            onClick = onToggleMute,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("audio_player_mute_button")
                        ) {
                            Icon(
                                imageVector = if (playbackState.isMuted) FontAwesomeIcons.Solid.VolumeMute else FontAwesomeIcons.Solid.VolumeUp,
                                contentDescription = if (playbackState.isMuted) "Unmute audio" else "Mute audio",
                                tint = if (playbackState.isMuted) PrimaryGold else SecondaryText,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        IconButton(
                            onClick = onStop,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("audio_player_stop_button")
                        ) {
                            Icon(
                                imageVector = FontAwesomeIcons.Solid.Stop,
                                contentDescription = "Stop audio player",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }

                if (!playbackState.errorMessage.isNullOrBlank()) {
                    Text(
                        text = playbackState.errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                // Seekbar + elapsed/duration timestamps
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Slider(
                        value = progressFraction,
                        onValueChange = { value ->
                            if (durationMs > 0L) {
                                isScrubbing = true
                                scrubFraction = value.coerceIn(0f, 1f)
                            }
                        },
                        onValueChangeFinished = {
                            if (durationMs > 0L) {
                                onSeekTo((scrubFraction * durationMs).toLong())
                            }
                            isScrubbing = false
                        },
                        enabled = durationMs > 0L,
                        colors = SliderDefaults.colors(
                            thumbColor = LiveGreen,
                            activeTrackColor = LiveGreen,
                            inactiveTrackColor = ElevatedSurface
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("audio_player_seek_slider")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = formatAudioTimeMs(displayedPosMs),
                            style = MaterialTheme.typography.labelSmall,
                            color = SecondaryText
                        )
                        Text(
                            text = if (durationMs > 0L) formatAudioTimeMs(durationMs) else "--:--",
                            style = MaterialTheme.typography.labelSmall,
                            color = SecondaryText
                        )
                    }
                }

                // Transport controls: Prev, -10s, Play/Pause, +10s, Next
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onPrevious,
                        enabled = hasQueueNavigation || displayedPosMs > 3_500L,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("audio_player_previous_button")
                    ) {
                        Icon(
                            imageVector = FontAwesomeIcons.Solid.StepBackward,
                            contentDescription = "Previous track",
                            tint = if (hasQueueNavigation || displayedPosMs > 3_500L) {
                                PrimaryText
                            } else {
                                SecondaryText.copy(alpha = 0.4f)
                            },
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    IconButton(
                        onClick = { onSeekBy(-10_000L) },
                        enabled = durationMs > 0L,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("audio_player_rewind_10s_button")
                    ) {
                        Icon(
                            imageVector = FontAwesomeIcons.Solid.Backward,
                            contentDescription = "Rewind 10 seconds",
                            tint = if (durationMs > 0L) {
                                PrimaryText
                            } else {
                                SecondaryText.copy(alpha = 0.4f)
                            },
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    Button(
                        onClick = onTogglePlayPause,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = LiveGreen,
                            contentColor = PrimaryBackground
                        ),
                        contentPadding = PaddingValues(0.dp),
                        modifier = Modifier
                            .size(54.dp)
                            .testTag("active_bar_toggle_play")
                    ) {
                        if (playbackState.isBuffering) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.5.dp,
                                color = PrimaryBackground
                            )
                        } else {
                            Icon(
                                imageVector = if (playbackState.isPlaying) {
                                    FontAwesomeIcons.Solid.Pause
                                } else {
                                    FontAwesomeIcons.Solid.Play
                                },
                                contentDescription = if (playbackState.isPlaying) "Pause audio" else "Play audio",
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    IconButton(
                        onClick = { onSeekBy(10_000L) },
                        enabled = durationMs > 0L,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("audio_player_forward_10s_button")
                    ) {
                        Icon(
                            imageVector = FontAwesomeIcons.Solid.Forward,
                            contentDescription = "Forward 10 seconds",
                            tint = if (durationMs > 0L) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                            },
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    IconButton(
                        onClick = onNext,
                        enabled = hasQueueNavigation,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("audio_player_next_button")
                    ) {
                        Icon(
                            imageVector = FontAwesomeIcons.Solid.StepForward,
                            contentDescription = "Next track",
                            tint = if (hasQueueNavigation) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                            },
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun LocalAudioTrackRowCard(
    audio: LocalAudioItem,
    isActive: Boolean,
    isPlaying: Boolean,
    onTogglePlay: () -> Unit,
    onRemove: (() -> Unit)? = null
) {
    val metaParts = buildList {
        add(audio.artist)
        if (audio.durationMs > 0L) add(audio.formattedDuration)
        if (audio.formattedSize.isNotBlank()) add(audio.formattedSize)
    }.joinToString(" • ")

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onTogglePlay() }
            .testTag("audio_track_card_${audio.id}"),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isActive) LiveGreenContainer else CardSurface
        ),
        border = BorderStroke(
            width = if (isActive) 1.25.dp else 1.dp,
            color = if (isActive) LiveGreen else CharcoalBorder
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                Surface(
                    shape = CircleShape,
                    color = if (isActive) LiveGreen.copy(alpha = 0.22f) else ElevatedSurface,
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isPlaying) FontAwesomeIcons.Solid.Headphones else FontAwesomeIcons.Solid.Music,
                            contentDescription = null,
                            tint = if (isActive) LiveGreen else PrimaryGold,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = audio.title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isActive) LiveGreen else PrimaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = metaParts,
                        style = MaterialTheme.typography.labelSmall,
                        color = SecondaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onTogglePlay,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("toggle_play_audio_${audio.id}")
                ) {
                    Icon(
                        imageVector = if (isPlaying) FontAwesomeIcons.Solid.Pause else FontAwesomeIcons.Solid.Play,
                        contentDescription = if (isPlaying) "Pause track" else "Play track",
                        tint = if (isActive) LiveGreen else PrimaryGold,
                        modifier = Modifier.size(16.dp)
                    )
                }
                if (onRemove != null) {
                    IconButton(
                        onClick = onRemove,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("remove_audio_${audio.id}")
                    ) {
                        Icon(
                            imageVector = FontAwesomeIcons.Regular.TrashAlt,
                            contentDescription = "Remove audio track",
                            tint = SecondaryText,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun LocalAudioMiniPlayerBar(
    playbackState: RadioPlaybackState,
    onOpenAudioPlayer: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier
) {
    val audio = playbackState.activeLocalAudio ?: return
    val durationMs = playbackState.durationMs.takeIf { it > 0L } ?: audio.durationMs
    val progress = if (durationMs > 0L) {
        (playbackState.positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .testTag("local_audio_mini_player"),
        shape = RoundedCornerShape(14.dp),
        color = CardSurface,
        border = BorderStroke(1.dp, LiveGreen.copy(alpha = 0.75f)),
        shadowElevation = 6.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onOpenAudioPlayer() }
                        .padding(vertical = 4.dp)
                        .testTag("local_audio_mini_info"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = LiveGreenContainer,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = FontAwesomeIcons.Solid.Headphones,
                                contentDescription = null,
                                tint = LiveGreen,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = audio.title,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = PrimaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val subtitleText = when {
                        playbackState.errorMessage != null -> playbackState.errorMessage
                        playbackState.isBuffering -> "Loading audio track…"
                        durationMs > 0L ->
                            "${formatAudioTimeMs(playbackState.positionMs)} / ${formatAudioTimeMs(durationMs)} • Offline Audio"
                        playbackState.isPlaying -> "${audio.artist} • Playing offline"
                        else -> "${audio.artist} • Paused"
                    }
                        Text(
                            text = subtitleText,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (playbackState.errorMessage != null) MaterialTheme.colorScheme.error else LiveGreen,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                IconButton(
                    onClick = onTogglePlayPause,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("local_audio_mini_play_pause")
                ) {
                    if (playbackState.isBuffering) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = LiveGreen
                        )
                    } else {
                        Icon(
                            imageVector = if (playbackState.isPlaying) FontAwesomeIcons.Solid.Pause else FontAwesomeIcons.Solid.Play,
                            contentDescription = if (playbackState.isPlaying) "Pause audio" else "Play audio",
                            tint = LiveGreen,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
                IconButton(
                    onClick = onNext,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("local_audio_mini_next")
                ) {
                    Icon(
                        imageVector = FontAwesomeIcons.Solid.StepForward,
                        contentDescription = "Next audio track",
                        tint = SecondaryText,
                        modifier = Modifier.size(14.dp)
                    )
                }
                IconButton(
                    onClick = onStop,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("local_audio_mini_stop")
                ) {
                    Icon(
                        imageVector = FontAwesomeIcons.Solid.Times,
                        contentDescription = "Close audio player",
                        tint = SecondaryText,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
            if (durationMs > 0L) {
                LinearProgressIndicator(
                    progress = { progress },
                    color = LiveGreen,
                    trackColor = ElevatedSurface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(RoundedCornerShape(bottomStart = 14.dp, bottomEnd = 14.dp))
                )
            }
        }
    }
}

@Composable
fun LocalVideoTrackRowCard(
    video: LocalVideoItem,
    onPlay: () -> Unit,
    onRemove: () -> Unit
) {
    val metaParts = buildList {
        add(video.resolutionLabel)
        if (video.durationMs > 0L) add(video.formattedDuration)
        if (video.formattedSize.isNotBlank()) add(video.formattedSize)
    }.joinToString(" • ")

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onPlay() }
            .testTag("video_track_card_${video.id}"),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = CardSurface),
        border = BorderStroke(1.dp, CharcoalBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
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
                    color = GoldContainer,
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = FontAwesomeIcons.Solid.Film,
                            contentDescription = null,
                            tint = PrimaryGold,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = video.title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = PrimaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = metaParts,
                        style = MaterialTheme.typography.labelSmall,
                        color = SecondaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onPlay,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("play_picked_video_${video.id}")
                ) {
                    Icon(
                        imageVector = FontAwesomeIcons.Solid.Play,
                        contentDescription = "Play video",
                        tint = PrimaryGold,
                        modifier = Modifier.size(16.dp)
                    )
                }
                IconButton(
                    onClick = onRemove,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("remove_picked_video_${video.id}")
                ) {
                    Icon(
                        imageVector = FontAwesomeIcons.Regular.TrashAlt,
                        contentDescription = "Remove video",
                        tint = SecondaryText,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }
    }
}

