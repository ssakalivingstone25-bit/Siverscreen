package com.example.data.download

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.util.Log
import com.example.data.local.DataSaverStore
import com.example.data.local.DownloadScheduleMode
import com.example.data.local.NightBundleScheduleCalculator
import com.example.model.PublishedMovie
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

enum class DownloadPhase {
    IDLE,
    QUEUED,
    SCHEDULED_NIGHT,
    DOWNLOADING,
    COMPLETED,
    FAILED
}

data class MovieDownloadState(
    val movieId: String,
    val title: String,
    val posterUrl: String = "",
    val streamUrl: String = "",
    val downloadId: Long = -1L,
    val phase: DownloadPhase = DownloadPhase.IDLE,
    val progressPercent: Int = 0,
    val localUri: String? = null,
    val errorMessage: String? = null,
    val runtimeMinutes: Long = 0L
)

sealed interface DownloadStartResult {
    data class Started(val state: MovieDownloadState) : DownloadStartResult
    data class ScheduledForNight(val state: MovieDownloadState) : DownloadStartResult
    data class AlreadyDownloaded(val state: MovieDownloadState) : DownloadStartResult
    data class AlreadyInProgress(val state: MovieDownloadState) : DownloadStartResult
    data class UnsupportedStream(val message: String) : DownloadStartResult
    data class Failed(val message: String) : DownloadStartResult
}

class MovieDownloadManager(context: Context) {
    private val appContext = context.applicationContext
    private val downloadManager =
        appContext.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
    private val prefs =
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val dataSaverStore = DataSaverStore(appContext)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val directJobs = ConcurrentHashMap<String, Job>()

    private val directClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .followRedirects(true)
            .followSslRedirects(true)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    private val _downloads = MutableStateFlow<Map<String, MovieDownloadState>>(emptyMap())
    val downloads: StateFlow<Map<String, MovieDownloadState>> = _downloads.asStateFlow()

    init {
        loadFromPrefs()
        refreshStatuses()
    }

    fun hasActiveDownloads(): Boolean = _downloads.value.values.any {
        it.phase == DownloadPhase.QUEUED || it.phase == DownloadPhase.DOWNLOADING
    }

    fun hasScheduledNightDownloads(): Boolean = _downloads.value.values.any {
        it.phase == DownloadPhase.SCHEDULED_NIGHT
    }

