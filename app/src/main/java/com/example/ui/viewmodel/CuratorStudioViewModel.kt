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
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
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
    val streamCheckState: StreamCheckState = StreamCheckState.Idle,
    val r2State: R2StudioState = R2StudioState()
)

class CuratorStudioViewModel(
    appContext: Context,
    private val publishedMovieRepository: PublishedMovieRepository,
    private val publisherId: String
) : ViewModel() {

    private val context = appContext.applicationContext
    private val credentialsStore = R2CredentialsStore(context)

    private val isSaving = MutableStateFlow(false)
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
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            Log.w(TAG, "Studio movies observer fallback", firestoreError ?: error)
            emit(emptyList())
        }

    val uiState: StateFlow<CuratorStudioUiModel> = combine(
        studioMoviesSafeFlow,
        isSaving,
        streamCheckState,
        r2State
    ) { movies, saving, checkState, r2 ->
        CuratorStudioUiModel(
            studioMovies = movies,
            genres = GenreCatalog.allGenres,
            isSaving = saving,
            streamCheckState = checkState,
            r2State = r2
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = CuratorStudioUiModel(r2State = r2State.value)
    )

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
        onUploaded: (publicUrl: String, suggestedTitle: String?) -> Unit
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
            }
            val objectKey = R2Config.sanitizeObjectKey(
                prefix = target.folderPrefix,
                originalFileName = metadata.displayName,
                fallbackExt = fallbackExt
            )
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
                if (target == R2UploadTarget.VIDEO) {
                    streamCheckState.value = StreamCheckState.Verified(
                        summary = "Uploaded to Cloudflare R2 • Direct HTTPS stream ready",
                        supportsByteRanges = true
                    )
                }
                _events.tryEmit("${target.label} uploaded to Cloudflare R2!")
                onUploaded(publicUrl, suggestedTitle)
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
        genreIds: List<Int>,
        vjName: String,
        vjNote: String,
        isPublished: Boolean,
        onSaved: () -> Unit
    ) {
        if (title.isBlank()) {
            _events.tryEmit("Please enter a movie title.")
            return
        }
        val cleanStream = streamUrl.trim()
        val analysis = StreamUrlValidator.analyzeUrl(cleanStream)
        if (analysis.isBlockingError) {
            _events.tryEmit(analysis.message)
            return
        }
        viewModelScope.launch {
            isSaving.value = true
            val result = publishedMovieRepository.saveMovie(
                existingId = existingId,
                publisherId = publisherId,
                title = title,
                overview = overview,
                streamUrl = cleanStream,
                posterUrl = posterUrl,
                backdropUrl = backdropUrl,
                releaseYear = releaseYear,
                runtimeMinutes = runtimeMinutes,
                genreIds = genreIds,
                vjName = vjName,
                vjNote = vjNote,
                tmdbId = 0,
                isPublished = isPublished
            )
            isSaving.value = false
            result.onSuccess {
                streamCheckState.value = StreamCheckState.Idle
                resetR2UploadState()
                _events.tryEmit(
                    if (isPublished) "Published \"$title\" — now live for viewers!"
                    else "Saved \"$title\" as draft"
                )
                onSaved()
            }.onFailure { err ->
                _events.tryEmit(err.localizedMessage ?: "Failed to save movie")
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
        }
        val safeName = name.ifBlank { "${target.folderPrefix}_${System.currentTimeMillis()}.$fallbackExt" }
        val mime = detectedMime.ifBlank {
            when (safeName.substringAfterLast('.', "").lowercase()) {
                "mp4" -> "video/mp4"
                "mkv" -> "video/x-matroska"
                "webm" -> "video/webm"
                "mov" -> "video/quicktime"
                "png" -> "image/png"
                "webp" -> "image/webp"
                else -> if (target == R2UploadTarget.VIDEO) "video/mp4" else "image/jpeg"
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
