package com.example.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Rect
import android.os.Build
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.annotation.OptIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.app.PictureInPictureModeChangedInfo
import androidx.core.util.Consumer
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.AdaptiveTrackSelection
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.OutlinedButton
import com.example.data.local.DataSaverStore
import com.example.data.local.DataUsageEstimator
import com.example.model.LowBandwidthAbrConfig
import com.example.model.VideoQualityPreset
import com.example.model.VideoResizeOption
import com.example.player.ActivePlaybackBridge
import com.example.player.PlaybackBackgroundService
import com.example.player.RadioAudioManager
import com.example.ui.theme.CardSurface
import com.example.ui.theme.CharcoalBorder
import com.example.ui.theme.ElevatedSurface
import com.example.ui.theme.PrimaryBackground
import com.example.ui.theme.PrimaryText
import com.example.ui.theme.SecondaryBackground
import com.example.ui.theme.SecondaryText
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.ExclamationTriangle
import compose.icons.fontawesomeicons.solid.Headphones
import compose.icons.fontawesomeicons.solid.SyncAlt
import compose.icons.fontawesomeicons.solid.Video
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

@OptIn(UnstableApi::class)
class PlayerPlaybackController(
    val exoPlayer: ExoPlayer,
    private val trackSelector: DefaultTrackSelector,
    val streamUrl: String,
    val isLiveStream: Boolean
) {
    var isPlaying by mutableStateOf(false)
    var isBuffering by mutableStateOf(streamUrl.isNotBlank())
    var playbackError by mutableStateOf<String?>(
        if (streamUrl.isBlank()) "No stream URL was provided." else null
    )
    var currentPositionMs by mutableLongStateOf(0L)
    var bufferedPositionMs by mutableLongStateOf(0L)
    var durationMs by mutableLongStateOf(0L)
    var isMuted by mutableStateOf(false)
    var playbackSpeed by mutableStateOf(1.0f)
    var resizeOption by mutableStateOf(VideoResizeOption.FIT)
    var qualityPreset by mutableStateOf(VideoQualityPreset.AUTO_HD)
    var isAudioOnly by mutableStateOf(false)
        private set
    var autoDataSaverApplied by mutableStateOf(false)
    var detectedResolutionLabel by mutableStateOf("")
    var backgroundPlayEnabled by mutableStateOf(true)
    var isLiveWindow by mutableStateOf(isLiveStream)
    var isAtLiveEdge by mutableStateOf(true)
    var isEnded by mutableStateOf(false)

    internal var autoRetryCount = 0

    @Volatile
    internal var isReleased = false

    fun markReleased() {
        isReleased = true
    }

    fun togglePlayPause() {
        if (isReleased) return
        runCatching {
            if (exoPlayer.isPlaying) {
                exoPlayer.pause()
            } else {
                if (exoPlayer.playbackState == Player.STATE_ENDED) {
                    exoPlayer.seekTo(0L)
                }
                exoPlayer.play()
            }
        }
    }

    fun seekBy(deltaMs: Long) {
        if (isReleased) return
        runCatching {
            val dur = exoPlayer.duration.takeIf { it > 0L } ?: Long.MAX_VALUE
            val target = (exoPlayer.currentPosition + deltaMs).coerceIn(0L, dur)
            exoPlayer.seekTo(target)
            currentPositionMs = target
        }
    }

    fun seekTo(positionMs: Long) {
        if (isReleased) return
        runCatching {
            val dur = exoPlayer.duration.takeIf { it > 0L } ?: Long.MAX_VALUE
            val target = positionMs.coerceIn(0L, dur)
            exoPlayer.seekTo(target)
            currentPositionMs = target
        }
    }

    fun jumpToLiveEdge() {
        if (isReleased) return
        runCatching {
            exoPlayer.seekToDefaultPosition()
            exoPlayer.playWhenReady = true
            isAtLiveEdge = true
        }
    }

    fun toggleMute() {
        if (isReleased) return
        val next = !isMuted
        isMuted = next
        runCatching { exoPlayer.volume = if (next) 0f else 1f }
    }

    fun cyclePlaybackSpeed() {
        if (isReleased) return
        val next = when (playbackSpeed) {
            1.0f -> 1.25f
            1.25f -> 1.5f
            1.5f -> 2.0f
            else -> 1.0f
        }
        playbackSpeed = next
        runCatching { exoPlayer.setPlaybackSpeed(next) }
    }

    fun cycleResizeMode() {
        resizeOption = resizeOption.next()
    }

    fun cycleQualityPreset() {
        selectQualityPreset(qualityPreset.next())
    }

    fun selectQualityPreset(preset: VideoQualityPreset) {
        if (isReleased) return
        qualityPreset = preset
        isAudioOnly = false
        runCatching {
            trackSelector.parameters = trackSelector.buildUponParameters()
                .setAllowVideoMixedMimeTypeAdaptiveness(true)
                .setAllowAudioMixedMimeTypeAdaptiveness(true)
                .setAllowVideoNonSeamlessAdaptiveness(true)
                .setExceedVideoConstraintsIfNecessary(true)
                .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, false)
                .setForceLowestBitrate(preset == VideoQualityPreset.DATA_SAVER_360P)
                .setMaxVideoSize(preset.maxWidth, preset.maxHeight)
                .setMaxVideoBitrate(preset.maxBitrateBps)
                .setForceHighestSupportedBitrate(preset.preferHighestBitrate)
                .build()
        }
    }

    fun toggleAudioOnly() {
        applyAudioOnly(!isAudioOnly)
    }

    fun applyAudioOnly(enabled: Boolean) {
        if (isReleased) return
        isAudioOnly = enabled
        runCatching {
            val builder = trackSelector.buildUponParameters()
                .setAllowVideoMixedMimeTypeAdaptiveness(true)
                .setAllowAudioMixedMimeTypeAdaptiveness(true)
                .setAllowVideoNonSeamlessAdaptiveness(true)
                .setExceedVideoConstraintsIfNecessary(true)
                .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, enabled)
            if (enabled) {
                builder.setForceLowestBitrate(true)
            } else {
                builder
                    .setForceLowestBitrate(qualityPreset == VideoQualityPreset.DATA_SAVER_360P)
                    .setMaxVideoSize(qualityPreset.maxWidth, qualityPreset.maxHeight)
                    .setMaxVideoBitrate(qualityPreset.maxBitrateBps)
                    .setForceHighestSupportedBitrate(qualityPreset.preferHighestBitrate)
            }
            trackSelector.parameters = builder.build()
        }
    }

    fun toggleBackgroundPlay() {
        backgroundPlayEnabled = !backgroundPlayEnabled
    }

    fun retry(resetAutoRetries: Boolean = true) {
        if (isReleased) return
        if (streamUrl.isBlank()) {
            playbackError = "No stream URL was provided."
            isBuffering = false
            return
        }
        if (resetAutoRetries) {
            autoRetryCount = 0
        }
        playbackError = null
        isBuffering = true
        runCatching {
            exoPlayer.setMediaItem(MediaItem.fromUri(streamUrl))
            exoPlayer.prepare()
            exoPlayer.playWhenReady = true
        }.onFailure {
            isBuffering = false
            playbackError = "Unable to restart playback right now."
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
fun rememberSilverScreenPlayerController(
    streamUrl: String,
    isLiveStream: Boolean,
    title: String = "",
    subtitle: String = "",
    initialStartPositionMs: Long = 0L,
    onExitPlayer: () -> Unit = {}
): PlayerPlaybackController {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val activity = remember(context) { context.findPlayerActivity() }
    val lifecycleOwner = LocalLifecycleOwner.current
    val trimmedUrl = remember(streamUrl) { streamUrl.trim() }
    var pendingAutoRetryTick by remember(trimmedUrl) { mutableIntStateOf(0) }
    var appliedInitialSeek by remember(trimmedUrl, initialStartPositionMs) { mutableStateOf(false) }

    val controller = remember(trimmedUrl, isLiveStream) {
        RadioAudioManager.stop()
        val bandwidthMeter = DefaultBandwidthMeter.Builder(context)
            .setInitialBitrateEstimate(
                if (isLiveStream) LowBandwidthAbrConfig.INITIAL_BITRATE_LIVE_BPS
                else LowBandwidthAbrConfig.INITIAL_BITRATE_VOD_BPS
            )
            .setResetOnNetworkTypeChange(true)
            .build()

        val httpDataSourceFactory = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(10_000)
            .setReadTimeoutMs(15_000)
            .setTransferListener(bandwidthMeter)
            .setUserAgent(
                "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
            )
        val dataSourceFactory = DefaultDataSource.Factory(context, httpDataSourceFactory)
        val mediaSourceFactory = DefaultMediaSourceFactory(dataSourceFactory)

        // Aggressive low-bandwidth ABR: starts lightweight, steps down within 2s on dips,
        // requires 15s sustained buffer before upgrading, and reserves 50% bandwidth headroom.
        val adaptiveSelectionFactory = AdaptiveTrackSelection.Factory(
            LowBandwidthAbrConfig.MIN_DURATION_FOR_QUALITY_INCREASE_MS,
            LowBandwidthAbrConfig.MAX_DURATION_FOR_QUALITY_DECREASE_MS,
            LowBandwidthAbrConfig.MIN_DURATION_TO_RETAIN_AFTER_DISCARD_MS,
            LowBandwidthAbrConfig.BANDWIDTH_FRACTION
        )
        val dataSaverStore = DataSaverStore(appContext)
        val shouldAutoDataSaver =
            dataSaverStore.isAutoDataSaverOnMobileData() && dataSaverStore.isOnMeteredMobileData()
        val defaultPreset = if (shouldAutoDataSaver) {
            VideoQualityPreset.DATA_SAVER_360P
        } else {
            VideoQualityPreset.AUTO_HD
        }
        val trackSelector = DefaultTrackSelector(context, adaptiveSelectionFactory).apply {
            parameters = buildUponParameters()
                .setAllowVideoMixedMimeTypeAdaptiveness(true)
                .setAllowAudioMixedMimeTypeAdaptiveness(true)
                .setAllowVideoNonSeamlessAdaptiveness(true)
                .setExceedVideoConstraintsIfNecessary(true)
                .setForceLowestBitrate(shouldAutoDataSaver)
                .setMaxVideoSize(defaultPreset.maxWidth, defaultPreset.maxHeight)
                .setMaxVideoBitrate(defaultPreset.maxBitrateBps)
                .setForceHighestSupportedBitrate(defaultPreset.preferHighestBitrate)
                .build()
        }

        val loadControl = if (isLiveStream) {
            DefaultLoadControl.Builder()
                .setBufferDurationsMs(
                    5_000,   // minBufferMs — steady Ugandan live buffer
                    22_000,  // maxBufferMs — smooth live headroom
                    900,     // bufferForPlaybackMs — fast start
                    2_000    // bufferForPlaybackAfterRebufferMs
                )
                .setPrioritizeTimeOverSizeThresholds(true)
                .build()
        } else {
            DefaultLoadControl.Builder()
                .setBufferDurationsMs(
                    10_000,  // minBufferMs
                    36_000,  // maxBufferMs
                    1_200,   // bufferForPlaybackMs
                    2_500    // bufferForPlaybackAfterRebufferMs
                )
                .setPrioritizeTimeOverSizeThresholds(true)
                .build()
        }

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()

        var initialSetupError: String? = null
        val player = ExoPlayer.Builder(context)
            .setBandwidthMeter(bandwidthMeter)
            .setTrackSelector(trackSelector)
            .setLoadControl(loadControl)
            .setMediaSourceFactory(mediaSourceFactory)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .build()
            .apply {
                if (trimmedUrl.isNotBlank()) {
                    runCatching {
                        setMediaItem(MediaItem.fromUri(trimmedUrl))
                        if (!isLiveStream && initialStartPositionMs > 2_000L) {
                            seekTo(initialStartPositionMs)
                        }
                        playWhenReady = true
                        prepare()
                    }.onFailure {
                        initialSetupError = if (isLiveStream) {
                            "Unable to open live stream URL. Tap Reconnect to retry."
                        } else {
                            "Unable to load video URL. Tap Retry to reload."
                        }
                    }
                }
            }

        PlayerPlaybackController(
            exoPlayer = player,
            trackSelector = trackSelector,
            streamUrl = trimmedUrl,
            isLiveStream = isLiveStream
        ).apply {
            qualityPreset = defaultPreset
            autoDataSaverApplied = shouldAutoDataSaver
            if (initialSetupError != null) {
                isBuffering = false
                playbackError = initialSetupError
            }
        }
    }

    // Automatic recovery for transient live/cinema stream drops (up to 2 attempts)
    LaunchedEffect(pendingAutoRetryTick, controller) {
        if (pendingAutoRetryTick > 0) {
            delay(1_600L)
            if (!controller.isReleased && controller.playbackError == null && controller.streamUrl.isNotBlank()) {
                controller.retry(resetAutoRetries = false)
            }
        }
    }

    DisposableEffect(controller) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (controller.isReleased) return
                controller.isBuffering = playbackState == Player.STATE_BUFFERING
                controller.isEnded = playbackState == Player.STATE_ENDED
                if (playbackState == Player.STATE_READY) {
                    controller.autoRetryCount = 0
                    controller.playbackError = null
                    runCatching {
                        val totalDur = controller.exoPlayer.duration.coerceAtLeast(0L)
                        controller.durationMs = totalDur
                        controller.isLiveWindow = controller.exoPlayer.isCurrentMediaItemLive || isLiveStream
                        if (!appliedInitialSeek && !isLiveStream && initialStartPositionMs > 2_000L) {
                            appliedInitialSeek = true
                            if (totalDur <= 0L || initialStartPositionMs < totalDur - 4_000L) {
                                if (controller.exoPlayer.currentPosition < 1_500L) {
                                    controller.exoPlayer.seekTo(initialStartPositionMs)
                                    controller.currentPositionMs = initialStartPositionMs
                                }
                            }
                        }
                    }
                }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (!controller.isReleased) {
                    controller.isPlaying = isPlaying
                }
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (controller.isReleased) return
                val h = videoSize.height
                controller.detectedResolutionLabel = when {
                    h >= 2160 -> "4K"
                    h >= 1080 -> "1080p"
                    h >= 720 -> "720p"
                    h >= 480 -> "480p"
                    h > 0 -> "${h}p"
                    else -> ""
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                if (controller.isReleased) return
                if (controller.streamUrl.isNotBlank() && controller.autoRetryCount < 2) {
                    controller.autoRetryCount += 1
                    controller.isBuffering = true
                    controller.playbackError = null
                    pendingAutoRetryTick += 1
                    return
                }
                controller.isBuffering = false
                controller.playbackError = error.localizedMessage
                    ?: if (isLiveStream) {
                        "Unable to reach the live match broadcast. Tap Reconnect to retry."
                    } else {
                        "Unable to play this video stream. Tap Retry to reload."
                    }
            }
        }
        controller.exoPlayer.addListener(listener)

        ActivePlaybackBridge.registerPlayer(
            title = title,
            subtitle = subtitle,
            streamUrl = trimmedUrl,
            isPlaying = controller.isPlaying,
            isLive = isLiveStream,
            backgroundPlayEnabled = controller.backgroundPlayEnabled,
            positionProvider = {
                if (controller.isReleased) 0L
                else runCatching { controller.exoPlayer.currentPosition.coerceAtLeast(0L) }.getOrDefault(0L)
            },
            onPauseLocal = {
                if (!controller.isReleased) {
                    runCatching { controller.exoPlayer.pause() }
                }
            },
            onTogglePlayPause = { controller.togglePlayPause() },
            onSecondaryAction = {
                if (!controller.isReleased) {
                    if (isLiveStream) controller.jumpToLiveEdge()
                    else controller.seekBy(10_000L)
                }
            },
            onStopPlayback = {
                if (!controller.isReleased) {
                    runCatching { controller.exoPlayer.pause() }
                }
                onExitPlayer()
            }
        )

        onDispose {
            controller.markReleased()
            runCatching { controller.exoPlayer.removeListener(listener) }
            ActivePlaybackBridge.unregisterPlayer()
            PlaybackBackgroundService.stop(appContext)
            runCatching { controller.exoPlayer.release() }
        }
    }

    LaunchedEffect(
        controller,
        title,
        subtitle,
        trimmedUrl,
        controller.isPlaying,
        controller.backgroundPlayEnabled,
        isLiveStream
    ) {
        ActivePlaybackBridge.updateState(
            title = title,
            subtitle = subtitle,
            streamUrl = trimmedUrl,
            isPlaying = controller.isPlaying,
            isLive = isLiveStream,
            backgroundPlayEnabled = controller.backgroundPlayEnabled
        )
    }

    DisposableEffect(lifecycleOwner, controller, activity) {
        val observer = LifecycleEventObserver { _, event ->
            if (controller.isReleased) return@LifecycleEventObserver
            val inPip = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                activity?.isInPictureInPictureMode == true
            val isFinishingOrChanging = activity?.isFinishing == true ||
                activity?.isDestroyed == true ||
                activity?.isChangingConfigurations == true
            when (event) {
                Lifecycle.Event.ON_START, Lifecycle.Event.ON_RESUME -> {
                    PlaybackBackgroundService.stop(appContext)
                }
                // Start background playback FGS during ON_PAUSE (still foreground-eligible on Android 12-15)
                // when background play is active and not entering PiP. Never pause playback in ON_PAUSE.
                Lifecycle.Event.ON_PAUSE -> {
                    if (!inPip && !isFinishingOrChanging &&
                        controller.backgroundPlayEnabled && controller.isPlaying
                    ) {
                        PlaybackBackgroundService.startOrUpdate(
                            context = appContext,
                            title = ActivePlaybackBridge.title.ifBlank { "SilverScreen" },
                            subtitle = ActivePlaybackBridge.subtitle,
                            isPlaying = true,
                            isLive = isLiveStream
                        )
                    }
                }
                Lifecycle.Event.ON_STOP -> {
                    when {
                        inPip || isFinishingOrChanging -> {
                            PlaybackBackgroundService.stop(appContext)
                        }
                        controller.backgroundPlayEnabled && controller.isPlaying -> {
                            if (!PlaybackBackgroundService.hasPendingOrActiveService()) {
                                PlaybackBackgroundService.startOrUpdate(
                                    context = appContext,
                                    title = ActivePlaybackBridge.title.ifBlank { "SilverScreen" },
                                    subtitle = ActivePlaybackBridge.subtitle,
                                    isPlaying = true,
                                    isLive = isLiveStream
                                )
                            }
                        }
                        else -> {
                            runCatching { controller.exoPlayer.pause() }
                            PlaybackBackgroundService.stop(appContext)
                        }
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Periodic position / live-edge sync while player is active
    LaunchedEffect(controller) {
        while (!controller.isReleased) {
            runCatching {
                val player = controller.exoPlayer
                val dur = player.duration.coerceAtLeast(0L)
                val pos = player.currentPosition.coerceAtLeast(0L)
                controller.durationMs = dur
                controller.currentPositionMs = pos
                controller.bufferedPositionMs = player.bufferedPosition.coerceAtLeast(0L)
                controller.isLiveWindow = player.isCurrentMediaItemLive || isLiveStream
                if (controller.isLiveWindow && dur > 0L) {
                    controller.isAtLiveEdge = (dur - pos) <= 15_000L
                }
            }
            delay(500L)
        }
    }

    return controller
}

@Composable
fun rememberIsInPipMode(): Boolean {
    val context = LocalContext.current
    val activity = remember(context) { context.findPlayerActivity() as? ComponentActivity }
    var inPipMode by remember(activity) {
        mutableStateOf(
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                activity?.isInPictureInPictureMode == true
        )
    }

    DisposableEffect(activity) {
        if (activity == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return@DisposableEffect onDispose {}
        }
        val listener = Consumer<PictureInPictureModeChangedInfo> { info ->
            inPipMode = info.isInPictureInPictureMode
        }
        activity.addOnPictureInPictureModeChangedListener(listener)
        onDispose {
            activity.removeOnPictureInPictureModeChangedListener(listener)
        }
    }
    return inPipMode
}

fun Modifier.trackPipVideoBounds(enabled: Boolean = true): Modifier {
    if (!enabled) return this
    return this.onGloballyPositioned { coordinates ->
        val bounds = coordinates.boundsInWindow()
        val rect = Rect(
            bounds.left.roundToInt(),
            bounds.top.roundToInt(),
            bounds.right.roundToInt(),
            bounds.bottom.roundToInt()
        )
        if (rect.width() > 0 && rect.height() > 0) {
            ActivePlaybackBridge.updateBounds(rect)
        }
    }
}

@Composable
fun SystemImmersiveFullscreenEffect(
    isFullscreen: Boolean
) {
    val context = LocalContext.current
    val view = LocalView.current
    val activity = remember(context) { context.findPlayerActivity() }
    val configuration = LocalConfiguration.current
    val isLandscape = isFullscreen || configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    DisposableEffect(activity, view, isLandscape) {
        val window = activity?.window
        if (window != null && activity?.isDestroyed != true) {
            runCatching {
                val insetsController = WindowCompat.getInsetsController(window, view)
                if (isLandscape) {
                    insetsController.systemBarsBehavior =
                        WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    insetsController.hide(WindowInsetsCompat.Type.systemBars())
                } else {
                    insetsController.show(WindowInsetsCompat.Type.systemBars())
                }
            }
        }
        onDispose {
            val win = activity?.window
            if (win != null && activity?.isDestroyed != true) {
                runCatching {
                    WindowCompat.getInsetsController(win, view)
                        .show(WindowInsetsCompat.Type.systemBars())
                }
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
fun SilverScreenVideoSurface(
    controller: PlayerPlaybackController,
    loadingLabel: String,
    errorTitle: String,
    retryLabel: String,
    accentColor: Color,
    onSurfaceTap: () -> Unit,
    modifier: Modifier = Modifier,
    isControlsOverlayVisible: Boolean = false,
    overlayContent: @Composable BoxScope.() -> Unit
) {
    val targetResizeMode = when (controller.resizeOption) {
        VideoResizeOption.FIT -> AspectRatioFrameLayout.RESIZE_MODE_FIT
        VideoResizeOption.FILL -> AspectRatioFrameLayout.RESIZE_MODE_FILL
        VideoResizeOption.ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
    }

    Box(
        modifier = modifier
            .background(PrimaryBackground)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onSurfaceTap
            )
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = if (controller.isReleased) null else controller.exoPlayer
                    useController = false
                    resizeMode = targetResizeMode
                    keepScreenOn = !controller.isReleased && (controller.isPlaying || controller.isBuffering)
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                }
            },
            update = { view ->
                val expectedPlayer = if (controller.isReleased) null else controller.exoPlayer
                if (view.player !== expectedPlayer) {
                    view.player = expectedPlayer
                }
                if (view.resizeMode != targetResizeMode) {
                    view.resizeMode = targetResizeMode
                }
                view.keepScreenOn = !controller.isReleased && (controller.isPlaying || controller.isBuffering)
            },
            onRelease = { view ->
                runCatching {
                    view.keepScreenOn = false
                    view.player = null
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .testTag("movie_player_view")
        )

        if (controller.isAudioOnly && controller.playbackError == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(PrimaryBackground.copy(alpha = 0.94f))
                    .padding(16.dp)
            ) {
                if (!isControlsOverlayVisible && !controller.isBuffering) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = CardSurface.copy(alpha = 0.95f),
                        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .align(Alignment.Center)
                            .widthIn(max = 320.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = FontAwesomeIcons.Solid.Headphones,
                                contentDescription = null,
                                tint = accentColor,
                                modifier = Modifier.size(26.dp)
                            )
                            Text(
                                text = "Audio-Only Data Saver",
                                style = MaterialTheme.typography.titleSmall,
                                color = PrimaryText
                            )
                            Text(
                                text = "${DataUsageEstimator.formatHourlyEstimate(controller.qualityPreset, true)} • Video track paused",
                                style = MaterialTheme.typography.labelMedium,
                                color = SecondaryText
                            )
                            OutlinedButton(
                                onClick = { controller.applyAudioOnly(false) },
                                border = BorderStroke(1.dp, accentColor),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("player_restore_video_button")
                            ) {
                                Icon(
                                    imageVector = FontAwesomeIcons.Solid.Video,
                                    contentDescription = null,
                                    tint = accentColor,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Restore Video",
                                    color = accentColor
                                )
                            }
                        }
                    }
                }
            }
        }

        overlayContent()

        if (controller.isBuffering && controller.playbackError == null) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = SecondaryBackground.copy(alpha = 0.88f),
                border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f)),
                modifier = Modifier.align(Alignment.Center)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CircularProgressIndicator(
                        color = accentColor,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(28.dp)
                    )
                    Text(
                        text = loadingLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = PrimaryText
                    )
                }
            }
        }

        if (controller.playbackError != null) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = CardSurface.copy(alpha = 0.96f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.75f)),
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(20.dp)
                    .widthIn(max = 400.dp)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = FontAwesomeIcons.Solid.ExclamationTriangle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(24.dp)
                    )
                    Text(
                        text = errorTitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = PrimaryText
                    )
                    Text(
                        text = controller.playbackError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = SecondaryText
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Button(
                        onClick = { controller.retry() },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accentColor,
                            contentColor = PrimaryBackground
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("player_retry_button")
                    ) {
                        Icon(
                            imageVector = FontAwesomeIcons.Solid.SyncAlt,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(retryLabel)
                    }
                }
            }
        }
    }
}

tailrec fun Context.findPlayerActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findPlayerActivity()
    else -> null
}

fun Activity?.setLandscapeFullscreen(enabled: Boolean) {
    this?.requestedOrientation = if (enabled) {
        ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
    } else {
        ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    }
}
