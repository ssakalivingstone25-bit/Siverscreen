package com.example.data.repository

import android.util.Log
import com.example.model.LiveMatchChannel
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.util.UUID

class LiveMatchChannelRepository(
    private val firestore: FirebaseFirestore
) {
    private val collection = firestore.collection(COLLECTION_LIVE_MATCH_CHANNELS)

    private fun DocumentSnapshot.toChannelOrNull(): LiveMatchChannel? =
        runCatching {
            toObject(LiveMatchChannel::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        }.onFailure { err ->
            Log.w(TAG, "Skipping malformed liveMatchChannel doc $id", err)
        }.getOrNull()

    fun observeActiveChannels(): Flow<List<LiveMatchChannel>> = callbackFlow {
        trySend(DEFAULT_SPORTS_CHANNELS)
        val registration = collection
            .whereEqualTo("active", true)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.w(TAG, "observeActiveChannels error", error)
                    trySend(DEFAULT_SPORTS_CHANNELS)
                    return@addSnapshotListener
                }
                val remoteChannels = snapshot?.documents
                    ?.mapNotNull { it.toChannelOrNull() }
                    ?.sortedWith(
                        compareByDescending<LiveMatchChannel> { it.liveNow }
                            .thenByDescending { it.updatedAt?.seconds ?: 0L }
                    )
                    .orEmpty()
                val combined = if (remoteChannels.isEmpty()) {
                    DEFAULT_SPORTS_CHANNELS
                } else {
                    val remoteIds = remoteChannels.map { it.id }.toSet()
                    remoteChannels + DEFAULT_SPORTS_CHANNELS.filterNot { it.id in remoteIds }
                }
                trySend(combined)
            }
        awaitClose { registration.remove() }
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

        fun isUgandaSportsChannel(channel: LiveMatchChannel): Boolean {
            if (channel.id.startsWith("ug_", ignoreCase = true)) return true
            val text = "${channel.matchTitle} ${channel.competition} ${channel.homeTeam} ${channel.awayTeam}".lowercase()
            return text.contains("uganda") ||
                text.contains("ubc") ||
                text.contains("nbs") ||
                text.contains("ntv") ||
                text.contains("bukedde") ||
                text.contains("upl")
        }

        val DEFAULT_SPORTS_CHANNELS = listOf(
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
                id = "ug_sports_nbs_tv",
                publisherId = "system_public_uganda",
                matchTitle = "NBS TV Uganda — Football & Sports Desk",
                competition = "Uganda FTA • Sports & UPL",
                homeTeam = "Uganda PL",
                awayTeam = "Sports Live",
                streamUrl = "https://readymedia.moderntv.cloud:8092/distribute/readymedia/NBSTV_stream_qb/5-20-hls/live.m3u8",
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
            )
        )
    }
}
