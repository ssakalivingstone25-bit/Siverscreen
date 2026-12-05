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
import com.example.ui.theme.SilverScreenTheme
import com.example.ui.viewmodel.ActiveLiveStageUiState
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

        val contentUri = "content://media/external/images/media/42"
        val resolvedContent = MediaShareHelper.resolveShareableUri(context, contentUri)
        assertEquals(Uri.parse(contentUri), resolvedContent)

        val photoDir = File(context.filesDir, "booth_photos").apply { mkdirs() }
        val photoFile = File(photoDir, "SilverScreen_Booth_Test.jpg").apply {
            writeBytes(byteArrayOf(1, 2, 3, 4))
        }
        try {
            val resolvedFileUri = MediaShareHelper.resolveShareableUri(
                context,
                Uri.fromFile(photoFile).toString()
            )
            assertNotNull(resolvedFileUri)
            assertEquals("content", resolvedFileUri?.scheme)
            assertEquals("${context.packageName}.fileprovider", resolvedFileUri?.authority)

            val intent = MediaShareHelper.buildShareIntent(
                context = context,
                title = "Luxe Snap",
                rawUriString = Uri.fromFile(photoFile).toString(),
                isPhoto = true
            )
            assertNotNull(intent)
            assertEquals(Intent.ACTION_SEND, intent?.action)
            assertEquals("image/jpeg", intent?.type)
            assertTrue((intent?.flags ?: 0) and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
        } finally {
            photoFile.delete()
        }

        assertNull(MediaShareHelper.resolveShareableUri(context, "file:///does/not/exist.jpg"))
        assertNull(MediaShareHelper.resolveShareableUri(context, ""))
    }

    @Test
    fun `LiveSessionRoomScreen opens photo preview sheet instead of video player when tapping captured booth photo`() {
        val session = LiveSession(
            id = "sess_1",
            title = "Kampala Late Night Booth",
            hostId = "host_1",
            hostName = "DJ Mark",
            format = LiveSessionFormat.HD_VIDEO_CAST,
            status = LiveSessionStatus.LIVE,
            qualityPreset = LiveQualityPreset.FHD_1080P
        )
        val photoTake = LocalStudioRecording(
            id = "photo_1",
            title = "Sunset Booth Snap",
            contentUri = "content://media/external/images/99",
            durationMs = 0L,
            sizeBytes = 128_000L,
            qualityLabel = "Sunset HD",
            createdAtMs = 1_750_000_000_000L,
            isPhoto = true,
            filterName = "Sunset"
        )
        val videoTake = LocalStudioRecording(
            id = "video_1",
            title = "Stage Clip",
            contentUri = "content://media/external/video/88",
            durationMs = 15_000L,
            sizeBytes = 2_400_000L,
            qualityLabel = "HD MP4",
            createdAtMs = 1_750_000_000_100L,
            isPhoto = false
        )

        val playedIds = mutableListOf<String>()

        composeRule.setContent {
            SilverScreenTheme {
                LiveSessionRoomScreen(
                    stageState = ActiveLiveStageUiState(
                        session = session,
                        currentUserId = "host_1",
                        isHost = true,
                        localTakes = listOf(photoTake, videoTake)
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

        composeRule.onNodeWithTag("room_tab_agenda").performClick()
        composeRule.waitForIdle()

        // Clicking video recording should invoke video player callback
        composeRule.onNodeWithText("Stage Clip").performClick()
        composeRule.waitForIdle()
        assertEquals(listOf("video_1"), playedIds)

        // Clicking photo should show shareable photo sheet and never trigger video player callback
        composeRule.onNodeWithText("Sunset Booth Snap").performClick()
        composeRule.waitForIdle()
        assertEquals(listOf("video_1"), playedIds)
        composeRule.onNodeWithTag("room_share_photo_button").assertIsDisplayed()
    }
}
