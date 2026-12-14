package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.CrossfaderCurve
import com.example.model.DjDeckId
import com.example.model.DjDeckState
import com.example.model.DjMixerState
import com.example.model.EchoBeatSync
import com.example.model.formatAudioTimeMs
import com.example.player.RadioAudioManager
import com.example.player.SilverScreenDjMixerEngine
import com.example.ui.theme.CardSurface
import com.example.ui.theme.CharcoalBorder
import com.example.ui.theme.ElevatedSurface
import com.example.ui.theme.ErrorContainer
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.GoldContainer
import com.example.ui.theme.LiveGreen
import com.example.ui.theme.LiveGreenContainer
import com.example.ui.theme.PrimaryBackground
import com.example.ui.theme.PrimaryGold
import com.example.ui.theme.PrimaryText
import com.example.ui.theme.SecondaryBackground
import com.example.ui.theme.SecondaryText
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.Music
import compose.icons.fontawesomeicons.solid.Pause
import compose.icons.fontawesomeicons.solid.Play
import compose.icons.fontawesomeicons.solid.SlidersH
import compose.icons.fontawesomeicons.solid.SyncAlt
import compose.icons.fontawesomeicons.solid.VolumeUp
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Full Dual-Deck DJ Mixing Console powered by two simultaneous ExoPlayer audio decks,
 * real-time PCM isolator EQs, kill switches, resonant filters, beat looping, hot cues,
 * onset BPM sync, smooth AutoMix crossfader, and live master FX (Echo/Reverb/Flanger).
 */
