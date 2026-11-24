package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.remote.CloudflareR2Client
import com.example.data.remote.R2BucketObject
import com.example.data.remote.R2Config
import com.example.data.remote.R2CredentialsStore
import com.example.data.remote.R2UploadState
import com.example.data.remote.R2UploadTarget
import com.example.data.remote.StreamCheckState
import com.example.data.remote.StreamUrlValidator
import com.example.data.repository.PublishedMovieRepository
import com.example.model.GenreCatalog
import com.example.model.GenreItem
import com.example.model.PublishedMovie
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface PublishingState {
    data object Idle : PublishingState
    data class Publishing(
        val title: String,
        val step: String,
        val progress: Float
    ) : PublishingState
    data class Success(
        val title: String,
        val isPublished: Boolean,
        val message: String
    ) : PublishingState
    data class Error(
        val message: String
    ) : PublishingState
}

data class R2StudioState(
    val config: R2Config? = null,
    val bucketObjects: List<R2BucketObject> = emptyList(),
    val isLoadingBucket: Boolean = false,
    val connectionNotice: String? = null,
    val isConnectionError: Boolean = false,
    val uploadState: R2UploadState = R2UploadState.Idle
) {
    val isConnected: Boolean
        get() = config?.isComplete == true
}

data class CuratorStudioUiModel(
    val studioMovies: List<PublishedMovie> = emptyList(),
    val genres: List<GenreItem> = GenreCatalog.allGenres,
    val isSaving: Boolean = false,
    val publishingState: PublishingState = PublishingState.Idle,
    val streamCheckState: StreamCheckState = StreamCheckState.Idle,
    val r2State: R2StudioState = R2StudioState(),
    val appUpdateInfo: com.example.model.AppUpdateInfo? = null,
    val isPublishingUpdate: Boolean = false
)

data class VideoAutoMeta(
    val runtimeSeconds: Long,
    val posterUrl: String,
    val backdropUrl: String
)

