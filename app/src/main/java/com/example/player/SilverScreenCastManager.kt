package com.example.player

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.media3.cast.CastPlayer
import androidx.media3.cast.SessionAvailabilityListener
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.mediarouter.media.MediaRouteSelector
import androidx.mediarouter.media.MediaRouter
import com.google.android.gms.cast.CastStatusCodes
import com.google.android.gms.cast.framework.CastContext
import com.google.android.gms.cast.framework.CastSession
import com.google.android.gms.cast.framework.CastState
import com.google.android.gms.cast.framework.CastStateListener
import com.google.android.gms.cast.framework.SessionManagerListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.Locale

data class DiscoveredCastRoute(
    val id: String,
    val name: String,
    val description: String,
    val isConnecting: Boolean,
    val isSelected: Boolean
)

data class CastMediaRequest(
    val title: String,
    val subtitle: String,
    val streamUrl: String,
    val isLive: Boolean,
    val startPositionMs: Long = 0L
)

data class CastConnectionState(
    val isCastAvailable: Boolean = true,
    val isScanning: Boolean = false,
    val routes: List<DiscoveredCastRoute> = emptyList(),
    val connectedRouteName: String? = null,
    val isSessionConnecting: Boolean = false,
    val isRemotePlaying: Boolean = false,
    val isRemoteBuffering: Boolean = false,
    val activeCastTitle: String? = null,
    val activeCastUrl: String? = null,
    val activeCastIsLive: Boolean = false,
    val castSdkStateLabel: String = "Idle",
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

@OptIn(UnstableApi::class)
object SilverScreenCastManager {
    private const val TAG = "SilverScreenCastMgr"

    private val _state = MutableStateFlow(CastConnectionState())
    val state: StateFlow<CastConnectionState> = _state.asStateFlow()

    private var appContext: Context? = null
    private var castContext: CastContext? = null
    private var castPlayer: CastPlayer? = null
    private var mediaRouter: MediaRouter? = null
    private var selector: MediaRouteSelector? = null
    private var isInitializing = false
    private var routeCallbackRegistered = false
    private var sessionListenersRegistered = false
    private var wantsActiveDiscovery = false
    private var pendingMediaToCast: CastMediaRequest? = null

    private val mediaRouterCallback = object : MediaRouter.Callback() {
        override fun onRouteAdded(router: MediaRouter, route: MediaRouter.RouteInfo) {
            refreshRoutes(router)
        }

        override fun onRouteChanged(router: MediaRouter, route: MediaRouter.RouteInfo) {
            refreshRoutes(router)
        }

        override fun onRouteRemoved(router: MediaRouter, route: MediaRouter.RouteInfo) {
            refreshRoutes(router)
        }

        override fun onRouteSelected(router: MediaRouter, route: MediaRouter.RouteInfo, reason: Int) {
            refreshRoutes(router)
        }

        override fun onRouteUnselected(router: MediaRouter, route: MediaRouter.RouteInfo, reason: Int) {
            refreshRoutes(router)
        }
    }

    private val castStateListener = CastStateListener { newState ->
        val label = when (newState) {
            CastState.NO_DEVICES_AVAILABLE -> "No Cast devices on Wi-Fi"
            CastState.NOT_CONNECTED -> "Ready to connect"
            CastState.CONNECTING -> "Connecting to TV"
            CastState.CONNECTED -> "Connected"
            else -> "Idle"
        }
        _state.update {
            it.copy(
                castSdkStateLabel = label,
                isSessionConnecting = newState == CastState.CONNECTING
            )
        }
    }

    private val sessionManagerListener = object : SessionManagerListener<CastSession> {
        override fun onSessionStarting(session: CastSession) {
            val tvName = session.castDevice?.friendlyName ?: currentSelectedRouteName() ?: "Chromecast TV"
            _state.update {
                it.copy(
                    isSessionConnecting = true,
                    errorMessage = null,
                    statusMessage = "Starting Cast session with $tvName..."
                )
            }
        }

        override fun onSessionStarted(session: CastSession, sessionId: String) {
            val tvName = session.castDevice?.friendlyName ?: currentSelectedRouteName() ?: "Chromecast TV"
            _state.update {
                it.copy(
                    connectedRouteName = tvName,
                    isSessionConnecting = false,
                    errorMessage = null,
                    statusMessage = "Connected to $tvName"
                )
            }
        }

        override fun onSessionStartFailed(session: CastSession, error: Int) {
            val reason = formatCastStatusError(error)
            Log.w(TAG, "Cast session failed to start ($error): $reason")
            pendingMediaToCast = null
            _state.update {
                it.copy(
                    connectedRouteName = null,
                    isSessionConnecting = false,
                    isRemotePlaying = false,
                    isRemoteBuffering = false,
                    activeCastTitle = null,
                    activeCastUrl = null,
                    statusMessage = null,
                    errorMessage = "Could not connect to TV: $reason"
                )
            }
        }

        override fun onSessionEnding(session: CastSession) {
            _state.update { it.copy(statusMessage = "Ending Cast session...") }
        }

        override fun onSessionEnded(session: CastSession, error: Int) {
            val endedError = if (error != 0 && error != CastStatusCodes.SUCCESS) {
                "TV disconnected unexpectedly: ${formatCastStatusError(error)}"
            } else {
                null
            }
            _state.update {
                it.copy(
                    connectedRouteName = null,
                    isSessionConnecting = false,
                    isRemotePlaying = false,
                    isRemoteBuffering = false,
                    activeCastTitle = null,
                    activeCastUrl = null,
                    statusMessage = if (endedError == null) "Cast session ended." else null,
                    errorMessage = endedError
                )
            }
        }

        override fun onSessionResuming(session: CastSession, sessionId: String) {
            _state.update {
                it.copy(
                    isSessionConnecting = true,
                    errorMessage = null,
                    statusMessage = "Reconnecting to TV session..."
                )
            }
        }

        override fun onSessionResumed(session: CastSession, wasSuspended: Boolean) {
            val tvName = session.castDevice?.friendlyName ?: currentSelectedRouteName() ?: "Chromecast TV"
            _state.update {
                it.copy(
                    connectedRouteName = tvName,
                    isSessionConnecting = false,
                    errorMessage = null,
                    statusMessage = "Reconnected to $tvName"
                )
            }
        }

        override fun onSessionResumeFailed(session: CastSession, error: Int) {
            val reason = formatCastStatusError(error)
            Log.w(TAG, "Cast session resume failed ($error): $reason")
            _state.update {
                it.copy(
                    connectedRouteName = null,
                    isSessionConnecting = false,
                    isRemotePlaying = false,
                    isRemoteBuffering = false,
                    errorMessage = "Could not resume TV session: $reason"
                )
            }
        }

        override fun onSessionSuspended(session: CastSession, reason: Int) {
            _state.update {
                it.copy(
                    isRemoteBuffering = false,
                    statusMessage = "TV connection paused while Wi-Fi or device is unavailable."
                )
            }
        }
    }

    private val sessionAvailabilityListener = object : SessionAvailabilityListener {
        override fun onCastSessionAvailable() {
            val session = runCatching { castContext?.sessionManager?.currentCastSession }.getOrNull()
            val tvName = session?.castDevice?.friendlyName ?: currentSelectedRouteName() ?: "Chromecast TV"
            _state.update {
                it.copy(
                    connectedRouteName = tvName,
                    isSessionConnecting = false,
                    errorMessage = null,
                    statusMessage = "Connected to $tvName"
                )
            }
            val requestToLoad = pendingMediaToCast ?: activePlayerRequestOrNull()
            if (requestToLoad != null && requestToLoad.streamUrl.isNotBlank()) {
                loadMediaOnCastPlayer(requestToLoad)
                pendingMediaToCast = null
            }
        }

        override fun onCastSessionUnavailable() {
            _state.update {
                it.copy(
                    connectedRouteName = null,
                    isSessionConnecting = false,
                    isRemotePlaying = false,
                    isRemoteBuffering = false,
                    activeCastTitle = null,
                    activeCastUrl = null
                )
            }
        }
    }

    private val remotePlayerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _state.update { it.copy(isRemotePlaying = isPlaying) }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            _state.update {
                it.copy(
                    isRemoteBuffering = playbackState == Player.STATE_BUFFERING,
                    statusMessage = when (playbackState) {
                        Player.STATE_BUFFERING -> "TV is buffering stream..."
                        Player.STATE_ENDED -> "Playback finished on TV."
                        else -> it.statusMessage
                    }
                )
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            Log.w(TAG, "Remote CastPlayer error (${error.errorCodeName})", error)
            val detail = error.localizedMessage?.takeIf { it.isNotBlank() } ?: error.errorCodeName
            _state.update {
                it.copy(
                    isRemotePlaying = false,
                    isRemoteBuffering = false,
                    statusMessage = null,
                    errorMessage = "TV couldn't play this stream (${error.errorCodeName}): $detail"
                )
            }
        }
    }

    fun initialize(context: Context) {
        val ctx = context.applicationContext
        if (castContext != null) return
        if (isInitializing) return
        isInitializing = true
        appContext = ctx
        mediaRouter = runCatching { MediaRouter.getInstance(ctx) }.getOrNull()

        runCatching {
            CastContext.getSharedInstance(ctx, ContextCompat.getMainExecutor(ctx))
                .addOnSuccessListener { shared ->
                    isInitializing = false
                    runCatching {
                        castContext = shared
                        selector = shared.mergedSelector
                        if (!sessionListenersRegistered) {
                            runCatching {
                                shared.addCastStateListener(castStateListener)
                                shared.sessionManager.addSessionManagerListener(
                                    sessionManagerListener,
                                    CastSession::class.java
                                )
                                sessionListenersRegistered = true
                            }.onFailure { err ->
                                Log.w(TAG, "Failed to attach CastContext listeners", err)
                            }
                        }
                        val cp = CastPlayer(shared).apply {
                            setSessionAvailabilityListener(sessionAvailabilityListener)
                            addListener(remotePlayerListener)
                        }
                        castPlayer = cp
                        val activeSession = runCatching { shared.sessionManager.currentCastSession }.getOrNull()
                        _state.update {
                            it.copy(
                                isCastAvailable = true,
                                connectedRouteName = activeSession?.castDevice?.friendlyName,
                                errorMessage = null
                            )
                        }
                        mediaRouter?.let { router ->
                            refreshRoutes(router)
                            if (wantsActiveDiscovery) {
                                attachMediaRouterCallback(router, shared.mergedSelector)
                            }
                        }
                    }.onFailure { err ->
                        Log.w(TAG, "CastPlayer setup failed on this device", err)
                        castPlayer = null
                        _state.update {
                            it.copy(
                                isCastAvailable = false,
                                isScanning = false,
                                statusMessage = null,
                                errorMessage = "Google Cast is temporarily unavailable on this device. Use Wireless Display below."
                            )
                        }
                    }
                }
                .addOnFailureListener { err ->
                    isInitializing = false
                    Log.w(TAG, "Google Cast framework unavailable on this device", err)
                    _state.update {
                        it.copy(
                            isCastAvailable = false,
                            isScanning = false,
                            statusMessage = null,
                            errorMessage = "Google Play Services Cast is unavailable on this device. Use Wireless Display below."
                        )
                    }
                }
        }.onFailure { err ->
            isInitializing = false
            Log.w(TAG, "Failed to initialize CastContext", err)
            _state.update {
                it.copy(
                    isCastAvailable = false,
                    isScanning = false,
                    statusMessage = null,
                    errorMessage = "Google Cast is unavailable on this device. Use Wireless Display below."
                )
            }
        }
    }

    fun startDiscovery(context: Context) {
        wantsActiveDiscovery = true
        _state.update { it.copy(isScanning = true, errorMessage = null) }
        initialize(context)
        val router = mediaRouter ?: return
        val sel = selector ?: return
        attachMediaRouterCallback(router, sel)
    }

    private fun attachMediaRouterCallback(router: MediaRouter, sel: MediaRouteSelector?) {
        val activeSelector = sel ?: run {
            _state.update { it.copy(isScanning = false) }
            return
        }
        runCatching {
            if (routeCallbackRegistered) {
                router.removeCallback(mediaRouterCallback)
            }
            router.addCallback(
                activeSelector,
                mediaRouterCallback,
                MediaRouter.CALLBACK_FLAG_PERFORM_ACTIVE_SCAN
            )
            routeCallbackRegistered = true
            _state.update { it.copy(isScanning = true) }
            refreshRoutes(router)
        }.onFailure { err ->
            Log.w(TAG, "Failed to start MediaRouter discovery", err)
            _state.update {
                it.copy(
                    isScanning = false,
                    errorMessage = "Unable to scan local Wi-Fi right now (${err.localizedMessage ?: "Router error"})."
                )
            }
        }
    }

    fun stopDiscovery() {
        wantsActiveDiscovery = false
        val router = mediaRouter ?: run {
            _state.update { it.copy(isScanning = false) }
            return
        }
        if (routeCallbackRegistered) {
            runCatching { router.removeCallback(mediaRouterCallback) }
            routeCallbackRegistered = false
        }
        _state.update { it.copy(isScanning = false) }
    }

    fun finishInitialScanWindow() {
        _state.update { it.copy(isScanning = false) }
    }

    fun clearError() {
        _state.update { it.copy(errorMessage = null) }
    }

    fun connectToRoute(routeId: String, mediaRequest: CastMediaRequest?) {
        val router = mediaRouter ?: run {
            _state.update { it.copy(errorMessage = "MediaRouter is not initialized yet.") }
            return
        }
        val target = router.routes.firstOrNull { it.id == routeId } ?: run {
            _state.update { it.copy(errorMessage = "That TV disappeared from Wi-Fi. Tap Scan and try again.") }
            return
        }
        if (mediaRequest != null && mediaRequest.streamUrl.isNotBlank()) {
            pendingMediaToCast = mediaRequest
        }
        _state.update {
            it.copy(
                isSessionConnecting = true,
                errorMessage = null,
                statusMessage = "Connecting to ${target.name}..."
            )
        }
        runCatching {
            router.selectRoute(target)
        }.onFailure { err ->
            _state.update {
                it.copy(
                    isSessionConnecting = false,
                    statusMessage = null,
                    errorMessage = "Could not connect to ${target.name}: ${err.localizedMessage ?: "Error"}"
                )
            }
        }
    }

    fun castMedia(request: CastMediaRequest) {
        if (!isCastableStreamUrl(request.streamUrl)) {
            _state.update {
                it.copy(
                    statusMessage = null,
                    errorMessage = if (request.streamUrl.isBlank()) {
                        "No stream URL is loaded to cast."
                    } else {
                        "Offline files stored on your phone cannot be sent directly via Chromecast. Use Wireless Display below to mirror your screen."
                    }
                )
            }
            return
        }
        val cp = castPlayer
        if (cp != null && cp.isCastSessionAvailable) {
            loadMediaOnCastPlayer(request)
        } else {
            pendingMediaToCast = request
            _state.update {
                it.copy(
                    errorMessage = null,
                    statusMessage = "Select a TV to start casting \"${request.title.ifBlank { "Video" }}\"."
                )
            }
        }
    }

    fun toggleRemotePlayPause() {
        val cp = castPlayer ?: return
        if (!cp.isCastSessionAvailable) {
            _state.update { it.copy(errorMessage = "TV session is no longer active.") }
            return
        }
        runCatching {
            if (cp.isPlaying) {
                cp.pause()
            } else {
                cp.play()
            }
        }.onFailure { err ->
            _state.update { it.copy(errorMessage = "Remote control failed: ${err.localizedMessage ?: "Error"}") }
        }
    }

    fun seekRemoteBy(deltaMs: Long) {
        val cp = castPlayer ?: return
        if (!cp.isCastSessionAvailable) return
        runCatching {
            val dur = cp.duration.takeIf { it > 0L } ?: Long.MAX_VALUE
            val target = (cp.currentPosition + deltaMs).coerceIn(0L, dur)
            cp.seekTo(target)
        }.onFailure { err ->
            _state.update { it.copy(errorMessage = "Remote seek failed: ${err.localizedMessage ?: "Error"}") }
        }
    }

    fun disconnect() {
        pendingMediaToCast = null
        runCatching { castContext?.sessionManager?.endCurrentSession(true) }
        runCatching { mediaRouter?.unselect(MediaRouter.UNSELECT_REASON_DISCONNECTED) }
        _state.update {
            it.copy(
                connectedRouteName = null,
                isSessionConnecting = false,
                isRemotePlaying = false,
                isRemoteBuffering = false,
                activeCastTitle = null,
                activeCastUrl = null,
                activeCastIsLive = false,
                errorMessage = null,
                statusMessage = "Disconnected from TV."
            )
        }
    }

    private fun loadMediaOnCastPlayer(request: CastMediaRequest) {
        val cp = castPlayer ?: return
        if (!cp.isCastSessionAvailable) {
            _state.update { it.copy(errorMessage = "No active Chromecast session is ready.") }
            return
        }
        if (!isCastableStreamUrl(request.streamUrl)) {
            _state.update {
                it.copy(
                    statusMessage = null,
                    errorMessage = "Offline files stored on your phone cannot be sent directly via Chromecast. Use Wireless Display below to mirror your screen."
                )
            }
            return
        }
        val mediaItem = buildCastMediaItem(request)
        val startPos = if (request.isLive) 0L else request.startPositionMs.coerceAtLeast(0L)
        runCatching {
            cp.setMediaItem(mediaItem, startPos)
            cp.prepare()
            cp.playWhenReady = true
            ActivePlaybackBridge.pauseLocalPlayback()
            _state.update {
                it.copy(
                    activeCastTitle = request.title.ifBlank { "SilverScreen" },
                    activeCastUrl = request.streamUrl,
                    activeCastIsLive = request.isLive,
                    errorMessage = null,
                    statusMessage = "Casting \"${request.title.ifBlank { "Video" }}\" to TV"
                )
            }
        }.onFailure { err ->
            Log.w(TAG, "Failed to load media onto CastPlayer", err)
            _state.update {
                it.copy(
                    statusMessage = null,
                    errorMessage = "Failed to send video to TV: ${err.localizedMessage ?: "Error"}"
                )
            }
        }
    }

    fun isCastableStreamUrl(streamUrl: String): Boolean {
        val normalized = streamUrl.trim().lowercase(Locale.US)
        return normalized.startsWith("https://") || normalized.startsWith("http://")
    }

    fun formatCastStatusError(statusCode: Int): String {
        val raw = runCatching { CastStatusCodes.getStatusCodeString(statusCode) }.getOrNull()
        return when (statusCode) {
            CastStatusCodes.NETWORK_ERROR -> "Wi-Fi network error while reaching the TV."
            CastStatusCodes.TIMEOUT -> "Connection to TV timed out."
            CastStatusCodes.APPLICATION_NOT_FOUND -> "Cast receiver app was not found on the TV."
            CastStatusCodes.APPLICATION_NOT_RUNNING -> "Cast receiver stopped running on the TV."
            CastStatusCodes.FAILED -> "Cast session request failed."
            CastStatusCodes.CANCELED -> "Cast connection was canceled."
            CastStatusCodes.ERROR_SERVICE_CREATION_FAILED,
            CastStatusCodes.ERROR_SERVICE_DISCONNECTED -> "Google Cast service disconnected on this device."
            else -> if (!raw.isNullOrBlank() && raw != "UNKNOWN_ERROR_CODE") {
                "$raw (code $statusCode)"
            } else {
                "Cast error code $statusCode"
            }
        }
    }

    fun inferCastMimeType(streamUrl: String): String {
        val lowerUrl = streamUrl.trim().lowercase(Locale.US)
        return when {
            lowerUrl.contains(".m3u8") || lowerUrl.contains("/hls/") -> MimeTypes.APPLICATION_M3U8
            lowerUrl.contains(".mpd") -> MimeTypes.APPLICATION_MPD
            lowerUrl.contains(".webm") -> MimeTypes.VIDEO_WEBM
            lowerUrl.contains(".mkv") -> MimeTypes.VIDEO_MATROSKA
            else -> MimeTypes.VIDEO_MP4
        }
    }

    fun buildCastMediaItem(request: CastMediaRequest): MediaItem {
        val mimeType = inferCastMimeType(request.streamUrl)
        val metadata = MediaMetadata.Builder()
            .setTitle(request.title.ifBlank { "SilverScreen Stream" })
            .setSubtitle(request.subtitle.ifBlank { if (request.isLive) "Live Broadcast" else "Movie Stream" })
            .build()

        return MediaItem.Builder()
            .setUri(Uri.parse(request.streamUrl.trim()))
            .setMimeType(mimeType)
            .setMediaMetadata(metadata)
            .build()
    }

    private fun refreshRoutes(router: MediaRouter) {
        val sel = selector
        val discovered = router.routes
            .filter { route ->
                !route.isDefault &&
                    route.isEnabled &&
                    (sel == null || route.matchesSelector(sel))
            }
            .map { route ->
                DiscoveredCastRoute(
                    id = route.id,
                    name = route.name.ifBlank { "Cast Receiver" },
                    description = route.description?.takeIf { it.isNotBlank() } ?: "Google Cast / Wi-Fi TV",
                    isConnecting = route.connectionState == MediaRouter.RouteInfo.CONNECTION_STATE_CONNECTING,
                    isSelected = route.isSelected
                )
            }

        val sessionTvName = runCatching { castContext?.sessionManager?.currentCastSession?.castDevice?.friendlyName }.getOrNull()
        val selectedRouteName = currentSelectedRouteName()
        _state.update {
            it.copy(
                routes = discovered,
                connectedRouteName = sessionTvName ?: it.connectedRouteName ?: selectedRouteName
            )
        }
    }

    private fun currentSelectedRouteName(): String? {
        val sel = selector ?: return null
        val selected = mediaRouter?.selectedRoute ?: return null
        return if (!selected.isDefault && selected.matchesSelector(sel)) selected.name else null
    }

    private fun activePlayerRequestOrNull(): CastMediaRequest? {
        val url = ActivePlaybackBridge.streamUrl.trim()
        if (url.isBlank()) return null
        return CastMediaRequest(
            title = ActivePlaybackBridge.title.ifBlank { "SilverScreen Stream" },
            subtitle = ActivePlaybackBridge.subtitle,
            streamUrl = url,
            isLive = ActivePlaybackBridge.isLive,
            startPositionMs = ActivePlaybackBridge.currentPositionMs()
        )
    }
}
