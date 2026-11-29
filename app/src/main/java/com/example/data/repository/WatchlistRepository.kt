package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.R
import com.example.model.FollowedVj
import com.example.model.MoodPreset
import com.example.model.MovieSummary
import com.example.model.TasteProfile
import com.example.model.WatchlistMovie
import com.example.model.WatchlistStatus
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
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class WatchlistRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        runCatching {
            val dbId = context.applicationContext.getString(R.string.firestore_database_id)
            if (dbId.isNotBlank()) {
                FirebaseFirestore.getInstance(dbId)
            } else {
                FirebaseFirestore.getInstance()
            }
        }.getOrElse {
            runCatching { FirebaseFirestore.getInstance() }.getOrNull()
                ?: FirebaseFirestore.getInstance()
        }
    )

    private fun requireUserId(expectedUserId: String? = null): String {
        val authUid = auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        if (expectedUserId != null && expectedUserId.isBlank()) {
            throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        }
        return expectedUserId ?: authUid
    }

    fun observeWatchlist(userId: String): Flow<List<WatchlistMovie>> = flow {
        val uid = try {
            requireUserId(userId)
        } catch (e: Exception) {
            Log.w("WatchlistRepo", "observeWatchlist unauthenticated: ${e.message}")
            emit(emptyList())
            return@flow
        }
        val path = "users/$uid/watchlist"
        emitAll(
            db.collection("users").document(uid).collection("watchlist")
                .snapshots()
                .map { snapshot ->
                    snapshot.documents.mapNotNull { doc ->
                        runCatching {
                            doc.toObject(
                                WatchlistMovie::class.java,
                                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                            )
                        }.onFailure { err ->
                            Log.w("WatchlistRepo", "Skipping malformed watchlist doc ${doc.id}", err)
                        }.getOrNull()
                    }.sortedByDescending { it.updatedAt ?: it.createdAt }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeFollowedVjs(userId: String): Flow<List<FollowedVj>> = flow {
        val uid = try {
            requireUserId(userId)
        } catch (e: Exception) {
            Log.w("WatchlistRepo", "observeFollowedVjs unauthenticated: ${e.message}")
            emit(emptyList())
            return@flow
        }
        val path = "users/$uid/followedVjs"
        emitAll(
            db.collection("users").document(uid).collection("followedVjs")
                .snapshots()
                .map { snapshot ->
                    snapshot.documents.mapNotNull { doc ->
                        runCatching {
                            doc.toObject(
                                FollowedVj::class.java,
                                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                            )
                        }.onFailure { err ->
                            Log.w("WatchlistRepo", "Skipping malformed followedVj doc ${doc.id}", err)
                        }.getOrNull()
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeTasteProfile(userId: String): Flow<TasteProfile?> = flow {
        val uid = try {
            requireUserId(userId)
        } catch (e: Exception) {
            Log.w("WatchlistRepo", "observeTasteProfile unauthenticated: ${e.message}")
            emit(null)
            return@flow
        }
        val path = "users/$uid/preferences/$TASTE_PROFILE_DOC_ID"
        emitAll(
            db.collection("users").document(uid).collection("preferences")
                .document(TASTE_PROFILE_DOC_ID)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        runCatching {
                            snapshot.toObject(
                                TasteProfile::class.java,
                                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                            )
                        }.onFailure { err ->
                            Log.w("WatchlistRepo", "Malformed tasteProfile doc", err)
                        }.getOrNull()
                    } else {
                        null
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun addToWatchlist(
        userId: String,
        movie: MovieSummary,
        status: WatchlistStatus = WatchlistStatus.WANT_TO_WATCH,
        vjId: String? = null
    ): Result<Unit> {
        val docId = movie.id.toString()
        var docPath = "users/$userId/watchlist/$docId"
        return try {
            val uid = requireUserId(userId)
            require(movie.id > 0) { "Movie ID must be positive" }
            val docRef = db.collection("users").document(uid)
                .collection("watchlist").document(docId)
            docPath = docRef.path
            val existing = docRef.get().await()
            if (existing.exists()) {
                docRef.update(
                    mapOf(
                        "status" to status.wireValue,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                val payload = WatchlistMovie.createPayload(
                    userId = uid,
                    movie = movie,
                    status = status,
                    vjId = vjId
                )
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateWatchlistStatus(
        userId: String,
        movieId: Int,
        status: WatchlistStatus
    ): Result<Unit> {
        val docId = movieId.toString()
        var docPath = "users/$userId/watchlist/$docId"
        return try {
            val uid = requireUserId(userId)
            require(movieId > 0) { "Movie ID must be positive" }
            val docRef = db.collection("users").document(uid)
                .collection("watchlist").document(docId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "status" to status.wireValue,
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

    suspend fun updateMovieRating(
        userId: String,
        movie: MovieSummary,
        rating: Double
    ): Result<Unit> {
        val docId = movie.id.toString()
        var docPath = "users/$userId/watchlist/$docId"
        return try {
            val uid = requireUserId(userId)
            val clamped = rating.coerceIn(0.0, 10.0)
            val docRef = db.collection("users").document(uid)
                .collection("watchlist").document(docId)
            docPath = docRef.path
            val existing = docRef.get().await()
            if (existing.exists()) {
                docRef.update(
                    mapOf(
                        "status" to WatchlistStatus.WATCHED.wireValue,
                        "userRating" to clamped,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                val payload = WatchlistMovie.createPayload(
                    userId = uid,
                    movie = movie,
                    status = WatchlistStatus.WATCHED,
                    userRating = clamped
                )
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun removeFromWatchlist(userId: String, movieId: Int): Result<Unit> {
        val docId = movieId.toString()
        var docPath = "users/$userId/watchlist/$docId"
        return try {
            val uid = requireUserId(userId)
            val docRef = db.collection("users").document(uid)
                .collection("watchlist").document(docId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleFollowVj(
        userId: String,
        vjId: String,
        vjName: String,
        currentlyFollowing: Boolean
    ): Result<Unit> {
        var docPath = "users/$userId/followedVjs/$vjId"
        return try {
            val uid = requireUserId(userId)
            require(vjId.isNotBlank() && vjId.length <= 64) { "Invalid VJ ID" }
            val docRef = db.collection("users").document(uid)
                .collection("followedVjs").document(vjId)
            docPath = docRef.path
            if (currentlyFollowing) {
                docRef.delete().await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "vjId" to vjId,
                        "vjName" to vjName.take(100),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveMoodPreset(
        userId: String,
        mood: MoodPreset,
        preferredGenreIds: List<Int> = emptyList()
    ): Result<Unit> {
        var docPath = "users/$userId/preferences/$TASTE_PROFILE_DOC_ID"
        return try {
            val uid = requireUserId(userId)
            val docRef = db.collection("users").document(uid)
                .collection("preferences").document(TASTE_PROFILE_DOC_ID)
            docPath = docRef.path
            val genresPayload = preferredGenreIds.take(10).map { it.toLong() }
            val existing = docRef.get().await()
            if (existing.exists()) {
                docRef.update(
                    mapOf(
                        "selectedMood" to mood.name,
                        "preferredGenreIds" to genresPayload,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "selectedMood" to mood.name,
                        "preferredGenreIds" to genresPayload,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    private companion object {
        const val TASTE_PROFILE_DOC_ID = "taste_profile"
    }
}
