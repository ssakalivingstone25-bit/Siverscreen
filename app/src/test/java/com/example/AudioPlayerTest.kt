package com.example

import android.content.Context
import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.example.data.download.DownloadPhase
import com.example.data.download.MovieDownloadState
import com.example.model.AudioEqPreset
import com.example.model.AudioRepeatMode
import com.example.model.LocalAudioItem
import com.example.model.LocalVideoItem
import com.example.model.PublishedMovie
import com.example.model.UiState
import com.example.model.formatAudioTimeMs
import com.example.player.LocalAudioDeviceLoader
import com.example.player.LocalVideoDeviceLoader
import com.example.player.RadioAudioManager
import com.example.player.RadioPlaybackState
import com.example.ui.components.DedicatedAudioPlayerCard
import com.example.ui.components.LocalAudioMiniPlayerBar
import com.example.ui.screens.AudioPlayerScreen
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
        context.getSharedPreferences("silverscreen_audio_prefs", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
        LocalAudioDeviceLoader.clearForTests(context)
        LocalVideoDeviceLoader.clearForTests(context)
        RadioAudioManager.resetForTests()
    }

    @After
    fun tearDown() {
        RadioAudioManager.resetForTests()
        context.getSharedPreferences("silverscreen_audio_prefs", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
        LocalAudioDeviceLoader.clearForTests(context)
        LocalVideoDeviceLoader.clearForTests(context)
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
    fun `picked multiple audio tracks persist in SharedPreferences and can be removed`() {
        val uri1 = Uri.parse("content://com.android.externalstorage.documents/document/primary%3AMusic%2Ftest_song_1.mp3")
        val uri2 = Uri.parse("content://com.android.externalstorage.documents/document/primary%3AMusic%2Ftest_song_2.flac")
        val added = LocalAudioDeviceLoader.addPickedAudioUris(context, listOf(uri1, uri2))
        assertEquals(2, added.size)
        assertEquals(2, LocalAudioDeviceLoader.localAudioList.value.size)

        LocalAudioDeviceLoader.clearForTests(context = null)
        assertEquals(0, LocalAudioDeviceLoader.localAudioList.value.size)

        LocalAudioDeviceLoader.loadSavedPickedAudio(context)
        val reloaded = LocalAudioDeviceLoader.localAudioList.value
        assertEquals(2, reloaded.size)
        assertTrue(reloaded.any { it.contentUri == uri1.toString() })
        assertTrue(reloaded.any { it.contentUri == uri2.toString() })

        LocalAudioDeviceLoader.removeAudio(context, reloaded.first().id)
        assertEquals(1, LocalAudioDeviceLoader.localAudioList.value.size)
        LocalAudioDeviceLoader.loadSavedPickedAudio(context)
        assertEquals(1, LocalAudioDeviceLoader.localAudioList.value.size)
    }

    @Test
    fun `picked video files persist in SharedPreferences and compute resolution labels`() {
        val uri1 = Uri.parse("content://com.android.externalstorage.documents/document/primary%3AMovies%2Fkampala_trailer.mp4")
        val uri2 = Uri.parse("content://com.android.externalstorage.documents/document/primary%3AMovies%2Fdocumentary.mkv")
        val added = LocalVideoDeviceLoader.addPickedVideoUris(context, listOf(uri1, uri2))
        assertEquals(2, added.size)
        assertEquals(2, LocalVideoDeviceLoader.localVideoList.value.size)

        LocalVideoDeviceLoader.clearForTests(context = null)
        assertEquals(0, LocalVideoDeviceLoader.localVideoList.value.size)

        LocalVideoDeviceLoader.loadSavedPickedVideos(context)
        val reloaded = LocalVideoDeviceLoader.localVideoList.value
        assertEquals(2, reloaded.size)
        assertTrue(reloaded.any { it.contentUri == uri1.toString() })
        assertTrue(reloaded.any { it.contentUri == uri2.toString() })

        LocalVideoDeviceLoader.removeVideo(context, reloaded.first().id)
        assertEquals(1, LocalVideoDeviceLoader.localVideoList.value.size)

        val hdItem = LocalVideoItem(
            id = "v_hd",
            title = "Trailer",
            contentUri = uri1.toString(),
            durationMs = 95_000L,
            sizeBytes = 14_500_000L,
            width = 1920,
            height = 1080,
            createdAtMs = 1000L
        )
        assertEquals("1080p", hdItem.resolutionLabel)
    }

    @Test
    fun `RadioAudioManager controls EQ speed shuffle repeat and plays online audio without video surface`() {
        val movieAudio = PublishedMovie(
            id = "online_track_1",
            title = "Nile Acoustic",
            streamUrl = "https://cdn.example.com/nile_acoustic.mp3",
            vjName = "DJ Kampala",
            releaseYear = "2026"
        )
        RadioAudioManager.playOnlineAudioTrack(context, movieAudio)

        val active = RadioAudioManager.state.value.activeLocalAudio
        assertNotNull(active)
        assertEquals("Nile Acoustic", active?.title)
        assertEquals("DJ Kampala", active?.artist)
        assertEquals("2026", active?.album)

        assertEquals(AudioRepeatMode.OFF, RadioAudioManager.state.value.repeatMode)
        RadioAudioManager.cycleRepeatMode()
        assertEquals(AudioRepeatMode.ALL, RadioAudioManager.state.value.repeatMode)
        RadioAudioManager.cycleRepeatMode()
        assertEquals(AudioRepeatMode.ONE, RadioAudioManager.state.value.repeatMode)
        assertTrue(RadioAudioManager.state.value.isRepeatOne)
        RadioAudioManager.cycleRepeatMode()
        assertEquals(AudioRepeatMode.OFF, RadioAudioManager.state.value.repeatMode)

        assertFalse(RadioAudioManager.state.value.isShuffleEnabled)
        RadioAudioManager.toggleShuffle()
        assertTrue(RadioAudioManager.state.value.isShuffleEnabled)

        assertEquals(1.0f, RadioAudioManager.state.value.playbackSpeed, 0.01f)
        RadioAudioManager.cyclePlaybackSpeed()
        assertEquals(1.25f, RadioAudioManager.state.value.playbackSpeed, 0.01f)

        assertEquals(AudioEqPreset.FLAT, RadioAudioManager.state.value.eqPreset)
        RadioAudioManager.selectEqPreset(AudioEqPreset.AFROBEAT)
        assertEquals(AudioEqPreset.AFROBEAT, RadioAudioManager.state.value.eqPreset)
    }

    @Test
    fun `Favorites Downloads strictly separates Audio Player and Video Player with video picker`() {
        val pickedVideoUri = Uri.parse("content://com.android.externalstorage.documents/document/primary%3AMovies%2Flocal_film.mp4")
        LocalVideoDeviceLoader.addPickedVideoUri(context, pickedVideoUri)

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
        var pickedVideoOpenedCount = 0
        var fullAudioPlayerOpenedCount = 0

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
                    onPlayPickedVideo = { pickedVideoOpenedCount++ },
                    onOpenFullAudioPlayer = { fullAudioPlayerOpenedCount++ },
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

        // Screen recording UI and old blended "All" tab must not exist
        composeRule.onNodeWithTag("filter_downloads_all").assertDoesNotExist()
        composeRule.onNodeWithTag("filter_downloads_recordings").assertDoesNotExist()
        composeRule.onNodeWithTag("record_new_clip_button").assertDoesNotExist()

        // Separated Audio Player & Video Player tabs
        composeRule.onNodeWithTag("filter_downloads_audio").assertIsDisplayed()
        composeRule.onNodeWithTag("filter_downloads_movies").assertIsDisplayed()

        // Default Audio Player tab shows audio items only & opens dedicated Audio Player
        composeRule.onNodeWithText("Offline Audio Player").assertIsDisplayed()
        composeRule.onNodeWithTag("pick_device_audio_button").assertIsDisplayed()
        composeRule.onNodeWithText("Acoustic Uganda Session").assertIsDisplayed()
        composeRule.onNodeWithText("Kampala Action Blockbuster").assertDoesNotExist()

        composeRule.onNodeWithTag("play_download_aud_1").performClick()
        composeRule.waitForIdle()
        assertEquals(0, videoPlayerOpenedCount)
        assertEquals(0, pickedVideoOpenedCount)
        assertEquals(1, fullAudioPlayerOpenedCount)

        // Switch to Video Player tab -> shows Pick Video, picked local videos, and offline video downloads
        composeRule.onNodeWithTag("filter_downloads_movies").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("pick_device_video_button").assertIsDisplayed()
        composeRule.onNodeWithText("Device & Offline Video Player").assertIsDisplayed()
        composeRule.onNodeWithText("Acoustic Uganda Session").assertDoesNotExist()
        composeRule.onNodeWithTag("downloads_lazy_column")
            .performScrollToNode(hasText("Kampala Action Blockbuster"))
        composeRule.onNodeWithText("Kampala Action Blockbuster").assertIsDisplayed()
    }

    @Test
    @Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
    fun `AudioPlayerScreen renders full studio deck with EQ presets speed shuffle repeat and queue`() {
        val sampleTrack = LocalAudioItem(
            id = "picked_studio_1",
            title = "Entebbe Midnight Groove",
            artist = "Lake Collective",
            album = "Pearl Sessions",
            bitrateKbps = 320,
            contentUri = "file:///storage/entebbe.mp3",
            durationMs = 210_000L,
            sizeBytes = 6_400_000L,
            createdAtMs = 1000L,
            sourceLabel = "Device Audio"
        )
        LocalAudioDeviceLoader.addPickedAudioUri(context, Uri.parse(sampleTrack.contentUri))
        RadioAudioManager.playOrToggleLocalAudio(context, sampleTrack, listOf(sampleTrack))

        composeRule.setContent {
            SilverScreenTheme {
                AudioPlayerScreen(onBack = {})
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("full_audio_player_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("audio_player_title").assertIsDisplayed()
        composeRule.onNodeWithText("Entebbe Midnight Groove").assertIsDisplayed()
        composeRule.onNodeWithText("320 kbps").assertIsDisplayed()
        composeRule.onNodeWithTag("full_audio_seek_slider").assertIsDisplayed()
        composeRule.onNodeWithTag("full_audio_play_pause_button").assertIsDisplayed()
        composeRule.onNodeWithTag("full_audio_shuffle_button").performClick()
        composeRule.onNodeWithTag("full_audio_repeat_button").performClick()
        composeRule.onNodeWithTag("audio_player_speed_chip").performClick()
        composeRule.waitForIdle()

        assertTrue(RadioAudioManager.state.value.isShuffleEnabled)
        assertEquals(AudioRepeatMode.ALL, RadioAudioManager.state.value.repeatMode)
        assertEquals(1.25f, RadioAudioManager.state.value.playbackSpeed, 0.01f)

        // Open SoundLab Equalizer ModalBottomSheet & pick Afrobeat preset
        composeRule.onNodeWithTag("audio_player_eq_toggle_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("eq_preset_afrobeat").performScrollTo().assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals(AudioEqPreset.AFROBEAT, RadioAudioManager.state.value.eqPreset)
        composeRule.onNodeWithText("Done").performClick()
        composeRule.waitForIdle()

        // Open Queue ModalBottomSheet
        composeRule.onNodeWithTag("audio_player_queue_toggle_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("audio_queue_add_button").assertIsDisplayed()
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
        var openFullCount = 0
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
                    onOpenFullPlayer = { openFullCount++ },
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

        composeRule.onNodeWithTag("audio_player_expand_button").performClick()
        composeRule.onNodeWithTag("active_bar_toggle_play").performClick()
        composeRule.onNodeWithTag("audio_player_forward_10s_button").performClick()
        composeRule.onNodeWithTag("audio_player_rewind_10s_button").performClick()
        composeRule.onNodeWithTag("audio_player_next_button").performClick()
        composeRule.onNodeWithTag("audio_player_previous_button").performClick()
        composeRule.onNodeWithTag("audio_player_stop_button").performClick()
        composeRule.waitForIdle()

        assertEquals(1, openFullCount)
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
