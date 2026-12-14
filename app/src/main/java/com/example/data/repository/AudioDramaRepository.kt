package com.example.data.repository

import android.util.Log
import android.util.Xml
import com.example.model.LocalAudioItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.io.StringReader
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.TimeUnit

enum class AudioDramaCategory(val label: String, val searchQuery: String) {
    ALL("All Stories", "audio drama"),
    AFRICAN("African Stories", "african stories"),
    MYSTERY("Mystery & Thriller", "mystery audio drama"),
    SCIFI("Sci-Fi & Classic", "sci-fi audio drama"),
    COMEDY("Comedy Drama", "comedy audio drama"),
    KIDS("Kids Bedtime", "kids bedtime stories")
}

data class AudioDramaShow(
    val id: String,
    val title: String,
    val author: String,
    val genre: String,
    val category: AudioDramaCategory,
    val artworkUrl: String,
    val feedUrl: String,
    val episodeCount: Int,
    val sourceLabel: String
)

data class AudioDramaEpisode(
    val id: String,
    val showTitle: String,
    val author: String,
    val title: String,
    val description: String,
    val audioUrl: String,
    val durationMs: Long,
    val durationLabel: String,
    val pubDate: String
) {
    fun toLocalAudioItem(): LocalAudioItem = LocalAudioItem(
        id = id,
        title = title.ifBlank { showTitle },
        artist = "$showTitle • $author",
        contentUri = audioUrl,
        durationMs = durationMs.coerceAtLeast(0L),
        sizeBytes = 0L,
        createdAtMs = System.currentTimeMillis(),
        sourceLabel = "Audio Drama • Low Data",
        album = showTitle
    )
}

data class AudioDramasUiState(
    val shows: List<AudioDramaShow> = emptyList(),
    val selectedCategory: AudioDramaCategory = AudioDramaCategory.ALL,
    val searchQuery: String = "",
    val isLoadingShows: Boolean = false,
    val activeShow: AudioDramaShow? = null,
    val episodes: List<AudioDramaEpisode> = emptyList(),
    val isLoadingEpisodes: Boolean = false,
    val episodesError: String? = null,
    val errorMessage: String? = null,
    val lastUpdatedLabel: String? = null
)

/**
 * Fetches 100% real, free, low-data audio dramas, storytelling podcasts, and public-domain
 * dramatic readings from keyless public HTTPS APIs (Apple iTunes Search API + LibriVox API)
 * and parses each show's real RSS feed for playable MP3 episodes.
 */
