package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.AudioEqPreset
import com.example.model.AudioTelemetrySnapshot
import com.example.model.PRO_EQ_BAND_LABELS
import com.example.model.PRO_SPECTRUM_BAND_COUNT
import com.example.model.ProAudioDspSettings
import com.example.player.RadioAudioManager
import com.example.player.SilverScreenDspAudioProcessor
import com.example.ui.theme.CardSurface
import com.example.ui.theme.CharcoalBorder
import com.example.ui.theme.ElevatedSurface
import com.example.ui.theme.ErrorContainer
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.GoldContainer
import com.example.ui.theme.GoldHighlight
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
import compose.icons.fontawesomeicons.solid.ShieldAlt
import compose.icons.fontawesomeicons.solid.SlidersH
import compose.icons.fontawesomeicons.solid.SyncAlt
import compose.icons.fontawesomeicons.solid.VolumeUp
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.sin

private enum class SoundLabTab(val label: String, val tag: String) {
    MASTER("MASTER", "soundlab_tab_master"),
    EQ_10("10-BAND EQ", "soundlab_tab_eq"),
    DJ_DECK("DJ DECK", "soundlab_tab_dj")
}

/**
 * Lightweight 30fps live telemetry sampler shared by the visualizer, VU meter, and bass halo.
 */
@Composable
fun rememberLiveAudioTelemetry(isPlaying: Boolean): AudioTelemetrySnapshot {
    var snapshot by remember { mutableStateOf(AudioTelemetrySnapshot.SILENT) }
    var tick by remember { mutableLongStateOf(0L) }

    LaunchedEffect(isPlaying) {
        if (!isPlaying) {
            snapshot = RadioAudioManager.getLiveTelemetry()
            return@LaunchedEffect
        }
        while (true) {
            snapshot = RadioAudioManager.getLiveTelemetry()
            tick++
            delay(33L)
        }
    }
    return snapshot
}

/**
 * Real-time 16-band LED spectrum analyzer with peak-hold caps. Reacts directly to decoded PCM
 * energy from SilverScreenDspAudioProcessor (with a subtle musical idle/fallback pulse when active).
 */
@Composable
fun ProTelemetrySpectrumAnalyzer(
    telemetry: AudioTelemetrySnapshot,
    isPlaying: Boolean,
    eqPreset: AudioEqPreset,
    positionMs: Long,
    modifier: Modifier = Modifier
) {
    val peakHold = remember { FloatArray(PRO_SPECTRUM_BAND_COUNT) { 0.08f } }
    var animPhase by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(isPlaying) {
        if (!isPlaying) return@LaunchedEffect
        while (true) {
            animPhase += 0.22f
            if (animPhase > 62.8f) animPhase = 0f
            delay(33L)
        }
    }

    val eqBoostBias = when (eqPreset) {
        AudioEqPreset.DJ_CLUB, AudioEqPreset.BASS_BOOST -> 1.18f
        AudioEqPreset.CEREMONY_PA, AudioEqPreset.OUTDOOR_WEDDING -> 1.10f
        AudioEqPreset.AFROBEAT -> 1.12f
        else -> 1.0f
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(SecondaryBackground.copy(alpha = 0.72f))
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        val barCount = PRO_SPECTRUM_BAND_COUNT
        val gap = 4.dp.toPx()
        val barWidth = ((size.width - gap * (barCount - 1)) / barCount).coerceAtLeast(3f)
        val useRealPcm = telemetry.isSignalActive

        for (i in 0 until barCount) {
            val target = when {
                useRealPcm -> telemetry.bandLevels[i].coerceIn(0.05f, 1f)
                isPlaying -> {
                    val bassTilt = if (i < 4) eqBoostBias else 1f
                    val phase = i * 0.52f + animPhase + (positionMs % 5000L) * 0.001f
                    (0.18f + 0.56f * abs(sin(phase)) * bassTilt).coerceIn(0.08f, 0.94f)
                }
                else -> 0.07f
            }

            // Smooth peak-hold decay
            if (target >= peakHold[i]) {
                peakHold[i] = target
            } else {
                peakHold[i] = (peakHold[i] - 0.018f).coerceAtLeast(target)
            }

            val h = size.height * target
            val x = i * (barWidth + gap)
            val top = size.height - h

            val barBrush = Brush.verticalGradient(
                colors = listOf(
                    if (target > 0.78f) PrimaryGold else LiveGreen.copy(alpha = 0.95f),
                    LiveGreen,
                    LiveGreen.copy(alpha = 0.45f)
                ),
                startY = top,
                endY = size.height
            )

            drawRoundRect(
                brush = barBrush,
                topLeft = Offset(x, top),
                size = Size(barWidth, h),
                cornerRadius = CornerRadius(barWidth / 2.2f, barWidth / 2.2f)
            )

            // Peak-hold cap indicator
            val capY = (size.height - size.height * peakHold[i]).coerceIn(0f, size.height - 2.dp.toPx())
            drawRoundRect(
                color = if (peakHold[i] > 0.72f) PrimaryGold else GoldHighlight.copy(alpha = 0.72f),
                topLeft = Offset(x, capY),
                size = Size(barWidth, 2.dp.toPx()),
                cornerRadius = CornerRadius(1.dp.toPx(), 1.dp.toPx())
            )
        }
    }
}