    fun startDownload(
        movie: PublishedMovie,
        bypassSchedule: Boolean = false
    ): DownloadStartResult {
        refreshStatuses()
        val existing = _downloads.value[movie.id]
        if (existing != null) {
            when (existing.phase) {
                DownloadPhase.COMPLETED -> {
                    val uri = existing.localUri
                    if (!uri.isNullOrBlank() && localFileExists(uri)) {
                        return DownloadStartResult.AlreadyDownloaded(existing)
                    }
                }
                DownloadPhase.QUEUED, DownloadPhase.DOWNLOADING -> {
                    return DownloadStartResult.AlreadyInProgress(existing)
                }
                DownloadPhase.SCHEDULED_NIGHT -> {
                    if (!bypassSchedule) {
                        return DownloadStartResult.ScheduledForNight(existing)
                    }
                }
                DownloadPhase.IDLE, DownloadPhase.FAILED -> Unit
            }
        }

        val streamUrl = movie.streamUrl.trim()
        if (!streamUrl.startsWith("https://")) {
            return DownloadStartResult.UnsupportedStream(
                "Only secure HTTPS media links can be downloaded."
            )
        }
        val parsedUri = runCatching { Uri.parse(streamUrl) }.getOrNull()
        if (parsedUri == null || parsedUri.host.isNullOrBlank()) {
            return DownloadStartResult.UnsupportedStream(
                "Invalid download link."
            )
        }
        val urlPath = parsedUri.path?.lowercase(Locale.US).orEmpty()
        if (urlPath.endsWith(".m3u8")) {
            return DownloadStartResult.UnsupportedStream(
                "Live HLS (.m3u8) streams play online in-app. Direct media files support offline downloads."
            )
        }

        val scheduleMode = dataSaverStore.getDownloadScheduleMode()
        val canStartNightNow = dataSaverStore.isOnUnmeteredWifi() ||
            NightBundleScheduleCalculator.isWithinNightWindow()

        if (!bypassSchedule &&
            scheduleMode == DownloadScheduleMode.NIGHT_BUNDLE_OR_WIFI &&
            !canStartNightNow
        ) {
            val scheduledState = MovieDownloadState(
                movieId = movie.id,
                title = movie.title,
                posterUrl = movie.posterUrl.ifBlank { movie.backdropUrl },
                streamUrl = streamUrl,
                downloadId = -1L,
                phase = DownloadPhase.SCHEDULED_NIGHT,
                progressPercent = 0,
                localUri = null,
                errorMessage = "Scheduled for 12:00 AM–6:00 AM Night Bundle or Wi-Fi",
                runtimeMinutes = movie.runtimeMinutes
            )
            updateEntry(scheduledState)
            NightDownloadScheduler.schedule(appContext)
            return DownloadStartResult.ScheduledForNight(scheduledState)
        }

        val initialExtension = detectMediaExtension(urlPath, streamUrl)
        val useDirectDownloader = shouldUseDirectDownloader(movie, initialExtension, streamUrl)
        if (useDirectDownloader) {
            return startDirectOkHttpDownload(
                movie = movie,
                streamUrl = streamUrl,
                initialExtension = initialExtension,
                scheduleMode = scheduleMode,
                bypassSchedule = bypassSchedule
            )
        }

        val dm = downloadManager
            ?: return startDirectOkHttpDownload(
                movie = movie,
                streamUrl = streamUrl,
                initialExtension = initialExtension,
                scheduleMode = scheduleMode,
                bypassSchedule = bypassSchedule
            )

        val safeTitle = sanitizeFileTitle(movie.title)
        val fileName = "SilverScreen_${safeTitle}_${movie.id.take(8)}.$initialExtension"
        val allowMetered = bypassSchedule || scheduleMode != DownloadScheduleMode.WIFI_ONLY

        return try {
            val request = DownloadManager.Request(parsedUri)
                .setTitle(movie.title.ifBlank { "SilverScreen Media" })
                .setDescription(
                    if (allowMetered) "Downloading for offline playback"
                    else "Waiting for Wi-Fi (Data Saver)"
                )
                .addRequestHeader("User-Agent", USER_AGENT)
                .addRequestHeader("Accept", "*/*")
                .setMimeType(detectMimeType(initialExtension))
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setAllowedOverMetered(allowMetered)
                .setAllowedOverRoaming(allowMetered)
                .setDestinationInExternalFilesDir(
                    appContext,
                    Environment.DIRECTORY_DOWNLOADS,
                    fileName
                )

            val downloadId = dm.enqueue(request)
            val newState = MovieDownloadState(
                movieId = movie.id,
                title = movie.title,
                posterUrl = movie.posterUrl.ifBlank { movie.backdropUrl },
                streamUrl = streamUrl,
                downloadId = downloadId,
                phase = DownloadPhase.QUEUED,
                progressPercent = 0,
                localUri = null,
                errorMessage = if (!allowMetered && dataSaverStore.isOnMeteredMobileData()) {
                    "Paused on mobile data — will start automatically on Wi-Fi"
                } else {
                    null
                },
                runtimeMinutes = movie.runtimeMinutes
            )
            updateEntry(newState)
            if (!hasScheduledNightDownloads()) {
                NightDownloadScheduler.cancel(appContext)
            }
            DownloadStartResult.Started(newState)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to enqueue system download for ${movie.id}, falling back to direct download", e)
            startDirectOkHttpDownload(
                movie = movie,
                streamUrl = streamUrl,
                initialExtension = initialExtension,
                scheduleMode = scheduleMode,
                bypassSchedule = bypassSchedule
            )
        }
    }

    private fun shouldUseDirectDownloader(
        movie: PublishedMovie,
        extension: String,
        streamUrl: String
    ): Boolean {
        if (extension in AUDIO_EXTENSIONS) return true
        return streamUrl.contains("archive.org", ignoreCase = true)
    }

