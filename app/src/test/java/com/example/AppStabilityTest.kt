package com.example

import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.example.data.download.DownloadStartResult
import com.example.data.download.MovieDownloadManager
import com.example.data.download.NightDownloadScheduler
import com.example.data.remote.R2UploadCoordinator
import com.example.data.remote.R2UploadState
import com.example.data.remote.R2UploadTarget
import com.example.data.repository.FootballHighlightsParser
import com.example.data.repository.NewsRssParser
import com.example.data.repository.NewsRepository
import com.example.data.repository.OperationType
import com.example.data.repository.handleFirestoreError
import com.example.model.FootballScoreParser
import com.example.model.GenreItem
import com.example.model.NewsCategory
import com.example.model.NewsFeedSource
import com.example.model.PublishedMovie
import androidx.core.app.NotificationCompat
import com.example.notifications.FootballBootReceiver
import com.example.notifications.FootballMatchReminderReceiver
import com.example.notifications.FootballMatchReminderScheduler
import com.example.notifications.SilverScreenNotifications
import com.example.player.PipWindowHelper
import com.example.player.PlaybackBackgroundService
import com.example.util.PrivacyPolicyHelper
import com.example.util.TermsOfServiceHelper
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.Callable
import java.util.concurrent.Executors

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AppStabilityTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        R2UploadCoordinator.resetTrackingForTests()
        PlaybackBackgroundService.resetTrackingForTests()
    }

    @After
    fun tearDown() {
        R2UploadCoordinator.resetTrackingForTests()
        PlaybackBackgroundService.resetTrackingForTests()
    }

    @Test
    fun `application initialization and Coil image loader build cleanly`() {
        val app = SilverScreenApplication()
        val loader = (context as? SilverScreenApplication)?.newImageLoader()
        assertNotNull(app)
        // Application in Robolectric may be SilverScreenApplication via manifest
        if (loader != null) {
            assertNotNull(loader.memoryCache)
        }
    }

    @Test
    fun `R2UploadCoordinator cancelUpload handles inactive service and resets preparing state safely`() {
        R2UploadCoordinator.updateState(R2UploadState.Preparing("movie.mp4", R2UploadTarget.VIDEO))
        R2UploadCoordinator.cancelUpload(context)
        assertEquals(R2UploadState.Idle, R2UploadCoordinator.uploadState.value)

        // Calling cancelUpload again while idle is a safe no-op
        R2UploadCoordinator.cancelUpload(context)
        assertEquals(R2UploadState.Idle, R2UploadCoordinator.uploadState.value)
    }

    @Test
    fun `PlaybackBackgroundService start and stop transitions never crash`() {
        PlaybackBackgroundService.startOrUpdate(
            context = context,
            title = "Live Match",
            subtitle = "NBS Sport",
            isPlaying = true,
            isLive = true
        )
        assertTrue(PlaybackBackgroundService.hasPendingOrActiveService())

        // Stopping before onStartCommand runs marks a deferred stop without crashing
        PlaybackBackgroundService.stop(context)
        assertTrue(PlaybackBackgroundService.hasPendingOrActiveService())

        // Once Android delivers onStartCommand, the service promotes & stops cleanly
        val startIntent = Intent(context, PlaybackBackgroundService::class.java).apply {
            action = PlaybackBackgroundService.ACTION_START_OR_UPDATE
        }
        val controller = Robolectric.buildService(PlaybackBackgroundService::class.java, startIntent).create()
        controller.startCommand(0, 0)
        assertFalse(PlaybackBackgroundService.hasPendingOrActiveService())
        controller.destroy()
    }

    @Test
    fun `PipWindowHelper and PrivacyPolicyHelper handle null or missing targets safely`() {
        PipWindowHelper.syncActivityPipParams(null)
        assertFalse(PipWindowHelper.enterPipWindow(null))

        // Should never throw ActivityNotFoundException even without browser resolved
        PrivacyPolicyHelper.openPrivacyPolicy(context)
        TermsOfServiceHelper.openTermsOfServiceOnline(context)
    }

    @Test
    fun `schedulers and broadcast receivers handle malformed or empty intents cleanly`() {
        NightDownloadScheduler.schedule(context)
        NightDownloadScheduler.cancel(context)

        FootballMatchReminderScheduler.scheduleAlarmsFromSavedMatches(context)
        FootballMatchReminderScheduler.cancelMatchAlarms(context, "missing_match_key")

        val alarmReceiver = FootballMatchReminderReceiver()
        alarmReceiver.onReceive(context, null)
        alarmReceiver.onReceive(context, Intent("unrelated.action"))
        alarmReceiver.onReceive(
            context,
            Intent(FootballMatchReminderReceiver.ACTION_TRIGGER_MATCH_REMINDER)
        )

        val bootReceiver = FootballBootReceiver()
        bootReceiver.onReceive(context, null)
        bootReceiver.onReceive(context, Intent("unrelated.boot"))
    }

    @Test
    fun `MovieDownloadManager rejects invalid URLs and recovers from corrupt shared prefs`() {
        context.getSharedPreferences("silverscreen_downloads", Context.MODE_PRIVATE)
            .edit()
            .putString("downloads_map_json", "{corrupt_json!!!")
            .commit()

        val manager = MovieDownloadManager(context)
        assertTrue(manager.downloads.value.isEmpty())

        val blankHostResult = manager.startDownload(
            PublishedMovie(id = "m1", title = "Broken Link", streamUrl = "https://")
        )
        assertTrue(blankHostResult is DownloadStartResult.UnsupportedStream)

        val hlsResult = manager.startDownload(
            PublishedMovie(id = "m2", title = "Live Channel", streamUrl = "https://example.com/live/stream.m3u8")
        )
        assertTrue(hlsResult is DownloadStartResult.UnsupportedStream)

        val insecureResult = manager.startDownload(
            PublishedMovie(id = "m3", title = "Http Movie", streamUrl = "http://example.com/movie.mp4")
        )
        assertTrue(insecureResult is DownloadStartResult.UnsupportedStream)
    }

    @Test
    fun `JSON and XML parsers recover gracefully from corrupt payloads`() {
        assertTrue(FootballScoreParser.parseScoreboard("{not valid json", "eng.1", "EPL").isEmpty())
        assertTrue(FootballScoreParser.parseScoreboard("", "eng.1", "EPL").isEmpty())
        assertTrue(FootballScoreParser.parseStandings("{bad standings").isEmpty())
        assertTrue(FootballScoreParser.parseStandings("   ").isEmpty())

        val dummySource = NewsFeedSource(
            id = "test_src",
            name = "Test News",
            url = "https://example.com/rss",
            category = NewsCategory.UGANDA
        )
        assertTrue(NewsRssParser.parse("<rss><channel><item><title>broken", dummySource).isEmpty())
        assertTrue(NewsRssParser.parse("not xml at all", dummySource).isEmpty())

        assertTrue(
            FootballHighlightsParser.parseYouTubeAtomXml("<feed><entry><title>broken", "UCL", "Test").isEmpty()
        )
        assertTrue(FootballHighlightsParser.parseScoreBatJson("{{{invalid").isEmpty())
    }

    @Test
    fun `FirestoreErrorHandler safely logs when Firebase is not initialized`() {
        val json = handleFirestoreError(
            exception = IllegalStateException("Test error"),
            operationType = OperationType.GET,
            path = "publishedMovies/test"
        )
        val parsed = org.json.JSONObject(json)
        assertEquals("Test error", parsed.getString("error"))
        assertEquals("publishedMovies/test", parsed.getString("path"))
    }

    @Test
    fun `NewsRepository formatRelativeTime is thread-safe under concurrent calls`() {
        val pool = Executors.newFixedThreadPool(4)
        try {
            val now = 1_760_000_000_000L
            val tasks = (1..40).map { i ->
                Callable {
                    val sampleMillis = now - (i.toLong() * 10L * 86_400_000L)
                    NewsRepository.formatRelativeTime(sampleMillis, now)
                }
            }
            val results = pool.invokeAll(tasks).map { it.get() }
            assertEquals(40, results.size)
            assertTrue(results.all { it.isNotBlank() })
        } finally {
            pool.shutdownNow()
        }
    }

    @Test
    fun `duplicate genre IDs deduplicate safely for LazyRow keys`() {
        val dupGenres = listOf(
            GenreItem(id = 28, name = "Action"),
            GenreItem(id = 28, name = "Action"),
            GenreItem(id = 35, name = "Comedy")
        )
        val distinct = dupGenres.distinctBy { it.id }
        assertEquals(2, distinct.size)
        assertEquals(listOf(28, 35), distinct.map { it.id })
    }

    @Test
    fun `SilverScreenNotifications safeNotify returns cleanly when permission is not granted`() {
        SilverScreenNotifications.ensureChannels(context)
        val notification = NotificationCompat.Builder(
            context,
            SilverScreenNotifications.CHANNEL_NEW_MOVIES
        )
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Test Alert")
            .setContentText("Checking permission guard")
            .build()

        // Should never throw SecurityException on API 33+ even without POST_NOTIFICATIONS granted
        SilverScreenNotifications.safeNotify(context, 9999, notification)
    }
}