@Composable
fun ProLevelAndLimiterMeterBar(
    telemetry: AudioTelemetrySnapshot,
    settings: ProAudioDspSettings,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = SecondaryBackground,
        border = BorderStroke(1.dp, CharcoalBorder),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                SingleChannelVuBar(label = "L", fraction = telemetry.peakNormalizedLeft)
                SingleChannelVuBar(label = "R", fraction = telemetry.peakNormalizedRight)
            }

            Surface(
                shape = RoundedCornerShape(8.dp),
                color = when {
                    !settings.dspEnabled -> ElevatedSurface
                    telemetry.isClippingPrevented -> GoldContainer
                    settings.limiterEnabled -> LiveGreenContainer
                    else -> ErrorContainer
                },
                border = BorderStroke(
                    1.dp,
                    when {
                        !settings.dspEnabled -> CharcoalBorder
                        telemetry.isClippingPrevented -> PrimaryGold
                        settings.limiterEnabled -> LiveGreen.copy(alpha = 0.6f)
                        else -> ErrorRed.copy(alpha = 0.6f)
                    }
                )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = FontAwesomeIcons.Solid.ShieldAlt,
                        contentDescription = null,
                        tint = when {
                            !settings.dspEnabled -> SecondaryText
                            telemetry.isClippingPrevented -> PrimaryGold
                            settings.limiterEnabled -> LiveGreen
                            else -> ErrorRed
                        },
                        modifier = Modifier.size(11.dp)
                    )
                    Text(
                        text = when {
                            !settings.dspEnabled -> "BYPASS"
                            telemetry.isClippingPrevented ->
                                String.format(Locale.US, "GR %.1fdB", telemetry.limiterGainReductionDb)
                            settings.limiterEnabled -> "PA SAFE"
                            else -> "NO LIMIT"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.5.sp
                        ),
                        color = when {
                            !settings.dspEnabled -> SecondaryText
                            telemetry.isClippingPrevented -> GoldHighlight
                            settings.limiterEnabled -> LiveGreen
                            else -> ErrorRed
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun SingleChannelVuBar(
    label: String,
    fraction: Float
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
            fontWeight = FontWeight.Bold,
            color = SecondaryText,
            modifier = Modifier.width(10.dp)
        )
        Canvas(
            modifier = Modifier
                .weight(1f)
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(ElevatedSurface)
        ) {
            val w = size.width * fraction.coerceIn(0f, 1f)
            if (w > 1f) {
                drawRoundRect(
                    brush = Brush.horizontalGradient(
                        colorStops = arrayOf(
                            0.0f to LiveGreen,
                            0.72f to LiveGreen,
                            0.88f to PrimaryGold,
                            1.0f to ErrorRed
                        ),
                        startX = 0f,
                        endX = size.width
                    ),
                    topLeft = Offset.Zero,
                    size = Size(w, size.height),
                    cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                )
            }
        }
    }
}

