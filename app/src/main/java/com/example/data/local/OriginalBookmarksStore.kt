package com.example.data.local

import android.content.Context
import com.example.model.OriginalCinemaFilm
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

class OriginalBookmarksStore(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _bookmarks = MutableStateFlow<List<OriginalCinemaFilm>>(loadBookmarks())
    val bookmarks: StateFlow<List<OriginalCinemaFilm>> = _bookmarks.asStateFlow()

    fun toggleBookmark(film: OriginalCinemaFilm): Boolean {
        val current = _bookmarks.value.toMutableList()
        val exists = current.any { it.id == film.id }
        val added = if (exists) {
            current.removeAll { it.id == film.id }
            false
        } else {
            current.add(0, film)
            true
        }
        _bookmarks.value = current
        persistBookmarks(current)
        return added
    }

    fun isBookmarked(filmId: String): Boolean = _bookmarks.value.any { it.id == filmId }

    private fun loadBookmarks(): List<OriginalCinemaFilm> {
        val raw = prefs.getString(KEY_BOOKMARKS_JSON, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { idx ->
                val obj = arr.optJSONObject(idx) ?: return@mapNotNull null
                val id = obj.optString("id").trim()
                val title = obj.optString("title").trim()
                val streamUrl = obj.optString("streamUrl").trim()
                if (id.isBlank() || title.isBlank() || streamUrl.isBlank()) return@mapNotNull null
                val genresArr = obj.optJSONArray("genres")
                val genres = if (genresArr != null) {
                    (0 until genresArr.length()).mapNotNull { g ->
                        genresArr.optString(g).takeIf(String::isNotBlank)
                    }
                } else {
                    emptyList()
                }
                OriginalCinemaFilm(
                    id = id,
                    title = title,
                    synopsis = obj.optString("synopsis"),
                    releaseYear = obj.optString("releaseYear"),
                    runtimeMinutes = obj.optInt("runtimeMinutes", 0),
                    runtimeLabel = obj.optString("runtimeLabel", "Feature"),
                    posterUrl = obj.optString("posterUrl"),
                    backdropUrl = obj.optString("backdropUrl"),
                    streamUrl = streamUrl,
                    genres = genres,
                    categoryId = obj.optString("categoryId", "featured")
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun persistBookmarks(items: List<OriginalCinemaFilm>) {
        val arr = JSONArray()
        items.take(50).forEach { film ->
            val obj = JSONObject().apply {
                put("id", film.id)
                put("title", film.title)
                put("synopsis", film.synopsis)
                put("releaseYear", film.releaseYear)
                put("runtimeMinutes", film.runtimeMinutes)
                put("runtimeLabel", film.runtimeLabel)
                put("posterUrl", film.posterUrl)
                put("backdropUrl", film.backdropUrl)
                put("streamUrl", film.streamUrl)
                put("genres", JSONArray(film.genres))
                put("categoryId", film.categoryId)
            }
            arr.put(obj)
        }
        prefs.edit().putString(KEY_BOOKMARKS_JSON, arr.toString()).apply()
    }

    private companion object {
        const val PREFS_NAME = "silverscreen_original_bookmarks"
        const val KEY_BOOKMARKS_JSON = "original_bookmarks_v1"
    }
}
