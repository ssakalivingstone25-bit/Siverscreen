package com.example.data.repository

import android.util.Log
import com.example.model.KibandaMessage
import com.example.model.KibandaReactionType
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class KibandaRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    fun observeMessages(roomId: String): Flow<List<KibandaMessage>> = flow {
        if (roomId.isBlank() || !ID_REGEX.matches(roomId)) {
            emit(emptyList())
            return@flow
        }
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            emit(emptyList())
            return@flow
        }

        val colRef = db.collection(COLLECTION_KIBANDA_ROOMS)
            .document(roomId)
            .collection(SUBCOLLECTION_MESSAGES)
        val colPath = colRef.path

        emitAll(
            colRef
                .whereEqualTo("isPublic", true)
                .limit(120)
                .snapshots()
                .map { snapshot ->
                    snapshot.documents
                        .mapNotNull { doc ->
                            runCatching {
                                doc.toObject(
                                    KibandaMessage::class.java,
                                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                                )
                            }.onFailure { err ->
                                Log.w(TAG, "Skipping malformed Kibanda msg ${doc.id}", err)
                            }.getOrNull()
                        }
                        .sortedWith(
                            compareBy<KibandaMessage> {
                                it.createdAt?.toDate()?.time ?: Long.MAX_VALUE
                            }.thenBy { it.id }
                        )
                        .takeLast(80)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    handleFirestoreError(firestoreError ?: error, OperationType.LIST, colPath)
                    emit(emptyList())
                }
        )
    }

    suspend fun postMessage(
        roomId: String,
        senderName: String,
        reactionType: KibandaReactionType,
        messageText: String
    ): Result<Unit> {
        val uid = auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: return Result.failure(IllegalStateException("Sign in with Google to join the Kibanda Lounge."))
        if (roomId.isBlank() || !ID_REGEX.matches(roomId)) {
            return Result.failure(IllegalArgumentException("Invalid Kibanda room ID."))
        }
        val finalText = messageText.trim().ifBlank { reactionType.quickPostText }.trim()
        if (finalText.isBlank()) {
            return Result.failure(IllegalArgumentException("Enter a message or tap a quick reaction."))
        }

        // Inverted timestamp prefix keeps newest messages in the first 120 docs without a composite index.
        val invertedMillis = (9_999_999_999_999L - System.currentTimeMillis()).coerceAtLeast(0L)
        val suffix = UUID.randomUUID().toString().replace("-", "").take(8)
        val messageId = "m_${invertedMillis}_$suffix"
        val docRef = db.collection(COLLECTION_KIBANDA_ROOMS)
            .document(roomId)
            .collection(SUBCOLLECTION_MESSAGES)
            .document(messageId)
        val docPath = docRef.path

        return try {
            val resolvedSender = senderName.trim()
                .ifBlank { auth.currentUser?.displayName?.trim().orEmpty() }
                .ifBlank { "SilverScreen Fan" }
            val payload = KibandaMessage.createPayload(
                roomId = roomId,
                userId = uid,
                senderName = resolvedSender,
                reactionType = reactionType,
                message = finalText
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun cheerMessage(roomId: String, messageId: String): Result<Unit> {
        auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: return Result.failure(IllegalStateException("Sign in with Google to cheer reactions."))
        if (!ID_REGEX.matches(roomId) || !ID_REGEX.matches(messageId)) {
            return Result.failure(IllegalArgumentException("Invalid Kibanda message reference."))
        }

        val docRef = db.collection(COLLECTION_KIBANDA_ROOMS)
            .document(roomId)
            .collection(SUBCOLLECTION_MESSAGES)
            .document(messageId)
        val docPath = docRef.path

        return try {
            docRef.update(
                mapOf(
                    "cheersCount" to FieldValue.increment(1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteMessage(roomId: String, messageId: String): Result<Unit> {
        auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: return Result.failure(IllegalStateException("Sign in required."))
        if (!ID_REGEX.matches(roomId) || !ID_REGEX.matches(messageId)) {
            return Result.failure(IllegalArgumentException("Invalid Kibanda message reference."))
        }

        val docRef = db.collection(COLLECTION_KIBANDA_ROOMS)
            .document(roomId)
            .collection(SUBCOLLECTION_MESSAGES)
            .document(messageId)
        val docPath = docRef.path

        return try {
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    companion object {
        const val COLLECTION_KIBANDA_ROOMS = "kibandaRooms"
        const val SUBCOLLECTION_MESSAGES = "messages"
        private const val TAG = "KibandaRepo"
        private val ID_REGEX = Regex("^[a-zA-Z0-9_\\-]+$")
    }
}
