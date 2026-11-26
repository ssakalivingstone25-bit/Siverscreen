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
import com.google.android.gms.cast.framework.CastContext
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
    val activeCastTitle: String? = null,
    val activeCastUrl: String? = null,
    val statusMessage: String? = null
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
    private var routeCallbackRegistered = false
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

    private val sessionAvailabilityListener = object : SessionAvailabilityListener {
        override fun onCastSessionAvailable() {
            val session = runCatching { castContext?.sessionManager?.currentCastSession }.getOrNull()
            val tvName = session?.castDevice?.friendlyName ?: currentSelectedRouteName() ?: "Chromecast TV"
            _state.update {
                it.copy(
                    connectedRouteName = tvName,
                    isSessionConnecting = false,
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
                    activeCastTitle = null,
                    activeCastUrl = null,
                    statusMessage = null
                )
            }
        }
    }

    private val remotePlayerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _state.update { it.copy(isRemotePlaying = isPlaying) }
        }

        override fun onPlayerError(error: PlaybackException) {
            Log.w(TAG, "Remote CastPlayer error", error)
            _state.update {
                it.copy(
                    statusMessage = "Cast playback error: ${error.localizedMessage ?: "Unsupported stream or unreachable device"}"
                )
            }
        }
    }

    fun initialize(context: Context) {
        val ctx = context.applicationContext
        if (appContext != null && castContext != null) return
        appContext = ctx
        mediaRouter = runCatching { MediaRouter.getInstance(ctx) }.getOrNull()

        runCatching {
            CastContext.getSharedInstance(ctx, ContextCompat.getMainExecutor(ctx))
                .addOnSuccessListener { shared ->
                    castContext = shared
                    selector = shared.mergedSelector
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
                            statusMessage = null
                        )
                    }
                    mediaRouter?.let { router ->
                        refreshRoutes(router)
                        if (wantsActiveDiscovery) {
                            attachMediaRouterCallback(router, shared.mergedSelector)
                        }
                    }
                }
                .addOnFailureListener { err ->
                    Log.w(TAG, "Google Cast framework unavailable on this device", err)
                    _state.update {
                        it.copy(
                            isCastAvailable = false,
                            isScanning = false,
                            statusMessage = "Google Play Services Cast is unavailable on this device. Use Wireless Display below."
                        )
                    }
                }
        }.onFailure { err ->
            Log.w(TAG, "Failed to initialize CastContext", err)
            _state.update {
                it.copy(
                    isCastAvailable = false,
                    isScanning = false,
                    statusMessage = "Google Cast is unavailable on this device. Use Wireless Display below."
                )
            }
        }
    }

    fun startDiscovery(context: Context) {
        wantsActiveDiscovery = true
        _state.update { it.copy(isScanning = true) }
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
                    statusMessage = "Unable to scan local Wi-Fi right now."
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

    fun connectToRoute(routeId: String, mediaRequest: CastMediaRequest?) {
        val router = mediaRouter ?: return
        val target = router.routes.firstOrNull { it.id == routeId } ?: return
        if (mediaRequest != null && mediaRequest.streamUrl.isNotBlank()) {
            pendingMediaToCast = mediaRequest
        }
        _state.update {
            it.copy(
                isSessionConnecting = true,
                statusMessage = "Connecting to ${target.name}..."
            )
        }
        runCatching {
            router.selectRoute(target)
        }.onFailure { err ->
            _state.update {
                it.copy(
                    isSessionConnecting = false,
                    statusMessage = "Could not connect to ${target.name}: ${err.localizedMessage ?: "Error"}"
                )
            }
        }
    }

    fun castMedia(request: CastMediaRequest) {
        if (request.streamUrl.isBlank()) return
        val cp = castPlayer
        if (cp != null && cp.isCastSessionAvailable) {
            loadMediaOnCastPlayer(request)
        } else {
            pendingMediaToCast = request
        }
    }

    fun toggleRemotePlayPause() {
        val cp = castPlayer ?: return
        if (!cp.isCastSessionAvailable) return
        if (cp.isPlaying) {
            cp.pause()
        } else {
            cp.play()
        }
    }

    fun seekRemoteBy(deltaMs: Long) {
        val cp = castPlayer ?: return
        if (!cp.isCastSessionAvailable) return
        val dur = cp.duration.takeIf { it > 0L } ?: Long.MAX_VALUE
        val target = (cp.currentPosition + deltaMs).coerceIn(0L, dur)
        cp.seekTo(target)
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
                activeCastTitle = null,
                activeCastUrl = null,
                statusMessage = "Disconnected from TV."
            )
        }
    }

    private fun loadMediaOnCastPlayer(request: CastMediaRequest) {
        val cp = castPlayer ?: return
        if (!cp.isCastSessionAvailable || request.streamUrl.isBlank()) return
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
                    statusMessage = "Casting \"${request.title.ifBlank { "Video" }}\" to TV"
                )
            }
        }.onFailure { err ->
            Log.w(TAG, "Failed to load media onto CastPlayer", err)
            _state.update {
                it.copy(statusMessage = "Failed to send video to TV: ${err.localizedMessage ?: "Error"}")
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
