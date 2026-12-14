package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.DjDeckId
import com.example.model.DjDeckState
import com.example.model.LocalAudioItem
import com.example.model.formatAudioTimeMs
import com.example.ui.theme.CardSurface
import com.example.ui.theme.CharcoalBorder
import com.example.ui.theme.ElevatedSurface
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.GoldContainer
import com.example.ui.theme.LiveGreen
import com.example.ui.theme.LiveGreenContainer
import com.example.ui.theme.PrimaryGold
import com.example.ui.theme.PrimaryText
import com.example.ui.theme.SecondaryBackground
import com.example.ui.theme.SecondaryText
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.Music
import compose.icons.fontawesomeicons.solid.Plus
import compose.icons.fontawesomeicons.solid.TrashAlt

/**
 * Interactive 64-bar amplitude waveform scrubber driven by real decoded track RMS energy
 * (from MediaExtractor/MediaCodec). Displays played/unplayed fill, Cue marker, Hot Cue pins,
 * and active Beat Loop bracket. Supports direct tap and horizontal drag seeking.
 */
@Composable
fun DjWaveformScrubber(
    deck: DjDeckState,
    accent: Color,
    onSeekToMs: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val canSeek = deck.track != null && deck.durationMs > 0L
    val bars = deck.waveformPeaks
    val progress = deck.progressFraction

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(46.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(SecondaryBackground)
            .pointerInput(deck.track?.id, deck.durationMs) {
                if (!canSeek) return@pointerInput
                detectTapGestures { offset ->
                    val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    onSeekToMs((frac * deck.durationMs).toLong())
                }
            }
            .pointerInput(deck.track?.id, deck.durationMs) {
                if (!canSeek) return@pointerInput
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    val frac = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    onSeekToMs((frac * deck.durationMs).toLong())
                }
            }
            .testTag("dj_deck_${deck.deckId.name.lowercase()}_waveform")
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(46.dp)
                .padding(horizontal = 4.dp, vertical = 4.dp)
        ) {
            val w = size.width
            val h = size.height
            val centerY = h * 0.5f

            // Active Beat Loop bracket highlight
            if (deck.loopActive && deck.durationMs > 0L && deck.loopEndMs > deck.loopStartMs) {
                val loopStartX = ((deck.loopStartMs.toFloat() / deck.durationMs.toFloat()).coerceIn(0f, 1f)) * w
                val loopEndX = ((deck.loopEndMs.toFloat() / deck.durationMs.toFloat()).coerceIn(0f, 1f)) * w
                drawRoundRect(
                    color = PrimaryGold.copy(alpha = 0.22f),
                    topLeft = Offset(loopStartX, 0f),
                    size = Size((loopEndX - loopStartX).coerceAtLeast(4f), h),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                )
            }

            // Center baseline when no track / analyzing
            if (bars.isEmpty()) {
                drawLine(
                    color = ElevatedSurface,
                    start = Offset(0f, centerY),
                    end = Offset(w, centerY),
                    strokeWidth = 2.dp.toPx()
                )
                val playheadX = progress * w
                drawLine(
                    color = if (canSeek) accent else CharcoalBorder,
                    start = Offset(playheadX, 2f),
                    end = Offset(playheadX, h - 2f),
                    strokeWidth = 2.5.dp.toPx()
                )
                return@Canvas
            }

            val barCount = bars.size
            val slotW = w / barCount.toFloat()
            val barW = (slotW * 0.66f).coerceAtLeast(1.8f)

            for (i in 0 until barCount) {
                val normPos = (i + 0.5f) / barCount.toFloat()
                val amp = bars[i].coerceIn(0.10f, 1.0f)
                val barH = (amp * h * 0.92f).coerceAtLeast(3f)
                val x = i * slotW + (slotW - barW) * 0.5f
                val isPlayed = normPos <= progress
                drawRoundRect(
                    color = if (isPlayed) accent else ElevatedSurface.copy(alpha = 0.95f),
                    topLeft = Offset(x, centerY - barH * 0.5f),
                    size = Size(barW, barH),
                    cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                )
            }

            // Hot Cue pins (1–4)
            if (deck.durationMs > 0L) {
                deck.hotCuesMs.forEach { cueMs ->
                    if (cueMs != null) {
                        val cx = ((cueMs.toFloat() / deck.durationMs.toFloat()).coerceIn(0f, 1f)) * w
                        drawLine(
                            color = PrimaryGold,
                            start = Offset(cx, 0f),
                            end = Offset(cx, h),
                            strokeWidth = 1.6.dp.toPx()
                        )
                    }
                }
                // Primary Cue point dot
                if (deck.cuePointMs > 0L) {
                    val qx = ((deck.cuePointMs.toFloat() / deck.durationMs.toFloat()).coerceIn(0f, 1f)) * w
                    drawCircle(color = PrimaryText, radius = 3.2.dp.toPx(), center = Offset(qx, 4.dp.toPx()))
                }
            }

            // Live Playhead
            val playheadX = progress * w
            drawLine(
                color = PrimaryText,
                start = Offset(playheadX, 0f),
                end = Offset(playheadX, h),
                strokeWidth = 2.2.dp.toPx()
            )
        }

        if (deck.track == null) {
            Text(
                text = "WAVEFORM • LOAD A TRACK",
                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.9.sp),
                color = SecondaryText.copy(alpha = 0.72f),
                modifier = Modifier.align(Alignment.Center)
            )
        }
    }
}

