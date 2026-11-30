package com.example.data.remote

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicBoolean

data class CompletedVideoUploadDraft(
    val publicUrl: String,
    val suggestedTitle: String,
    val posterUrl: String,
    val backdropUrl: String,
    val runtimeSeconds: Long,
    val fileName: String,
    val completedAtMillis: Long
)

data class CompletedMediaUpload(
    val publicUrl: String,
    val target: R2UploadTarget,
    val fileName: String,
    val completedAtMillis: Long
)

object R2UploadCoordinator {

    private const val TAG = "R2UploadCoordinator"
    private const val PREFS_NAME = "silverscreen_upload_drafts"
    private const val KEY_VIDEO_URL = "video_public_url"
    private const val KEY_VIDEO_TITLE = "video_suggested_title"
    private const val KEY_VIDEO_POSTER = "video_poster_url"
    private const val KEY_VIDEO_BACKDROP = "video_backdrop_url"
    private const val KEY_VIDEO_RUNTIME = "video_runtime_seconds"
    private const val KEY_VIDEO_FILE = "video_file_name"
    private const val KEY_VIDEO_TIME = "video_completed_at"

    private val isServiceActive = AtomicBoolean(false)
    private val pendingCancelRequested = AtomicBoolean(false)

    private val _uploadState = MutableStateFlow<R2UploadState>(R2UploadState.Idle)
    val uploadState: StateFlow<R2UploadState> = _uploadState.asStateFlow()

    private val _pendingVideoDraft = MutableStateFlow<CompletedVideoUploadDraft?>(null)
    val pendingVideoDraft: StateFlow<CompletedVideoUploadDraft?> = _pendingVideoDraft.asStateFlow()

    private val _completedAssets = MutableSharedFlow<CompletedMediaUpload>(extraBufferCapacity = 8)
    val completedAssets: SharedFlow<CompletedMediaUpload> = _completedAssets.asSharedFlow()

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val events: SharedFlow<String> = _events.asSharedFlow()

    fun hydratePendingDraft(context: Context) {
        if (_pendingVideoDraft.value != null) return
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val url = prefs.getString(KEY_VIDEO_URL, null).orEmpty()
        if (url.isBlank()) return
        _pendingVideoDraft.value = CompletedVideoUploadDraft(
            publicUrl = url,
            suggestedTitle = prefs.getString(KEY_VIDEO_TITLE, "").orEmpty(),
            posterUrl = prefs.getString(KEY_VIDEO_POSTER, "").orEmpty(),
            backdropUrl = prefs.getString(KEY_VIDEO_BACKDROP, "").orEmpty(),
            runtimeSeconds = prefs.getLong(KEY_VIDEO_RUNTIME, 0L),
            fileName = prefs.getString(KEY_VIDEO_FILE, "").orEmpty(),
            completedAtMillis = prefs.getLong(KEY_VIDEO_TIME, 0L)
        )
    }

    fun startUpload(context: Context, uri: Uri, target: R2UploadTarget) {
        val appContext = context.applicationContext
        pendingCancelRequested.set(false)
        runCatching {
            appContext.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }
        val intent = R2UploadService.createStartIntent(appContext, uri, target)
        runCatching {
            ContextCompat.startForegroundService(appContext, intent)
        }.onFailure { err ->
            Log.w(TAG, "Unable to start R2UploadService", err)
            isServiceActive.set(false)
            val msg = "Unable to start background upload. Please keep SilverScreen open and try again."
            _uploadState.value = R2UploadState.Failed(reason = msg, target = target)
            _events.tryEmit(msg)
        }
    }

    fun cancelUpload(context: Context) {
        val appContext = context.applicationContext
        pendingCancelRequested.set(true)
        if (!isServiceActive.get()) {
            pendingCancelRequested.set(false)
            if (_uploadState.value is R2UploadState.Preparing || _uploadState.value is R2UploadState.Uploading) {
                _uploadState.value = R2UploadState.Idle
                _events.tryEmit("Upload cancelled.")
            }
            return
        }
        runCatching {
            appContext.startService(R2UploadService.createCancelIntent(appContext))
        }.onFailure { err ->
            Log.w(TAG, "Unable to send cancel intent to R2UploadService", err)
            isServiceActive.set(false)
            _uploadState.value = R2UploadState.Idle
            _events.tryEmit("Upload cancelled.")
        }
    }

    internal fun markServiceActive(active: Boolean) {
        isServiceActive.set(active)
        if (!active) {
            pendingCancelRequested.set(false)
        }
    }

    internal fun consumePendingCancel(): Boolean = pendingCancelRequested.getAndSet(false)

    internal fun resetTrackingForTests() {
        isServiceActive.set(false)
        pendingCancelRequested.set(false)
        _uploadState.value = R2UploadState.Idle
    }

    internal fun updateState(state: R2UploadState) {
        _uploadState.value = state
    }

    fun resetStateIfIdle() {
        val current = _uploadState.value
        if (current !is R2UploadState.Preparing && current !is R2UploadState.Uploading) {
            _uploadState.value = R2UploadState.Idle
        }
    }

    internal fun saveCompletedVideoDraft(context: Context, draft: CompletedVideoUploadDraft) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putString(KEY_VIDEO_URL, draft.publicUrl)
            .putString(KEY_VIDEO_TITLE, draft.suggestedTitle)
            .putString(KEY_VIDEO_POSTER, draft.posterUrl)
            .putString(KEY_VIDEO_BACKDROP, draft.backdropUrl)
            .putLong(KEY_VIDEO_RUNTIME, draft.runtimeSeconds)
            .putString(KEY_VIDEO_FILE, draft.fileName)
            .putLong(KEY_VIDEO_TIME, draft.completedAtMillis)
            .apply()
        _pendingVideoDraft.value = draft
    }

    fun clearPendingVideoDraft(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().clear().apply()
        _pendingVideoDraft.value = null
    }

    internal fun emitCompletedAsset(asset: CompletedMediaUpload) {
        _completedAssets.tryEmit(asset)
    }

    internal fun emitEvent(message: String) {
        _events.tryEmit(message)
    }
}
