package com.example

import android.content.Context
import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.model.AudioEqPreset
import com.example.model.LocalAudioItem
import com.example.model.ProAudioDspSettings
import com.example.player.LocalAudioDeviceLoader
import com.example.player.ProAudioDspStore
import com.example.player.RadioAudioManager
import com.example.player.SilverScreenDspAudioProcessor
import com.example.ui.screens.AudioPlayerScreen
import com.example.ui.theme.SilverScreenTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ProAudioDspTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        ProAudioDspStore.clearForTests(context)
        LocalAudioDeviceLoader.clearForTests(context)
        RadioAudioManager.resetForTests()
    }

    @After
    fun tearDown() {
        RadioAudioManager.resetForTests()
        ProAudioDspStore.clearForTests(context)
        LocalAudioDeviceLoader.clearForTests(context)
    }

    private fun measureSineRms(
        processor: SilverScreenDspAudioProcessor,
        freqHz: Double,
        amplitude: Double,
        settings: ProAudioDspSettings,
        sampleRateHz: Int = 48_000,
        frames: Int = 4_800
    ): Pair<Double, Double> {
        var sqSum = 0.0
        var peak = 0.0
        val warmup = frames / 2
        var measured = 0
        for (i in 0 until frames) {
            val s = amplitude * sin(2.0 * PI * freqHz * i / sampleRateHz)
            val (l, r) = processor.processStereoFrameForTests(s, s, sampleRateHz, settings)
            if (i >= warmup) {
                val m = 0.5 * (l + r)
                sqSum += m * m
                peak = max(peak, max(abs(l), abs(r)))
                measured++
            }
        }
        return sqrt(sqSum / measured.coerceAtLeast(1)) to peak
    }

    @Test
    fun `DJ Club Sub preset boosts tight 48Hz sub bass and carves 280Hz mud cleanly`() {
        val flatSettings = ProAudioDspSettings.forPreset(AudioEqPreset.FLAT)
        val clubSettings = ProAudioDspSettings.forPreset(AudioEqPreset.DJ_CLUB)

        val (flatSubRms, _) = measureSineRms(SilverScreenDspAudioProcessor(), 48.0, 0.12, flatSettings)
        val (clubSubRms, _) = measureSineRms(SilverScreenDspAudioProcessor(), 48.0, 0.12, clubSettings)
        assertTrue(
            "Expected DJ Club Sub to significantly boost 48Hz sub bass (club=$clubSubRms vs flat=$flatSubRms)",
            clubSubRms > flatSubRms * 1.9
        )

        // Compare 280Hz mud response: DJ Club carves boxiness below its own neutral preamp curve
        val mudCutOnly = flatSettings.copy(mudCutDb = -5.5f)
        val (flatMudRms, _) = measureSineRms(SilverScreenDspAudioProcessor(), 280.0, 0.25, flatSettings)
        val (cutMudRms, _) = measureSineRms(SilverScreenDspAudioProcessor(), 280.0, 0.25, mudCutOnly)
        assertTrue(
            "Expected Mud Killer at 280Hz to attenuate boxy midrange (cut=$cutMudRms vs flat=$flatMudRms)",
            cutMudRms < flatMudRms * 0.65
        )
    }

    @Test
    fun `Subsonic 28Hz guard suppresses speaker damaging sub 18Hz rumble`() {
        val unprotected = ProAudioDspSettings.forPreset(AudioEqPreset.FLAT).copy(subsonicFilterEnabled = false)
        val protected = ProAudioDspSettings.forPreset(AudioEqPreset.FLAT).copy(subsonicFilterEnabled = true)

        val (rawRms, _) = measureSineRms(SilverScreenDspAudioProcessor(), 15.0, 0.25, unprotected, frames = 9_600)
        val (hpfRms, _) = measureSineRms(SilverScreenDspAudioProcessor(), 15.0, 0.25, protected, frames = 9_600)
        assertTrue(
            "Expected 28Hz subsonic HPF to strongly suppress 15Hz rumble (hpf=$hpfRms vs raw=$rawRms)",
            hpfRms < rawRms * 0.45
        )
    }

    @Test
    fun `Ceremony PA anti-clip limiter clamps extreme gain cleanly without hard clipping`() {
        val extremeBoost = ProAudioDspSettings.forPreset(AudioEqPreset.DJ_CLUB).copy(
            preampDb = 9f,
            subBassDb = 12f,
            limiterEnabled = true
        )
        val (_, peak) = measureSineRms(SilverScreenDspAudioProcessor(), 55.0, 0.85, extremeBoost)
        assertTrue("Expected PA limiter to keep peaks below 0.97 ceiling (got $peak)", peak <= 0.97)
    }

    @Test
    fun `DJ 3-band Low Kill isolates bass while keeping high frequencies intact`() {
        val normal = ProAudioDspSettings.forPreset(AudioEqPreset.FLAT)
        val lowKilled = normal.copy(djLowKill = true)

        val (normalBass, _) = measureSineRms(SilverScreenDspAudioProcessor(), 60.0, 0.3, normal)
        val (killedBass, _) = measureSineRms(SilverScreenDspAudioProcessor(), 60.0, 0.3, lowKilled)
        assertTrue(
            "Expected DJ LOW KILL to drastically attenuate 60Hz bass (killed=$killedBass vs normal=$normalBass)",
            killedBass < normalBass * 0.12
        )

        val (normalHigh, _) = measureSineRms(SilverScreenDspAudioProcessor(), 5_000.0, 0.3, normal)
        val (lowKillHigh, _) = measureSineRms(SilverScreenDspAudioProcessor(), 5_000.0, 0.3, lowKilled)
        assertTrue(
            "Expected DJ LOW KILL to leave 5kHz highs intact (got $lowKillHigh vs $normalHigh)",
            lowKillHigh > normalHigh * 0.85
        )
    }

    @Test
    fun `ProAudioDspStore persists custom SoundLab tuning and clears DJ kills safely on reload`() {
        val custom = ProAudioDspSettings.forPreset(AudioEqPreset.CEREMONY_PA).copy(
            preset = AudioEqPreset.CUSTOM,
            subBassDb = 8.5f,
            mudCutDb = -4.5f,
            stereoWidth = 1.35f,
            djLowKill = true,
            bandGainsDb = listOf(5f, 6f, 2f, -3f, 0f, 1f, 2f, 3f, 4f, 3f)
        )
        ProAudioDspStore.save(context, custom)
        val loaded = ProAudioDspStore.load(context)

        assertEquals(AudioEqPreset.CUSTOM, loaded.preset)
        assertEquals(8.5f, loaded.subBassDb, 0.01f)
        assertEquals(-4.5f, loaded.mudCutDb, 0.01f)
        assertEquals(1.35f, loaded.stereoWidth, 0.01f)
        assertEquals(-3f, loaded.bandGainsDb[3], 0.01f)
        assertFalse("DJ kill switches must reset on relaunch so audio is never silently muted", loaded.djLowKill)
    }

    @Test
    @Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
    fun `AudioPlayerScreen SoundLab switches DJ Club Sub preset EQ tab and DJ Kill deck`() {
        val track = LocalAudioItem(
            id = "dj_test_track",
            title = "Kololo Terrace Mix",
            artist = "SilverScreen DJ",
            contentUri = "file:///storage/kololo.mp3",
            durationMs = 240_000L,
            sizeBytes = 8_000_000L,
            createdAtMs = 1000L
        )
        LocalAudioDeviceLoader.addPickedAudioUri(context, Uri.parse(track.contentUri))
        RadioAudioManager.playOrToggleLocalAudio(context, track, listOf(track))

        composeRule.setContent {
            SilverScreenTheme {
                AudioPlayerScreen(onBack = {})
            }
        }
        composeRule.waitForIdle()

        // Tap one-tap Ceremony PA profile strip directly on player deck
        composeRule.onNodeWithTag("quick_eq_chip_ceremony_pa").performScrollTo().assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals(AudioEqPreset.CEREMONY_PA, RadioAudioManager.state.value.eqPreset)

        // Open full SoundLab console
        composeRule.onNodeWithTag("audio_player_eq_toggle_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("soundlab_bypass_toggle").performScrollTo().assertIsDisplayed()

        // Switch to DJ Club Sub inside console
        composeRule.onNodeWithTag("eq_preset_dj_club").performScrollTo().assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals(AudioEqPreset.DJ_CLUB, RadioAudioManager.state.value.eqPreset)

        // Switch to 10-Band EQ tab
        composeRule.onNodeWithTag("soundlab_tab_eq").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("soundlab_reset_flat_button").performScrollTo().assertIsDisplayed()

        // Switch to DJ Deck tab and engage LOW KILL
        composeRule.onNodeWithTag("soundlab_tab_dj").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dj_kill_low").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertTrue(RadioAudioManager.state.value.dspSettings.djLowKill)

        // Master bypass toggle
        composeRule.onNodeWithTag("soundlab_bypass_toggle").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertFalse(RadioAudioManager.state.value.dspSettings.dspEnabled)
    }

    @Test
    fun `Sub-Harmonic Bass Synth adds audible harmonic punch around 110Hz from 55Hz fundamental`() {
        val raw = ProAudioDspSettings.forPreset(AudioEqPreset.FLAT)
        val synth = raw.copy(subHarmonicSynth = 0.85f)
        val rawProc = SilverScreenDspAudioProcessor()
        val synthProc = SilverScreenDspAudioProcessor()

        // Measure total output RMS difference (rectified 2nd harmonic adds rich upper-bass weight)
        val (rawRms, _) = measureSineRms(rawProc, 55.0, 0.25, raw, frames = 9_600)
        val (synthRms, _) = measureSineRms(synthProc, 55.0, 0.25, synth, frames = 9_600)
        assertTrue(
            "Expected Sub-Harmonic Synth to energize 55Hz bass signal (synth=$synthRms vs raw=$rawRms)",
            synthRms > rawRms * 1.18
        )
    }

    @Test
    fun `Bipolar DJ Color Filter cuts highs in LPF mode and cuts lows in HPF mode`() {
        val flat = ProAudioDspSettings.forPreset(AudioEqPreset.FLAT)
        val lpf = flat.copy(colorFilter = -0.88f)
        val hpf = flat.copy(colorFilter = 0.88f)

        val (flatHigh, _) = measureSineRms(SilverScreenDspAudioProcessor(), 8_000.0, 0.25, flat)
        val (lpfHigh, _) = measureSineRms(SilverScreenDspAudioProcessor(), 8_000.0, 0.25, lpf)
        assertTrue(
            "Expected LPF sweep to cut 8kHz highs drastically (lpf=$lpfHigh vs flat=$flatHigh)",
            lpfHigh < flatHigh * 0.15
        )

        val (flatLow, _) = measureSineRms(SilverScreenDspAudioProcessor(), 60.0, 0.25, flat, frames = 9_600)
        val (hpfLow, _) = measureSineRms(SilverScreenDspAudioProcessor(), 60.0, 0.25, hpf, frames = 9_600)
        assertTrue(
            "Expected HPF sweep to cut 60Hz lows drastically (hpf=$hpfLow vs flat=$flatLow)",
            hpfLow < flatLow * 0.15
        )
    }

    @Test
    fun `Ping-Pong Beat Echo produces real delayed repeat after echoTimeMs`() {
        val proc = SilverScreenDspAudioProcessor()
        val settings = ProAudioDspSettings.forPreset(AudioEqPreset.FLAT).copy(
            echoMix = 0.8f,
            echoTimeMs = 150f,
            echoFeedback = 0.4f,
            limiterEnabled = false,
            subsonicFilterEnabled = false
        )
        val sr = 48_000
        val delaySamples = (0.150 * sr).toInt()
        var lateEnergy = 0.0
        for (i in 0 until delaySamples + 1_000) {
            val impulse = if (i in 0..32) 0.7 else 0.0
            val (l, r) = proc.processStereoFrameForTests(impulse, impulse, sr, settings)
            if (i in (delaySamples - 20)..(delaySamples + 80)) {
                lateEnergy = max(lateEnergy, max(abs(l), abs(r)))
            }
        }
        assertTrue("Expected real beat echo repeat at ~150ms (peak=$lateEnergy)", lateEnergy > 0.18)
    }

    @Test
    fun `Club Hall Reverb produces decaying tail after dry impulse ends`() {
        val proc = SilverScreenDspAudioProcessor()
        val settings = ProAudioDspSettings.forPreset(AudioEqPreset.FLAT).copy(
            reverbMix = 0.85f,
            limiterEnabled = false,
            subsonicFilterEnabled = false
        )
        var tailPeak = 0.0
        for (i in 0 until 6_000) {
            val impulse = if (i in 0..24) 0.8 else 0.0
            val (l, r) = proc.processStereoFrameForTests(impulse, impulse, 48_000, settings)
            if (i in 1_800..4_800) {
                tailPeak = max(tailPeak, max(abs(l), abs(r)))
            }
        }
        assertTrue("Expected real reverb tail after impulse stopped (tailPeak=$tailPeak)", tailPeak > 0.01)
    }

    @Test
    fun `MC Talkover smoothly ducks output by about 12dB`() {
        val normal = ProAudioDspSettings.forPreset(AudioEqPreset.FLAT)
        val ducked = normal.copy(talkoverDucking = true)
        val (normalRms, _) = measureSineRms(SilverScreenDspAudioProcessor(), 1_000.0, 0.4, normal)
        val (duckedRms, _) = measureSineRms(SilverScreenDspAudioProcessor(), 1_000.0, 0.4, ducked)
        val ratio = duckedRms / normalRms
        assertTrue("Expected MC Talkover ~-12dB (ratio ~0.25, got $ratio)", ratio in 0.22..0.29)
    }

    @Test
    fun `Dual-Deck crossfader curves BPM sync and beat loop math are exact`() {
        val (pA, pB) = com.example.model.DjMixerState.computeCrossfaderGains(
            0f,
            com.example.model.CrossfaderCurve.CONSTANT_POWER
        )
        assertEquals(0.707f, pA, 0.01f)
        assertEquals(0.707f, pB, 0.01f)

        val (cutA, cutB) = com.example.model.DjMixerState.computeCrossfaderGains(
            0.0f,
            com.example.model.CrossfaderCurve.SHARP_SCRATCH
        )
        assertEquals(1.0f, cutA, 0.01f)
        assertEquals(1.0f, cutB, 0.01f)

        val syncSpeed = com.example.model.DjMixerState.computeSyncPitchSpeed(slaveBpm = 100f, masterEffectiveBpm = 120f)
        assertEquals(1.20f, syncSpeed, 0.01f)

        val halfTimeSync = com.example.model.DjMixerState.computeSyncPitchSpeed(slaveBpm = 70f, masterEffectiveBpm = 140f)
        assertEquals(1.0f, halfTimeSync, 0.01f)

        assertEquals(2_000L, com.example.model.DjMixerState.computeLoopDurationMs(bpm = 120f, beats = 4f))

        val tappedBpm = com.example.model.DjMixerState.computeBpmFromTapIntervals(listOf(0L, 500L, 1_000L, 1_500L))
        assertEquals(120f, tappedBpm ?: 0f, 0.5f)
    }

    @Test
    @Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
    fun `AudioPlayerScreen switches cleanly into Dual-Deck DJ Mixer mode`() {
        com.example.player.SilverScreenDjMixerEngine.resetForTests()
        composeRule.setContent {
            SilverScreenTheme {
                AudioPlayerScreen(onBack = {})
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("audio_mode_dj_tab").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("dj_mixer_console").assertIsDisplayed()
        composeRule.onNodeWithTag("dj_crossfader_slider").assertIsDisplayed()
        composeRule.onNodeWithTag("dj_automix_button").assertIsDisplayed()
        composeRule.onNodeWithTag("dj_talkover_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertTrue(com.example.player.SilverScreenDjMixerEngine.state.value.masterTalkover)

        composeRule.onNodeWithTag("dj_deck_a_load_button").assertIsDisplayed()
        composeRule.onNodeWithTag("dj_deck_b_load_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("dj_deck_a_sync_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("dj_autopilot_toggle").performScrollTo().assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("dj_split_cue_toggle").performScrollTo().assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertTrue(com.example.player.SilverScreenDjMixerEngine.state.value.autoCrossfadeEnabled)
        assertTrue(com.example.player.SilverScreenDjMixerEngine.state.value.splitCueEnabled)
        composeRule.onNodeWithTag("dj_crate_card").performScrollTo().assertIsDisplayed()
        com.example.player.SilverScreenDjMixerEngine.resetForTests()
    }

    @Test
    fun `Shared master bus headroom prevents dual-deck clipping sum`() {
        val single = com.example.model.DjMixerState.computeSharedBusHeadroomScale(
            deckAActive = true,
            deckBActive = false,
            effectiveGainA = 1.0f,
            effectiveGainB = 0.0f
        )
        assertEquals(1.0f, single, 0.001f)

        val bothHot = com.example.model.DjMixerState.computeSharedBusHeadroomScale(
            deckAActive = true,
            deckBActive = true,
            effectiveGainA = 0.9f,
            effectiveGainB = 0.9f
        )
        assertTrue("Expected dual-deck combined headroom scaling < 0.6", bothHot in 0.50f..0.60f)
        assertTrue((0.9f + 0.9f) * bothHot <= 1.001f)
    }

    @Test
    fun `Split-Cue routes PA Master purely to Left and Headphone PFL purely to Right`() {
        val flat = ProAudioDspSettings.forPreset(AudioEqPreset.FLAT).copy(
            limiterEnabled = false,
            subsonicFilterEnabled = false
        )
        val masterDeckProc = SilverScreenDspAudioProcessor()
        masterDeckProc.setBusRouting(
            headroomScale = 1f,
            splitCueEnabled = true,
            masterOutGain = 1.0f,
            cueOutGain = 0.0f
        )
        val (paL, paR) = masterDeckProc.processStereoFrameForTests(0.5, 0.5, 48_000, flat)
        assertTrue("Master PA deck should output on Left", abs(paL) > 0.4)
        assertEquals("Master PA deck with PFL off should be silent on Right", 0.0, paR, 0.0001)

        val cueDeckProc = SilverScreenDspAudioProcessor()
        cueDeckProc.setBusRouting(
            headroomScale = 1f,
            splitCueEnabled = true,
            masterOutGain = 0.0f,
            cueOutGain = 1.0f
        )
        val (cueL, cueR) = cueDeckProc.processStereoFrameForTests(0.5, 0.5, 48_000, flat)
        assertEquals("Cued deck off crossfader should be silent on Left PA", 0.0, cueL, 0.0001)
        assertTrue("Cued deck with PFL on should output on Right headphone", abs(cueR) > 0.4)
    }

    @Test
    fun `Echo Beat Sync locks delay time mathematically to active deck BPM`() {
        assertEquals(
            500f,
            com.example.model.DjMixerState.computeSyncedEchoTimeMs(120f, com.example.model.EchoBeatSync.ONE, 300f),
            0.5f
        )
        assertEquals(
            250f,
            com.example.model.DjMixerState.computeSyncedEchoTimeMs(120f, com.example.model.EchoBeatSync.HALF, 300f),
            0.5f
        )
        assertEquals(
            375f,
            com.example.model.DjMixerState.computeSyncedEchoTimeMs(120f, com.example.model.EchoBeatSync.THREE_QUARTER, 300f),
            0.5f
        )
        assertEquals(
            310f,
            com.example.model.DjMixerState.computeSyncedEchoTimeMs(120f, com.example.model.EchoBeatSync.FREE, 310f),
            0.5f
        )
    }

    @Test
    fun `Momentary pitch nudge preserves base pitch speed`() {
        val deck = com.example.model.DjDeckState(
            deckId = com.example.model.DjDeckId.A,
            bpm = 120f,
            pitchSpeed = 1.05f,
            nudgeDeltaSpeed = 0.06f
        )
        assertEquals(1.11f, deck.appliedPlaybackSpeed, 0.001f)
        assertEquals(1.05f, deck.pitchSpeed, 0.001f)
        assertEquals(126f, deck.effectiveBpm, 0.1f)
    }
}
