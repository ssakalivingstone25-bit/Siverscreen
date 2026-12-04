package com.example.data.repository

import android.net.Uri
import android.util.Log
import com.example.model.AudiusTrack
import com.example.model.MusicGenreFilter
import com.example.model.MusicVideoItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Keyless live media repository querying Internet Archive (archive.org) for full-length
 * streamable & downloadable MP3 audio (Country classics like Kenny Rogers, Don Williams,
 * Jim Reeves, Dolly Parton, Gospel, Reggae, World) and MP4 music videos.
 */
class ArchiveMediaRepository(
    private val httpClient: OkHttpClient = defaultClient()
) {
    data class SearchItemSummary(
        val identifier: String,
        val title: String,
        val creator: String,
        val downloads: Long
    )

    suspend fun fetchAudioByGenre(
        genre: MusicGenreFilter,
        limit: Int = 24
    ): List<AudiusTrack> = withContext(Dispatchers.IO) {
        val luceneQuery = when (genre) {
            MusicGenreFilter.COUNTRY ->
                """mediatype:audio AND (format:"VBR MP3" OR format:MP3) AND ("Kenny Rogers" OR "Don Williams" OR "Jim Reeves" OR "Dolly Parton" OR "Alan Jackson" OR "country music")"""
            MusicGenreFilter.GOSPEL ->
                """mediatype:audio AND (format:"VBR MP3" OR format:MP3) AND (gospel OR hymn OR "Don Moen" OR worship)"""
            MusicGenreFilter.REGGAE ->
                """mediatype:audio AND (format:"VBR MP3" OR format:MP3) AND (reggae OR "Lucky Dube" OR "Bob Marley" OR roots)"""
            MusicGenreFilter.AFROBEATS ->
                """mediatype:audio AND (format:"VBR MP3" OR format:MP3) AND (uganda OR afrobeat OR kampala OR "east africa")"""
            MusicGenreFilter.RNB ->
                """mediatype:audio AND (format:"VBR MP3" OR format:MP3) AND (soul OR "r&b" OR motown OR ballad)"""
            MusicGenreFilter.TRENDING ->
                """mediatype:audio AND (format:"VBR MP3" OR format:MP3) AND ("Kenny Rogers" OR "Don Williams" OR "Jim Reeves" OR "afrobeat")"""
            else ->
                """mediatype:audio AND (format:"VBR MP3" OR format:MP3) AND (${escapeLuceneTerm(genre.label)})"""
        }
        val genreLabel = if (genre == MusicGenreFilter.TRENDING) "Classic & Country" else genre.label
        fetchAudioFromSearch(luceneQuery = luceneQuery, fallbackGenre = genreLabel, limit = limit)
    }

    suspend fun searchAudioTracks(
        query: String,
        limit: Int = 24
    ): List<AudiusTrack> = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.isBlank()) return@withContext emptyList()
        val escaped = escapeLuceneTerm(clean)
        val luceneQuery = """mediatype:audio AND (format:"VBR MP3" OR format:MP3) AND ($escaped)"""
        fetchAudioFromSearch(luceneQuery = luceneQuery, fallbackGenre = "Music", limit = limit)
    }

    suspend fun fetchMusicVideos(
        query: String = "",
        limit: Int = 16
    ): List<MusicVideoItem> = withContext(Dispatchers.IO) {
        val clean = query.trim()
        val luceneQuery = if (clean.isBlank()) {
            """mediatype:movies AND (format:"MPEG4" OR format:"h.264" OR format:"512Kb MPEG4") AND ("music video" OR "live concert" OR "country music" OR "afrobeat")"""
        } else {
            val escaped = escapeLuceneTerm(clean)
            """mediatype:movies AND (format:"MPEG4" OR format:"h.264" OR format:"512Kb MPEG4") AND ($escaped) AND (music OR song OR concert OR video OR band)"""
        }
        val items = runCatching { querySearchItems(luceneQuery, rows = 8) }.getOrDefault(emptyList())
        if (items.isEmpty()) return@withContext emptyList()

        coroutineScope {
            items.take(6).map { item ->
                async {
                    runCatching {
                        val metaJson = fetchMetadataJson(item.identifier)
                        parseItemMusicVideos(metaJson, item)
                    }.getOrDefault(emptyList())
                }
            }.awaitAll().flatten()
        }.distinctBy { it.streamUrl }.take(limit)
    }

    private suspend fun fetchAudioFromSearch(
        luceneQuery: String,
        fallbackGenre: String,
        limit: Int
    ): List<AudiusTrack> {
        val items = runCatching { querySearchItems(luceneQuery, rows = 8) }.getOrDefault(emptyList())
        if (items.isEmpty()) return emptyList()

        return coroutineScope {
            items.take(5).map { item ->
                async {
                    runCatching {
                        val metaJson = fetchMetadataJson(item.identifier)
                        parseItemAudioTracks(metaJson, item, fallbackGenre)
                    }.getOrDefault(emptyList())
                }
            }.awaitAll().flatten()
        }.distinctBy { it.streamUrl }.take(limit)
    }

    private fun querySearchItems(luceneQuery: String, rows: Int): List<SearchItemSummary> {
        val url = Uri.Builder()
            .scheme("https")
            .authority("archive.org")
            .path("advancedsearch.php")
            .appendQueryParameter("q", luceneQuery)
            .appendQueryParameter("fl[]", "identifier")
            .appendQueryParameter("fl[]", "title")
            .appendQueryParameter("fl[]", "creator")
            .appendQueryParameter("fl[]", "downloads")
            .appendQueryParameter("sort[]", "downloads desc")
            .appendQueryParameter("rows", rows.toString())
            .appendQueryParameter("output", "json")
            .build()
            .toString()

        val req = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .header("User-Agent", USER_AGENT)
            .build()

        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                Log.w(TAG, "Archive search HTTP ${resp.code}")
                return emptyList()
            }
            val body = resp.body?.string().orEmpty()
            if (body.isBlank()) return emptyList()
            return parseSearchResponse(body)
        }
    }

    private fun fetchMetadataJson(identifier: String): String {
        val url = "https://archive.org/metadata/${Uri.encode(identifier)}"
        val req = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .header("User-Agent", USER_AGENT)
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return ""
            return resp.body?.string().orEmpty()
        }
    }

    companion object {
        private const val TAG = "ArchiveMediaRepo"
        private const val USER_AGENT = "SilverScreenAndroid/1.1"

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(18, TimeUnit.SECONDS)
            .build()

        private fun escapeLuceneTerm(raw: String): String {
            val cleaned = raw.replace("\"", " ").trim()
            return "\"$cleaned\""
        }

        fun parseSearchResponse(jsonString: String): List<SearchItemSummary> {
            val root = JSONObject(jsonString)
            val docs = root.optJSONObject("response")?.optJSONArray("docs") ?: return emptyList()
            return buildList {
                for (i in 0 until docs.length()) {
                    val doc = docs.optJSONObject(i) ?: continue
                    val id = doc.optString("identifier", "").trim()
                    if (id.isBlank()) continue
                    val title = extractStringOrFirst(doc, "title").ifBlank { id }
                    val creator = extractStringOrFirst(doc, "creator")
                    val downloads = doc.optLong("downloads", 0L).coerceAtLeast(0L)
                    add(SearchItemSummary(id, title, creator, downloads))
                }
            }
        }

        fun parseItemAudioTracks(
            metadataJson: String,
            summary: SearchItemSummary,
            fallbackGenre: String = "Music"
        ): List<AudiusTrack> {
            if (metadataJson.isBlank()) return emptyList()
            val root = JSONObject(metadataJson)
            val metadata = root.optJSONObject("metadata")
            val files: JSONArray = root.optJSONArray("files") ?: return emptyList()
            val itemArtist = extractStringOrFirst(metadata, "creator")
                .ifBlank { summary.creator }
                .ifBlank { "Classic Artist" }
            val itemTitle = extractStringOrFirst(metadata, "title").ifBlank { summary.title }
            val artworkUrl = "https://archive.org/services/img/${Uri.encode(summary.identifier)}"

            val candidateFiles = buildList {
                for (i in 0 until files.length()) {
                    val f = files.optJSONObject(i) ?: continue
                    val name = f.optString("name", "").trim()
                    if (name.isBlank()) continue
                    val lower = name.lowercase(Locale.US)
                    if (!lower.endsWith(".mp3") && !lower.endsWith(".m4a")) continue
                    if (lower.contains("_sample") || lower.contains("preview")) continue
                    val size = f.optString("size", "").toLongOrNull() ?: f.optLong("size", 0L)
                    if (size in 1L..80_000L) continue

                    val trackTitle = f.optString("title", "").trim()
                        .ifBlank {
                            name.substringAfterLast('/')
                                .substringBeforeLast('.')
                                .replace('_', ' ')
                                .replace(Regex("^\\d+\\s*[-.]?\\s*"), "")
                                .trim()
                        }
                        .ifBlank { itemTitle }
                    val trackArtist = f.optString("artist", "").trim()
                        .ifBlank { f.optString("creator", "").trim() }
                        .ifBlank { itemArtist }
                    val durationSec = parseDurationSeconds(f.optString("length", ""))
                    val streamUrl = buildDownloadUrl(summary.identifier, name)
                    val stableId = "archive_audio_${summary.identifier}_${name.hashCode().toUInt()}"
                    add(
                        AudiusTrack(
                            id = stableId,
                            title = trackTitle,
                            artistName = trackArtist,
                            isArtistVerified = true,
                            genre = fallbackGenre,
                            durationSeconds = durationSec,
                            playCount = summary.downloads,
                            artworkUrl = artworkUrl,
                            streamUrl = streamUrl
                        )
                    )
                }
            }

            // Prefer one clean set per item (limit 6 per collection so one album doesn't crowd search)
            return candidateFiles.distinctBy { it.title.lowercase(Locale.US) }.take(6)
        }

        fun parseItemMusicVideos(
            metadataJson: String,
            summary: SearchItemSummary
        ): List<MusicVideoItem> {
            if (metadataJson.isBlank()) return emptyList()
            val root = JSONObject(metadataJson)
            val metadata = root.optJSONObject("metadata")
            val files: JSONArray = root.optJSONArray("files") ?: return emptyList()
            val artist = extractStringOrFirst(metadata, "creator")
                .ifBlank { summary.creator }
                .ifBlank { "Live Performance" }
            val itemTitle = extractStringOrFirst(metadata, "title").ifBlank { summary.title }
            val thumbUrl = "https://archive.org/services/img/${Uri.encode(summary.identifier)}"

            return buildList {
                for (i in 0 until files.length()) {
                    val f = files.optJSONObject(i) ?: continue
                    val name = f.optString("name", "").trim()
                    if (name.isBlank()) continue
                    val lower = name.lowercase(Locale.US)
                    if (!lower.endsWith(".mp4")) continue
                    val size = f.optString("size", "").toLongOrNull() ?: f.optLong("size", 0L)
                    if (size in 1L..200_000L) continue

                    val videoTitle = f.optString("title", "").trim()
                        .ifBlank {
                            if (files.length() <= 12) itemTitle else {
                                name.substringAfterLast('/')
                                    .substringBeforeLast('.')
                                    .replace('_', ' ')
                                    .trim()
                            }
                        }
                        .ifBlank { itemTitle }
                    val durationSec = parseDurationSeconds(f.optString("length", ""))
                    val streamUrl = buildDownloadUrl(summary.identifier, name)
                    val stableId = "archive_video_${summary.identifier}_${name.hashCode().toUInt()}"
                    add(
                        MusicVideoItem(
                            id = stableId,
                            title = videoTitle,
                            artistName = artist,
                            category = "Music Video",
                            durationSeconds = durationSec,
                            downloadsCount = summary.downloads,
                            thumbnailUrl = thumbUrl,
                            streamUrl = streamUrl
                        )
                    )
                }
            }.take(2)
        }

        internal fun buildDownloadUrl(identifier: String, fileName: String): String {
            val encodedPath = fileName.trimStart('/').split('/').joinToString("/") { segment ->
                Uri.encode(segment)
            }
            return "https://archive.org/download/${Uri.encode(identifier)}/$encodedPath"
        }

        internal fun parseDurationSeconds(raw: String): Int {
            val clean = raw.trim()
            if (clean.isBlank()) return 0
            clean.toDoubleOrNull()?.let { return it.toInt().coerceAtLeast(0) }
            val parts = clean.split(':').mapNotNull { it.trim().toIntOrNull() }
            return when (parts.size) {
                2 -> (parts[0] * 60 + parts[1]).coerceAtLeast(0)
                3 -> (parts[0] * 3600 + parts[1] * 60 + parts[2]).coerceAtLeast(0)
                else -> 0
            }
        }

        private fun extractStringOrFirst(obj: JSONObject?, key: String): String {
            if (obj == null || obj.isNull(key)) return ""
            val arr = obj.optJSONArray(key)
            if (arr != null && arr.length() > 0) {
                return arr.optString(0, "").trim()
            }
            return obj.optString(key, "").trim()
        }
    }
}
