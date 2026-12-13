package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.remote.CloudflareR2Client
import com.example.data.remote.CompletedVideoUploadDraft
import com.example.data.remote.R2BucketObject
import com.example.data.remote.R2Config
import com.example.data.remote.R2CredentialsStore
import com.example.data.remote.R2UploadCoordinator
import com.example.data.remote.R2UploadState
import com.example.data.remote.R2UploadTarget
import com.example.data.remote.StreamCheckState
import com.example.data.remote.StreamUrlValidator
import com.example.data.repository.LiveMatchChannelRepository
import com.example.data.repository.PublishedMovieRepository
import com.example.model.GenreCatalog
import com.example.model.GenreItem
import com.example.model.LiveMatchChannel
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
    val uploadState: R2UploadState = R2UploadState.Idle,
    val pendingVideoDraft: CompletedVideoUploadDraft? = null
) {
    val isConnected: Boolean
        get() = config?.isComplete == true
}

data class CuratorStudioUiModel(
    val studioMovies: List<PublishedMovie> = emptyList(),
    val liveChannels: List<LiveMatchChannel> = emptyList(),
    val genres: List<GenreItem> = GenreCatalog.allGenres,
    val isSaving: Boolean = false,
    val publishingState: PublishingState = PublishingState.Idle,
    val streamCheckState: StreamCheckState = StreamCheckState.Idle,
    val r2State: R2StudioState = R2StudioState(),
    val appUpdateInfo: com.example.model.AppUpdateInfo? = null,
    val isPublishingUpdate: Boolean = false,
    val viewCountsByMovieId: Map<String, Long> = emptyMap()
)

