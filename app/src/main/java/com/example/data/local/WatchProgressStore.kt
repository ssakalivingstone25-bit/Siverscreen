package com.example.data.local

import android.content.Context
import com.example.model.WatchProgressEntry
import com.example.model.WatchProgressRules
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

class WatchProgressStore(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _entries = MutableStateFlow(loadEntries())
    val entries: StateFlow<List<WatchProgressEntry>> = _entries.asStateFlow()

    fun saveProgress(entry: WatchProgressEntry) {
        val key = WatchProgressRules.stableKey(entry.movieId, entry.streamUrl)
        if (key.isBlank() || entry.streamUrl.isBlank()) return
        if (entry.streamUrl.startsWith("file://") || entry.streamUrl.startsWith("content://")) {
            // Still track if movieId is known, or key by title/streamUrl for offline resume
        }

        val current = _entries.value.toMutableList()
        current.removeAll { it.key == key || (entry.streamUrl.isNotBlank() && it.streamUrl == entry.streamUrl) }

        if (WatchProgressRules.isCompleted(entry.positionMs, entry.durationMs)) {
            val sorted = current.sortedByDescending { it.updatedAtMs }
            _entries.value = sorted
            persistEntries(sorted)
            return
        }

        if (!WatchProgressRules.shouldPersistProgress(entry.positionMs, entry.durationMs)) {
            return
        }

        current.add(0, entry.copy(key = key))
        val trimmed = current.sortedByDescending { it.updatedAtMs }.take(MAX_ENTRIES)
        _entries.value = trimmed
        persistEntries(trimmed)
    }

    fun removeProgress(keyOrMovieId: String) {
        if (keyOrMovieId.isBlank()) return
        val next = _entries.value.filterNot {
            it.key == keyOrMovieId || it.movieId == keyOrMovieId || it.streamUrl == keyOrMovieId
        }
        _entries.value = next
        persistEntries(next)
    }

    fun getSavedPositionMs(movieId: String, streamUrl: String): Long {
        val cleanId = movieId.trim()
        val cleanUrl = streamUrl.trim()
        val match = _entries.value.firstOrNull { entry ->
            (cleanId.isNotBlank() && (entry.movieId == cleanId || entry.key == cleanId)) ||
                (cleanUrl.isNotBlank() && entry.streamUrl == cleanUrl)
        } ?: return 0L
        return if (WatchProgressRules.shouldPersistProgress(match.positionMs, match.durationMs)) {
            match.positionMs
        } else {
            0L
        }
    }

    private fun loadEntries(): List<WatchProgressEntry> {
        val raw = prefs.getString(KEY_PROGRESS_JSON, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { idx ->
                val obj = arr.optJSONObject(idx) ?: return@mapNotNull null
                val key = obj.optString("key").trim()
                val title = obj.optString("title").trim()
                val streamUrl = obj.optString("streamUrl").trim()
                val pos = obj.optLong("positionMs", 0L)
                val dur = obj.optLong("durationMs", 0L)
                if (key.isBlank() || title.isBlank() || streamUrl.isBlank()) return@mapNotNull null
                if (!WatchProgressRules.shouldPersistProgress(pos, dur)) return@mapNotNull null
                WatchProgressEntry(
                    key = key,
                    movieId = obj.optString("movieId"),
                    title = title,
                    subtitle = obj.optString("subtitle"),
                    posterUrl = obj.optString("posterUrl"),
                    streamUrl = streamUrl,
                    overview = obj.optString("overview"),
                    vjName = obj.optString("vjName"),
                    isOriginal = obj.optBoolean("isOriginal", false),
                    isSeries = obj.optBoolean("isSeries", false),
                    seasonNumber = obj.optInt("seasonNumber", 1),
                    episodeNumber = obj.optInt("episodeNumber", 1),
                    episodeTitle = obj.optString("episodeTitle"),
                    positionMs = pos,
                    durationMs = dur,
                    updatedAtMs = obj.optLong("updatedAtMs", 0L)
                )
            }.sortedByDescending { it.updatedAtMs }
        }.getOrDefault(emptyList())
    }

    private fun persistEntries(items: List<WatchProgressEntry>) {
        val arr = JSONArray()
        items.take(MAX_ENTRIES).forEach { entry ->
            val obj = JSONObject().apply {
                put("key", entry.key)
                put("movieId", entry.movieId)
                put("title", entry.title)
                put("subtitle", entry.subtitle)
                put("posterUrl", entry.posterUrl)
                put("streamUrl", entry.streamUrl)
                put("overview", entry.overview)
                put("vjName", entry.vjName)
                put("isOriginal", entry.isOriginal)
                put("isSeries", entry.isSeries)
                put("seasonNumber", entry.seasonNumber)
                put("episodeNumber", entry.episodeNumber)
                put("episodeTitle", entry.episodeTitle)
                put("positionMs", entry.positionMs)
                put("durationMs", entry.durationMs)
                put("updatedAtMs", entry.updatedAtMs)
            }
            arr.put(obj)
        }
        prefs.edit().putString(KEY_PROGRESS_JSON, arr.toString()).apply()
    }

    private companion object {
        const val PREFS_NAME = "silverscreen_watch_progress"
        const val KEY_PROGRESS_JSON = "watch_progress_v1"
        const val MAX_ENTRIES = 25
    }
}