/**
 * Full studio SoundLab mastering rack used inside AudioPlayerScreen and Video Player bottom sheet.
 */
@Composable
fun SilverScreenSoundLabConsole(
    settings: ProAudioDspSettings,
    telemetry: AudioTelemetrySnapshot,
    playbackSpeed: Float,
    showTempoControls: Boolean = true,
    modifier: Modifier = Modifier
) {
    var activeTab by remember { mutableStateOf(SoundLabTab.MASTER) }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = CardSurface),
        border = BorderStroke(
            1.dp,
            if (settings.dspEnabled) LiveGreen.copy(alpha = 0.55f) else CharcoalBorder
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag("soundlab_console_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header + Instant A/B DSP Bypass switch
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (settings.dspEnabled) LiveGreenContainer else ElevatedSurface,
                        modifier = Modifier.size(30.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = FontAwesomeIcons.Solid.SlidersH,
                                contentDescription = null,
                                tint = if (settings.dspEnabled) LiveGreen else SecondaryText,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }
                    Column {
                        Text(
                            text = "SILVERSCREEN SOUNDLAB",
                            style = MaterialTheme.typography.labelSmall.copy(
                                letterSpacing = 1.1.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = PrimaryGold,
                            maxLines = 1
                        )
                        Text(
                            text = settings.preset.shortDescription,
                            style = MaterialTheme.typography.labelSmall,
                            color = SecondaryText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Surface(
                    onClick = { RadioAudioManager.toggleDspBypass() },
                    shape = RoundedCornerShape(10.dp),
                    color = if (settings.dspEnabled) LiveGreen else ElevatedSurface,
                    border = BorderStroke(
                        1.dp,
                        if (settings.dspEnabled) LiveGreen else CharcoalBorder
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("soundlab_bypass_toggle")
                ) {
                    Text(
                        text = if (settings.dspEnabled) "DSP ON" else "BYPASS",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (settings.dspEnabled) PrimaryBackground else SecondaryText,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            // Real-time Output VU & Anti-Clip Limiter meter
            ProLevelAndLimiterMeterBar(
                telemetry = telemetry,
                settings = settings
            )

            // Pro Preset Chips (all existing testTags preserved)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AudioEqPreset.entries.filterNot { it == AudioEqPreset.CUSTOM }.forEach { preset ->
                    val selected = settings.preset == preset
                    FilterChip(
                        selected = selected,
                        onClick = { RadioAudioManager.selectEqPreset(preset) },
                        label = {
                            Text(
                                text = preset.label,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = ElevatedSurface,
                            labelColor = SecondaryText,
                            selectedContainerColor = if (preset == AudioEqPreset.DJ_CLUB || preset == AudioEqPreset.CEREMONY_PA) {
                                PrimaryGold
                            } else {
                                LiveGreen
                            },
                            selectedLabelColor = PrimaryBackground
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = CharcoalBorder,
                            selectedBorderColor = if (preset == AudioEqPreset.DJ_CLUB || preset == AudioEqPreset.CEREMONY_PA) {
                                PrimaryGold
                            } else {
                                LiveGreen
                            }
                        ),
                        modifier = Modifier.testTag("eq_preset_${preset.id}")
                    )
                }
            }

            // Mode Tabs: MASTER | 10-BAND EQ | DJ DECK
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(SecondaryBackground)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                SoundLabTab.entries.forEach { tab ->
                    val isSelected = activeTab == tab
                    Surface(
                        onClick = { activeTab = tab },
                        shape = RoundedCornerShape(9.dp),
                        color = if (isSelected) CardSurface else Color.Transparent,
                        border = if (isSelected) BorderStroke(1.dp, SubtleGold) else null,
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp)
                            .testTag(tab.tag)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.5.sp,
                                    letterSpacing = 0.6.sp
                                ),
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) PrimaryGold else SecondaryText,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            when (activeTab) {
                SoundLabTab.MASTER -> MasterRefineryTab(settings = settings)
                SoundLabTab.EQ_10 -> TenBandEqTab(settings = settings)
                SoundLabTab.DJ_DECK -> DjIsolatorDeckTab(
                    settings = settings,
                    playbackSpeed = playbackSpeed,
                    showTempoControls = showTempoControls
                )
            }
        }
    }
}

@Composable
private fun MasterRefineryTab(settings: ProAudioDspSettings) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SoundLabSliderRow(
            label = "Sub-Bass Shelf (48 Hz)",
            valueLabel = String.format(Locale.US, "+%.1f dB", settings.subBassDb),
            value = settings.subBassDb,
            valueRange = 0f..10f,
            accentColor = PrimaryGold,
            onValueChange = { RadioAudioManager.setSubBassDb(it) },
            testTag = "soundlab_sub_bass_slider"
        )
        SoundLabSliderRow(
            label = "Sub-Harmonic Synth (MaxxBass)",
            valueLabel = "${(settings.subHarmonicSynth * 100).roundToInt()}%",
            value = settings.subHarmonicSynth,
            valueRange = 0f..1f,
            accentColor = PrimaryGold,
            onValueChange = { RadioAudioManager.setSubHarmonicSynth(it) },
            testTag = "soundlab_sub_synth_slider"
        )
        SoundLabSliderRow(
            label = "Kick Tightness & Drive",
            valueLabel = "${(settings.bassPunch * 100).roundToInt()}%",
            value = settings.bassPunch,
            valueRange = 0f..1f,
            accentColor = LiveGreen,
            onValueChange = { RadioAudioManager.setBassPunch(it) },
            testTag = "soundlab_kick_punch_slider"
        )
        SoundLabSliderRow(
            label = "3-Band Multiband Dynamics",
            valueLabel = "${(settings.multibandAmount * 100).roundToInt()}%",
            value = settings.multibandAmount,
            valueRange = 0f..1f,
            accentColor = LiveGreen,
            onValueChange = { RadioAudioManager.setMultibandAmount(it) },
            testTag = "soundlab_multiband_slider"
        )
        SoundLabSliderRow(
            label = "Mud Killer (280 Hz Cut)",
            valueLabel = String.format(Locale.US, "%.1f dB", settings.mudCutDb),
            value = settings.mudCutDb,
            valueRange = -6f..0f,
            accentColor = LiveGreen,
            onValueChange = { RadioAudioManager.setMudCutDb(it) },
            testTag = "soundlab_mud_cut_slider"
        )
        SoundLabSliderRow(
            label = "Vocal & Hi-Hat Air Exciter",
            valueLabel = "${(settings.clarityExciter * 100).roundToInt()}%",
            value = settings.clarityExciter,
            valueRange = 0f..1f,
            accentColor = PrimaryGold,
            onValueChange = { RadioAudioManager.setClarityExciter(it) },
            testTag = "soundlab_exciter_slider"
        )
        SoundLabSliderRow(
            label = "Stereo Stage Width",
            valueLabel = "${(settings.stereoWidth * 100).roundToInt()}%",
            value = settings.stereoWidth,
            valueRange = 0f..1.8f,
            accentColor = LiveGreen,
            onValueChange = { RadioAudioManager.setStereoWidth(it) },
            testTag = "soundlab_width_slider"
        )
        SoundLabSliderRow(
            label = "Output Headroom / Preamp",
            valueLabel = String.format(Locale.US, "%+.1f dB", settings.preampDb),
            value = settings.preampDb,
            valueRange = -6f..9f,
            accentColor = PrimaryGold,
            onValueChange = { RadioAudioManager.setPreampDb(it) },
            testTag = "soundlab_preamp_slider"
        )

        // Ceremony / PA Hardware Protection toggles
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SoundLabToggleChip(
                label = "PA Limiter",
                subLabel = "Anti-Clip",
                checked = settings.limiterEnabled,
                onClick = { RadioAudioManager.toggleLimiter() },
                modifier = Modifier
                    .weight(1f)
                    .testTag("soundlab_limiter_toggle")
            )
            SoundLabToggleChip(
                label = "28Hz Guard",
                subLabel = "Sub Protect",
                checked = settings.subsonicFilterEnabled,
                onClick = { RadioAudioManager.toggleSubsonicFilter() },
                modifier = Modifier
                    .weight(1f)
                    .testTag("soundlab_subsonic_toggle")
            )
            SoundLabToggleChip(
                label = "Mono PA",
                subLabel = "1-Speaker",
                checked = settings.monoSafeMode,
                onClick = { RadioAudioManager.toggleMonoSafeMode() },
                modifier = Modifier
                    .weight(1f)
                    .testTag("soundlab_mono_toggle")
            )
        }
    }
}

