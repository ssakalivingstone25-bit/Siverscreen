package com.example.data.repository

import android.util.Log
import com.example.model.LiveNewsBroadcast
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.Locale
import java.util.concurrent.TimeUnit

class LiveNewsBroadcastRepository(
    private val firestore: FirebaseFirestore,
    private val httpClient: OkHttpClient = defaultPlaylistHttpClient()
) {
    private val syncMutex = Mutex()
    private val syncedUgandaBroadcasts = MutableStateFlow<List<LiveNewsBroadcast>>(emptyList())
    private var lastSyncedAtMillis: Long = 0L

    fun observeActiveBroadcasts(): Flow<List<LiveNewsBroadcast>> = callbackFlow {
        var latestRemoteBroadcasts: List<LiveNewsBroadcast> = emptyList()

        fun emitMerged() {
            trySend(mergeBroadcastLists(latestRemoteBroadcasts, syncedUgandaBroadcasts.value))
        }

        // Emit built-in Ugandan FTA + international FTA channels immediately so UI is never empty
        emitMerged()

        // Keep emitting whenever live Ugandan IPTV directory sync updates
        val syncJob = launch {
            syncedUgandaBroadcasts.collect {
                emitMerged()
            }
        }

        // Trigger initial live Ugandan FTA sync on background IO dispatcher
        launch(Dispatchers.IO) {
            fetchUgandaFreeBroadcasts(forceRefresh = false)
        }

        val listener = firestore.collection(COLLECTION_BROADCASTS)
            .whereEqualTo("active", true)
            .orderBy("updatedAt", Query.Direction.DESCENDING)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    emitMerged()
                    return@addSnapshotListener
                }
                latestRemoteBroadcasts = snapshot?.documents.orEmpty().mapNotNull { doc ->
                    runCatching { doc.toObject(LiveNewsBroadcast::class.java) }.getOrNull()
                }
                emitMerged()
            }

        awaitClose {
            syncJob.cancel()
            listener.remove()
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
            for (playlistUrl in UGANDA_PLAYLIST_ENDPOINTS) {
                val parsed = runCatching {
                    val request = Request.Builder()
                        .url(playlistUrl)
                        .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) SilverScreenLiveTV/1.0")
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
                }.getOrNull()

                if (!parsed.isNullOrEmpty()) {
                    syncMutex.withLock {
                        syncedUgandaBroadcasts.value = parsed
                        lastSyncedAtMillis = System.currentTimeMillis()
                    }
                    return@withContext parsed
                }
            }
            syncedUgandaBroadcasts.value
        }
    }

    suspend fun saveBroadcast(broadcastId: String, payload: Map<String, Any>): Result<Unit> =
        runCatching {
            val ref = if (broadcastId.isNotBlank()) {
                firestore.collection(COLLECTION_BROADCASTS).document(broadcastId)
            } else {
                firestore.collection(COLLECTION_BROADCASTS).document()
            }
            ref.set(payload).await()
        }

    suspend fun deleteBroadcast(broadcastId: String): Result<Unit> =
        runCatching {
            if (broadcastId.isBlank()) error("Invalid broadcast ID")
            firestore.collection(COLLECTION_BROADCASTS).document(broadcastId).delete().await()
        }

    companion object {
        private const val TAG = "LiveNewsBroadcastRepo"
        const val COLLECTION_BROADCASTS = "liveNewsBroadcasts"
        private const val SYNC_CACHE_TTL_MS = 10 * 60 * 1000L

        private val UGANDA_PLAYLIST_ENDPOINTS = listOf(
            "https://iptv-org.github.io/iptv/countries/ug.m3u",
            "https://raw.githubusercontent.com/iptv-org/iptv/master/streams/ug.m3u"
        )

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
            // 4. Verified international free-to-air broadcasts
            ordered += DEFAULT_FREE_BROADCASTS
            return PublicLiveTvPlaylistParser.deduplicateBroadcasts(ordered)
        }

        fun isUgandaBroadcast(broadcast: LiveNewsBroadcast): Boolean {
            if (broadcast.id.startsWith("ug_", ignoreCase = true)) return true
            val combined = "${broadcast.title} ${broadcast.category} ${broadcast.broadcasterName} ${broadcast.description}"
                .lowercase(Locale.US)
            return combined.contains("uganda") ||
                combined.contains("bukedde") ||
                combined.contains("nbs") ||
                combined.contains("ntv") ||
                combined.contains("ubc") ||
                combined.contains("salt tv") ||
                combined.contains("tv west") ||
                combined.contains("kampala")
        }

        // Curated Ugandan free-to-air HTTPS public HLS broadcasts (always available offline/cold-start)
        val DEFAULT_UGANDA_BROADCASTS = listOf(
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
                id = "ug_nbs_tv",
                publisherId = "system_public_uganda",
                title = "NBS Television Live",
                category = "Uganda Free-to-Air • News & Current Affairs",
                broadcasterName = "NBS TV Uganda",
                streamUrl = "https://readymedia.moderntv.cloud:8092/distribute/readymedia/NBSTV_stream_qb/5-20-hls/live.m3u8",
                qualityLabel = "720p HD",
                description = "Breaking Ugandan political news, Frontline debates, sports, and live press briefings.",
                liveNow = true,
                active = true
            )
        )

        // Verified, legally distributed public free-to-air international news & live event streams
        val DEFAULT_FREE_BROADCASTS = listOf(
            LiveNewsBroadcast(
                id = "free_cgtn_english",
                publisherId = "system_public",
                title = "CGTN 24/7 Global Live News",
                category = "Global Headlines",
                broadcasterName = "CGTN English",
                streamUrl = "https://live.cgtn.com/1000/prog_index.m3u8",
                qualityLabel = "1080p Full HD",
                description = "Official free-to-air 24/7 global news, business dispatches, and world documentaries.",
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
                id = "free_africanews_english",
                publisherId = "system_public",
                title = "Africanews 24/7 Live",
                category = "Pan-African & Global",
                broadcasterName = "Africanews",
                streamUrl = "https://d35j504z0x2vu2.cloudfront.net/v1/master/0bc8e8376bd8417a1b6761138aa41c26c7309312/africanews/africanews-en.m3u8",
                qualityLabel = "720p HD",
                description = "Real-time coverage of African politics, development, sports, business, and culture.",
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
                id = "free_aljazeera_english",
                publisherId = "system_public",
                title = "Al Jazeera English 24/7",
                category = "Breaking World News",
                broadcasterName = "Al Jazeera",
                streamUrl = "https://live-hls-web-aje.getaj.net/AJE/index.m3u8",
                qualityLabel = "HD Live",
                description = "Award-winning international journalism, investigative reporting, and breaking world news.",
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
            )
        )
    }
}
