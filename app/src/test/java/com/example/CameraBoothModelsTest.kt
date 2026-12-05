package com.example

import com.example.model.CameraBoothCaptureMode
import com.example.model.CameraBoothFilter
import com.example.model.CameraEmojiLens
import com.example.model.LocalStudioRecording
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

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
    fun `booth capture modes and photo formatting behave accurately`() {
        assertEquals(null, CameraBoothCaptureMode.PHOTO.maxDurationSeconds)
        assertEquals(15L, CameraBoothCaptureMode.REEL_15S.maxDurationSeconds)
        assertEquals(60L, CameraBoothCaptureMode.STUDIO_60S.maxDurationSeconds)

        val photo = LocalStudioRecording(
            id = "p1",
            title = "Luxe Snap",
            contentUri = "content://media/external/images/1",
            durationMs = 0L,
            sizeBytes = 256_000L,
            qualityLabel = "Luxe 2025 HD",
            createdAtMs = 1L,
            isPhoto = true,
            filterName = "Luxe 2025"
        )
        assertEquals("HD Photo", photo.formattedDuration)
    }
}
