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
        val listener = firestore.collection(COLLECTION_BROADCASTS)
            .whereEqualTo("active", true)
            .orderBy("updatedAt", Query.Direction.DESCENDING)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val broadcasts = snapshot?.documents.orEmpty().mapNotNull { doc ->
                    runCatching { doc.toObject(LiveNewsBroadcast::class.java) }.getOrNull()
                }
                trySend(broadcasts)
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
    }
}
