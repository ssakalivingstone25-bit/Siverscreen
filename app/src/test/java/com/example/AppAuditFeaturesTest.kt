package com.example

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.model.LiveQualityPreset
import com.example.model.LiveSession
import com.example.model.LiveSessionFormat
import com.example.model.LiveSessionStatus
import com.example.model.LocalStudioRecording
import com.example.ui.screens.LiveSessionRoomScreen
import com.example.ui.screens.LiveSessionsDiscoverContent
import com.example.ui.theme.SilverScreenTheme
import com.example.ui.viewmodel.ActiveLiveStageUiState
import com.example.ui.viewmodel.LiveSessionsLobbyUiState
import com.example.util.MediaShareHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp")
class AppAuditFeaturesTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `MediaShareHelper converts file URIs into FileProvider content URIs and preserves content URIs`() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        val contentUri = "content://media/external/video/media/42"
        val resolvedContent = MediaShareHelper.resolveShareableUri(context, contentUri)
        assertEquals(Uri.parse(contentUri), resolvedContent)

        val videoDir = File(context.filesDir, "studio_takes").apply { mkdirs() }
        val videoFile = File(videoDir, "SilverScreen_Live_Test.mp4").apply {
            writeBytes(byteArrayOf(1, 2, 3, 4))
        }
        try {
            val resolvedFileUri = MediaShareHelper.resolveShareableUri(
                context,
                Uri.fromFile(videoFile).toString()
            )
            assertNotNull(resolvedFileUri)
            assertEquals("content", resolvedFileUri?.scheme)
            assertEquals("${context.packageName}.fileprovider", resolvedFileUri?.authority)

            val intent = MediaShareHelper.buildShareIntent(
                context = context,
                title = "Live Broadcast Clip",
                rawUriString = Uri.fromFile(videoFile).toString(),
                isPhoto = false
            )
            assertNotNull(intent)
            assertEquals(Intent.ACTION_SEND, intent?.action)
            assertEquals("video/mp4", intent?.type)
            assertTrue((intent?.flags ?: 0) and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
        } finally {
            videoFile.delete()
        }

        assertNull(MediaShareHelper.resolveShareableUri(context, "file:///does/not/exist.mp4"))
        assertNull(MediaShareHelper.resolveShareableUri(context, ""))
    }

    @Test
    fun `LiveSessionRoomScreen plays studio video takes and excludes photo capture UI`() {
        val session = LiveSession(
            id = "sess_1",
            title = "Kampala Late Night Podcast",
            hostId = "host_1",
            hostName = "DJ Mark",
            format = LiveSessionFormat.HD_VIDEO_CAST,
            status = LiveSessionStatus.LIVE,
            qualityPreset = LiveQualityPreset.FHD_1080P
        )
        val videoTake = LocalStudioRecording(
            id = "video_1",
            title = "Stage Clip",
            contentUri = "content://media/external/video/88",
            durationMs = 15_000L,
            sizeBytes = 2_400_000L,
            qualityLabel = "1080p FHD",
            createdAtMs = 1_750_000_000_100L
        )

        val playedIds = mutableListOf<String>()
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        org.robolectric.Shadows.shadowOf(app).grantPermissions(
            android.Manifest.permission.CAMERA,
            android.Manifest.permission.RECORD_AUDIO
        )

        composeRule.setContent {
            SilverScreenTheme {
                LiveSessionRoomScreen(
                    stageState = ActiveLiveStageUiState(
                        session = session,
                        currentUserId = "host_1",
                        isHost = true,
                        canBroadcastOnStage = true,
                        isCameraOn = true,
                        localTakes = listOf(videoTake)
                    ),
                    onMinimize = {},
                    onLeaveOrEnd = {},
                    onToggleMute = {},
                    onSetCameraEnabled = {},
                    onBindCameraPreview = { _, _, _ -> },
                    onFlipCamera = { _, _ -> },
                    onToggleTorch = {},
                    onToggleHdRecording = {},
                    onToggleRaiseHand = {},
                    onPromoteToCoHost = {},
                    onMoveToAudience = {},
                    onToggleMuteParticipant = {},
                    onSelectAgendaChapter = {},
                    onGoLiveFromScheduled = {},
                    onSendLoungeMessage = { _, _ -> },
                    onCheerLoungeMessage = {},
                    onPlayLocalTake = { playedIds += it.id },
                    onPromptSignIn = {}
                )
            }
        }

        // Photo snap dock button must not exist; FX Filters, zoom HUD, capture mode, and Stage Live Lounge copy must appear
        composeRule.onNodeWithTag("dock_snap_photo_button").assertDoesNotExist()
        composeRule.onNodeWithTag("dock_booth_fx_button").assertIsDisplayed()
        composeRule.onNodeWithTag("studio_zoom_1x").assertIsDisplayed()
        composeRule.onNodeWithTag("studio_capture_mode_pill").assertIsDisplayed()
        composeRule.onNodeWithText("STAGE LIVE LOUNGE").assertIsDisplayed()

        composeRule.onNodeWithTag("room_tab_agenda").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("room_share_take_video_1").assertIsDisplayed()
        composeRule.onNodeWithText("Stage Clip").performClick()
        composeRule.waitForIdle()
        assertEquals(listOf("video_1"), playedIds)
    }

    @Test
    fun `LiveSessionsDiscoverContent displays Studio Quick Launch formats and shareable takes without CameraBooth`() {
        val launchedFormats = mutableListOf<LiveSessionFormat?>()
        val videoTake = LocalStudioRecording(
            id = "video_1",
            title = "Saved Broadcast",
            contentUri = "content://media/external/video/88",
            durationMs = 20_000L,
            sizeBytes = 3_100_000L,
            qualityLabel = "1080p FHD",
            createdAtMs = 1_750_000_000_100L
        )
        composeRule.setContent {
            SilverScreenTheme {
                LiveSessionsDiscoverContent(
                    lobbyState = LiveSessionsLobbyUiState(
                        isSignedIn = true,
                        localTakes = listOf(videoTake)
                    ),
                    currentUserId = "user_1",
                    activeSessionId = null,
                    onSelectFormatFilter = {},
                    onOpenStartSessionSheet = { launchedFormats += it },
                    onEnterSession = {},
                    onDeleteSession = {},
                    onPlayLocalTake = {}
                )
            }
        }

        composeRule.onNodeWithTag("live_stage_go_live_button").assertIsDisplayed()
        composeRule.onNodeWithTag("live_stage_open_camerabooth_button").assertDoesNotExist()
        composeRule.onNodeWithTag("studio_quick_launch_hd_video_cast").performClick()
        composeRule.waitForIdle()
        assertEquals(listOf<LiveSessionFormat?>(LiveSessionFormat.HD_VIDEO_CAST), launchedFormats)
        composeRule.onNodeWithTag("share_take_video_1").assertIsDisplayed()
    }
}
