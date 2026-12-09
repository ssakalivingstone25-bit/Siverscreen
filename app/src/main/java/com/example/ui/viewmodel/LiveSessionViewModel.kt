package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.camera.view.PreviewView
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.remote.CloudflareR2Client
import com.example.data.remote.R2CredentialsStore
import com.example.data.repository.LiveSessionRepository
import com.example.data.repository.WatchPartyRepository
import com.example.model.CameraBoothFilter
import com.example.model.CameraEmojiLens
import com.example.model.FloatingEmojiBurst
import com.example.model.LiveQualityPreset
import com.example.model.LiveSession
import com.example.model.LiveSessionFormat
import com.example.model.LiveSessionParticipant
import com.example.model.LiveSessionStatus
import com.example.model.LocalStudioRecording
import com.example.model.StageRole
import com.example.model.WatchPartyMessage
import com.example.model.WatchPartyReaction
import com.example.player.LiveSessionMediaEngine
import com.example.player.StudioHardwareState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class LiveSessionsLobbyUiState(
    val selectedFormatFilter: LiveSessionFormat? = null,
    val liveNowSessions: List<LiveSession> = emptyList(),
    val upcomingSessions: List<LiveSession> = emptyList(),
    val replaySessions: List<LiveSession> = emptyList(),
    val localTakes: List<LocalStudioRecording> = emptyList(),
    val isSignedIn: Boolean = false
)

data class ActiveLiveStageUiState(
    val session: LiveSession? = null,
    val participants: List<LiveSessionParticipant> = emptyList(),
    val currentUserId: String = "",
    val isSignedIn: Boolean = false,
    val isHost: Boolean = false,
    val isCoHost: Boolean = false,
    val canBroadcastOnStage: Boolean = false,
    val selfParticipant: LiveSessionParticipant? = null,
    val isMuted: Boolean = true,
    val isCameraOn: Boolean = false,
    val handRaised: Boolean = false,
    val hardwareState: StudioHardwareState = StudioHardwareState(),
    val loungeMessages: List<WatchPartyMessage> = emptyList(),
    val isSendingMessage: Boolean = false,
    val localTakes: List<LocalStudioRecording> = emptyList(),
    val floatingBursts: List<FloatingEmojiBurst> = emptyList(),
    val uploadingTakeId: String? = null,
    val replayUploadProgress: Int = 0
)

