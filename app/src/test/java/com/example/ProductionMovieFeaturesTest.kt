package com.example

import com.example.data.remote.ApkMetadataInspector
import com.example.data.remote.StreamCheckState
import com.example.data.remote.StreamUrlValidator
import com.example.data.repository.MovieRatingsRepository
import com.example.model.AppUpdateInfo
import com.example.model.FavoriteMovie
import com.example.model.GenreCatalog
import com.example.model.MovieRating
import com.example.model.PublishedMovie
import com.example.model.SeriesGrouping
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ProductionMovieFeaturesTest {

    @Test
    fun `aggregateRatings computes real averages, counts, and currentUserId rating without simulation`() {
        val ratings = listOf(
            MovieRating(id = "m1_u1", movieId = "m1", userId = "u1", rating = 5L),
            MovieRating(id = "m1_u2", movieId = "m1", userId = "u2", rating = 3L),
            MovieRating(id = "m2_u2", movieId = "m2", userId = "u2", rating = 4L),
            MovieRating(id = "bad", movieId = "m1", userId = "u3", rating = 0L)
        )

        val statsForU1 = MovieRatingsRepository.aggregateRatings(ratings, currentUserId = "u1")
        assertEquals(2, statsForU1["m1"]?.ratingCount)
        assertEquals(4.0, statsForU1["m1"]?.averageRating ?: 0.0, 0.001)
        assertEquals(5, statsForU1["m1"]?.userRating)

        assertEquals(1, statsForU1["m2"]?.ratingCount)
        assertEquals(4.0, statsForU1["m2"]?.averageRating ?: 0.0, 0.001)
        assertNull(statsForU1["m2"]?.userRating)

        val emptyStats = MovieRatingsRepository.aggregateRatings(emptyList(), currentUserId = "u1")
        assertTrue(emptyStats.isEmpty())
    }

    @Test
    fun `PublishedMovie toSummary defaults to zero rating when no community ratings exist`() {
        val movie = PublishedMovie(
            id = "doc_123",
            title = "Silver Feature",
            streamUrl = "https://cdn.example.com/film.mp4",
            genreIds = listOf(28L, 18L)
        )

        val unratedSummary = movie.toSummary(ratingStats = null)
        assertEquals(0.0, unratedSummary.voteAverage, 0.0)
        assertEquals(0, unratedSummary.voteCount)

        val stats = MovieRatingsRepository.aggregateRatings(
            listOf(MovieRating(movieId = "doc_123", userId = "u1", rating = 5L)),
            currentUserId = "u1"
        )["doc_123"]
        val ratedSummary = movie.toSummary(ratingStats = stats)
        assertEquals(5.0, ratedSummary.voteAverage, 0.0)
        assertEquals(1, ratedSummary.voteCount)
    }

    @Test
    fun `GenreCatalog maps IDs and FavoriteMovie builds valid Firestore payload`() {
        val items = GenreCatalog.itemsFor(listOf(28L, 878L, 99999L))
        assertEquals(2, items.size)
        assertEquals("Action", items[0].name)
        assertEquals("Sci-Fi", items[1].name)

        val movie = PublishedMovie(
            id = "mov_1",
            title = "Nightfall",
            streamUrl = "https://cdn.example.com/nightfall.mp4",
            posterUrl = "https://cdn.example.com/poster.jpg",
            vjName = "VJ Emmy"
        )
        val payload = FavoriteMovie.createPayload("user_abc", movie)
        assertEquals("user_abc", payload["userId"])
        assertEquals("mov_1", payload["movieId"])
        assertEquals("Nightfall", payload["title"])
        assertEquals("VJ Emmy", payload["vjName"])
    }

    @Test
    fun `StreamUrlValidator blocks HTML wrapper links and validates direct MP4 URLs`() {
        val yt = StreamUrlValidator.analyzeUrl("https://www.youtube.com/watch?v=dQw4w9WgXcQ")
        assertTrue(yt.isBlockingError)

        val drive = StreamUrlValidator.analyzeUrl("https://drive.google.com/file/d/12345/view")
        assertTrue(drive.isBlockingError)

        val expiring = StreamUrlValidator.analyzeUrl("https://cdn.example.com/video.mp4?Expires=9999999")
        assertFalse(expiring.isBlockingError)
        assertTrue(expiring.isWarning)

        val r2Mp4 = StreamUrlValidator.analyzeUrl("https://pub-abc123.r2.dev/movies/nightfall.mp4")
        assertFalse(r2Mp4.isBlockingError)
        assertFalse(r2Mp4.isWarning)
        assertTrue(r2Mp4.supportsOfflineDownload)

        val htmlCheck = StreamUrlValidator.evaluateResponse(
            code = 200,
            contentType = "text/html; charset=utf-8",
            contentLength = 1024L,
            acceptRanges = "",
            isHls = false
        )
        assertTrue(htmlCheck is StreamCheckState.Failed)

        val mp4Check = StreamUrlValidator.evaluateResponse(
            code = 206,
            contentType = "video/mp4",
            contentLength = 734_003_200L,
            acceptRanges = "bytes",
            isHls = false
        )
        assertTrue(mp4Check is StreamCheckState.Verified)
        assertTrue((mp4Check as StreamCheckState.Verified).supportsByteRanges)
    }

    @Test
    fun `SeriesGrouping collapses multi-season episodes into one overview card and sorts seasons`() {
        val standalone = PublishedMovie(
            id = "mov_1",
            title = "Lone Wolf",
            streamUrl = "https://cdn.example.com/lonewolf.mp4",
            isSeries = false
        )
        val s1e2 = PublishedMovie(
            id = "ser_s1e2",
            title = "Shadow Realm",
            streamUrl = "https://cdn.example.com/sr_s1e2.mp4",
            isSeries = true,
            seasonNumber = 1,
            episodeNumber = 2,
            episodeTitle = "The Chase"
        )
        val s2e1 = PublishedMovie(
            id = "ser_s2e1",
            title = "  shadow   realm ",
            streamUrl = "https://cdn.example.com/sr_s2e1.mp4",
            isSeries = true,
            seasonNumber = 2,
            episodeNumber = 1,
            episodeTitle = "New Dawn"
        )
        val s1e1 = PublishedMovie(
            id = "ser_s1e1",
            title = "Shadow Realm",
            streamUrl = "https://cdn.example.com/sr_s1e1.mp4",
            posterUrl = "https://cdn.example.com/sr_poster.jpg",
            isSeries = true,
            seasonNumber = 1,
            episodeNumber = 1,
            episodeTitle = "Pilot"
        )

        val allMovies = listOf(s1e2, standalone, s2e1, s1e1)
        val grouped = SeriesGrouping.collapseForCatalog(allMovies)

        assertEquals(2, grouped.catalogItems.size)
        assertEquals("ser_s1e1", grouped.catalogItems[0].id)
        assertEquals("mov_1", grouped.catalogItems[1].id)
        assertNull(grouped.seriesSummariesByMovieId["mov_1"])

        val summary = grouped.seriesSummariesByMovieId["ser_s1e1"]
        assertEquals(2, summary?.seasonCount)
        assertEquals(3, summary?.episodeCount)
        assertEquals(listOf(1, 2), summary?.seasonNumbers)
        assertEquals("SERIES • 2 Seasons • 3 Eps", summary?.formattedBadge)
        assertEquals("SERIES • 2S • 3E", summary?.compactBadge)

        val seasons = SeriesGrouping.buildSeasonsForSeries(allMovies, s1e1)
        assertEquals(2, seasons.size)
        assertEquals(1, seasons[0].seasonNumber)
        assertEquals(listOf("ser_s1e1", "ser_s1e2"), seasons[0].episodes.map { it.id })
        assertEquals(2, seasons[1].seasonNumber)
        assertEquals(listOf("ser_s2e1"), seasons[1].episodes.map { it.id })
    }

    @Test
    fun `AppUpdateInfo recognizes matching apkSha256 as already up to date`() {
        val temp = File.createTempFile("apk_hash_test", ".apk")
        try {
            temp.writeText("silverscreen-signed-release-v1.1")
            val sha = ApkMetadataInspector.computeFileSha256(temp)
            assertEquals(64, sha.length)

            val updateWithSameFingerprint = AppUpdateInfo(
                latestVersionCode = 5L,
                latestVersionName = "1.5",
                updateUrl = "https://pub-r2.dev/releases/SilverScreen-latest.apk",
                apkSha256 = sha
            )
            // Even if remote versionCode is higher, exact same APK hash means user is already on that release
            assertFalse(updateWithSameFingerprint.hasNewerVersion(currentVersionCode = 2, installedApkSha256 = sha))

            // Different hash and higher versionCode triggers update prompt
            assertTrue(updateWithSameFingerprint.hasNewerVersion(currentVersionCode = 2, installedApkSha256 = "0".repeat(64)))

            // Same versionCode does not prompt
            val sameVersionUpdate = AppUpdateInfo(
                latestVersionCode = 2L,
                latestVersionName = "1.1",
                updateUrl = "https://pub-r2.dev/releases/SilverScreen-latest.apk"
            )
            assertFalse(sameVersionUpdate.hasNewerVersion(currentVersionCode = 2, installedApkSha256 = ""))
        } finally {
            temp.delete()
        }
    }
}