@Composable
fun SilverScreenDjDeckPanel(
    onLoadTrackForDeck: (DjDeckId) -> Unit,
    onOpenSoundLab: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val mixerState by SilverScreenDjMixerEngine.state.collectAsStateWithLifecycle()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp)
            .testTag("dj_mixer_console"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Center Mixer / Crossfader / AutoMix / MC Talkover / Headroom Card
        DjCenterMixerCard(
            state = mixerState,
            onCrossfaderChange = { SilverScreenDjMixerEngine.setCrossfader(it) },
            onSelectCurve = { SilverScreenDjMixerEngine.setCrossfaderCurve(it) },
            onMasterGainChange = { SilverScreenDjMixerEngine.setMasterGain(it) },
            onSelectAutoMixDuration = { SilverScreenDjMixerEngine.setAutoMixDuration(it) },
            onToggleAutoMix = { SilverScreenDjMixerEngine.triggerAutoMix(context) },
            onToggleAutoPilot = { SilverScreenDjMixerEngine.toggleAutoCrossfade() },
            onToggleSplitCue = { SilverScreenDjMixerEngine.toggleSplitCue() },
            onToggleTalkover = { SilverScreenDjMixerEngine.toggleTalkover() },
            onOpenSoundLab = onOpenSoundLab
        )

        // Adaptive Deck Layout: stacked cleanly on phones, side-by-side on tablets/landscape
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val sideBySide = maxWidth >= 680.dp
            if (sideBySide) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    DjSingleDeckCard(
                        deck = mixerState.deckA,
                        accent = LiveGreen,
                        accentContainer = LiveGreenContainer,
                        onLoadTrack = { onLoadTrackForDeck(DjDeckId.A) },
                        onPlayPause = { SilverScreenDjMixerEngine.togglePlayPause(context, DjDeckId.A) },
                        onCue = { SilverScreenDjMixerEngine.cueDeck(DjDeckId.A) },
                        onSeekTo = { SilverScreenDjMixerEngine.seekTo(DjDeckId.A, it) },
                        onPitchChange = { SilverScreenDjMixerEngine.setPitchSpeed(DjDeckId.A, it) },
                        onNudge = { SilverScreenDjMixerEngine.setNudge(DjDeckId.A, it) },
                        onTogglePfl = { SilverScreenDjMixerEngine.toggleDeckPfl(DjDeckId.A) },
                        onTapBpm = { SilverScreenDjMixerEngine.tapBpm(DjDeckId.A) },
                        onSync = { SilverScreenDjMixerEngine.syncDeckToOther(DjDeckId.A) },
                        onHotCue = { SilverScreenDjMixerEngine.triggerHotCue(DjDeckId.A, it) },
                        onClearHotCue = { SilverScreenDjMixerEngine.clearHotCue(DjDeckId.A, it) },
                        onToggleLoop = { SilverScreenDjMixerEngine.toggleBeatLoop(DjDeckId.A, it) },
                        onScaleLoop = { SilverScreenDjMixerEngine.scaleBeatLoop(DjDeckId.A, it) },
                        onGainChange = { SilverScreenDjMixerEngine.setChannelGain(DjDeckId.A, it) },
                        onEqChange = { l, m, h -> SilverScreenDjMixerEngine.setDeckEq(DjDeckId.A, l, m, h) },
                        onKillToggle = { SilverScreenDjMixerEngine.toggleDeckKill(DjDeckId.A, it) },
                        onFilterChange = { SilverScreenDjMixerEngine.setDeckColorFilter(DjDeckId.A, it) },
                        modifier = Modifier.weight(1f)
                    )
                    DjSingleDeckCard(
                        deck = mixerState.deckB,
                        accent = PrimaryGold,
                        accentContainer = GoldContainer,
                        onLoadTrack = { onLoadTrackForDeck(DjDeckId.B) },
                        onPlayPause = { SilverScreenDjMixerEngine.togglePlayPause(context, DjDeckId.B) },
                        onCue = { SilverScreenDjMixerEngine.cueDeck(DjDeckId.B) },
                        onSeekTo = { SilverScreenDjMixerEngine.seekTo(DjDeckId.B, it) },
                        onPitchChange = { SilverScreenDjMixerEngine.setPitchSpeed(DjDeckId.B, it) },
                        onNudge = { SilverScreenDjMixerEngine.setNudge(DjDeckId.B, it) },
                        onTogglePfl = { SilverScreenDjMixerEngine.toggleDeckPfl(DjDeckId.B) },
                        onTapBpm = { SilverScreenDjMixerEngine.tapBpm(DjDeckId.B) },
                        onSync = { SilverScreenDjMixerEngine.syncDeckToOther(DjDeckId.B) },
                        onHotCue = { SilverScreenDjMixerEngine.triggerHotCue(DjDeckId.B, it) },
                        onClearHotCue = { SilverScreenDjMixerEngine.clearHotCue(DjDeckId.B, it) },
                        onToggleLoop = { SilverScreenDjMixerEngine.toggleBeatLoop(DjDeckId.B, it) },
                        onScaleLoop = { SilverScreenDjMixerEngine.scaleBeatLoop(DjDeckId.B, it) },
                        onGainChange = { SilverScreenDjMixerEngine.setChannelGain(DjDeckId.B, it) },
                        onEqChange = { l, m, h -> SilverScreenDjMixerEngine.setDeckEq(DjDeckId.B, l, m, h) },
                        onKillToggle = { SilverScreenDjMixerEngine.toggleDeckKill(DjDeckId.B, it) },
                        onFilterChange = { SilverScreenDjMixerEngine.setDeckColorFilter(DjDeckId.B, it) },
                        modifier = Modifier.weight(1f)
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    DjSingleDeckCard(
                        deck = mixerState.deckA,
                        accent = LiveGreen,
                        accentContainer = LiveGreenContainer,
                        onLoadTrack = { onLoadTrackForDeck(DjDeckId.A) },
                        onPlayPause = { SilverScreenDjMixerEngine.togglePlayPause(context, DjDeckId.A) },
                        onCue = { SilverScreenDjMixerEngine.cueDeck(DjDeckId.A) },
                        onSeekTo = { SilverScreenDjMixerEngine.seekTo(DjDeckId.A, it) },
                        onPitchChange = { SilverScreenDjMixerEngine.setPitchSpeed(DjDeckId.A, it) },
                        onNudge = { SilverScreenDjMixerEngine.setNudge(DjDeckId.A, it) },
                        onTogglePfl = { SilverScreenDjMixerEngine.toggleDeckPfl(DjDeckId.A) },
                        onTapBpm = { SilverScreenDjMixerEngine.tapBpm(DjDeckId.A) },
                        onSync = { SilverScreenDjMixerEngine.syncDeckToOther(DjDeckId.A) },
                        onHotCue = { SilverScreenDjMixerEngine.triggerHotCue(DjDeckId.A, it) },
                        onClearHotCue = { SilverScreenDjMixerEngine.clearHotCue(DjDeckId.A, it) },
                        onToggleLoop = { SilverScreenDjMixerEngine.toggleBeatLoop(DjDeckId.A, it) },
                        onScaleLoop = { SilverScreenDjMixerEngine.scaleBeatLoop(DjDeckId.A, it) },
                        onGainChange = { SilverScreenDjMixerEngine.setChannelGain(DjDeckId.A, it) },
                        onEqChange = { l, m, h -> SilverScreenDjMixerEngine.setDeckEq(DjDeckId.A, l, m, h) },
                        onKillToggle = { SilverScreenDjMixerEngine.toggleDeckKill(DjDeckId.A, it) },
                        onFilterChange = { SilverScreenDjMixerEngine.setDeckColorFilter(DjDeckId.A, it) }
                    )
                    DjSingleDeckCard(
                        deck = mixerState.deckB,
                        accent = PrimaryGold,
                        accentContainer = GoldContainer,
                        onLoadTrack = { onLoadTrackForDeck(DjDeckId.B) },
                        onPlayPause = { SilverScreenDjMixerEngine.togglePlayPause(context, DjDeckId.B) },
                        onCue = { SilverScreenDjMixerEngine.cueDeck(DjDeckId.B) },
                        onSeekTo = { SilverScreenDjMixerEngine.seekTo(DjDeckId.B, it) },
                        onPitchChange = { SilverScreenDjMixerEngine.setPitchSpeed(DjDeckId.B, it) },
                        onNudge = { SilverScreenDjMixerEngine.setNudge(DjDeckId.B, it) },
                        onTogglePfl = { SilverScreenDjMixerEngine.toggleDeckPfl(DjDeckId.B) },
                        onTapBpm = { SilverScreenDjMixerEngine.tapBpm(DjDeckId.B) },
                        onSync = { SilverScreenDjMixerEngine.syncDeckToOther(DjDeckId.B) },
                        onHotCue = { SilverScreenDjMixerEngine.triggerHotCue(DjDeckId.B, it) },
                        onClearHotCue = { SilverScreenDjMixerEngine.clearHotCue(DjDeckId.B, it) },
                        onToggleLoop = { SilverScreenDjMixerEngine.toggleBeatLoop(DjDeckId.B, it) },
                        onScaleLoop = { SilverScreenDjMixerEngine.scaleBeatLoop(DjDeckId.B, it) },
                        onGainChange = { SilverScreenDjMixerEngine.setChannelGain(DjDeckId.B, it) },
                        onEqChange = { l, m, h -> SilverScreenDjMixerEngine.setDeckEq(DjDeckId.B, l, m, h) },
                        onKillToggle = { SilverScreenDjMixerEngine.toggleDeckKill(DjDeckId.B, it) },
                        onFilterChange = { SilverScreenDjMixerEngine.setDeckColorFilter(DjDeckId.B, it) }
                    )
                }
            }
        }

        // Master Live Performance FX Rack (real PCM Echo / Reverb / Flanger / Filter + Beat Sync)
        DjMasterFxRackCard(state = mixerState)

        // Ceremony DJ Crate (Next-Up Queue for one-tap deck load or Auto-Pilot playback)
        DjCrateCard(
            crate = mixerState.djCrate,
            onAddTracks = { onLoadTrackForDeck(if (mixerState.deckA.track == null) DjDeckId.A else DjDeckId.B) },
            onLoadToDeck = { deckId, track ->
                SilverScreenDjMixerEngine.loadCrateTrackToDeck(context, deckId, track, autoPlay = false)
            },
            onRemove = { SilverScreenDjMixerEngine.removeFromCrate(it) }
        )
    }
}

