package com.example.player

import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import com.example.model.LocalVideoItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

object LocalVideoDeviceLoader {
    private const val PREFS_NAME = "silverscreen_picked_videos"
    private const val KEY_PICKED_VIDEOS_JSON = "picked_video_items"

    private val _localVideoList = MutableStateFlow<List<LocalVideoItem>>(emptyList())
    val localVideoList: StateFlow<List<LocalVideoItem>> = _localVideoList.asStateFlow()

    fun loadSavedPickedVideos(context: Context) {
        val persisted = readFromPrefs(context.applicationContext)
        if (persisted.isNotEmpty()) {
            _localVideoList.value = (persisted + _localVideoList.value).distinctBy { it.contentUri }
        }
    }

    fun addPickedVideoUris(context: Context, uris: List<Uri>): List<LocalVideoItem> {
        if (uris.isEmpty()) return emptyList()
        val added = mutableListOf<LocalVideoItem>()
        uris.asReversed().forEach { uri ->
            addPickedVideoUri(context, uri)?.let { added.add(0, it) }
        }
        return added
    }

    fun addPickedVideoUri(context: Context, uri: Uri): LocalVideoItem? {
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
        var metaDurationMs = 0L
        var metaWidth = 0
        var metaHeight = 0
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(appContext, uri)
            metaTitle = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)?.trim()
            metaDurationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
            metaWidth = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                ?.toIntOrNull()?.coerceAtLeast(0) ?: 0
            metaHeight = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                ?.toIntOrNull()?.coerceAtLeast(0) ?: 0
        } catch (_: Exception) {
        } finally {
            runCatching { retriever.release() }
        }

        val fallbackTitle = displayName
            ?.substringBeforeLast('.')
            ?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: uri.lastPathSegment?.substringAfterLast('/')?.substringBeforeLast('.')?.takeIf { it.isNotBlank() }
            ?: "Picked Video"

        val finalTitle = metaTitle?.takeIf { it.isNotBlank() } ?: fallbackTitle
        val uriStr = uri.toString()
        val item = LocalVideoItem(
            id = "picked_vid_${uriStr.hashCode().toUInt()}",
            title = finalTitle,
            contentUri = uriStr,
            durationMs = metaDurationMs,
            sizeBytes = sizeBytes.coerceAtLeast(0L),
            width = metaWidth,
            height = metaHeight,
            createdAtMs = System.currentTimeMillis(),
            sourceLabel = "Picked Video"
        )

        val current = _localVideoList.value.toMutableList()
        current.removeAll { it.contentUri == item.contentUri }
        current.add(0, item)
        _localVideoList.value = current

        val persisted = readFromPrefs(appContext).toMutableList()
        persisted.removeAll { it.contentUri == item.contentUri }
        persisted.add(0, item)
        writeToPrefs(appContext, persisted)
        return item
    }

    fun removeVideo(context: Context, videoId: String) {
        val appContext = context.applicationContext
        val target = _localVideoList.value.firstOrNull { it.id == videoId }
        _localVideoList.value = _localVideoList.value.filterNot { it.id == videoId }

        val persisted = readFromPrefs(appContext).filterNot { it.id == videoId }
        writeToPrefs(appContext, persisted)

        if (target != null && target.id.startsWith("picked_vid_")) {
            runCatching {
                appContext.contentResolver.releasePersistableUriPermission(
                    Uri.parse(target.contentUri),
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
        }
    }

    internal fun clearForTests(context: Context? = null) {
        _localVideoList.value = emptyList()
        if (context != null) {
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .clear()
                .apply()
        }
    }

    private fun readFromPrefs(context: Context): List<LocalVideoItem> {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_PICKED_VIDEOS_JSON, null)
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
                        LocalVideoItem(
                            id = obj.optString("id").ifBlank { "picked_vid_${uri.hashCode().toUInt()}" },
                            title = obj.optString("title").ifBlank { "Picked Video" },
                            contentUri = uri,
                            durationMs = obj.optLong("durationMs", 0L).coerceAtLeast(0L),
                            sizeBytes = obj.optLong("sizeBytes", 0L).coerceAtLeast(0L),
                            width = obj.optInt("width", 0).coerceAtLeast(0),
                            height = obj.optInt("height", 0).coerceAtLeast(0),
                            createdAtMs = obj.optLong("createdAtMs", 0L),
                            sourceLabel = obj.optString("sourceLabel").ifBlank { "Picked Video" }
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun writeToPrefs(context: Context, items: List<LocalVideoItem>) {
        val arr = JSONArray()
        items.distinctBy { it.contentUri }.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("title", item.title)
                    put("contentUri", item.contentUri)
                    put("durationMs", item.durationMs)
                    put("sizeBytes", item.sizeBytes)
                    put("width", item.width)
                    put("height", item.height)
                    put("createdAtMs", item.createdAtMs)
                    put("sourceLabel", item.sourceLabel)
                }
            )
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_PICKED_VIDEOS_JSON, arr.toString())
            .apply()
    }
}
