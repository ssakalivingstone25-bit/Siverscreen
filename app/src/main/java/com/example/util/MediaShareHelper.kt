package com.example.util

import android.app.Activity
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.core.content.FileProvider
import java.io.File

object MediaShareHelper {
    private const val TAG = "MediaShareHelper"

    fun resolveShareableUri(context: Context, rawUriString: String): Uri? {
        val trimmed = rawUriString.trim()
        if (trimmed.isBlank()) return null

        val parsed = runCatching { Uri.parse(trimmed) }.getOrNull() ?: return null
        return when (parsed.scheme?.lowercase()) {
            "content" -> parsed
            "file", null, "" -> {
                val path = parsed.path ?: trimmed
                val file = File(path)
                if (!file.exists()) return null
                runCatching {
                    FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.fileprovider",
                        file
                    )
                }.onFailure { err ->
                    Log.w(TAG, "FileProvider resolution failed for $path", err)
                }.getOrNull()
            }
            else -> null
        }
    }

    fun buildShareIntent(
        context: Context,
        title: String,
        rawUriString: String,
        isPhoto: Boolean
    ): Intent? {
        val shareUri = resolveShareableUri(context, rawUriString) ?: return null
        val mimeType = if (isPhoto) "image/jpeg" else "video/mp4"
        return Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, shareUri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            clipData = ClipData.newRawUri(title, shareUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    fun shareLocalMedia(
        context: Context,
        title: String,
        rawUriString: String,
        isPhoto: Boolean
    ): Boolean {
        val shareIntent = buildShareIntent(
            context = context,
            title = title,
            rawUriString = rawUriString,
            isPhoto = isPhoto
        ) ?: return false

        return runCatching {
            val chooser = Intent.createChooser(shareIntent, "Share $title")
            if (context !is Activity) {
                chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            true
        }.onFailure { err ->
            Log.w(TAG, "Unable to open share chooser for $title", err)
        }.getOrDefault(false)
    }

    fun sharePublishedTitle(
        context: Context,
        title: String,
        vjName: String = "",
        overview: String = "",
        viewCount: Long = 0L
    ): Boolean {
        val lines = buildList {
            add("Watch \"$title\" on SilverScreen!")
            if (vjName.isNotBlank()) add("Narrated by $vjName")
            if (viewCount > 0L) add("${com.example.model.MovieStats.formatViewCount(viewCount)} viewers watching now")
            val snippet = overview.trim().take(160)
            if (snippet.isNotBlank()) add(snippet)
            add("Download or open SilverScreen to stream in HD & offline.")
        }
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TEXT, lines.joinToString("\n\n"))
        }
        return runCatching {
            val chooser = Intent.createChooser(shareIntent, "Share \"$title\"")
            if (context !is Activity) {
                chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            true
        }.onFailure { err ->
            Log.w(TAG, "Unable to share title $title", err)
        }.getOrDefault(false)
    }
}
