package com.example

import com.example.model.PublishedMovie
import com.example.model.WatchProgressRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WatchProgressAndNextEpisodeTest {

    @Test
    fun `persists progress only between 5 seconds and 95 percent completion`() {
        assertFalse(WatchProgressRules.shouldPersistProgress(positionMs = 3_000L, durationMs = 600_000L))
        assertTrue(WatchProgressRules.shouldPersistProgress(positionMs = 15_000L, durationMs = 600_000L))
        assertFalse(WatchProgressRules.shouldPersistProgress(positionMs = 580_000L, durationMs = 600_000L))
        assertTrue(WatchProgressRules.isCompleted(positionMs = 580_000L, durationMs = 600_000L))
    }

    @Test
    fun `formats remaining time labels cleanly`() {
        assertEquals("24m left", WatchProgressRules.remainingTimeLabel(positionMs = 60_000L, durationMs = 1_500_000L))
        assertEquals("1h 30m left", WatchProgressRules.remainingTimeLabel(positionMs = 0L, durationMs = 5_400_000L))
        assertEquals("<1m left", WatchProgressRules.remainingTimeLabel(positionMs = 580_000L, durationMs = 600_000L))
    }

    @Test
    fun `resolves next episode within season and across season boundary`() {
        val ep1 = PublishedMovie(
            id = "s1e1",
            title = "Kampala Nights",
            streamUrl = "https://cdn.example.com/kn_s1e1.mp4",
            isSeries = true,
            seasonNumber = 1,
            episodeNumber = 1,
            episodeTitle = "Arrival"
        )
        val ep2 = PublishedMovie(
            id = "s1e2",
            title = "Kampala Nights",
            streamUrl = "https://cdn.example.com/kn_s1e2.mp4",
            isSeries = true,
            seasonNumber = 1,
            episodeNumber = 2,
            episodeTitle = "Crossroads"
        )
        val s2ep1 = PublishedMovie(
            id = "s2e1",
            title = "Kampala Nights",
            streamUrl = "https://cdn.example.com/kn_s2e1.mp4",
            isSeries = true,
            seasonNumber = 2,
            episodeNumber = 1,
            episodeTitle = "New Dawn"
        )
        val catalog = listOf(s2ep1, ep2, ep1)

        val afterEp1 = WatchProgressRules.resolveNextEpisode(catalog, "s1e1", ep1.streamUrl, ep1.title)
        assertNotNull(afterEp1)
        assertEquals("s1e2", afterEp1?.id)

        val afterEp2 = WatchProgressRules.resolveNextEpisode(catalog, "s1e2", ep2.streamUrl, ep2.title)
        assertNotNull(afterEp2)
        assertEquals("s2e1", afterEp2?.id)

        val afterFinale = WatchProgressRules.resolveNextEpisode(catalog, "s2e1", s2ep1.streamUrl, s2ep1.title)
        assertNull(afterFinale)
    }
}
