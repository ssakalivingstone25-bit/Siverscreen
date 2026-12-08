package com.example

import com.example.data.repository.FirestoreErrorHandler
import com.example.model.CameraBoothCaptureMode
import com.example.model.CameraBoothFilter
import com.example.model.CameraEmojiLens
import com.example.model.LiveQualityPreset
import com.example.model.LiveSession
import com.example.model.LiveSessionFormat
import com.example.model.LiveSessionStatus
import com.example.model.LocalStudioRecording
import com.google.firebase.firestore.FirebaseFirestoreException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CameraBoothModelsTest {
    @Test
    fun `2025 camera filters produce valid 4x5 Android and 4x4 GL color matrices`() {
        CameraBoothFilter.entries.forEach { filter ->
            val matrix20 = filter.buildColorMatrixArray(0.85f)
            assertEquals("Filter ${filter.id} should return 20 floats", 20, matrix20.size)

            val gl16 = filter.buildGlMatrix4x4(0.85f)
            assertEquals("Filter ${filter.id} GL matrix should return 16 floats", 16, gl16.size)
            assertEquals(1f, gl16[15], 0.001f)
        }
    }

    @Test
    fun `natural filter and zero intensity yield exact identity matrix`() {
        val natural = CameraBoothFilter.NATURAL.buildColorMatrixArray(1f)
        val zeroed = CameraBoothFilter.TEAL_ORANGE.buildColorMatrixArray(0f)
        assertEquals(natural.toList(), zeroed.toList())
        assertEquals(1f, natural[0], 0.0001f)
        assertEquals(1f, natural[6], 0.0001f)
        assertEquals(1f, natural[12], 0.0001f)
        assertEquals(1f, natural[18], 0.0001f)
    }

    @Test
    fun `emoji AR lenses include face-tracked options with real unicode emojis`() {
        val tracked = CameraEmojiLens.entries.filter { it.needsFaceTracking }
        assertTrue(tracked.size >= 6)
        tracked.forEach { lens ->
            assertFalse(lens.iconEmoji.isBlank())
            assertFalse(lens.label.isBlank())
        }
    }

    @Test
    fun `live studio capture modes and MP4 recording duration formatting behave accurately`() {
        assertEquals(15L, CameraBoothCaptureMode.REEL_15S.maxDurationSeconds)
        assertEquals(60L, CameraBoothCaptureMode.STUDIO_60S.maxDurationSeconds)
        assertEquals(null, CameraBoothCaptureMode.CONTINUOUS.maxDurationSeconds)

        val clip = LocalStudioRecording(
            id = "v1",
            title = "Evening Podcast",
            contentUri = "content://media/external/video/1",
            durationMs = 65_000L,
            sizeBytes = 4_500_000L,
            qualityLabel = "1080p FHD",
            createdAtMs = 1L,
            filterName = "Luxe 2025"
        )
        assertEquals("01:05", clip.formattedDuration)
    }

    @Test
    fun `LiveSession payload sanitizes URLs and includes all schema fields`() {
        val session = LiveSession(
            id = "stage_1",
            hostId = "uid_123",
            hostName = "Host Name",
            hostPhotoUrl = "https://lh3.googleusercontent.com/avatar.jpg",
            title = "Cinema Roundtable",
            description = "Live breakdown",
            format = LiveSessionFormat.ROUNDTABLE,
            qualityPreset = LiveQualityPreset.FHD_1080P,
            streamUrl = "http://insecure.example.com/live.m3u8",
            replayUrl = "https://cdn.example.com/replay.mp4",
            status = LiveSessionStatus.LIVE,
            isPublic = true
        )
        val payload = session.toFirestoreCreatePayload()
        assertEquals("", payload["streamUrl"])
        assertEquals("https://cdn.example.com/replay.mp4", payload["replayUrl"])
        assertTrue(payload.containsKey("createdAt"))
        assertTrue(payload.containsKey("updatedAt"))
    }

    @Test
    fun `FirestoreErrorHandler returns user-friendly message without raw JSON`() {
        val fsErr = FirebaseFirestoreException(
            "PERMISSION_DENIED: Missing or insufficient permissions.",
            FirebaseFirestoreException.Code.PERMISSION_DENIED
        )
        val friendly = FirestoreErrorHandler.toUserFriendlyMessage(fsErr, "create Live Stage session")
        assertFalse(friendly.contains("{"))
        assertFalse(friendly.contains("authInfo"))
        assertTrue(friendly.contains("sign in", ignoreCase = true))
    }
}