class CuratorStudioViewModel(
    appContext: Context,
    private val publishedMovieRepository: PublishedMovieRepository,
    private val liveMatchChannelRepository: LiveMatchChannelRepository,
    private val appUpdateRepository: com.example.data.repository.AppUpdateRepository,
    private val publisherId: String,
    private val movieStatsRepository: com.example.data.repository.MovieStatsRepository = com.example.data.repository.MovieStatsRepository(null)
) : ViewModel() {

    private val context = appContext.applicationContext
    private val credentialsStore = R2CredentialsStore(context)

    private val isSaving = MutableStateFlow(false)
    private val isPublishingUpdate = MutableStateFlow(false)
    private val publishingState = MutableStateFlow<PublishingState>(PublishingState.Idle)
    private val streamCheckState = MutableStateFlow<StreamCheckState>(StreamCheckState.Idle)
    private val r2BaseState = MutableStateFlow(
        R2StudioState(config = credentialsStore.loadConfig())
    )
    private var activeEditorCallback: ((String, String?, String?, String?, Long) -> Unit)? = null
    private var activeAssetTarget: R2UploadTarget? = null

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val events: SharedFlow<String> = _events.asSharedFlow()

    init {
        R2UploadCoordinator.hydratePendingDraft(context)

        viewModelScope.launch {
            R2UploadCoordinator.events.collect { msg ->
                _events.tryEmit(msg)
            }
        }

        viewModelScope.launch {
            R2UploadCoordinator.pendingVideoDraft.collect { draft ->
                if (draft != null && activeAssetTarget == R2UploadTarget.VIDEO) {
                    streamCheckState.value = StreamCheckState.Verified(
                        summary = "Uploaded to Cloudflare R2 • Direct HTTPS stream ready",
                        supportsByteRanges = true
                    )
                    activeEditorCallback?.invoke(
                        draft.publicUrl,
                        draft.suggestedTitle.takeIf { it.isNotBlank() },
                        draft.posterUrl.takeIf { it.isNotBlank() },
                        draft.backdropUrl.takeIf { it.isNotBlank() },
                        draft.runtimeSeconds
                    )
                    activeAssetTarget = null
                    activeEditorCallback = null
                    refreshR2Bucket()
                }
            }
        }

        viewModelScope.launch {
            R2UploadCoordinator.completedAssets.collect { asset ->
                if (activeAssetTarget == asset.target) {
                    activeEditorCallback?.invoke(asset.publicUrl, null, null, null, 0L)
                    activeAssetTarget = null
                    activeEditorCallback = null
                }
                refreshR2Bucket()
            }
        }
    }

    private val r2State: StateFlow<R2StudioState> = combine(
        r2BaseState,
        R2UploadCoordinator.uploadState,
        R2UploadCoordinator.pendingVideoDraft
    ) { base, uploadState, pendingDraft ->
        base.copy(
            uploadState = uploadState,
            pendingVideoDraft = pendingDraft
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = r2BaseState.value
    )

    private val studioMoviesSafeFlow = publishedMovieRepository.observeStudioMovies(publisherId)
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<com.google.firebase.firestore.FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            Log.w(TAG, "Studio movies observer fallback", firestoreError ?: error)
            emit(emptyList())
        }

    private val liveChannelsSafeFlow = liveMatchChannelRepository.observeCuratorChannels(publisherId)
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<com.google.firebase.firestore.FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            Log.w(TAG, "Studio live channels observer fallback", firestoreError ?: error)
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

    private val updateInfoSafeFlow = appUpdateRepository.observeUpdateInfo()
        .catch { error ->
            if (error is CancellationException) throw error
            Log.w(TAG, "Update info observer fallback", error)
            emit(null)
        }

    private val viewCountsSafeFlow = movieStatsRepository.observeAllViewCounts()
        .catch { error ->
            if (error is CancellationException) throw error
            emit(emptyMap())
        }

    private val updateFlow = combine(
        updateInfoSafeFlow,
        isPublishingUpdate,
        liveChannelsSafeFlow,
        viewCountsSafeFlow
    ) { upd, pub, channels, viewCounts -> Pair(Triple(upd, pub, channels), viewCounts) }

    val uiState: StateFlow<CuratorStudioUiModel> = combine(
        baseStateFlow,
        updateFlow
    ) { base, (updateTriple, viewCounts) ->
        base.copy(
            appUpdateInfo = updateTriple.first,
            isPublishingUpdate = updateTriple.second,
            liveChannels = updateTriple.third,
            viewCountsByMovieId = viewCounts
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = CuratorStudioUiModel(r2State = r2BaseState.value)
    )

    fun publishAppUpdate(
        latestVersionCode: Long,
        latestVersionName: String,
        updateUrl: String,
        changelog: String,
        isMandatory: Boolean,
        apkSha256: String = "",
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
                isMandatory = isMandatory,
                apkSha256 = apkSha256
            ).onSuccess {
                isPublishingUpdate.value = false
                _events.tryEmit("App update v$latestVersionName published cleanly!")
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
            r2BaseState.update {
                it.copy(
                    connectionNotice = "Fill Account ID (or S3 URL), Bucket Name, Access Key, Secret Key, and https:// Public URL.",
                    isConnectionError = true
                )
            }
            return
        }

        viewModelScope.launch {
            r2BaseState.update {
                it.copy(
                    isLoadingBucket = true,
                    connectionNotice = null,
                    isConnectionError = false
                )
            }
            val result = CloudflareR2Client.listObjects(clean)
            result.onSuccess { objects ->
                credentialsStore.saveConfig(clean)
                r2BaseState.update {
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
                r2BaseState.update {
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
        R2UploadCoordinator.cancelUpload(context)
        credentialsStore.clearConfig()
        r2BaseState.value = R2StudioState()
        _events.tryEmit("Removed saved R2 credentials from this device.")
    }

    fun refreshR2Bucket() {
        val config = r2BaseState.value.config ?: return
        if (!config.isComplete) return
        viewModelScope.launch {
            r2BaseState.update {
                it.copy(isLoadingBucket = true, connectionNotice = null, isConnectionError = false)
            }
            CloudflareR2Client.listObjects(config)
                .onSuccess { objects ->
                    r2BaseState.update {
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
                    r2BaseState.update {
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
        val config = r2BaseState.value.config
        if (config == null || !config.isComplete) {
            _events.tryEmit("Connect your Cloudflare R2 bucket first.")
            return
        }

        activeAssetTarget = target
        activeEditorCallback = onUploaded
        R2UploadCoordinator.startUpload(context, uri, target)
    }

    fun cancelR2Upload() {
        activeAssetTarget = null
        activeEditorCallback = null
        R2UploadCoordinator.cancelUpload(context)
    }

    fun resetR2UploadState() {
        R2UploadCoordinator.resetStateIfIdle()
    }

    fun dismissPendingVideoDraft() {
        R2UploadCoordinator.clearPendingVideoDraft(context)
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
                R2UploadCoordinator.clearPendingVideoDraft(context)
                val successMsg = if (isPublished) "Published \"$cleanTitle\" — viewers are notified to watch & download!"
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

    fun saveLiveMatchChannel(
        existingId: String?,
        matchTitle: String,
        competition: String,
        homeTeam: String,
        awayTeam: String,
        streamUrl: String,
        qualityLabel: String,
        kickoffInfo: String,
        liveNow: Boolean,
        active: Boolean,
        onSaved: () -> Unit
    ) {
        val cleanTitle = matchTitle.trim()
        if (cleanTitle.isBlank()) {
            _events.tryEmit("Enter a match title (e.g. Arsenal vs Chelsea).")
            return
        }
        val cleanCompetition = competition.trim().ifBlank { "Football Live" }
        val authUser = Firebase.auth.currentUser
        val effectivePublisherId = authUser?.uid ?: publisherId.ifBlank { "curator_admin" }

        viewModelScope.launch {
            isSaving.value = true
            liveMatchChannelRepository.saveChannel(
                existingId = existingId,
                publisherId = effectivePublisherId,
                matchTitle = cleanTitle,
                competition = cleanCompetition,
                homeTeam = homeTeam,
                awayTeam = awayTeam,
                streamUrl = streamUrl,
                qualityLabel = qualityLabel,
                kickoffInfo = kickoffInfo,
                liveNow = liveNow,
                active = active
            ).onSuccess {
                isSaving.value = false
                _events.tryEmit(
                    if (active) "Live channel \"$cleanTitle\" is now visible in Football Hub!"
                    else "Saved live channel \"$cleanTitle\" (hidden)."
                )
                onSaved()
            }.onFailure { err ->
                isSaving.value = false
                _events.tryEmit(err.localizedMessage ?: "Failed to save live channel.")
            }
        }
    }

    fun toggleLiveChannelActive(channel: LiveMatchChannel) {
        viewModelScope.launch {
            val next = !channel.active
            liveMatchChannelRepository.toggleActive(channel.id, next)
                .onSuccess {
                    _events.tryEmit(
                        if (next) "\"${channel.matchTitle}\" is now live in Football Hub"
                        else "\"${channel.matchTitle}\" hidden from Football Hub"
                    )
                }
                .onFailure { err ->
                    _events.tryEmit(err.localizedMessage ?: "Failed to update channel status.")
                }
        }
    }

    fun deleteLiveChannel(channel: LiveMatchChannel) {
        viewModelScope.launch {
            liveMatchChannelRepository.deleteChannel(channel.id)
                .onSuccess { _events.tryEmit("Removed channel \"${channel.matchTitle}\"") }
                .onFailure { err -> _events.tryEmit(err.localizedMessage ?: "Failed to remove channel.") }
        }
    }

    private companion object {
        const val TAG = "CuratorStudioVM"
    }
}
