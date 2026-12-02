package com.example

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.example.data.download.DownloadPhase
import com.example.data.download.MovieDownloadState
import com.example.data.remote.R2BucketObject
import com.example.data.remote.StreamUrlValidator
import com.example.data.repository.AudiusRepository
import com.example.model.AudiusTrack
import com.example.model.DiscoverTabMode
import com.example.model.MovieRatingStats
import com.example.model.PublishedMovie
import com.example.model.UiState
import com.example.model.encodeArtistSpotlightNote
import com.example.model.encodeMusicVjName
import com.example.model.isAudioDownload
import com.example.model.isAudioOnlyRelease
import com.example.model.isMusicRelease
import com.example.model.parseArtistSpotlight
import com.example.model.toAudiusAudioTrack
import com.example.player.MusicPlaybackState
import com.example.ui.screens.DiscoverScreen
import com.example.ui.screens.MovieDetailScreen
import com.example.ui.theme.SilverScreenTheme
import com.example.ui.viewmodel.DiscoverUiModel
import com.example.ui.viewmodel.MovieDetailUiModel
import com.example.ui.viewmodel.MusicUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class MusicAndVideosTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `AudiusRepository parseTracksJson extracts streamable tracks with keyless stream url`() {
        val sampleJson = """
            {
              "data": [
                {
                  "id": "track_101",
                  "title": "Kampala Nights",
                  "genre": "Afrobeats",
                  "mood": "Energetic",
                  "duration": 215,
                  "play_count": 14500,
                  "favorite_count": 320,
                  "is_streamable": true,
                  "permalink": "/artist/kampala-nights",
                  "artwork": {
                    "150x150": "https://cdn.audius.co/art150.jpg",
                    "480x480": "https://cdn.audius.co/art480.jpg"
                  },
                  "user": {
                    "name": "DJ Kampala",
                    "handle": "djkampala",
                    "is_verified": true
                  }
                },
                {
                  "id": "track_blocked",
                  "title": "Unstreamable Track",
                  "is_streamable": false,
                  "user": { "name": "Hidden" }
                }
              ]
            }
        """.trimIndent()

        val parsed = AudiusRepository.parseTracksJson(
            jsonString = sampleJson,
            hostBaseUrl = "https://discoveryprovider.audius.co"
        )

        assertEquals(1, parsed.size)
        val track = parsed.first()
        assertEquals("track_101", track.id)
        assertEquals("Kampala Nights", track.title)
        assertEquals("DJ Kampala", track.artistName)
        assertTrue(track.isArtistVerified)
        assertEquals("Afrobeats", track.genre)
        assertEquals("3:35", track.formattedDuration)
        assertEquals("https://cdn.audius.co/art480.jpg", track.artworkUrl)
        assertEquals(
            "https://discoveryprovider.audius.co/v1/tracks/track_101/stream?app_name=SilverScreen",
            track.streamUrl
        )
    }

    @Test
    fun `PublishedMovie music release helpers distinguish music videos and audio from VJ movies`() {
        val vjMovie = PublishedMovie(
            id = "mov_1",
            title = "Mission Kampala",
            vjName = "VJ Junior",
            genreIds = listOf(28L),
            streamUrl = "https://pub-demo.r2.dev/mission.mp4"
        )
        val curatorMusicVideo = PublishedMovie(
            id = "mv_1",
            title = "Pearl of Africa (Official Video)",
            vjName = "Music Video",
            genreIds = listOf(10402L),
            streamUrl = "https://pub-demo.r2.dev/pearl.mp4"
        )
        val curatorAudioDrop = PublishedMovie(
            id = "ma_1",
            title = "Acoustic Session",
            vjName = "Music & Audio",
            genreIds = listOf(10402L),
            streamUrl = "https://pub-demo.r2.dev/session.mp3?token=1"
        )

        assertFalse(vjMovie.isMusicRelease())
        assertTrue(curatorMusicVideo.isMusicRelease())
        assertFalse(curatorMusicVideo.isAudioOnlyRelease())
        assertTrue(curatorAudioDrop.isMusicRelease())
        assertTrue(curatorAudioDrop.isAudioOnlyRelease())
        assertEquals("curator_ma_1", curatorAudioDrop.toAudiusAudioTrack().id)
    }

    @Test
    fun `Artist spotlight encoding stays within Firestore rules limits and round-trips cleanly`() {
        val encodedName = encodeMusicVjName(
            mode = "Music & Audio",
            artistName = "A".repeat(120)
        )
        val encodedNote = encodeArtistSpotlightNote(
            originCity = "Kampala, UG",
            bookingContact = "@katovibe • +256700000000",
            spotlightTag = "New Artist",
            artistBio = "B".repeat(700)
        )

        assertTrue(encodedName.length <= 80)
        assertTrue(encodedNote.length <= 600)

        val movie = PublishedMovie(
            id = "up_1",
            title = "Sunrise Over Lake Victoria",
            vjName = encodeMusicVjName("Music & Audio", "Kato Vibe"),
            vjNote = encodeArtistSpotlightNote(
                originCity = "Kampala, UG",
                bookingContact = "+256 789 368436",
                spotlightTag = "New Artist",
                artistBio = "Afro-fusion vocalist from Makindye."
            ),
            genreIds = listOf(10402L),
            streamUrl = "https://pub-demo.r2.dev/sunrise.mp3"
        )

        val parsed = movie.parseArtistSpotlight()
        assertEquals("Music & Audio", parsed.releaseMode)
        assertEquals("Kato Vibe", parsed.artistName)
        assertEquals("Kampala, UG", parsed.originCity)
        assertEquals("+256 789 368436", parsed.bookingContact)
        assertEquals("New Artist", parsed.spotlightTag)
        assertEquals("Afro-fusion vocalist from Makindye.", parsed.artistBio)
    }

    @Test
    fun `Audius track download mapping and audio validators recognize mp3 and m4a streams`() {
        val track = AudiusTrack(
            id = "track_77",
            title = "Gulu Acoustic",
            artistName = "Lina",
            durationSeconds = 185,
            streamUrl = "https://discoveryprovider.audius.co/v1/tracks/track_77/stream?app_name=SilverScreen"
        )
        val downloadable = track.toDownloadableMovie()
        assertEquals("audius_track_77", downloadable.id)
        assertTrue(downloadable.isMusicRelease())
        assertTrue(downloadable.isAudioOnlyRelease())

        val dlState = MovieDownloadState(
            movieId = downloadable.id,
            title = downloadable.title,
            streamUrl = downloadable.streamUrl,
            phase = DownloadPhase.COMPLETED,
            localUri = "file:///storage/emulated/0/Download/SilverScreen_Gulu_Acoustic.mp3"
        )
        assertTrue(dlState.isAudioDownload())

        val mp3Analysis = StreamUrlValidator.analyzeUrl("https://pub-demo.r2.dev/tracks/vibe.mp3")
        val m4aAnalysis = StreamUrlValidator.analyzeUrl("https://pub-demo.r2.dev/tracks/vibe.m4a")
        assertFalse(mp3Analysis.isBlockingError)
        assertTrue(mp3Analysis.supportsOfflineDownload)
        assertFalse(m4aAnalysis.isBlockingError)
        assertTrue(m4aAnalysis.supportsOfflineDownload)

        val r2Audio = R2BucketObject(
            key = "tracks/vibe.mp3",
            sizeBytes = 4_200_000L,
            lastModified = "2026-12-01",
            publicUrl = "https://pub-demo.r2.dev/tracks/vibe.mp3"
        )
        assertTrue(r2Audio.isAudioFile)
        assertTrue(r2Audio.isPlayableMediaFile)
        assertFalse(r2Audio.isVideoFile)
    }

    @Test
    fun `DiscoverScreen switches to Music tab and renders song download and artist spotlight controls`() {
        val vjMovie = PublishedMovie(
            id = "vj_mov_1",
            title = "Translated Action Hit",
            vjName = "VJ Ice P",
            genreIds = listOf(28L),
            streamUrl = "https://pub-demo.r2.dev/action.mp4"
        )
        val curatorVideo = PublishedMovie(
            id = "curator_mv_1",
            title = "Nile Rhythm Video",
            vjName = encodeMusicVjName("Music Video", "Kato Vibe"),
            vjNote = encodeArtistSpotlightNote(
                originCity = "Kampala",
                bookingContact = "@katovibe",
                spotlightTag = "New Artist",
                artistBio = "Upcoming Afro-soul artist."
            ),
            genreIds = listOf(10402L),
            streamUrl = "https://pub-demo.r2.dev/nile.mp4"
        )
        val audiusTrack = AudiusTrack(
            id = "aud_1",
            title = "Sunset Over Entebbe",
            artistName = "Eddy Vibes",
            isArtistVerified = true,
            genre = "Afrobeats",
            durationSeconds = 198,
            playCount = 2400L,
            streamUrl = "https://api.audius.co/v1/tracks/aud_1/stream?app_name=SilverScreen"
        )

        var currentMode by mutableStateOf(DiscoverTabMode.VJ_MOVIES)
        var ensureLoadedCalled = false
        var downloadedTrackTitle: String? = null

        composeRule.setContent {
            SilverScreenTheme {
                DiscoverScreen(
                    uiState = UiState.Success(
                        DiscoverUiModel(
                            publishedMovies = listOf(vjMovie),
                            featuredMovies = listOf(vjMovie),
                            topRatedMovies = emptyList(),
                            availableGenres = emptyList(),
                            selectedQuickGenreId = null,
                            filteredMovies = emptyList(),
                            genreShelves = emptyList(),
                            vjNarrators = listOf("VJ Ice P"),
                            ratingStatsByMovieId = emptyMap(),
                            favoriteMovieIds = emptySet(),
                            isCuratorAdmin = false,
                            curatorMusicReleases = listOf(curatorVideo)
                        )
                    ),
                    downloads = emptyMap(),
                    selectedMode = currentMode,
                    onSelectMode = { currentMode = it },
                    musicUiState = MusicUiState(
                        tracks = listOf(audiusTrack),
                        featuredTracks = listOf(audiusTrack)
                    ),
                    musicPlaybackState = MusicPlaybackState(),
                    onEnsureMusicLoaded = { ensureLoadedCalled = true },
                    onDownloadMusicTrack = { track -> downloadedTrackTitle = track.title },
                    onOpenMovieDetail = {},
                    onWatchMovie = {},
                    onDownloadMovie = {},
                    onPlayDownloadedMovie = {},
                    onToggleFavorite = { _, _ -> },
                    onOpenCuratorStudio = {},
                    onSelectQuickGenre = {},
                    onOpenVjNarrator = {},
                    onRetry = {}
                )
            }
        }

        composeRule.onNodeWithTag("discover_mode_vj_movies").assertIsDisplayed()
        composeRule.onNodeWithTag("discover_mode_music_videos").assertIsDisplayed()
        composeRule.onNodeWithTag("hero_movie_vj_mov_1").assertIsDisplayed()

        composeRule.onNodeWithTag("discover_mode_music_videos").performClick()
        composeRule.waitForIdle()

        assertEquals(DiscoverTabMode.MUSIC_VIDEOS, currentMode)
        assertTrue(ensureLoadedCalled)
        composeRule.onNodeWithTag("music_videos_discover_list").assertIsDisplayed()
        composeRule.onNodeWithTag("music_videos_discover_list")
            .performScrollToNode(hasAnyDescendant(hasTestTag("download_curator_music_curator_mv_1")))
        composeRule.onNodeWithTag("curator_music_card_curator_mv_1").assertIsDisplayed()
        composeRule.onNodeWithTag("download_curator_music_curator_mv_1").assertIsDisplayed()
        composeRule.onNodeWithText("NEW ARTIST").assertIsDisplayed()

        composeRule.onNodeWithTag("music_videos_discover_list")
            .performScrollToNode(hasAnyDescendant(hasTestTag("music_download_aud_1")))
        composeRule.onNodeWithText("Sunset Over Entebbe").assertIsDisplayed()

        composeRule.onNodeWithTag("music_download_aud_1").performClick()
        composeRule.waitForIdle()
        assertEquals("Sunset Over Entebbe", downloadedTrackTitle)
    }

    @Test
    fun `MovieDetailScreen displays Upcoming Artist Spotlight and audio download action for music audio releases`() {
        val audioDrop = PublishedMovie(
            id = "up_audio_1",
            title = "Pearl Horizon",
            overview = "Debut single recorded in Kampala.",
            streamUrl = "https://pub-demo.r2.dev/tracks/pearl_horizon.mp3",
            vjName = encodeMusicVjName("Music & Audio", "Kato Vibe"),
            vjNote = encodeArtistSpotlightNote(
                originCity = "Kampala, UG",
                bookingContact = "+256 789 368436",
                spotlightTag = "Rising Star",
                artistBio = "Upcoming East African singer-songwriter."
            ),
            genreIds = listOf(10402L),
            runtimeMinutes = 4L
        )

        composeRule.setContent {
            SilverScreenTheme {
                MovieDetailScreen(
                    uiState = UiState.Success(
                        MovieDetailUiModel(
                            movie = audioDrop,
                            ratingStats = MovieRatingStats(),
                            genres = emptyList(),
                            isFavorite = false,
                            relatedMovies = emptyList(),
                            ratingStatsByMovieId = emptyMap(),
                            favoriteMovieIds = emptySet()
                        )
                    ),
                    downloads = emptyMap(),
                    onBack = {},
                    onWatchMovie = {},
                    onDownloadMovie = {},
                    onPlayDownloadedMovie = {},
                    onRemoveDownload = {},
                    onOpenMovieDetail = {},
                    onToggleFavorite = { _, _ -> },
                    onRateMovie = { _, _ -> },
                    onRetry = {}
                )
            }
        }

        composeRule.onNodeWithTag("detail_lazy_list")
            .performScrollToNode(hasTestTag("detail_watch_movie"))
        composeRule.onNodeWithText("Listen to Track").assertIsDisplayed()
        composeRule.onNodeWithText("Download Song Offline").assertIsDisplayed()

        composeRule.onNodeWithTag("detail_lazy_list")
            .performScrollToNode(hasTestTag("detail_artist_spotlight_card"))
        composeRule.onNodeWithTag("detail_artist_spotlight_card").assertIsDisplayed()
        composeRule.onNodeWithText("Bookings & Promo: +256 789 368436").assertIsDisplayed()
    }
}
