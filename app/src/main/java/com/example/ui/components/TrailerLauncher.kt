package com.example.ui.components

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.example.model.VideoTrailer

fun openYoutubeTrailer(
    context: Context,
    trailer: VideoTrailer?,
    movieTitle: String,
    onFeedback: (String) -> Unit
) {
    val targetUrl = if (trailer != null && trailer.key.isNotBlank()) {
        trailer.youtubeUrl
    } else {
        val query = Uri.encode("$movieTitle official trailer")
        "https://www.youtube.com/results?search_query=$query"
    }

    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(targetUrl)).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        onFeedback("No browser or YouTube app found to open trailer.")
    } catch (_: Exception) {
        onFeedback("Unable to open trailer right now.")
    }
}