    private fun startDirectOkHttpDownload(
        movie: PublishedMovie,
        streamUrl: String,
        initialExtension: String,
        scheduleMode: DownloadScheduleMode,
        bypassSchedule: Boolean
    ): DownloadStartResult {
        if (!bypassSchedule &&
            scheduleMode == DownloadScheduleMode.WIFI_ONLY &&
            dataSaverStore.isOnMeteredMobileData()
        ) {
            val scheduledState = MovieDownloadState(
                movieId = movie.id,
                title = movie.title,
                posterUrl = movie.posterUrl.ifBlank { movie.backdropUrl },
                streamUrl = streamUrl,
                downloadId = -1L,
                phase = DownloadPhase.SCHEDULED_NIGHT,
                progressPercent = 0,
                localUri = null,
                errorMessage = "Waiting for Wi-Fi connection (Data Saver)",
                runtimeMinutes = movie.runtimeMinutes
            )
            updateEntry(scheduledState)
            return DownloadStartResult.ScheduledForNight(scheduledState)
        }

        val downloadsDir = appContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
            ?: File(appContext.filesDir, "downloads").also { it.mkdirs() }
        if (!downloadsDir.exists()) downloadsDir.mkdirs()

        val initialState = MovieDownloadState(
            movieId = movie.id,
            title = movie.title,
            posterUrl = movie.posterUrl.ifBlank { movie.backdropUrl },
            streamUrl = streamUrl,
            downloadId = DIRECT_DOWNLOAD_ID,
            phase = DownloadPhase.DOWNLOADING,
            progressPercent = 0,
            localUri = null,
            errorMessage = null,
            runtimeMinutes = movie.runtimeMinutes
        )
        updateEntry(initialState)
        if (!hasScheduledNightDownloads()) {
            NightDownloadScheduler.cancel(appContext)
        }

        directJobs[movie.id]?.cancel()
        val job = scope.launch {
            val candidateUrls = listOfNotNull(streamUrl.takeIf { it.isNotBlank() })
            var lastError = "Unable to download track. Check your connection and try again."
            var completedFile: File? = null

            for (candidateUrl in candidateUrls) {
                if (!isActive) break
                val attemptResult = runCatching {
                    val req = Request.Builder()
                        .url(candidateUrl)
                        .get()
                        .header("User-Agent", USER_AGENT)
                        .header("Accept", "*/*")
                        .build()

                    directClient.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) {
                            throw IllegalStateException("HTTP ${resp.code}")
                        }
                        val contentType = resp.header("Content-Type").orEmpty().lowercase(Locale.US)
                        if (contentType.contains("text/html") ||
                            contentType.contains("application/json") ||
                            contentType.contains("application/xml")
                        ) {
                            throw IllegalStateException("Source did not return a media file.")
                        }
                        val body = resp.body ?: throw IllegalStateException("Empty download response.")
                        val resolvedExt = extensionFromContentType(contentType) ?: initialExtension
                        val safeTitle = sanitizeFileTitle(movie.title)
                        val idSuffix = movie.id.replace(Regex("[^a-zA-Z0-9_-]"), "").takeLast(12).ifBlank { "media" }
                        val destFile = File(downloadsDir, "SilverScreen_${safeTitle}_$idSuffix.$resolvedExt")
                        val partFile = File(downloadsDir, "${destFile.name}.part")
                        if (partFile.exists()) partFile.delete()

                        val totalBytes = body.contentLength()
                        val buffer = ByteArray(16 * 1024)
                        var copied = 0L
                        var lastUiUpdateMs = 0L

                        body.byteStream().use { input ->
                            FileOutputStream(partFile).use { output ->
                                while (isActive) {
                                    val read = input.read(buffer)
                                    if (read == -1) break
                                    output.write(buffer, 0, read)
                                    copied += read
                                    val now = System.currentTimeMillis()
                                    if (now - lastUiUpdateMs >= 250L) {
                                        lastUiUpdateMs = now
                                        val pct = if (totalBytes > 0L) {
                                            ((copied * 100L) / totalBytes).toInt().coerceIn(1, 99)
                                        } else {
                                            ((copied / 65_536L).toInt()).coerceIn(5, 95)
                                        }
                                        _downloads.value[movie.id]?.let { cur ->
                                            if (cur.phase == DownloadPhase.DOWNLOADING) {
                                                updateEntry(cur.copy(progressPercent = pct))
                                            }
                                        }
                                    }
                                }
                                output.flush()
                            }
                        }

                        if (!isActive) {
                            partFile.delete()
                            throw IllegalStateException("Download cancelled.")
                        }
                        if (copied < 2048L) {
                            partFile.delete()
                            throw IllegalStateException("Media file was incomplete.")
                        }
                        if (destFile.exists()) destFile.delete()
                        if (!partFile.renameTo(destFile)) {
                            partFile.copyTo(destFile, overwrite = true)
                            partFile.delete()
                        }
                        destFile
                    }
                }

                attemptResult.onSuccess { file ->
                    completedFile = file
                }.onFailure { err ->
                    lastError = err.localizedMessage ?: lastError
                    Log.w(TAG, "Direct download attempt failed for $candidateUrl: $lastError")
                }

                if (completedFile != null) break
            }

