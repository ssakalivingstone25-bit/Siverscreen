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
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.repository.FootballHighlightsParser
import com.example.model.FootballHighlight
import com.example.player.RadioAudioManager
import com.example.ui.theme.EmeraldMatch
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.CheckCircle
import compose.icons.fontawesomeicons.solid.Compress
import compose.icons.fontawesomeicons.solid.ExclamationTriangle
import compose.icons.fontawesomeicons.solid.Expand
import compose.icons.fontawesomeicons.solid.SyncAlt
import compose.icons.fontawesomeicons.solid.Times
import compose.icons.fontawesomeicons.solid.Video
import kotlinx.coroutines.delay

internal class HighlightPlayerJsBridge(
    private val mainHandler: Handler,
    private val onReady: () -> Unit,
    private val onIframeLoad: () -> Unit,
    private val onStateChange: (Int) -> Unit,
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

/**
 * Unclipped, hardware-overlay-safe WebView video viewport for football highlights.
 *
 * Key properties preventing the "black box over video while audio plays" issue:
 * 1. Does NOT force View.LAYER_TYPE_HARDWARE on the WebView (keeps default View.LAYER_TYPE_NONE
 *    so Chromium's video SurfaceControl / SurfaceTexture composites cleanly into the window).
 * 2. Sets WebView background to TRANSPARENT so Chromium's transparent video hole-punch never
 *    paints solid black over the video frame.
 * 3. Must NOT be wrapped in RoundedCornerShape / Modifier.clip(...) outline clipping.
 * 4. Overrides getDefaultVideoPoster() with a 1x1 transparent Bitmap and handles
 *    onShowCustomView/onHideCustomView for native HTML5 fullscreen.
 * 5. Tracks real network + YouTube IFrame player state to display a non-obstructive
 *    CircularProgressIndicator loading pill only while video content is loading or buffering.
 */
@SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
@Composable
fun HighlightWebViewViewport(
    highlight: FootballHighlight,
    reloadToken: Int,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val embedHtml = remember(highlight.id) {
        FootballHighlightsParser.buildEmbedHtml(highlight)
    }

    var isLoadingVideo by remember(highlight.id, reloadToken) { mutableStateOf(true) }
    var loadingProgress by remember(highlight.id, reloadToken) { mutableIntStateOf(0) }
    var loadingStatusText by remember(highlight.id, reloadToken) {
        mutableStateOf(
            if (isDeviceNetworkConnected(context)) "Connecting stream..." else "No internet connection"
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
        customViewCallback?.onCustomViewHidden()
        customFullscreenView = null
        customViewCallback = null
    }

    // Failsafe timeout: once the page finishes loading, ensure no loading badge stays stuck
    // over a playing video if an embed doesn't emit YouTube postMessage states.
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

    Box(
        modifier = modifier.background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        if (embedHtml.isBlank()) {
            Text(
                text = "Match highlight stream unavailable",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White,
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
                                // CRITICAL: Keep default LAYER_TYPE_NONE so Chromium video hole-punching
                                // composites hardware video frames instead of painting black over audio.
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
                                            1, 2, 0, 5 -> {
                                                // PLAYING (1), PAUSED (2), ENDED (0), CUED (5)
                                                isLoadingVideo = false
                                                hasLoadError = false
                                            }
                                            3 -> {
                                                // BUFFERING (3)
                                                isLoadingVideo = true
                                                loadingStatusText = "Buffering highlight..."
                                            }
                                            -1 -> {
                                                // UNSTARTED
                                                loadingStatusText = "Loading stream..."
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
                                            callback?.onCustomViewHidden()
                                            return
                                        }
                                        customViewCallback?.onCustomViewHidden()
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
                                        // Keep all playback strictly inside the app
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

            // Native HTML5 custom fullscreen container when YouTube fullscreen control is tapped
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

            // Non-obstructive CircularProgressIndicator loading badge while connecting or buffering
            if (isLoadingVideo && !hasLoadError) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xCC0B1120),
                    border = BorderStroke(1.dp, EmeraldMatch.copy(alpha = 0.6f)),
                    modifier = Modifier.testTag("highlight_loading_pill")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(
                            color = EmeraldMatch,
                            strokeWidth = 3.dp,
                            modifier = Modifier
                                .size(26.dp)
                                .testTag("highlight_loading_indicator")
                        )
                        Text(
                            text = loadingStatusText,
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            // Error recovery state
            if (hasLoadError) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xE60B1120),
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
                            color = Color.White,
                            textAlign = TextAlign.Center
                        )
                        Button(
                            onClick = onRetry,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = EmeraldMatch,
                                contentColor = Color.Black
                            ),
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
        // NOTE: Do NOT wrap HighlightWebViewViewport in a rounded/clipped Surface!
        // Outline clipping an AndroidView(WebView) hides video frames behind black.
        Box(
            modifier = if (isFullscreen) {
                Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surface)
            } else {
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 16.dp)
                    .background(MaterialTheme.colorScheme.surface)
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
                            color = EmeraldMatch.copy(alpha = 0.15f),
                            modifier = Modifier.size(34.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = FontAwesomeIcons.Solid.Video,
                                    contentDescription = null,
                                    tint = EmeraldMatch,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = highlight.competition,
                                style = MaterialTheme.typography.labelSmall,
                                color = EmeraldMatch,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = highlight.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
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
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                HighlightWebViewViewport(
                    highlight = highlight,
                    reloadToken = reloadToken,
                    onRetry = { reloadToken++ },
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
                        tint = EmeraldMatch,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = "${highlight.sourceName} • Verified Official Broadcast",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                            containerColor = EmeraldMatch,
                            contentColor = Color.Black
                        ),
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
