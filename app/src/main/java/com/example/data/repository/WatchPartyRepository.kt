package com.example.data.repository

import android.util.Log
import com.example.model.WatchPartyMessage
import com.example.model.WatchPartyReaction
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

class WatchPartyRepository(
    private val firestore: FirebaseFirestore? = null
) {
    fun observeMessages(
        roomId: String,
        isSignedIn: Boolean = true
    ): Flow<List<WatchPartyMessage>> = callbackFlow {
        val db = firestore
        val rawRoom = roomId.trim()
        if (db == null || !isSignedIn || rawRoom.isBlank()) {
            trySend(emptyList())
            awaitClose {}
            return@callbackFlow
        }

        val safeRoomId = WatchPartyMessage.sanitizeRoomId(rawRoom)
        val query = db.collection("kibandaRooms")
            .document(safeRoomId)
            .collection("messages")
            .whereEqualTo("isPublic", true)
            .limit(60)

        val listener = query.addSnapshotListener { snapshot, error ->
            if (error != null) {
                if (error.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                    Log.w(TAG, "Watch party read denied for room=$safeRoomId: ${error.message}")
                } else {
                    Log.w(TAG, "Watch party listener error for room=$safeRoomId", error)
                }
                trySend(emptyList())
                return@addSnapshotListener
            }
            val list = snapshot?.documents?.mapNotNull { doc ->
                doc.toObject(WatchPartyMessage::class.java)?.copy(id = doc.id)
            }.orEmpty()
                .sortedBy { it.createdAt?.seconds ?: Long.MAX_VALUE }
            trySend(list)
        }

        awaitClose { listener.remove() }
    }

    suspend fun postMessage(
        roomId: String,
        userId: String,
        senderName: String,
        reactionType: WatchPartyReaction = WatchPartyReaction.CHAT,
        text: String
    ): Result<Unit> = runCatching {
        val db = firestore ?: throw IllegalStateException("Watch party service unavailable.")
        val cleanUid = userId.trim()
        if (cleanUid.isBlank()) {
            throw IllegalStateException("Please sign in with Google to join the live Watch Party.")
        }
        val safeRoomId = WatchPartyMessage.sanitizeRoomId(roomId)
        val payload = WatchPartyMessage.createPayload(
            roomId = safeRoomId,
            userId = cleanUid,
            senderName = senderName,
            reactionType = reactionType,
            messageText = text
        )
        db.collection("kibandaRooms")
            .document(safeRoomId)
            .collection("messages")
            .document()
            .set(payload)
            .await()
        Unit
    }

    suspend fun cheerMessage(
        roomId: String,
        messageId: String
    ): Result<Unit> = runCatching {
        val db = firestore ?: throw IllegalStateException("Watch party service unavailable.")
        val safeRoomId = WatchPartyMessage.sanitizeRoomId(roomId)
        val safeMsgId = messageId.trim()
        require(safeMsgId.isNotBlank()) { "Invalid message id." }

        db.collection("kibandaRooms")
            .document(safeRoomId)
            .collection("messages")
            .document(safeMsgId)
            .update(WatchPartyMessage.cheerUpdatePayload())
            .await()
        Unit
    }

    private companion object {
        const val TAG = "WatchPartyRepository"
    }
}
