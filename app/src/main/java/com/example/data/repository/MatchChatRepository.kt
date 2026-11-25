package com.example.data.repository

import com.example.model.MatchChatMessage
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

class MatchChatRepository(
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance()
) {
    fun observeMessages(matchKey: String): Flow<List<MatchChatMessage>> = callbackFlow {
        val listener = firestore.collection("matchChats")
            .document(matchKey)
            .collection("messages")
            .orderBy("timestampMillis", Query.Direction.ASCENDING)
            .limit(100)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val messages = snapshot?.documents?.mapNotNull { doc ->
                    doc.toObject(MatchChatMessage::class.java)?.copy(id = doc.id)
                }.orEmpty()
                trySend(messages)
            }
        awaitClose { listener.remove() }
    }

    suspend fun postMessage(matchKey: String, senderName: String, text: String): Result<Unit> =
        runCatching {
            if (text.isBlank()) return@runCatching
            val msg = MatchChatMessage(
                matchKey = matchKey,
                senderName = senderName.ifBlank { "Football Fan" },
                text = text.trim(),
                timestampMillis = System.currentTimeMillis()
            )
            firestore.collection("matchChats")
                .document(matchKey)
                .collection("messages")
                .add(msg)
                .await()
        }
}
