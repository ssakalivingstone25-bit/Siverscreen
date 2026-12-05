package com.example.data.repository

import android.util.Log
import com.example.model.LiveQualityPreset
import com.example.model.LiveSession
import com.example.model.LiveSessionFormat
import com.example.model.LiveSessionParticipant
import com.example.model.LiveSessionStatus
import com.example.model.StageRole
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.tasks.await
import java.util.UUID

class LiveSessionRepository(
    private val firestore: FirebaseFirestore
) {
    private val sessionsCollection
        get() = firestore.collection(COLLECTION_LIVE_SESSIONS)

    fun observePublicSessions(): Flow<List<LiveSession>> = callbackFlow {
        val registration = sessionsCollection
            .whereEqualTo("isPublic", true)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                val parsed = snapshot?.documents
                    ?.mapNotNull { it.toLiveSession() }
                    ?.sortedWith(
                        compareBy<LiveSession>(
                            { statusSortRank(it.status) },
                            { -it.updatedAtMs }
                        )
                    )
                    .orEmpty()
                trySend(parsed)
            }
        awaitClose { registration.remove() }
    }.catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        Log.w(TAG, "Public live sessions stream fallback", firestoreError ?: error)
        emit(emptyList())
    }

    fun observeHostSessions(hostId: String): Flow<List<LiveSession>> = callbackFlow {
        if (hostId.isBlank()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val registration = sessionsCollection
            .whereEqualTo("hostId", hostId)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                val parsed = snapshot?.documents
                    ?.mapNotNull { it.toLiveSession() }
                    ?.sortedWith(
                        compareBy<LiveSession>(
                            { statusSortRank(it.status) },
                            { -it.updatedAtMs }
                        )
                    )
                    .orEmpty()
                trySend(parsed)
            }
        awaitClose { registration.remove() }
    }.catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        Log.w(TAG, "Host live sessions stream fallback", firestoreError ?: error)
        emit(emptyList())
    }

    fun observeSession(sessionId: String): Flow<LiveSession?> = callbackFlow {
        if (sessionId.isBlank()) {
            trySend(null)
            close()
            return@callbackFlow
        }
        val registration = sessionsCollection
            .document(sessionId)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                trySend(snapshot?.toLiveSession())
            }
        awaitClose { registration.remove() }
    }.catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        Log.w(TAG, "Single live session stream error for $sessionId", firestoreError ?: error)
        emit(null)
    }

    fun observeParticipants(sessionId: String): Flow<List<LiveSessionParticipant>> = callbackFlow {
        if (sessionId.isBlank()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val registration = sessionsCollection
            .document(sessionId)
            .collection(SUBCOLLECTION_PARTICIPANTS)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                val participants = snapshot?.documents
                    ?.mapNotNull { it.toLiveSessionParticipant() }
                    ?.sortedWith(
                        compareBy<LiveSessionParticipant>(
                            { roleSortRank(it.role) },
                            { !it.handRaised },
                            { it.joinedAtMs }
                        )
                    )
                    .orEmpty()
                trySend(participants)
            }
        awaitClose { registration.remove() }
    }.catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        Log.w(TAG, "Participants stream fallback for $sessionId", firestoreError ?: error)
        emit(emptyList())
    }

    suspend fun createAndHostSession(
        hostId: String,
        hostName: String,
        hostPhotoUrl: String,
        title: String,
        description: String,
        format: LiveSessionFormat,
        qualityPreset: LiveQualityPreset,
        streamUrl: String,
        agendaItems: List<String>,
        isPublic: Boolean,
        cameraActive: Boolean,
        startScheduled: Boolean
    ): Result<LiveSession> {
        if (hostId.isBlank()) {
            return Result.failure(IllegalStateException("Sign in with Google to host a Live Stage session."))
        }
        val cleanTitle = title.trim().take(120)
        if (cleanTitle.isBlank()) {
            return Result.failure(IllegalArgumentException("Please enter a session title."))
        }
        val cleanStream = streamUrl.trim()
        if (cleanStream.isNotBlank() && !cleanStream.startsWith("https://")) {
            return Result.failure(IllegalArgumentException("Broadcast stream URLs must start with https://"))
        }

        val sessionId = "stage_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}"
        val nowMs = System.currentTimeMillis()
        val draft = LiveSession(
            id = sessionId,
            hostId = hostId,
            hostName = hostName.ifBlank { "SilverScreen Host" }.take(80),
            hostPhotoUrl = LiveSession.sanitizeHttpsOrEmpty(hostPhotoUrl).take(1000),
            title = cleanTitle,
            description = description.trim().take(1000),
            format = format,
            qualityPreset = qualityPreset,
            streamUrl = cleanStream,
            replayUrl = "",
            agendaItems = agendaItems.map { it.trim().take(80) }.filter { it.isNotBlank() }.take(12),
            activeAgendaIndex = 0,
            speakerIds = listOf(hostId),
            participantCount = 1,
            status = if (startScheduled) LiveSessionStatus.SCHEDULED else LiveSessionStatus.LIVE,
            isPublic = isPublic,
            isRecording = false,
            cameraActive = cameraActive,
            createdAtMs = nowMs,
            updatedAtMs = nowMs
        )

        return try {
            // Sequential writes guarantee parent doc exists on server before participant security rule evaluates exists()/get().
            val sessionRef = sessionsCollection.document(sessionId)
            sessionRef.set(draft.toFirestoreCreatePayload()).await()

            val hostParticipant = LiveSessionParticipant(
                id = hostId,
                sessionId = sessionId,
                userId = hostId,
                displayName = draft.hostName,
                photoUrl = draft.hostPhotoUrl,
                role = StageRole.HOST,
                handRaised = false,
                muted = false,
                speaking = !startScheduled,
                cameraOn = cameraActive
            )
            sessionRef.collection(SUBCOLLECTION_PARTICIPANTS)
                .document(hostId)
                .set(hostParticipant.toFirestoreCreatePayload())
                .await()

            Result.success(draft)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Result.failure(FirestoreErrorHandler.handleError(e, "create Live Stage session"))
        }
    }

    suspend fun joinSessionAsParticipant(
        session: LiveSession,
        userId: String,
        displayName: String,
        photoUrl: String
    ): Result<LiveSessionParticipant> {
        if (userId.isBlank()) {
            return Result.failure(IllegalStateException("Sign in with Google to join the stage and lounge."))
        }
        return try {
            val sessionRef = sessionsCollection.document(session.id)
            val partRef = sessionRef.collection(SUBCOLLECTION_PARTICIPANTS).document(userId)
            val existingPart = partRef.get().await()
            val isHost = session.hostId == userId
            val participant = if (existingPart.exists()) {
                existingPart.toLiveSessionParticipant() ?: LiveSessionParticipant(
                    id = userId,
                    sessionId = session.id,
                    userId = userId,
                    displayName = displayName.ifBlank { "SilverScreen Member" },
                    photoUrl = photoUrl,
                    role = if (isHost) StageRole.HOST else StageRole.LISTENER,
                    muted = !isHost
                )
            } else {
                val created = LiveSessionParticipant(
                    id = userId,
                    sessionId = session.id,
                    userId = userId,
                    displayName = displayName.ifBlank { "SilverScreen Member" }.take(80),
                    photoUrl = LiveSession.sanitizeHttpsOrEmpty(photoUrl).take(1000),
                    role = if (isHost) StageRole.HOST else StageRole.LISTENER,
                    handRaised = false,
                    muted = !isHost,
                    speaking = false,
                    cameraOn = false
                )
                partRef.set(created.toFirestoreCreatePayload()).await()
                val latestSession = sessionRef.get().await().toLiveSession() ?: session
                val nextCount = (latestSession.participantCount + 1).coerceIn(1, 10_000)
                runCatching {
                    sessionRef.update(
                        mapOf(
                            "participantCount" to nextCount,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
                created
            }
            Result.success(participant)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Result.failure(FirestoreErrorHandler.handleError(e, "join Live Stage"))
        }
    }

    suspend fun leaveSession(session: LiveSession, userId: String): Result<Unit> {
        if (userId.isBlank() || session.id.isBlank()) return Result.success(Unit)
        return try {
            val sessionRef = sessionsCollection.document(session.id)
            val partRef = sessionRef.collection(SUBCOLLECTION_PARTICIPANTS).document(userId)
            val snap = partRef.get().await()
            if (snap.exists()) {
                partRef.delete().await()
                val latest = sessionRef.get().await().toLiveSession() ?: session
                val nextCount = (latest.participantCount - 1).coerceAtLeast(0)
                runCatching {
                    sessionRef.update(
                        mapOf(
                            "participantCount" to nextCount,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Result.failure(FirestoreErrorHandler.handleError(e, "leave Live Stage"))
        }
    }

    suspend fun updateOwnParticipant(
        sessionId: String,
        userId: String,
        muted: Boolean,
        cameraOn: Boolean,
        handRaised: Boolean,
        speaking: Boolean
    ): Result<Unit> {
        if (sessionId.isBlank() || userId.isBlank()) return Result.success(Unit)
        return try {
            sessionsCollection.document(sessionId)
                .collection(SUBCOLLECTION_PARTICIPANTS)
                .document(userId)
                .update(
                    mapOf(
                        "muted" to muted,
                        "cameraOn" to cameraOn,
                        "handRaised" to handRaised,
                        "speaking" to speaking,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Result.failure(FirestoreErrorHandler.handleError(e, "update stage mic/camera"))
        }
    }

    suspend fun setParticipantRoleAndMic(
        sessionId: String,
        targetUserId: String,
        role: StageRole,
        muted: Boolean,
        handRaised: Boolean = false
    ): Result<Unit> {
        if (sessionId.isBlank() || targetUserId.isBlank()) return Result.success(Unit)
        val safeRole = if (role == StageRole.HOST) StageRole.CO_HOST else role
        return try {
            sessionsCollection.document(sessionId)
                .collection(SUBCOLLECTION_PARTICIPANTS)
                .document(targetUserId)
                .update(
                    mapOf(
                        "role" to safeRole.id,
                        "muted" to muted,
                        "handRaised" to handRaised,
                        "speaking" to (!muted && safeRole != StageRole.LISTENER),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Result.failure(FirestoreErrorHandler.handleError(e, "moderate stage speaker"))
        }
    }

    suspend fun removeParticipantByHost(sessionId: String, targetUserId: String): Result<Unit> {
        if (sessionId.isBlank() || targetUserId.isBlank()) return Result.success(Unit)
        return try {
            sessionsCollection.document(sessionId)
                .collection(SUBCOLLECTION_PARTICIPANTS)
                .document(targetUserId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Result.failure(FirestoreErrorHandler.handleError(e, "remove stage participant"))
        }
    }

    suspend fun updateHostStageState(
        sessionId: String,
        activeAgendaIndex: Int? = null,
        cameraActive: Boolean? = null,
        isRecording: Boolean? = null,
        status: LiveSessionStatus? = null,
        replayUrl: String? = null
    ): Result<Unit> {
        if (sessionId.isBlank()) return Result.success(Unit)
        return try {
            val updates = mutableMapOf<String, Any>(
                "updatedAt" to FieldValue.serverTimestamp()
            )
            activeAgendaIndex?.let { updates["activeAgendaIndex"] = it.coerceIn(0, 11) }
            cameraActive?.let { updates["cameraActive"] = it }
            isRecording?.let { updates["isRecording"] = it }
            status?.let { updates["status"] = it.id }
            replayUrl?.let { updates["replayUrl"] = LiveSession.sanitizeHttpsOrEmpty(it) }

            sessionsCollection.document(sessionId)
                .update(updates)
                .await()
            Result.success(Unit)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Result.failure(FirestoreErrorHandler.handleError(e, "update live stage controls"))
        }
    }

    suspend fun deleteSession(sessionId: String): Result<Unit> {
        if (sessionId.isBlank()) return Result.success(Unit)
        return try {
            sessionsCollection.document(sessionId).delete().await()
            Result.success(Unit)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Result.failure(FirestoreErrorHandler.handleError(e, "delete live session"))
        }
    }

    private fun statusSortRank(status: LiveSessionStatus): Int = when (status) {
        LiveSessionStatus.LIVE -> 0
        LiveSessionStatus.SCHEDULED -> 1
        LiveSessionStatus.ENDED -> 2
    }

    private fun roleSortRank(role: StageRole): Int = when (role) {
        StageRole.HOST -> 0
        StageRole.CO_HOST -> 1
        StageRole.LISTENER -> 2
    }

    companion object {
        private const val TAG = "LiveSessionRepo"
        const val COLLECTION_LIVE_SESSIONS = "liveSessions"
        const val SUBCOLLECTION_PARTICIPANTS = "participants"

        fun DocumentSnapshot.toLiveSession(): LiveSession? {
            if (!exists()) return null
            val rawAgenda = (get("agendaItems") as? List<*>)
                ?.mapNotNull { it as? String }
                ?.map { it.trim() }
                ?.filter { it.isNotBlank() }
                .orEmpty()
            val rawSpeakers = (get("speakerIds") as? List<*>)
                ?.mapNotNull { it as? String }
                ?.filter { it.isNotBlank() }
                .orEmpty()

            return LiveSession(
                id = id,
                hostId = getString("hostId").orEmpty(),
                hostName = getString("hostName").orEmpty(),
                hostPhotoUrl = getString("hostPhotoUrl").orEmpty(),
                title = getString("title").orEmpty(),
                description = getString("description").orEmpty(),
                format = LiveSessionFormat.fromId(getString("format")),
                qualityPreset = LiveQualityPreset.fromId(getString("qualityPreset")),
                streamUrl = getString("streamUrl").orEmpty(),
                replayUrl = getString("replayUrl").orEmpty(),
                agendaItems = rawAgenda,
                activeAgendaIndex = (getLong("activeAgendaIndex") ?: 0L).toInt().coerceIn(0, 11),
                speakerIds = rawSpeakers,
                participantCount = (getLong("participantCount") ?: 0L).toInt().coerceAtLeast(0),
                status = LiveSessionStatus.fromId(getString("status")),
                isPublic = getBoolean("isPublic") ?: true,
                isRecording = getBoolean("isRecording") ?: false,
                cameraActive = getBoolean("cameraActive") ?: false,
                createdAtMs = getTimestamp("createdAt")?.toDate()?.time ?: 0L,
                updatedAtMs = getTimestamp("updatedAt")?.toDate()?.time ?: 0L
            )
        }

        fun DocumentSnapshot.toLiveSessionParticipant(): LiveSessionParticipant? {
            if (!exists()) return null
            return LiveSessionParticipant(
                id = id,
                sessionId = getString("sessionId").orEmpty(),
                userId = getString("userId").orEmpty(),
                displayName = getString("displayName").orEmpty(),
                photoUrl = getString("photoUrl").orEmpty(),
                role = StageRole.fromId(getString("role")),
                handRaised = getBoolean("handRaised") ?: false,
                muted = getBoolean("muted") ?: true,
                speaking = getBoolean("speaking") ?: false,
                cameraOn = getBoolean("cameraOn") ?: false,
                joinedAtMs = getTimestamp("joinedAt")?.toDate()?.time ?: 0L,
                updatedAtMs = getTimestamp("updatedAt")?.toDate()?.time ?: 0L
            )
        }
    }
}