@Composable
private fun TenBandEqTab(settings: ProAudioDspSettings) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Real-time composite frequency response curve (20 Hz -> 20 kHz)
        EqResponseCurveCanvas(
            settings = settings,
            modifier = Modifier
                .fillMaxWidth()
                .height(92.dp)
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Tap any dB badge to reset that band to 0 dB",
                style = MaterialTheme.typography.labelSmall,
                color = SecondaryText,
                modifier = Modifier.weight(1f)
            )
            TextButton(
                onClick = { RadioAudioManager.resetDspFlat() },
                modifier = Modifier.testTag("soundlab_reset_flat_button")
            ) {
                Icon(
                    imageVector = FontAwesomeIcons.Solid.SyncAlt,
                    contentDescription = null,
                    tint = PrimaryGold,
                    modifier = Modifier.size(11.dp)
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = "Reset Flat",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = PrimaryGold
                )
            }
        }

        // 10 Reliable Full-Width Horizontal M3 Sliders (zero gesture conflicts)
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            PRO_EQ_BAND_LABELS.forEachIndexed { idx, freqLabel ->
                val gain = settings.bandGainsDb.getOrElse(idx) { 0f }
                HorizontalEqBandRow(
                    freqLabel = freqLabel,
                    gainDb = gain,
                    onGainChange = { raw ->
                        val snapped = (raw * 2f).roundToInt() / 2f
                        RadioAudioManager.setEqBandGain(idx, snapped)
                    },
                    modifier = Modifier.testTag("eq_band_fader_$idx")
                )
            }
        }
    }
}

