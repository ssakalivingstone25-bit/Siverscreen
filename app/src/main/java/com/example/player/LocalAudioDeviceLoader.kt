package com.example.player

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import com.example.model.LocalAudioItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

object LocalAudioDeviceLoader {
    private val _localAudioList = MutableStateFlow<List<LocalAudioItem>>(emptyList())
    val localAudioList: StateFlow<List<LocalAudioItem>> = _localAudioList.asStateFlow()

    suspend fun scanDeviceAudio(context: Context) {
        val appContext = context.applicationContext
        val loaded = withContext(Dispatchers.IO) {
            val results = mutableListOf<LocalAudioItem>()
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
                        val title = cursor.getString(titleCol)?.trim().takeIf { !it.isNullOrBlank() } ?: "Unknown Track"
                        val artist = cursor.getString(artistCol)?.trim().takeIf { !it.isNullOrBlank() } ?: "Local Device Audio"
                        val duration = cursor.getLong(durCol)
                        val size = cursor.getLong(sizeCol)
                        val dateAdded = cursor.getLong(dateCol)

                        val uri = ContentUris.withAppendedId(collection, id)
                        results += LocalAudioItem(
                            id = "local_audio_$id",
                            title = title,
                            artist = artist,
                            contentUri = uri.toString(),
                            durationMs = duration,
                            sizeBytes = size,
                            createdAtMs = if (dateAdded > 0L) dateAdded * 1000L else System.currentTimeMillis()
                        )
                    }
                }
            }
            results.distinctBy { it.contentUri }
        }
        _localAudioList.value = loaded
    }

    fun addSingleUriAudio(context: Context, uri: Uri): LocalAudioItem? {
        val resolvedTitle = uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() } ?: "Picked Device Audio"
        val item = LocalAudioItem(
            id = "picked_${uri.hashCode()}",
            title = resolvedTitle,
            artist = "Local File Storage",
            contentUri = uri.toString(),
            durationMs = 0L,
            sizeBytes = 0L,
            createdAtMs = System.currentTimeMillis()
        )
        val current = _localAudioList.value.toMutableList()
        if (current.none { it.contentUri == item.contentUri }) {
            current.add(0, item)
            _localAudioList.value = current
        }
        return item
    }
}
