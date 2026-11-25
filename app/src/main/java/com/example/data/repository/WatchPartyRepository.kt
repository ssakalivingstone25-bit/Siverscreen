package com.example.data.repository

import com.example.model.WatchPartyRoom
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

class WatchPartyRepository(
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance()
) {
    fun observeRooms(): Flow<List<WatchPartyRoom>> = callbackFlow {
        val listener = firestore.collection("watchParties")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val rooms = snapshot?.documents?.mapNotNull { doc ->
                    doc.toObject(WatchPartyRoom::class.java)?.copy(id = doc.id)
                }.orEmpty()
                trySend(rooms)
            }
        awaitClose { listener.remove() }
    }

    suspend fun createRoom(roomName: String, hostName: String, mediaTitle: String, mediaUrl: String): Result<String> =
        runCatching {
            val room = WatchPartyRoom(
                roomName = roomName.ifBlank { "$hostName's Party" },
                hostName = hostName.ifBlank { "Host" },
                mediaTitle = mediaTitle,
                mediaUrl = mediaUrl,
                currentPositionMs = 0L,
                isPlaying = true,
                participantsCount = 1
            )
            val docRef = firestore.collection("watchParties").add(room).await()
            docRef.id
        }

    suspend fun updateRoomState(roomId: String, positionMs: Long, isPlaying: Boolean): Result<Unit> =
        runCatching {
            firestore.collection("watchParties").document(roomId)
                .update(mapOf("currentPositionMs" to positionMs, "isPlaying" to isPlaying))
                .await()
        }
}
