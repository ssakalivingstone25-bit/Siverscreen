package com.example

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import android.os.Environment
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.example.data.download.DownloadPhase
import com.example.data.download.MovieDownloadManager
import com.example.data.download.MovieDownloadState
import com.example.data.local.DownloadScheduleMode
import com.example.data.repository.LiveMatchChannelRepository
import com.example.model.AudioRepeatMode
import com.example.model.AudioSleepTimerOption
import com.example.model.DiscoverTabMode
import com.example.model.FootballLeagueOption
import com.example.model.FootballMatch
import com.example.model.LiveMatchChannel
import com.example.model.LocalAudioItem
import com.example.model.MatchStatusPhase
import com.example.model.MovieRatingStats
import com.example.model.MovieStats
import com.example.model.PublishedMovie
import com.example.model.UiState
import com.example.notifications.FootballGoalAlertBus
import com.example.notifications.FootballMatchReminderScheduler
import com.example.notifications.FootballMatchReminderStore
import com.example.notifications.SilverScreenNotifications
import com.example.player.AudioPlaylistStore
import com.example.player.LocalAudioDeviceLoader
import com.example.player.RadioAudioManager
import com.example.ui.components.AppCacheHelper
import com.example.ui.components.AppSettingsDialog
import com.example.ui.components.WhatsAppSupportWidget
import com.example.ui.screens.CuratorStudioScreen
import com.example.ui.screens.DiscoverScreen
import com.example.ui.screens.MovieDetailScreen
import com.example.ui.theme.SilverScreenTheme
import com.example.ui.viewmodel.DiscoverUiModel
import com.example.ui.viewmodel.MovieDetailUiModel
import com.example.util.WhatsAppSupportHelper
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
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PlatformUpgradesTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Application

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("silverscreen_football_reminders", Context.MODE_PRIVATE)
            .edit().clear().commit()
        context.getSharedPreferences("silverscreen_audio_prefs", Context.MODE_PRIVATE)
            .edit().clear().commit()
        context.getSharedPreferences("silverscreen_movie_downloads", Context.MODE_PRIVATE)
            .edit().clear().commit()
        AudioPlaylistStore.clearForTests(context)
        LocalAudioDeviceLoader.clearForTests(context)
        RadioAudioManager.resetForTests()
        FootballGoalAlertBus.clearForTests()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Shadows.shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        }
        SilverScreenNotifications.ensureChannels(context)
    }

    @After
    fun tearDown() {
        RadioAudioManager.resetForTests()
        AudioPlaylistStore.clearForTests(context)
        LocalAudioDeviceLoader.clearForTests(context)
        FootballGoalAlertBus.clearForTests()
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.cancelAll()
    }

    private fun sampleMatch(
        id: String = "m_1",
        leagueCode: String = FootballLeagueOption.PREMIER_LEAGUE.apiCode,
        leagueName: String = "Premier League",
        homeScore: String = "1",
        awayScore: String = "1",
        phase: MatchStatusPhase = MatchStatusPhase.LIVE,
        kickoffMillis: Long = 1_760_000_000_000L,
        clockLabel: String = "88'",
        latestGoalText: String = ""
    ) = FootballMatch(
        id = id,
        leagueCode = leagueCode,
        leagueName = leagueName,
        homeName = "Arsenal",
        homeShort = "ARS",
        homeLogoUrl = "",
        homeScore = homeScore,
        awayName = "Liverpool",
        awayShort = "LIV",
        awayLogoUrl = "",
        awayScore = awayScore,
        statusLabel = clockLabel,
        clockLabel = clockLabel,
        phase = phase,
        venueName = "Emirates Stadium",
        kickoffEpochMillis = kickoffMillis,
        broadcastLabel = "SuperSport",
        latestGoalText = latestGoalText
    )

    @Test
    fun `Goal Radar preferences persist league filters sound vibration and test popup trigger`() {
        val store = FootballMatchReminderStore(context)
        val laLigaMatch = sampleMatch(
            id = "esp_10",
            leagueCode = FootballLeagueOption.LA_LIGA.apiCode,
            leagueName = "LaLiga"
        )
        assertFalse(store.isAutoTrackedCompetition(laLigaMatch))

        store.toggleAutoAlertLeague(FootballLeagueOption.LA_LIGA.apiCode)
        assertTrue(store.isAutoTrackedCompetition(laLigaMatch))

        val allCodes = store.enableAllTopLeagues()
        assertTrue(allCodes.contains(FootballLeagueOption.SERIE_A.apiCode))
        assertTrue(allCodes.contains(FootballLeagueOption.BUNDESLIGA.apiCode))

        store.setGoalSoundEnabled(false)
        store.setGoalVibrationEnabled(false)
        assertFalse(store.isGoalSoundEnabled())
        assertFalse(store.isGoalVibrationEnabled())

        store.setInAppGoalPopupEnabled(true)
        FootballMatchReminderScheduler.triggerTestGoalAlert(context)
        val fired = FootballGoalAlertBus.activePopup.value
        assertNotNull(fired)
        assertTrue(fired!!.headline.contains("GOAL!"))

        FootballGoalAlertBus.clearForTests()
        store.setInAppGoalPopupEnabled(false)
        FootballMatchReminderScheduler.triggerTestGoalAlert(context)
        assertNull(FootballGoalAlertBus.activePopup.value)
    }

    @Test
    fun `stoppage-time goal when match transitions LIVE to FINISHED still fires alert`() {
        val kickoff = 1_760_000_000_000L
        val live11 = sampleMatch(
            id = "ucl_stoppage",
            leagueCode = FootballLeagueOption.CHAMPIONS_LEAGUE.apiCode,
            leagueName = "UEFA Champions League",
            homeScore = "1",
            awayScore = "1",
            phase = MatchStatusPhase.LIVE,
            kickoffMillis = kickoff,
            clockLabel = "89'"
        )
        FootballMatchReminderScheduler.processSyncedMatches(context, listOf(live11), nowMillis = kickoff + 89 * 60_000L)
        FootballGoalAlertBus.clearForTests()

        val finished21 = sampleMatch(
            id = "ucl_stoppage",
            leagueCode = FootballLeagueOption.CHAMPIONS_LEAGUE.apiCode,
            leagueName = "UEFA Champions League",
            homeScore = "2",
            awayScore = "1",
            phase = MatchStatusPhase.FINISHED,
            kickoffMillis = kickoff,
            clockLabel = "FT",
            latestGoalText = "90+4' • Bukayo Saka"
        )
        FootballMatchReminderScheduler.processSyncedMatches(context, listOf(finished21), nowMillis = kickoff + 112 * 60_000L)

        val alert = FootballGoalAlertBus.activePopup.value
        assertNotNull(alert)
        assertTrue(alert!!.headline.contains("2 - 1"))
        assertTrue(alert.detail.contains("Bukayo Saka"))
    }

    @Test
    fun `RadioAudioManager persists shuffle and repeat, manages sleep timer, and reorders queue`() {
        RadioAudioManager.ensurePrefsLoaded(context)
        RadioAudioManager.toggleShuffle()
        RadioAudioManager.cycleRepeatMode()
        assertTrue(RadioAudioManager.state.value.isShuffleEnabled)
        assertEquals(AudioRepeatMode.ALL, RadioAudioManager.state.value.repeatMode)

        // Simulate app restart without clearing prefs
        RadioAudioManager.resetForTests()
        assertFalse(RadioAudioManager.state.value.isShuffleEnabled)
        RadioAudioManager.ensurePrefsLoaded(context)
        assertTrue(RadioAudioManager.state.value.isShuffleEnabled)
        assertEquals(AudioRepeatMode.ALL, RadioAudioManager.state.value.repeatMode)

        // Sleep timer states
        RadioAudioManager.setSleepTimer(context, AudioSleepTimerOption.MIN_15)
        assertEquals(AudioSleepTimerOption.MIN_15, RadioAudioManager.state.value.sleepTimerOption)
        assertEquals(15 * 60_000L, RadioAudioManager.state.value.sleepTimerRemainingMs)

        RadioAudioManager.setSleepTimer(context, AudioSleepTimerOption.END_OF_TRACK)
        assertEquals(AudioSleepTimerOption.END_OF_TRACK, RadioAudioManager.state.value.sleepTimerOption)
        assertEquals(-1L, RadioAudioManager.state.value.sleepTimerRemainingMs)

        RadioAudioManager.cancelSleepTimer()
        assertEquals(AudioSleepTimerOption.OFF, RadioAudioManager.state.value.sleepTimerOption)
        assertEquals(0L, RadioAudioManager.state.value.sleepTimerRemainingMs)

        // Queue reorder and removal
        val t1 = LocalAudioItem(id = "a1", title = "Track One", artist = "VJ", contentUri = "file:///t1.mp3", durationMs = 60_000L, sizeBytes = 100L, createdAtMs = 1L)
        val t2 = LocalAudioItem(id = "a2", title = "Track Two", artist = "VJ", contentUri = "file:///t2.mp3", durationMs = 60_000L, sizeBytes = 100L, createdAtMs = 2L)
        val t3 = LocalAudioItem(id = "a3", title = "Track Three", artist = "VJ", contentUri = "file:///t3.mp3", durationMs = 60_000L, sizeBytes = 100L, createdAtMs = 3L)
        RadioAudioManager.replaceQueueAndPlay(context, listOf(t1, t2, t3))
        RadioAudioManager.moveQueueItem(2, 0)
        assertEquals(listOf("a3", "a1", "a2"), RadioAudioManager.state.value.audioQueue.map { it.id })
        RadioAudioManager.removeFromQueue("a1")
        assertEquals(listOf("a3", "a2"), RadioAudioManager.state.value.audioQueue.map { it.id })

        // Playlists store persistence
        val saved = AudioPlaylistStore.savePlaylist(context, "Kampala Night Mix", listOf(t3, t2))
        assertNotNull(saved)
        AudioPlaylistStore.clearForTests(context = null)
        val reloaded = AudioPlaylistStore.load(context)
        assertEquals(1, reloaded.size)
        assertEquals("Kampala Night Mix", reloaded.first().name)
        assertEquals(2, reloaded.first().tracks.size)
        AudioPlaylistStore.deletePlaylist(context, reloaded.first().id)
        assertEquals(0, AudioPlaylistStore.playlists.value.size)
    }

    @Test
    fun `MovieDownloadManager and AppCacheHelper measure and clean offline storage and cache`() {
        val dlDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)!!
        dlDir.mkdirs()
        val offlineFile = File(dlDir, "test_offline_film.mp4").apply {
            writeBytes(ByteArray(2048) { 1 })
        }
        val cacheFile = File(context.cacheDir, "temp_poster_cache.bin").apply {
            writeBytes(ByteArray(4096) { 2 })
        }

        assertTrue(AppCacheHelper.calculateAppCacheBytes(context) >= 4096L)
        val cleared = AppCacheHelper.clearAppCache(context)
        assertTrue(cleared >= 4096L)
        assertFalse(cacheFile.exists())

        val manager = MovieDownloadManager(context)
        assertTrue(manager.getTotalOfflineStorageBytes() >= 2048L)
        offlineFile.delete()
    }

    @Test
    fun `AppSettingsDialog and CuratorStudioScreen filter chips render and respond cleanly`() {
        var cacheClearedCalled = false
        composeRule.setContent {
            SilverScreenTheme {
                AppSettingsDialog(
                    autoDataSaverOnMobileData = true,
                    downloadScheduleMode = DownloadScheduleMode.WIFI_ONLY,
                    autoMatchAlertsEnabled = true,
                    offlineDownloadsBytes = 5_242_880L,
                    onToggleAutoDataSaver = {},
                    onSelectDownloadScheduleMode = {},
                    onToggleAutoMatchAlerts = {},
                    onOpenFootballRadar = {},
                    onOpenParentalControls = {},
                    onOpenDownloadsLibrary = {},
                    onCacheCleared = { cacheClearedCalled = true },
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("app_settings_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_clear_cache_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertTrue(cacheClearedCalled)
    }

    @Test
    fun `CuratorStudioScreen filters published drafts and series accurately`() {
        val publishedFilm = PublishedMovie(
            id = "m_pub",
            title = "Kampala Dawn",
            streamUrl = "https://cdn.example.com/dawn.mp4",
            isPublished = true
        )
        val draftSeries = PublishedMovie(
            id = "m_draft",
            title = "Nile Mystery S1",
            streamUrl = "https://cdn.example.com/nile.mp4",
            isPublished = false,
            isSeries = true
        )

        composeRule.setContent {
            SilverScreenTheme {
                CuratorStudioScreen(
                    uiState = com.example.ui.viewmodel.CuratorStudioUiModel(
                        studioMovies = listOf(publishedFilm, draftSeries)
                    ),
                    onBack = {},
                    onSaveAndTestR2Config = { _, _ -> },
                    onDisconnectR2 = {},
                    onRefreshR2Bucket = {},
                    onUploadMediaToR2 = { _, _, _ -> },
                    onCancelR2Upload = {},
                    onResetR2UploadState = {},
                    onVerifyStreamUrl = {},
                    onResetStreamCheck = {},
                    onSaveMovie = { _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _ -> },
                    onTogglePublished = {},
                    onDeleteMovie = {},
                    onTestPlay = {},
                    onPublishAppUpdate = { _, _, _, _, _, _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("studio_catalog_list")
            .performScrollToNode(hasTestTag("studio_filter_chip_drafts"))
        composeRule.onNodeWithTag("studio_catalog_list")
            .performScrollToNode(hasText("Kampala Dawn"))
        composeRule.onAllNodesWithText("Kampala Dawn").onFirst().assertIsDisplayed()

        composeRule.onNodeWithTag("studio_catalog_list")
            .performScrollToNode(hasTestTag("studio_filter_chip_drafts"))
        composeRule.onNodeWithTag("studio_filter_chip_drafts").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("studio_catalog_list")
            .performScrollToNode(hasText("Nile Mystery S1"))
        composeRule.onAllNodesWithText("Nile Mystery S1").onFirst().assertIsDisplayed()
        composeRule.onNodeWithText("Kampala Dawn").assertDoesNotExist()

        composeRule.onNodeWithTag("studio_catalog_list")
            .performScrollToNode(hasTestTag("studio_filter_chip_published"))
        composeRule.onNodeWithTag("studio_filter_chip_published").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("studio_catalog_list")
            .performScrollToNode(hasText("Kampala Dawn"))
        composeRule.onAllNodesWithText("Kampala Dawn").onFirst().assertIsDisplayed()
        composeRule.onNodeWithText("Nile Mystery S1").assertDoesNotExist()
    }

    @Test
    fun `DiscoverScreen replaces Going Live with Curator Studio Live Broadcasts`() {
        val studioChannel = LiveMatchChannel(
            id = "curator_live_1",
            publisherId = "curator_uid_1",
            matchTitle = "Kampala Derby Live",
            competition = "Curator Broadcast",
            homeTeam = "KCCA FC",
            awayTeam = "SC Villa",
            streamUrl = "https://cdn.example.com/derby/master.m3u8",
            qualityLabel = "1080p FHD",
            kickoffInfo = "LIVE NOW",
            liveNow = true,
            active = true
        )
        val ugandaPublicChannel = LiveMatchChannel(
            id = "ug_sports_nbs_tv",
            publisherId = "system_public_uganda",
            matchTitle = "NBS TV Uganda",
            competition = "Uganda FTA",
            streamUrl = "https://cdn.example.com/nbs.m3u8",
            qualityLabel = "720p HD",
            liveNow = true,
            active = true
        )

        assertTrue(LiveMatchChannelRepository.isCuratorBroadcast(studioChannel))
        assertFalse(LiveMatchChannelRepository.isCuratorBroadcast(ugandaPublicChannel))

        var watchedChannelId = ""
        var selectedMode = DiscoverTabMode.VJ_MOVIES

        composeRule.setContent {
            SilverScreenTheme {
                DiscoverScreen(
                    uiState = UiState.Success(
                        DiscoverUiModel(
                            publishedMovies = emptyList(),
                            featuredMovies = emptyList(),
                            topRatedMovies = emptyList(),
                            availableGenres = emptyList(),
                            selectedQuickGenreId = null,
                            filteredMovies = emptyList(),
                            genreShelves = emptyList(),
                            vjNarrators = emptyList(),
                            ratingStatsByMovieId = emptyMap(),
                            favoriteMovieIds = emptySet(),
                            isCuratorAdmin = true
                        )
                    ),
                    downloads = emptyMap(),
                    onOpenMovieDetail = {},
                    onWatchMovie = {},
                    onDownloadMovie = {},
                    onPlayDownloadedMovie = {},
                    onToggleFavorite = { _, _ -> },
                    onOpenCuratorStudio = {},
                    onSelectQuickGenre = {},
                    onOpenVjNarrator = {},
                    selectedMode = selectedMode,
                    onSelectMode = { selectedMode = it },
                    liveBroadcastChannels = listOf(studioChannel, ugandaPublicChannel),
                    isCuratorAdmin = true,
                    onWatchLiveBroadcastChannel = { watchedChannelId = it.id },
                    onRetry = {}
                )
            }
        }
        composeRule.waitForIdle()

        // Going Live mode tab must be gone; Live Broadcasts tab must be present next to VJ Movies
        composeRule.onNodeWithTag("discover_mode_live_sessions").assertDoesNotExist()
        composeRule.onNodeWithTag("discover_mode_vj_movies").assertIsDisplayed()
        composeRule.onNodeWithTag("discover_mode_live_broadcasts").assertIsDisplayed()

        composeRule.onNodeWithTag("discover_mode_live_broadcasts").performClick()
        composeRule.waitForIdle()
        assertEquals(DiscoverTabMode.LIVE_BROADCASTS, selectedMode)
    }

    @Test
    fun `DiscoverScreen in LIVE_BROADCASTS mode displays Curator Studio channels and launches playback`() {
        val studioChannel = LiveMatchChannel(
            id = "curator_live_99",
            publisherId = "curator_uid_1",
            matchTitle = "Friday Cinema & Match Stream",
            competition = "Live Studio TV",
            streamUrl = "https://cdn.example.com/studio/master.m3u8",
            qualityLabel = "1080p FHD",
            kickoffInfo = "LIVE NOW",
            liveNow = true,
            active = true
        )
        var watchedChannelId = ""

        composeRule.setContent {
            SilverScreenTheme {
                DiscoverScreen(
                    uiState = UiState.Success(
                        DiscoverUiModel(
                            publishedMovies = emptyList(),
                            featuredMovies = emptyList(),
                            topRatedMovies = emptyList(),
                            availableGenres = emptyList(),
                            selectedQuickGenreId = null,
                            filteredMovies = emptyList(),
                            genreShelves = emptyList(),
                            vjNarrators = emptyList(),
                            ratingStatsByMovieId = emptyMap(),
                            favoriteMovieIds = emptySet(),
                            isCuratorAdmin = true
                        )
                    ),
                    downloads = emptyMap(),
                    onOpenMovieDetail = {},
                    onWatchMovie = {},
                    onDownloadMovie = {},
                    onPlayDownloadedMovie = {},
                    onToggleFavorite = { _, _ -> },
                    onOpenCuratorStudio = {},
                    onSelectQuickGenre = {},
                    onOpenVjNarrator = {},
                    selectedMode = DiscoverTabMode.LIVE_BROADCASTS,
                    onSelectMode = {},
                    liveBroadcastChannels = listOf(studioChannel),
                    isCuratorAdmin = true,
                    onWatchLiveBroadcastChannel = { watchedChannelId = it.id },
                    onRetry = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("live_stage_go_live_button").assertDoesNotExist()
        composeRule.onNodeWithTag("discover_live_broadcasts_list")
            .performScrollToNode(hasTestTag("discover_watch_broadcast_curator_live_99"))
        composeRule.onNodeWithText("Friday Cinema & Match Stream").assertIsDisplayed()
        composeRule.onNodeWithText("STUDIO BROADCAST").assertIsDisplayed()
        composeRule.onNodeWithTag("discover_watch_broadcast_curator_live_99").performClick()
        composeRule.waitForIdle()
        assertEquals("curator_live_99", watchedChannelId)
    }

    @Test
    @Config(qualifiers = "w412dp-h915dp")
    fun `DiscoverScreen shows Movies tab and clean series banner with Episodes navigation`() {
        val seriesMovie = PublishedMovie(
            id = "series_kampala_1",
            title = "Kampala Syndicate",
            overview = "A high-stakes thriller set across Kampala nightlife and politics.",
            streamUrl = "https://cdn.example.com/syndicate_s1e1.mp4",
            isPublished = true,
            isSeries = true,
            seasonNumber = 1,
            episodeNumber = 1,
            episodeTitle = "Opening Night",
            releaseYear = "2026",
            vjName = "VJ Junior"
        )
        var openedDetailId = ""
        var watchedId = ""

        composeRule.setContent {
            SilverScreenTheme {
                DiscoverScreen(
                    uiState = UiState.Success(
                        DiscoverUiModel(
                            publishedMovies = listOf(seriesMovie),
                            featuredMovies = listOf(seriesMovie),
                            topRatedMovies = emptyList(),
                            availableGenres = emptyList(),
                            selectedQuickGenreId = null,
                            filteredMovies = listOf(seriesMovie),
                            genreShelves = emptyList(),
                            vjNarrators = emptyList(),
                            ratingStatsByMovieId = emptyMap(),
                            favoriteMovieIds = emptySet(),
                            isCuratorAdmin = false
                        )
                    ),
                    downloads = emptyMap(),
                    onOpenMovieDetail = { openedDetailId = it.id },
                    onWatchMovie = { watchedId = it.id },
                    onDownloadMovie = {},
                    onPlayDownloadedMovie = {},
                    onToggleFavorite = { _, _ -> },
                    onOpenCuratorStudio = {},
                    onSelectQuickGenre = {},
                    onOpenVjNarrator = {},
                    selectedMode = DiscoverTabMode.VJ_MOVIES,
                    onSelectMode = {},
                    liveBroadcastChannels = emptyList(),
                    isCuratorAdmin = false,
                    onWatchLiveBroadcastChannel = {},
                    onRetry = {}
                )
            }
        }
        composeRule.waitForIdle()

        // Tab renamed from "VJ Movies" to "Movies"
        composeRule.onNodeWithText("Movies").assertIsDisplayed()
        composeRule.onNodeWithText("VJ Movies").assertDoesNotExist()

        // Series banner stays clean without S1 E1 / episode strings on the banner
        composeRule.onNodeWithText("Watch S1 E1", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("S1 E1", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("Opening Night", substring = true).assertDoesNotExist()

        // Clean Play and Episodes actions navigate to playback and detail Episodes section respectively
        composeRule.onNodeWithTag("hero_watch_series_kampala_1")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        composeRule.waitForIdle()
        assertEquals("series_kampala_1", watchedId)

        composeRule.onNodeWithTag("hero_episodes_series_kampala_1")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        composeRule.waitForIdle()
        assertEquals("series_kampala_1", openedDetailId)
    }

    @Test
    fun `MovieStats formats real-time view counts accurately`() {
        assertEquals("0", MovieStats.formatViewCount(0L))
        assertEquals("0", MovieStats.formatViewCount(-5L))
        assertEquals("42", MovieStats.formatViewCount(42L))
        assertEquals("1.2K", MovieStats.formatViewCount(1_250L))
        assertEquals("1M", MovieStats.formatViewCount(1_000_000L))
    }

    @Test
    fun `WhatsAppSupportWidget opens contact menu with Support and Post Your Content without exposing phone number`() {
        var supportClicked = false
        var publishClicked = false

        composeRule.setContent {
            SilverScreenTheme {
                WhatsAppSupportWidget(
                    onClick = { supportClicked = true },
                    onPublishInquiryClick = { publishClicked = true }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("whatsapp_support_widget").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("whatsapp_menu_support").assertIsDisplayed()
        composeRule.onNodeWithTag("whatsapp_menu_publish_content").assertIsDisplayed()
        composeRule.onNodeWithText("789368436", substring = true).assertDoesNotExist()

        composeRule.onNodeWithTag("whatsapp_menu_publish_content").performClick()
        composeRule.waitForIdle()
        assertTrue(publishClicked)
        assertFalse(supportClicked)

        val encodedUrl = WhatsAppSupportHelper.buildWhatsAppWebUrl(
            "Hello SilverScreen, I would like to pay to feature my movie, comedy skit, music, or video content on the app."
        )
        assertTrue(encodedUrl.startsWith("https://wa.me/"))
        assertTrue(encodedUrl.contains("comedy%20skit"))
    }

    @Test
    @Config(qualifiers = "w412dp-h915dp")
    fun `MovieDetailScreen displays live view count with eye icon and Share action`() {
        val movie = PublishedMovie(
            id = "m_views_1",
            title = "Kampala Nights",
            overview = "Comedy and drama from the heart of Kampala.",
            streamUrl = "https://cdn.example.com/nights.mp4",
            releaseYear = "2026",
            runtimeMinutes = 95L,
            isPublished = true
        )

        composeRule.setContent {
            SilverScreenTheme {
                MovieDetailScreen(
                    uiState = UiState.Success(
                        MovieDetailUiModel(
                            movie = movie,
                            ratingStats = MovieRatingStats(),
                            genres = emptyList(),
                            isFavorite = false,
                            relatedMovies = emptyList(),
                            ratingStatsByMovieId = emptyMap(),
                            favoriteMovieIds = emptySet(),
                            viewCount = 1_250L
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
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("detail_view_count").assertIsDisplayed()
        composeRule.onNodeWithText("1.2K views").assertIsDisplayed()
        composeRule.onNodeWithTag("detail_share_button").performScrollTo().assertIsDisplayed()
    }
}
