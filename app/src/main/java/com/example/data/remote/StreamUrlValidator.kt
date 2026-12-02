package com.example.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URI
import java.util.Locale
import java.util.concurrent.TimeUnit

data class StreamUrlAnalysis(
    val isBlockingError: Boolean = false,
    val isWarning: Boolean = false,
    val supportsOfflineDownload: Boolean = false,
    val message: String = ""
)

sealed interface StreamCheckState {
    data object Idle : StreamCheckState
    data object Checking : StreamCheckState
    data class Verified(val summary: String, val supportsByteRanges: Boolean) : StreamCheckState
    data class Failed(val reason: String) : StreamCheckState
}

object StreamUrlValidator {

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .followRedirects(true)
            .followSslRedirects(true)
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .build()
    }

    private val blockedHosts = mapOf(
        "youtube.com" to "YouTube links are web pages and cannot play directly in ExoPlayer. Host an .mp4 file on Cloudflare R2 instead.",
        "www.youtube.com" to "YouTube links are web pages and cannot play directly in ExoPlayer. Host an .mp4 file on Cloudflare R2 instead.",
        "youtu.be" to "YouTube links are web pages and cannot play directly in ExoPlayer. Host an .mp4 file on Cloudflare R2 instead.",
        "drive.google.com" to "Google Drive links serve HTML/rate-limited pages that break streaming and downloads. Use Cloudflare R2 for direct .mp4 links.",
        "docs.google.com" to "Google Docs/Drive links cannot stream reliably in-app. Use Cloudflare R2 for direct .mp4 links.",
        "mega.nz" to "MEGA links require decryption in a web browser and cannot play in ExoPlayer.",
        "mediafire.com" to "MediaFire links open an HTML download page instead of a direct video stream.",
        "www.mediafire.com" to "MediaFire links open an HTML download page instead of a direct video stream.",
        "t.me" to "Telegram links point to web messages, not direct video streams."
    )

    fun analyzeUrl(rawUrl: String): StreamUrlAnalysis {
        val url = rawUrl.trim()
        if (url.isBlank()) return StreamUrlAnalysis()

        if (!url.startsWith("https://")) {
            return StreamUrlAnalysis(
                isBlockingError = true,
                message = "Stream URL must start with https:// for secure playback and Android downloads."
            )
        }

        val uri = runCatching { URI(url.replace(" ", "%20")) }.getOrNull()
        val host = uri?.host?.lowercase(Locale.US).orEmpty()
        val path = uri?.path?.lowercase(Locale.US).orEmpty()
        val query = uri?.rawQuery?.lowercase(Locale.US).orEmpty()

        val blockedMsg = blockedHosts.entries.firstOrNull { (blockedHost, _) ->
            host == blockedHost || host.endsWith(".$blockedHost")
        }?.value
        if (blockedMsg != null) {
            return StreamUrlAnalysis(
                isBlockingError = true,
                message = blockedMsg
            )
        }

        if (host.contains("dropbox.com") && !query.contains("raw=1") && !query.contains("dl=1")) {
            return StreamUrlAnalysis(
                isWarning = true,
                supportsOfflineDownload = true,
                message = "Dropbox preview pages break playback. Use Cloudflare R2, or append ?raw=1 to a direct Dropbox file link."
            )
        }

        if (query.contains("x-amz-expires=") || query.contains("expires=")) {
            return StreamUrlAnalysis(
                isWarning = true,
                supportsOfflineDownload = !path.endsWith(".m3u8"),
                message = "This URL has an expiration parameter and will stop playing for viewers once expired. Use a permanent public bucket URL (e.g. Cloudflare R2)."
            )
        }

        if (path.endsWith(".m3u8")) {
            return StreamUrlAnalysis(
                isWarning = true,
                supportsOfflineDownload = false,
                message = "HLS (.m3u8) plays online only. Use a direct .mp4 link so signed-in users can also download offline."
            )
        }

        if (path.endsWith(".mp4") || path.endsWith(".mkv") || path.endsWith(".webm") || path.endsWith(".mov")) {
            return StreamUrlAnalysis(
                supportsOfflineDownload = true,
                message = "Direct video file — supports both online streaming and offline downloads."
            )
        }

        if (path.endsWith(".mp3") || path.endsWith(".m4a") || path.endsWith(".aac") ||
            path.endsWith(".ogg") || path.endsWith(".wav") || path.endsWith(".flac")
        ) {
            return StreamUrlAnalysis(
                supportsOfflineDownload = true,
                message = "Direct audio track — supports both online streaming and offline downloads."
            )
        }

        return StreamUrlAnalysis(
            isWarning = true,
            supportsOfflineDownload = true,
            message = "Make sure this URL points directly to a media file (.mp4 video or .mp3/.m4a audio) — tap Test Link before publishing."
        )
    }

    suspend fun verifyRemoteStream(rawUrl: String): StreamCheckState = withContext(Dispatchers.IO) {
        val url = rawUrl.trim()
        val analysis = analyzeUrl(url)
        if (analysis.isBlockingError) {
            return@withContext StreamCheckState.Failed(analysis.message)
        }

        try {
            val headReq = Request.Builder()
                .url(url)
                .head()
                .header("User-Agent", "SilverScreen-Android/1.0")
                .build()

            client.newCall(headReq).execute().use { response ->
                if (response.isSuccessful) {
                    return@withContext evaluateResponse(
                        code = response.code,
                        contentType = response.header("Content-Type").orEmpty(),
                        contentLength = response.header("Content-Length")?.toLongOrNull(),
                        acceptRanges = response.header("Accept-Ranges").orEmpty(),
                        isHls = url.substringBefore('?').lowercase(Locale.US).endsWith(".m3u8")
                    )
                }
            }

            // Fallback to 1-byte Range GET when a CDN blocks HEAD requests
            val rangeReq = Request.Builder()
                .url(url)
                .get()
                .header("User-Agent", "SilverScreen-Android/1.0")
                .header("Range", "bytes=0-1")
                .build()

            client.newCall(rangeReq).execute().use { response ->
                if (!response.isSuccessful && response.code != 206) {
                    return@withContext StreamCheckState.Failed(
                        "Server returned HTTP ${response.code}. Ensure the bucket/file is publicly readable."
                    )
                }
                val contentRange = response.header("Content-Range").orEmpty()
                val totalFromRange = contentRange.substringAfter('/', "").toLongOrNull()
                return@withContext evaluateResponse(
                    code = response.code,
                    contentType = response.header("Content-Type").orEmpty(),
                    contentLength = totalFromRange ?: response.header("Content-Length")?.toLongOrNull(),
                    acceptRanges = response.header("Accept-Ranges").orEmpty()
                        .ifBlank { if (response.code == 206) "bytes" else "" },
                    isHls = url.substringBefore('?').lowercase(Locale.US).endsWith(".m3u8")
                )
            }
        } catch (e: Exception) {
            StreamCheckState.Failed(e.localizedMessage ?: "Could not reach stream URL.")
        }
    }

    internal fun evaluateResponse(
        code: Int,
        contentType: String,
        contentLength: Long?,
        acceptRanges: String,
        isHls: Boolean
    ): StreamCheckState {
        val typeLower = contentType.lowercase(Locale.US)
        if (typeLower.contains("text/html")) {
            return StreamCheckState.Failed(
                "This link returned an HTML webpage instead of a video file. Upload the .mp4 to Cloudflare R2 and use its public file URL."
            )
        }

        val supportsRanges = acceptRanges.contains("bytes", ignoreCase = true) || code == 206
        val sizeText = contentLength?.takeIf { it > 0L }?.let { formatSize(it) }
        val modeText = if (isHls) "Online HLS stream" else if (supportsRanges) "Streaming + Offline Download ready" else "Playable (no seek ranges)"
        val detail = listOfNotNull(modeText, sizeText).joinToString(" • ")
        return StreamCheckState.Verified(summary = detail, supportsByteRanges = supportsRanges)
    }

    private fun formatSize(bytes: Long): String {
        val mb = bytes / (1024.0 * 1024.0)
        return if (mb >= 1024.0) {
            String.format(Locale.US, "%.2f GB", mb / 1024.0)
        } else {
            String.format(Locale.US, "%.1f MB", mb)
        }
    }
}