@Composable
private fun EqResponseCurveCanvas(
    settings: ProAudioDspSettings,
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(SecondaryBackground)
            .padding(horizontal = 8.dp, vertical = 10.dp)
    ) {
        val w = size.width
        val h = size.height
        val zeroY = h * 0.5f

        // Subtle horizontal dB grid lines (+12, 0, -12)
        for (lineIdx in 0..2) {
            val y = h * (lineIdx * 0.5f)
            drawLine(
                color = if (lineIdx == 1) CharcoalBorder.copy(alpha = 0.9f) else CharcoalBorder.copy(alpha = 0.4f),
                start = Offset(0f, y),
                end = Offset(w, y),
                strokeWidth = if (lineIdx == 1) 1.5f else 1f
            )
        }

        val samples = 64
        val minLog = ln(20.0)
        val maxLog = ln(20_000.0)
        val linePath = Path()
        val fillPath = Path()

        for (i in 0..samples) {
            val t = i.toFloat() / samples.toFloat()
            val freq = exp(minLog + (maxLog - minLog) * t).toFloat()
            val db = SilverScreenDspAudioProcessor.estimateResponseCurveDb(freq, settings)
            val norm = (db / 16f).coerceIn(-1f, 1f)
            val x = w * t
            val y = zeroY - norm * (h * 0.44f)
            if (i == 0) {
                linePath.moveTo(x, y)
                fillPath.moveTo(x, zeroY)
                fillPath.lineTo(x, y)
            } else {
                linePath.lineTo(x, y)
                fillPath.lineTo(x, y)
            }
        }
        fillPath.lineTo(w, zeroY)
        fillPath.close()

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(
                    LiveGreen.copy(alpha = 0.28f),
                    PrimaryGold.copy(alpha = 0.10f),
                    Color.Transparent
                )
            )
        )
        drawPath(
            path = linePath,
            brush = Brush.horizontalGradient(
                colors = listOf(PrimaryGold, LiveGreen, PrimaryGold)
            ),
            style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round)
        )
    }
}