@Composable
private fun DjCenterMixerCard(
    state: DjMixerState,
    onCrossfaderChange: (Float) -> Unit,
    onSelectCurve: (CrossfaderCurve) -> Unit,
    onMasterGainChange: (Float) -> Unit,
    onSelectAutoMixDuration: (Int) -> Unit,
    onToggleAutoMix: () -> Unit,
    onToggleAutoPilot: () -> Unit,
    onToggleSplitCue: () -> Unit,
    onToggleTalkover: () -> Unit,
    onOpenSoundLab: () -> Unit
) {
    val (gA, gB) = DjMixerState.computeCrossfaderGains(state.crossfader, state.crossfaderCurve)
    val headroomProtected = state.linkedHeadroomScale < 0.99f
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = CardSurface),
        border = BorderStroke(1.dp, CharcoalBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "MASTER MIXER",
                        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.2.sp),
                        fontWeight = FontWeight.Bold,
                        color = PrimaryGold
                    )
                    if (headroomProtected) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = LiveGreenContainer,
                            border = BorderStroke(1.dp, LiveGreen.copy(alpha = 0.6f))
                        ) {
                            Text(
                                text = "PA SAFE",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = LiveGreen,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CrossfaderCurve.entries.forEach { curve ->
                        val selected = state.crossfaderCurve == curve
                        Surface(
                            onClick = { onSelectCurve(curve) },
                            shape = RoundedCornerShape(8.dp),
                            color = if (selected) LiveGreenContainer else SecondaryBackground,
                            border = BorderStroke(1.dp, if (selected) LiveGreen else CharcoalBorder),
                            modifier = Modifier.testTag("dj_curve_${curve.name.lowercase()}")
                        ) {
                            Text(
                                text = curve.label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) LiveGreen else SecondaryText,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            // Real Dual Deck Level Meters
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("A ${(gA * 100).roundToInt()}%", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = LiveGreen, modifier = Modifier.width(46.dp))
                Canvas(
                    modifier = Modifier
                        .weight(1f)
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(SecondaryBackground)
                ) {
                    val lvlA = (state.deckA.peakLevel.coerceAtLeast(if (state.deckA.isPlaying) gA * 0.25f else 0f)).coerceIn(0f, 1f)
                    val lvlB = (state.deckB.peakLevel.coerceAtLeast(if (state.deckB.isPlaying) gB * 0.25f else 0f)).coerceIn(0f, 1f)
                    val half = size.width * 0.5f
                    drawRoundRect(
                        color = LiveGreen,
                        topLeft = Offset(half - half * lvlA, 0f),
                        size = Size(half * lvlA, size.height),
                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                    )
                    drawRoundRect(
                        color = PrimaryGold,
                        topLeft = Offset(half, 0f),
                        size = Size(half * lvlB, size.height),
                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                    )
                }
                Text("${(gB * 100).roundToInt()}% B", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = PrimaryGold, modifier = Modifier.width(46.dp))
            }

            // Full-Width Crossfader Slider
            Slider(
                value = state.crossfader,
                onValueChange = onCrossfaderChange,
                valueRange = -1f..1f,
                colors = SliderDefaults.colors(
                    thumbColor = PrimaryText,
                    activeTrackColor = PrimaryGold,
                    inactiveTrackColor = LiveGreen
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .testTag("dj_crossfader_slider")
            )

            // Instant Performance Actions: AUTOMIX | MC DUCK | SOUNDLAB
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onToggleAutoMix,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (state.isAutoMixActive) PrimaryGold else LiveGreenContainer,
                        contentColor = if (state.isAutoMixActive) PrimaryBackground else LiveGreen
                    ),
                    border = BorderStroke(1.dp, if (state.isAutoMixActive) PrimaryGold else LiveGreen.copy(alpha = 0.6f)),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("dj_automix_button")
                ) {
                    Icon(FontAwesomeIcons.Solid.SyncAlt, contentDescription = null, modifier = Modifier.size(12.dp))
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(if (state.isAutoMixActive) "MIXING..." else "AUTOMIX", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
                OutlinedButton(
                    onClick = onToggleTalkover,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, if (state.masterTalkover) ErrorRed else CharcoalBorder),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = if (state.masterTalkover) ErrorContainer else SecondaryBackground,
                        contentColor = if (state.masterTalkover) ErrorRed else PrimaryText
                    ),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("dj_talkover_button")
                ) {
                    Icon(FontAwesomeIcons.Solid.VolumeUp, contentDescription = null, modifier = Modifier.size(12.dp))
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(if (state.masterTalkover) "MC -12dB" else "MC DUCK", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
                OutlinedButton(
                    onClick = onOpenSoundLab,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, PrimaryGold.copy(alpha = 0.6f)),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = GoldContainer,
                        contentColor = PrimaryGold
                    ),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("dj_open_soundlab_button")
                ) {
                    Icon(FontAwesomeIcons.Solid.SlidersH, contentDescription = null, modifier = Modifier.size(12.dp))
                    Spacer(modifier = Modifier.width(5.dp))
                    Text("PA RACK", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }

            // Master Output Level + AutoMix Fade Duration
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "OUT",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = SecondaryText,
                    modifier = Modifier.width(30.dp)
                )
                Slider(
                    value = state.masterGain,
                    onValueChange = onMasterGainChange,
                    valueRange = 0f..1f,
                    colors = SliderDefaults.colors(
                        thumbColor = PrimaryGold,
                        activeTrackColor = PrimaryGold,
                        inactiveTrackColor = ElevatedSurface
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(34.dp)
                        .testTag("dj_master_gain_slider")
                )
                Text(
                    text = "${(state.masterGain * 100).roundToInt()}%",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = PrimaryGold,
                    modifier = Modifier.width(36.dp)
                )
            }

            // Ceremony Auto-Pilot | Split-Cue Headphone PFL | AutoMix Fade Length
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    onClick = onToggleAutoPilot,
                    shape = RoundedCornerShape(8.dp),
                    color = if (state.autoCrossfadeEnabled) LiveGreenContainer else SecondaryBackground,
                    border = BorderStroke(1.dp, if (state.autoCrossfadeEnabled) LiveGreen else CharcoalBorder),
                    modifier = Modifier
                        .height(34.dp)
                        .testTag("dj_autopilot_toggle")
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 9.dp)) {
                        Text(
                            text = if (state.autoCrossfadeEnabled) "AUTO-PILOT ON" else "AUTO-PILOT",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (state.autoCrossfadeEnabled) LiveGreen else SecondaryText,
                            maxLines = 1
                        )
                    }
                }
                Surface(
                    onClick = onToggleSplitCue,
                    shape = RoundedCornerShape(8.dp),
                    color = if (state.splitCueEnabled) GoldContainer else SecondaryBackground,
                    border = BorderStroke(1.dp, if (state.splitCueEnabled) PrimaryGold else CharcoalBorder),
                    modifier = Modifier
                        .height(34.dp)
                        .testTag("dj_split_cue_toggle")
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 9.dp)) {
                        Text(
                            text = if (state.splitCueEnabled) "SPLIT CUE L/R" else "SPLIT CUE",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (state.splitCueEnabled) PrimaryGold else SecondaryText,
                            maxLines = 1
                        )
                    }
                }
                listOf(4, 8, 12, 16).forEach { sec ->
                    val selected = state.autoMixDurationSec == sec
                    Surface(
                        onClick = { onSelectAutoMixDuration(sec) },
                        shape = RoundedCornerShape(8.dp),
                        color = if (selected) ElevatedSurface else SecondaryBackground,
                        border = BorderStroke(1.dp, if (selected) PrimaryText.copy(alpha = 0.6f) else CharcoalBorder),
                        modifier = Modifier
                            .height(34.dp)
                            .testTag("dj_fade_sec_$sec")
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp)) {
                            Text(
                                text = "${sec}s",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (selected) PrimaryText else SecondaryText
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DjSingleDeckCard(
    deck: DjDeckState,
    accent: Color,
    accentContainer: Color,
    onLoadTrack: () -> Unit,
    onPlayPause: () -> Unit,
    onCue: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onPitchChange: (Float) -> Unit,
    onNudge: (Float) -> Unit,
    onTogglePfl: () -> Unit,
    onTapBpm: () -> Unit,
    onSync: () -> Unit,
    onHotCue: (Int) -> Unit,
    onClearHotCue: (Int) -> Unit,
    onToggleLoop: (Float) -> Unit,
    onScaleLoop: (Float) -> Unit,
    onGainChange: (Float) -> Unit,
    onEqChange: (low: Float, mid: Float, high: Float) -> Unit,
    onKillToggle: (RadioAudioManager.DjIsolatorBand) -> Unit,
    onFilterChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    var showChannelEq by remember { mutableStateOf(false) }
    val tagPrefix = "dj_deck_${deck.deckId.name.lowercase()}"

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = CardSurface),
        border = BorderStroke(1.dp, if (deck.isPlaying) accent.copy(alpha = 0.85f) else CharcoalBorder),
        modifier = modifier
            .fillMaxWidth()
            .testTag("${tagPrefix}_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            // Header: Deck Badge + Title + LOAD
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = accentContainer,
                    border = BorderStroke(1.dp, accent),
                    modifier = Modifier.size(34.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(deck.deckId.name, fontWeight = FontWeight.Black, color = accent, fontSize = 15.sp)
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = deck.track?.title ?: "No track loaded",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (deck.track != null) PrimaryText else SecondaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = deck.track?.artist ?: "Tap Load to pick from music apps",
                        style = MaterialTheme.typography.labelSmall,
                        color = SecondaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Button(
                    onClick = onLoadTrack,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = PrimaryBackground),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    modifier = Modifier
                        .height(40.dp)
                        .testTag("${tagPrefix}_load_button")
                ) {
                    Icon(FontAwesomeIcons.Solid.Music, contentDescription = null, modifier = Modifier.size(11.dp))
                    Spacer(modifier = Modifier.width(5.dp))
                    Text("LOAD", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }

            // BPM / TAP / SYNC / PFL Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = SecondaryBackground,
                    border = BorderStroke(1.dp, CharcoalBorder),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = String.format(Locale.US, "%.1f BPM", deck.effectiveBpm) + if (deck.isBpmDetected) " ✓" else "",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = accent,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                        maxLines = 1
                    )
                }
                OutlinedButton(
                    onClick = onTapBpm,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, CharcoalBorder),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    modifier = Modifier
                        .height(38.dp)
                        .minimumInteractiveComponentSize()
                        .testTag("${tagPrefix}_tap_bpm")
                ) {
                    Text("TAP", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = PrimaryText)
                }
                OutlinedButton(
                    onClick = onSync,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.7f)),
                    colors = ButtonDefaults.outlinedButtonColors(containerColor = accentContainer),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    modifier = Modifier
                        .height(38.dp)
                        .minimumInteractiveComponentSize()
                        .testTag("${tagPrefix}_sync_button")
                ) {
                    Text("SYNC", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = accent)
                }
                OutlinedButton(
                    onClick = onTogglePfl,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, if (deck.pflEnabled) PrimaryGold else CharcoalBorder),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = if (deck.pflEnabled) GoldContainer else SecondaryBackground
                    ),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    modifier = Modifier
                        .height(38.dp)
                        .minimumInteractiveComponentSize()
                        .testTag("${tagPrefix}_pfl_button")
                ) {
                    Text("PFL", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = if (deck.pflEnabled) PrimaryGold else SecondaryText)
                }
            }

            // Real Interactive Decoded Waveform Scrubber + Timestamps
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                DjWaveformScrubber(
                    deck = deck,
                    accent = accent,
                    onSeekToMs = onSeekTo
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(formatAudioTimeMs(deck.positionMs), style = MaterialTheme.typography.labelSmall, color = SecondaryText)
                    val centerStatus = when {
                        deck.loopActive -> "LOOP ${if (deck.loopBeats < 1f) String.format(Locale.US, "%.2f", deck.loopBeats) else deck.loopBeats.toInt().toString()}B"
                        abs(deck.nudgeDeltaSpeed) > 0.005f -> if (deck.nudgeDeltaSpeed > 0f) "NUDGE +>>" else "<<- NUDGE"
                        else -> String.format(Locale.US, "%.2fx", deck.pitchSpeed)
                    }
                    Text(centerStatus, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = if (deck.loopActive) PrimaryGold else SecondaryText)
                    Text(if (deck.durationMs > 0L) formatAudioTimeMs(deck.durationMs) else "--:--", style = MaterialTheme.typography.labelSmall, color = SecondaryText)
                }
            }

            // Play / Cue / Live Momentary Pitch Nudge (- / +) / EQ Drawer Toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onPlayPause,
                    enabled = deck.track != null,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = PrimaryBackground),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    modifier = Modifier
                        .weight(1.25f)
                        .height(48.dp)
                        .testTag("${tagPrefix}_play_button")
                ) {
                    Icon(
                        imageVector = if (deck.isPlaying) FontAwesomeIcons.Solid.Pause else FontAwesomeIcons.Solid.Play,
                        contentDescription = if (deck.isPlaying) "Pause" else "Play",
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(if (deck.isPlaying) "PAUSE" else "PLAY", fontWeight = FontWeight.Bold, fontSize = 11.5.sp, maxLines = 1)
                }
                OutlinedButton(
                    onClick = onCue,
                    enabled = deck.track != null,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, PrimaryGold.copy(alpha = 0.7f)),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                    modifier = Modifier
                        .weight(0.75f)
                        .height(48.dp)
                        .testTag("${tagPrefix}_cue_button")
                ) {
                    Text("CUE", fontWeight = FontWeight.Bold, color = PrimaryGold, fontSize = 11.sp, maxLines = 1)
                }
                // Momentary Nudge Slow (hold to drag beat back)
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (deck.nudgeDeltaSpeed < -0.01f) accentContainer else SecondaryBackground,
                    border = BorderStroke(1.dp, if (deck.nudgeDeltaSpeed < -0.01f) accent else CharcoalBorder),
                    modifier = Modifier
                        .width(38.dp)
                        .height(48.dp)
                        .pointerInput(deck.deckId) {
                            detectTapGestures(
                                onPress = {
                                    onNudge(-0.06f)
                                    tryAwaitRelease()
                                    onNudge(0f)
                                }
                            )
                        }
                        .testTag("${tagPrefix}_nudge_minus")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text("−", fontWeight = FontWeight.Black, color = PrimaryText, fontSize = 17.sp)
                    }
                }
                // Momentary Nudge Fast (hold to push beat forward)
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (deck.nudgeDeltaSpeed > 0.01f) accentContainer else SecondaryBackground,
                    border = BorderStroke(1.dp, if (deck.nudgeDeltaSpeed > 0.01f) accent else CharcoalBorder),
                    modifier = Modifier
                        .width(38.dp)
                        .height(48.dp)
                        .pointerInput(deck.deckId) {
                            detectTapGestures(
                                onPress = {
                                    onNudge(0.06f)
                                    tryAwaitRelease()
                                    onNudge(0f)
                                }
                            )
                        }
                        .testTag("${tagPrefix}_nudge_plus")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text("+", fontWeight = FontWeight.Black, color = PrimaryText, fontSize = 17.sp)
                    }
                }
                OutlinedButton(
                    onClick = { showChannelEq = !showChannelEq },
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, if (showChannelEq) accent else CharcoalBorder),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = if (showChannelEq) accentContainer else SecondaryBackground
                    ),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                    modifier = Modifier
                        .weight(0.8f)
                        .height(48.dp)
                        .testTag("${tagPrefix}_eq_toggle")
                ) {
                    Text("EQ", fontWeight = FontWeight.Bold, color = if (showChannelEq) accent else PrimaryText, fontSize = 11.sp, maxLines = 1)
                }
            }

            // 4 Hot Cues (tap sets/jumps • long-press clears)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val labels = listOf("CUE 1", "CUE 2", "CUE 3", "CUE 4")
                labels.forEachIndexed { idx, label ->
                    val isSet = deck.hotCuesMs.getOrNull(idx) != null
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (isSet) accentContainer else SecondaryBackground,
                        border = BorderStroke(1.dp, if (isSet) accent else CharcoalBorder),
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .combinedClickable(
                                onClick = { onHotCue(idx) },
                                onLongClick = { if (isSet) onClearHotCue(idx) }
                            )
                            .testTag("${tagPrefix}_hotcue_$idx")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(label, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = if (isSet) accent else SecondaryText, maxLines = 1)
                        }
                    }
                }
            }

            // Seamless Beat Loops (1, 2, 4, 8 beats) + 1/2x / 2x Roll scalers
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                listOf(1f, 2f, 4f, 8f).forEach { beats ->
                    val active = deck.loopActive && abs(deck.loopBeats - beats) < 0.05f
                    Surface(
                        onClick = { onToggleLoop(beats) },
                        shape = RoundedCornerShape(8.dp),
                        color = if (active) PrimaryGold else SecondaryBackground,
                        border = BorderStroke(1.dp, if (active) PrimaryGold else CharcoalBorder),
                        modifier = Modifier
                            .weight(1f)
                            .height(36.dp)
                            .testTag("${tagPrefix}_loop_${beats.toInt()}")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text("${beats.toInt()}B", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = if (active) PrimaryBackground else SecondaryText)
                        }
                    }
                }
                Surface(
                    onClick = { onScaleLoop(0.5f) },
                    enabled = deck.loopActive,
                    shape = RoundedCornerShape(8.dp),
                    color = if (deck.loopActive) GoldContainer else SecondaryBackground,
                    border = BorderStroke(1.dp, if (deck.loopActive) PrimaryGold else CharcoalBorder),
                    modifier = Modifier
                        .width(38.dp)
                        .height(36.dp)
                        .testTag("${tagPrefix}_loop_half")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text("½×", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = if (deck.loopActive) PrimaryGold else SecondaryText)
                    }
                }
                Surface(
                    onClick = { onScaleLoop(2.0f) },
                    enabled = deck.loopActive,
                    shape = RoundedCornerShape(8.dp),
                    color = if (deck.loopActive) GoldContainer else SecondaryBackground,
                    border = BorderStroke(1.dp, if (deck.loopActive) PrimaryGold else CharcoalBorder),
                    modifier = Modifier
                        .width(38.dp)
                        .height(36.dp)
                        .testTag("${tagPrefix}_loop_double")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text("2×", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = if (deck.loopActive) PrimaryGold else SecondaryText)
                    }
                }
            }

            // Pitch / Tempo Slider
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("PITCH", style = MaterialTheme.typography.labelSmall, color = SecondaryText, fontWeight = FontWeight.Bold, modifier = Modifier.width(42.dp))
                Slider(
                    value = deck.pitchSpeed,
                    onValueChange = onPitchChange,
                    valueRange = 0.75f..1.50f,
                    colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent, inactiveTrackColor = ElevatedSurface),
                    modifier = Modifier
                        .weight(1f)
                        .height(38.dp)
                        .testTag("${tagPrefix}_pitch_slider")
                )
                TextButton(
                    onClick = { onPitchChange(1.0f) },
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                ) {
                    Text(String.format(Locale.US, "%.2fx", deck.pitchSpeed), style = MaterialTheme.typography.labelSmall, color = accent, fontWeight = FontWeight.Bold)
                }
            }

            // Expandable Channel Strip: Gain, Low/Mid/High EQ + Instant Kills, Resonant Filter
            AnimatedVisibility(visible = showChannelEq) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(SecondaryBackground)
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    DjMiniSliderRow(
                        label = "GAIN",
                        valueLabel = "${(deck.channelGain * 100).roundToInt()}%",
                        value = deck.channelGain,
                        range = 0f..1.25f,
                        accent = accent,
                        onChange = onGainChange
                    )
                    DjEqKillSliderRow("LOW", deck.lowTrimDb, deck.lowKill, PrimaryGold, { onEqChange(it, deck.midTrimDb, deck.highTrimDb) }, { onKillToggle(RadioAudioManager.DjIsolatorBand.LOW) }, "${tagPrefix}_kill_low")
                    DjEqKillSliderRow("MID", deck.midTrimDb, deck.midKill, LiveGreen, { onEqChange(deck.lowTrimDb, it, deck.highTrimDb) }, { onKillToggle(RadioAudioManager.DjIsolatorBand.MID) }, "${tagPrefix}_kill_mid")
                    DjEqKillSliderRow("HIGH", deck.highTrimDb, deck.highKill, PrimaryGold, { onEqChange(deck.lowTrimDb, deck.midTrimDb, it) }, { onKillToggle(RadioAudioManager.DjIsolatorBand.HIGH) }, "${tagPrefix}_kill_high")
                    DjMiniSliderRow(
                        label = "FILT",
                        valueLabel = when {
                            deck.colorFilter < -0.05f -> "LPF ${(-deck.colorFilter * 100).roundToInt()}%"
                            deck.colorFilter > 0.05f -> "HPF ${(deck.colorFilter * 100).roundToInt()}%"
                            else -> "FLAT"
                        },
                        value = deck.colorFilter,
                        range = -1f..1f,
                        accent = if (deck.colorFilter < 0f) PrimaryGold else LiveGreen,
                        onChange = onFilterChange
                    )
                }
            }

            if (!deck.errorMessage.isNullOrBlank()) {
                Text(deck.errorMessage, style = MaterialTheme.typography.labelSmall, color = ErrorRed)
            }
        }
    }
}

