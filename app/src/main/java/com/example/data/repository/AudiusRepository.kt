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
import java.util.Locale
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

            val fetched = ArrayList<AudiusTrack>()
            var lastError: Exception? = null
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
                    if (cleanGenre == null) {
                        val afrobeatsUrl =
                            "$host/v1/tracks/search?query=${Uri.encode("Afrobeats")}&app_name=${Uri.encode(APP_NAME)}&limit=15"
                        val eastAfricaUrl =
                            "$host/v1/tracks/search?query=${Uri.encode("Uganda")}&app_name=${Uri.encode(APP_NAME)}&limit=10"
                        val afroTracks = runCatching { executeAndParseTracks(afrobeatsUrl, host) }.getOrDefault(emptyList())
                        val ugandaTracks = runCatching { executeAndParseTracks(eastAfricaUrl, host) }.getOrDefault(emptyList())
                        val combined = (ugandaTracks + afroTracks + tracks).distinctBy { it.id }
                        if (combined.isNotEmpty()) {
                            fetched.addAll(combined)
                            break
                        }
                    } else if (tracks.isNotEmpty()) {
                        fetched.addAll(tracks)
                        break
                    } else {
                        val fallbackSearchUrl =
                            "$host/v1/tracks/search?query=${Uri.encode(cleanGenre)}&app_name=${Uri.encode(APP_NAME)}&limit=$limit"
                        val searchTracks = executeAndParseTracks(fallbackSearchUrl, host)
                        if (searchTracks.isNotEmpty()) {
                            fetched.addAll(searchTracks)
                            break
                        }
                    }
                } catch (err: Exception) {
                    lastError = err
                    Log.w(TAG, "Audius host $host failed for trending($cleanGenre): ${err.message}")
                }
            }

            if (fetched.isEmpty() && lastError != null) {
                throw lastError
            }
            fetched.distinctBy { it.id }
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
            val fetched = ArrayList<AudiusTrack>()
            var lastError: Exception? = null
            for (host in hosts) {
                try {
                    val url =
                        "$host/v1/tracks/search?query=${Uri.encode(cleanQuery)}&app_name=${Uri.encode(APP_NAME)}&limit=$limit"
                    val tracks = executeAndParseTracks(url, host)
                    if (tracks.isNotEmpty()) {
                        fetched.addAll(tracks)
                        break
                    }
                } catch (err: Exception) {
                    lastError = err
                    Log.w(TAG, "Audius search failed on $host: ${err.message}")
                }
            }

            if (fetched.isEmpty() && lastError != null) {
                throw lastError
            }
            fetched.distinctBy { it.id }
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
            .take(5)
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
            }.take(4)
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
        private const val DEFAULT_LIMIT = 40
        private const val USER_AGENT = "Mozilla/5.0 (Linux; Android 14) SilverScreen/1.1"

        private val BACKUP_AUDIUS_HOSTS = listOf(
            "https://api.audius.co",
            "https://discoveryprovider.audius.co",
            "https://discoveryprovider2.audius.co",
            "https://discoveryprovider3.audius.co"
        )

        fun buildCandidateStreamUrls(trackId: String, currentStreamUrl: String): List<String> {
            val cleanUrl = currentStreamUrl.trim()
            val rawId = trackId.removePrefix("audius_").trim()
            val looksLikeAudius = !trackId.startsWith("curator_") &&
                !trackId.startsWith("archive_") &&
                (cleanUrl.contains("/v1/tracks/") || cleanUrl.contains("audius", ignoreCase = true))

            if (!looksLikeAudius || rawId.isBlank()) {
                return listOfNotNull(cleanUrl.takeIf { it.isNotBlank() })
            }

            return buildList {
                add("$PRIMARY_API_HOST/v1/tracks/$rawId/stream?app_name=$APP_NAME")
                if (cleanUrl.isNotBlank()) add(cleanUrl)
                BACKUP_AUDIUS_HOSTS.forEach { host ->
                    add("$host/v1/tracks/$rawId/stream?app_name=$APP_NAME")
                }
            }.distinct()
        }

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .followRedirects(true)
            .followSslRedirects(true)
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(18, TimeUnit.SECONDS)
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
