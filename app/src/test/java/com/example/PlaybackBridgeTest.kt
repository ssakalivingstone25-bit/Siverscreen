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

    @Test
    fun `audio player registers MediaSession skip seek metadata and disables video PiP`() {
        var prevClicks = 0
        var nextClicks = 0
        var seekTarget = -1L

        ActivePlaybackBridge.registerPlayer(
            title = "Kampala Nights",
            subtitle = "SilverScreen DJ • SilverScreen Audio",
            streamUrl = "content://media/external/audio/101",
            artworkUri = "content://media/external/audio/101",
            isPlaying = true,
            isLive = false,
            isAudioPlayer = true,
            backgroundPlayEnabled = true,
            positionProvider = { 42_000L },
            durationProvider = { 215_000L },
            playbackSpeedProvider = { 1.15f },
            onTogglePlayPause = {},
            onSkipPrevious = { prevClicks++ },
            onSkipNext = { nextClicks++ },
            onSeekTo = { seekTarget = it },
            onSecondaryAction = {},
            onStopPlayback = {}
        )

        assertTrue(ActivePlaybackBridge.isAudioPlayer)
        assertFalse(ActivePlaybackBridge.shouldAutoEnterPip())
        assertTrue(ActivePlaybackBridge.shouldKeepPlayingInBackground())
        assertTrue(ActivePlaybackBridge.hasSkipControls())
        assertTrue(ActivePlaybackBridge.canSeek())
        assertEquals(42_000L, ActivePlaybackBridge.currentPositionMs())
        assertEquals(215_000L, ActivePlaybackBridge.currentDurationMs())
        assertEquals(1.15f, ActivePlaybackBridge.currentPlaybackSpeed(), 0.001f)

        ActivePlaybackBridge.triggerSkipPrevious()
        ActivePlaybackBridge.triggerSkipNext()
        ActivePlaybackBridge.triggerSeekTo(98_500L)
        assertEquals(1, prevClicks)
        assertEquals(1, nextClicks)
        assertEquals(98_500L, seekTarget)
    }

    @Test
    fun `extractAudioUrisFromIntent supports single data and multi-select clipData`() {
        val singleUri = android.net.Uri.parse("content://music.provider/track_1.mp3")
        val secondUri = android.net.Uri.parse("content://music.provider/track_2.flac")
        val singleIntent = android.content.Intent().apply { data = singleUri }
        assertEquals(listOf(singleUri), com.example.ui.screens.extractAudioUrisFromIntent(singleIntent))

        val multiIntent = android.content.Intent().apply {
            clipData = android.content.ClipData.newRawUri("audio", singleUri).apply {
                addItem(android.content.ClipData.Item(secondUri))
            }
        }
        assertEquals(listOf(singleUri, secondUri), com.example.ui.screens.extractAudioUrisFromIntent(multiIntent))
        assertTrue(com.example.ui.screens.extractAudioUrisFromIntent(null).isEmpty())
    }
}