@Composable
private fun DjMasterFxRackCard(state: DjMixerState) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = CardSurface),
        border = BorderStroke(1.dp, CharcoalBorder),
        modifier = Modifier.fillMaxWidth()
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
                Text(
                    text = "LIVE MASTER FX RACK",
                    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.2.sp),
                    fontWeight = FontWeight.Bold,
                    color = LiveGreen
                )
                TextButton(
                    onClick = { SilverScreenDjMixerEngine.setMasterFx(echoMix = 0f, reverbMix = 0f, flangerMix = 0f, colorFilter = 0f) },
                    modifier = Modifier.testTag("dj_reset_fx_button")
                ) {
                    Text("Clear FX", style = MaterialTheme.typography.labelSmall, color = PrimaryGold, fontWeight = FontWeight.Bold)
                }
            }
            HorizontalDivider(color = CharcoalBorder)
            // BPM-Synced Echo Beat Division Chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("SYNC", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = SecondaryText)
                EchoBeatSync.entries.forEach { div ->
                    val selected = state.echoBeatSync == div
                    Surface(
                        onClick = { SilverScreenDjMixerEngine.setEchoBeatSync(div) },
                        shape = RoundedCornerShape(8.dp),
                        color = if (selected) LiveGreenContainer else SecondaryBackground,
                        border = BorderStroke(1.dp, if (selected) LiveGreen else CharcoalBorder),
                        modifier = Modifier
                            .height(32.dp)
                            .testTag("dj_echo_sync_${div.name.lowercase()}")
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp)) {
                            Text(
                                text = div.label,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (selected) LiveGreen else SecondaryText
                            )
                        }
                    }
                }
            }
            DjMiniSliderRow(
                label = "FILTER",
                valueLabel = when {
                    state.masterColorFilter < -0.04f -> "LPF ${(-state.masterColorFilter * 100).roundToInt()}%"
                    state.masterColorFilter > 0.04f -> "HPF ${(state.masterColorFilter * 100).roundToInt()}%"
                    else -> "FLAT"
                },
                value = state.masterColorFilter,
                range = -1f..1f,
                accent = if (state.masterColorFilter < 0f) PrimaryGold else LiveGreen,
                onChange = { SilverScreenDjMixerEngine.setMasterFx(colorFilter = it) }
            )
            DjMiniSliderRow(
                label = "ECHO",
                valueLabel = "${(state.masterEchoMix * 100).roundToInt()}%",
                value = state.masterEchoMix,
                range = 0f..1f,
                accent = LiveGreen,
                onChange = { SilverScreenDjMixerEngine.setMasterFx(echoMix = it) }
            )
            DjMiniSliderRow(
                label = "DELAY",
                valueLabel = if (state.echoBeatSync == EchoBeatSync.FREE) "${state.masterEchoTimeMs.roundToInt()}ms" else state.echoBeatSync.label,
                value = state.masterEchoTimeMs,
                range = 120f..900f,
                accent = PrimaryGold,
                onChange = {
                    if (state.echoBeatSync != EchoBeatSync.FREE) {
                        SilverScreenDjMixerEngine.setEchoBeatSync(EchoBeatSync.FREE)
                    }
                    SilverScreenDjMixerEngine.setMasterFx(echoTimeMs = it)
                }
            )
            DjMiniSliderRow(
                label = "REVERB",
                valueLabel = "${(state.masterReverbMix * 100).roundToInt()}%",
                value = state.masterReverbMix,
                range = 0f..1f,
                accent = PrimaryGold,
                onChange = { SilverScreenDjMixerEngine.setMasterFx(reverbMix = it) }
            )
            DjMiniSliderRow(
                label = "FLANGER",
                valueLabel = "${(state.masterFlangerMix * 100).roundToInt()}%",
                value = state.masterFlangerMix,
                range = 0f..1f,
                accent = LiveGreen,
                onChange = { SilverScreenDjMixerEngine.setMasterFx(flangerMix = it) }
            )
        }
    }
}

