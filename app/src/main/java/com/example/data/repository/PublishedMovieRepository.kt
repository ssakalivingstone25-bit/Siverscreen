package com.example.data.repository

import android.util.Log
import com.example.model.PublishedMovie
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import java.util.UUID
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

class PublishedMovieRepository(
    private val firestore: FirebaseFirestore
) {
    private val collection = firestore.collection(COLLECTION_PUBLISHED_MOVIES)

    private fun DocumentSnapshot.toPublishedMovieOrNull(): PublishedMovie? =
        runCatching {
            toObject(PublishedMovie::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        }.onFailure { err ->
            Log.w(TAG, "Skipping malformed publishedMovie doc $id", err)
        }.getOrNull()

    fun observeLiveMovies(): Flow<List<PublishedMovie>> = callbackFlow {
        val registration = collection
            .whereEqualTo("isPublished", true)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.w(TAG, "observeLiveMovies error", error)
                    close(error)
                    return@addSnapshotListener
                }
                val movies = snapshot?.documents
                    ?.mapNotNull { it.toPublishedMovieOrNull() }
                    ?.sortedByDescending { it.updatedAt?.seconds ?: 0L }
                    .orEmpty()
                trySend(movies)
            }
        awaitClose { registration.remove() }
    }

    fun observeStudioMovies(publisherId: String): Flow<List<PublishedMovie>> = callbackFlow {
        if (publisherId.isBlank()) {
            trySend(emptyList())
            awaitClose { }
            return@callbackFlow
        }
        val registration = collection
            .whereEqualTo("publisherId", publisherId)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.w(TAG, "observeStudioMovies error", error)
                    close(error)
                    return@addSnapshotListener
                }
                val movies = snapshot?.documents
                    ?.mapNotNull { it.toPublishedMovieOrNull() }
                    ?.sortedByDescending { it.updatedAt?.seconds ?: 0L }
                    .orEmpty()
                trySend(movies)
            }
        awaitClose { registration.remove() }
    }

    fun observeByTmdbId(tmdbId: Int): Flow<PublishedMovie?> = callbackFlow {
        if (tmdbId <= 0) {
            trySend(null)
            awaitClose { }
            return@callbackFlow
        }
        val registration = collection
            .whereEqualTo("isPublished", true)
            .whereEqualTo("tmdbId", tmdbId.toLong())
            .limit(1)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.w(TAG, "observeByTmdbId error", error)
                    trySend(null)
                    return@addSnapshotListener
                }
                val movie = snapshot?.documents?.firstOrNull()?.toPublishedMovieOrNull()
                trySend(movie)
            }
        awaitClose { registration.remove() }
    }

    fun observeById(movieDocId: String): Flow<PublishedMovie?> = callbackFlow {
        if (movieDocId.isBlank()) {
            trySend(null)
            awaitClose { }
            return@callbackFlow
        }
        val registration = collection
            .document(movieDocId)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.w(TAG, "observeById error", error)
                    trySend(null)
                    return@addSnapshotListener
                }
                trySend(snapshot?.toPublishedMovieOrNull())
            }
        awaitClose { registration.remove() }
    }

    fun observeCuratorAccess(uid: String, email: String?): Flow<Boolean> = callbackFlow {
        val isBootstrappedOwner = email?.equals(OWNER_EMAIL, ignoreCase = true) == true
        if (isBootstrappedOwner) {
            trySend(true)
            awaitClose { }
            return@callbackFlow
        }
        if (uid.isBlank()) {
            trySend(false)
            awaitClose { }
            return@callbackFlow
        }
        val registration = firestore.collection(COLLECTION_ADMINS)
            .document(uid)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    if (error.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                        trySend(false)
                    } else {
                        Log.w(TAG, "observeCuratorAccess error", error)
                        trySend(false)
                    }
                    return@addSnapshotListener
                }
                trySend(snapshot != null && snapshot.exists())
            }
        awaitClose { registration.remove() }
    }

    suspend fun saveMovie(
        existingId: String?,
        publisherId: String,
        title: String,
        overview: String,
        streamUrl: String,
        posterUrl: String,
        backdropUrl: String,
        releaseYear: String,
        runtimeMinutes: Int,
        runtimeSeconds: Long = 0L,
        genreIds: List<Int>,
        vjName: String,
        vjNote: String,
        tmdbId: Int,
        isPublished: Boolean,
        isSeries: Boolean,
        seasonNumber: Int,
        episodeNumber: Int,
        episodeTitle: String
    ): Result<String> {
        val rawStream = streamUrl.trim()
        val cleanStream = when {
            rawStream.startsWith("http://") -> rawStream.replace("http://", "https://")
            !rawStream.startsWith("https://") && rawStream.isNotBlank() -> "https://$rawStream"
            else -> rawStream
        }
        if (!cleanStream.startsWith("https://")) {
            return Result.failure(IllegalArgumentException("Stream URL must start with https://"))
        }
        val docId = existingId?.takeIf { it.isNotBlank() && ID_REGEX.matches(it) }
            ?: generateMovieDocId(title)

        return safeFirestoreWrite {
            if (existingId.isNullOrBlank()) {
                val payload = PublishedMovie.createPayload(
                    publisherId = publisherId,
                    title = title,
                    overview = overview,
                    streamUrl = cleanStream,
                    posterUrl = posterUrl,
                    backdropUrl = backdropUrl,
                    releaseYear = releaseYear,
                    runtimeMinutes = runtimeMinutes,
                    runtimeSeconds = runtimeSeconds,
                    genreIds = genreIds,
                    vjName = vjName,
                    vjNote = vjNote,
                    tmdbId = tmdbId,
                    isPublished = isPublished,
                    isSeries = isSeries,
                    seasonNumber = seasonNumber,
                    episodeNumber = episodeNumber,
                    episodeTitle = episodeTitle
                )
                collection.document(docId).set(payload).await()
            } else {
                val payload = PublishedMovie.updatePayload(
                    title = title,
                    overview = overview,
                    streamUrl = cleanStream,
                    posterUrl = posterUrl,
                    backdropUrl = backdropUrl,
                    releaseYear = releaseYear,
                    runtimeMinutes = runtimeMinutes,
                    runtimeSeconds = runtimeSeconds,
                    genreIds = genreIds,
                    vjName = vjName,
                    vjNote = vjNote,
                    tmdbId = tmdbId,
                    isPublished = isPublished,
                    isSeries = isSeries,
                    seasonNumber = seasonNumber,
                    episodeNumber = episodeNumber,
                    episodeTitle = episodeTitle
                )
                collection.document(docId).update(payload).await()
            }
            docId
        }
    }

    suspend fun togglePublished(movieId: String, publish: Boolean): Result<Unit> = safeFirestoreWrite {
        collection.document(movieId).update(
            mapOf(
                "isPublished" to publish,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    suspend fun deleteMovie(movieId: String): Result<Unit> = safeFirestoreWrite {
        collection.document(movieId).delete().await()
    }

    private suspend inline fun <T> safeFirestoreWrite(
        path: String = COLLECTION_PUBLISHED_MOVIES,
        operation: OperationType = OperationType.WRITE,
        block: () -> T
    ): Result<T> {
        return try {
            Result.success(block())
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, operation, path)
            Result.failure(e)
        }
    }

    private fun generateMovieDocId(title: String): String {
        val slug = title.lowercase()
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .take(36)
            .ifBlank { "film" }
        val suffix = UUID.randomUUID().toString().replace("-", "").take(8)
        return "${slug}_$suffix"
    }

    companion object {
        const val COLLECTION_PUBLISHED_MOVIES = "publishedMovies"
        const val COLLECTION_ADMINS = "admins"
        const val OWNER_EMAIL = "ssakalivingstone25@gmail.com"
        private val ID_REGEX = Regex("^[a-zA-Z0-9_\\-]+$")
        private const val TAG = "PublishedMovieRepo"

        fun isBootstrappedOwnerEmail(email: String?): Boolean =
            email?.trim()?.equals(OWNER_EMAIL, ignoreCase = true) == true

        fun isBootstrappedOwnerUser(user: com.google.firebase.auth.FirebaseUser?): Boolean =
            user != null && (
                isBootstrappedOwnerEmail(user.email) ||
                    user.providerData.any { isBootstrappedOwnerEmail(it.email) }
                )
    }
}
