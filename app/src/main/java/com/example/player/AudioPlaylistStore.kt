package com.example.player

import android.content.Context
import com.example.model.AudioPlaylist
import com.example.model.LocalAudioItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

object AudioPlaylistStore {
    private const val PREFS_NAME = "silverscreen_audio_playlists"
    private const val KEY_PLAYLISTS_JSON = "saved_playlists_json"

    private val _playlists = MutableStateFlow<List<AudioPlaylist>>(emptyList())
    val playlists: StateFlow<List<AudioPlaylist>> = _playlists.asStateFlow()

    @Volatile
    private var loaded = false

    fun load(context: Context): List<AudioPlaylist> {
        val current = readFromPrefs(context.applicationContext)
        _playlists.value = current
        loaded = true
        return current
    }

    fun ensureLoaded(context: Context) {
        if (!loaded) {
            load(context)
        }
    }

    fun savePlaylist(
        context: Context,
        name: String,
        tracks: List<LocalAudioItem>
    ): AudioPlaylist? {
        val cleanName = name.trim()
        val distinctTracks = tracks.distinctBy { it.contentUri }
        if (cleanName.isBlank() || distinctTracks.isEmpty()) return null
        val appContext = context.applicationContext
        val existing = if (loaded) _playlists.value else readFromPrefs(appContext)
        val playlist = AudioPlaylist(
            id = "pl_${UUID.randomUUID().toString().take(8)}",
            name = cleanName,
            tracks = distinctTracks,
            createdAtMs = System.currentTimeMillis()
        )
        val updated = listOf(playlist) + existing.filterNot { it.name.equals(cleanName, ignoreCase = true) }
        writeToPrefs(appContext, updated)
        _playlists.value = updated
        loaded = true
        return playlist
    }

    fun deletePlaylist(context: Context, playlistId: String) {
        val appContext = context.applicationContext
        val existing = if (loaded) _playlists.value else readFromPrefs(appContext)
        val updated = existing.filterNot { it.id == playlistId }
        writeToPrefs(appContext, updated)
        _playlists.value = updated
        loaded = true
    }

    internal fun clearForTests(context: Context? = null) {
        _playlists.value = emptyList()
        loaded = false
        context?.applicationContext
            ?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            ?.edit()
            ?.clear()
            ?.apply()
    }

    private fun readFromPrefs(context: Context): List<AudioPlaylist> {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_PLAYLISTS_JSON, null)
            ?.takeIf { it.isNotBlank() }
            ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id").trim()
                    val name = obj.optString("name").trim()
                    if (id.isBlank() || name.isBlank()) continue
                    val tracksArr = obj.optJSONArray("tracks") ?: continue
                    val tracks = buildList {
                        for (j in 0 until tracksArr.length()) {
                            val t = tracksArr.optJSONObject(j) ?: continue
                            val uri = t.optString("contentUri").trim()
                            if (uri.isBlank()) continue
                            add(
                                LocalAudioItem(
                                    id = t.optString("id").ifBlank { "pl_track_${uri.hashCode().toUInt()}" },
                                    title = t.optString("title").ifBlank { "Audio Track" },
                                    artist = t.optString("artist").ifBlank { "Device Music" },
                                    contentUri = uri,
                                    durationMs = t.optLong("durationMs", 0L).coerceAtLeast(0L),
                                    sizeBytes = t.optLong("sizeBytes", 0L).coerceAtLeast(0L),
                                    createdAtMs = t.optLong("createdAtMs", 0L),
                                    sourceLabel = t.optString("sourceLabel").ifBlank { "Playlist" },
                                    album = t.optString("album"),
                                    bitrateKbps = t.optInt("bitrateKbps", 0).coerceAtLeast(0),
                                    folderName = t.optString("folderName")
                                )
                            )
                        }
                    }
                    if (tracks.isNotEmpty()) {
                        add(
                            AudioPlaylist(
                                id = id,
                                name = name,
                                tracks = tracks,
                                createdAtMs = obj.optLong("createdAtMs", 0L)
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun writeToPrefs(context: Context, playlists: List<AudioPlaylist>) {
        val arr = JSONArray()
        playlists.forEach { pl ->
            val tracksArr = JSONArray()
            pl.tracks.forEach { item ->
                tracksArr.put(
                    JSONObject().apply {
                        put("id", item.id)
                        put("title", item.title)
                        put("artist", item.artist)
                        put("contentUri", item.contentUri)
                        put("durationMs", item.durationMs)
                        put("sizeBytes", item.sizeBytes)
                        put("createdAtMs", item.createdAtMs)
                        put("sourceLabel", item.sourceLabel)
                        put("album", item.album)
                        put("bitrateKbps", item.bitrateKbps)
                        put("folderName", item.folderName)
                    }
                )
            }
            arr.put(
                JSONObject().apply {
                    put("id", pl.id)
                    put("name", pl.name)
                    put("createdAtMs", pl.createdAtMs)
                    put("tracks", tracksArr)
                }
            )
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_PLAYLISTS_JSON, arr.toString())
            .apply()
    }
}
