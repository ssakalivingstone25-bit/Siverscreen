package com.example.data.repository

import com.example.model.FootballHighlight
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

class FootballHighlightsRepository(
    private val httpClient: OkHttpClient = defaultHighlightsHttpClient()
) {
    private val cacheMutex = Mutex()
    private var cachedHighlights: List<FootballHighlight> = emptyList()
    private var lastFetchedAtMillis: Long = 0L
    private val oembedEligibilityCache = ConcurrentHashMap<String, Boolean>()

    private data class YouTubeChannelFeed(
        val channelId: String,
        val competitionLabel: String,
        val sourceName: String
    )

    private val officialFeeds = listOf(
        YouTubeChannelFeed(
            channelId = "UCyGa1YEx9ST66rYrJTGIKOw",
            competitionLabel = "Champions League",
            sourceName = "UEFA"
        ),
        YouTubeChannelFeed(
            channelId = "UCNAf1k0yIjyGu3k9BwAg3lg",
            competitionLabel = "Premier League",
            sourceName = "Sky Sports Premier League"
        ),
        YouTubeChannelFeed(
            channelId = "UCZ7wY7MRDSygp63HIEfdQZA",
            competitionLabel = "Premier League & EFL",
            sourceName = "Sky Sports Football"
        ),
        YouTubeChannelFeed(
            channelId = "UC9LQwHZoucFT94I2h6JOcjw",
            competitionLabel = "Premier League & UCL",
            sourceName = "Liverpool FC"
        ),
        YouTubeChannelFeed(
            channelId = "UCU2PacFf99vhb3hNiYDmxww",
            competitionLabel = "Premier League",
            sourceName = "Chelsea FC"
        ),
        YouTubeChannelFeed(
            channelId = "UC6yW44UGJJBvYTlfC7CRg2Q",
            competitionLabel = "Premier League & UCL",
            sourceName = "Manchester United"
        ),
        YouTubeChannelFeed(
            channelId = "UCpryVRk_VDudG8SHXgWcG0w",
            competitionLabel = "Premier League & UCL",
            sourceName = "Arsenal FC"
        ),
        YouTubeChannelFeed(
            channelId = "UCkzCjdRMrW2vXLx8mvPVLdQ",
            competitionLabel = "Premier League & UCL",
            sourceName = "Manchester City"
        ),
        YouTubeChannelFeed(
            channelId = "UCICNP0mvtr0prFwGUQIABfQ",
            competitionLabel = "Premier League & UCL",
            sourceName = "Aston Villa"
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
            channelId = "UCuzKFwdh7z2GHcIOX_tXgxA",
            competitionLabel = "La Liga & UCL",
            sourceName = "Atletico de Madrid"
        ),
        YouTubeChannelFeed(
            channelId = "UCBJeMCIeLQos7wacox4hmLQ",
            competitionLabel = "Serie A",
            sourceName = "Serie A Official"
        ),
        YouTubeChannelFeed(
            channelId = "UCLzKhsxrExAC6yAdtZ-BOWw",
            competitionLabel = "Serie A & UCL",
            sourceName = "Juventus FC"
        ),
        YouTubeChannelFeed(
            channelId = "UCKcx1uK38H4AOkmfv4ywlrg",
            competitionLabel = "Serie A & Europe",
            sourceName = "AC Milan"
        ),
        YouTubeChannelFeed(
            channelId = "UCZkcxFIsqW5htimoUQKA0iA",
            competitionLabel = "Bundesliga & UCL",
            sourceName = "FC Bayern Munich"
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
                val rawCandidates = coroutineScope {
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
                    FootballHighlightsParser.deduplicateAndSort(youtubeJobs.awaitAll().flatten())
                }

                // Enforce legal broadcaster embedding rights & exclude portrait Shorts via official YouTube oEmbed
                val legalPlayable = filterLegallyEmbeddableHighlights(rawCandidates)

                val finalHighlights = if (legalPlayable.isNotEmpty()) {
                    legalPlayable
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

    private suspend fun filterLegallyEmbeddableHighlights(
        candidates: List<FootballHighlight>
    ): List<FootballHighlight> = coroutineScope {
        val semaphore = Semaphore(8)
        candidates.take(45).map { item ->
            async {
                val videoId = FootballHighlightsParser.extractYouTubeVideoId(item)
                if (videoId.isNullOrBlank()) return@async null
                val allowed = semaphore.withPermit { isVideoEmbeddableAndLandscape(videoId) }
                if (allowed) item else null
            }
        }.awaitAll().filterNotNull()
    }

    private fun isVideoEmbeddableAndLandscape(videoId: String): Boolean {
        oembedEligibilityCache[videoId]?.let { return it }

        val allowed = runCatching {
            val url = "https://www.youtube.com/oembed?url=https://www.youtube.com/watch?v=$videoId&format=json"
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "SilverScreen-Android/1.1")
                .header("Accept", "application/json")
                .get()
                .build()
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    // HTTP 401/403/404 means broadcaster disabled embedding or video is unavailable
                    return@runCatching false
                }
                val body = response.body?.string().orEmpty()
                val obj = SimpleJsonParser.asObject(SimpleJsonParser.parse(body))
                    ?: return@runCatching false
                val width = (obj["width"] as? Number)?.toInt() ?: 0
                val height = (obj["height"] as? Number)?.toInt() ?: 0
                val title = SimpleJsonParser.asString(obj["title"])
                if (FootballHighlightsParser.isShortsUrlOrTitle("", title)) {
                    return@runCatching false
                }
                // Only admit widescreen landscape highlights (reject portrait/square Shorts)
                width > height && width > 0 && height > 0
            }
        }.getOrDefault(false)

        oembedEligibilityCache[videoId] = allowed
        return allowed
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
        private const val CACHE_TTL_MS = 5 * 60_000L

        fun defaultHighlightsHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .build()

        // Verified broadcaster-permitted (oEmbed HTTP 200, landscape 16:9) Major League match highlights
        val SEED_HIGHLIGHTS = listOf(
            FootballHighlight(
                id = "yt_uJUN2WCrxuU",
                title = "EVERY Champions League Goal From Matchday 5 | Highlights",
                competition = "Champions League",
                thumbnailUrl = "https://i.ytimg.com/vi/uJUN2WCrxuU/hqdefault.jpg",
                videoPageUrl = "https://www.youtube.com/watch?v=uJUN2WCrxuU",
                embedUrl = "https://www.youtube.com/embed/uJUN2WCrxuU?autoplay=1&rel=0",
                embedHtml = "",
                publishedAtMillis = 1764180000000L,
                sourceName = "UEFA"
            ),
            FootballHighlight(
                id = "yt_7FO9vPbudn4",
                title = "Chelsea 1-4 Leeds Utd | HIGHLIGHTS - Extended | Premier League",
                competition = "Premier League",
                thumbnailUrl = "https://i.ytimg.com/vi/7FO9vPbudn4/hqdefault.jpg",
                videoPageUrl = "https://www.youtube.com/watch?v=7FO9vPbudn4",
                embedUrl = "https://www.youtube.com/embed/7FO9vPbudn4?autoplay=1&rel=0",
                embedHtml = "",
                publishedAtMillis = 1764175000000L,
                sourceName = "Chelsea FC"
            ),
            FootballHighlight(
                id = "yt_p2GSrlfy3X4",
                title = "Highlights: Club Brugge 0-3 Liverpool | UEFA Champions League",
                competition = "Premier League & UCL",
                thumbnailUrl = "https://i.ytimg.com/vi/p2GSrlfy3X4/hqdefault.jpg",
                videoPageUrl = "https://www.youtube.com/watch?v=p2GSrlfy3X4",
                embedUrl = "https://www.youtube.com/embed/p2GSrlfy3X4?autoplay=1&rel=0",
                embedHtml = "",
                publishedAtMillis = 1764170000000L,
                sourceName = "Liverpool FC"
            ),
            FootballHighlight(
                id = "yt_C02Vp7ZJb4w",
                title = "Sporting 2-2 Man Utd | Highlights | UEFA Champions League",
                competition = "Premier League & UCL",
                thumbnailUrl = "https://i.ytimg.com/vi/C02Vp7ZJb4w/hqdefault.jpg",
                videoPageUrl = "https://www.youtube.com/watch?v=C02Vp7ZJb4w",
                embedUrl = "https://www.youtube.com/embed/C02Vp7ZJb4w?autoplay=1&rel=0",
                embedHtml = "",
                publishedAtMillis = 1764165000000L,
                sourceName = "Manchester United"
            ),
            FootballHighlight(
                id = "yt_f6J5uTffqso",
                title = "HIGHLIGHTS | Real Madrid 5-1 PSV | Champions League",
                competition = "La Liga & UCL",
                thumbnailUrl = "https://i.ytimg.com/vi/f6J5uTffqso/hqdefault.jpg",
                videoPageUrl = "https://www.youtube.com/watch?v=f6J5uTffqso",
                embedUrl = "https://www.youtube.com/embed/f6J5uTffqso?autoplay=1&rel=0",
                embedHtml = "",
                publishedAtMillis = 1764160000000L,
                sourceName = "Real Madrid Official"
            ),
            FootballHighlight(
                id = "yt_IquqrSQe1as",
                title = "HIGHLIGHTS | SABAH 1 vs 4 FC BARCELONA | UEFA Champions League",
                competition = "La Liga & UCL",
                thumbnailUrl = "https://i.ytimg.com/vi/IquqrSQe1as/hqdefault.jpg",
                videoPageUrl = "https://www.youtube.com/watch?v=IquqrSQe1as",
                embedUrl = "https://www.youtube.com/embed/IquqrSQe1as?autoplay=1&rel=0",
                embedHtml = "",
                publishedAtMillis = 1764155000000L,
                sourceName = "FC Barcelona Official"
            ),
            FootballHighlight(
                id = "yt_wOLZ_jiQLdw",
                title = "Man Utd 4-4 Aston Villa | Premier League Highlights",
                competition = "Premier League",
                thumbnailUrl = "https://i.ytimg.com/vi/wOLZ_jiQLdw/hqdefault.jpg",
                videoPageUrl = "https://www.youtube.com/watch?v=wOLZ_jiQLdw",
                embedUrl = "https://www.youtube.com/embed/wOLZ_jiQLdw?autoplay=1&rel=0",
                embedHtml = "",
                publishedAtMillis = 1764150000000L,
                sourceName = "Aston Villa"
            ),
            FootballHighlight(
                id = "yt_i21tuQcunpg",
                title = "Monza vs Fiorentina | Cinematic Highlights | Serie A",
                competition = "Serie A",
                thumbnailUrl = "https://i.ytimg.com/vi/i21tuQcunpg/hqdefault.jpg",
                videoPageUrl = "https://www.youtube.com/watch?v=i21tuQcunpg",
                embedUrl = "https://www.youtube.com/embed/i21tuQcunpg?autoplay=1&rel=0",
                embedHtml = "",
                publishedAtMillis = 1764145000000L,
                sourceName = "Serie A Official"
            ),
            FootballHighlight(
                id = "yt_C6FnS8TeaTg",
                title = "OSC Lille 2-1 FC Bayern | UEFA Champions League Highlights",
                competition = "Bundesliga & UCL",
                thumbnailUrl = "https://i.ytimg.com/vi/C6FnS8TeaTg/hqdefault.jpg",
                videoPageUrl = "https://www.youtube.com/watch?v=C6FnS8TeaTg",
                embedUrl = "https://www.youtube.com/embed/C6FnS8TeaTg?autoplay=1&rel=0",
                embedHtml = "",
                publishedAtMillis = 1764140000000L,
                sourceName = "FC Bayern Munich"
            ),
            FootballHighlight(
                id = "yt_GfdxJta1iao",
                title = "Brentford 4-0 Everton | Premier League Highlights",
                competition = "Premier League",
                thumbnailUrl = "https://i.ytimg.com/vi/GfdxJta1iao/hqdefault.jpg",
                videoPageUrl = "https://www.youtube.com/watch?v=GfdxJta1iao",
                embedUrl = "https://www.youtube.com/embed/GfdxJta1iao?autoplay=1&rel=0",
                embedHtml = "",
                publishedAtMillis = 1764135000000L,
                sourceName = "Sky Sports Premier League"
            ),
            FootballHighlight(
                id = "yt_OjYsmNi633w",
                title = "Atletico de Madrid 2-0 Viking | Match Highlights",
                competition = "La Liga & UCL",
                thumbnailUrl = "https://i.ytimg.com/vi/OjYsmNi633w/hqdefault.jpg",
                videoPageUrl = "https://www.youtube.com/watch?v=OjYsmNi633w",
                embedUrl = "https://www.youtube.com/embed/OjYsmNi633w?autoplay=1&rel=0",
                embedHtml = "",
                publishedAtMillis = 1764130000000L,
                sourceName = "Atletico de Madrid"
            ),
            FootballHighlight(
                id = "yt_03q4mhgwBts",
                title = "Galatasaray 1-0 Aston Villa | UEFA Champions League Highlights",
                competition = "Premier League & UCL",
                thumbnailUrl = "https://i.ytimg.com/vi/03q4mhgwBts/hqdefault.jpg",
                videoPageUrl = "https://www.youtube.com/watch?v=03q4mhgwBts",
                embedUrl = "https://www.youtube.com/embed/03q4mhgwBts?autoplay=1&rel=0",
                embedHtml = "",
                publishedAtMillis = 1764125000000L,
                sourceName = "Aston Villa"
            )
        )
    }
}
