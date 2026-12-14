package com.example.data.repository

import android.util.Log
import com.example.model.LiveMatchChannel
import com.example.model.LiveNewsBroadcast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Dynamically discovers free-to-air, public international football & live match
 * television channels from verified open IPTV directories (iptv-org Sports &
 * Free-TV/IPTV). Strictly filters out geo-blocked, adult, gambling, news, and
 * unrelated sports so the Football Hub surfaces real live match channels.
 */
class FreeFootballChannelsDirectory(
    private val httpClient: OkHttpClient = defaultHttpClient(),
    private val streamVerifier: LiveTvStreamVerifier = LiveTvStreamVerifier.shared
) {
    private val syncMutex = Mutex()

    @Volatile
    private var cachedChannels: List<LiveMatchChannel> = emptyList()

    @Volatile
    private var lastSyncedAtMs: Long = 0L

    fun getCachedChannels(): List<LiveMatchChannel> = cachedChannels

    suspend fun fetchVerifiedFootballChannels(
        existingUrls: Set<String> = emptySet(),
        existingNameKeys: Set<String> = emptySet(),
        forceRefresh: Boolean = false
    ): List<LiveMatchChannel> {
        val now = System.currentTimeMillis()
        if (!forceRefresh && lastSyncedAtMs > 0L && now - lastSyncedAtMs < CACHE_TTL_MS && cachedChannels.isNotEmpty()) {
            return cachedChannels
        }
        return syncMutex.withLock {
            val freshNow = System.currentTimeMillis()
            if (!forceRefresh && lastSyncedAtMs > 0L && freshNow - lastSyncedAtMs < CACHE_TTL_MS && cachedChannels.isNotEmpty()) {
                return@withLock cachedChannels
            }
            withContext(Dispatchers.IO) {
                val collected = ArrayList<LiveNewsBroadcast>()

                // 1. Primary: Official iptv-org Sports directory (filtered to football & matchday TV)
                for (url in SPORTS_PLAYLIST_ENDPOINTS) {
                    val parsed = fetchPlaylist(
                        playlistUrl = url,
                        countryLabel = "International Football",
                        idPrefix = "free_fb_",
                        fromSportsList = true
                    )
                    if (parsed.isNotEmpty()) {
                        collected += parsed
                        break
                    }
                }

                // 2. Secondary: Curated HD-first Free-TV/IPTV list (strictly football/soccer keywords only)
                for (url in FREE_TV_PLAYLIST_ENDPOINTS) {
                    val parsed = fetchPlaylist(
                        playlistUrl = url,
                        countryLabel = "Global Free Football",
                        idPrefix = "free_fb_ftv_",
                        fromSportsList = false
                    )
                    if (parsed.isNotEmpty()) {
                        collected += parsed
                        break
                    }
                }

                if (collected.isEmpty()) {
                    return@withContext cachedChannels
                }

                val ranked = mergeFilterAndRank(
                    remote = collected,
                    existingUrls = existingUrls,
                    existingNameKeys = existingNameKeys
                ).take(MAX_VERIFY_CANDIDATES)

                if (ranked.isEmpty()) {
                    lastSyncedAtMs = System.currentTimeMillis()
                    return@withContext emptyList()
                }

                val verified = runCatching {
                    streamVerifier.verifyMatchChannels(
                        candidates = ranked,
                        extraFallbacksProvider = { emptyList() },
                        bypassCache = forceRefresh
                    )
                }.getOrDefault(emptyList())

                // Only keep actually reachable channels when online; never flood with dead links
                val result = verified.ifEmpty { emptyList() }
                cachedChannels = result
                lastSyncedAtMs = System.currentTimeMillis()
                result
            }
        }
    }

    private fun fetchPlaylist(
        playlistUrl: String,
        countryLabel: String,
        idPrefix: String,
        fromSportsList: Boolean
    ): List<LiveNewsBroadcast> = runCatching {
        val request = Request.Builder()
            .url(playlistUrl)
            .header("User-Agent", "SilverScreenSports/1.0")
            .build()
        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                Log.w(TAG, "Football playlist HTTP ${response.code} for $playlistUrl")
                return@use emptyList()
            }
            val body = response.body?.string().orEmpty()
            PublicLiveTvPlaylistParser.parseM3uPlaylist(
                rawM3u = body,
                countryLabel = countryLabel,
                idPrefix = idPrefix,
                publisherId = "system_public"
            ).filter { isFreePublicFootballChannel(it, fromSportsList = fromSportsList) }
        }
    }.onFailure { err ->
        Log.w(TAG, "Failed to load free football playlist $playlistUrl: ${err.message}")
    }.getOrDefault(emptyList())

    companion object {
        private const val TAG = "FreeFootballDir"
        private const val CACHE_TTL_MS = 30 * 60 * 1000L
        private const val MAX_VERIFY_CANDIDATES = 48

        val shared: FreeFootballChannelsDirectory by lazy { FreeFootballChannelsDirectory() }

        private val SPORTS_PLAYLIST_ENDPOINTS = listOf(
            "https://iptv-org.github.io/iptv/categories/sports.m3u"
        )

        private val FREE_TV_PLAYLIST_ENDPOINTS = listOf(
            "https://raw.githubusercontent.com/Free-TV/IPTV/master/playlist.m3u8"
        )

        private val FOOTBALL_STRONG_KEYWORDS = listOf(
            "football", "soccer", "fútbol", "futbol", "futebol", "calcio", "fussball",
            "fußball", "fifa", "uefa", "afcon", "copa", "liga", "bundesliga", "serie a",
            "premier league", "champions", "matchday", "gol tv", "goltv", "goal",
            "real madrid", "barça", "barca", "liverpool", "chelsea", "arsenal",
            "man city", "man utd", "juventus", "ac milan", "inter tv", "roma tv",
            "ajax", "psg", "bayern", "dortmund", "sevilla", "benfica", "sporting tv",
            "celtic tv", "rangers tv", "boca", "river plate", "flamengo", "fenerbahce",
            "galatasaray", "beşiktaş", "besiktas", "caf "
        )

        private val GENERAL_SPORTS_KEYWORDS = listOf(
            "sport", "sports", "deporte", "esporte"
        )

        private val BLOCKED_OR_UNRELATED_KEYWORDS = listOf(
            "geo-blocked", "geoblocked", "not 24/7",
            "adult", "xxx", "18+", "erotic", "nsfw", "casino", "betting", "poker", "slot",
            "golf", "billiard", "snooker", "darts", "fishing", "hunting", "bowling",
            "horse racing", "equestrian", "rodeo", "chess", "esports", "e-sports",
            "gaming", "twitch", "wrestling", "wwe", "cricket", "baseball", "mlb",
            "hockey", "nhl", "tennis", "motorsport", "formula 1", "f1 ", "nascar",
            "cycling", "boxing", "mma", "ufc", "surfing", "ski ", "snowboard",
            "news", "radio", "fm ", "music", "mtv", "church", "gospel", "parliament",
            "cartoon", "kids", "anime", "movie", "cinema", "weather", "finance", "business"
        )

        fun isFreePublicFootballChannel(
            broadcast: LiveNewsBroadcast,
            fromSportsList: Boolean
        ): Boolean {
            if (!PublicLiveTvPlaylistParser.isPlayableHttpsStreamUrl(broadcast.streamUrl)) {
                return false
            }
            val haystack = "${broadcast.broadcasterName} ${broadcast.title} ${broadcast.category} ${broadcast.description}"
                .lowercase(Locale.US)
            if (BLOCKED_OR_UNRELATED_KEYWORDS.any { haystack.contains(it) }) {
                return false
            }
            // Exclude non-football American football/rugby noise unless soccer/football club match
            if ((haystack.contains("nfl") || haystack.contains("rugby")) &&
                !haystack.contains("soccer") &&
                !haystack.contains("fifa")
            ) {
                return false
            }
            if (FOOTBALL_STRONG_KEYWORDS.any { haystack.contains(it) }) {
                return true
            }
            return fromSportsList &&
                broadcast.broadcasterName.isNotBlank() &&
                GENERAL_SPORTS_KEYWORDS.any { haystack.contains(it) }
        }

        fun scoreFootballChannel(broadcast: LiveNewsBroadcast): Int {
            val text = "${broadcast.broadcasterName} ${broadcast.title}".lowercase(Locale.US)
            var score = 0
            if (text.contains("football") || text.contains("soccer") || text.contains("fútbol") ||
                text.contains("futbol") || text.contains("futebol") || text.contains("calcio") ||
                text.contains("fussball") || text.contains("fußball")
            ) {
                score += 240
            }
            if (text.contains("fifa") || text.contains("uefa") || text.contains("afcon") || text.contains("caf")) {
                score += 220
            }
            if (text.contains("real madrid") || text.contains("barça") || text.contains("barca") ||
                text.contains("liverpool") || text.contains("chelsea") || text.contains("arsenal") ||
                text.contains("juventus") || text.contains("milan") || text.contains("inter tv") ||
                text.contains("bayern") || text.contains("ajax") || text.contains("benfica") ||
                text.contains("sporting tv") || text.contains("roma tv")
            ) {
                score += 180
            }
            if (text.contains("liga") || text.contains("copa") || text.contains("champions") ||
                text.contains("bundesliga") || text.contains("serie a") || text.contains("gol") ||
                text.contains("goal") || text.contains("matchday")
            ) {
                score += 130
            }
            if (text.contains("sport")) score += 60
            if (text.contains("1080") || text.contains("720")) score += 35
            return score
        }

        fun toMatchChannel(broadcast: LiveNewsBroadcast): LiveMatchChannel {
            val name = broadcast.broadcasterName.ifBlank { broadcast.title }.trim()
            val lower = name.lowercase(Locale.US)
            val isPureFootball = FOOTBALL_STRONG_KEYWORDS.any { lower.contains(it) }
            val safeId = if (broadcast.id.startsWith("free_", ignoreCase = true)) {
                broadcast.id
            } else {
                "free_fb_${broadcast.id}"
            }
            return LiveMatchChannel(
                id = safeId,
                publisherId = "system_public",
                matchTitle = if (isPureFootball) "$name — Free Live Football" else "$name — Free Live Sports & Matches",
                competition = if (isPureFootball) "Free Public Football TV" else "Free Public Sports TV",
                homeTeam = name.take(22),
                awayTeam = if (isPureFootball) "Football Live" else "Matchday Live",
                streamUrl = broadcast.streamUrl,
                qualityLabel = broadcast.qualityLabel.ifBlank { "HD Live" },
                kickoffInfo = "FREE LIVE TV",
                liveNow = true,
                active = true
            )
        }

        fun mergeFilterAndRank(
            remote: List<LiveNewsBroadcast>,
            existingUrls: Set<String> = emptySet(),
            existingNameKeys: Set<String> = emptySet()
        ): List<LiveMatchChannel> {
            val normalizedUrls = existingUrls.map { it.trim().lowercase(Locale.US) }.toSet()
            val deduped = PublicLiveTvPlaylistParser.deduplicateBroadcasts(remote)
                .filterNot { item ->
                    val urlKey = item.streamUrl.trim().lowercase(Locale.US)
                    val nameKey = PublicLiveTvPlaylistParser.normalizedChannelKey(item.broadcasterName.ifBlank { item.title })
                    urlKey in normalizedUrls || nameKey in existingNameKeys
                }
            return deduped
                .sortedByDescending { scoreFootballChannel(it) }
                .map { toMatchChannel(it) }
        }

        private fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }
}
