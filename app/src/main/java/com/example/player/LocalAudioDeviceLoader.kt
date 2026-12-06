package com.example.player

import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.OpenableColumns
import com.example.model.LocalAudioItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

object LocalAudioDeviceLoader {
    private const val PREFS_NAME = "silverscreen_picked_audio"
    private const val KEY_PICKED_JSON = "picked_audio_items"

    private val _localAudioList = MutableStateFlow<List<LocalAudioItem>>(emptyList())
    val localAudioList: StateFlow<List<LocalAudioItem>> = _localAudioList.asStateFlow()

    fun loadSavedPickedAudio(context: Context) {
        val persisted = readPickedFromPrefs(context.applicationContext)
        if (persisted.isNotEmpty()) {
            val merged = (persisted + _localAudioList.value).distinctBy { it.contentUri }
            _localAudioList.value = merged
        }
    }

    suspend fun scanDeviceAudio(context: Context) {
        val appContext = context.applicationContext
        val loaded = withContext(Dispatchers.IO) {
            val persisted = readPickedFromPrefs(appContext)
            val scanned = mutableListOf<LocalAudioItem>()
            val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
            } else {
                MediaStore.Audio.Media.INTERNAL_CONTENT_URI
            }

            val projection = arrayOf(
                MediaStore.Audio.Media._ID,
                MediaStore.Audio.Media.TITLE,
                MediaStore.Audio.Media.ARTIST,
                MediaStore.Audio.Media.DURATION,
                MediaStore.Audio.Media.SIZE,
                MediaStore.Audio.Media.DATE_ADDED
            )

            runCatching {
                appContext.contentResolver.query(
                    collection,
                    projection,
                    null,
                    null,
                    "${MediaStore.Audio.Media.DATE_ADDED} DESC"
                )?.use { cursor ->
                    val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                    val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                    val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                    val durCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                    val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
                    val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)

                    while (cursor.moveToNext()) {
                        val id = cursor.getLong(idCol)
                        val title = cursor.getString(titleCol)?.trim()
                            ?.takeIf { it.isNotBlank() } ?: "Audio Track"
                        val artist = cursor.getString(artistCol)?.trim()
                            ?.takeIf { it.isNotBlank() && !it.equals("<unknown>", ignoreCase = true) }
                            ?: "Device Music"
                        val duration = cursor.getLong(durCol).coerceAtLeast(0L)
                        val size = cursor.getLong(sizeCol).coerceAtLeast(0L)
                        val dateAdded = cursor.getLong(dateCol)

                        val uri = ContentUris.withAppendedId(collection, id)
                        scanned += LocalAudioItem(
                            id = "local_audio_$id",
                            title = title,
                            artist = artist,
                            contentUri = uri.toString(),
                            durationMs = duration,
                            sizeBytes = size,
                            createdAtMs = if (dateAdded > 0L) dateAdded * 1000L else System.currentTimeMillis(),
                            sourceLabel = "Device Library"
                        )
                    }
                }
            }
            (persisted + scanned).distinctBy { it.contentUri }
        }
        _localAudioList.value = loaded
    }

    fun addPickedAudioUri(context: Context, uri: Uri): LocalAudioItem? {
        val appContext = context.applicationContext
        runCatching {
            appContext.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }

        var displayName: String? = null
        var sizeBytes = 0L
        runCatching {
            appContext.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) displayName = cursor.getString(nameIdx)
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) sizeBytes = cursor.getLong(sizeIdx)
                }
            }
        }

        var metaTitle: String? = null
        var metaArtist: String? = null
        var metaDurationMs = 0L
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(appContext, uri)
            metaTitle = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)?.trim()
            metaArtist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)?.trim()
            metaDurationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
        } catch (_: Exception) {
        } finally {
            runCatching { retriever.release() }
        }

        val fallbackTitle = displayName
            ?.substringBeforeLast('.')
            ?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: uri.lastPathSegment?.substringAfterLast('/')?.substringBeforeLast('.')?.takeIf { it.isNotBlank() }
            ?: "Picked Audio Track"

        val finalTitle = metaTitle?.takeIf { it.isNotBlank() } ?: fallbackTitle
        val finalArtist = metaArtist?.takeIf { it.isNotBlank() && !it.equals("<unknown>", ignoreCase = true) }
            ?: "Picked Device Audio"

        val uriStr = uri.toString()
        val item = LocalAudioItem(
            id = "picked_${uriStr.hashCode().toUInt()}",
            title = finalTitle,
            artist = finalArtist,
            contentUri = uriStr,
            durationMs = metaDurationMs,
            sizeBytes = sizeBytes.coerceAtLeast(0L),
            createdAtMs = System.currentTimeMillis(),
            sourceLabel = "Picked Track"
        )

        val current = _localAudioList.value.toMutableList()
        current.removeAll { it.contentUri == item.contentUri }
        current.add(0, item)
        _localAudioList.value = current

        val persisted = readPickedFromPrefs(appContext).toMutableList()
        persisted.removeAll { it.contentUri == item.contentUri }
        persisted.add(0, item)
        writePickedToPrefs(appContext, persisted)
        return item
    }

    fun addSingleUriAudio(context: Context, uri: Uri): LocalAudioItem? =
        addPickedAudioUri(context, uri)

    fun removeAudio(context: Context, audioId: String) {
        val appContext = context.applicationContext
        val target = _localAudioList.value.firstOrNull { it.id == audioId }
        _localAudioList.value = _localAudioList.value.filterNot { it.id == audioId }

        val persisted = readPickedFromPrefs(appContext).filterNot { it.id == audioId }
        writePickedToPrefs(appContext, persisted)

        if (target != null && target.id.startsWith("picked_")) {
            runCatching {
                appContext.contentResolver.releasePersistableUriPermission(
                    Uri.parse(target.contentUri),
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
        }
    }

    internal fun clearForTests(context: Context? = null) {
        _localAudioList.value = emptyList()
        if (context != null) {
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .clear()
                .apply()
        }
    }

    private fun readPickedFromPrefs(context: Context): List<LocalAudioItem> {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_PICKED_JSON, null)
            ?.takeIf { it.isNotBlank() }
            ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val uri = obj.optString("contentUri").trim()
                    if (uri.isBlank()) continue
                    add(
                        LocalAudioItem(
                            id = obj.optString("id").ifBlank { "picked_${uri.hashCode().toUInt()}" },
                            title = obj.optString("title").ifBlank { "Picked Audio Track" },
                            artist = obj.optString("artist").ifBlank { "Picked Device Audio" },
                            contentUri = uri,
                            durationMs = obj.optLong("durationMs", 0L).coerceAtLeast(0L),
                            sizeBytes = obj.optLong("sizeBytes", 0L).coerceAtLeast(0L),
                            createdAtMs = obj.optLong("createdAtMs", 0L),
                            sourceLabel = obj.optString("sourceLabel").ifBlank { "Picked Track" }
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun writePickedToPrefs(context: Context, items: List<LocalAudioItem>) {
        val arr = JSONArray()
        items.distinctBy { it.contentUri }.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("title", item.title)
                    put("artist", item.artist)
                    put("contentUri", item.contentUri)
                    put("durationMs", item.durationMs)
                    put("sizeBytes", item.sizeBytes)
                    put("createdAtMs", item.createdAtMs)
                    put("sourceLabel", item.sourceLabel)
                }
            )
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_PICKED_JSON, arr.toString())
            .apply()
    }
}