@OptIn(ExperimentalCoroutinesApi::class)
class LiveSessionViewModel(
    appContext: Context,
    private val liveSessionRepository: LiveSessionRepository,
    private val watchPartyRepository: WatchPartyRepository,
    private val currentUserId: String,
    private val currentUserName: String,
    private val currentUserPhotoUrl: String
) : ViewModel() {

    private val appCtx = appContext.applicationContext
    private val r2CredentialsStore = R2CredentialsStore(appCtx)
    val mediaEngine = LiveSessionMediaEngine(appCtx)
    private val isSignedIn = currentUserId.isNotBlank()

    private val selectedFormatFilter = MutableStateFlow<LiveSessionFormat?>(null)
    private val activeSessionId = MutableStateFlow<String?>(null)
    private val isRoomMinimized = MutableStateFlow(false)
    private val localMuted = MutableStateFlow(true)
    private val localCameraOn = MutableStateFlow(false)
    private val localHandRaised = MutableStateFlow(false)
    private val isSendingChat = MutableStateFlow(false)
    private val _isCreatingSession = MutableStateFlow(false)
    private val _createSessionError = MutableStateFlow<String?>(null)
    private val floatingBurstsFlow = MutableStateFlow<List<FloatingEmojiBurst>>(emptyList())
    private val uploadingTakeIdFlow = MutableStateFlow<String?>(null)
    private val replayUploadProgressFlow = MutableStateFlow(0)
    private var burstSeq = 0L

    val isCreatingSession: StateFlow<Boolean> = _isCreatingSession
    val createSessionError: StateFlow<String?> = _createSessionError

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val events: SharedFlow<String> = _events.asSharedFlow()

    init {
        viewModelScope.launch {
            mediaEngine.refreshLocalRecordings()
        }
    }

    val lobbyState: StateFlow<LiveSessionsLobbyUiState> = combine(
        liveSessionRepository.observePublicSessions(),
        liveSessionRepository.observeHostSessions(currentUserId),
        selectedFormatFilter,
        mediaEngine.localRecordings
    ) { publicSessions, hostSessions, filter, localTakes ->
        val merged = (publicSessions + hostSessions).distinctBy { it.id }
        val filtered = if (filter == null) merged else merged.filter { it.format == filter }
        LiveSessionsLobbyUiState(
            selectedFormatFilter = filter,
            liveNowSessions = filtered.filter { it.status == LiveSessionStatus.LIVE },
            upcomingSessions = filtered.filter { it.status == LiveSessionStatus.SCHEDULED },
            replaySessions = filtered.filter { it.status == LiveSessionStatus.ENDED },
            localTakes = localTakes,
            isSignedIn = isSignedIn
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = LiveSessionsLobbyUiState(isSignedIn = isSignedIn)
    )

    private val activeSessionFlow = activeSessionId.flatMapLatest { sid ->
        if (sid.isNullOrBlank()) flowOf(null)
        else liveSessionRepository.observeSession(sid)
    }

    private val activeParticipantsFlow = activeSessionId.flatMapLatest { sid ->
        if (sid.isNullOrBlank()) flowOf(emptyList())
        else liveSessionRepository.observeParticipants(sid)
    }

    private data class StageControls(val muted: Boolean, val camOn: Boolean, val hand: Boolean)
    private data class StageChatHw(
        val hw: StudioHardwareState,
        val msgs: List<WatchPartyMessage>,
        val sending: Boolean,
        val bursts: List<FloatingEmojiBurst>
    )

    private val stageControlsFlow = combine(localMuted, localCameraOn, localHandRaised) { m, c, h ->
        StageControls(m, c, h)
    }

    private val activeChatFlow: Flow<List<WatchPartyMessage>> = activeSessionFlow.flatMapLatest { session ->
        if (session == null || !isSignedIn) flowOf(emptyList())
        else watchPartyRepository.observeMessages(session.kibandaChatRoomId, isSignedIn = true)
    }

    private val stageChatHwFlow = combine(
        mediaEngine.hardwareState,
        activeChatFlow,
        isSendingChat,
        floatingBurstsFlow
    ) { hw, msgs, sending, bursts ->
        StageChatHw(hw, msgs, sending, bursts)
    }

    private data class StageUploadStatus(val takeId: String?, val progress: Int)

    private val stageUploadStatusFlow = combine(uploadingTakeIdFlow, replayUploadProgressFlow) { tid, pct ->
        StageUploadStatus(tid, pct)
    }

    val activeStageState: StateFlow<ActiveLiveStageUiState> = combine(
        combine(activeSessionFlow, activeParticipantsFlow) { s, p -> s to p },
        stageControlsFlow,
        stageChatHwFlow,
        mediaEngine.localRecordings,
        stageUploadStatusFlow
    ) { sessionPair, controls, chatHw, takes, uploadStatus ->
        val (session, participants) = sessionPair
        val self = participants.firstOrNull { it.userId == currentUserId }
        val isHost = session != null && session.hostId == currentUserId && isSignedIn
        val isCoHost = self?.role == StageRole.CO_HOST
        val canSpeak = isHost || isCoHost
        ActiveLiveStageUiState(
            session = session,
            participants = participants,
            currentUserId = currentUserId,
            isSignedIn = isSignedIn,
            isHost = isHost,
            isCoHost = isCoHost,
            canBroadcastOnStage = canSpeak,
            selfParticipant = self,
            isMuted = if (canSpeak) controls.muted else (self?.muted ?: true),
            isCameraOn = controls.camOn,
            handRaised = self?.handRaised ?: controls.hand,
            hardwareState = chatHw.hw,
            loungeMessages = chatHw.msgs,
            isSendingMessage = chatHw.sending,
            localTakes = takes,
            floatingBursts = chatHw.bursts,
            uploadingTakeId = uploadStatus.takeId,
            replayUploadProgress = uploadStatus.progress
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = ActiveLiveStageUiState(
            currentUserId = currentUserId,
            isSignedIn = isSignedIn
        )
    )

    val roomMinimized: StateFlow<Boolean> = isRoomMinimized

    fun selectFormatFilter(format: LiveSessionFormat?) {
        selectedFormatFilter.value = format
    }

    fun clearCreateSessionError() {
        _createSessionError.value = null
    }

    fun startAndEnterLiveSession(
        title: String,
        description: String,
        format: LiveSessionFormat,
        qualityPreset: LiveQualityPreset,
        streamUrl: String,
        agendaItems: List<String>,
        isPublic: Boolean,
        enableCameraOnStart: Boolean,
        startScheduled: Boolean,
        onEnteredRoom: (LiveSession) -> Unit
    ) {
        if (!isSignedIn) {
            val msg = "Sign in with Google to host a Live Stage session."
            _createSessionError.value = msg
            _events.tryEmit(msg)
            return
        }
        if (_isCreatingSession.value) return
        _isCreatingSession.value = true
        _createSessionError.value = null

        viewModelScope.launch {
            liveSessionRepository.createAndHostSession(
                hostId = currentUserId,
                hostName = currentUserName.ifBlank { "SilverScreen Host" },
                hostPhotoUrl = currentUserPhotoUrl,
                title = title,
                description = description,
                format = format,
                qualityPreset = qualityPreset,
                streamUrl = streamUrl,
                agendaItems = agendaItems,
                isPublic = isPublic,
                cameraActive = enableCameraOnStart,
                startScheduled = startScheduled
            ).onSuccess { created ->
                _isCreatingSession.value = false
                _createSessionError.value = null
                activeSessionId.value = created.id
                isRoomMinimized.value = false
                localMuted.value = false
                localCameraOn.value = enableCameraOnStart
                localHandRaised.value = false
                if (!enableCameraOnStart) {
                    mediaEngine.startMicMeter(isMuted = false)
                }
                onEnteredRoom(created)
            }.onFailure { err ->
                _isCreatingSession.value = false
                val msg = err.localizedMessage ?: "Could not launch Live Stage."
                _createSessionError.value = msg
                _events.tryEmit(msg)
            }
        }
    }

    fun syncMicMonitor(hasAudioPermission: Boolean) {
        val current = activeStageState.value
        if (current.session == null) return
        if (hasAudioPermission && !current.isMuted && !current.isCameraOn && !current.hardwareState.isVideoRecording) {
            mediaEngine.startMicMeter(isMuted = false)
        } else if (current.isMuted) {
            mediaEngine.stopMicMeter()
        }
    }

    fun selectCaptureMode(mode: com.example.model.CameraBoothCaptureMode) {
        mediaEngine.selectCaptureMode(mode)
    }

    fun enterExistingSession(session: LiveSession, onEnteredRoom: (LiveSession) -> Unit) {
        activeSessionId.value = session.id
        isRoomMinimized.value = false
        val amHost = isSignedIn && session.hostId == currentUserId
        localMuted.value = !amHost
        localCameraOn.value = amHost && session.cameraActive
        localHandRaised.value = false
        if (amHost && !session.cameraActive) {
            mediaEngine.startMicMeter(isMuted = false)
        }
        onEnteredRoom(session)

        if (isSignedIn) {
            viewModelScope.launch {
                liveSessionRepository.joinSessionAsParticipant(
                    session = session,
                    userId = currentUserId,
                    displayName = currentUserName.ifBlank { "SilverScreen Member" },
                    photoUrl = currentUserPhotoUrl
                ).onFailure { err ->
                    _events.tryEmit(err.localizedMessage ?: "Joined room in read-only mode.")
                }
            }
        }
    }

    fun minimizeRoom() {
        isRoomMinimized.value = true
    }

    fun restoreMinimizedRoom(onRestore: (LiveSession) -> Unit) {
        val current = activeStageState.value.session ?: return
        isRoomMinimized.value = false
        onRestore(current)
    }

    fun leaveOrDismissStage(endForEveryone: Boolean = false) {
        val current = activeStageState.value.session
        val amHost = activeStageState.value.isHost
        mediaEngine.stopStudioRecording()
        mediaEngine.stopMicMeter()
        mediaEngine.unbindStudioCamera()

        activeSessionId.value = null
        isRoomMinimized.value = false
        localCameraOn.value = false
        localMuted.value = true
        localHandRaised.value = false

        if (current != null && isSignedIn) {
            viewModelScope.launch {
                if (endForEveryone && amHost) {
                    liveSessionRepository.updateHostStageState(
                        sessionId = current.id,
                        cameraActive = false,
                        isRecording = false,
                        status = LiveSessionStatus.ENDED
                    )
                } else {
                    liveSessionRepository.leaveSession(current, currentUserId)
                }
            }
        }
    }

    fun toggleMute() {
        val current = activeStageState.value
        val nextMuted = !current.isMuted
        localMuted.value = nextMuted
        if (nextMuted) {
            mediaEngine.stopMicMeter()
        } else if (!current.isCameraOn || !current.hardwareState.isVideoRecording) {
            mediaEngine.startMicMeter(isMuted = false)
        }
        val sid = current.session?.id ?: return
        if (!isSignedIn) return
        viewModelScope.launch {
            liveSessionRepository.updateOwnParticipant(
                sessionId = sid,
                userId = currentUserId,
                muted = nextMuted,
                cameraOn = current.isCameraOn,
                handRaised = current.handRaised,
                speaking = !nextMuted && current.canBroadcastOnStage
            )
        }
    }

    fun setCameraEnabled(enabled: Boolean) {
        localCameraOn.value = enabled
        val current = activeStageState.value
        val sid = current.session?.id ?: return
        if (!enabled) {
            mediaEngine.unbindStudioCamera()
            if (!current.isMuted) {
                mediaEngine.startMicMeter(isMuted = false)
            }
        }
        if (!isSignedIn) return
        viewModelScope.launch {
            liveSessionRepository.updateOwnParticipant(
                sessionId = sid,
                userId = currentUserId,
                muted = current.isMuted,
                cameraOn = enabled,
                handRaised = current.handRaised,
                speaking = !current.isMuted && current.canBroadcastOnStage
            )
            if (current.isHost) {
                liveSessionRepository.updateHostStageState(
                    sessionId = sid,
                    cameraActive = enabled
                )
            }
        }
    }

    fun bindCameraPreview(
        lifecycleOwner: LifecycleOwner,
        previewView: PreviewView,
        useFrontCamera: Boolean
    ) {
        val quality = activeStageState.value.session?.qualityPreset ?: LiveQualityPreset.FHD_1080P
        mediaEngine.bindStudioCamera(lifecycleOwner, previewView, useFrontCamera, quality)
    }

    fun flipCamera(lifecycleOwner: LifecycleOwner, previewView: PreviewView) {
        val nextFront = !mediaEngine.hardwareState.value.useFrontCamera
        val quality = activeStageState.value.session?.qualityPreset ?: LiveQualityPreset.FHD_1080P
        mediaEngine.bindStudioCamera(lifecycleOwner, previewView, nextFront, quality)
    }

    fun toggleTorch() {
        mediaEngine.toggleTorch()
    }

    fun selectBoothFilter(filter: CameraBoothFilter) {
        mediaEngine.selectFilter(filter)
    }

    fun setBoothFilterIntensity(intensity: Float) {
        mediaEngine.setFilterIntensity(intensity)
    }

    fun selectBoothEmojiLens(lens: CameraEmojiLens) {
        mediaEngine.selectEmojiLens(lens)
    }

    fun setBoothZoom(zoom: Float) {
        mediaEngine.setLinearZoom(zoom)
    }

    fun triggerEmojiBurst(emoji: String, count: Int = 5) {
        viewModelScope.launch {
            repeat(count.coerceIn(1, 10)) { idx ->
                val lane = ((idx * 0.17f + (System.nanoTime() % 100) / 500f) % 0.72f) + 0.16f
                val burst = FloatingEmojiBurst(
                    id = ++burstSeq,
                    emoji = emoji,
                    laneFraction = lane,
                    createdAtMs = System.currentTimeMillis()
                )
                floatingBurstsFlow.value = (floatingBurstsFlow.value + burst).takeLast(28)
                delay(70L)
            }
            delay(2300L)
            val cutoff = System.currentTimeMillis() - 2100L
            floatingBurstsFlow.value = floatingBurstsFlow.value.filter { it.createdAtMs >= cutoff }
        }
    }

    fun toggleHdRecording() {
        val current = activeStageState.value
        val session = current.session ?: return
        if (mediaEngine.hardwareState.value.isVideoRecording) {
            mediaEngine.stopStudioRecording()
            if (current.isHost && isSignedIn) {
                viewModelScope.launch {
                    liveSessionRepository.updateHostStageState(
                        sessionId = session.id,
                        isRecording = false
                    )
                }
            }
            return
        }

        if (!current.isCameraOn) {
            _events.tryEmit("Turn on Studio Camera first to record a 1080p HD take.")
            return
        }
        val started = mediaEngine.startStudioRecording(
            sessionTitle = session.title,
            qualityPreset = session.qualityPreset
        ) { saved ->
            if (saved != null) {
                _events.tryEmit("Saved ${saved.qualityLabel} take: ${saved.title}")
            }
        }
        if (started && current.isHost && isSignedIn) {
            viewModelScope.launch {
                liveSessionRepository.updateHostStageState(
                    sessionId = session.id,
                    isRecording = true
                )
            }
        }
    }

    fun toggleRaiseHand() {
        val current = activeStageState.value
        val session = current.session ?: return
        if (!isSignedIn) {
            _events.tryEmit("Sign in with Google to raise your hand on stage.")
            return
        }
        val nextHand = !current.handRaised
        localHandRaised.value = nextHand
        viewModelScope.launch {
            liveSessionRepository.updateOwnParticipant(
                sessionId = session.id,
                userId = currentUserId,
                muted = current.isMuted,
                cameraOn = current.isCameraOn,
                handRaised = nextHand,
                speaking = !current.isMuted && current.canBroadcastOnStage
            ).onSuccess {
                _events.tryEmit(
                    if (nextHand) "Hand raised — the host can bring you up to the stage."
                    else "Hand lowered."
                )
            }
        }
    }

    fun promoteToCoHost(target: LiveSessionParticipant) {
        val current = activeStageState.value
        val session = current.session ?: return
        if (!current.isHost) return
        viewModelScope.launch {
            liveSessionRepository.setParticipantRoleAndMic(
                sessionId = session.id,
                targetUserId = target.userId,
                role = StageRole.CO_HOST,
                muted = false,
                handRaised = false
            ).onSuccess {
                _events.tryEmit("${target.displayName} is now a Co-Host on stage.")
            }
        }
    }

    fun moveToAudience(target: LiveSessionParticipant) {
        val current = activeStageState.value
        val session = current.session ?: return
        if (!current.isHost) return
        viewModelScope.launch {
            liveSessionRepository.setParticipantRoleAndMic(
                sessionId = session.id,
                targetUserId = target.userId,
                role = StageRole.LISTENER,
                muted = true,
                handRaised = false
            )
        }
    }

    fun toggleMuteParticipantByHost(target: LiveSessionParticipant) {
        val current = activeStageState.value
        val session = current.session ?: return
        if (!current.isHost) return
        viewModelScope.launch {
            liveSessionRepository.setParticipantRoleAndMic(
                sessionId = session.id,
                targetUserId = target.userId,
                role = target.role,
                muted = !target.muted,
                handRaised = false
            )
        }
    }

    fun selectAgendaChapter(index: Int) {
        val current = activeStageState.value
        val session = current.session ?: return
        if (!current.isHost || session.agendaItems.isEmpty()) return
        val clamped = index.coerceIn(0, session.agendaItems.lastIndex)
        viewModelScope.launch {
            liveSessionRepository.updateHostStageState(
                sessionId = session.id,
                activeAgendaIndex = clamped
            )
        }
    }

    fun goLiveFromScheduled() {
        val current = activeStageState.value
        val session = current.session ?: return
        if (!current.isHost) return
        viewModelScope.launch {
            liveSessionRepository.updateHostStageState(
                sessionId = session.id,
                status = LiveSessionStatus.LIVE
            ).onSuccess {
                _events.tryEmit("You are now ON AIR in HD!")
            }
        }
    }

    fun deleteSession(session: LiveSession) {
        if (!isSignedIn || session.hostId != currentUserId) return
        viewModelScope.launch {
            liveSessionRepository.deleteSession(session.id)
                .onSuccess {
                    if (activeSessionId.value == session.id) {
                        leaveOrDismissStage(endForEveryone = false)
                    }
                    _events.tryEmit("Removed \"${session.title}\"")
                }
                .onFailure { err ->
                    _events.tryEmit(err.localizedMessage ?: "Unable to remove session.")
                }
        }
    }

    fun sendLoungeMessage(text: String, reaction: WatchPartyReaction) {
        val session = activeStageState.value.session ?: return
        if (!isSignedIn) {
            _events.tryEmit("Sign in with Google to chat in the Live Lounge.")
            return
        }
        val firstEmojiMatch = com.example.model.ChatEmojiCatalog.quickBarEmojis
            .firstOrNull { text.contains(it) }
            ?: if (reaction != WatchPartyReaction.CHAT) reaction.emoji else null
        if (firstEmojiMatch != null) {
            triggerEmojiBurst(firstEmojiMatch, count = 4)
        }
        isSendingChat.value = true
        viewModelScope.launch {
            watchPartyRepository.postMessage(
                roomId = session.kibandaChatRoomId,
                userId = currentUserId,
                senderName = currentUserName.ifBlank { "Member" },
                reactionType = reaction,
                text = text
            ).onFailure { err ->
                _events.tryEmit(err.localizedMessage ?: "Unable to send message.")
            }
            isSendingChat.value = false
        }
    }

    fun cheerLoungeMessage(messageId: String) {
        val session = activeStageState.value.session ?: return
        if (!isSignedIn) return
        viewModelScope.launch {
            watchPartyRepository.cheerMessage(session.kibandaChatRoomId, messageId)
        }
    }

    fun refreshLocalTakes() {
        viewModelScope.launch {
            mediaEngine.refreshLocalRecordings()
        }
    }

    fun publishTakeAsCloudReplay(take: LocalStudioRecording) {
        val current = activeStageState.value
        val session = current.session ?: return
        if (!current.isHost || !isSignedIn) {
            _events.tryEmit("Only the session host can publish cloud replays.")
            return
        }
        if (uploadingTakeIdFlow.value != null) {
            _events.tryEmit("A replay upload is already in progress.")
            return
        }
        val r2Config = r2CredentialsStore.loadConfig()
        if (r2Config == null || !r2Config.isComplete) {
            _events.tryEmit("Connect your Cloudflare R2 storage in Curator Studio first to upload cloud replays.")
            return
        }
        val rawUri = take.contentUri.trim()
        if (rawUri.isBlank()) return
        val uri = Uri.parse(rawUri)
        val mimeType = appCtx.contentResolver.getType(uri) ?: "video/mp4"
        val ext = when {
            mimeType.contains("webm", ignoreCase = true) -> "webm"
            mimeType.contains("audio", ignoreCase = true) -> "m4a"
            else -> "mp4"
        }
        var totalBytes = take.sizeBytes.coerceAtLeast(0L)
        if (totalBytes <= 0L) {
            runCatching {
                appCtx.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
                    if (c.moveToFirst()) {
                        val idx = c.getColumnIndex(OpenableColumns.SIZE)
                        if (idx >= 0 && !c.isNull(idx)) totalBytes = c.getLong(idx)
                    }
                }
            }
        }
        val safeTitleSlug = take.title.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').ifBlank { "take" }
        val objectKey = "live-replays/${session.id}_${safeTitleSlug}_${take.id}.$ext"

        uploadingTakeIdFlow.value = take.id
        replayUploadProgressFlow.value = 0

        viewModelScope.launch {
            CloudflareR2Client.uploadStream(
                config = r2Config,
                objectKey = objectKey,
                contentType = mimeType,
                totalBytes = totalBytes,
                openInputStream = { appCtx.contentResolver.openInputStream(uri) },
                onProgress = { uploaded, total, _, _ ->
                    val pct = if (total > 0L) ((uploaded * 100L) / total).toInt().coerceIn(0, 99) else 0
                    replayUploadProgressFlow.value = pct
                }
            ).onSuccess { publicUrl ->
                liveSessionRepository.updateHostStageState(
                    sessionId = session.id,
                    replayUrl = publicUrl
                ).onSuccess {
                    replayUploadProgressFlow.value = 100
                    _events.tryEmit("Cloud replay published! Audience can stream \"${take.title}\" now.")
                }.onFailure { err ->
                    _events.tryEmit(err.localizedMessage ?: "Uploaded to R2, but failed saving replay URL.")
                }
            }.onFailure { err ->
                _events.tryEmit(err.localizedMessage ?: "Unable to upload replay to Cloudflare R2.")
            }
            uploadingTakeIdFlow.value = null
            replayUploadProgressFlow.value = 0
        }
    }

    override fun onCleared() {
        mediaEngine.releaseAll()
        super.onCleared()
    }
}