@Composable
private fun HorizontalEqBandRow(
    freqLabel: String,
    gainDb: Float,
    onGainChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = when {
        gainDb > 0.25f -> LiveGreen
        gainDb < -0.25f -> PrimaryGold
        else -> SecondaryText
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(SecondaryBackground.copy(alpha = 0.72f))
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = freqLabel,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = PrimaryText,
            maxLines = 1,
            modifier = Modifier.width(46.dp)
        )
        Slider(
            value = gainDb.coerceIn(-12f, 12f),
            onValueChange = onGainChange,
            valueRange = -12f..12f,
            steps = 47,
            colors = SliderDefaults.colors(
                thumbColor = if (abs(gainDb) < 0.25f) PrimaryText else accent,
                activeTrackColor = accent,
                inactiveTrackColor = ElevatedSurface
            ),
            modifier = Modifier.weight(1f)
        )
        Surface(
            onClick = { onGainChange(0f) },
            shape = RoundedCornerShape(8.dp),
            color = if (abs(gainDb) < 0.25f) ElevatedSurface else accent.copy(alpha = 0.16f),
            border = BorderStroke(
                1.dp,
                if (abs(gainDb) < 0.25f) CharcoalBorder else accent.copy(alpha = 0.65f)
            ),
            modifier = Modifier.width(56.dp)
        ) {
            Text(
                text = if (abs(gainDb) < 0.25f) "0.0" else String.format(Locale.US, "%+.1f", gainDb),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = accent,
                textAlign = TextAlign.Center,
                maxLines = 1,
                modifier = Modifier.padding(vertical = 6.dp, horizontal = 4.dp)
            )
        }
    }
}

