package com.example.data.repository

import com.example.model.FootballHighlight
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

class FootballHighlightsRepository(
    private val httpClient: OkHttpClient = defaultHighlightsHttpClient()
) {
    private val cacheMutex = Mutex()
    private var cachedHighlights: List<FootballHighlight> = emptyList()
    private var lastFetchedAtMillis: Long = 0L

    private data class YouTubeChannelFeed(
        val channelId: String,
        val competitionLabel: String,
        val sourceName: String
    )

    private val officialFeeds = listOf(
        YouTubeChannelFeed(
            channelId = "UCZ7wY7MRDSygp63HIEfdQZA",
            competitionLabel = "Premier League & EFL",
            sourceName = "Sky Sports Football"
        ),
        YouTubeChannelFeed(
            channelId = "UClhp9g6TPiqCTOlcw0ROfNg",
            competitionLabel = "Champions League & Europe",
            sourceName = "TNT Sports Football"
        ),
        YouTubeChannelFeed(
            channelId = "UCxfPjORdISQSn2fV8tcVmgA",
            competitionLabel = "Serie A",
            sourceName = "Serie A Official"
        ),
        YouTubeChannelFeed(
            channelId = "UCWV3obpZVGgJ3j9FVhEjF2Q",
            competitionLabel = "La Liga & UCL",
            sourceName = "Real Madrid Official"
        ),
        YouTubeChannelFeed(
            channelId = "UC14UlmYlSNiQCBe9Eookf_A",
            competitionLabel = "La Liga & UCL",
            sourceName = "FC Barcelona Official"
        ),
        YouTubeChannelFeed(
            channelId = "UCpryVRk_VDudG8SHXgWcG0w",
            competitionLabel = "Premier League & UCL",
            sourceName = "Arsenal FC"
        ),
        YouTubeChannelFeed(
            channelId = "UC9LQwHZoucFT94I2h6JOcjw",
            competitionLabel = "Premier League & UCL",
            sourceName = "Liverpool FC"
        ),
        YouTubeChannelFeed(
            channelId = "UCkzCjdRMrW2vXLx8mvPVLdQ",
            competitionLabel = "Premier League & UCL",
            sourceName = "Manchester City"
        ),
        YouTubeChannelFeed(
            channelId = "UC6yW44UGJJBvYTlfC7CRg2Q",
            competitionLabel = "Premier League & Europe",
            sourceName = "Manchester United"
        ),
        YouTubeChannelFeed(
            channelId = "UCU2PacFf99vhb3hNiYDmxww",
            competitionLabel = "Premier League",
            sourceName = "Chelsea FC"
        )
    )

    suspend fun getHighlights(forceRefresh: Boolean = false): Result<List<FootballHighlight>> {
        val now = System.currentTimeMillis()
        if (!forceRefresh) {
            cacheMutex.withLock {
                if (cachedHighlights.isNotEmpty() && (now - lastFetchedAtMillis) < CACHE_TTL_MS) {
                    return Result.success(cachedHighlights)
                }
            }
        }

        return withContext(Dispatchers.IO) {
            runCatching {
                val combined = coroutineScope {
                    val youtubeJobs = officialFeeds.map { feed ->
                        async {
                            runCatching {
                                val url = "https://www.youtube.com/feeds/videos.xml?channel_id=${feed.channelId}"
                                val xml = executeGet(url, accept = "application/atom+xml,application/xml")
                                FootballHighlightsParser.parseYouTubeAtomXml(
                                    xml = xml,
                                    competitionLabel = feed.competitionLabel,
                                    sourceName = feed.sourceName
                                )
                            }.getOrDefault(emptyList())
                        }
                    }
                    val allLists = youtubeJobs.awaitAll()
                    FootballHighlightsParser.deduplicateAndSort(allLists.flatten())
                }

                val finalHighlights = if (combined.isNotEmpty()) {
                    combined
                } else {
                    val existing = cacheMutex.withLock { cachedHighlights }
                    if (existing.isNotEmpty()) existing else SEED_HIGHLIGHTS
                }

                cacheMutex.withLock {
                    cachedHighlights = finalHighlights
                    lastFetchedAtMillis = System.currentTimeMillis()
                }
                finalHighlights
            }.recoverCatching {
                val fallback = cacheMutex.withLock { cachedHighlights }
                if (fallback.isNotEmpty()) fallback else SEED_HIGHLIGHTS
            }
        }
    }

    private fun executeGet(url: String, accept: String): String {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "SilverScreen-Android/1.1")
            .header("Accept", accept)
            .get()
            .build()
        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("Highlights feed HTTP ${response.code}")
            }
            return response.body?.string().orEmpty()
        }
    }

    companion object {
        private const val SCOREBAT_FREE_API_URL = "https://www.scorebat.com/video-api/v1/"
        private const val CACHE_TTL_MS = 5 * 60_000L

        fun defaultHighlightsHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()

        val SEED_HIGHLIGHTS = listOf(
            FootballHighlight(
                id = "yt_WaN91Izyewk",
                title = "HIGHLIGHTS: Man City 2-2 Napoli | Late Cherki goal rescues point",
                competition = "Champions League & Europe",
                thumbnailUrl = "https://i.ytimg.com/vi/WaN91Izyewk/hqdefault.jpg",
                videoPageUrl = "https://www.youtube.com/watch?v=WaN91Izyewk",
                embedUrl = "https://www.youtube.com/embed/WaN91Izyewk?autoplay=1&rel=0",
                embedHtml = "",
                publishedAtMillis = 1764100000000L,
                sourceName = "Manchester City"
            ),
            FootballHighlight(
                id = "yt_cWuOCZp-E8o",
                title = "HIGHLIGHTS: Relentless Pressing & Tactical Masterclass",
                competition = "Premier League & UCL",
                thumbnailUrl = "https://i.ytimg.com/vi/cWuOCZp-E8o/hqdefault.jpg",
                videoPageUrl = "https://www.youtube.com/watch?v=cWuOCZp-E8o",
                embedUrl = "https://www.youtube.com/embed/cWuOCZp-E8o?autoplay=1&rel=0",
                embedHtml = "",
                publishedAtMillis = 1764095000000L,
                sourceName = "Arsenal FC"
            ),
            FootballHighlight(
                id = "yt_I7SOMPdk7J4",
                title = "EFL Highlights: Stoke 2-1 Millwall | Five consecutive league wins",
                competition = "Premier League & EFL",
                thumbnailUrl = "https://i.ytimg.com/vi/I7SOMPdk7J4/hqdefault.jpg",
                videoPageUrl = "https://www.youtube.com/watch?v=I7SOMPdk7J4",
                embedUrl = "https://www.youtube.com/embed/I7SOMPdk7J4?autoplay=1&rel=0",
                embedHtml = "",
                publishedAtMillis = 1764090000000L,
                sourceName = "Sky Sports Football"
            ),
            FootballHighlight(
                id = "yt_1dA214fWqzM",
                title = "EFL Highlights: Bolton 1-3 West Brom | Heggebo nets clinical brace",
                competition = "Premier League & EFL",
                thumbnailUrl = "https://i.ytimg.com/vi/1dA214fWqzM/hqdefault.jpg",
                videoPageUrl = "https://www.youtube.com/watch?v=1dA214fWqzM",
                embedUrl = "https://www.youtube.com/embed/1dA214fWqzM?autoplay=1&rel=0",
                embedHtml = "",
                publishedAtMillis = 1764085000000L,
                sourceName = "Sky Sports Football"
            ),
            FootballHighlight(
                id = "yt_YLKoC-8qF10",
                title = "LALIGA Highlights: Real Madrid tactical recap & player reactions",
                competition = "La Liga & UCL",
                thumbnailUrl = "https://i.ytimg.com/vi/YLKoC-8qF10/hqdefault.jpg",
                videoPageUrl = "https://www.youtube.com/watch?v=YLKoC-8qF10",
                embedUrl = "https://www.youtube.com/embed/YLKoC-8qF10?autoplay=1&rel=0",
                embedHtml = "",
                publishedAtMillis = 1764080000000L,
                sourceName = "Real Madrid Official"
            ),
            FootballHighlight(
                id = "yt_aIHFMcjgbRg",
                title = "FC Barcelona: Matchday recap & post-match reaction",
                competition = "La Liga & UCL",
                thumbnailUrl = "https://i.ytimg.com/vi/aIHFMcjgbRg/hqdefault.jpg",
                videoPageUrl = "https://www.youtube.com/watch?v=aIHFMcjgbRg",
                embedUrl = "https://www.youtube.com/embed/aIHFMcjgbRg?autoplay=1&rel=0",
                embedHtml = "",
                publishedAtMillis = 1764075000000L,
                sourceName = "FC Barcelona Official"
            ),
            FootballHighlight(
                id = "yt_KYbxbb2RUnU",
                title = "Serie A: Official matchday top moments & highlights",
                competition = "Serie A",
                thumbnailUrl = "https://i.ytimg.com/vi/KYbxbb2RUnU/hqdefault.jpg",
                videoPageUrl = "https://www.youtube.com/watch?v=KYbxbb2RUnU",
                embedUrl = "https://www.youtube.com/embed/KYbxbb2RUnU?autoplay=1&rel=0",
                embedHtml = "",
                publishedAtMillis = 1764070000000L,
                sourceName = "Serie A Official"
            ),
            FootballHighlight(
                id = "yt_uyVfLRjVUu8",
                title = "Chelsea FC: Match preview & tactical briefing",
                competition = "Premier League",
                thumbnailUrl = "https://i.ytimg.com/vi/uyVfLRjVUu8/hqdefault.jpg",
                videoPageUrl = "https://www.youtube.com/watch?v=uyVfLRjVUu8",
                embedUrl = "https://www.youtube.com/embed/uyVfLRjVUu8?autoplay=1&rel=0",
                embedHtml = "",
                publishedAtMillis = 1764065000000L,
                sourceName = "Chelsea FC"
            )
        )
    }
}
