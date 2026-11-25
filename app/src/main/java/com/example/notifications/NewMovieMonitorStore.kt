package com.example.notifications

import android.content.Context
import com.example.model.PublishedMovie

class NewMovieMonitorStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    @Synchronized
    fun syncAndDetectNewMovies(
        liveMovies: List<PublishedMovie>,
        maxNotifications: Int = 3
    ): List<PublishedMovie> {
        val currentIds = liveMovies.map { it.id }.filter { it.isNotBlank() }.toSet()
        if (currentIds.isEmpty()) return emptyList()

        val initialized = prefs.getBoolean(KEY_INITIALIZED, false)
        val seenIds = prefs.getStringSet(KEY_SEEN_IDS, emptySet()).orEmpty().toMutableSet()

        if (!initialized) {
            prefs.edit()
                .putBoolean(KEY_INITIALIZED, true)
                .putStringSet(KEY_SEEN_IDS, currentIds)
                .apply()
            return emptyList()
        }

        val newlyPublished = liveMovies
            .filter { it.isPublished && it.id.isNotBlank() && it.id !in seenIds }
            .sortedByDescending { it.updatedAt?.seconds ?: it.createdAt?.seconds ?: 0L }

        if (newlyPublished.isNotEmpty()) {
            seenIds.addAll(currentIds)
            // Cap stored IDs to keep SharedPreferences lightweight
            val bounded = if (seenIds.size > 500) {
                currentIds
            } else {
                seenIds
            }
            prefs.edit()
                .putStringSet(KEY_SEEN_IDS, bounded)
                .apply()
        }

        return newlyPublished.take(maxNotifications)
    }

    @Synchronized
    fun markSeen(movieId: String) {
        if (movieId.isBlank()) return
        val seenIds = prefs.getStringSet(KEY_SEEN_IDS, emptySet()).orEmpty().toMutableSet()
        seenIds.add(movieId)
        prefs.edit()
            .putBoolean(KEY_INITIALIZED, true)
            .putStringSet(KEY_SEEN_IDS, seenIds)
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "silverscreen_movie_alerts"
        private const val KEY_INITIALIZED = "alerts_initialized"
        private const val KEY_SEEN_IDS = "seen_movie_ids"
    }
}
