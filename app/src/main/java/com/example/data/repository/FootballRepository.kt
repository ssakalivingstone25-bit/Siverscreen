package com.example.data.repository

import com.example.model.FootballLeagueOption
import com.example.model.FootballMatch
import com.example.model.FootballMatchDetailHelpers
import com.example.model.FootballMatchSummary
import com.example.model.FootballMatchSummaryParser
import com.example.model.FootballScoreParser
import com.example.model.FootballStandingRow
import com.example.model.MatchStatusPhase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

data class FootballLeagueSnapshot(
    val matches: List<FootballMatch>,
    val standings: List<FootballStandingRow>,
    val fetchedAtMillis: Long
)

private data class CachedMatchSummaryEntry(
    val summary: FootballMatchSummary,
    val fetchedAtMillis: Long
)

class FootballRepository(
    private val httpClient: OkHttpClient = defaultFootballHttpClient()
) {
    private val cacheMutex = Mutex()
    private val leagueCache = HashMap<String, FootballLeagueSnapshot>()
    private val summaryCache = HashMap<String, CachedMatchSummaryEntry>()

    suspend fun getLeagueData(
        league: FootballLeagueOption,
        forceRefresh: Boolean = false
    ): Result<FootballLeagueSnapshot> {
        val now = System.currentTimeMillis()
        if (!forceRefresh) {
            cacheMutex.withLock {
                val cached = leagueCache[league.apiCode]
                if (cached != null && now - cached.fetchedAtMillis < LIVE_CACHE_TTL_MS) {
                    return Result.success(cached)
                }
            }
        }

        return withContext(Dispatchers.IO) {
            runCatching {
                val scoreboardUrl =
                    "https://site.api.espn.com/apis/site/v2/sports/soccer/${league.apiCode}/scoreboard"
                val scoreboardJson = executeGet(scoreboardUrl)
                val matches = FootballScoreParser.parseScoreboard(
                    rawJson = scoreboardJson,
                    leagueCode = league.apiCode,
                    fallbackLeagueName = league.label
                )

                val standings = if (league.supportsStandings) {
                    runCatching {
                        val standingsUrl =
                            "https://site.api.espn.com/apis/v2/sports/soccer/${league.apiCode}/standings"
                        FootballScoreParser.parseStandings(executeGet(standingsUrl))
                    }.getOrDefault(emptyList())
                } else {
                    emptyList()
                }

                val snapshot = FootballLeagueSnapshot(
                    matches = matches,
                    standings = standings,
                    fetchedAtMillis = System.currentTimeMillis()
                )
                cacheMutex.withLock {
                    leagueCache[league.apiCode] = snapshot
                }
                snapshot
            }.recoverCatching { err ->
                val fallback = cacheMutex.withLock { leagueCache[league.apiCode] }
                fallback ?: throw err
            }
        }
    }

    /**
     * Lightweight real-time scoreboard fetch used for background & foreground goal radar polling.
     */
    suspend fun getScoreboardByLeagueCode(leagueCode: String): Result<List<FootballMatch>> {
        val cleanCode = leagueCode.trim().ifBlank { FootballLeagueOption.TOP_MATCHES.apiCode }
        val fallbackLabel = FootballLeagueOption.entries
            .firstOrNull { it.apiCode.equals(cleanCode, ignoreCase = true) }
            ?.label
            ?: cleanCode.uppercase()
        return withContext(Dispatchers.IO) {
            runCatching {
                val scoreboardUrl =
                    "https://site.api.espn.com/apis/site/v2/sports/soccer/$cleanCode/scoreboard"
                val scoreboardJson = executeGet(scoreboardUrl)
                FootballScoreParser.parseScoreboard(
                    rawJson = scoreboardJson,
                    leagueCode = cleanCode,
                    fallbackLeagueName = fallbackLabel
                )
            }
        }
    }

    suspend fun getMatchSummary(
        match: FootballMatch,
        cachedStandings: List<FootballStandingRow> = emptyList(),
        forceRefresh: Boolean = false
    ): Result<FootballMatchSummary> {
        val now = System.currentTimeMillis()
        val ttl = if (match.phase == MatchStatusPhase.LIVE) MATCH_LIVE_CACHE_TTL_MS else MATCH_STATIC_CACHE_TTL_MS
        val cacheKey = "${match.leagueCode}_${match.id}"
        if (!forceRefresh) {
            cacheMutex.withLock {
                val cached = summaryCache[cacheKey]
                if (cached != null && now - cached.fetchedAtMillis < ttl) {
                    return Result.success(cached.summary)
                }
            }
        }

        return withContext(Dispatchers.IO) {
            runCatching {
                val resolvedLeague = FootballMatchDetailHelpers.resolveLeagueCodeForMatch(match)
                val summaryJson = runCatching {
                    val primaryUrl =
                        "https://site.api.espn.com/apis/site/v2/sports/soccer/$resolvedLeague/summary?event=${match.id}"
                    executeGet(primaryUrl)
                }.getOrElse {
                    if (resolvedLeague != "all") {
                        val fallbackUrl =
                            "https://site.api.espn.com/apis/site/v2/sports/soccer/all/summary?event=${match.id}"
                        executeGet(fallbackUrl)
                    } else {
                        throw it
                    }
                }

                val standingsOption = FootballMatchDetailHelpers.resolveStandingsLeagueOption(match)
                val resolvedStandings = when {
                    cachedStandings.isNotEmpty() && !match.leagueCode.equals("all", ignoreCase = true) -> cachedStandings
                    standingsOption != null -> {
                        val cachedFromLeague = cacheMutex.withLock { leagueCache[standingsOption.apiCode]?.standings }
                        if (!cachedFromLeague.isNullOrEmpty() && !forceRefresh) {
                            cachedFromLeague
                        } else {
                            runCatching {
                                val standingsUrl =
                                    "https://site.api.espn.com/apis/v2/sports/soccer/${standingsOption.apiCode}/standings"
                                FootballScoreParser.parseStandings(executeGet(standingsUrl))
                            }.getOrDefault(cachedStandings)
                        }
                    }
                    else -> cachedStandings
                }

                val parsed = FootballMatchSummaryParser.parseMatchSummary(
                    rawJson = summaryJson,
                    fallbackMatch = match,
                    standings = resolvedStandings
                )
                cacheMutex.withLock {
                    summaryCache[cacheKey] = CachedMatchSummaryEntry(
                        summary = parsed,
                        fetchedAtMillis = System.currentTimeMillis()
                    )
                }
                parsed
            }.recoverCatching { err ->
                val fallback = cacheMutex.withLock { summaryCache[cacheKey]?.summary }
                fallback ?: throw err
            }
        }
    }

    private fun executeGet(url: String): String {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "SilverScreen-Android/1.0")
            .header("Accept", "application/json")
            .get()
            .build()
        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("Match center unavailable (${response.code})")
            }
            return response.body?.string().orEmpty()
        }
    }

    companion object {
        private const val LIVE_CACHE_TTL_MS = 45_000L
        private const val MATCH_LIVE_CACHE_TTL_MS = 20_000L
        private const val MATCH_STATIC_CACHE_TTL_MS = 60_000L

        fun defaultFootballHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()
    }
}
