package com.example.data.repository

import android.util.Log
import com.example.model.FavoriteMovie
import com.example.model.PublishedMovie
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class FavoritesRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    fun observeFavorites(userId: String): Flow<List<FavoriteMovie>> = flow {
        val uid = auth.currentUser?.uid?.takeIf { it.isNotBlank() && it == userId }
        if (uid == null) {
            emit(emptyList())
            return@flow
        }
        val path = "users/$uid/favorites"
        emitAll(
            db.collection("users").document(uid).collection("favorites")
                .snapshots()
                .map { snapshot ->
                    snapshot.documents.mapNotNull { doc ->
                        runCatching {
                            doc.toObject(
                                FavoriteMovie::class.java,
                                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                            )
                        }.onFailure { err ->
                            Log.w(TAG, "Skipping malformed favorite doc ${doc.id}", err)
                        }.getOrNull()
                    }.sortedByDescending { it.updatedAt ?: it.createdAt }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    Log.w(TAG, "observeFavorites fallback at $path", firestoreError ?: error)
                    emit(emptyList())
                }
        )
    }

    suspend fun toggleFavorite(
        movie: PublishedMovie,
        isCurrentlyFavorite: Boolean
    ): Result<Boolean> {
        var docPath = "users/unknown/favorites/${movie.id}"
        return try {
            val uid = auth.currentUser?.uid?.takeIf { it.isNotBlank() }
                ?: throw IllegalStateException("Please sign in with Google to save favorites.")
            require(movie.id.isNotBlank() && ID_REGEX.matches(movie.id)) { "Invalid movie ID" }
            val docRef = db.collection("users").document(uid)
                .collection("favorites").document(movie.id)
            docPath = docRef.path
            if (isCurrentlyFavorite) {
                docRef.delete().await()
                Result.success(false)
            } else {
                docRef.set(FavoriteMovie.createPayload(uid, movie)).await()
                Result.success(true)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun removeFavorite(movieId: String): Result<Unit> {
        return try {
            val uid = auth.currentUser?.uid?.takeIf { it.isNotBlank() }
                ?: throw IllegalStateException("Please sign in with Google.")
            require(movieId.isNotBlank() && ID_REGEX.matches(movieId)) { "Invalid movie ID" }
            db.collection("users").document(uid)
                .collection("favorites").document(movieId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "users/current/favorites/$movieId")
            Result.failure(e)
        }
    }

    private companion object {
        const val TAG = "FavoritesRepo"
        val ID_REGEX = Regex("^[a-zA-Z0-9_\\-]+$")
    }
}
