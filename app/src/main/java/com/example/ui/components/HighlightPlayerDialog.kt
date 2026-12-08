package com.example.ui.components

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.repository.FootballHighlightsParser
import com.example.model.FootballHighlight
import com.example.player.RadioAudioManager
import com.example.ui.theme.CardSurface
import com.example.ui.theme.CharcoalBorder
import com.example.ui.theme.LiveGreen
import com.example.ui.theme.LiveGreenContainer
import com.example.ui.theme.PrimaryBackground
import com.example.ui.theme.PrimaryText
import com.example.ui.theme.SecondaryBackground
import com.example.ui.theme.SecondaryText
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.CheckCircle
import compose.icons.fontawesomeicons.solid.Compress
import compose.icons.fontawesomeicons.solid.ExclamationTriangle
import compose.icons.fontawesomeicons.solid.Expand
import compose.icons.fontawesomeicons.solid.Pause
import compose.icons.fontawesomeicons.solid.Play
import compose.icons.fontawesomeicons.solid.Redo
import compose.icons.fontawesomeicons.solid.SyncAlt
import compose.icons.fontawesomeicons.solid.Times
import compose.icons.fontawesomeicons.solid.Undo
import compose.icons.fontawesomeicons.solid.Video
import compose.icons.fontawesomeicons.solid.VolumeMute
import compose.icons.fontawesomeicons.solid.VolumeUp
import kotlinx.coroutines.delay
import java.util.Locale

internal class HighlightPlayerJsBridge(
    private val mainHandler: Handler,
    private val onReady: () -> Unit,
    private val onIframeLoad: () -> Unit,
    private val onStateChange: (Int) -> Unit,
    private val onTimeUpdate: (Float, Float) -> Unit,
    private val onError: (Int) -> Unit
) {
    @JavascriptInterface
    fun onPlayerReady() {
        mainHandler.post { onReady() }
    }

    @JavascriptInterface
    fun onIframeLoaded() {
        mainHandler.post { onIframeLoad() }
    }

    @JavascriptInterface
    fun onPlayerStateChange(state: Int) {
        mainHandler.post { onStateChange(state) }
    }

    @JavascriptInterface
    fun onTimeUpdate(currentTime: Float, duration: Float) {
        mainHandler.post { onTimeUpdate(currentTime, duration) }
    }

    @JavascriptInterface
    fun onPlayerError(code: Int) {
        mainHandler.post { onError(code) }
    }
}

internal fun isDeviceNetworkConnected(context: Context): Boolean {
    return runCatching {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return true
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }.getOrDefault(true)
}

private fun formatHighlightDuration(seconds: Float): String {
    if (seconds <= 0f || seconds.isNaN() || seconds.isInfinite()) return "00:00"
    val totalSec = seconds.toInt()
    val m = totalSec / 60
    val s = totalSec % 60
    return String.format(Locale.getDefault(), "%02d:%02d", m, s)
}

/**
 * Custom SilverScreen In-App Player Container for match highlights.
 *
 * Replaces YouTube's web frame and chrome with SilverScreen's own branded player UI:
 * - Top title & competition HUD
 * - Center play/pause & 10s skip controls
 * - Bottom scrubber slider, timer, mute toggle & fullscreen controls
 * - Auto-fades controls after 3.5s of playing
 * - Completely suppresses YouTube's default controls and branding
 */
@SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
@Composable
fun HighlightWebViewViewport(
    highlight: FootballHighlight,
    reloadToken: Int,
    onRetry: () -> Unit,
    isFullscreen: Boolean = false,
    onToggleFullscreen: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val embedHtml = remember(highlight.id) {
        FootballHighlightsParser.buildEmbedHtml(highlight)
    }

    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var isPlaying by remember(highlight.id, reloadToken) { mutableStateOf(true) }
    var isMuted by remember { mutableStateOf(false) }
    var hasEnded by remember(highlight.id, reloadToken) { mutableStateOf(false) }
    var currentPositionSeconds by remember(highlight.id, reloadToken) { mutableFloatStateOf(0f) }
    var durationSeconds by remember(highlight.id, reloadToken) { mutableFloatStateOf(0f) }
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubPosition by remember { mutableFloatStateOf(0f) }
    var controlsVisible by remember { mutableStateOf(true) }
    var interactionTick by remember { mutableIntStateOf(0) }

    var isLoadingVideo by remember(highlight.id, reloadToken) { mutableStateOf(true) }
    var loadingProgress by remember(highlight.id, reloadToken) { mutableIntStateOf(0) }
    var loadingStatusText by remember(highlight.id, reloadToken) {
        mutableStateOf(
            if (isDeviceNetworkConnected(context)) "Connecting match stream..." else "No internet connection"
        )
    }
    var hasLoadError by remember(highlight.id, reloadToken) { mutableStateOf(false) }
    var errorMessage by remember(highlight.id, reloadToken) { mutableStateOf("") }
    var isPageFinished by remember(highlight.id, reloadToken) { mutableStateOf(false) }
    var isPlayerReady by remember(highlight.id, reloadToken) { mutableStateOf(false) }
    var customFullscreenView by remember(highlight.id, reloadToken) { mutableStateOf<View?>(null) }
    var customViewCallback by remember(highlight.id, reloadToken) {
        mutableStateOf<WebChromeClient.CustomViewCallback?>(null)
    }

    BackHandler(enabled = customFullscreenView != null) {
        runCatching { customViewCallback?.onCustomViewHidden() }
        customFullscreenView = null
        customViewCallback = null
    }

    // Auto-hide controls when playing
    LaunchedEffect(controlsVisible, isPlaying, isScrubbing, interactionTick) {
        if (controlsVisible && isPlaying && !isScrubbing) {
            delay(3500L)
            controlsVisible = false
        }
    }

    // Failsafe timeout
    LaunchedEffect(highlight.id, reloadToken, isPageFinished, isPlayerReady) {
        if (isPageFinished || isPlayerReady) {
            delay(1_800L)
            if (isLoadingVideo && !hasLoadError) {
                isLoadingVideo = false
            }
        }
    }

    // Network status check & initial timeout guard
    LaunchedEffect(highlight.id, reloadToken) {
        if (!isDeviceNetworkConnected(context)) {
            isLoadingVideo = false
            hasLoadError = true
            errorMessage = "You appear offline. Check your connection and tap Reload."
        } else {
            delay(8_000L)
            if (isLoadingVideo && !hasLoadError) {
                isLoadingVideo = false
            }
        }
    }

    val evalWebJs: (String) -> Unit = { script ->
        runCatching { webViewRef?.evaluateJavascript(script, null) }
    }

    val togglePlay: () -> Unit = {
        interactionTick++
        if (hasEnded) {
            hasEnded = false
            isPlaying = true
            currentPositionSeconds = 0f
            evalWebJs("window.silverscreenSeek && window.silverscreenSeek(0);")
            evalWebJs("window.silverscreenPlay && window.silverscreenPlay();")
        } else if (isPlaying) {
            isPlaying = false
            evalWebJs("window.silverscreenPause && window.silverscreenPause();")
        } else {
            isPlaying = true
            evalWebJs("window.silverscreenPlay && window.silverscreenPlay();")
        }
    }

    val seekBy: (Float) -> Unit = { delta ->
        interactionTick++
        val target = ((if (isScrubbing) scrubPosition else currentPositionSeconds) + delta)
            .coerceIn(0f, if (durationSeconds > 0f) durationSeconds else 9999f)
        currentPositionSeconds = target
        evalWebJs("window.silverscreenSeek && window.silverscreenSeek($target);")
    }

    val toggleMute: () -> Unit = {
        interactionTick++
        val nextMute = !isMuted
        isMuted = nextMute
        evalWebJs("window.silverscreenMute && window.silverscreenMute($nextMute);")
    }

    Box(
        modifier = modifier
            .background(PrimaryBackground)
            .testTag("highlight_custom_player_container"),
        contentAlignment = Alignment.Center
    ) {
        if (embedHtml.isBlank()) {
            Text(
                text = "Match highlight stream unavailable",
                style = MaterialTheme.typography.bodyMedium,
                color = PrimaryText,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(16.dp)
            )
        } else {
            key(highlight.id, reloadToken) {
                var isViewportDisposed by remember { mutableStateOf(false) }

                DisposableEffect(highlight.id, reloadToken) {
                    RadioAudioManager.stop()
                    onDispose {
                        isViewportDisposed = true
                        mainHandler.removeCallbacksAndMessages(null)
                        runCatching { customViewCallback?.onCustomViewHidden() }
                        customFullscreenView = null
                        customViewCallback = null
                        webViewRef = null
                    }
                }

                AndroidView(
                    factory = { ctx ->
                        runCatching {
                            WebView(ctx).apply {
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                                setLayerType(View.LAYER_TYPE_NONE, null)
                                setBackgroundColor(AndroidColor.TRANSPARENT)

                                runCatching {
                                    val cookieManager = CookieManager.getInstance()
                                    cookieManager.setAcceptCookie(true)
                                    cookieManager.setAcceptThirdPartyCookies(this, true)
                                }

                                settings.apply {
                                    javaScriptEnabled = true
                                    domStorageEnabled = true
                                    databaseEnabled = true
                                    mediaPlaybackRequiresUserGesture = false
                                    mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                                    loadsImagesAutomatically = true
                                    useWideViewPort = true
                                    loadWithOverviewMode = true
                                    javaScriptCanOpenWindowsAutomatically = false
                                    builtInZoomControls = false
                                    displayZoomControls = false
                                    userAgentString =
                                        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
                                }

                                val bridge = HighlightPlayerJsBridge(
                                    mainHandler = mainHandler,
                                    onReady = {
                                        if (isViewportDisposed) return@HighlightPlayerJsBridge
                                        isPlayerReady = true
                                        isLoadingVideo = false
                                    },
                                    onIframeLoad = {
                                        if (isViewportDisposed) return@HighlightPlayerJsBridge
                                        isPageFinished = true
                                        loadingStatusText = "Starting video..."
                                    },
                                    onStateChange = { ytState ->
                                        if (isViewportDisposed) return@HighlightPlayerJsBridge
                                        when (ytState) {
                                            1 -> {
                                                isPlaying = true
                                                hasEnded = false
                                                isLoadingVideo = false
                                                hasLoadError = false
                                            }
                                            2 -> {
                                                isPlaying = false
                                                isLoadingVideo = false
                                            }
                                            3 -> {
                                                isLoadingVideo = true
                                                loadingStatusText = "Buffering highlight..."
                                            }
                                            0 -> {
                                                isPlaying = false
                                                hasEnded = true
                                                controlsVisible = true
                                                isLoadingVideo = false
                                            }
                                            5 -> {
                                                isLoadingVideo = false
                                            }
                                            -1 -> {
                                                loadingStatusText = "Loading stream..."
                                            }
                                        }
                                    },
                                    onTimeUpdate = { curr, dur ->
                                        if (isViewportDisposed) return@HighlightPlayerJsBridge
                                        if (!isScrubbing) {
                                            currentPositionSeconds = curr
                                            if (dur > 0f) {
                                                durationSeconds = dur
                                            }
                                        }
                                    },
                                    onError = { code ->
                                        if (isViewportDisposed) return@HighlightPlayerJsBridge
                                        isLoadingVideo = false
                                        hasLoadError = true
                                        errorMessage = when (code) {
                                            2, 5 -> "Video stream format could not initialize."
                                            100 -> "This match clip is no longer available."
                                            101, 150 -> "Clip playback restricted by broadcaster."
                                            else -> "Unable to load match highlight (error $code)."
                                        }
                                    }
                                )
                                addJavascriptInterface(bridge, "SilverScreenBridge")

                                val transparentPoster = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
                                webChromeClient = object : WebChromeClient() {
                                    override fun getDefaultVideoPoster(): Bitmap = transparentPoster

                                    override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                        if (isViewportDisposed) return
                                        loadingProgress = newProgress
                                        if (newProgress < 100 && !isPlayerReady) {
                                            loadingStatusText = "Loading video ($newProgress%)..."
                                        }
                                    }

                                    override fun onShowCustomView(
                                        view: View?,
                                        callback: CustomViewCallback?
                                    ) {
                                        if (isViewportDisposed || view == null) {
                                            runCatching { callback?.onCustomViewHidden() }
                                            return
                                        }
                                        runCatching { customViewCallback?.onCustomViewHidden() }
                                        customFullscreenView = view
                                        customViewCallback = callback
                                    }

                                    override fun onHideCustomView() {
                                        customFullscreenView = null
                                        customViewCallback = null
                                    }
                                }

                                webViewClient = object : WebViewClient() {
                                    override fun onPageStarted(
                                        view: WebView?,
                                        url: String?,
                                        favicon: Bitmap?
                                    ) {
                                        if (isViewportDisposed) return
                                        isLoadingVideo = true
                                        hasLoadError = false
                                        loadingStatusText = "Connecting stream..."
                                    }

                                    override fun onPageFinished(view: WebView?, url: String?) {
                                        if (!isViewportDisposed) {
                                            isPageFinished = true
                                        }
                                    }

                                    override fun onReceivedError(
                                        view: WebView?,
                                        request: WebResourceRequest?,
                                        error: WebResourceError?
                                    ) {
                                        if (!isViewportDisposed && request?.isForMainFrame == true) {
                                            isLoadingVideo = false
                                            hasLoadError = true
                                            errorMessage = error?.description?.toString()
                                                ?.ifBlank { "Network error loading highlight." }
                                                ?: "Network error loading highlight."
                                        }
                                    }

                                    override fun shouldOverrideUrlLoading(
                                        view: WebView?,
                                        request: WebResourceRequest?
                                    ): Boolean {
                                        val targetUrl = request?.url?.toString().orEmpty()
                                        if (targetUrl.startsWith("https://www.youtube-nocookie.com") ||
                                            targetUrl.startsWith("https://www.youtube.com/embed") ||
                                            targetUrl.contains("googlevideo.com")
                                        ) {
                                            return false
                                        }
                                        return true
                                    }
                                }

                                loadDataWithBaseURL(
                                    "https://localhost",
                                    embedHtml,
                                    "text/html",
                                    "UTF-8",
                                    null
                                )
                                onResume()
                                webViewRef = this
                            }
                        }.getOrElse {
                            isLoadingVideo = false
                            hasLoadError = true
                            errorMessage = "Video web player is temporarily unavailable on this device. Tap Retry."
                            View(ctx)
                        }
                    },
                    onRelease = { view ->
                        if (view is WebView) {
                            runCatching {
                                view.stopLoading()
                                view.removeJavascriptInterface("SilverScreenBridge")
                                view.webChromeClient = WebChromeClient()
                                view.webViewClient = WebViewClient()
                                view.clearHistory()
                                view.loadUrl("about:blank")
                                view.onPause()
                                (view.parent as? ViewGroup)?.removeView(view)
                                view.removeAllViews()
                                view.destroy()
                            }
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Native HTML5 fallback container
            customFullscreenView?.let { fsView ->
                AndroidView(
                    factory = { ctx ->
                        FrameLayout(ctx).apply {
                            setBackgroundColor(AndroidColor.BLACK)
                            (fsView.parent as? ViewGroup)?.removeView(fsView)
                            addView(
                                fsView,
                                FrameLayout.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                            )
                        }
                    },
                    onRelease = { container ->
                        runCatching { container.removeAllViews() }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Clickable overlay that intercepts touch and toggles custom SilverScreen player controls
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        controlsVisible = !controlsVisible
                        interactionTick++
                    }
            )

            // Custom SilverScreen Player Controls Overlay
            AnimatedVisibility(
                visible = controlsVisible && !hasLoadError,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.fillMaxSize()
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    // Top Bar HUD
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.TopCenter)
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(PrimaryBackground.copy(alpha = 0.88f), Color.Transparent)
                                )
                            )
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = highlight.competition.ifBlank { "MATCH HIGHLIGHT" }.uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = LiveGreen,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = highlight.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = PrimaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = LiveGreenContainer,
                            border = BorderStroke(1.dp, LiveGreen.copy(alpha = 0.7f))
                        ) {
                            Text(
                                text = "SILVERSCREEN HD",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 9.sp,
                                color = LiveGreen,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                            )
                        }
                    }

                    // Center Action Controls (-10s, Play/Pause/Replay, +10s)
                    Row(
                        modifier = Modifier.align(Alignment.Center),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(28.dp)
                    ) {
                        Surface(
                            onClick = { seekBy(-10f) },
                            shape = CircleShape,
                            color = PrimaryBackground.copy(alpha = 0.72f),
                            border = BorderStroke(1.dp, PrimaryText.copy(alpha = 0.3f)),
                            modifier = Modifier.size(46.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(
                                        imageVector = FontAwesomeIcons.Solid.Undo,
                                        contentDescription = "Rewind 10 seconds",
                                        tint = PrimaryText,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "10s",
                                        fontSize = 9.sp,
                                        color = PrimaryText,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        Surface(
                            onClick = togglePlay,
                            shape = CircleShape,
                            color = LiveGreen,
                            modifier = Modifier
                                .size(62.dp)
                                .testTag("highlight_custom_play_pause")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = when {
                                        hasEnded -> FontAwesomeIcons.Solid.SyncAlt
                                        isPlaying -> FontAwesomeIcons.Solid.Pause
                                        else -> FontAwesomeIcons.Solid.Play
                                    },
                                    contentDescription = if (isPlaying) "Pause" else "Play",
                                    tint = PrimaryBackground,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }

                        Surface(
                            onClick = { seekBy(10f) },
                            shape = CircleShape,
                            color = PrimaryBackground.copy(alpha = 0.72f),
                            border = BorderStroke(1.dp, PrimaryText.copy(alpha = 0.3f)),
                            modifier = Modifier.size(46.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(
                                        imageVector = FontAwesomeIcons.Solid.Redo,
                                        contentDescription = "Forward 10 seconds",
                                        tint = PrimaryText,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "10s",
                                        fontSize = 9.sp,
                                        color = PrimaryText,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }

                    // Bottom Bar Controls (Timeline Scrubber, Time, Mute, Fullscreen)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.BottomCenter)
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(Color.Transparent, PrimaryBackground.copy(alpha = 0.92f))
                                )
                            )
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(0.dp)
                    ) {
                        val displayPos = if (isScrubbing) scrubPosition else currentPositionSeconds
                        val maxDuration = if (durationSeconds > 0f) durationSeconds else 1f

                        Slider(
                            value = displayPos.coerceIn(0f, maxDuration),
                            onValueChange = { newVal ->
                                isScrubbing = true
                                scrubPosition = newVal
                                interactionTick++
                            },
                            onValueChangeFinished = {
                                isScrubbing = false
                                currentPositionSeconds = scrubPosition
                                evalWebJs("window.silverscreenSeek && window.silverscreenSeek($scrubPosition);")
                                interactionTick++
                            },
                            valueRange = 0f..maxDuration,
                            colors = SliderDefaults.colors(
                                thumbColor = LiveGreen,
                                activeTrackColor = LiveGreen,
                                inactiveTrackColor = PrimaryText.copy(alpha = 0.25f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(26.dp)
                                .testTag("highlight_custom_slider")
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                IconButton(
                                    onClick = togglePlay,
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isPlaying) FontAwesomeIcons.Solid.Pause else FontAwesomeIcons.Solid.Play,
                                        contentDescription = if (isPlaying) "Pause" else "Play",
                                        tint = PrimaryText,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }

                                Text(
                                    text = "${formatHighlightDuration(displayPos)} / ${formatHighlightDuration(durationSeconds)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = PrimaryText,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                IconButton(
                                    onClick = toggleMute,
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isMuted) FontAwesomeIcons.Solid.VolumeMute else FontAwesomeIcons.Solid.VolumeUp,
                                        contentDescription = if (isMuted) "Unmute" else "Mute",
                                        tint = if (isMuted) LiveGreen else PrimaryText,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }

                                if (onToggleFullscreen != null) {
                                    IconButton(
                                        onClick = onToggleFullscreen,
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isFullscreen) FontAwesomeIcons.Solid.Compress else FontAwesomeIcons.Solid.Expand,
                                            contentDescription = if (isFullscreen) "Exit Fullscreen" else "Fullscreen",
                                            tint = LiveGreen,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Non-obstructive CircularProgressIndicator loading badge
            if (isLoadingVideo && !hasLoadError) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = SecondaryBackground.copy(alpha = 0.9f),
                    border = BorderStroke(1.dp, LiveGreen.copy(alpha = 0.6f)),
                    modifier = Modifier.testTag("highlight_loading_pill")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(
                            color = LiveGreen,
                            strokeWidth = 3.dp,
                            modifier = Modifier
                                .size(26.dp)
                                .testTag("highlight_loading_indicator")
                        )
                        Text(
                            text = loadingStatusText,
                            style = MaterialTheme.typography.labelLarge,
                            color = PrimaryText,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            // Error recovery state
            if (hasLoadError) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = SecondaryBackground.copy(alpha = 0.94f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.7f)),
                    modifier = Modifier.padding(16.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = FontAwesomeIcons.Solid.ExclamationTriangle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = errorMessage.ifBlank { "Unable to stream this highlight right now." },
                            style = MaterialTheme.typography.bodySmall,
                            color = PrimaryText,
                            textAlign = TextAlign.Center
                        )
                        Button(
                            onClick = onRetry,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = LiveGreen,
                                contentColor = PrimaryBackground
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.height(42.dp)
                        ) {
                            Icon(
                                imageVector = FontAwesomeIcons.Solid.SyncAlt,
                                contentDescription = null,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Retry Stream", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun HighlightPlayerDialog(
    highlight: FootballHighlight,
    onDismiss: () -> Unit
) {
    var isFullscreen by remember { mutableStateOf(false) }
    var reloadToken by remember { mutableIntStateOf(0) }

    BackHandler {
        if (isFullscreen) {
            isFullscreen = false
        } else {
            onDismiss()
        }
    }

    Dialog(
        onDismissRequest = {
            if (isFullscreen) isFullscreen = false else onDismiss()
        },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = !isFullscreen
        )
    ) {
        Surface(
            shape = if (isFullscreen) RoundedCornerShape(0.dp) else RoundedCornerShape(18.dp),
            color = CardSurface,
            border = if (isFullscreen) null else BorderStroke(1.dp, CharcoalBorder),
            modifier = if (isFullscreen) {
                Modifier.fillMaxSize()
            } else {
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 16.dp)
            }
        ) {
            Column(
                modifier = if (isFullscreen) Modifier.fillMaxSize() else Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 8.dp, top = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = LiveGreenContainer,
                            modifier = Modifier.size(34.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = FontAwesomeIcons.Solid.Video,
                                    contentDescription = null,
                                    tint = LiveGreen,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = highlight.competition,
                                style = MaterialTheme.typography.labelSmall,
                                color = LiveGreen,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = highlight.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = PrimaryText,
                                fontWeight = FontWeight.Bold,
                                maxLines = if (isFullscreen) 1 else 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("highlight_dialog_close")
                    ) {
                        Icon(
                            imageVector = FontAwesomeIcons.Solid.Times,
                            contentDescription = "Close highlight",
                            tint = SecondaryText,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                HighlightWebViewViewport(
                    highlight = highlight,
                    reloadToken = reloadToken,
                    onRetry = { reloadToken++ },
                    isFullscreen = isFullscreen,
                    onToggleFullscreen = { isFullscreen = !isFullscreen },
                    modifier = if (isFullscreen) {
                        Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    } else {
                        Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                    }
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = FontAwesomeIcons.Solid.CheckCircle,
                        contentDescription = null,
                        tint = LiveGreen,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = "${highlight.sourceName} • Verified Official Broadcast",
                        style = MaterialTheme.typography.labelSmall,
                        color = SecondaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = { reloadToken++ },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, CharcoalBorder),
                        modifier = Modifier
                            .weight(0.9f)
                            .height(48.dp)
                            .testTag("highlight_reload_button")
                    ) {
                        Icon(
                            imageVector = FontAwesomeIcons.Solid.SyncAlt,
                            contentDescription = "Reload",
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Reload")
                    }

                    Button(
                        onClick = { isFullscreen = !isFullscreen },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = LiveGreen,
                            contentColor = PrimaryBackground
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1.5f)
                            .height(48.dp)
                            .testTag("highlight_fullscreen_toggle")
                    ) {
                        Icon(
                            imageVector = if (isFullscreen) {
                                FontAwesomeIcons.Solid.Compress
                            } else {
                                FontAwesomeIcons.Solid.Expand
                            },
                            contentDescription = null,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isFullscreen) "Exit Fullscreen" else "Fullscreen In-App",
                            fontWeight = FontWeight.Bold
                        )
                    }

                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, CharcoalBorder),
                        modifier = Modifier
                            .weight(0.9f)
                            .height(48.dp)
                            .testTag("highlight_close_button")
                    ) {
                        Text("Close")
                    }
                }
            }
        }
    }
}
