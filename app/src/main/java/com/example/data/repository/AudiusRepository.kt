package com.example.data.repository

import android.net.Uri
import android.util.Log
import com.example.model.AudiusTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Keyless real-time music catalog repository powered by Audius Public Discovery REST API.
 * Uses `?app_name=SilverScreen` (no developer API key required for public reads & audio streaming).
 */
class AudiusRepository(
    private val httpClient: OkHttpClient = defaultClient()
) {
    @Volatile
    private var cachedDiscoveryHosts: List<String> = emptyList()

    suspend fun fetchTrendingTracks(
        genreParam: String? = null,
        limit: Int = DEFAULT_LIMIT
    ): Result<List<AudiusTrack>> = withContext(Dispatchers.IO) {
        runCatching {
            val hosts = resolveCandidateHosts()
            val cleanGenre = genreParam?.trim()?.takeIf { it.isNotBlank() }

            var lastError: Throwable? = null
            for (host in hosts) {
                try {
                    val trendingUrl = buildString {
                        append(host)
                        append("/v1/tracks/trending?app_name=")
                        append(Uri.encode(APP_NAME))
                        append("&limit=").append(limit)
                        if (cleanGenre != null) {
                            append("&genre=").append(Uri.encode(cleanGenre))
                        }
                    }
                    val tracks = executeAndParseTracks(trendingUrl, host)
                    if (tracks.isNotEmpty()) {
                        return@runCatching tracks
                    }

                    // Some regional/sub-genres (e.g., Afrobeats) have fuller results on /v1/tracks/search
                    if (cleanGenre != null) {
                        val fallbackSearchUrl =
                            "$host/v1/tracks/search?query=${Uri.encode(cleanGenre)}&app_name=${Uri.encode(APP_NAME)}&limit=$limit"
                        val searchTracks = executeAndParseTracks(fallbackSearchUrl, host)
                        if (searchTracks.isNotEmpty()) {
                            return@runCatching searchTracks
                        }
                    }
                } catch (err: Exception) {
                    lastError = err
                    Log.w(TAG, "Audius host $host failed for trending($cleanGenre): ${err.message}")
                }
            }
            throw (lastError ?: IOException("Unable to load Audius music right now."))
        }
    }

    suspend fun searchTracks(
        query: String,
        limit: Int = DEFAULT_LIMIT
    ): Result<List<AudiusTrack>> = withContext(Dispatchers.IO) {
        val cleanQuery = query.trim()
        if (cleanQuery.isBlank()) {
            return@withContext fetchTrendingTracks(genreParam = null, limit = limit)
        }
        runCatching {
            val hosts = resolveCandidateHosts()
            var lastError: Throwable? = null
            for (host in hosts) {
                try {
                    val url =
                        "$host/v1/tracks/search?query=${Uri.encode(cleanQuery)}&app_name=${Uri.encode(APP_NAME)}&limit=$limit"
                    val tracks = executeAndParseTracks(url, host)
                    return@runCatching tracks
                } catch (err: Exception) {
                    lastError = err
                    Log.w(TAG, "Audius search failed on $host: ${err.message}")
                }
            }
            throw (lastError ?: IOException("Unable to search Audius music right now."))
        }
    }

    private fun resolveCandidateHosts(): List<String> {
        val discovered = cachedDiscoveryHosts.ifEmpty {
            fetchHealthyDiscoveryNodes().also { nodes ->
                if (nodes.isNotEmpty()) cachedDiscoveryHosts = nodes
            }
        }
        return (listOf(PRIMARY_API_HOST) + discovered)
            .map { it.trim().trimEnd('/') }
            .filter { it.startsWith("https://") }
            .distinct()
            .take(4)
    }

    private fun fetchHealthyDiscoveryNodes(): List<String> = runCatching {
        val req = Request.Builder()
            .url(PRIMARY_API_HOST)
            .header("Accept", "application/json")
            .header("User-Agent", USER_AGENT)
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return emptyList()
            val body = resp.body?.string().orEmpty()
            val arr = JSONObject(body).optJSONArray("data") ?: return emptyList()
            buildList {
                for (i in 0 until arr.length()) {
                    val url = arr.optString(i).trim().trimEnd('/')
                    if (url.startsWith("https://")) add(url)
                }
            }.take(5)
        }
    }.getOrDefault(emptyList())

    private fun executeAndParseTracks(url: String, hostBaseUrl: String): List<AudiusTrack> {
        val req = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .header("User-Agent", USER_AGENT)
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IOException("Audius HTTP ${resp.code}")
            }
            val body = resp.body?.string().orEmpty()
            if (body.isBlank()) throw IOException("Empty Audius response")
            return parseTracksJson(body, hostBaseUrl)
        }
    }

    companion object {
        private const val TAG = "AudiusRepository"
        const val PRIMARY_API_HOST = "https://api.audius.co"
        const val APP_NAME = "SilverScreen"
        private const val DEFAULT_LIMIT = 30
        private const val USER_AGENT = "SilverScreenAndroid/1.1"

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()

        private fun JSONObject.safeOptString(key: String): String =
            if (isNull(key)) "" else optString(key, "").trim()

        fun parseTracksJson(
            jsonString: String,
            hostBaseUrl: String = PRIMARY_API_HOST
        ): List<AudiusTrack> {
            val cleanHost = hostBaseUrl.trim().trimEnd('/').ifBlank { PRIMARY_API_HOST }
            val root = JSONObject(jsonString)
            val dataArray: JSONArray = root.optJSONArray("data") ?: return emptyList()

            return buildList {
                for (i in 0 until dataArray.length()) {
                    val item = dataArray.optJSONObject(i) ?: continue
                    val id = item.safeOptString("id")
                    val title = item.safeOptString("title")
                    if (id.isBlank() || title.isBlank()) continue
                    if (item.optBoolean("is_streamable", true).not()) continue

                    val userObj = item.optJSONObject("user")
                    val artistName = userObj?.safeOptString("name").orEmpty()
                        .ifBlank { userObj?.safeOptString("handle").orEmpty() }
                        .ifBlank { "Independent Artist" }
                    val artistHandle = userObj?.safeOptString("handle").orEmpty()
                    val isVerified = userObj?.optBoolean("is_verified", false) ?: false

                    val artworkObj = item.optJSONObject("artwork")
                    val artworkUrl = listOf("480x480", "1000x1000", "150x150")
                        .firstNotNullOfOrNull { key ->
                            artworkObj?.safeOptString(key)?.takeIf { it.startsWith("https://") }
                        }.orEmpty()

                    val streamUrl = "$cleanHost/v1/tracks/$id/stream?app_name=$APP_NAME"
                    add(
                        AudiusTrack(
                            id = id,
                            title = title,
                            artistName = artistName,
                            artistHandle = artistHandle,
                            isArtistVerified = isVerified,
                            genre = item.safeOptString("genre"),
                            mood = item.safeOptString("mood"),
                            durationSeconds = item.optInt("duration", 0).coerceAtLeast(0),
                            playCount = item.optLong("play_count", 0L).coerceAtLeast(0L),
                            favoriteCount = item.optLong("favorite_count", 0L).coerceAtLeast(0L),
                            artworkUrl = artworkUrl,
                            streamUrl = streamUrl,
                            permalink = item.safeOptString("permalink")
                        )
                    )
                }
            }
        }
    }
}
