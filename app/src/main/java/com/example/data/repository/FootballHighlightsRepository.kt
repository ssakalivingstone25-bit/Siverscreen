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
            channelId = "UCG5q-xMRi_hxHag-K3Vd2eA",
            competitionLabel = "Premier League",
            sourceName = "Premier League Official"
        ),
        YouTubeChannelFeed(
            channelId = "UCANINwivt8ZgL6o6vL107mA",
            competitionLabel = "La Liga",
            sourceName = "LALIGA Official"
        ),
        YouTubeChannelFeed(
            channelId = "UCB_SLxckZxCVJDeCBJ29dIg",
            competitionLabel = "Serie A",
            sourceName = "Serie A Official"
        ),
        YouTubeChannelFeed(
            channelId = "UC6MubmmJ9Y2-VfB0cR_gYrw",
            competitionLabel = "Bundesliga",
            sourceName = "Bundesliga Official"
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
                    val scoreBatJob = async {
                        runCatching {
                            val raw = executeGet(SCOREBAT_FREE_API_URL, accept = "application/json")
                            FootballHighlightsParser.parseScoreBatJson(raw)
                        }.getOrDefault(emptyList())
                    }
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
                    val allLists = listOf(scoreBatJob.await()) + youtubeJobs.awaitAll()
                    FootballHighlightsParser.deduplicateAndSort(allLists.flatten())
                }

                if (combined.isEmpty()) {
                    val existing = cacheMutex.withLock { cachedHighlights }
                    if (existing.isNotEmpty()) return@runCatching existing
                    throw IllegalStateException("No public match highlights reachable right now.")
                }

                cacheMutex.withLock {
                    cachedHighlights = combined
                    lastFetchedAtMillis = System.currentTimeMillis()
                }
                combined
            }.recoverCatching { err ->
                val fallback = cacheMutex.withLock { cachedHighlights }
                if (fallback.isNotEmpty()) fallback else throw err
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
    }
}
