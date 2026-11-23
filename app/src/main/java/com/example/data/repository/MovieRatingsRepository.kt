package com.example.data.repository

import android.util.Log
import com.example.model.MovieRating
import com.example.model.MovieRatingStats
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
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class MovieRatingsRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private val collection = db.collection(COLLECTION_MOVIE_RATINGS)

    fun observeAllRatings(): Flow<List<MovieRating>> =
        collection
            .whereEqualTo("isPublic", true)
            .snapshots()
            .map { snapshot ->
                snapshot.documents.mapNotNull { doc ->
                    runCatching {
                        doc.toObject(
                            MovieRating::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    }.onFailure { err ->
                        Log.w(TAG, "Skipping malformed movieRating doc ${doc.id}", err)
                    }.getOrNull()
                }
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                Log.w(TAG, "observeAllRatings fallback", firestoreError ?: error)
                emit(emptyList())
            }

    suspend fun submitRating(movieId: String, rating: Int): Result<Unit> {
        val docPathBase = "$COLLECTION_MOVIE_RATINGS/$movieId"
        return try {
            val uid = auth.currentUser?.uid?.takeIf { it.isNotBlank() }
                ?: throw IllegalStateException("Please sign in with Google to rate movies.")
            require(movieId.isNotBlank() && ID_REGEX.matches(movieId)) { "Invalid movie ID" }
            val clamped = rating.coerceIn(1, 5)
            val ratingDocId = MovieRating.docId(movieId, uid)
            val docRef = collection.document(ratingDocId)
            val existing = docRef.get().await()
            if (existing.exists()) {
                docRef.update(
                    mapOf(
                        "rating" to clamped.toLong(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(MovieRating.createPayload(movieId, uid, clamped)).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPathBase)
            Result.failure(e)
        }
    }

    suspend fun removeRating(movieId: String): Result<Unit> {
        return try {
            val uid = auth.currentUser?.uid?.takeIf { it.isNotBlank() }
                ?: throw IllegalStateException("Please sign in with Google.")
            require(movieId.isNotBlank() && ID_REGEX.matches(movieId)) { "Invalid movie ID" }
            val ratingDocId = MovieRating.docId(movieId, uid)
            collection.document(ratingDocId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "$COLLECTION_MOVIE_RATINGS/$movieId")
            Result.failure(e)
        }
    }

    companion object {
        const val COLLECTION_MOVIE_RATINGS = "movieRatings"
        private const val TAG = "MovieRatingsRepo"
        private val ID_REGEX = Regex("^[a-zA-Z0-9_\\-]+$")

        fun aggregateRatings(
            ratings: List<MovieRating>,
            currentUserId: String
        ): Map<String, MovieRatingStats> {
            if (ratings.isEmpty()) return emptyMap()
            return ratings
                .filter { it.movieId.isNotBlank() && it.rating in 1L..5L }
                .groupBy { it.movieId }
                .mapValues { (_, items) ->
                    val count = items.size
                    val avg = items.map { it.rating.toDouble() }.average()
                    val mine = if (currentUserId.isNotBlank()) {
                        items.firstOrNull { it.userId == currentUserId }?.rating?.toInt()
                    } else {
                        null
                    }
                    MovieRatingStats(
                        averageRating = avg,
                        ratingCount = count,
                        userRating = mine
                    )
                }
        }
    }
}
