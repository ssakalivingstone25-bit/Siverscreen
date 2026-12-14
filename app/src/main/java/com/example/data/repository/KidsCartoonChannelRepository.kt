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

enum class KidsCartoonCategory(val label: String) {
    ALL("All Cartoons"),
    EAST_AFRICA("Akili & Africa"),
    CARTOONS_24_7("Cartoons 24/7"),
    ANIME_ACTION("Anime & Action"),
    PRESCHOOL("Little Kids")
}

data class KidsCartoonsUiState(
    val channels: List<LiveNewsBroadcast> = KidsCartoonChannelRepository.PINNED_CARTOON_CHANNELS,
    val isLoading: Boolean = false,
    val isSyncingLive: Boolean = false,
    val lastUpdatedLabel: String? = null,
    val errorMessage: String? = null
)

/**
 * Provides free, public, cartoons-only children's live television channels —
 * always pinning Akili Kids! East Africa at the top and syncing verified public
 * international animation/cartoon streams from iptv-org's open playlists.
 */
class KidsCartoonChannelRepository(
    private val httpClient: OkHttpClient = defaultHttpClient(),
    private val streamVerifier: LiveTvStreamVerifier = LiveTvStreamVerifier.shared
) {
    private val syncMutex = Mutex()
    private val _state = MutableStateFlow(KidsCartoonsUiState())
    val state: StateFlow<KidsCartoonsUiState> = _state.asStateFlow()

    @Volatile
    private var lastSyncedAtMs: Long = 0L

    suspend fun ensureLoaded(forceRefresh: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!forceRefresh && lastSyncedAtMs > 0L && now - lastSyncedAtMs < CACHE_TTL_MS) {
            return
        }
        syncMutex.withLock {
            val freshNow = System.currentTimeMillis()
            if (!forceRefresh && lastSyncedAtMs > 0L && freshNow - lastSyncedAtMs < CACHE_TTL_MS) {
                return
            }
            _state.value = _state.value.copy(
                isSyncingLive = true,
                errorMessage = null
            )
            withContext(Dispatchers.IO) {
                val collected = ArrayList<LiveNewsBroadcast>()

                // 1. Primary: Official iptv-org Animation (cartoons-only) international directory
                for (url in ANIMATION_PLAYLIST_ENDPOINTS) {
                    val parsed = fetchPlaylist(
                        playlistUrl = url,
                        countryLabel = "International Cartoons",
                        idPrefix = "kids_anim_",
                        fromAnimationList = true
                    )
                    if (parsed.isNotEmpty()) {
                        collected += parsed
                        break
                    }
                }

                // 2. Secondary: iptv-org Kids directory filtered STRICTLY to cartoon/animation names
                for (url in KIDS_PLAYLIST_ENDPOINTS) {
                    val parsed = fetchPlaylist(
                        playlistUrl = url,
                        countryLabel = "Public Kids Cartoons",
                        idPrefix = "kids_dir_",
                        fromAnimationList = false
                    )
                    if (parsed.isNotEmpty()) {
                        collected += parsed
                        break
                    }
                }

                // 3. Tertiary: Free-TV/IPTV curated HD-first free-to-air playlist (strictly cartoon/kids only)
                for (url in FREE_TV_PLAYLIST_ENDPOINTS) {
                    val parsed = fetchPlaylist(
                        playlistUrl = url,
                        countryLabel = "Global HD Cartoons",
                        idPrefix = "kids_ftv_",
                        fromAnimationList = false
                    )
                    if (parsed.isNotEmpty()) {
                        collected += parsed
                        break
                    }
                }

                val merged = mergeAndRankChannels(collected)
                // Raise pool to 120 verified international public cartoon channels
                val verificationPool = merged.take(MAX_VERIFY_CANDIDATES)

                // Emit immediately so kids see Akili Kids! + parsed cartoon channels without waiting
                if (verificationPool.isNotEmpty()) {
                    _state.value = _state.value.copy(
                        channels = verificationPool,
                        isSyncingLive = true,
                        lastUpdatedLabel = "Checking ${verificationPool.size} live cartoon streams..."
                    )
                }

                val verified = runCatching {
                    streamVerifier.verifyBroadcasts(
                        candidates = verificationPool,
                        extraFallbacksProvider = { emptyList() },
                        bypassCache = forceRefresh
                    )
                }.getOrDefault(verificationPool)

                // Guarantee Akili Kids! stays pinned at the top even if one probe times out
                val finalChannels = buildList {
                    val pinnedIds = PINNED_CARTOON_CHANNELS.map { it.id }.toSet()
                    val verifiedAkili = verified.filter { it.id in pinnedIds }
                    if (verifiedAkili.isNotEmpty()) {
                        addAll(verifiedAkili)
                    } else {
                        addAll(PINNED_CARTOON_CHANNELS)
                    }
                    addAll(verified.filterNot { it.id in pinnedIds })
                }

                val syncTime = System.currentTimeMillis()
                lastSyncedAtMs = syncTime
                val countNote = "${finalChannels.size} live cartoon channels"
                val hadRemoteSync = collected.isNotEmpty()
                _state.value = KidsCartoonsUiState(
                    channels = finalChannels,
                    isLoading = false,
                    isSyncingLive = false,
                    lastUpdatedLabel = if (hadRemoteSync) "Live directory synced • $countNote" else "Showing featured kids channel (offline mode)",
                    errorMessage = if (!hadRemoteSync) "Couldn't refresh international directory right now. Akili Kids! is ready." else null
                )
            }
        }
    }

    private fun fetchPlaylist(
        playlistUrl: String,
        countryLabel: String,
        idPrefix: String,
        fromAnimationList: Boolean
    ): List<LiveNewsBroadcast> = runCatching {
        val request = Request.Builder()
            .url(playlistUrl)
            .header("User-Agent", "SilverScreenKids/1.0")
            .build()
        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                Log.w(TAG, "Kids playlist HTTP ${response.code} for $playlistUrl")
                return@use emptyList()
            }
            val body = response.body?.string().orEmpty()
            PublicLiveTvPlaylistParser.parseM3uPlaylist(
                rawM3u = body,
                countryLabel = countryLabel,
                idPrefix = idPrefix,
                publisherId = "system_public_kids"
            ).filter { isStrictKidSafeCartoonChannel(it, fromAnimationList = fromAnimationList) }
                .map { enrichCategoryTag(it) }
        }
    }.onFailure { err ->
        Log.w(TAG, "Failed to load kids cartoon playlist $playlistUrl: ${err.message}")
    }.getOrDefault(emptyList())

    companion object {
        private const val TAG = "KidsCartoonRepo"
        private const val CACHE_TTL_MS = 30 * 60 * 1000L
        private const val MAX_VERIFY_CANDIDATES = 120

        const val AKILI_KIDS_ID = "free_akili_kids_ea"

        val shared: KidsCartoonChannelRepository by lazy { KidsCartoonChannelRepository() }

        val PINNED_CARTOON_CHANNELS: List<LiveNewsBroadcast> = listOf(
            LiveNewsBroadcast(
                id = AKILI_KIDS_ID,
                publisherId = "system_public_kids",
                title = "Akili Kids! East Africa Live",
                category = "Akili & Africa • Cartoons & Learning",
                broadcasterName = "Akili Kids!",
                streamUrl = "https://m6.livecdn.io/akilikids.co.ke/akilikids.smil/playlist.m3u8",
                qualityLabel = "720p HD",
                description = "East Africa's free-to-air children's TV packed with cartoons, Ubongo Kids, science, and stories.",
                liveNow = true,
                active = true
            )
        )

        private val ANIMATION_PLAYLIST_ENDPOINTS = listOf(
            "https://iptv-org.github.io/iptv/categories/animation.m3u"
        )

        private val KIDS_PLAYLIST_ENDPOINTS = listOf(
            "https://iptv-org.github.io/iptv/categories/kids.m3u"
        )

        private val FREE_TV_PLAYLIST_ENDPOINTS = listOf(
            "https://raw.githubusercontent.com/Free-TV/IPTV/master/playlist.m3u8"
        )

        private val CARTOON_POSITIVE_KEYWORDS = listOf(
            "cartoon", "toon", "toons", "toonami", "animation", "animated", "anime", "animax",
            "akili", "kartoon", "kidoodle", "duck", "supertoons", "boomerang",
            "pogo", "pbs kids", "cbbc", "cbeebies", "nick", "disney", "spacetoon",
            "boing", "kika", "gulli", "tiny pop", "pop max", "pop kids", "minimax", "jimjam",
            "fix & foxi", "baby tv", "babytv", "peppa", "paw patrol", "doraemon", "pokemon",
            "pokémon", "naruto", "sonic", "smurf", "looney", "scooby",
            "tom & jerry", "tom and jerry", "sponge", "mr bean", "mr. bean", "yoyo", "momo",
            "clan", "tiji", "ubongo", "kids tv", "kids channel",
            "kidsflix", "moonbug", "lego", "barbie", "thomas", "sesame", "bluey",
            "miraculous", "masha", "shaun", "pocoyo", "chuggington", "teletubbies",
            "kinder", "bambini", "infantil", "jeunesse"
        )

        private val UNSAFE_OR_NON_CARTOON_KEYWORDS = listOf(
            "geo-blocked", "geoblocked", "not 24/7", "adult", "xxx", "18+",
            "erotic", "nsfw", "playboy", "hentai", "porn", "news", "sport",
            "football", "soccer", "radio", "fm ", "music", "mtv", "church",
            "gospel", "parliament", "finance", "business", "weather", "shop",
            "casino", "betting", "poker", "horror", "thriller", "crime",
            "auto", "cars", "politics", "comedy central", "south park", "family guy"
        )

        private val ANIME_ACTION_KEYWORDS = listOf(
            "anime", "naruto", "dragon", "pokemon", "pokémon", "action",
            "sonic", "ninja", "ben 10", "mecha", "manga", "yu-gi-oh", "digimon"
        )

        private val PRESCHOOL_KEYWORDS = listOf(
            "baby", "preschool", "toddler", "little", "cbeebies", "peppa",
            "junior", "tiny", "abc", "nursery", "learning", "pbs kids", "ubongo", "duck"
        )

        private val AFRICA_KEYWORDS = listOf(
            "akili", "africa", "kenya", "uganda", "tanzania", "rwanda",
            "nigeria", "ghana", "ubongo", "tuku", "kwese", "sabc"
        )

        fun isStrictKidSafeCartoonChannel(
            broadcast: LiveNewsBroadcast,
            fromAnimationList: Boolean
        ): Boolean {
            val haystack = "${broadcast.broadcasterName} ${broadcast.title} ${broadcast.category} ${broadcast.description}"
                .lowercase(Locale.US)
            if (haystack.contains("akili")) return true
            if (UNSAFE_OR_NON_CARTOON_KEYWORDS.any { haystack.contains(it) }) return false
            if (fromAnimationList) {
                return broadcast.broadcasterName.isNotBlank() &&
                    PublicLiveTvPlaylistParser.isPlayableHttpsStreamUrl(broadcast.streamUrl)
            }
            return CARTOON_POSITIVE_KEYWORDS.any { haystack.contains(it) } &&
                PublicLiveTvPlaylistParser.isPlayableHttpsStreamUrl(broadcast.streamUrl)
        }

        fun classifyCategory(broadcast: LiveNewsBroadcast): KidsCartoonCategory {
            val text = "${broadcast.broadcasterName} ${broadcast.title} ${broadcast.category}".lowercase(Locale.US)
            return when {
                AFRICA_KEYWORDS.any { text.contains(it) } -> KidsCartoonCategory.EAST_AFRICA
                ANIME_ACTION_KEYWORDS.any { text.contains(it) } -> KidsCartoonCategory.ANIME_ACTION
                PRESCHOOL_KEYWORDS.any { text.contains(it) } -> KidsCartoonCategory.PRESCHOOL
                else -> KidsCartoonCategory.CARTOONS_24_7
            }
        }

        private fun enrichCategoryTag(broadcast: LiveNewsBroadcast): LiveNewsBroadcast {
            val bucket = classifyCategory(broadcast)
            val description = when (bucket) {
                KidsCartoonCategory.EAST_AFRICA -> "Free-to-air African children's cartoon & learning live TV."
                KidsCartoonCategory.ANIME_ACTION -> "24/7 public animation, anime & adventure cartoons for kids."
                KidsCartoonCategory.PRESCHOOL -> "Gentle cartoons, nursery songs & early learning for little kids."
                KidsCartoonCategory.CARTOONS_24_7 -> "Non-stop public international cartoons & animation channel."
                KidsCartoonCategory.ALL -> "Free public cartoon channel."
            }
            return broadcast.copy(
                category = "${bucket.label} • Cartoons Only",
                description = description
            )
        }

        private fun mergeAndRankChannels(remote: List<LiveNewsBroadcast>): List<LiveNewsBroadcast> {
            val combined = PublicLiveTvPlaylistParser.deduplicateBroadcasts(
                PINNED_CARTOON_CHANNELS + remote
            )
            return combined.sortedByDescending { ch ->
                val text = "${ch.broadcasterName} ${ch.title}".lowercase(Locale.US)
                var score = 0
                if (ch.id == AKILI_KIDS_ID) score += 1000
                if (text.contains("akili")) score += 500
                if (text.contains("cartoon") || text.contains("toon")) score += 180
                if (text.contains("pbs kids") || text.contains("kartoon") || text.contains("kidoodle")) score += 160
                if (text.contains("duck") || text.contains("supertoons") || text.contains("smile")) score += 140
                if (text.contains("anim")) score += 120
                if (text.contains("kids")) score += 90
                if (text.contains("720") || text.contains("1080")) score += 30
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
