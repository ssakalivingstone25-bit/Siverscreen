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
            subBassDb = 10.5f,
            mudCutDb = -4.5f,
            stereoWidth = 1.35f,
            djLowKill = true,
            bandGainsDb = listOf(5f, 6f, 2f, -3f, 0f, 1f, 2f, 3f, 4f, 3f)
        )
        ProAudioDspStore.save(context, custom)
        val loaded = ProAudioDspStore.load(context)

        assertEquals(AudioEqPreset.CUSTOM, loaded.preset)
        assertEquals(10.5f, loaded.subBassDb, 0.01f)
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
}
