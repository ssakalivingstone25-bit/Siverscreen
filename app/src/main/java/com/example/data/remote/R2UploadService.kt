package com.example.data.remote

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.provider.OpenableColumns
import android.util.Log
import androidx.core.app.ServiceCompat
import com.example.notifications.SilverScreenNotifications
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

class R2UploadService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var uploadJob: Job? = null
    private var lastNotificationUpdateMs = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        R2UploadCoordinator.markServiceActive(true)
        when (intent?.action) {
            ACTION_CANCEL_UPLOAD -> {
                uploadJob?.cancel()
                uploadJob = null
                R2UploadCoordinator.updateState(R2UploadState.Idle)
                R2UploadCoordinator.emitEvent("Upload cancelled.")
                stopForegroundCompat()
                stopSelfCleanly()
                return START_NOT_STICKY
            }

            ACTION_START_UPLOAD -> {
                val uriString = intent.getStringExtra(EXTRA_URI).orEmpty()
                val targetName = intent.getStringExtra(EXTRA_TARGET).orEmpty()
                val uri = runCatching { Uri.parse(uriString) }.getOrNull()
                val target = R2UploadTarget.entries.firstOrNull { it.name == targetName }

                val enteredForeground = startForegroundUploadNotification(
                    fileName = "Preparing file…",
                    target = target ?: R2UploadTarget.VIDEO,
                    uploadedBytes = 0L,
                    totalBytes = 0L,
                    partNumber = 0,
                    totalParts = 0,
                    isPreparing = true
                )

                if (!enteredForeground) {
                    val reason = "Android restricted starting the background upload service. Please retry while app is open."
                    R2UploadCoordinator.updateState(R2UploadState.Failed(reason, target ?: R2UploadTarget.VIDEO))
                    R2UploadCoordinator.emitEvent(reason)
                    stopForegroundCompat()
                    stopSelfCleanly()
                    return START_NOT_STICKY
                }

                if (R2UploadCoordinator.consumePendingCancel()) {
                    R2UploadCoordinator.updateState(R2UploadState.Idle)
                    R2UploadCoordinator.emitEvent("Upload cancelled.")
                    stopForegroundCompat()
                    stopSelfCleanly()
                    return START_NOT_STICKY
                }

                if (uri == null || target == null) {
                    stopForegroundCompat()
                    stopSelfCleanly()
                    return START_NOT_STICKY
                }

                uploadJob?.cancel()
                uploadJob = serviceScope.launch {
                    runUpload(uri, target)
                }
                return START_REDELIVER_INTENT
            }

            else -> {
                stopForegroundCompat()
                stopSelfCleanly()
                return START_NOT_STICKY
            }
        }
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        super.onTimeout(startId, fgsType)
        uploadJob?.cancel()
        R2UploadCoordinator.updateState(
            R2UploadState.Failed(
                reason = "Upload paused because Android background time limit was reached. Open SilverScreen to retry.",
                target = R2UploadTarget.VIDEO
            )
        )
        SilverScreenNotifications.showUploadFailedNotification(
            context = this,
            fileName = "Movie Upload",
            reason = "Paused after reaching Android background time limit. Tap to resume in Curator Studio."
        )
        stopForegroundCompat()
        stopSelfCleanly()
    }

    override fun onDestroy() {
        R2UploadCoordinator.markServiceActive(false)
        super.onDestroy()
        uploadJob?.cancel()
        serviceScope.cancel()
    }

    private suspend fun runUpload(uri: Uri, target: R2UploadTarget) {
        val config = R2CredentialsStore(applicationContext).loadConfig()
        if (config == null || !config.isComplete) {
            val msg = "Connect your Cloudflare R2 bucket first."
            R2UploadCoordinator.updateState(R2UploadState.Failed(msg, target))
            R2UploadCoordinator.emitEvent(msg)
            stopForegroundCompat()
            stopSelf()
            return
        }

        val metadata = resolveUriMetadata(uri, target)
        val fallbackExt = when (target) {
            R2UploadTarget.VIDEO -> "mp4"
            R2UploadTarget.POSTER, R2UploadTarget.BACKDROP -> "jpg"
            R2UploadTarget.APK -> "apk"
        }
        val objectKey = if (target == R2UploadTarget.APK) {
            "releases/SilverScreen-latest.apk"
        } else {
            R2Config.sanitizeObjectKey(
                prefix = target.folderPrefix,
                originalFileName = metadata.displayName,
                fallbackExt = fallbackExt
            )
        }
        val suggestedTitle = if (target == R2UploadTarget.VIDEO) {
            R2Config.suggestTitleFromFileName(metadata.displayName)
        } else {
            ""
        }

        R2UploadCoordinator.updateState(
            R2UploadState.Preparing(fileName = metadata.displayName, target = target)
        )
        updateProgressNotification(
            fileName = metadata.displayName,
            target = target,
            uploadedBytes = 0L,
            totalBytes = metadata.sizeBytes.coerceAtLeast(0L),
            partNumber = 0,
            totalParts = 0,
            isPreparing = true,
            force = true
        )

        val result = CloudflareR2Client.uploadStream(
            config = config,
            objectKey = objectKey,
            contentType = metadata.mimeType,
            totalBytes = metadata.sizeBytes,
            openInputStream = { runCatching { contentResolver.openInputStream(uri) }.getOrNull() },
            onProgress = { uploaded, total, part, totalParts ->
                R2UploadCoordinator.updateState(
                    R2UploadState.Uploading(
                        fileName = metadata.displayName,
                        target = target,
                        uploadedBytes = uploaded,
                        totalBytes = total,
                        partNumber = part,
                        totalParts = totalParts
                    )
                )
                updateProgressNotification(
                    fileName = metadata.displayName,
                    target = target,
                    uploadedBytes = uploaded,
                    totalBytes = total,
                    partNumber = part,
                    totalParts = totalParts,
                    isPreparing = false,
                    force = false
                )
            }
        )

        result.onSuccess { publicUrl ->
            var autoPoster = ""
            var autoBackdrop = ""
            var autoRuntimeSecs = 0L

            if (target == R2UploadTarget.VIDEO) {
                val baseName = metadata.displayName.substringBeforeLast('.')
                val autoMeta = extractAndUploadVideoMeta(config, uri, baseName)
                autoPoster = autoMeta.posterUrl
                autoBackdrop = autoMeta.backdropUrl
                autoRuntimeSecs = autoMeta.runtimeSeconds

                val draft = CompletedVideoUploadDraft(
                    publicUrl = publicUrl,
                    suggestedTitle = suggestedTitle,
                    posterUrl = autoPoster,
                    backdropUrl = autoBackdrop,
                    runtimeSeconds = autoRuntimeSecs,
                    fileName = metadata.displayName,
                    completedAtMillis = System.currentTimeMillis()
                )
                R2UploadCoordinator.saveCompletedVideoDraft(applicationContext, draft)
            } else {
                R2UploadCoordinator.emitCompletedAsset(
                    CompletedMediaUpload(
                        publicUrl = publicUrl,
                        target = target,
                        fileName = metadata.displayName,
                        completedAtMillis = System.currentTimeMillis()
                    )
                )
            }

            R2UploadCoordinator.updateState(
                R2UploadState.Completed(
                    publicUrl = publicUrl,
                    target = target,
                    fileName = metadata.displayName
                )
            )
            R2UploadCoordinator.emitEvent("${target.label} uploaded to Cloudflare R2!")

            stopForegroundCompat()
            SilverScreenNotifications.showUploadCompletedNotification(
                context = applicationContext,
                displayTitle = suggestedTitle.ifBlank { metadata.displayName },
                target = target
            )
            stopSelfCleanly()
        }.onFailure { err ->
            if (err is CancellationException) {
                stopForegroundCompat()
                stopSelfCleanly()
                return@onFailure
            }
            val reason = err.localizedMessage ?: "Upload failed. Check your network and R2 API token."
            R2UploadCoordinator.updateState(R2UploadState.Failed(reason = reason, target = target))
            R2UploadCoordinator.emitEvent(reason)
            stopForegroundCompat()
            SilverScreenNotifications.showUploadFailedNotification(
                context = applicationContext,
                fileName = metadata.displayName,
                reason = reason
            )
            stopSelfCleanly()
        }
    }

    private fun startForegroundUploadNotification(
        fileName: String,
        target: R2UploadTarget,
        uploadedBytes: Long,
        totalBytes: Long,
        partNumber: Int,
        totalParts: Int,
        isPreparing: Boolean
    ): Boolean {
        val notification = SilverScreenNotifications.buildUploadProgressNotification(
            context = this,
            fileName = fileName,
            target = target,
            uploadedBytes = uploadedBytes,
            totalBytes = totalBytes,
            partNumber = partNumber,
            totalParts = totalParts,
            isPreparing = isPreparing
        )
        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        } else {
            0
        }
        return runCatching {
            ServiceCompat.startForeground(
                this,
                SilverScreenNotifications.NOTIFICATION_ID_UPLOAD_PROGRESS,
                notification,
                fgsType
            )
            true
        }.onFailure { err ->
            Log.w(TAG, "Unable to promote R2UploadService to foreground", err)
        }.getOrDefault(false)
    }

    private fun updateProgressNotification(
        fileName: String,
        target: R2UploadTarget,
        uploadedBytes: Long,
        totalBytes: Long,
        partNumber: Int,
        totalParts: Int,
        isPreparing: Boolean,
        force: Boolean
    ) {
        val now = System.currentTimeMillis()
        if (!force && now - lastNotificationUpdateMs < 550L) return
        lastNotificationUpdateMs = now
        if (!SilverScreenNotifications.hasNotificationPermission(this)) return

        val notification = SilverScreenNotifications.buildUploadProgressNotification(
            context = this,
            fileName = fileName,
            target = target,
            uploadedBytes = uploadedBytes,
            totalBytes = totalBytes,
            partNumber = partNumber,
            totalParts = totalParts,
            isPreparing = isPreparing
        )
        SilverScreenNotifications.safeNotify(
            this,
            SilverScreenNotifications.NOTIFICATION_ID_UPLOAD_PROGRESS,
            notification
        )
    }

    private fun stopForegroundCompat() {
        runCatching {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        }
    }

    private fun stopSelfCleanly() {
        R2UploadCoordinator.markServiceActive(false)
        runCatching { stopSelf() }
    }

    private data class VideoAutoMeta(
        val runtimeSeconds: Long,
        val posterUrl: String,
        val backdropUrl: String
    )

    private suspend fun extractAndUploadVideoMeta(
        config: R2Config,
        videoUri: Uri,
        baseName: String
    ): VideoAutoMeta {
        var runtimeSecs = 0L
        var poster = ""
        var backdrop = ""
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(applicationContext, videoUri)
            val durationMs = retriever
                .extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            runtimeSecs = durationMs / 1000L

            val hasVideo = retriever
                .extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO)
                ?.equals("yes", ignoreCase = true) == true

            if (hasVideo) {
                val posterBmp = runCatching {
                    retriever.getFrameAtTime(
                        2_000_000L,
                        MediaMetadataRetriever.OPTION_CLOSEST_SYNC
                    )
                }.getOrNull()
                if (posterBmp != null) {
                    val bytes = try {
                        ByteArrayOutputStream().use { out ->
                            posterBmp.compress(Bitmap.CompressFormat.JPEG, 85, out)
                            out.toByteArray()
                        }
                    } finally {
                        runCatching { if (!posterBmp.isRecycled) posterBmp.recycle() }
                    }
                    val key = R2Config.sanitizeObjectKey("posters", "${baseName}_poster", "jpg")
                    CloudflareR2Client.uploadStream(
                        config = config,
                        objectKey = key,
                        contentType = "image/jpeg",
                        totalBytes = bytes.size.toLong(),
                        openInputStream = { ByteArrayInputStream(bytes) },
                        onProgress = { _, _, _, _ -> }
                    ).onSuccess { poster = it }
                }

                val backdropTimeUs = (durationMs * 1000L * 3) / 10
                val backdropBmp = runCatching {
                    retriever.getFrameAtTime(
                        backdropTimeUs,
                        MediaMetadataRetriever.OPTION_CLOSEST_SYNC
                    )
                }.getOrNull()
                if (backdropBmp != null) {
                    val bytes = try {
                        ByteArrayOutputStream().use { out ->
                            backdropBmp.compress(Bitmap.CompressFormat.JPEG, 85, out)
                            out.toByteArray()
                        }
                    } finally {
                        runCatching { if (!backdropBmp.isRecycled) backdropBmp.recycle() }
                    }
                    val key = R2Config.sanitizeObjectKey("backdrops", "${baseName}_backdrop", "jpg")
                    CloudflareR2Client.uploadStream(
                        config = config,
                        objectKey = key,
                        contentType = "image/jpeg",
                        totalBytes = bytes.size.toLong(),
                        openInputStream = { ByteArrayInputStream(bytes) },
                        onProgress = { _, _, _, _ -> }
                    ).onSuccess { backdrop = it }
                }
            } else {
                // Audio track (.mp3 / .m4a): extract embedded album art if available
                val embeddedArt = runCatching { retriever.embeddedPicture }.getOrNull()
                if (embeddedArt != null && embeddedArt.isNotEmpty()) {
                    val key = R2Config.sanitizeObjectKey("posters", "${baseName}_cover", "jpg")
                    CloudflareR2Client.uploadStream(
                        config = config,
                        objectKey = key,
                        contentType = "image/jpeg",
                        totalBytes = embeddedArt.size.toLong(),
                        openInputStream = { ByteArrayInputStream(embeddedArt) },
                        onProgress = { _, _, _, _ -> }
                    ).onSuccess { artUrl ->
                        poster = artUrl
                        backdrop = artUrl
                    }
                }
            }
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            Log.w(TAG, "Failed extracting media meta in background", t)
        } finally {
            runCatching { retriever.release() }
        }
        return VideoAutoMeta(runtimeSecs, poster, backdrop)
    }

    private data class UriFileMetadata(
        val displayName: String,
        val sizeBytes: Long,
        val mimeType: String
    )

    private fun resolveUriMetadata(uri: Uri, target: R2UploadTarget): UriFileMetadata {
        var name = ""
        var size = -1L
        runCatching {
            contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) name = cursor.getString(nameIdx).orEmpty()
                    if (sizeIdx >= 0) size = cursor.getLong(sizeIdx)
                }
            }
        }
        val detectedMime = runCatching { contentResolver.getType(uri).orEmpty() }.getOrDefault("")
        val fallbackExt = when (target) {
            R2UploadTarget.VIDEO -> "mp4"
            R2UploadTarget.POSTER, R2UploadTarget.BACKDROP -> "jpg"
            R2UploadTarget.APK -> "apk"
        }
        val safeName = name.ifBlank { "${target.folderPrefix}_${System.currentTimeMillis()}.$fallbackExt" }
        val mime = if (target == R2UploadTarget.APK) {
            "application/vnd.android.package-archive"
        } else {
            detectedMime.ifBlank {
                when (safeName.substringAfterLast('.', "").lowercase()) {
                    "mp4" -> "video/mp4"
                    "mkv" -> "video/x-matroska"
                    "webm" -> "video/webm"
                    "mov" -> "video/quicktime"
                    "mp3" -> "audio/mpeg"
                    "m4a" -> "audio/mp4"
                    "aac" -> "audio/aac"
                    "ogg" -> "audio/ogg"
                    "wav" -> "audio/wav"
                    "flac" -> "audio/flac"
                    "png" -> "image/png"
                    "webp" -> "image/webp"
                    "apk" -> "application/vnd.android.package-archive"
                    else -> if (target == R2UploadTarget.VIDEO) "video/mp4" else "image/jpeg"
                }
            }
        }
        return UriFileMetadata(
            displayName = safeName,
            sizeBytes = size,
            mimeType = mime
        )
    }

    companion object {
        private const val TAG = "R2UploadService"
        private const val ACTION_START_UPLOAD = "com.example.action.START_R2_UPLOAD"
        private const val ACTION_CANCEL_UPLOAD = "com.example.action.CANCEL_R2_UPLOAD"
        private const val EXTRA_URI = "extra_uri"
        private const val EXTRA_TARGET = "extra_target"

        fun createStartIntent(context: Context, uri: Uri, target: R2UploadTarget): Intent {
            return Intent(context, R2UploadService::class.java).apply {
                action = ACTION_START_UPLOAD
                putExtra(EXTRA_URI, uri.toString())
                putExtra(EXTRA_TARGET, target.name)
                data = uri
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }

        fun createCancelIntent(context: Context): Intent {
            return Intent(context, R2UploadService::class.java).apply {
                action = ACTION_CANCEL_UPLOAD
            }
        }
    }
}
