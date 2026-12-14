package com.example.data.repository

import android.util.Log
import com.example.model.LiveMatchChannel
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.util.Locale
import java.util.UUID

class LiveMatchChannelRepository(
    private val firestore: FirebaseFirestore,
    private val streamVerifier: LiveTvStreamVerifier = LiveTvStreamVerifier.shared,
    private val freeFootballDirectory: FreeFootballChannelsDirectory = FreeFootballChannelsDirectory.shared
) {
    private val collection = firestore.collection(COLLECTION_LIVE_MATCH_CHANNELS)
    private val refreshTick = MutableStateFlow(0)

    private fun DocumentSnapshot.toChannelOrNull(): LiveMatchChannel? =
        runCatching {
            toObject(LiveMatchChannel::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        }.onFailure { err ->
            Log.w(TAG, "Skipping malformed liveMatchChannel doc $id", err)
        }.getOrNull()

    fun refreshChannels() {
        refreshTick.value += 1
    }

    fun observeActiveChannels(): Flow<List<LiveMatchChannel>> = callbackFlow {
        var latestRemoteChannels: List<LiveMatchChannel> = emptyList()
        var verifyJob: Job? = null

        fun mergeChannels(
            curator: List<LiveMatchChannel>,
            defaults: List<LiveMatchChannel>,
            publicFootball: List<LiveMatchChannel>
        ): List<LiveMatchChannel> {
            val seenIds = HashSet<String>()
            val seenUrls = HashSet<String>()
            return buildList {
                for (ch in curator + defaults + publicFootball) {
                    val urlKey = ch.streamUrl.trim().lowercase(Locale.US)
                    if (seenIds.add(ch.id) && (urlKey.isBlank() || seenUrls.add(urlKey))) {
                        add(ch)
                    }
                }
            }
        }

        fun scheduleVerifyAndEmit(bypassCache: Boolean = false) {
            val cachedPublicFootball = freeFootballDirectory.getCachedChannels()
            trySend(mergeChannels(latestRemoteChannels, DEFAULT_SPORTS_CHANNELS, cachedPublicFootball))

            verifyJob?.cancel()
            verifyJob = launch(Dispatchers.IO) {
                // Curator-added broadcast links are explicitly published in Curator Studio and must
                // never be silently dropped by the background probe; verify only built-in defaults.
                val verifiedDefaults = streamVerifier.verifyMatchChannels(
                    candidates = DEFAULT_SPORTS_CHANNELS,
                    extraFallbacksProvider = { channel ->
                        getFallbackUrls(
                            channelId = channel.id,
                            title = channel.matchTitle,
                            currentStreamUrl = channel.streamUrl
                        )
                    },
                    bypassCache = bypassCache
                )
                trySend(mergeChannels(latestRemoteChannels, verifiedDefaults, cachedPublicFootball))

                // Sync verified free public football & live match channels from open directories
                val base = latestRemoteChannels + verifiedDefaults
                val existingUrls = base.map { it.streamUrl.trim().lowercase(Locale.US) }.toSet()
                val existingNameKeys = base.mapNotNull { ch ->
                    PublicLiveTvPlaylistParser.normalizedChannelKey(
                        ch.homeTeam.ifBlank { ch.matchTitle }
                    ).takeIf { it.isNotBlank() }
                }.toSet()

                val syncedFootball = runCatching {
                    freeFootballDirectory.fetchVerifiedFootballChannels(
                        existingUrls = existingUrls,
                        existingNameKeys = existingNameKeys,
                        forceRefresh = bypassCache
                    )
                }.getOrDefault(cachedPublicFootball)

                trySend(mergeChannels(latestRemoteChannels, verifiedDefaults, syncedFootball))
            }
        }

        scheduleVerifyAndEmit(bypassCache = false)

        val refreshJob = launch {
            refreshTick.collect { tick ->
                if (tick > 0) {
                    scheduleVerifyAndEmit(bypassCache = true)
                }
            }
        }

        val registration = collection
            .whereEqualTo("active", true)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.w(TAG, "observeActiveChannels error", error)
                    scheduleVerifyAndEmit(bypassCache = false)
                    return@addSnapshotListener
                }
                latestRemoteChannels = snapshot?.documents
                    ?.mapNotNull { it.toChannelOrNull() }
                    ?.sortedWith(
                        compareByDescending<LiveMatchChannel> { it.liveNow }
                            .thenByDescending { it.updatedAt?.seconds ?: 0L }
                    )
                    .orEmpty()
                scheduleVerifyAndEmit(bypassCache = false)
            }
        awaitClose {
            verifyJob?.cancel()
            refreshJob.cancel()
            registration.remove()
        }
    }

    fun observeCuratorChannels(publisherId: String): Flow<List<LiveMatchChannel>> = callbackFlow {
        if (publisherId.isBlank()) {
            trySend(emptyList())
            awaitClose { }
            return@callbackFlow
        }
        val registration = collection
            .whereEqualTo("publisherId", publisherId)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.w(TAG, "observeCuratorChannels error", error)
                    close(error)
                    return@addSnapshotListener
                }
                val channels = snapshot?.documents
                    ?.mapNotNull { it.toChannelOrNull() }
                    ?.sortedByDescending { it.updatedAt?.seconds ?: 0L }
                    .orEmpty()
                trySend(channels)
            }
        awaitClose { registration.remove() }
    }

    suspend fun saveChannel(
        existingId: String?,
        publisherId: String,
        matchTitle: String,
        competition: String,
        homeTeam: String,
        awayTeam: String,
        streamUrl: String,
        qualityLabel: String,
        kickoffInfo: String,
        liveNow: Boolean,
        active: Boolean
    ): Result<String> {
        val rawStream = streamUrl.trim()
        val cleanStream = when {
            rawStream.startsWith("http://", ignoreCase = true) ->
                "https://" + rawStream.substring(7)
            !rawStream.startsWith("https://", ignoreCase = true) && rawStream.isNotBlank() ->
                "https://$rawStream"
            else -> rawStream
        }
        if (!cleanStream.startsWith("https://")) {
            return Result.failure(IllegalArgumentException("Live stream URL must start with https://"))
        }

        val docId = existingId?.takeIf { it.isNotBlank() && ID_REGEX.matches(it) }
            ?: generateChannelDocId(matchTitle)

        return safeFirestoreWrite {
            if (existingId.isNullOrBlank()) {
                val payload = LiveMatchChannel.createPayload(
                    publisherId = publisherId,
                    matchTitle = matchTitle,
                    competition = competition,
                    homeTeam = homeTeam,
                    awayTeam = awayTeam,
                    streamUrl = cleanStream,
                    qualityLabel = qualityLabel,
                    kickoffInfo = kickoffInfo,
                    liveNow = liveNow,
                    active = active
                )
                collection.document(docId).set(payload).await()
            } else {
                val payload = LiveMatchChannel.updatePayload(
                    matchTitle = matchTitle,
                    competition = competition,
                    homeTeam = homeTeam,
                    awayTeam = awayTeam,
                    streamUrl = cleanStream,
                    qualityLabel = qualityLabel,
                    kickoffInfo = kickoffInfo,
                    liveNow = liveNow,
                    active = active
                )
                collection.document(docId).update(payload).await()
            }
            docId
        }
    }

    suspend fun toggleActive(channelId: String, nextActive: Boolean): Result<Unit> = safeFirestoreWrite {
        collection.document(channelId).update(
            mapOf(
                "active" to nextActive,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    suspend fun toggleLiveNow(channelId: String, nextLiveNow: Boolean): Result<Unit> = safeFirestoreWrite {
        collection.document(channelId).update(
            mapOf(
                "liveNow" to nextLiveNow,
                "kickoffInfo" to if (nextLiveNow) "LIVE NOW" else "Scheduled",
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    suspend fun deleteChannel(channelId: String): Result<Unit> = safeFirestoreWrite {
        collection.document(channelId).delete().await()
    }

    private suspend inline fun <T> safeFirestoreWrite(
        path: String = COLLECTION_LIVE_MATCH_CHANNELS,
        operation: OperationType = OperationType.WRITE,
        block: () -> T
    ): Result<T> {
        return try {
            Result.success(block())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, operation, path)
            Result.failure(e)
        }
    }

    private fun generateChannelDocId(matchTitle: String): String {
        val slug = matchTitle.lowercase()
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .take(32)
            .ifBlank { "match" }
        val suffix = UUID.randomUUID().toString().replace("-", "").take(8)
        return "${slug}_$suffix"
    }

    companion object {
        const val COLLECTION_LIVE_MATCH_CHANNELS = "liveMatchChannels"
        private val ID_REGEX = Regex("^[a-zA-Z0-9_\\-]+$")
        private const val TAG = "LiveMatchChannelRepo"

        fun getFallbackUrls(
            channelId: String,
            title: String,
            currentStreamUrl: String
        ): List<String> = LiveNewsBroadcastRepository.getFallbackUrls(
            broadcastId = channelId.replace("ug_sports_", "ug_"),
            titleOrName = title,
            currentStreamUrl = currentStreamUrl
        )

        fun isCuratorBroadcast(channel: LiveMatchChannel): Boolean =
            channel.publisherId != "system_public" &&
                channel.publisherId != "system_public_uganda" &&
                !channel.id.startsWith("free_", ignoreCase = true) &&
                !channel.id.startsWith("ug_sports_", ignoreCase = true)

        fun isUgandaSportsChannel(channel: LiveMatchChannel): Boolean {
            if (channel.id.startsWith("ug_", ignoreCase = true)) return true
            if (channel.id.startsWith("free_", ignoreCase = true) ||
                channel.publisherId == "system_public"
            ) {
                return false
            }
            val text = "${channel.matchTitle} ${channel.competition} ${channel.homeTeam} ${channel.awayTeam}"
                .lowercase(Locale.US)
            return text.contains("uganda") ||
                text.contains("kbs") ||
                text.contains("spark tv") ||
                text.contains("ubc") ||
                text.contains("nbs") ||
                text.contains("ntv") ||
                text.contains("bukedde") ||
                text.contains("salt") ||
                text.contains("galaxy") ||
                text.contains("tv west") ||
                text.contains("tv east") ||
                text.contains("wan luo") ||
                text.contains("tooro") ||
                text.contains("krc") ||
                text.contains("ktv") ||
                text.contains("channel 44") ||
                text.contains("bbs") ||
                text.contains("sanyuka") ||
                text.contains("upl")
        }

        val DEFAULT_SPORTS_CHANNELS = listOf(
            LiveMatchChannel(
                id = "free_fifa_plus_sports",
                publisherId = "system_public",
                matchTitle = "FIFA+ Live Football & Tournaments",
                competition = "Global Football Broadcast",
                homeTeam = "FIFA+",
                awayTeam = "World Football",
                streamUrl = "https://jmp2.uk/plu-66997e8d3a4ad20008e50be9.m3u8",
                qualityLabel = "1080p Full HD",
                kickoffInfo = "LIVE NOW",
                liveNow = true,
                active = true
            ),
            LiveMatchChannel(
                id = "free_redbull_tv_sports",
                publisherId = "system_public",
                matchTitle = "Red Bull TV Live Sports & Extreme Events",
                competition = "Global Sports Broadcast",
                homeTeam = "Live Sports",
                awayTeam = "World Tour",
                streamUrl = "https://rbmn-live.akamaized.net/hls/live/590964/BoRB-AT/master.m3u8",
                qualityLabel = "1080p Full HD",
                kickoffInfo = "LIVE NOW",
                liveNow = true,
                active = true
            ),
            LiveMatchChannel(
                id = "free_real_madrid_tv",
                publisherId = "system_public",
                matchTitle = "Real Madrid TV — Training & Club Live",
                competition = "Global Football Club TV",
                homeTeam = "Real Madrid",
                awayTeam = "Club Live",
                streamUrl = "https://rmtv.akamaized.net/hls/live/2043153/rmtv-es-web/master.m3u8",
                qualityLabel = "1080p Full HD",
                kickoffInfo = "LIVE NOW",
                liveNow = true,
                active = true
            ),
            LiveMatchChannel(
                id = "free_fubo_sports",
                publisherId = "system_public",
                matchTitle = "fubo Sports Network Live",
                competition = "Global Sports & Combat",
                homeTeam = "fubo Sports",
                awayTeam = "Live Studio",
                streamUrl = "https://dnf08l6u6uxnz.cloudfront.net/master.m3u8",
                qualityLabel = "720p HD",
                kickoffInfo = "LIVE NOW",
                liveNow = true,
                active = true
            ),
            LiveMatchChannel(
                id = "free_sportsgrid",
                publisherId = "system_public",
                matchTitle = "SportsGrid — Live Matchday & Odds Desk",
                competition = "Global Sports Network",
                homeTeam = "Matchday",
                awayTeam = "Analysis",
                streamUrl = "https://sportsgrid-tribal.amagi.tv/playlist.m3u8",
                qualityLabel = "1080p Full HD",
                kickoffInfo = "LIVE NOW",
                liveNow = true,
                active = true
            ),
            LiveMatchChannel(
                id = "free_trace_sport_stars",
                publisherId = "system_public",
                matchTitle = "Trace Sport Stars — Athlete Stories & Live",
                competition = "Sports Lifestyle & Features",
                homeTeam = "Sports",
                awayTeam = "World",
                streamUrl = "https://lightning-tracesport-samsungau.amagi.tv/playlist.m3u8",
                qualityLabel = "1080p Full HD",
                kickoffInfo = "LIVE NOW",
                liveNow = true,
                active = true
            ),
            LiveMatchChannel(
                id = "ug_sports_kbs_tv",
                publisherId = "system_public_uganda",
                matchTitle = "KBS TV Uganda — Live Sport & Local Desk",
                competition = "Uganda FTA • Kampala Live",
                homeTeam = "KBS TV",
                awayTeam = "Kampala",
                streamUrl = "https://kbstv.co.ug/live/abr/master.m3u8",
                qualityLabel = "720p HD",
                kickoffInfo = "UGANDA FTA",
                liveNow = true,
                active = true
            ),
            LiveMatchChannel(
                id = "ug_sports_spark_tv",
                publisherId = "system_public_uganda",
                matchTitle = "Spark TV Uganda — Matchday & Entertainment",
                competition = "Uganda FTA • Live TV",
                homeTeam = "Spark TV",
                awayTeam = "Uganda",
                streamUrl = "https://ams-2629.antmedia.cloud/LiveApp/streams/spark2026_adaptive.m3u8",
                qualityLabel = "720p HD",
                kickoffInfo = "UGANDA FTA",
                liveNow = true,
                active = true
            ),
            LiveMatchChannel(
                id = "ug_sports_bbs_tv",
                publisherId = "system_public_uganda",
                matchTitle = "BBS TV Uganda — Masaza Cup & Local Sport",
                competition = "Uganda FTA • Football & Culture",
                homeTeam = "BBS TV",
                awayTeam = "Masaza",
                streamUrl = "https://bbstv.ug/hls/ch01/index.m3u8",
                qualityLabel = "720p HD",
                kickoffInfo = "UGANDA FTA",
                liveNow = true,
                active = true
            ),
            LiveMatchChannel(
                id = "ug_sports_bukedde_tv_1",
                publisherId = "system_public_uganda",
                matchTitle = "Bukedde TV 1 — Local Matchday Coverage",
                competition = "Uganda FTA • Sports & News",
                homeTeam = "Kampala",
                awayTeam = "Live TV",
                streamUrl = "https://stream.hydeinnovations.com/bukedde1flussonic/index.m3u8",
                qualityLabel = "720p HD",
                kickoffInfo = "UGANDA FTA",
                liveNow = true,
                active = true
            ),
            LiveMatchChannel(
                id = "ug_sports_bukedde_tv_2",
                publisherId = "system_public_uganda",
                matchTitle = "Bukedde TV 2 — Weekend Sport & Entertainment",
                competition = "Uganda FTA • Live TV",
                homeTeam = "Uganda",
                awayTeam = "Studio",
                streamUrl = "https://stream.hydeinnovations.com/bukedde2flussonic/index.m3u8",
                qualityLabel = "720p HD",
                kickoffInfo = "UGANDA FTA",
                liveNow = true,
                active = true
            ),
            LiveMatchChannel(
                id = "ug_sports_galaxy_tv",
                publisherId = "system_public_uganda",
                matchTitle = "Galaxy TV Uganda — Urban Sports & Live Shows",
                competition = "Uganda FTA • Live TV",
                homeTeam = "Galaxy",
                awayTeam = "Live TV",
                streamUrl = "https://livestream.galaxytv.ug/jikonkone/playlist.m3u8",
                qualityLabel = "720p HD",
                kickoffInfo = "UGANDA FTA",
                liveNow = true,
                active = true
            ),
            LiveMatchChannel(
                id = "ug_sports_tv_west",
                publisherId = "system_public_uganda",
                matchTitle = "TV West Uganda — Regional Sports & News",
                competition = "Uganda FTA • Western Region",
                homeTeam = "Western UG",
                awayTeam = "Live TV",
                streamUrl = "https://stream.hydeinnovations.com/tvwest-flussonic/index.m3u8",
                qualityLabel = "720p HD",
                kickoffInfo = "UGANDA FTA",
                liveNow = true,
                active = true
            ),
            LiveMatchChannel(
                id = "ug_sports_wan_luo_tv",
                publisherId = "system_public_uganda",
                matchTitle = "Wan Luo TV — Northern Uganda Sports",
                competition = "Uganda FTA • Northern Region",
                homeTeam = "Wan Luo",
                awayTeam = "Live TV",
                streamUrl = "https://stream.hydeinnovations.com/luotv-flussonic/index.m3u8",
                qualityLabel = "720p HD",
                kickoffInfo = "UGANDA FTA",
                liveNow = true,
                active = true
            ),
            LiveMatchChannel(
                id = "ug_sports_channel_44",
                publisherId = "system_public_uganda",
                matchTitle = "Channel 44 Uganda — Community Live TV",
                competition = "Uganda FTA • Kampala Live",
                homeTeam = "Channel 44",
                awayTeam = "Uganda",
                streamUrl = "https://channels.ad-ug.com/live/ch32/index.m3u8",
                qualityLabel = "720p HD",
                kickoffInfo = "UGANDA FTA",
                liveNow = true,
                active = true
            ),
            LiveMatchChannel(
                id = "ug_sports_nbs_tv",
                publisherId = "system_public_uganda",
                matchTitle = "NBS TV Uganda — Football & Sports Desk",
                competition = "Uganda FTA • Sports & UPL",
                homeTeam = "Uganda PL",
                awayTeam = "Sports Live",
                streamUrl = "https://uvotv-aniview.global.ssl.fastly.net/hls/live/2119694/nbs/playlist.m3u8",
                qualityLabel = "720p HD",
                kickoffInfo = "UGANDA FTA",
                liveNow = true,
                active = true
            ),
            LiveMatchChannel(
                id = "ug_sports_ubc_tv",
                publisherId = "system_public_uganda",
                matchTitle = "UBC TV Uganda — Cranes & National Sports",
                competition = "Uganda FTA • National Sport",
                homeTeam = "Uganda",
                awayTeam = "Live TV",
                streamUrl = "https://uvotv-aniview.global.ssl.fastly.net/hls/live/2119694/ubc/playlist.m3u8",
                qualityLabel = "720p HD",
                kickoffInfo = "UGANDA FTA",
                liveNow = true,
                active = true
            ),
            LiveMatchChannel(
                id = "ug_sports_ntv_uganda",
                publisherId = "system_public_uganda",
                matchTitle = "NTV Uganda — Matchday & Premier Sports",
                competition = "Uganda FTA • Football & News",
                homeTeam = "Matchday",
                awayTeam = "Studio",
                streamUrl = "https://uvotv-aniview.global.ssl.fastly.net/hls/live/2119694/ntvuganda/playlist.m3u8",
                qualityLabel = "720p HD",
                kickoffInfo = "UGANDA FTA",
                liveNow = true,
                active = true
            ),
            LiveMatchChannel(
                id = "ug_sports_salt_tv",
                publisherId = "system_public_uganda",
                matchTitle = "Salt TV Uganda — Live Community & Sport",
                competition = "Uganda FTA • Kampala Live",
                homeTeam = "Salt TV",
                awayTeam = "Live Feed",
                streamUrl = "https://uvotv-aniview.global.ssl.fastly.net/hls/live/2119694/salttv/playlist.m3u8",
                qualityLabel = "720p HD",
                kickoffInfo = "UGANDA FTA",
                liveNow = true,
                active = true
            )
        )
    }
}
