package com.example.ui.components

import android.annotation.SuppressLint
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.model.FootballHighlight
import com.example.player.RadioAudioManager
import com.example.ui.theme.EmeraldMatch
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.Expand
import compose.icons.fontawesomeicons.solid.Times
import compose.icons.fontawesomeicons.solid.Video

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun HighlightPlayerDialog(
    highlight: FootballHighlight,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var isFullscreen by remember { mutableStateOf(false) }

    DisposableEffect(highlight.id) {
        RadioAudioManager.stop()
        onDispose { }
    }

    val resolvedEmbedUrl = remember(highlight.id, highlight.embedUrl, highlight.videoPageUrl) {
        when {
            highlight.embedUrl.isNotBlank() -> highlight.embedUrl
            highlight.videoPageUrl.contains("youtube.com/watch?v=") -> {
                val vId = highlight.videoPageUrl.substringAfter("watch?v=").substringBefore("&")
                if (vId.isNotBlank()) "https://www.youtube.com/embed/$vId?autoplay=1&rel=0&playsinline=1" else highlight.videoPageUrl
            }
            highlight.videoPageUrl.contains("youtu.be/") -> {
                val vId = highlight.videoPageUrl.substringAfter("youtu.be/").substringBefore("?")
                if (vId.isNotBlank()) "https://www.youtube.com/embed/$vId?autoplay=1&rel=0&playsinline=1" else highlight.videoPageUrl
            }
            else -> highlight.videoPageUrl
        }
    }

    val embedHtmlWrapper = remember(highlight.id, highlight.embedHtml, resolvedEmbedUrl) {
        when {
            resolvedEmbedUrl.isNotBlank() -> """
                <!DOCTYPE html>
                <html>
                  <head>
                    <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no"/>
                    <style>
                      html, body { margin:0; padding:0; background:#000; height:100%; width:100%; overflow:hidden; }
                      iframe { border:0; width:100%; height:100%; }
                    </style>
                  </head>
                  <body>
                    <iframe src="$resolvedEmbedUrl" allowfullscreen allow="autoplay; encrypted-media; picture-in-picture"></iframe>
                  </body>
                </html>
            """.trimIndent()
            highlight.embedHtml.isNotBlank() -> """
                <!DOCTYPE html>
                <html>
                  <head>
                    <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no"/>
                    <style>
                      html, body { margin:0; padding:0; background:#000; height:100%; width:100%; overflow:hidden; }
                      iframe, div { width:100% !important; height:100% !important; }
                    </style>
                  </head>
                  <body>${highlight.embedHtml}</body>
                </html>
            """.trimIndent()
            else -> ""
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = !isFullscreen
        )
    ) {
        Surface(
            modifier = if (isFullscreen) {
                Modifier.fillMaxSize()
            } else {
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            },
            shape = if (isFullscreen) RoundedCornerShape(0.dp) else RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            border = if (isFullscreen) null else BorderStroke(1.dp, EmeraldMatch.copy(alpha = 0.55f))
        ) {
            Column(
                modifier = if (isFullscreen) Modifier.fillMaxSize() else Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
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
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = FontAwesomeIcons.Solid.Video,
                            contentDescription = null,
                            tint = EmeraldMatch,
                            modifier = Modifier.size(16.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = highlight.competition,
                                style = MaterialTheme.typography.labelSmall,
                                color = EmeraldMatch,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = highlight.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.Bold,
                                maxLines = 2,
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
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                Box(
                    modifier = if (isFullscreen) {
                        Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .background(Color.Black)
                    } else {
                        Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                            .background(Color.Black)
                    }
                ) {
                    if (embedHtmlWrapper.isNotBlank()) {
                        AndroidView(
                            factory = { ctx ->
                                WebView(ctx).apply {
                                    settings.javaScriptEnabled = true
                                    settings.domStorageEnabled = true
                                    settings.databaseEnabled = true
                                    settings.mediaPlaybackRequiresUserGesture = false
                                    settings.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                                    settings.loadsImagesAutomatically = true
                                    settings.useWideViewPort = true
                                    settings.loadWithOverviewMode = true
                                    settings.javaScriptCanOpenWindowsAutomatically = true
                                    webChromeClient = WebChromeClient()
                                    webViewClient = object : WebViewClient() {
                                        override fun shouldOverrideUrlLoading(
                                            view: WebView?,
                                            request: WebResourceRequest?
                                        ): Boolean {
                                            val u = request?.url?.toString().orEmpty()
                                            // Keep all highlight video playback strictly inside the in-app WebView
                                            return false
                                        }
                                    }
                                    loadDataWithBaseURL(
                                        "https://www.youtube.com",
                                        embedHtmlWrapper,
                                        "text/html",
                                        "UTF-8",
                                        null
                                    )
                                }
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Highlight stream unavailable",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Text("Close")
                    }
                    Button(
                        onClick = { isFullscreen = !isFullscreen },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = EmeraldMatch,
                            contentColor = Color.Black
                        ),
                        modifier = Modifier
                            .weight(1.4f)
                            .height(48.dp)
                            .testTag("highlight_fullscreen_toggle")
                    ) {
                        Icon(
                            imageVector = FontAwesomeIcons.Solid.Expand,
                            contentDescription = null,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isFullscreen) "Normal View" else "Fullscreen In-App", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