class AudioDramaRepository(
    private val httpClient: OkHttpClient = defaultHttpClient()
) {
    private val syncMutex = Mutex()
    private val _state = MutableStateFlow(AudioDramasUiState())
    val state: StateFlow<AudioDramasUiState> = _state.asStateFlow()

    private val showsByCategoryCache = mutableMapOf<AudioDramaCategory, List<AudioDramaShow>>()
    private val episodeCache = mutableMapOf<String, List<AudioDramaEpisode>>()

    suspend fun ensureLoaded(category: AudioDramaCategory = _state.value.selectedCategory, forceRefresh: Boolean = false) {
        val cached = showsByCategoryCache[category]
        if (!forceRefresh && !cached.isNullOrEmpty()) {
            _state.value = _state.value.copy(
                selectedCategory = category,
                shows = cached,
                isLoadingShows = false,
                errorMessage = null,
                lastUpdatedLabel = "${cached.size} real audio drama shows • Low data (~30 MB/hr)"
            )
            return
        }
        syncMutex.withLock {
            val freshCached = showsByCategoryCache[category]
            if (!forceRefresh && !freshCached.isNullOrEmpty()) {
                _state.value = _state.value.copy(
                    selectedCategory = category,
                    shows = freshCached,
                    isLoadingShows = false,
                    errorMessage = null
                )
                return
            }
            _state.value = _state.value.copy(
                selectedCategory = category,
                isLoadingShows = true,
                errorMessage = null
            )
            withContext(Dispatchers.IO) {
                val results = ArrayList<AudioDramaShow>()

                // 1. iTunes Search API -> real podcast shows with HTTPS RSS feeds
                results += fetchItunesShows(category)

                // 2. LibriVox Public-Domain Dramatic Readings (classic full-cast plays & fiction)
                if (category == AudioDramaCategory.ALL || category == AudioDramaCategory.SCIFI || category == AudioDramaCategory.MYSTERY) {
                    results += fetchLibriVoxDramas(category)
                }

                val deduped = results
                    .distinctBy { it.feedUrl.trim().lowercase(Locale.US) }
                    .take(40)

                if (deduped.isNotEmpty()) {
                    showsByCategoryCache[category] = deduped
                }

                _state.value = _state.value.copy(
                    selectedCategory = category,
                    shows = deduped.ifEmpty { cached.orEmpty() },
                    isLoadingShows = false,
                    lastUpdatedLabel = if (deduped.isNotEmpty()) {
                        "${deduped.size} live audio drama shows • Low data (~30 MB/hr)"
                    } else {
                        "Offline — tap refresh when connected"
                    },
                    errorMessage = if (deduped.isEmpty()) {
                        "Couldn't load audio dramas right now. Check your internet connection and tap refresh."
                    } else null
                )
            }
        }
    }

    suspend fun searchShows(query: String) {
        val trimmed = query.trim()
        _state.value = _state.value.copy(searchQuery = trimmed)
        if (trimmed.length < 3) {
            if (trimmed.isEmpty()) {
                ensureLoaded(_state.value.selectedCategory, forceRefresh = false)
            }
            return
        }
        _state.value = _state.value.copy(isLoadingShows = true, errorMessage = null)
        withContext(Dispatchers.IO) {
            val found = fetchItunesByQuery("$trimmed audio drama", _state.value.selectedCategory)
                .ifEmpty { fetchItunesByQuery(trimmed, _state.value.selectedCategory) }
                .distinctBy { it.feedUrl.trim().lowercase(Locale.US) }
            _state.value = _state.value.copy(
                shows = found,
                isLoadingShows = false,
                lastUpdatedLabel = "${found.size} results for \"$trimmed\"",
                errorMessage = if (found.isEmpty()) "No matching audio dramas found for \"$trimmed\"." else null
            )
        }
    }

    suspend fun openShow(show: AudioDramaShow) {
        val cached = episodeCache[show.feedUrl]
        if (!cached.isNullOrEmpty()) {
            _state.value = _state.value.copy(
                activeShow = show,
                episodes = cached,
                isLoadingEpisodes = false,
                episodesError = null
            )
            return
        }
        _state.value = _state.value.copy(
            activeShow = show,
            episodes = emptyList(),
            isLoadingEpisodes = true,
            episodesError = null
        )
        withContext(Dispatchers.IO) {
            val parsed = fetchAndParseRssEpisodes(show)
            if (parsed.isNotEmpty()) {
                episodeCache[show.feedUrl] = parsed
            }
            _state.value = _state.value.copy(
                activeShow = show,
                episodes = parsed,
                isLoadingEpisodes = false,
                episodesError = if (parsed.isEmpty()) {
                    "No playable MP3 episodes were found in this show's feed."
                } else null
            )
        }
    }

    fun closeShow() {
        _state.value = _state.value.copy(
            activeShow = null,
            episodes = emptyList(),
            isLoadingEpisodes = false,
            episodesError = null
        )
    }

    private fun fetchItunesShows(category: AudioDramaCategory): List<AudioDramaShow> =
        fetchItunesByQuery(category.searchQuery, category)

    private fun fetchItunesByQuery(query: String, category: AudioDramaCategory): List<AudioDramaShow> =
        runCatching {
            val encoded = URLEncoder.encode(query, "UTF-8")
            val url = "https://itunes.apple.com/search?term=$encoded&media=podcast&entity=podcast&limit=22"
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "SilverScreenAudio/1.0")
                .build()
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    Log.w(TAG, "iTunes podcast search HTTP ${response.code}")
                    return@use emptyList()
                }
                val body = response.body?.string().orEmpty()
                parseItunesResponse(body, category)
            }
        }.onFailure { err ->
            Log.w(TAG, "iTunes podcast fetch failed: ${err.message}")
        }.getOrDefault(emptyList())

    private fun fetchLibriVoxDramas(category: AudioDramaCategory): List<AudioDramaShow> =
        runCatching {
            val url = "https://librivox.org/api/feed/audiobooks/?format=json&limit=25"
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "SilverScreenAudio/1.0")
                .build()
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use emptyList()
                val body = response.body?.string().orEmpty()
                parseLibriVoxResponse(body, category)
            }
        }.onFailure { err ->
            Log.w(TAG, "LibriVox fetch failed: ${err.message}")
        }.getOrDefault(emptyList())

    private fun fetchAndParseRssEpisodes(show: AudioDramaShow): List<AudioDramaEpisode> =
        runCatching {
            val safeUrl = show.feedUrl.trim().let {
                if (it.startsWith("http://", ignoreCase = true)) "https://" + it.substring(7) else it
            }
            if (!safeUrl.startsWith("https://", ignoreCase = true)) return@runCatching emptyList()
            val request = Request.Builder()
                .url(safeUrl)
                .header("User-Agent", "SilverScreenAudio/1.0")
                .header("Accept", "application/rss+xml, application/xml, text/xml, */*")
                .build()
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    Log.w(TAG, "RSS feed HTTP ${response.code} for $safeUrl")
                    return@use emptyList()
                }
                val xmlBody = response.body?.string().orEmpty()
                parseRssFeedEpisodes(xmlBody, show)
            }
        }.onFailure { err ->
            Log.w(TAG, "Failed to parse RSS for ${show.title}: ${err.message}")
        }.getOrDefault(emptyList())

    companion object {
        private const val TAG = "AudioDramaRepo"
        private const val MAX_EPISODES_PER_SHOW = 30

        val shared: AudioDramaRepository by lazy { AudioDramaRepository() }

        fun parseItunesResponse(json: String, fallbackCategory: AudioDramaCategory): List<AudioDramaShow> {
            if (json.isBlank()) return emptyList()
            val root = runCatching { JSONObject(json) }.getOrNull() ?: return emptyList()
            val results = root.optJSONArray("results") ?: return emptyList()
            val shows = ArrayList<AudioDramaShow>(results.length())
            for (i in 0 until results.length()) {
                val obj = results.optJSONObject(i) ?: continue
                val feedUrl = obj.optString("feedUrl").trim()
                if (!feedUrl.startsWith("https://", ignoreCase = true) &&
                    !feedUrl.startsWith("http://", ignoreCase = true)
                ) {
                    continue
                }
                val title = obj.optString("collectionName").trim()
                if (title.isBlank()) continue
                val explicit = obj.optString("collectionExplicitness").lowercase(Locale.US)
                if (explicit == "explicit" && fallbackCategory == AudioDramaCategory.KIDS) continue

                val id = "pod_${obj.optLong("collectionId", i.toLong())}"
                val author = obj.optString("artistName").trim().ifBlank { "Independent Creator" }
                val genre = obj.optString("primaryGenreName").trim().ifBlank { "Fiction" }
                val art = obj.optString("artworkUrl600")
                    .ifBlank { obj.optString("artworkUrl100") }
                    .trim()
                val episodeCount = obj.optInt("trackCount", 0).coerceAtLeast(0)
                val httpsFeed = if (feedUrl.startsWith("http://", ignoreCase = true)) {
                    "https://" + feedUrl.substring(7)
                } else feedUrl

                shows += AudioDramaShow(
                    id = id,
                    title = title,
                    author = author,
                    genre = genre,
                    category = fallbackCategory,
                    artworkUrl = art,
                    feedUrl = httpsFeed,
                    episodeCount = episodeCount,
                    sourceLabel = "Podcast Drama"
                )
            }
            return shows
        }

        fun parseLibriVoxResponse(json: String, fallbackCategory: AudioDramaCategory): List<AudioDramaShow> {
            if (json.isBlank()) return emptyList()
            val root = runCatching { JSONObject(json) }.getOrNull() ?: return emptyList()
            val books = root.optJSONArray("books") ?: return emptyList()
            val shows = ArrayList<AudioDramaShow>()
            for (i in 0 until books.length()) {
                val obj = books.optJSONObject(i) ?: continue
                val rss = obj.optString("url_rss").trim()
                if (rss.isBlank()) continue
                val title = obj.optString("title").trim()
                if (title.isBlank()) continue
                val lang = obj.optString("language").trim()
                if (lang.isNotBlank() && !lang.equals("English", ignoreCase = true)) continue
                val authorsArr = obj.optJSONArray("authors")
                val author = if (authorsArr != null && authorsArr.length() > 0) {
                    val a = authorsArr.optJSONObject(0)
                    listOf(a?.optString("first_name").orEmpty(), a?.optString("last_name").orEmpty())
                        .filter { it.isNotBlank() }.joinToString(" ")
                        .ifBlank { "LibriVox Cast" }
                } else "LibriVox Cast"
                val numSections = obj.optString("num_sections").toIntOrNull() ?: 0
                val httpsRss = if (rss.startsWith("http://", ignoreCase = true)) {
                    "https://" + rss.substring(7)
                } else rss

                shows += AudioDramaShow(
                    id = "lv_${obj.optString("id", i.toString())}",
                    title = title,
                    author = author,
                    genre = "Classic Drama",
                    category = fallbackCategory,
                    artworkUrl = "",
                    feedUrl = httpsRss,
                    episodeCount = numSections,
                    sourceLabel = "Public Domain"
                )
            }
            return shows.take(10)
        }

        fun parseRssFeedEpisodes(xml: String, show: AudioDramaShow): List<AudioDramaEpisode> {
            if (xml.isBlank()) return emptyList()
            val episodes = ArrayList<AudioDramaEpisode>()
            runCatching {
                val parser = Xml.newPullParser()
                parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
                parser.setInput(StringReader(xml))

                var insideItem = false
                var currentTag = ""
                var itemTitle = ""
                var itemDesc = ""
                var itemAudioUrl = ""
                var itemDuration = ""
                var itemPubDate = ""

                var eventType = parser.eventType
                while (eventType != XmlPullParser.END_DOCUMENT && episodes.size < MAX_EPISODES_PER_SHOW) {
                    when (eventType) {
                        XmlPullParser.START_TAG -> {
                            val name = parser.name.orEmpty().lowercase(Locale.US)
                            if (name == "item") {
                                insideItem = true
                                itemTitle = ""
                                itemDesc = ""
                                itemAudioUrl = ""
                                itemDuration = ""
                                itemPubDate = ""
                            } else if (insideItem) {
                                currentTag = name
                                if (name == "enclosure") {
                                    val urlAttr = parser.getAttributeValue(null, "url").orEmpty().trim()
                                    val typeAttr = parser.getAttributeValue(null, "type").orEmpty().lowercase(Locale.US)
                                    val isAudio = typeAttr.contains("audio") ||
                                        urlAttr.substringBefore('?').endsWith(".mp3", ignoreCase = true) ||
                                        urlAttr.substringBefore('?').endsWith(".m4a", ignoreCase = true)
                                    if (isAudio && urlAttr.startsWith("http", ignoreCase = true)) {
                                        itemAudioUrl = if (urlAttr.startsWith("http://", ignoreCase = true)) {
                                            "https://" + urlAttr.substring(7)
                                        } else urlAttr
                                    }
                                }
                            }
                        }
                        XmlPullParser.TEXT -> {
                            if (insideItem) {
                                val text = parser.text.orEmpty()
                                when (currentTag) {
                                    "title" -> if (itemTitle.isBlank()) itemTitle = text
                                    "description", "itunes:summary" -> if (itemDesc.length < 300) itemDesc += text
                                    "itunes:duration" -> if (itemDuration.isBlank()) itemDuration = text
                                    "pubdate" -> if (itemPubDate.isBlank()) itemPubDate = text
                                }
                            }
                        }
                        XmlPullParser.END_TAG -> {
                            val name = parser.name.orEmpty().lowercase(Locale.US)
                            if (name == "item" && insideItem) {
                                insideItem = false
                                if (itemAudioUrl.isNotBlank()) {
                                    val durMs = parseDurationMillis(itemDuration)
                                    episodes += AudioDramaEpisode(
                                        id = "${show.id}_ep_${episodes.size}",
                                        showTitle = show.title,
                                        author = show.author,
                                        title = stripHtml(itemTitle).ifBlank { "Episode ${episodes.size + 1}" },
                                        description = stripHtml(itemDesc).take(220),
                                        audioUrl = itemAudioUrl,
                                        durationMs = durMs,
                                        durationLabel = formatDurationLabel(durMs, itemDuration),
                                        pubDate = itemPubDate.take(16).trim()
                                    )
                                }
                            }
                            if (currentTag == name) currentTag = ""
                        }
                    }
                    eventType = parser.next()
                }
            }.onFailure { err ->
                Log.w(TAG, "XML pull error parsing ${show.title}: ${err.message}")
            }
            return episodes
        }

        fun parseDurationMillis(raw: String): Long {
            val clean = raw.trim()
            if (clean.isBlank()) return 0L
            if (clean.all { it.isDigit() }) {
                return (clean.toLongOrNull() ?: 0L) * 1000L
            }
            val parts = clean.split(':').mapNotNull { it.trim().toLongOrNull() }
            return when (parts.size) {
                3 -> ((parts[0] * 3600L) + (parts[1] * 60L) + parts[2]) * 1000L
                2 -> ((parts[0] * 60L) + parts[1]) * 1000L
                else -> 0L
            }
        }

        private fun formatDurationLabel(durationMs: Long, raw: String): String {
            if (durationMs <= 0L) return raw.trim().take(10).ifBlank { "Audio" }
            val totalSec = durationMs / 1000L
            val h = totalSec / 3600L
            val m = (totalSec % 3600L) / 60L
            val s = totalSec % 60L
            return if (h > 0) "${h}h ${m}m" else if (m > 0) "${m}m ${s}s" else "${s}s"
        }

        private fun stripHtml(input: String): String =
            input.replace(Regex("<[^>]*>"), " ")
                .replace("&amp;", "&")
                .replace("&quot;", "\"")
                .replace("&#39;", "'")
                .replace("&nbsp;", " ")
                .replace(Regex("\\s+"), " ")
                .trim()

        private fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(14, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }
}