            directJobs.remove(movie.id)
            val savedFile = completedFile
            if (savedFile != null) {
                updateEntry(
                    initialState.copy(
                        phase = DownloadPhase.COMPLETED,
                        progressPercent = 100,
                        localUri = Uri.fromFile(savedFile).toString(),
                        errorMessage = null
                    )
                )
            } else if (isActive) {
                updateEntry(
                    initialState.copy(
                        phase = DownloadPhase.FAILED,
                        progressPercent = 0,
                        errorMessage = lastError
                    )
                )
            }
        }
        directJobs[movie.id] = job
        return DownloadStartResult.Started(initialState)
    }

    fun enqueueNowOverride(movieId: String): DownloadStartResult {
        val current = _downloads.value[movieId]
            ?: return DownloadStartResult.Failed("Scheduled download entry was not found.")
        val syntheticMovie = PublishedMovie(
            id = current.movieId,
            title = current.title,
            posterUrl = current.posterUrl,
            streamUrl = current.streamUrl,
            runtimeMinutes = current.runtimeMinutes
        )
        return startDownload(syntheticMovie, bypassSchedule = true)
    }

    fun processScheduledNightDownloads(): Int {
        loadFromPrefs()
        val scheduled = _downloads.value.values.filter { it.phase == DownloadPhase.SCHEDULED_NIGHT }
        if (scheduled.isEmpty()) {
            NightDownloadScheduler.cancel(appContext)
            return 0
        }
        val canStart = dataSaverStore.isOnUnmeteredWifi() ||
            NightBundleScheduleCalculator.isWithinNightWindow()
        if (!canStart) {
            NightDownloadScheduler.schedule(appContext)
            return 0
        }

        var startedCount = 0
        scheduled.forEach { state ->
            val movie = PublishedMovie(
                id = state.movieId,
                title = state.title,
                posterUrl = state.posterUrl,
                streamUrl = state.streamUrl,
                runtimeMinutes = state.runtimeMinutes
            )
            if (startDownload(movie, bypassSchedule = true) is DownloadStartResult.Started) {
                startedCount++
            }
        }
        if (hasScheduledNightDownloads()) {
            NightDownloadScheduler.schedule(appContext)
        } else {
            NightDownloadScheduler.cancel(appContext)
        }
        return startedCount
    }

    fun retryDownload(movieId: String): DownloadStartResult {
        val current = _downloads.value[movieId]
            ?: return DownloadStartResult.Failed("Download item not found.")
        val syntheticMovie = PublishedMovie(
            id = current.movieId,
            title = current.title,
            posterUrl = current.posterUrl,
            streamUrl = current.streamUrl,
            runtimeMinutes = current.runtimeMinutes
        )
        return startDownload(syntheticMovie, bypassSchedule = true)
    }

    fun pauseOrCancelDownload(movieId: String) {
        directJobs.remove(movieId)?.cancel()
        val current = _downloads.value[movieId] ?: return
        if (current.downloadId > 0L) {
            runCatching { downloadManager?.remove(current.downloadId) }
        }
        updateEntry(
            current.copy(
                phase = DownloadPhase.FAILED,
                downloadId = -1L,
                errorMessage = "Paused by user — tap Retry to resume"
            )
        )
    }

    fun clearCompletedRecords(): Int {
        val current = _downloads.value
        val toRemove = current.values
            .filter { it.phase == DownloadPhase.COMPLETED || it.phase == DownloadPhase.FAILED }
            .map { it.movieId }
        if (toRemove.isEmpty()) return 0
        val next = current.toMutableMap()
        toRemove.forEach { id ->
            val state = next.remove(id)
            state?.localUri?.let { uriStr ->
                runCatching {
                    val parsed = Uri.parse(uriStr)
                    if (parsed.scheme == "file") {
                        parsed.path?.let { File(it).delete() }
                    }
                }
            }
        }
        _downloads.value = next
        persistAll(next)
        return toRemove.size
    }

    fun getTotalOfflineStorageBytes(): Long {
        var total = 0L
        _downloads.value.values.forEach { state ->
            val uriStr = state.localUri ?: return@forEach
            runCatching {
                val parsed = Uri.parse(uriStr)
                if (parsed.scheme == "file") {
                    parsed.path?.let { p ->
                        val f = File(p)
                        if (f.exists()) total += f.length()
                    }
                }
            }
        }
        val dir = appContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
        if (total == 0L && dir != null && dir.exists()) {
            dir.listFiles()?.forEach { f ->
                if (f.isFile) total += f.length()
            }
        }
        return total
    }

    fun removeDownload(movieId: String) {
        directJobs.remove(movieId)?.cancel()
        val current = _downloads.value[movieId] ?: return
        if (current.downloadId > 0L) {
            runCatching { downloadManager?.remove(current.downloadId) }
        }
        current.localUri?.let { uriStr ->
            runCatching {
                val parsed = Uri.parse(uriStr)
                if (parsed.scheme == "file") {
                    parsed.path?.let { File(it).delete() }
                }
            }
        }
        val next = _downloads.value.toMutableMap()
        next.remove(movieId)
        _downloads.value = next
        persistAll(next)
        if (!hasScheduledNightDownloads()) {
            NightDownloadScheduler.cancel(appContext)
        }
    }

    fun refreshStatuses() {
        val dm = downloadManager ?: return
        val currentMap = _downloads.value.toMutableMap()
        if (currentMap.isEmpty()) return

        val ids = currentMap.values.map { it.downloadId }.filter { it > 0L }.toLongArray()
        if (ids.isEmpty()) return

        val query = DownloadManager.Query().setFilterById(*ids)
        val foundIds = mutableSetOf<Long>()
        var changed = false

        runCatching {
            dm.query(query)?.use { cursor ->
                val idIdx = cursor.getColumnIndex(DownloadManager.COLUMN_ID)
                val statusIdx = cursor.getColumnIndex(DownloadManager.COLUMN_STATUS)
                val bytesDownloadedIdx =
                    cursor.getColumnIndex(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
                val bytesTotalIdx =
                    cursor.getColumnIndex(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
                val localUriIdx = cursor.getColumnIndex(DownloadManager.COLUMN_LOCAL_URI)
                val reasonIdx = cursor.getColumnIndex(DownloadManager.COLUMN_REASON)

                while (cursor.moveToNext()) {
                    if (idIdx < 0 || statusIdx < 0) continue
                    val id = cursor.getLong(idIdx)
                    foundIds.add(id)
                    val matchingKey = currentMap.entries.firstOrNull { it.value.downloadId == id }?.key
                        ?: continue
                    val prev = currentMap[matchingKey] ?: continue

                    val dmStatus = cursor.getInt(statusIdx)
                    val downloadedBytes =
                        if (bytesDownloadedIdx >= 0) cursor.getLong(bytesDownloadedIdx) else 0L
                    val totalBytes =
                        if (bytesTotalIdx >= 0) cursor.getLong(bytesTotalIdx) else -1L
                    val localUri =
                        if (localUriIdx >= 0) cursor.getString(localUriIdx) else prev.localUri
                    val reason = if (reasonIdx >= 0) cursor.getInt(reasonIdx) else 0

                    val progress = if (totalBytes > 0L) {
                        ((downloadedBytes * 100L) / totalBytes).toInt().coerceIn(0, 100)
                    } else {
                        prev.progressPercent
                    }

                    val updated = when (dmStatus) {
                        DownloadManager.STATUS_PENDING -> prev.copy(
                            phase = DownloadPhase.QUEUED,
                            progressPercent = progress,
                            errorMessage = null
                        )
                        DownloadManager.STATUS_RUNNING, DownloadManager.STATUS_PAUSED -> prev.copy(
                            phase = DownloadPhase.DOWNLOADING,
                            progressPercent = progress,
                            errorMessage = if (dmStatus == DownloadManager.STATUS_PAUSED &&
                                (reason == DownloadManager.PAUSED_WAITING_FOR_NETWORK ||
                                    reason == DownloadManager.PAUSED_QUEUED_FOR_WIFI)
                            ) {
                                "Waiting for Wi-Fi connection"
                            } else {
                                null
                            }
                        )
                        DownloadManager.STATUS_SUCCESSFUL -> prev.copy(
                            phase = DownloadPhase.COMPLETED,
                            progressPercent = 100,
                            localUri = localUri ?: prev.localUri,
                            errorMessage = null
                        )
                        DownloadManager.STATUS_FAILED -> prev.copy(
                            phase = DownloadPhase.FAILED,
                            errorMessage = mapFailureReason(reason)
                        )
                        else -> prev
                    }

                    if (updated != prev) {
                        currentMap[matchingKey] = updated
                        changed = true
                    }
                }
            }
        }.onFailure { err ->
            Log.w(TAG, "Error querying DownloadManager", err)
        }

        val staleKeys = currentMap.entries
            .filter { it.value.downloadId > 0L && it.value.downloadId !in foundIds }
            .map { it.key }
        staleKeys.forEach { key ->
            val state = currentMap[key]
            if (state?.phase != DownloadPhase.COMPLETED || !localFileExists(state.localUri)) {
                currentMap.remove(key)
                changed = true
            }
        }

        if (changed) {
            _downloads.value = currentMap
            persistAll(currentMap)
        }
    }

    @Synchronized
    private fun updateEntry(state: MovieDownloadState) {
        val next = _downloads.value.toMutableMap()
        next[state.movieId] = state
        _downloads.value = next
        persistAll(next)
    }

    private fun localFileExists(uriString: String?): Boolean {
        if (uriString.isNullOrBlank()) return false
        return runCatching {
            val uri = Uri.parse(uriString)
            if (uri.scheme == "file") {
                val path = uri.path ?: return false
                File(path).exists()
            } else {
                true
            }
        }.getOrDefault(false)
    }

    private fun loadFromPrefs() {
        val raw = prefs.getString(KEY_DOWNLOADS_JSON, null) ?: return
        val loaded = mutableMapOf<String, MovieDownloadState>()
        runCatching {
            val root = JSONObject(raw)
            val keys = root.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val obj = root.optJSONObject(key) ?: continue
                val phaseName = obj.optString("phase", DownloadPhase.IDLE.name)
                var phase = DownloadPhase.entries.firstOrNull { it.name == phaseName }
                    ?: DownloadPhase.IDLE
                val dlId = obj.optLong("downloadId", -1L)
                // If a direct OkHttp download was interrupted when process died, mark FAILED so user can retry cleanly
                if (dlId == DIRECT_DOWNLOAD_ID &&
                    (phase == DownloadPhase.DOWNLOADING || phase == DownloadPhase.QUEUED)
                ) {
                    phase = DownloadPhase.FAILED
                }
                loaded[key] = MovieDownloadState(
                    movieId = obj.optString("movieId", key),
                    title = obj.optString("title", "Media"),
                    posterUrl = obj.optString("posterUrl", ""),
                    streamUrl = obj.optString("streamUrl", ""),
                    downloadId = dlId,
                    phase = phase,
                    progressPercent = obj.optInt("progressPercent", 0),
                    localUri = obj.optString("localUri", "").takeIf { it.isNotBlank() },
                    errorMessage = obj.optString("errorMessage", "").takeIf { it.isNotBlank() },
                    runtimeMinutes = obj.optLong("runtimeMinutes", 0L)
                )
            }
        }
        _downloads.value = loaded
    }

    private fun persistAll(map: Map<String, MovieDownloadState>) {
        runCatching {
            val root = JSONObject()
            map.forEach { (key, state) ->
                val obj = JSONObject().apply {
                    put("movieId", state.movieId)
                    put("title", state.title)
                    put("posterUrl", state.posterUrl)
                    put("streamUrl", state.streamUrl)
                    put("downloadId", state.downloadId)
                    put("phase", state.phase.name)
                    put("progressPercent", state.progressPercent)
                    put("localUri", state.localUri.orEmpty())
                    put("errorMessage", state.errorMessage.orEmpty())
                    put("runtimeMinutes", state.runtimeMinutes)
                }
                root.put(key, obj)
            }
            prefs.edit().putString(KEY_DOWNLOADS_JSON, root.toString()).apply()
        }.onFailure { err ->
            Log.w(TAG, "Unable to persist download metadata", err)
        }
    }

    private fun sanitizeFileTitle(title: String): String = title
        .replace(Regex("[^a-zA-Z0-9._-]+"), "_")
        .trim('_')
        .take(40)
        .ifBlank { "media" }

    private fun detectMediaExtension(pathLower: String, fullUrl: String): String = when {
        pathLower.endsWith(".mp3") -> "mp3"
        pathLower.endsWith(".m4a") -> "m4a"
        pathLower.endsWith(".aac") -> "aac"
        pathLower.endsWith(".ogg") -> "ogg"
        pathLower.endsWith(".wav") -> "wav"
        pathLower.endsWith(".flac") -> "flac"
        pathLower.endsWith(".mkv") -> "mkv"
        pathLower.endsWith(".webm") -> "webm"
        pathLower.endsWith(".mov") -> "mov"
        pathLower.contains("/v1/tracks/") || fullUrl.contains("audius", ignoreCase = true) -> "mp3"
        else -> "mp4"
    }

    private fun extensionFromContentType(contentTypeLower: String): String? = when {
        contentTypeLower.contains("audio/mpeg") || contentTypeLower.contains("audio/mp3") -> "mp3"
        contentTypeLower.contains("audio/mp4") || contentTypeLower.contains("audio/m4a") -> "m4a"
        contentTypeLower.contains("audio/aac") -> "aac"
        contentTypeLower.contains("audio/ogg") -> "ogg"
        contentTypeLower.contains("audio/wav") -> "wav"
        contentTypeLower.contains("audio/flac") -> "flac"
        contentTypeLower.contains("video/mp4") -> "mp4"
        contentTypeLower.contains("video/webm") -> "webm"
        else -> null
    }

    private fun detectMimeType(extension: String): String = when (extension.lowercase(Locale.US)) {
        "mp3" -> "audio/mpeg"
        "m4a" -> "audio/mp4"
        "aac" -> "audio/aac"
        "ogg" -> "audio/ogg"
        "wav" -> "audio/wav"
        "flac" -> "audio/flac"
        "mkv" -> "video/x-matroska"
        "webm" -> "video/webm"
        "mov" -> "video/quicktime"
        else -> "video/mp4"
    }

    private fun mapFailureReason(reason: Int): String = when (reason) {
        DownloadManager.ERROR_INSUFFICIENT_SPACE -> "Not enough storage space for download."
        DownloadManager.ERROR_CANNOT_RESUME -> "Download interrupted and could not resume."
        DownloadManager.ERROR_TOO_MANY_REDIRECTS -> "Download link redirected too many times."
        DownloadManager.ERROR_HTTP_DATA_ERROR -> "Network error while downloading media."
        else -> "Download failed (code $reason). Try again."
    }

    private companion object {
        const val TAG = "MovieDownloadManager"
        const val PREFS_NAME = "silverscreen_downloads"
        const val KEY_DOWNLOADS_JSON = "downloads_map_json"
        const val DIRECT_DOWNLOAD_ID = -2L
        const val USER_AGENT = "Mozilla/5.0 (Linux; Android 14) SilverScreen/1.1"
        val AUDIO_EXTENSIONS = setOf("mp3", "m4a", "aac", "ogg", "wav", "flac")
    }
}
