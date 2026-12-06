package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.recorder.NormalizedCropRect
import com.example.recorder.ScreenRecordAudioSource
import com.example.recorder.ScreenRecordMode
import com.example.recorder.ScreenRecorderState
import com.example.recorder.ScreenRecordingConfig
import com.example.recorder.ScreenRecordingItem
import com.example.recorder.ScreenRecordingStore
import com.example.ui.components.FloatingScreenRecordingHud
import com.example.ui.components.InteractiveRegionSelectorOverlay
import com.example.ui.components.ScreenRecorderLauncherSheet
import com.example.ui.components.ScreenRecordingCompletedDialog
import com.example.ui.theme.SilverScreenTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp")
class ScreenRecorderTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `NormalizedCropRect converts normalized screen coords to Media3 NDC bounds`() {
        val rect = NormalizedCropRect(
            left = 0.25f,
            top = 0.25f,
            right = 0.75f,
            bottom = 0.75f
        )
        assertEquals(0.5f, rect.widthRatio, 0.001f)
        assertEquals(0.5f, rect.heightRatio, 0.001f)

        val ndc = rect.toMedia3NdcBounds()
        assertEquals(-0.5f, ndc.left, 0.001f)
        assertEquals(0.5f, ndc.right, 0.001f)
        assertEquals(-0.5f, ndc.bottom, 0.001f)
        assertEquals(0.5f, ndc.top, 0.001f)
    }

    @Test
    fun `ScreenRecordingStore adds and deletes recording items`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        ScreenRecordingStore.initialize(context)

        val item = ScreenRecordingItem(
            id = "test_rec_01",
            title = "SilverScreen_Area_Clip_Test",
            fileUriString = "content://media/external/video/999",
            absoluteFilePath = "${context.filesDir}/non_existent_test.mp4",
            durationSeconds = 65,
            width = 720,
            height = 720,
            fileSizeBytes = 2_621_440L,
            recordedAtMillis = 1_750_000_000_000L,
            isCroppedRegion = true
        )

        assertEquals("01:05", item.formattedDuration)
        assertEquals("2.5 MB", item.formattedSize)

        ScreenRecordingStore.addRecording(item)
        assertTrue(ScreenRecordingStore.recordings.value.any { it.id == "test_rec_01" })

        ScreenRecordingStore.deleteRecording(context, "test_rec_01")
        assertTrue(ScreenRecordingStore.recordings.value.none { it.id == "test_rec_01" })
    }

    @Test
    fun `ScreenRecorderLauncherSheet toggles audio and starts full screen capture`() {
        var capturedConfig: ScreenRecordingConfig? = null

        composeRule.setContent {
            SilverScreenTheme {
                ScreenRecorderLauncherSheet(
                    isOpen = true,
                    onDismiss = {},
                    onStartProjectionCapture = { capturedConfig = it },
                    onOpenRegionSelector = {}
                )
            }
        }

        composeRule.onNodeWithTag("screen_recorder_launcher_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("record_mode_full_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("record_mode_region").assertIsDisplayed()
        composeRule.onNodeWithTag("toggle_recorder_audio_switch").performClick()
        composeRule.onNodeWithTag("start_screen_recording_button").performClick()
        composeRule.waitForIdle()

        assertEquals(ScreenRecordMode.FULL_SCREEN, capturedConfig?.mode)
        assertEquals(ScreenRecordAudioSource.MUTED, capturedConfig?.audioSource)
    }

    @Test
    fun `InteractiveRegionSelectorOverlay emits confirmed NormalizedCropRect`() {
        var confirmedRect: NormalizedCropRect? = null

        composeRule.setContent {
            SilverScreenTheme {
                InteractiveRegionSelectorOverlay(
                    isVisible = true,
                    onConfirmRegion = { confirmedRect = it },
                    onCancel = {}
                )
            }
        }

        composeRule.onNodeWithTag("interactive_region_selector_overlay").assertIsDisplayed()
        composeRule.onNodeWithTag("preset_16_9_button").performClick()
        composeRule.onNodeWithTag("confirm_region_selection_button").performClick()
        composeRule.waitForIdle()

        val rect = confirmedRect!!
        assertTrue(rect.left in 0f..0.9f)
        assertTrue(rect.right > rect.left)
        assertTrue(rect.bottom > rect.top)
    }

    @Test
    fun `FloatingScreenRecordingHud and CompletedDialog display controls`() {
        var stopped = false
        var played = false
        val item = ScreenRecordingItem(
            id = "clip_1",
            title = "Match Goal Clip",
            fileUriString = "content://media/external/video/10",
            absoluteFilePath = "/tmp/clip.mp4",
            durationSeconds = 12,
            width = 1080,
            height = 608,
            fileSizeBytes = 1_048_576L,
            recordedAtMillis = 1_750_000_000_000L,
            isCroppedRegion = true
        )

        composeRule.setContent {
            SilverScreenTheme {
                FloatingScreenRecordingHud(
                    recordingState = ScreenRecorderState.Recording(
                        durationSeconds = 12,
                        config = ScreenRecordingConfig(mode = ScreenRecordMode.REGION)
                    ),
                    onStopRecording = { stopped = true }
                )
                ScreenRecordingCompletedDialog(
                    item = item,
                    onPlayRecording = { played = true },
                    onDismiss = {}
                )
            }
        }

        composeRule.onNodeWithTag("floating_recording_hud").assertIsDisplayed()
        composeRule.onNodeWithTag("hud_stop_recording_button").performClick()
        assertTrue(stopped)

        composeRule.onNodeWithTag("recording_completed_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("watch_recording_button").performClick()
        assertTrue(played)
    }
}
