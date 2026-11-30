package com.example.data.repository

import android.util.Log
import com.example.model.LiveNewsBroadcast
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

class LiveNewsBroadcastRepository(
    @Suppress("UNUSED_PARAMETER") private val firestore: FirebaseFirestore,
    private val httpClient: OkHttpClient = defaultPlaylistHttpClient(),
    private val streamVerifier: LiveTvStreamVerifier = LiveTvStreamVerifier.shared
) {
    private val syncMutex = Mutex()
    private val syncedUgandaBroadcasts = MutableStateFlow<List<LiveNewsBroadcast>>(emptyList())
    private var lastSyncedAtMillis: Long = 0L

    fun observeActiveBroadcasts(): Flow<List<LiveNewsBroadcast>> = callbackFlow {
        var verificationJob: Job? = null

        fun scheduleVerifyAndEmit(bypassCache: Boolean = false) {
            val unverified = mergeBroadcastLists(emptyList(), syncedUgandaBroadcasts.value)
            registerBroadcastCandidates(syncedUgandaBroadcasts.value)
            trySend(unverified)

            verificationJob?.cancel()
            verificationJob = launch(Dispatchers.IO) {
                val verified = streamVerifier.verifyBroadcasts(
                    candidates = unverified,
                    extraFallbacksProvider = { broadcast ->
                        getFallbackUrls(
                            broadcastId = broadcast.id,
                            titleOrName = broadcast.broadcasterName.ifBlank { broadcast.title },
                            currentStreamUrl = broadcast.streamUrl
                        )
                    },
                    bypassCache = bypassCache
                )
                trySend(verified)
            }
        }

        // Emit built-in Ugandan FTA + international FTA channels immediately so UI is never empty
        scheduleVerifyAndEmit(bypassCache = false)

        // Re-verify whenever live Ugandan IPTV directory sync updates
        val syncJob = launch {
            syncedUgandaBroadcasts.collect {
                if (it.isNotEmpty()) {
                    scheduleVerifyAndEmit(bypassCache = false)
                }
            }
        }

        // Trigger initial live Ugandan FTA sync on background IO dispatcher
        launch(Dispatchers.IO) {
            fetchUgandaFreeBroadcasts(forceRefresh = false)
        }

        awaitClose {
            verificationJob?.cancel()
            syncJob.cancel()
        }
    }

    suspend fun refreshPublicChannels() {
        fetchUgandaFreeBroadcasts(forceRefresh = true)
    }

    suspend fun fetchUgandaFreeBroadcasts(forceRefresh: Boolean = false): List<LiveNewsBroadcast> {
        val now = System.currentTimeMillis()
        if (!forceRefresh) {
            syncMutex.withLock {
                if (syncedUgandaBroadcasts.value.isNotEmpty() && now - lastSyncedAtMillis < SYNC_CACHE_TTL_MS) {
                    return syncedUgandaBroadcasts.value
                }
            }
        }

        return withContext(Dispatchers.IO) {
            val collected = ArrayList<LiveNewsBroadcast>()

            // 1. Primary Uganda country playlist (with GitHub raw fallback)
            for (playlistUrl in UGANDA_PLAYLIST_ENDPOINTS) {
                val parsed = fetchAndParsePlaylist(playlistUrl)
                if (parsed.isNotEmpty()) {
                    collected += parsed
                    break
                }
            }

            // 2. Luganda language playlist (catches Ugandan channels missing UG country tag, e.g. BBS TV)
            for (playlistUrl in LUGANDA_PLAYLIST_ENDPOINTS) {
                val parsed = fetchAndParsePlaylist(playlistUrl)
                    .filter { isUgandaBroadcast(it) || it.broadcasterName.contains("bbs", ignoreCase = true) }
                if (parsed.isNotEmpty()) {
                    collected += parsed
                    break
                }
            }

            if (collected.isNotEmpty()) {
                registerBroadcastCandidates(collected)
                val deduplicated = PublicLiveTvPlaylistParser.deduplicateBroadcasts(collected)
                syncMutex.withLock {
                    syncedUgandaBroadcasts.value = deduplicated
                    lastSyncedAtMillis = System.currentTimeMillis()
                }
                return@withContext deduplicated
            }

            syncedUgandaBroadcasts.value
        }
    }

    private fun fetchAndParsePlaylist(playlistUrl: String): List<LiveNewsBroadcast> =
        runCatching {
            val request = Request.Builder()
                .url(playlistUrl)
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) SilverScreenLiveTV/1.2")
                .header("Accept", "audio/x-mpegurl, application/vnd.apple.mpegurl, text/plain, */*")
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    error("HTTP ${response.code}")
                }
                val body = response.body?.string().orEmpty()
                PublicLiveTvPlaylistParser.parseM3uPlaylist(
                    rawM3u = body,
                    countryLabel = "Uganda Free-to-Air",
                    idPrefix = "ug_iptv_"
                )
            }
        }.onFailure { err ->
            Log.w(TAG, "Failed to sync Uganda live TV directory from $playlistUrl: ${err.message}")
        }.getOrDefault(emptyList())

    companion object {
        private const val TAG = "LiveNewsBroadcastRepo"
        private const val SYNC_CACHE_TTL_MS = 30 * 60 * 1000L

        private val UGANDA_PLAYLIST_ENDPOINTS = listOf(
            "https://iptv-org.github.io/iptv/countries/ug.m3u",
            "https://raw.githubusercontent.com/iptv-org/iptv/master/streams/ug.m3u"
        )

        private val LUGANDA_PLAYLIST_ENDPOINTS = listOf(
            "https://iptv-org.github.io/iptv/languages/lug.m3u",
            "https://raw.githubusercontent.com/iptv-org/iptv/master/streams/lug.m3u"
        )

        private val dynamicCandidatesByKey = ConcurrentHashMap<String, MutableList<String>>()

        private val BUILT_IN_FALLBACKS_BY_KEY: Map<String, List<String>> = mapOf(
            "kbs" to listOf(
                "https://kbstv.co.ug/live/abr/master.m3u8"
            ),
            "kbstv" to listOf(
                "https://kbstv.co.ug/live/abr/master.m3u8"
            ),
            "spark" to listOf(
                "https://ams-2629.antmedia.cloud/LiveApp/streams/spark2026_adaptive.m3u8"
            ),
            "sparktv" to listOf(
                "https://ams-2629.antmedia.cloud/LiveApp/streams/spark2026_adaptive.m3u8"
            ),
            "nbstv" to listOf(
                "https://uvotv-aniview.global.ssl.fastly.net/hls/live/2119694/nbs/playlist.m3u8",
                "https://readymedia.moderntv.cloud:8092/distribute/readymedia/NBSTV_stream_qb/5-20-hls/live.m3u8"
            ),
            "nbstelevision" to listOf(
                "https://uvotv-aniview.global.ssl.fastly.net/hls/live/2119694/nbs/playlist.m3u8",
                "https://readymedia.moderntv.cloud:8092/distribute/readymedia/NBSTV_stream_qb/5-20-hls/live.m3u8"
            ),
            "bukeddetv1" to listOf(
                "https://stream.hydeinnovations.com/bukedde1flussonic/index.m3u8",
                "https://uvotv-aniview.global.ssl.fastly.net/hls/live/2119694/bukkede1/playlist.m3u8"
            ),
            "bukeddetv2" to listOf(
                "https://stream.hydeinnovations.com/bukedde2flussonic/index.m3u8",
                "https://uvotv-aniview.global.ssl.fastly.net/hls/live/2119694/bukkede2/playlist.m3u8"
            ),
            "bbstv" to listOf(
                "https://bbstv.ug/hls/ch01/index.m3u8"
            ),
            "ubctv" to listOf(
                "https://uvotv-aniview.global.ssl.fastly.net/hls/live/2119694/ubc/playlist.m3u8"
            ),
            "ntv" to listOf(
                "https://uvotv-aniview.global.ssl.fastly.net/hls/live/2119694/ntvuganda/playlist.m3u8"
            ),
            "salttv" to listOf(
                "https://uvotv-aniview.global.ssl.fastly.net/hls/live/2119694/salttv/playlist.m3u8"
            ),
            "channel44" to listOf(
                "https://channels.ad-ug.com/live/ch32/index.m3u8",
                "https://uvotv-aniview.global.ssl.fastly.net/hls/live/2119694/channel44/playlist.m3u8"
            ),
            "toptv" to listOf(
                "https://uvotv-aniview.global.ssl.fastly.net/hls/live/2119694/toptv/playlist.m3u8"
            ),
            "salaamtv" to listOf(
                "https://uvotv-aniview.global.ssl.fastly.net/hls/live/2119694/salaamtv/playlist.m3u8"
            ),
            "tveast" to listOf(
                "https://stream.hydeinnovations.com/boratv/index.m3u8"
            ),
            "tvwest" to listOf(
                "https://stream.hydeinnovations.com/tvwest-flussonic/index.m3u8"
            ),
            "wanluotv" to listOf(
                "https://stream.hydeinnovations.com/luotv-flussonic/index.m3u8"
            ),
            "toorotv" to listOf(
                "https://media.hydeinnovations.com/Tooro_TV-srt/index.m3u8"
            ),
            "tayariwesttv" to listOf(
                "https://stream.hydeinnovations.com/tarari-west/index.m3u8"
            ),
            "arktv" to listOf(
                "https://stream.hydeinnovations.com/arktv-international/index.fmp4.m3u8"
            ),
            "krctv" to listOf(
                "https://channels.ad-ug.com/live/ch03/index.m3u8"
            ),
            "resttv" to listOf(
                "https://channels.ad-ug.com/live/ch08/index.m3u8"
            ),
            "ktv" to listOf(
                "https://stream.kingdommediaug.com/ktv/video.m3u8"
            ),
            "galaxytv" to listOf(
                "https://livestream.galaxytv.ug/jikonkone/playlist.m3u8"
            ),
            "africanews" to listOf(
                "https://cdn-euronews.akamaized.net/live/eds/africanews-en/25049/index.m3u8"
            ),
            "aljazeera" to listOf(
                "https://live-hls-apps-aje-fa.getaj.net/AJE/index.m3u8"
            ),
            "cgtn" to listOf(
                "https://amg00405-rakutentv-cgtn-rakuten-i9tar.amagi.tv/master.m3u8",
                "https://news.cgtn.com/resource/live/english/cgtn-news.m3u8"
            ),
            "bbcnews" to listOf(
                "https://vs-hls-push-ww-live.akamaized.net/x=4/i=urn:bbc:pips:service:bbc_news_channel_hd/mobile_wifi_main_hd_abr_v2.m3u8",
                "https://dash2.antik.sk/live/test_bbc_world/playlist.m3u8"
            ),
            "euronews" to listOf(
                "https://cdn-euronews.akamaized.net/live/eds/euronews-en/25002/index.m3u8",
                "https://dash4.antik.sk/live/test_euronews/playlist.m3u8"
            ),
            "trtworld" to listOf(
                "https://tv-trtworld.medya.trt.com.tr/master.m3u8",
                "https://dash2.antik.sk/live/test_trt_world_atktv/playlist.m3u8"
            ),
            "nhkworldjapan" to listOf(
                "https://media-tyo.hls.nhkworld.jp/hls/w/live/master.m3u8",
                "https://masterpl.hls.nhkworld.jp/hls/w/live/smarttv.m3u8"
            ),
            "fifaplus" to listOf(
                "https://jmp2.uk/plu-66997e8d3a4ad20008e50be9.m3u8",
                "https://a62dad94.wurl.com/master/f36d25e7e52f1ba8d7e56eb859c636563214f541/UmFrdXRlblRWLWV1X0ZJRkFQbHVzRW5nbGlzaF9ITFM/playlist.m3u8"
            ),
            "redbullmedia" to listOf(
                "https://rbmn-live.akamaized.net/hls/live/590964/BoRB-AT/master.m3u8",
                "https://shls-live-enc.edgenextcdn.net/out/v1/ad35123d4ad041068bce26ae67ee3180/index.m3u8"
            )
        )

        private fun registerBroadcastCandidates(items: List<LiveNewsBroadcast>) {
            items.forEach { item ->
                val url = item.streamUrl.trim()
                if (url.isBlank()) return@forEach
                val key = PublicLiveTvPlaylistParser.normalizedChannelKey(
                    item.broadcasterName.ifBlank { item.title }
                )
                if (key.isNotBlank()) {
                    val list = dynamicCandidatesByKey.getOrPut(key) { mutableListOf() }
                    synchronized(list) {
                        if (list.none { it.equals(url, ignoreCase = true) }) {
                            list.add(url)
                        }
                    }
                }
            }
        }

        fun getFallbackUrls(
            broadcastId: String,
            titleOrName: String,
            currentStreamUrl: String
        ): List<String> {
            val cleanCurrent = currentStreamUrl.trim()
            val normalizedNameKey = PublicLiveTvPlaylistParser.normalizedChannelKey(titleOrName)
            val idKey = PublicLiveTvPlaylistParser.normalizedChannelKey(
                broadcastId.removePrefix("ug_").removePrefix("ug_iptv_").removePrefix("free_")
            )
            val candidates = LinkedHashSet<String>()
            listOf(normalizedNameKey, idKey).forEach { key ->
                if (key.isNotBlank()) {
                    BUILT_IN_FALLBACKS_BY_KEY[key]?.let { candidates.addAll(it) }
                    dynamicCandidatesByKey[key]?.let { list ->
                        synchronized(list) { candidates.addAll(list) }
                    }
                }
            }
            // Also check substring matches across built-in fallback keys (e.g. "NBS Television" vs "NBS TV")
            BUILT_IN_FALLBACKS_BY_KEY.forEach { (key, urls) ->
                if (normalizedNameKey.contains(key) || idKey.contains(key)) {
                    candidates.addAll(urls)
                }
            }
            return candidates.filterNot { it.equals(cleanCurrent, ignoreCase = true) }
        }

        fun defaultPlaylistHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()

        fun mergeBroadcastLists(
            remoteBroadcasts: List<LiveNewsBroadcast>,
            syncedUgandaBroadcasts: List<LiveNewsBroadcast>
        ): List<LiveNewsBroadcast> {
            val ordered = ArrayList<LiveNewsBroadcast>(
                remoteBroadcasts.size + syncedUgandaBroadcasts.size +
                    DEFAULT_UGANDA_BROADCASTS.size + DEFAULT_FREE_BROADCASTS.size
            )
            // 1. Custom admin/curator Firestore broadcasts first
            ordered += remoteBroadcasts
            // 2. Built-in verified Ugandan FTA stations (always fast & reliable)
            ordered += DEFAULT_UGANDA_BROADCASTS
            // 3. Dynamically synced Ugandan FTA stations from public iptv-org directory
            ordered += syncedUgandaBroadcasts
            // 4. Verified East African, Pan-African & International free-to-air broadcasts
            ordered += DEFAULT_FREE_BROADCASTS
            return PublicLiveTvPlaylistParser.deduplicateBroadcasts(ordered)
        }

        fun isUgandaBroadcast(broadcast: LiveNewsBroadcast): Boolean {
            if (broadcast.id.startsWith("ug_", ignoreCase = true)) return true
            if (broadcast.id.startsWith("free_", ignoreCase = true) ||
                broadcast.id.startsWith("ea_iptv_", ignoreCase = true) ||
                broadcast.publisherId == "system_public" ||
                broadcast.publisherId == "system_public_eastafrica"
            ) {
                return false
            }
            val combined = "${broadcast.title} ${broadcast.category} ${broadcast.broadcasterName} ${broadcast.description}"
                .lowercase(Locale.US)
            return combined.contains("uganda") ||
                combined.contains("kbs tv") ||
                combined.contains("spark tv") ||
                combined.contains("bukedde") ||
                combined.contains("nbs") ||
                combined.contains("ntv") ||
                combined.contains("ubc") ||
                combined.contains("salt tv") ||
                combined.contains("channel 44") ||
                combined.contains("top tv") ||
                combined.contains("salaam") ||
                combined.contains("tv west") ||
                combined.contains("tv east") ||
                combined.contains("bora tv") ||
                combined.contains("galaxy tv") ||
                combined.contains("bbs") ||
                combined.contains("sanyuka") ||
                combined.contains("wan luo") ||
                combined.contains("tooro") ||
                combined.contains("tayari") ||
                combined.contains("ark tv") ||
                combined.contains("krc tv") ||
                combined.contains("rest tv") ||
                combined.contains("ktv") ||
                combined.contains("alpha digital") ||
                combined.contains("btv") ||
                combined.contains("dream tv") ||
                combined.contains("fort tv") ||
                combined.contains("glorious times") ||
                combined.contains("urban tv") ||
                combined.contains("baba tv") ||
                combined.contains("star tv") ||
                combined.contains("luganda") ||
                combined.contains("kampala")
        }

        fun isAfricanRegionBroadcast(broadcast: LiveNewsBroadcast): Boolean {
            if (isUgandaBroadcast(broadcast)) return true
            val combined = "${broadcast.title} ${broadcast.category} ${broadcast.broadcasterName} ${broadcast.description}"
                .lowercase(Locale.US)
            return combined.contains("africa") ||
                combined.contains("kenya") ||
                combined.contains("rwanda") ||
                combined.contains("tanzania") ||
                combined.contains("sabc") ||
                combined.contains("akili") ||
                combined.contains("inooro") ||
                combined.contains("k24")
        }

        fun isSportsOrEntertainmentBroadcast(broadcast: LiveNewsBroadcast): Boolean {
            val combined = "${broadcast.title} ${broadcast.category} ${broadcast.broadcasterName} ${broadcast.description}"
                .lowercase(Locale.US)
            return combined.contains("sport") ||
                combined.contains("football") ||
                combined.contains("fifa") ||
                combined.contains("real madrid") ||
                combined.contains("red bull") ||
                combined.contains("fubo") ||
                combined.contains("music") ||
                combined.contains("trace") ||
                combined.contains("kids") ||
                combined.contains("entertainment") ||
                combined.contains("documentary") ||
                combined.contains("faith")
        }

        // Curated Ugandan free-to-air HTTPS public HLS broadcasts (verified 200 OK feeds listed first)
        val DEFAULT_UGANDA_BROADCASTS = listOf(
            LiveNewsBroadcast(
                id = "ug_kbs_tv",
                publisherId = "system_public_uganda",
                title = "KBS TV Uganda Live",
                category = "Uganda Free-to-Air • General & Luganda",
                broadcasterName = "KBS TV",
                streamUrl = "https://kbstv.co.ug/live/abr/master.m3u8",
                qualityLabel = "720p HD",
                description = "Kampala free-to-air television featuring live Ugandan news, Luganda shows, music, and drama.",
                liveNow = true,
                active = true
            ),
            LiveNewsBroadcast(
                id = "ug_spark_tv",
                publisherId = "system_public_uganda",
                title = "Spark TV Uganda Live",
                category = "Uganda Free-to-Air • Entertainment & Talk",
                broadcasterName = "Spark TV",
                streamUrl = "https://ams-2629.antmedia.cloud/LiveApp/streams/spark2026_adaptive.m3u8",
                qualityLabel = "720p HD",
                description = "Popular Ugandan lifestyle, celebrity talk, entertainment news, Luganda shows, and music.",
                liveNow = true,
                active = true
            ),
            LiveNewsBroadcast(
                id = "ug_bukedde_tv_1",
                publisherId = "system_public_uganda",
                title = "Bukedde TV 1 Live",
                category = "Uganda Free-to-Air • Luganda",
                broadcasterName = "Bukedde TV 1",
                streamUrl = "https://stream.hydeinnovations.com/bukedde1flussonic/index.m3u8",
                qualityLabel = "720p HD",
                description = "Uganda's leading Luganda free-to-air channel with Agataliiko Nfuufu news and drama.",
                liveNow = true,
                active = true
            ),
            LiveNewsBroadcast(
                id = "ug_bukedde_tv_2",
                publisherId = "system_public_uganda",
                title = "Bukedde TV 2 Live",
                category = "Uganda Free-to-Air • Entertainment",
                broadcasterName = "Bukedde TV 2",
                streamUrl = "https://stream.hydeinnovations.com/bukedde2flussonic/index.m3u8",
                qualityLabel = "720p HD",
                description = "Live Ugandan music, youth entertainment, cultural shows, and regional bulletins.",
                liveNow = true,
                active = true
            ),
            LiveNewsBroadcast(
                id = "ug_bbs_tv",
                publisherId = "system_public_uganda",
                title = "BBS TV (Terefayina) Live",
                category = "Uganda Free-to-Air • Luganda & News",
                broadcasterName = "BBS TV",
                streamUrl = "https://bbstv.ug/hls/ch01/index.m3u8",
                qualityLabel = "720p HD",
                description = "Buganda Broadcasting Services live news, royal & cultural programming, sports, and talk shows.",
                liveNow = true,
                active = true
            ),
            LiveNewsBroadcast(
                id = "ug_channel_44",
                publisherId = "system_public_uganda",
                title = "Channel 44 Uganda Live",
                category = "Uganda Free-to-Air • Community & Faith",
                broadcasterName = "Channel 44",
                streamUrl = "https://channels.ad-ug.com/live/ch32/index.m3u8",
                qualityLabel = "720p HD",
                description = "Kampala free-to-air broadcast featuring gospel teachings, family talk, and Ugandan community updates.",
                liveNow = true,
                active = true
            ),
            LiveNewsBroadcast(
                id = "ug_galaxy_tv",
                publisherId = "system_public_uganda",
                title = "Galaxy TV Uganda Live",
                category = "Uganda Free-to-Air • Music & Youth",
                broadcasterName = "Galaxy TV",
                streamUrl = "https://livestream.galaxytv.ug/jikonkone/playlist.m3u8",
                qualityLabel = "720p HD",
                description = "Live Ugandan music videos, campus shows, entertainment talk, and urban culture.",
                liveNow = true,
                active = true
            ),
            LiveNewsBroadcast(
                id = "ug_tv_west",
                publisherId = "system_public_uganda",
                title = "TV West Uganda Live",
                category = "Uganda Free-to-Air • Regional Western",
                broadcasterName = "TV West",
                streamUrl = "https://stream.hydeinnovations.com/tvwest-flussonic/index.m3u8",
                qualityLabel = "720p HD",
                description = "Western Uganda regional news, Runyankole-Rukiga current affairs, sports, and culture.",
                liveNow = true,
                active = true
            ),
            LiveNewsBroadcast(
                id = "ug_wan_luo_tv",
                publisherId = "system_public_uganda",
                title = "Wan Luo TV Uganda Live",
                category = "Uganda Free-to-Air • Regional Northern",
                broadcasterName = "Wan Luo TV",
                streamUrl = "https://stream.hydeinnovations.com/luotv-flussonic/index.m3u8",
                qualityLabel = "720p HD",
                description = "Northern Uganda Luo free-to-air news, music, community programming, and regional sport.",
                liveNow = true,
                active = true
            ),
            LiveNewsBroadcast(
                id = "ug_tooro_tv",
                publisherId = "system_public_uganda",
                title = "Tooro TV Uganda Live",
                category = "Uganda Free-to-Air • Regional Western",
                broadcasterName = "Tooro TV",
                streamUrl = "https://media.hydeinnovations.com/Tooro_TV-srt/index.m3u8",
                qualityLabel = "720p HD",
                description = "Fort Portal and Tooro regional news, Rutooro cultural shows, and community updates.",
                liveNow = true,
                active = true
            ),
            LiveNewsBroadcast(
                id = "ug_tayari_west_tv",
                publisherId = "system_public_uganda",
                title = "Tayari West TV Uganda Live",
                category = "Uganda Free-to-Air • Regional",
                broadcasterName = "Tayari West TV",
                streamUrl = "https://stream.hydeinnovations.com/tarari-west/index.m3u8",
                qualityLabel = "720p HD",
                description = "Western Uganda regional entertainment, news bulletins, and lifestyle broadcasts.",
                liveNow = true,
                active = true
            ),
            LiveNewsBroadcast(
                id = "ug_ark_tv",
                publisherId = "system_public_uganda",
                title = "Ark TV Uganda Live",
                category = "Uganda Free-to-Air • Faith & Family",
                broadcasterName = "Ark TV",
                streamUrl = "https://stream.hydeinnovations.com/arktv-international/index.fmp4.m3u8",
                qualityLabel = "720p HD",
                description = "Entebbe free-to-air faith, community fellowship, and family programming.",
                liveNow = true,
                active = true
            ),
            LiveNewsBroadcast(
                id = "ug_krc_tv",
                publisherId = "system_public_uganda",
                title = "KRC TV Uganda Live",
                category = "Uganda Free-to-Air • Regional & News",
                broadcasterName = "KRC TV",
                streamUrl = "https://channels.ad-ug.com/live/ch03/index.m3u8",
                qualityLabel = "720p HD",
                description = "Kabarole & Rwenzori regional current affairs, community debates, and music.",
                liveNow = true,
                active = true
            ),
            LiveNewsBroadcast(
                id = "ug_rest_tv",
                publisherId = "system_public_uganda",
                title = "Rest TV Uganda Live",
                category = "Uganda Free-to-Air • Faith & Lifestyle",
                broadcasterName = "Rest TV",
                streamUrl = "https://channels.ad-ug.com/live/ch08/index.m3u8",
                qualityLabel = "720p HD",
                description = "Kampala free-to-air uplifting talk shows, worship broadcasts, and family programs.",
                liveNow = true,
                active = true
            ),
            LiveNewsBroadcast(
                id = "ug_ktv",
                publisherId = "system_public_uganda",
                title = "KTV (Kingdom TV) Uganda Live",
                category = "Uganda Free-to-Air • General & Culture",
                broadcasterName = "KTV",
                streamUrl = "https://stream.kingdommediaug.com/ktv/video.m3u8",
                qualityLabel = "720p HD",
                description = "Kingdom Media Uganda live television with local news, talk shows, and entertainment.",
                liveNow = true,
                active = true
            ),
            LiveNewsBroadcast(
                id = "ug_alpha_digital",
                publisherId = "system_public_uganda",
                title = "Alpha Digital Uganda Live",
                category = "Uganda Free-to-Air • Faith & Family",
                broadcasterName = "Alpha Digital",
                streamUrl = "https://streamfi-alphatvdgtl1.zettawiseroutes.com:8181/hls/stream.m3u8",
                qualityLabel = "720p HD",
                description = "Ugandan digital FTA inspiration, family programming, and community features.",
                liveNow = true,
                active = true
            ),
            LiveNewsBroadcast(
                id = "ug_btv",
                publisherId = "system_public_uganda",
                title = "BTV Uganda Live",
                category = "Uganda Free-to-Air • Entertainment",
                broadcasterName = "BTV",
                streamUrl = "https://streamfi-alphadgtl1.zettawiseroutes.com:8181/hls/stream.m3u8",
                qualityLabel = "720p HD",
                description = "Ugandan general entertainment, youth culture, and local broadcast programming.",
                liveNow = true,
                active = true
            ),
            LiveNewsBroadcast(
                id = "ug_dream_tv",
                publisherId = "system_public_uganda",
                title = "Dream TV Uganda Live",
                category = "Uganda Free-to-Air • Faith & Talk",
                broadcasterName = "Dream TV",
                streamUrl = "https://streamfi-dreamtv1.zettawiseroutes.com:8181/hls/stream.m3u8",
                qualityLabel = "720p HD",
                description = "Kampala free-to-air teachings, live services, and family entertainment.",
                liveNow = true,
                active = true
            ),
            LiveNewsBroadcast(
                id = "ug_fort_tv",
                publisherId = "system_public_uganda",
                title = "FORT TV Uganda Live",
                category = "Uganda Free-to-Air • Entertainment",
                broadcasterName = "FORT TV",
                streamUrl = "https://fort.co-works.org/memfs/87017643-274a-4bc0-a786-7767a0d159c2.m3u8",
                qualityLabel = "720p HD",
                description = "Ugandan music, urban talk, movies, and youth culture broadcasts.",
                liveNow = true,
                active = true
            ),
            LiveNewsBroadcast(
                id = "ug_glorious_times_tv",
                publisherId = "system_public_uganda",
                title = "Glorious Times TV Uganda Live",
                category = "Uganda Free-to-Air • Faith & Community",
                broadcasterName = "Glorious Times TV",
                streamUrl = "https://gttv-cdn.cybercdn.live/GTTV/Live/playlist.m3u8",
                qualityLabel = "720p HD",
                description = "Ugandan live faith broadcasts, community outreach, and gospel music.",
                liveNow = true,
                active = true
            ),
            LiveNewsBroadcast(
                id = "ug_ubc_tv",
                publisherId = "system_public_uganda",
                title = "UBC TV Uganda Live",
                category = "Uganda Free-to-Air • National",
                broadcasterName = "UBC TV Uganda",
                streamUrl = "https://uvotv-aniview.global.ssl.fastly.net/hls/live/2119694/ubc/playlist.m3u8",
                qualityLabel = "720p HD",
                description = "Uganda's national public broadcaster featuring live news, parliament, and cultural events.",
                liveNow = true,
                active = true
            ),
            LiveNewsBroadcast(
                id = "ug_ntv_uganda",
                publisherId = "system_public_uganda",
                title = "NTV Uganda Live",
                category = "Uganda Free-to-Air • News & TV",
                broadcasterName = "NTV Uganda",
                streamUrl = "https://uvotv-aniview.global.ssl.fastly.net/hls/live/2119694/ntvuganda/playlist.m3u8",
                qualityLabel = "720p HD",
                description = "Live Ugandan headlines, Akawungeezi, NTV Tonight, talk shows, and entertainment.",
                liveNow = true,
                active = true
            ),
            LiveNewsBroadcast(
                id = "ug_nbs_tv",
                publisherId = "system_public_uganda",
                title = "NBS Television Live",
                category = "Uganda Free-to-Air • News & Current Affairs",
                broadcasterName = "NBS TV Uganda",
                streamUrl = "https://uvotv-aniview.global.ssl.fastly.net/hls/live/2119694/nbs/playlist.m3u8",
                qualityLabel = "720p HD",
                description = "Breaking Ugandan political news, Frontline debates, sports, and live press briefings.",
                liveNow = true,
                active = true
            ),
            LiveNewsBroadcast(
                id = "ug_salt_tv",
                publisherId = "system_public_uganda",
                title = "Salt TV Uganda Live",
                category = "Uganda Free-to-Air • Faith & Family",
                broadcasterName = "Salt TV",
                streamUrl = "https://uvotv-aniview.global.ssl.fastly.net/hls/live/2119694/salttv/playlist.m3u8",
                qualityLabel = "720p HD",
                description = "Ugandan family lifestyle, gospel inspiration, community debates, and live events.",
                liveNow = true,
                active = true
            ),
            LiveNewsBroadcast(
                id = "ug_top_tv",
                publisherId = "system_public_uganda",
                title = "Top TV Uganda Live",
                category = "Uganda Free-to-Air • General",
                broadcasterName = "Top TV",
                streamUrl = "https://uvotv-aniview.global.ssl.fastly.net/hls/live/2119694/toptv/playlist.m3u8",
                qualityLabel = "720p HD",
                description = "Free-to-air Ugandan talk shows, Christian programming, news digests, and family broadcasts.",
                liveNow = true,
                active = true
            ),
            LiveNewsBroadcast(
                id = "ug_salaam_tv",
                publisherId = "system_public_uganda",
                title = "Salaam TV Uganda Live",
                category = "Uganda Free-to-Air • Culture & Community",
                broadcasterName = "Salaam TV",
                streamUrl = "https://uvotv-aniview.global.ssl.fastly.net/hls/live/2119694/salaamtv/playlist.m3u8",
                qualityLabel = "720p HD",
                description = "Ugandan Islamic & community affairs, news bulletins, educational panels, and family shows.",
                liveNow = true,
                active = true
            ),
            LiveNewsBroadcast(
                id = "ug_tv_east",
                publisherId = "system_public_uganda",
                title = "TV East Uganda Live",
                category = "Uganda Free-to-Air • Regional Eastern",
                broadcasterName = "TV East",
                streamUrl = "https://stream.hydeinnovations.com/boratv/index.m3u8",
                qualityLabel = "720p HD",
                description = "Eastern Uganda regional news, Ateso & Lugisu updates, local sports, and community shows.",
                liveNow = true,
                active = true
            )
        )

        // Verified, legally distributed public free-to-air African & international live channels
        val DEFAULT_FREE_BROADCASTS = listOf(
            LiveNewsBroadcast(
                id = "free_africanews_english",
                publisherId = "system_public",
                title = "Africanews 24/7 Live",
                category = "Pan-African & Global",
                broadcasterName = "Africanews",
                streamUrl = "https://cdn-euronews.akamaized.net/live/eds/africanews-en/25049/index.m3u8",
                qualityLabel = "720p HD",
                description = "Real-time coverage of African politics, development, sports, business, and culture.",
                liveNow = true,
                active = true
            ),
            LiveNewsBroadcast(
                id = "free_sabc_news_za",
                publisherId = "system_public",
                title = "SABC News Africa Live",
                category = "African News • South Africa",
                broadcasterName = "SABC News",
                streamUrl = "https://sabconetanw.cdn.mangomolo.com/news/smil:news.stream.smil/master.m3u8",
                qualityLabel = "720p HD",
                description = "24/7 public broadcasting newsroom covering Southern Africa, continent affairs, and sport.",
                liveNow = true,
                active = true
            ),
            LiveNewsBroadcast(
                id = "free_k24_kenya",
                publisherId = "system_public_eastafrica",
                title = "K24 TV Kenya Live",
                category = "East Africa • Kenya News & TV",
                broadcasterName = "K24 Kenya",
                streamUrl = "https://livecdn.premiumfree.tv/afxpstr/K24Backup/index.m3u8",
                qualityLabel = "720p HD",
                description = "Live Kenyan breaking news, East African current affairs, talk shows, and entertainment.",
                liveNow = true,
                active = true
            ),
            LiveNewsBroadcast(
                id = "free_inooro_kenya",
                publisherId = "system_public_eastafrica",
                title = "Inooro TV Kenya Live",
                category = "East Africa • Kenya TV",
                broadcasterName = "Inooro TV",
                streamUrl = "https://live-onesignal.royalmedia.co.ke/live/T-MxRsFebq6zx7k2QFMbLw.m3u8",
                qualityLabel = "720p HD",
                description = "Royal Media Services Kenya live television news, drama, and regional programming.",
                liveNow = true,
                active = true
            ),
            LiveNewsBroadcast(
                id = "free_akili_kids_ea",
                publisherId = "system_public_eastafrica",
                title = "Akili Kids! East Africa Live",
                category = "East Africa • Kids & Learning",
                broadcasterName = "Akili Kids!",
                streamUrl = "https://m6.livecdn.io/akilikids.co.ke/akilikids.smil/playlist.m3u8",
                qualityLabel = "720p HD",
                description = "Free-to-air East African children's educational TV with cartoons, science, and literacy.",
                liveNow = true,
                active = true
            ),
            LiveNewsBroadcast(
                id = "free_rtv_rwanda",
                publisherId = "system_public_eastafrica",
                title = "RTV Rwanda National Live",
                category = "East Africa • Rwanda Public TV",
                broadcasterName = "RTV Rwanda",
                streamUrl = "https://5c46fa289c89f.streamlock.net/rtv25/rtv/playlist.m3u8",
                qualityLabel = "720p HD",
                description = "Rwanda's national public broadcaster featuring news, regional updates, and culture.",
                liveNow = true,
                active = true
            ),
            LiveNewsBroadcast(
                id = "free_tv1_rwanda",
                publisherId = "system_public_eastafrica",
                title = "TV1 Rwanda Live",
                category = "East Africa • Entertainment & News",
                broadcasterName = "TV1 Rwanda",
                streamUrl = "https://live.tv1.rw/index.m3u8",
                qualityLabel = "720p HD",
                description = "Kigali live television covering East African entertainment, talk, and current affairs.",
                liveNow = true,
                active = true
            ),
            LiveNewsBroadcast(
                id = "free_bbc_news_uk",
                publisherId = "system_public",
                title = "BBC News International Live",
                category = "World Breaking News",
                broadcasterName = "BBC News",
                streamUrl = "https://vs-hls-push-ww-live.akamaized.net/x=4/i=urn:bbc:pips:service:bbc_news_channel_hd/mobile_wifi_main_hd_abr_v2.m3u8",
                qualityLabel = "720p HD",
                description = "24/7 BBC global news coverage, Focus on Africa, business bulletins, and world analysis.",
                liveNow = true,
                active = true
            ),
            LiveNewsBroadcast(
                id = "free_aljazeera_english",
                publisherId = "system_public",
                title = "Al Jazeera English 24/7",
                category = "Breaking World News",
                broadcasterName = "Al Jazeera",
                streamUrl = "https://live-hls-apps-aje-fa.getaj.net/AJE/index.m3u8",
                qualityLabel = "1080p Full HD",
                description = "Award-winning international journalism, investigative reporting, and breaking world news.",
                liveNow = true,
                active = true
            ),
            LiveNewsBroadcast(
                id = "free_france24_english",
                publisherId = "system_public",
                title = "France 24 International Live",
                category = "World Affairs",
                broadcasterName = "France 24",
                streamUrl = "https://live.france24.com/hls/live/2037218/F24_EN_HI_HLS/master_5000.m3u8",
                qualityLabel = "1080p Full HD",
                description = "24/7 public international news coverage, global debates, and breaking world events.",
                liveNow = true,
                active = true
            ),
            LiveNewsBroadcast(
                id = "free_dw_news_english",
                publisherId = "system_public",
                title = "DW News International Live",
                category = "In-Depth News",
                broadcasterName = "Deutsche Welle",
                streamUrl = "https://dwamdstream102.akamaized.net/hls/live/2015525/dwstream102/master.m3u8",
                qualityLabel = "1080p Full HD",
                description = "Germany's international public broadcaster providing unbiased, comprehensive global news.",
                liveNow = true,
                active = true
            ),
            LiveNewsBroadcast(
                id = "free_sky_news_uk",
                publisherId = "system_public",
                title = "Sky News 24/7 Live",
                category = "World Headlines",
                broadcasterName = "Sky News",
                streamUrl = "https://dash4.antik.sk/live/test_skynews/playlist.m3u8",
                qualityLabel = "1080p Full HD",
                description = "Live UK and international breaking news, live press briefings, and global reporting.",
                liveNow = true,
                active = true
            ),
            LiveNewsBroadcast(
                id = "free_euronews_english",
                publisherId = "system_public",
                title = "Euronews English Live",
                category = "European & Global News",
                broadcasterName = "Euronews",
                streamUrl = "https://cdn-euronews.akamaized.net/live/eds/euronews-en/25002/index.m3u8",
                qualityLabel = "1080p Full HD",
                description = "Continuous global news updates, science, economy, and European affairs.",
                liveNow = true,
                active = true
            ),
            LiveNewsBroadcast(
                id = "free_trt_world",
                publisherId = "system_public",
                title = "TRT World Global Live",
                category = "World Affairs & Features",
                broadcasterName = "TRT World",
                streamUrl = "https://tv-trtworld.medya.trt.com.tr/master.m3u8",
                qualityLabel = "1080p Full HD",
                description = "24/7 international news network covering global diplomacy, Africa, and world events.",
                liveNow = true,
                active = true
            ),
            LiveNewsBroadcast(
                id = "free_cgtn_english",
                publisherId = "system_public",
                title = "CGTN 24/7 Global Live News",
                category = "Global Headlines",
                broadcasterName = "CGTN English",
                streamUrl = "https://amg00405-rakutentv-cgtn-rakuten-i9tar.amagi.tv/master.m3u8",
                qualityLabel = "1080p Full HD",
                description = "Official free-to-air 24/7 global news, business dispatches, and world documentaries.",
                liveNow = true,
                active = true
            ),
            LiveNewsBroadcast(
                id = "free_cgtn_documentary",
                publisherId = "system_public",
                title = "CGTN Documentary Live",
                category = "Documentary & Science",
                broadcasterName = "CGTN Documentary",
                streamUrl = "https://dash3.antik.sk/live/test_cgtn_doc/playlist.m3u8",
                qualityLabel = "1080p Full HD",
                description = "Free-to-air nature, wildlife, history, technology, and global human-interest documentaries.",
                liveNow = true,
                active = true
            ),
            LiveNewsBroadcast(
                id = "free_nhk_world_japan",
                publisherId = "system_public",
                title = "NHK World-Japan Live",
                category = "Asia & Science News",
                broadcasterName = "NHK World",
                streamUrl = "https://media-tyo.hls.nhkworld.jp/hls/w/live/master.m3u8",
                qualityLabel = "1080p Full HD",
                description = "Japan's public broadcaster offering world news, documentaries, culture, and tech shows.",
                liveNow = true,
                active = true
            ),
            LiveNewsBroadcast(
                id = "free_cna_asia",
                publisherId = "system_public",
                title = "CNA International News Live",
                category = "Asia & Global Business",
                broadcasterName = "CNA",
                streamUrl = "https://d2e1asnsl7br7b.cloudfront.net/7782e205e72f43aeb4a48ec97f66ebbe/index.m3u8",
                qualityLabel = "1080p Full HD",
                description = "24/7 Singapore-based news channel covering Asia-Pacific business, tech, and global news.",
                liveNow = true,
                active = true
            ),
            LiveNewsBroadcast(
                id = "free_abc_news_us",
                publisherId = "system_public",
                title = "ABC News Live 24/7",
                category = "US & World Headlines",
                broadcasterName = "ABC News Live",
                streamUrl = "https://jmp2.uk/plu-6508be683a0d700008c534e4.m3u8",
                qualityLabel = "1080p Full HD",
                description = "Live American and international breaking news, prime reporting, and special coverage.",
                liveNow = true,
                active = true
            ),
            LiveNewsBroadcast(
                id = "free_nbc_news_now",
                publisherId = "system_public",
                title = "NBC News NOW Live",
                category = "US & World News",
                broadcasterName = "NBC News NOW",
                streamUrl = "https://xumo-drct-nbcnn-ir8ze.fast.nbcuni.com/live/master.m3u8",
                qualityLabel = "1080p Full HD",
                description = "Streaming 24/7 network delivering live news reports, headlines, and global updates.",
                liveNow = true,
                active = true
            ),
            LiveNewsBroadcast(
                id = "free_cbs_news_247",
                publisherId = "system_public",
                title = "CBS News 24/7 Live",
                category = "US & Global Coverage",
                broadcasterName = "CBS News",
                streamUrl = "https://jmp2.uk/plu-6350fdd266e9ea0007bedec5.m3u8",
                qualityLabel = "720p HD",
                description = "Round-the-clock live news, 60 Minutes investigations, and breaking world dispatches.",
                liveNow = true,
                active = true
            ),
            LiveNewsBroadcast(
                id = "free_bloomberg_tv",
                publisherId = "system_public",
                title = "Bloomberg TV Global Markets",
                category = "Global Business & Tech",
                broadcasterName = "Bloomberg TV",
                streamUrl = "https://bloomberg.com/media-manifest/streams/eu.m3u8",
                qualityLabel = "1080p Full HD",
                description = "Live financial markets, technology coverage, and global economic interviews.",
                liveNow = true,
                active = true
            ),
            LiveNewsBroadcast(
                id = "free_cnbc_uk",
                publisherId = "system_public",
                title = "CNBC International Live",
                category = "Markets & Finance",
                broadcasterName = "CNBC",
                streamUrl = "https://amg01079-nbcuuk-amg01079c2-samsung-gb-1258.playouts.now.amagi.tv/playlist.m3u8",
                qualityLabel = "720p HD",
                description = "Global financial news, market opening coverage, and executive briefings.",
                liveNow = true,
                active = true
            ),
            LiveNewsBroadcast(
                id = "free_fifa_plus_sports",
                publisherId = "system_public",
                title = "FIFA+ Live Football Channel",
                category = "Live Sports & Football",
                broadcasterName = "FIFA+",
                streamUrl = "https://jmp2.uk/plu-66997e8d3a4ad20008e50be9.m3u8",
                qualityLabel = "1080p Full HD",
                description = "Official free FIFA+ football matches, classic World Cup replays, and tournament highlights.",
                liveNow = true,
                active = true
            ),
            LiveNewsBroadcast(
                id = "free_redbull_tv_sports",
                publisherId = "system_public",
                title = "Red Bull TV Live Sports & Events",
                category = "Live Sports & Action",
                broadcasterName = "Red Bull Media",
                streamUrl = "https://rbmn-live.akamaized.net/hls/live/590964/BoRB-AT/master.m3u8",
                qualityLabel = "1080p HD",
                description = "Official free live sports competitions, motorsports, extreme sports, and adventure events.",
                liveNow = true,
                active = true
            ),
            LiveNewsBroadcast(
                id = "free_real_madrid_tv",
                publisherId = "system_public",
                title = "Real Madrid TV Live",
                category = "Live Sports & Football",
                broadcasterName = "Real Madrid TV",
                streamUrl = "https://rmtv.akamaized.net/hls/live/2043153/rmtv-es-web/master.m3u8",
                qualityLabel = "1080p Full HD",
                description = "Official club broadcast featuring training sessions, youth matches, and match analysis.",
                liveNow = true,
                active = true
            ),
            LiveNewsBroadcast(
                id = "free_fubo_sports",
                publisherId = "system_public",
                title = "fubo Sports Network Live",
                category = "Live Sports & Entertainment",
                broadcasterName = "fubo Sports",
                streamUrl = "https://dnf08l6u6uxnz.cloudfront.net/master.m3u8",
                qualityLabel = "720p HD",
                description = "Free live sports events, combat sports, football talk, and athlete features.",
                liveNow = true,
                active = true
            ),
            LiveNewsBroadcast(
                id = "free_trace_urban_africa",
                publisherId = "system_public",
                title = "Trace Urban Africa Live",
                category = "Music & Entertainment",
                broadcasterName = "Trace Urban",
                streamUrl = "https://channels.trace.plus/Traceprod/URBAN_AFRIC_FR_hd/index.m3u8",
                qualityLabel = "1080p Full HD",
                description = "24/7 Afrobeats, hip-hop, R&B, and urban music videos across Africa and the world.",
                liveNow = true,
                active = true
            ),
            LiveNewsBroadcast(
                id = "free_trace_sport_stars",
                publisherId = "system_public",
                title = "Trace Sport Stars Live",
                category = "Sports Lifestyle & Entertainment",
                broadcasterName = "Trace Sport Stars",
                streamUrl = "https://lightning-tracesport-samsungau.amagi.tv/playlist.m3u8",
                qualityLabel = "1080p Full HD",
                description = "Profiles, stories, and behind-the-scenes entertainment from global sports icons.",
                liveNow = true,
                active = true
            ),
            LiveNewsBroadcast(
                id = "free_daystar_tv",
                publisherId = "system_public",
                title = "Daystar Television Network Live",
                category = "Faith & Family",
                broadcasterName = "Daystar TV",
                streamUrl = "https://live-mcl.cdn01.net/smarttv/48vy43564/playlist.m3u8",
                qualityLabel = "720p HD",
                description = "24/7 international faith, inspirational preaching, gospel music, and family programs.",
                liveNow = true,
                active = true
            ),
            LiveNewsBroadcast(
                id = "free_tbn_plus",
                publisherId = "system_public",
                title = "TBN+ Inspire Live",
                category = "Faith & Family",
                broadcasterName = "TBN+",
                streamUrl = "https://a-cdn.klowdtv.com/live3/tbn_720p/playlist.m3u8",
                qualityLabel = "720p HD",
                description = "Global Christian television featuring worship, talk shows, and family films.",
                liveNow = true,
                active = true
            )
        )
    }
}
