package com.example.data.repository

import android.util.Log
import com.example.model.LiveNewsBroadcast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.Locale
import java.util.concurrent.TimeUnit

enum class DocumentaryCategory(val label: String) {
    ALL("All Docs"),
    NATURE_WILDLIFE("Nature & Wildlife"),
    SCIENCE_SPACE("Science & Space"),
    HISTORY_CULTURE("History & Culture"),
    WORLD_DOCS("World Docs")
}

data class DocumentariesUiState(
    val channels: List<LiveNewsBroadcast> = emptyList(),
    val isLoading: Boolean = false,
    val isSyncingLive: Boolean = false,
    val lastUpdatedLabel: String? = null,
    val errorMessage: String? = null
)

/**
 * Dynamically syncs free-to-air public Documentary, Nature, Wildlife, Science & Space
 * live TV channels from verified open IPTV directories (iptv-org & Free-TV/IPTV).
 * Never fabricates stream URLs and automatically filters out geo-blocked, adult,
 * gambling, sports, cartoon, and non-documentary filler feeds.
 */
class DocumentariesRepository(
    private val httpClient: OkHttpClient = defaultHttpClient(),
    private val streamVerifier: LiveTvStreamVerifier = LiveTvStreamVerifier.shared
) {
    private val syncMutex = Mutex()
    private val _state = MutableStateFlow(DocumentariesUiState())
    val state: StateFlow<DocumentariesUiState> = _state.asStateFlow()

    @Volatile
    private var lastSyncedAtMs: Long = 0L

    suspend fun ensureLoaded(forceRefresh: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!forceRefresh && lastSyncedAtMs > 0L && now - lastSyncedAtMs < CACHE_TTL_MS && _state.value.channels.isNotEmpty()) {
            return
        }
        syncMutex.withLock {
            val freshNow = System.currentTimeMillis()
            if (!forceRefresh && lastSyncedAtMs > 0L && freshNow - lastSyncedAtMs < CACHE_TTL_MS && _state.value.channels.isNotEmpty()) {
                return
            }
            _state.value = _state.value.copy(
                isLoading = _state.value.channels.isEmpty(),
                isSyncingLive = true,
                errorMessage = null
            )
            withContext(Dispatchers.IO) {
                val collected = ArrayList<LiveNewsBroadcast>()

                for (url in DOCUMENTARY_PLAYLIST_ENDPOINTS) {
                    val parsed = fetchPlaylist(
                        playlistUrl = url,
                        countryLabel = "Documentary TV",
                        idPrefix = "doc_main_",
                        fromCuratedCategory = true
                    )
                    if (parsed.isNotEmpty()) {
                        collected += parsed
                        break
                    }
                }

                for (url in SCIENCE_PLAYLIST_ENDPOINTS) {
                    val parsed = fetchPlaylist(
                        playlistUrl = url,
                        countryLabel = "Science & Space",
                        idPrefix = "doc_sci_",
                        fromCuratedCategory = true
                    )
                    if (parsed.isNotEmpty()) {
                        collected += parsed
                        break
                    }
                }

                for (url in FREE_TV_PLAYLIST_ENDPOINTS) {
                    val parsed = fetchPlaylist(
                        playlistUrl = url,
                        countryLabel = "Global Docs HD",
                        idPrefix = "doc_ftv_",
                        fromCuratedCategory = false
                    )
                    if (parsed.isNotEmpty()) {
                        collected += parsed
                        break
                    }
                }

                val merged = mergeAndRankChannels(collected)
                val verificationPool = merged.take(MAX_VERIFY_CANDIDATES)

                if (verificationPool.isNotEmpty()) {
                    _state.value = _state.value.copy(
                        channels = verificationPool,
                        isLoading = false,
                        isSyncingLive = true,
                        lastUpdatedLabel = "Checking ${verificationPool.size} live documentary feeds..."
                    )
                }

                val verified = runCatching {
                    streamVerifier.verifyBroadcasts(
                        candidates = verificationPool,
                        extraFallbacksProvider = { emptyList() },
                        bypassCache = forceRefresh
                    )
                }.getOrDefault(verificationPool)

                val hadRemoteSync = collected.isNotEmpty()
                lastSyncedAtMs = System.currentTimeMillis()
                _state.value = DocumentariesUiState(
                    channels = if (hadRemoteSync) verified else emptyList(),
                    isLoading = false,
                    isSyncingLive = false,
                    lastUpdatedLabel = if (hadRemoteSync) {
                        "Live directory synced • ${verified.size} free documentary channels"
                    } else {
                        "Offline — tap refresh when connected"
                    },
                    errorMessage = if (!hadRemoteSync) {
                        "Couldn't reach the public documentary directory right now. Check your connection and tap refresh."
                    } else null
                )
            }
        }
    }

    private fun fetchPlaylist(
        playlistUrl: String,
        countryLabel: String,
        idPrefix: String,
        fromCuratedCategory: Boolean
    ): List<LiveNewsBroadcast> = runCatching {
        val request = Request.Builder()
            .url(playlistUrl)
            .header("User-Agent", "SilverScreenDocs/1.0")
            .build()
        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                Log.w(TAG, "Documentary playlist HTTP ${response.code} for $playlistUrl")
                return@use emptyList()
            }
            val body = response.body?.string().orEmpty()
            PublicLiveTvPlaylistParser.parseM3uPlaylist(
                rawM3u = body,
                countryLabel = countryLabel,
                idPrefix = idPrefix,
                publisherId = "system_public_docs"
            ).filter { isPublicDocumentaryChannel(it, fromCuratedCategory = fromCuratedCategory) }
                .map { enrichCategoryTag(it) }
        }
    }.onFailure { err ->
        Log.w(TAG, "Failed to load documentary playlist $playlistUrl: ${err.message}")
    }.getOrDefault(emptyList())

    companion object {
        private const val TAG = "DocumentariesRepo"
        private const val CACHE_TTL_MS = 30 * 60 * 1000L
        private const val MAX_VERIFY_CANDIDATES = 80

        val shared: DocumentariesRepository by lazy { DocumentariesRepository() }

        private val DOCUMENTARY_PLAYLIST_ENDPOINTS = listOf(
            "https://iptv-org.github.io/iptv/categories/documentary.m3u"
        )

        private val SCIENCE_PLAYLIST_ENDPOINTS = listOf(
            "https://iptv-org.github.io/iptv/categories/science.m3u"
        )

        private val FREE_TV_PLAYLIST_ENDPOINTS = listOf(
            "https://raw.githubusercontent.com/Free-TV/IPTV/master/playlist.m3u8"
        )

        private val DOC_POSITIVE_KEYWORDS = listOf(
            "documentary", "docu", "docs ", "nature", "wildlife", "animal", "wild ",
            "earth", "planet", "ocean", "science", "nasa", "space", "cosmos", "discovery",
            "history", "smithsonian", "national geographic", "nat geo", "bbc earth",
            "curiosity", "exploration", "explore", "arte", "dw doc", "rt doc", "al jazeera doc",
            "cgtn doc", "france 5", "expedition", "adventure", "heritage", "safari", "conservation"
        )

        private val BLOCKED_KEYWORDS = listOf(
            "geo-blocked", "geoblocked", "not 24/7",
            "adult", "xxx", "18+", "erotic", "nsfw", "porn", "casino", "betting", "poker",
            "radio", "fm ", "music", "mtv", "cartoon", "kids", "anime", "toddler",
            "sport", "football", "soccer", "shop", "teleshop", "qvc"
        )

        private val NATURE_KEYWORDS = listOf(
            "nature", "wildlife", "wild", "animal", "earth", "ocean", "planet",
            "safari", "nat geo", "wilderness", "forest", "marine", "conservation", "aqua"
        )

        private val SCIENCE_SPACE_KEYWORDS = listOf(
            "science", "nasa", "space", "cosmos", "astronomy", "universe", "tech",
            "curiosity", "physics", "lab", "esa ", "orbital", "rocket", "discovery"
        )

        private val HISTORY_CULTURE_KEYWORDS = listOf(
            "history", "heritage", "culture", "ancient", "civilization", "museum",
            "archive", "biography", "smithsonian", "arte", "war ", "art ", "travel"
        )

        fun isPublicDocumentaryChannel(
            broadcast: LiveNewsBroadcast,
            fromCuratedCategory: Boolean
        ): Boolean {
            if (!PublicLiveTvPlaylistParser.isPlayableHttpsStreamUrl(broadcast.streamUrl)) {
                return false
            }
            val haystack = "${broadcast.broadcasterName} ${broadcast.title} ${broadcast.category} ${broadcast.description}"
                .lowercase(Locale.US)
            if (BLOCKED_KEYWORDS.any { haystack.contains(it) }) {
                return false
            }
            if (fromCuratedCategory) {
                return broadcast.broadcasterName.isNotBlank()
            }
            return DOC_POSITIVE_KEYWORDS.any { haystack.contains(it) }
        }

        fun classifyCategory(broadcast: LiveNewsBroadcast): DocumentaryCategory {
            val text = "${broadcast.broadcasterName} ${broadcast.title} ${broadcast.category}".lowercase(Locale.US)
            return when {
                SCIENCE_SPACE_KEYWORDS.any { text.contains(it) } -> DocumentaryCategory.SCIENCE_SPACE
                NATURE_KEYWORDS.any { text.contains(it) } -> DocumentaryCategory.NATURE_WILDLIFE
                HISTORY_CULTURE_KEYWORDS.any { text.contains(it) } -> DocumentaryCategory.HISTORY_CULTURE
                else -> DocumentaryCategory.WORLD_DOCS
            }
        }

        private fun enrichCategoryTag(broadcast: LiveNewsBroadcast): LiveNewsBroadcast {
            val bucket = classifyCategory(broadcast)
            val description = when (bucket) {
                DocumentaryCategory.NATURE_WILDLIFE -> "Free-to-air wildlife, ocean, safari & nature documentary channel."
                DocumentaryCategory.SCIENCE_SPACE -> "Free-to-air science, space exploration & discovery broadcast."
                DocumentaryCategory.HISTORY_CULTURE -> "Free-to-air history, culture, heritage & world civilization docs."
                DocumentaryCategory.WORLD_DOCS -> "Free-to-air international documentary television channel."
                DocumentaryCategory.ALL -> "Free public documentary broadcast."
            }
            return broadcast.copy(
                category = "${bucket.label} • Free TV",
                description = description
            )
        }

        private fun mergeAndRankChannels(remote: List<LiveNewsBroadcast>): List<LiveNewsBroadcast> {
            return PublicLiveTvPlaylistParser.deduplicateBroadcasts(remote)
                .sortedByDescending { ch ->
                    val text = "${ch.broadcasterName} ${ch.title}".lowercase(Locale.US)
                    var score = 0
                    if (text.contains("nasa") || text.contains("space")) score += 220
                    if (text.contains("nature") || text.contains("wildlife") || text.contains("earth")) score += 200
                    if (text.contains("documentary") || text.contains("docu")) score += 170
                    if (text.contains("history") || text.contains("science")) score += 150
                    if (text.contains("english") || text.contains("dw ") || text.contains("al jazeera") || text.contains("cgtn")) score += 90
                    if (text.contains("1080") || text.contains("720")) score += 40
                    score
                }
        }

        private fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }
}