@Composable
private fun DjMiniSliderRow(
    label: String,
    valueLabel: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    accent: Color,
    onChange: (Float) -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = SecondaryText, modifier = Modifier.width(54.dp))
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent, inactiveTrackColor = ElevatedSurface),
            modifier = Modifier
                .weight(1f)
                .height(38.dp)
        )
        Text(valueLabel, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = accent, modifier = Modifier.width(50.dp))
    }
}

@Composable
private fun DjEqKillSliderRow(
    label: String,
    trimDb: Float,
    isKilled: Boolean,
    accent: Color,
    onChange: (Float) -> Unit,
    onKill: () -> Unit,
    killTag: String
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = if (isKilled) ErrorRed else accent, modifier = Modifier.width(38.dp))
        Slider(
            value = trimDb.coerceIn(-24f, 6f),
            onValueChange = onChange,
            valueRange = -24f..6f,
            enabled = !isKilled,
            colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent, inactiveTrackColor = ElevatedSurface),
            modifier = Modifier
                .weight(1f)
                .height(38.dp)
        )
        OutlinedButton(
            onClick = onKill,
            shape = RoundedCornerShape(8.dp),
            border = BorderStroke(1.dp, if (isKilled) ErrorRed else CharcoalBorder),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = if (isKilled) ErrorContainer else CardSurface,
                contentColor = if (isKilled) ErrorRed else PrimaryText
            ),
            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
            modifier = Modifier
                .width(54.dp)
                .height(36.dp)
                .minimumInteractiveComponentSize()
                .testTag(killTag)
        ) {
            Text(if (isKilled) "ON" else "KILL", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}
