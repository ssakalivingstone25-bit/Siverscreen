package com.example

import android.graphics.Rect
import com.example.player.ActivePlaybackBridge
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PlaybackBridgeTest {

    @After
    fun tearDown() {
        ActivePlaybackBridge.onPipParamsDirty = null
        ActivePlaybackBridge.unregisterPlayer()
    }

    @Test
    fun `tracks PiP and background play readiness accurately across lifecycle`() {
        var toggledCount = 0
        var secondaryCount = 0
        var stoppedCount = 0
        var dirtySignals = 0

        ActivePlaybackBridge.onPipParamsDirty = { dirtySignals++ }
        ActivePlaybackBridge.registerPlayer(
            title = "Arsenal vs Real Madrid",
            subtitle = "Champions League",
            isPlaying = true,
            isLive = true,
            backgroundPlayEnabled = true,
            onTogglePlayPause = { toggledCount++ },
            onSecondaryAction = { secondaryCount++ },
            onStopPlayback = { stoppedCount++ }
        )

        assertTrue(ActivePlaybackBridge.isPlayerActive)
        assertTrue(ActivePlaybackBridge.shouldAutoEnterPip())
        assertTrue(ActivePlaybackBridge.shouldKeepPlayingInBackground())
        assertTrue(dirtySignals >= 1)

        val bounds = Rect(0, 120, 1080, 728)
        ActivePlaybackBridge.updateBounds(bounds)
        assertEquals(bounds, ActivePlaybackBridge.videoBoundsRect)

        ActivePlaybackBridge.triggerTogglePlayPause()
        ActivePlaybackBridge.triggerSecondaryAction()
        assertEquals(1, toggledCount)
        assertEquals(1, secondaryCount)

        ActivePlaybackBridge.updateState(isPlaying = true, backgroundPlayEnabled = false)
        assertTrue(ActivePlaybackBridge.shouldAutoEnterPip())
        assertFalse(ActivePlaybackBridge.shouldKeepPlayingInBackground())

        ActivePlaybackBridge.updateState(isPlaying = false, backgroundPlayEnabled = true)
        assertFalse(ActivePlaybackBridge.shouldAutoEnterPip())
        assertFalse(ActivePlaybackBridge.shouldKeepPlayingInBackground())

        ActivePlaybackBridge.triggerStopPlayback()
        assertEquals(1, stoppedCount)

        ActivePlaybackBridge.unregisterPlayer()
        assertFalse(ActivePlaybackBridge.isPlayerActive)
        assertFalse(ActivePlaybackBridge.shouldAutoEnterPip())
        assertNull(ActivePlaybackBridge.videoBoundsRect)
    }
}
