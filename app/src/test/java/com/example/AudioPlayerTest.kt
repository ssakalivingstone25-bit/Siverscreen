package com.example

import android.content.Context
import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.data.download.DownloadPhase
import com.example.data.download.MovieDownloadState
import com.example.model.LocalAudioItem
import com.example.model.UiState
import com.example.model.formatAudioTimeMs
import com.example.player.LocalAudioDeviceLoader
import com.example.player.RadioAudioManager
import com.example.player.RadioPlaybackState
import com.example.ui.components.DedicatedAudioPlayerCard
import com.example.ui.components.LocalAudioMiniPlayerBar
import com.example.ui.screens.FavoritesScreen
import com.example.ui.theme.SilverScreenTheme
import com.example.ui.viewmodel.FavoritesUiModel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AudioPlayerTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        LocalAudioDeviceLoader.clearForTests(context)
        RadioAudioManager.stop()
    }

    @After
    fun tearDown() {
        RadioAudioManager.stop()
        LocalAudioDeviceLoader.clearForTests(context)
    }

    @Test
    fun `isAudioMediaUri detects audio tracks and excludes video files`() {
        assertTrue(RadioAudioManager.isAudioMediaUri("file:///storage/emulated/0/Music/kampala_mix.mp3"))
        assertTrue(RadioAudioManager.isAudioMediaUri("https://cdn.example.com/song.m4a?token=abc"))
        assertTrue(RadioAudioManager.isAudioMediaUri("https://discovery.audius.co/v1/tracks/123/stream"))
        assertTrue(RadioAudioManager.isAudioMediaUri("/data/user/0/com.example/files/track.ogg"))
        assertTrue(RadioAudioManager.isAudioMediaUri("content://media/external/audio/track.flac"))

        assertFalse(RadioAudioManager.isAudioMediaUri("file:///storage/emulated/0/Movies/vj_action.mp4"))
        assertFalse(RadioAudioManager.isAudioMediaUri("https://cdn.example.com/live/stream.m3u8"))
        assertFalse(RadioAudioManager.isAudioMediaUri("https://cdn.example.com/film.mkv"))
        assertFalse(RadioAudioManager.isAudioMediaUri(""))
    }

    @Test
    fun `formatAudioTimeMs formats seconds minutes and hours cleanly`() {
        assertEquals("00:00", formatAudioTimeMs(0L))
        assertEquals("03:45", formatAudioTimeMs(225_000L))
        assertEquals("1:02:05", formatAudioTimeMs(3_725_000L))
    }

    @Test
    fun `picked audio persists in SharedPreferences and can be removed`() {
        val uri = Uri.parse("content://com.android.externalstorage.documents/document/primary%3AMusic%2Ftest_song.mp3")
        val added = LocalAudioDeviceLoader.addPickedAudioUri(context, uri)
        assertNotNull(added)
        assertEquals(1, LocalAudioDeviceLoader.localAudioList.value.size)

        // Reset in-memory list and reload from persisted SharedPreferences
        LocalAudioDeviceLoader.clearForTests(context = null)
        assertEquals(0, LocalAudioDeviceLoader.localAudioList.value.size)

        LocalAudioDeviceLoader.loadSavedPickedAudio(context)
        val reloaded = LocalAudioDeviceLoader.localAudioList.value
        assertEquals(1, reloaded.size)
        assertEquals(uri.toString(), reloaded.first().contentUri)

        LocalAudioDeviceLoader.removeAudio(context, reloaded.first().id)
        assertEquals(0, LocalAudioDeviceLoader.localAudioList.value.size)
        LocalAudioDeviceLoader.loadSavedPickedAudio(context)
        assertEquals(0, LocalAudioDeviceLoader.localAudioList.value.size)
    }

    @Test
    fun `Favorites Downloads separates audio player from video movies and has zero screen recorder UI`() {
        val videoDl = MovieDownloadState(
            movieId = "vid_1",
            title = "Kampala Action Blockbuster",
            streamUrl = "https://cdn.example.com/action.mp4",
            localUri = "file:///storage/action.mp4",
            phase = DownloadPhase.COMPLETED
        )
        val audioDl = MovieDownloadState(
            movieId = "aud_1",
            title = "Acoustic Uganda Session",
            streamUrl = "https://cdn.example.com/acoustic.mp3",
            localUri = "file:///storage/acoustic.mp3",
            phase = DownloadPhase.COMPLETED
        )

        var videoPlayerOpenedCount = 0

        composeRule.setContent {
            SilverScreenTheme {
                FavoritesScreen(
                    uiState = UiState.Success(FavoritesUiModel(favorites = emptyList(), ratingStatsByMovieId = emptyMap())),
                    isSignedIn = true,
                    downloads = mapOf(videoDl.movieId to videoDl, audioDl.movieId to audioDl),
                    onSignInClick = {},
                    onOpenMovieDetail = {},
                    onWatchMovie = {},
                    onDownloadMovie = {},
                    onPlayDownloadedMovie = { dl ->
                        if (!RadioAudioManager.isAudioMediaUri(dl.localUri ?: dl.streamUrl)) {
                            videoPlayerOpenedCount++
                        }
                    },
                    onRemoveDownload = {},
                    onRemoveFavorite = {},
                    onExploreClick = {}
                )
            }
        }
        composeRule.waitForIdle()

        // Switch to Downloads tab
        composeRule.onNodeWithTag("tab_downloads").performClick()
        composeRule.waitForIdle()

        // Screen recording UI must not exist
        composeRule.onNodeWithTag("filter_downloads_recordings").assertDoesNotExist()
        composeRule.onNodeWithTag("record_new_clip_button").assertDoesNotExist()

        // Separated Audio Player & Video Movies filters and headers must exist
        composeRule.onNodeWithTag("filter_downloads_audio").assertIsDisplayed()
        composeRule.onNodeWithTag("filter_downloads_movies").assertIsDisplayed()
        composeRule.onNodeWithText("Offline Audio Player").assertIsDisplayed()
        composeRule.onNodeWithTag("pick_device_audio_button").assertIsDisplayed()

        // Filter Audio Player: shows audio download, hides video movie
        composeRule.onNodeWithTag("filter_downloads_audio").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Acoustic Uganda Session").assertIsDisplayed()
        composeRule.onNodeWithText("Kampala Action Blockbuster").assertDoesNotExist()

        // Playing the audio download must NOT invoke the video player
        composeRule.onNodeWithTag("play_download_aud_1").performClick()
        composeRule.waitForIdle()
        assertEquals(0, videoPlayerOpenedCount)
    }

    @Test
    fun `DedicatedAudioPlayerCard exposes real seekbar and transport controls`() {
        val sampleTrack = LocalAudioItem(
            id = "picked_sample",
            title = "Gulu Sunset Beat",
            artist = "Northern Strings",
            contentUri = "file:///storage/gulu.mp3",
            durationMs = 180_000L,
            sizeBytes = 4_200_000L,
            createdAtMs = 1000L,
            sourceLabel = "Picked Track"
        )
        var toggleCount = 0
        var stopCount = 0
        var nextCount = 0
        var prevCount = 0
        var seekDelta = 0L

        composeRule.setContent {
            SilverScreenTheme {
                DedicatedAudioPlayerCard(
                    playbackState = RadioPlaybackState(
                        activeLocalAudio = sampleTrack,
                        isPlaying = true,
                        positionMs = 45_000L,
                        durationMs = 180_000L
                    ),
                    hasQueueNavigation = true,
                    onTogglePlayPause = { toggleCount++ },
                    onSeekTo = {},
                    onSeekBy = { seekDelta += it },
                    onPrevious = { prevCount++ },
                    onNext = { nextCount++ },
                    onToggleRepeat = {},
                    onToggleMute = {},
                    onStop = { stopCount++ }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("dedicated_audio_player_card").assertIsDisplayed()
        composeRule.onNodeWithText("Gulu Sunset Beat").assertIsDisplayed()
        composeRule.onNodeWithText("00:45").assertIsDisplayed()
        composeRule.onNodeWithText("03:00").assertIsDisplayed()
        composeRule.onNodeWithTag("audio_player_seek_slider").assertIsDisplayed()

        composeRule.onNodeWithTag("active_bar_toggle_play").performClick()
        composeRule.onNodeWithTag("audio_player_forward_10s_button").performClick()
        composeRule.onNodeWithTag("audio_player_rewind_10s_button").performClick()
        composeRule.onNodeWithTag("audio_player_next_button").performClick()
        composeRule.onNodeWithTag("audio_player_previous_button").performClick()
        composeRule.onNodeWithTag("audio_player_stop_button").performClick()
        composeRule.waitForIdle()

        assertEquals(1, toggleCount)
        assertEquals(0L, seekDelta) // +10s and -10s
        assertEquals(1, nextCount)
        assertEquals(1, prevCount)
        assertEquals(1, stopCount)
    }

    @Test
    fun `LocalAudioMiniPlayerBar renders track progress and controls`() {
        val sampleTrack = LocalAudioItem(
            id = "picked_mini",
            title = "Mbale Jazz Loop",
            artist = "Local Device",
            contentUri = "file:///storage/mbale.mp3",
            durationMs = 120_000L,
            sizeBytes = 2_000_000L,
            createdAtMs = 1000L
        )
        var opened = false
        composeRule.setContent {
            SilverScreenTheme {
                LocalAudioMiniPlayerBar(
                    playbackState = RadioPlaybackState(
                        activeLocalAudio = sampleTrack,
                        isPlaying = true,
                        positionMs = 30_000L,
                        durationMs = 120_000L
                    ),
                    onOpenAudioPlayer = { opened = true },
                    onTogglePlayPause = {},
                    onNext = {},
                    onStop = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("local_audio_mini_player").assertIsDisplayed()
        composeRule.onNodeWithText("Mbale Jazz Loop").assertIsDisplayed()
        composeRule.onNodeWithText("00:30 / 02:00 • Offline Audio").assertIsDisplayed()
        composeRule.onNodeWithTag("local_audio_mini_info").performClick()
        composeRule.waitForIdle()
        assertTrue(opened)
        assertNull(RadioAudioManager.state.value.activeLocalAudio)
    }
}