@Composable
private fun DjIsolatorDeckTab(
    settings: ProAudioDspSettings,
    playbackSpeed: Float,
    showTempoControls: Boolean
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = "3-Band Club Isolator • Instant Kill Switches",
            style = MaterialTheme.typography.labelSmall,
            color = SecondaryText
        )

        DjIsolatorHorizontalRow(
            bandLabel = "LOW",
            subLabel = "< 220 Hz",
            trimDb = settings.djLowTrimDb,
            isKilled = settings.djLowKill,
            accentColor = PrimaryGold,
            onTrimChange = { RadioAudioManager.setDjIsolatorTrim(lowDb = it) },
            onToggleKill = { RadioAudioManager.toggleDjKill(RadioAudioManager.DjIsolatorBand.LOW) },
            killTestTag = "dj_kill_low"
        )
        DjIsolatorHorizontalRow(
            bandLabel = "MID",
            subLabel = "220–3k Hz",
            trimDb = settings.djMidTrimDb,
            isKilled = settings.djMidKill,
            accentColor = LiveGreen,
            onTrimChange = { RadioAudioManager.setDjIsolatorTrim(midDb = it) },
            onToggleKill = { RadioAudioManager.toggleDjKill(RadioAudioManager.DjIsolatorBand.MID) },
            killTestTag = "dj_kill_mid"
        )
        DjIsolatorHorizontalRow(
            bandLabel = "HIGH",
            subLabel = "> 3.2 kHz",
            trimDb = settings.djHighTrimDb,
            isKilled = settings.djHighKill,
            accentColor = PrimaryGold,
            onTrimChange = { RadioAudioManager.setDjIsolatorTrim(highDb = it) },
            onToggleKill = { RadioAudioManager.toggleDjKill(RadioAudioManager.DjIsolatorBand.HIGH) },
            killTestTag = "dj_kill_high"
        )

        HorizontalDivider(color = CharcoalBorder)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Live PCM FX Rack",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = PrimaryGold
            )
            TextButton(
                onClick = { RadioAudioManager.resetLiveFx() },
                modifier = Modifier.testTag("soundlab_reset_fx_button")
            ) {
                Text("Reset FX", style = MaterialTheme.typography.labelSmall, color = SecondaryText, fontWeight = FontWeight.Bold)
            }
        }
        SoundLabSliderRow(
            label = "Color Filter (LPF ↔ HPF)",
            valueLabel = when {
                settings.colorFilter < -0.04f -> "LPF ${(-settings.colorFilter * 100).roundToInt()}%"
                settings.colorFilter > 0.04f -> "HPF ${(settings.colorFilter * 100).roundToInt()}%"
                else -> "FLAT"
            },
            value = settings.colorFilter,
            valueRange = -1f..1f,
            accentColor = if (settings.colorFilter < 0f) PrimaryGold else LiveGreen,
            onValueChange = { RadioAudioManager.setColorFilter(it) },
            testTag = "soundlab_filter_slider"
        )
        SoundLabSliderRow(
            label = "Ping-Pong Beat Echo",
            valueLabel = "${(settings.echoMix * 100).roundToInt()}%",
            value = settings.echoMix,
            valueRange = 0f..1f,
            accentColor = LiveGreen,
            onValueChange = { RadioAudioManager.setEchoFx(mix = it) },
            testTag = "soundlab_echo_slider"
        )
        SoundLabSliderRow(
            label = "Club Hall Reverb",
            valueLabel = "${(settings.reverbMix * 100).roundToInt()}%",
            value = settings.reverbMix,
            valueRange = 0f..1f,
            accentColor = PrimaryGold,
            onValueChange = { RadioAudioManager.setReverbMix(it) },
            testTag = "soundlab_reverb_slider"
        )
        SoundLabSliderRow(
            label = "Jet Flanger Sweep",
            valueLabel = "${(settings.flangerMix * 100).roundToInt()}%",
            value = settings.flangerMix,
            valueRange = 0f..1f,
            accentColor = LiveGreen,
            onValueChange = { RadioAudioManager.setFlangerMix(it) },
            testTag = "soundlab_flanger_slider"
        )
        SoundLabToggleChip(
            label = if (settings.talkoverDucking) "MC Talkover ON (-12 dB Ducking)" else "MC Talkover / Duck Music",
            subLabel = if (settings.talkoverDucking) "Tap to restore full volume" else "For speeches & announcements",
            checked = settings.talkoverDucking,
            onClick = { RadioAudioManager.toggleTalkoverDucking() },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("soundlab_talkover_toggle")
        )

        if (showTempoControls) {
            HorizontalDivider(color = CharcoalBorder)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "DJ Tempo / Pitch Speed (${String.format(Locale.US, "%.2fx", playbackSpeed)})",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = PrimaryText
                )
                val quickSpeeds = listOf(0.75f, 0.90f, 1.0f, 1.15f, 1.25f, 1.50f)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    quickSpeeds.forEach { spd ->
                        val active = abs(playbackSpeed - spd) < 0.03f
                        Surface(
                            onClick = { RadioAudioManager.setPlaybackSpeed(spd) },
                            shape = RoundedCornerShape(10.dp),
                            color = if (active) PrimaryGold else ElevatedSurface,
                            border = BorderStroke(1.dp, if (active) PrimaryGold else CharcoalBorder),
                            modifier = Modifier
                                .height(42.dp)
                                .minimumInteractiveComponentSize()
                                .testTag("dj_speed_${(spd * 100).roundToInt()}")
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 14.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "${String.format(Locale.US, "%.2f", spd).trimEnd('0').trimEnd('.')}x",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (active) PrimaryBackground else PrimaryText
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DjIsolatorHorizontalRow(
    bandLabel: String,
    subLabel: String,
    trimDb: Float,
    isKilled: Boolean,
    accentColor: Color,
    onTrimChange: (Float) -> Unit,
    onToggleKill: () -> Unit,
    killTestTag: String
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = SecondaryBackground,
        border = BorderStroke(1.dp, if (isKilled) ErrorRed.copy(alpha = 0.7f) else CharcoalBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(modifier = Modifier.width(56.dp)) {
                Text(
                    text = bandLabel,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (isKilled) ErrorRed else accentColor
                )
                Text(
                    text = subLabel,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                    color = SecondaryText,
                    maxLines = 1
                )
                Text(
                    text = if (isKilled) "KILLED" else String.format(Locale.US, "%+.0f dB", trimDb),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    fontWeight = FontWeight.Bold,
                    color = if (isKilled) ErrorRed else PrimaryText
                )
            }

            Slider(
                value = trimDb.coerceIn(-24f, 6f),
                onValueChange = onTrimChange,
                valueRange = -24f..6f,
                enabled = !isKilled,
                colors = SliderDefaults.colors(
                    thumbColor = accentColor,
                    activeTrackColor = accentColor,
                    inactiveTrackColor = ElevatedSurface
                ),
                modifier = Modifier.weight(1f)
            )

            OutlinedButton(
                onClick = onToggleKill,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, if (isKilled) ErrorRed else CharcoalBorder),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = if (isKilled) ErrorContainer else CardSurface,
                    contentColor = if (isKilled) ErrorRed else PrimaryText
                ),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                modifier = Modifier
                    .width(68.dp)
                    .height(48.dp)
                    .testTag(killTestTag)
            ) {
                Text(
                    text = if (isKilled) "LIVE" else "KILL",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun SoundLabSliderRow(
    label: String,
    valueLabel: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    accentColor: Color,
    onValueChange: (Float) -> Unit,
    testTag: String
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(SecondaryBackground.copy(alpha = 0.65f))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = PrimaryText,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = valueLabel,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = accentColor
            )
        }
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                thumbColor = accentColor,
                activeTrackColor = accentColor,
                inactiveTrackColor = ElevatedSurface
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .testTag(testTag)
        )
    }
}

