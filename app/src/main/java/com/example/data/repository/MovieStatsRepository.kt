package com.example.data.repository

import android.util.Log
import com.example.model.MovieStats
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
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.Collections

class MovieStatsRepository(
    private val db: FirebaseFirestore?,
    private val auth: FirebaseAuth? = runCatching { Firebase.auth }.getOrNull()
) {
    private val collection = db?.collection(COLLECTION_MOVIE_STATS)
    private val recordedThisSession: MutableSet<String> = Collections.synchronizedSet(HashSet())

    fun observeAllViewCounts(): Flow<Map<String, Long>> {
        val col = collection ?: return flowOf(emptyMap())
        return col
            .whereEqualTo("isPublic", true)
            .snapshots()
            .map { snapshot ->
                buildMap {
                    snapshot.documents.forEach { doc ->
                        val stats = runCatching {
                            doc.toObject(
                                MovieStats::class.java,
                                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                            )
                        }.onFailure { err ->
                            Log.w(TAG, "Skipping malformed movieStats doc ${doc.id}", err)
                        }.getOrNull()
                        val key = stats?.movieId?.takeIf { it.isNotBlank() } ?: doc.id
                        val count = (stats?.viewCount ?: doc.getLong("viewCount") ?: 0L).coerceAtLeast(0L)
                        if (key.isNotBlank()) put(key, count)
                    }
                }
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                Log.w(TAG, "observeAllViewCounts fallback", firestoreError ?: error)
                emit(emptyMap())
            }
    }

    fun observeMovieViewCount(movieId: String): Flow<Long> {
        val col = collection ?: return flowOf(0L)
        if (movieId.isBlank() || !ID_REGEX.matches(movieId)) return flowOf(0L)
        return col.document(movieId)
            .snapshots()
            .map { doc ->
                if (!doc.exists()) 0L
                else (doc.getLong("viewCount") ?: 0L).coerceAtLeast(0L)
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                Log.w(TAG, "observeMovieViewCount fallback for $movieId", firestoreError ?: error)
                emit(0L)
            }
    }

    suspend fun recordView(movieId: String, allowRepeatInSession: Boolean = false): Result<Unit> {
        val firestore = db ?: return Result.success(Unit)
        val col = collection ?: return Result.success(Unit)
        if (movieId.isBlank() || !ID_REGEX.matches(movieId)) {
            return Result.failure(IllegalArgumentException("Invalid movie ID"))
        }
        val uid = auth?.currentUser?.uid.orEmpty()
        if (uid.isBlank()) {
            // Guests can read live view counts without writing; zero-trust rules require sign-in for writes.
            return Result.success(Unit)
        }
        if (!allowRepeatInSession && !recordedThisSession.add(movieId)) {
            return Result.success(Unit)
        }

        val docPath = "$COLLECTION_MOVIE_STATS/$movieId"
        return try {
            val docRef = col.document(movieId)
            firestore.runTransaction { tx ->
                val snap = tx.get(docRef)
                if (snap.exists()) {
                    val current = (snap.getLong("viewCount") ?: 0L).coerceAtLeast(0L)
                    tx.update(
                        docRef,
                        mapOf(
                            "viewCount" to (current + 1L),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                } else {
                    tx.set(docRef, MovieStats.createPayload(movieId))
                }
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            recordedThisSession.remove(movieId)
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    companion object {
        const val COLLECTION_MOVIE_STATS = "movieStats"
        private const val TAG = "MovieStatsRepo"
        private val ID_REGEX = Regex("^[a-zA-Z0-9_\\-]+$")
    }
}