class CuratorStudioViewModel(
    appContext: Context,
    private val publishedMovieRepository: PublishedMovieRepository,
    private val appUpdateRepository: com.example.data.repository.AppUpdateRepository,
    private val publisherId: String
) : ViewModel() {

    private val context = appContext.applicationContext
    private val credentialsStore = R2CredentialsStore(context)

    private val isSaving = MutableStateFlow(false)
    private val isPublishingUpdate = MutableStateFlow(false)
    private val publishingState = MutableStateFlow<PublishingState>(PublishingState.Idle)
    private val streamCheckState = MutableStateFlow<StreamCheckState>(StreamCheckState.Idle)
    private val r2State = MutableStateFlow(
        R2StudioState(config = credentialsStore.loadConfig())
    )
    private var activeUploadJob: Job? = null

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val events: SharedFlow<String> = _events.asSharedFlow()

    private val studioMoviesSafeFlow = publishedMovieRepository.observeStudioMovies(publisherId)
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<com.google.firebase.firestore.FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            Log.w(TAG, "Studio movies observer fallback", firestoreError ?: error)
            emit(emptyList())
        }

    private val baseStateFlow = combine(
        studioMoviesSafeFlow,
        isSaving,
        streamCheckState,
        r2State,
        publishingState
    ) { movies, saving, checkState, r2, pubState ->
        CuratorStudioUiModel(
            studioMovies = movies,
            genres = GenreCatalog.allGenres,
            isSaving = saving,
            publishingState = pubState,
            streamCheckState = checkState,
            r2State = r2
        )
    }

    private val updateFlow = combine(
        appUpdateRepository.observeUpdateInfo(),
        isPublishingUpdate
    ) { upd, pub -> upd to pub }

    val uiState: StateFlow<CuratorStudioUiModel> = combine(
        baseStateFlow,
        updateFlow
    ) { base, updatePair ->
        base.copy(
            appUpdateInfo = updatePair.first,
            isPublishingUpdate = updatePair.second
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = CuratorStudioUiModel(r2State = r2State.value)
    )

    fun publishAppUpdate(
        latestVersionCode: Long,
        latestVersionName: String,
        updateUrl: String,
        changelog: String,
        isMandatory: Boolean,
        onComplete: () -> Unit
    ) {
        if (updateUrl.isBlank()) {
            _events.tryEmit("Please enter an update download link (e.g. Cloudflare R2 link or Amazon Appstore).")
            return
        }
        viewModelScope.launch {
            isPublishingUpdate.value = true
            appUpdateRepository.publishUpdate(
                latestVersionCode = latestVersionCode,
                latestVersionName = latestVersionName,
                updateUrl = updateUrl,
                changelog = changelog,
                isMandatory = isMandatory
            ).onSuccess {
                isPublishingUpdate.value = false
                _events.tryEmit("App update v$latestVersionName published to all users!")
                onComplete()
            }.onFailure { err ->
                isPublishingUpdate.value = false
                _events.tryEmit("Failed to publish app update: ${err.localizedMessage}")
            }
        }
    }

    fun dismissPublishingState() {
        publishingState.value = PublishingState.Idle
    }

    fun saveAndTestR2Config(
        rawConfig: R2Config,
        onConnected: () -> Unit
    ) {
        val clean = R2Config(
            accountIdOrEndpoint = rawConfig.accountIdOrEndpoint.trim(),
            bucketName = rawConfig.normalizedBucketName,
            accessKeyId = rawConfig.accessKeyId.trim(),
            secretAccessKey = rawConfig.secretAccessKey.trim(),
            publicBaseUrl = rawConfig.normalizedPublicBaseUrl
        )
        if (!clean.isComplete) {
            r2State.update {
                it.copy(
                    connectionNotice = "Fill Account ID (or S3 URL), Bucket Name, Access Key, Secret Key, and https:// Public URL.",
                    isConnectionError = true
                )
            }
            return
        }

        viewModelScope.launch {
            r2State.update {
                it.copy(
                    isLoadingBucket = true,
                    connectionNotice = null,
                    isConnectionError = false
                )
            }
            val result = CloudflareR2Client.listObjects(clean)
            result.onSuccess { objects ->
                credentialsStore.saveConfig(clean)
                r2State.update {
                    it.copy(
                        config = clean,
                        bucketObjects = objects,
                        isLoadingBucket = false,
                        connectionNotice = "Connected! Found ${objects.size} file(s) in ${clean.normalizedBucketName}.",
                        isConnectionError = false
                    )
                }
                _events.tryEmit("Cloudflare R2 connected (${clean.normalizedBucketName})")
                onConnected()
            }.onFailure { err ->
                r2State.update {
                    it.copy(
                        isLoadingBucket = false,
                        connectionNotice = err.localizedMessage ?: "Failed to connect to R2 bucket.",
                        isConnectionError = true
                    )
                }
            }
        }
    }

    fun disconnectR2() {
        activeUploadJob?.cancel()
        credentialsStore.clearConfig()
        r2State.value = R2StudioState()
        _events.tryEmit("Removed saved R2 credentials from this device.")
    }

    fun refreshR2Bucket() {
        val config = r2State.value.config ?: return
        if (!config.isComplete) return
        viewModelScope.launch {
            r2State.update {
                it.copy(isLoadingBucket = true, connectionNotice = null, isConnectionError = false)
            }
            CloudflareR2Client.listObjects(config)
                .onSuccess { objects ->
                    r2State.update {
                        it.copy(
                            bucketObjects = objects,
                            isLoadingBucket = false,
                            connectionNotice = null,
                            isConnectionError = false
                        )
                    }
                }
                .onFailure { err ->
                    val msg = err.localizedMessage ?: "Unable to list R2 bucket files."
                    r2State.update {
                        it.copy(
                            isLoadingBucket = false,
                            connectionNotice = msg,
                            isConnectionError = true
                        )
                    }
                    _events.tryEmit(msg)
                }
        }
    }

    fun uploadFileToR2(
        uri: Uri,
        target: R2UploadTarget,
        onUploaded: (publicUrl: String, suggestedTitle: String?, posterUrl: String?, backdropUrl: String?, runtimeSeconds: Long) -> Unit
    ) {
        val config = r2State.value.config
        if (config == null || !config.isComplete) {
            _events.tryEmit("Connect your Cloudflare R2 bucket first.")
            return
        }

        activeUploadJob?.cancel()
        activeUploadJob = viewModelScope.launch {
            val metadata = withContext(Dispatchers.IO) { resolveUriMetadata(uri, target) }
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
                R2Config.suggestTitleFromFileName(metadata.displayName).takeIf { it.isNotBlank() }
            } else {
                null
            }

            r2State.update {
                it.copy(
                    uploadState = R2UploadState.Preparing(
                        fileName = metadata.displayName,
                        target = target
                    )
                )
            }

            val uploadResult = CloudflareR2Client.uploadStream(
                config = config,
                objectKey = objectKey,
                contentType = metadata.mimeType,
                totalBytes = metadata.sizeBytes,
                openInputStream = { context.contentResolver.openInputStream(uri) },
                onProgress = { uploaded, total, part, totalParts ->
                    r2State.update {
                        it.copy(
                            uploadState = R2UploadState.Uploading(
                                fileName = metadata.displayName,
                                target = target,
                                uploadedBytes = uploaded,
                                totalBytes = total,
                                partNumber = part,
                                totalParts = totalParts
                            )
                        )
                    }
                }
            )

            uploadResult.onSuccess { publicUrl ->
                r2State.update {
                    it.copy(
                        uploadState = R2UploadState.Completed(
                            publicUrl = publicUrl,
                            target = target,
                            fileName = metadata.displayName
                        )
                    )
                }

                var autoPoster: String? = null
                var autoBackdrop: String? = null
                var autoRuntimeSecs = 0L

                if (target == R2UploadTarget.VIDEO) {
                    streamCheckState.value = StreamCheckState.Verified(
                        summary = "Uploaded to Cloudflare R2 • Direct HTTPS stream ready",
                        supportsByteRanges = true
                    )
                    val baseName = metadata.displayName.substringBeforeLast('.')
                    val autoMeta = extractAndUploadVideoMeta(config, uri, baseName)
                    autoPoster = autoMeta.posterUrl.takeIf { it.isNotBlank() }
                    autoBackdrop = autoMeta.backdropUrl.takeIf { it.isNotBlank() }
                    autoRuntimeSecs = autoMeta.runtimeSeconds
                }

                _events.tryEmit("${target.label} uploaded to Cloudflare R2!")
                onUploaded(publicUrl, suggestedTitle, autoPoster, autoBackdrop, autoRuntimeSecs)
                refreshR2Bucket()
            }.onFailure { err ->
                val reason = err.localizedMessage ?: "Upload failed. Check your network and R2 API token."
                r2State.update {
                    it.copy(uploadState = R2UploadState.Failed(reason = reason, target = target))
                }
                _events.tryEmit(reason)
            }
        }
    }

    private suspend fun extractAndUploadVideoMeta(
        config: R2Config,
        videoUri: Uri,
        baseName: String
    ): VideoAutoMeta = withContext(Dispatchers.IO) {
        var runtimeSecs = 0L
        var poster = ""
        var backdrop = ""
        val retriever = android.media.MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, videoUri)
            val durationMs = retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            runtimeSecs = durationMs / 1000L

            // Poster frame at 2 seconds
            val posterBmp = retriever.getFrameAtTime(2_000_000L, android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            if (posterBmp != null) {
                val bytes = java.io.ByteArrayOutputStream().use { out ->
                    posterBmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, out)
                    out.toByteArray()
                }
                val key = R2Config.sanitizeObjectKey("posters", "${baseName}_poster", "jpg")
                val res = CloudflareR2Client.uploadStream(config, key, "image/jpeg", bytes.size.toLong(), { java.io.ByteArrayInputStream(bytes) }, { _, _, _, _ -> })
                res.onSuccess { poster = it }
            }

            // Backdrop frame at 30% duration
            val backdropTimeUs = (durationMs * 1000L * 3) / 10
            val backdropBmp = retriever.getFrameAtTime(backdropTimeUs, android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            if (backdropBmp != null) {
                val bytes = java.io.ByteArrayOutputStream().use { out ->
                    backdropBmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, out)
                    out.toByteArray()
                }
                val key = R2Config.sanitizeObjectKey("backdrops", "${baseName}_backdrop", "jpg")
                val res = CloudflareR2Client.uploadStream(config, key, "image/jpeg", bytes.size.toLong(), { java.io.ByteArrayInputStream(bytes) }, { _, _, _, _ -> })
                res.onSuccess { backdrop = it }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed extracting video meta", e)
        } finally {
            runCatching { retriever.release() }
        }
        VideoAutoMeta(runtimeSecs, poster, backdrop)
    }

    fun cancelR2Upload() {
        activeUploadJob?.cancel()
        activeUploadJob = null
        r2State.update { it.copy(uploadState = R2UploadState.Idle) }
        _events.tryEmit("Upload cancelled.")
    }

    fun resetR2UploadState() {
        if (r2State.value.uploadState !is R2UploadState.Uploading &&
            r2State.value.uploadState !is R2UploadState.Preparing
        ) {
            r2State.update { it.copy(uploadState = R2UploadState.Idle) }
        }
    }

    fun verifyStreamUrl(url: String) {
        if (url.isBlank()) {
            streamCheckState.value = StreamCheckState.Failed("Enter a stream URL first.")
            return
        }
        viewModelScope.launch {
            streamCheckState.value = StreamCheckState.Checking
            streamCheckState.value = StreamUrlValidator.verifyRemoteStream(url)
        }
    }

    fun resetStreamCheck() {
        streamCheckState.value = StreamCheckState.Idle
    }

    fun saveMovie(
        existingId: String?,
        title: String,
        overview: String,
        streamUrl: String,
        posterUrl: String,
        backdropUrl: String,
        releaseYear: String,
        runtimeMinutes: Int,
        runtimeSeconds: Long,
        genreIds: List<Int>,
        vjName: String,
        vjNote: String,
        isPublished: Boolean,
        isSeries: Boolean,
        seasonNumber: Int,
        episodeNumber: Int,
        episodeTitle: String,
        onSaved: () -> Unit
    ) {
        val cleanTitle = title.trim()
        if (cleanTitle.isBlank()) {
            val msg = "Please enter a movie title."
            publishingState.value = PublishingState.Error(msg)
            _events.tryEmit(msg)
            return
        }
        val rawStream = streamUrl.trim()
        val cleanStream = when {
            rawStream.startsWith("http://") -> rawStream.replace("http://", "https://")
            !rawStream.startsWith("https://") && rawStream.isNotBlank() -> "https://$rawStream"
            else -> rawStream
        }
        if (cleanStream.isBlank()) {
            val msg = "Please provide a valid stream URL (.mp4)."
            publishingState.value = PublishingState.Error(msg)
            _events.tryEmit(msg)
            return
        }
        val analysis = StreamUrlValidator.analyzeUrl(cleanStream)
        if (analysis.isBlockingError) {
            publishingState.value = PublishingState.Error(analysis.message)
            _events.tryEmit(analysis.message)
            return
        }

        val authUser = Firebase.auth.currentUser
        val effectivePublisherId = authUser?.uid ?: publisherId.ifBlank { "curator_admin" }

        viewModelScope.launch {
            isSaving.value = true
            publishingState.value = PublishingState.Publishing(
                title = cleanTitle,
                step = "Validating stream and preparing movie...",
                progress = 0.20f
            )
            delay(200L)

            publishingState.value = PublishingState.Publishing(
                title = cleanTitle,
                step = "Writing movie to SilverScreen cloud database...",
                progress = 0.55f
            )

            val effectiveSeconds = if (runtimeSeconds > 0L) runtimeSeconds else (runtimeMinutes * 60L)
            val effectiveMinutes = if (runtimeMinutes > 0) runtimeMinutes else ((effectiveSeconds + 59L) / 60L).toInt()

            val result = publishedMovieRepository.saveMovie(
                existingId = existingId,
                publisherId = effectivePublisherId,
                title = cleanTitle,
                overview = overview,
                streamUrl = cleanStream,
                posterUrl = posterUrl,
                backdropUrl = backdropUrl,
                releaseYear = releaseYear,
                runtimeMinutes = effectiveMinutes,
                runtimeSeconds = effectiveSeconds,
                genreIds = genreIds,
                vjName = vjName,
                vjNote = vjNote,
                tmdbId = 0,
                isPublished = isPublished,
                isSeries = isSeries,
                seasonNumber = seasonNumber,
                episodeNumber = episodeNumber,
                episodeTitle = episodeTitle
            )

            isSaving.value = false
            result.onSuccess {
                publishingState.value = PublishingState.Publishing(
                    title = cleanTitle,
                    step = if (isPublished) "Live! Ready for users to watch..." else "Draft saved successfully...",
                    progress = 1.0f
                )
                delay(300L)
                streamCheckState.value = StreamCheckState.Idle
                resetR2UploadState()
                val successMsg = if (isPublished) "Published \"$cleanTitle\" — ready for viewers to watch!"
                else "Saved \"$cleanTitle\" as draft"
                publishingState.value = PublishingState.Success(cleanTitle, isPublished, successMsg)
                _events.tryEmit(successMsg)
                delay(950L)
                onSaved()
                delay(500L)
                publishingState.value = PublishingState.Idle
            }.onFailure { err ->
                val errorMsg = err.localizedMessage ?: "Failed to save movie to database."
                publishingState.value = PublishingState.Error(errorMsg)
                _events.tryEmit(errorMsg)
            }
        }
    }

    fun togglePublished(movie: PublishedMovie) {
        viewModelScope.launch {
            val next = !movie.isPublished
            publishedMovieRepository.togglePublished(movie.id, next)
                .onSuccess {
                    _events.tryEmit(
                        if (next) "${movie.title} is now Live for viewers"
                        else "${movie.title} moved to Drafts"
                    )
                }
                .onFailure { err ->
                    _events.tryEmit(err.localizedMessage ?: "Failed to update visibility")
                }
        }
    }

    fun deleteMovie(movie: PublishedMovie) {
        viewModelScope.launch {
            publishedMovieRepository.deleteMovie(movie.id)
                .onSuccess { _events.tryEmit("Deleted ${movie.title}") }
                .onFailure { err -> _events.tryEmit(err.localizedMessage ?: "Failed to delete movie") }
        }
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
            context.contentResolver.query(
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
        val detectedMime = context.contentResolver.getType(uri).orEmpty()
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

    private companion object {
        const val TAG = "CuratorStudioVM"
    }
}
