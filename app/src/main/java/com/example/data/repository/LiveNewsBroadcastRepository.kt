package com.example.data.repository

import com.example.model.LiveNewsBroadcast
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

class LiveNewsBroadcastRepository(
    private val firestore: FirebaseFirestore
) {
    fun observeActiveBroadcasts(): Flow<List<LiveNewsBroadcast>> = callbackFlow {
        // Emit default public broadcasts immediately so UI has channels instantly
        trySend(DEFAULT_FREE_BROADCASTS)

        val listener = firestore.collection(COLLECTION_BROADCASTS)
            .whereEqualTo("active", true)
            .orderBy("updatedAt", Query.Direction.DESCENDING)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    trySend(DEFAULT_FREE_BROADCASTS)
                    return@addSnapshotListener
                }
                val remoteBroadcasts = snapshot?.documents.orEmpty().mapNotNull { doc ->
                    runCatching { doc.toObject(LiveNewsBroadcast::class.java) }.getOrNull()
                }

                // Remote custom curator broadcasts come first, followed by verified free-to-air public channels
                val combined = if (remoteBroadcasts.isEmpty()) {
                    DEFAULT_FREE_BROADCASTS
                } else {
                    val remoteIds = remoteBroadcasts.map { it.id }.toSet()
                    val fallbackRemaining = DEFAULT_FREE_BROADCASTS.filterNot { it.id in remoteIds }
                    remoteBroadcasts + fallbackRemaining
                }
                trySend(combined)
            }
        awaitClose { listener.remove() }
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
        const val COLLECTION_BROADCASTS = "liveNewsBroadcasts"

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
