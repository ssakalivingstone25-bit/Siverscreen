package com.example.recorder

import android.content.ContentValues
import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream

object ScreenRecordingStore {
    private const val TAG = "ScreenRecordingStore"
    private const val PREFS_NAME = "silverscreen_screen_recordings"
    private const val KEY_RECORDINGS = "saved_recordings"

    private val _recordings = MutableStateFlow<List<ScreenRecordingItem>>(emptyList())
    val recordings: StateFlow<List<ScreenRecordingItem>> = _recordings.asStateFlow()

    private var prefs: SharedPreferences? = null

    fun initialize(context: Context) {
        if (prefs == null) {
            prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            loadRecordings()
        }
    }

    private fun loadRecordings() {
        val sp = prefs ?: return
        val rawJson = sp.getString(KEY_RECORDINGS, "[]") ?: "[]"
        try {
            val jsonArray = JSONArray(rawJson)
            val list = mutableListOf<ScreenRecordingItem>()
            for (i in 0 until jsonArray.length()) {
                val obj = jsonArray.getJSONObject(i)
                val item = ScreenRecordingItem(
                    id = obj.optString("id"),
                    title = obj.optString("title"),
                    fileUriString = obj.optString("fileUriString"),
                    absoluteFilePath = obj.optString("absoluteFilePath"),
                    durationSeconds = obj.optInt("durationSeconds", 0),
                    width = obj.optInt("width", 1080),
                    height = obj.optInt("height", 1920),
                    fileSizeBytes = obj.optLong("fileSizeBytes", 0L),
                    recordedAtMillis = obj.optLong("recordedAtMillis", System.currentTimeMillis()),
                    isCroppedRegion = obj.optBoolean("isCroppedRegion", false)
                )
                list.add(item)
            }
            _recordings.value = list.sortedByDescending { it.recordedAtMillis }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to load saved screen recordings", e)
        }
    }

    fun addRecording(item: ScreenRecordingItem) {
        val current = _recordings.value.toMutableList()
        current.removeAll { it.id == item.id }
        current.add(0, item)
        _recordings.value = current
        persist(current)
    }

    fun deleteRecording(context: Context, id: String) {
        val current = _recordings.value.toMutableList()
        val target = current.firstOrNull { it.id == id }
        if (target != null) {
            current.remove(target)
            _recordings.value = current
            persist(current)

            try {
                val f = File(target.absoluteFilePath)
                if (f.exists()) {
                    f.delete()
                }
                if (target.fileUriString.startsWith("content://")) {
                    context.contentResolver.delete(target.fileUri, null, null)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Error removing file for recording $id", e)
            }
        }
    }

    private fun persist(list: List<ScreenRecordingItem>) {
        val sp = prefs ?: return
        try {
            val array = JSONArray()
            for (item in list) {
                val obj = JSONObject().apply {
                    put("id", item.id)
                    put("title", item.title)
                    put("fileUriString", item.fileUriString)
                    put("absoluteFilePath", item.absoluteFilePath)
                    put("durationSeconds", item.durationSeconds)
                    put("width", item.width)
                    put("height", item.height)
                    put("fileSizeBytes", item.fileSizeBytes)
                    put("recordedAtMillis", item.recordedAtMillis)
                    put("isCroppedRegion", item.isCroppedRegion)
                }
                array.put(obj)
            }
            sp.edit().putString(KEY_RECORDINGS, array.toString()).apply()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to persist recordings list", e)
        }
    }

    fun saveToMediaStore(context: Context, sourceFile: File, title: String): Uri? {
        if (!sourceFile.exists()) return null
        return try {
            val resolver = context.contentResolver
            val contentValues = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, "$title.mp4")
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.DATE_ADDED, System.currentTimeMillis() / 1000)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/SilverScreen")
                    put(MediaStore.Video.Media.IS_PENDING, 1)
                }
            }

            val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, contentValues)
            if (uri != null) {
                resolver.openOutputStream(uri)?.use { output ->
                    FileInputStream(sourceFile).use { input ->
                        input.copyTo(output)
                    }
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    contentValues.clear()
                    contentValues.put(MediaStore.Video.Media.IS_PENDING, 0)
                    resolver.update(uri, contentValues, null, null)
                }
            }
            uri
        } catch (e: Exception) {
            Log.e(TAG, "Failed to copy recording to MediaStore", e)
            null
        }
    }
}