@Composable
private fun SoundLabToggleChip(
    label: String,
    subLabel: String,
    checked: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = if (checked) LiveGreenContainer else SecondaryBackground,
        border = BorderStroke(1.dp, if (checked) LiveGreen.copy(alpha = 0.7f) else CharcoalBorder),
        modifier = modifier.minimumInteractiveComponentSize()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 7.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                fontWeight = FontWeight.Bold,
                color = if (checked) LiveGreen else SecondaryText,
                maxLines = 1,
                textAlign = TextAlign.Center
            )
            Text(
                text = if (checked) subLabel else "Off",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                color = if (checked) PrimaryText.copy(alpha = 0.85f) else SecondaryText.copy(alpha = 0.7f),
                maxLines = 1
            )
        }
    }
}

/**
 * Modal sheet wrapper so users watching movies, music videos, or live streams can launch the
 * exact same Pro SoundLab mastering DSP console live over video playback.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SilverScreenSoundLabSheet(
    isPlaying: Boolean,
    playbackSpeed: Float,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val audioState by RadioAudioManager.state.collectAsStateWithLifecycle()
    val telemetry = rememberLiveAudioTelemetry(isPlaying = isPlaying)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = PrimaryBackground,
        contentColor = PrimaryText
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = FontAwesomeIcons.Solid.VolumeUp,
                        contentDescription = null,
                        tint = LiveGreen,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Pro Cinema & PA SoundLab",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = PrimaryText
                    )
                }
                TextButton(onClick = onDismiss) {
                    Text("Done", color = PrimaryGold, fontWeight = FontWeight.Bold)
                }
            }
            SilverScreenSoundLabConsole(
                settings = audioState.dspSettings,
                telemetry = telemetry,
                playbackSpeed = playbackSpeed,
                showTempoControls = false
            )
        }
    }
}