/**
 * DJ Crate / Next-Up Ceremony Queue. Tracks picked during the session are stored here
 * so DJs can load either deck in one tap or let Auto-Pilot crossfade straight down the crate.
 */
@Composable
fun DjCrateCard(
    crate: List<LocalAudioItem>,
    onAddTracks: () -> Unit,
    onLoadToDeck: (DjDeckId, LocalAudioItem) -> Unit,
    onRemove: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = CardSurface),
        border = BorderStroke(1.dp, CharcoalBorder),
        modifier = modifier
            .fillMaxWidth()
            .testTag("dj_crate_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = FontAwesomeIcons.Solid.Music,
                        contentDescription = null,
                        tint = PrimaryGold,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = "DJ CRATE (${crate.size})",
                        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.1.sp),
                        fontWeight = FontWeight.Bold,
                        color = PrimaryGold
                    )
                }
                OutlinedButton(
                    onClick = onAddTracks,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, LiveGreen.copy(alpha = 0.65f)),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    modifier = Modifier
                        .height(36.dp)
                        .minimumInteractiveComponentSize()
                        .testTag("dj_crate_add_button")
                ) {
                    Icon(FontAwesomeIcons.Solid.Plus, contentDescription = null, tint = LiveGreen, modifier = Modifier.size(11.dp))
                    Spacer(modifier = Modifier.width(5.dp))
                    Text("ADD", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = LiveGreen)
                }
            }

            if (crate.isEmpty()) {
                Text(
                    text = "Pick multiple songs from your music apps to build a ceremony set. Auto-Pilot pulls from here automatically.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SecondaryText
                )
            } else {
                HorizontalDivider(color = CharcoalBorder)
                crate.take(8).forEach { track ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(SecondaryBackground)
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = track.title,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = PrimaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = buildList {
                                    add(track.artist)
                                    if (track.durationMs > 0L) add(formatAudioTimeMs(track.durationMs))
                                }.joinToString(" • "),
                                style = MaterialTheme.typography.labelSmall,
                                color = SecondaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Surface(
                            onClick = { onLoadToDeck(DjDeckId.A, track) },
                            shape = RoundedCornerShape(7.dp),
                            color = LiveGreenContainer,
                            border = BorderStroke(1.dp, LiveGreen.copy(alpha = 0.7f)),
                            modifier = Modifier
                                .height(34.dp)
                                .minimumInteractiveComponentSize()
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp)) {
                                Text("→ A", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = LiveGreen)
                            }
                        }
                        Surface(
                            onClick = { onLoadToDeck(DjDeckId.B, track) },
                            shape = RoundedCornerShape(7.dp),
                            color = GoldContainer,
                            border = BorderStroke(1.dp, PrimaryGold.copy(alpha = 0.7f)),
                            modifier = Modifier
                                .height(34.dp)
                                .minimumInteractiveComponentSize()
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp)) {
                                Text("→ B", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = PrimaryGold)
                            }
                        }
                        IconButton(
                            onClick = { onRemove(track.id) },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                imageVector = FontAwesomeIcons.Solid.TrashAlt,
                                contentDescription = "Remove from crate",
                                tint = ErrorRed.copy(alpha = 0.85f),
                                modifier = Modifier.size(12.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
