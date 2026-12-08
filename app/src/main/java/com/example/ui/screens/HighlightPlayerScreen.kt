package com.example.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import coil.compose.SubcomposeAsyncImage
import com.example.data.repository.NewsRepository
import com.example.model.FootballHighlight
import com.example.ui.components.HighlightWebViewViewport
import com.example.ui.components.SilverScreenBadge
import com.example.ui.components.SilverScreenBadgeStyle
import com.example.ui.theme.CardSurface
import com.example.ui.theme.CharcoalBorder
import com.example.ui.theme.LiveGreen
import com.example.ui.theme.PrimaryBackground
import com.example.ui.theme.PrimaryText
import com.example.ui.theme.SecondaryBackground
import com.example.ui.theme.SecondaryText
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.ArrowLeft
import compose.icons.fontawesomeicons.solid.CheckCircle
import compose.icons.fontawesomeicons.solid.Compress
import compose.icons.fontawesomeicons.solid.Expand
import compose.icons.fontawesomeicons.solid.Play
import compose.icons.fontawesomeicons.solid.SyncAlt

@Composable
fun HighlightPlayerScreen(
    initialHighlight: FootballHighlight,
    relatedHighlights: List<FootballHighlight>,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val view = LocalView.current
    val activity = remember(context) { context.findHighlightHostActivity() }

    var activeHighlight by remember(initialHighlight.id) { mutableStateOf(initialHighlight) }
    var isFullscreen by remember { mutableStateOf(false) }
    var reloadToken by remember { mutableIntStateOf(0) }

    DisposableEffect(isFullscreen) {
        activity?.let { act ->
            if (!act.isFinishing && !act.isDestroyed) {
                runCatching {
                    val controller = WindowCompat.getInsetsController(act.window, view)
                    controller.systemBarsBehavior =
                        WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    if (isFullscreen) {
                        act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                        controller.hide(WindowInsetsCompat.Type.systemBars())
                    } else {
                        act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                        controller.show(WindowInsetsCompat.Type.systemBars())
                    }
                }
            }
        }
        onDispose { }
    }

    DisposableEffect(Unit) {
        onDispose {
            activity?.let { act ->
                if (!act.isFinishing && !act.isDestroyed) {
                    runCatching {
                        act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                        val controller = WindowCompat.getInsetsController(act.window, view)
                        controller.show(WindowInsetsCompat.Type.systemBars())
                    }
                }
            }
        }
    }

    BackHandler {
        if (isFullscreen) {
            isFullscreen = false
        } else {
            onBack()
        }
    }

    if (isFullscreen) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .background(PrimaryBackground)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SecondaryBackground.copy(alpha = 0.9f))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    IconButton(
                        onClick = { isFullscreen = false },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = FontAwesomeIcons.Solid.ArrowLeft,
                            contentDescription = "Exit fullscreen",
                            tint = PrimaryText,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Text(
                        text = activeHighlight.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = PrimaryText,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    IconButton(
                        onClick = { reloadToken++ },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = FontAwesomeIcons.Solid.SyncAlt,
                            contentDescription = "Reload video",
                            tint = LiveGreen,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                    IconButton(
                        onClick = { isFullscreen = false },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("highlight_exit_fullscreen")
                    ) {
                        Icon(
                            imageVector = FontAwesomeIcons.Solid.Compress,
                            contentDescription = "Normal view",
                            tint = LiveGreen,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            HighlightWebViewViewport(
                highlight = activeHighlight,
                reloadToken = reloadToken,
                onRetry = { reloadToken++ },
                isFullscreen = true,
                onToggleFullscreen = { isFullscreen = false },
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            )
        }
    } else {
        Column(
            modifier = modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("highlight_screen_back")
                    ) {
                        Icon(
                            imageVector = FontAwesomeIcons.Solid.ArrowLeft,
                            contentDescription = "Back to Football",
                            tint = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = activeHighlight.competition,
                            style = MaterialTheme.typography.labelSmall,
                            color = LiveGreen,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = activeHighlight.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = PrimaryText,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                SilverScreenBadge(
                    text = "IN-APP HD",
                    style = SilverScreenBadgeStyle.HD
                )
            }

            // Unclipped 16:9 WebView player directly inside the main Activity window
            HighlightWebViewViewport(
                highlight = activeHighlight,
                reloadToken = reloadToken,
                onRetry = { reloadToken++ },
                isFullscreen = false,
                onToggleFullscreen = { isFullscreen = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
            )

            // Action strip & Up Next list
            val upNextList = remember(activeHighlight.id, relatedHighlights) {
                relatedHighlights
                    .distinctBy { it.id }
                    .filter { it.id != activeHighlight.id }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item(key = "active_highlight_details") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = activeHighlight.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onBackground
                        )

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = FontAwesomeIcons.Solid.CheckCircle,
                                contentDescription = null,
                                tint = LiveGreen,
                                modifier = Modifier.size(14.dp)
                            )
                            val timeLabel = if (activeHighlight.publishedAtMillis > 0L) {
                                " • ${NewsRepository.formatRelativeTime(activeHighlight.publishedAtMillis)}"
                            } else {
                                ""
                            }
                            Text(
                                text = "${activeHighlight.sourceName} • Official Highlight$timeLabel",
                                style = MaterialTheme.typography.labelMedium,
                                color = SecondaryText
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = { reloadToken++ },
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, CharcoalBorder),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("highlight_screen_reload")
                            ) {
                                Icon(
                                    imageVector = FontAwesomeIcons.Solid.SyncAlt,
                                    contentDescription = "Reload",
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Reload")
                            }

                            Button(
                                onClick = { isFullscreen = true },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = LiveGreen,
                                    contentColor = PrimaryBackground
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1.4f)
                                    .height(48.dp)
                                    .testTag("highlight_screen_fullscreen")
                            ) {
                                Icon(
                                    imageVector = FontAwesomeIcons.Solid.Expand,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Fullscreen", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                if (upNextList.isNotEmpty()) {
                    item(key = "up_next_header") {
                        Text(
                            text = "Up Next Highlights",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = PrimaryText,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }

                    items(upNextList.distinctBy { it.id }, key = { it.id }) { item ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    activeHighlight = item
                                    reloadToken++
                                }
                                .testTag("highlight_up_next_${item.id}"),
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = CardSurface),
                            border = BorderStroke(1.dp, CharcoalBorder)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(120.dp)
                                        .height(68.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(PrimaryBackground),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (item.thumbnailUrl.isNotBlank()) {
                                        SubcomposeAsyncImage(
                                            model = item.thumbnailUrl,
                                            contentDescription = item.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                    Surface(
                                        shape = CircleShape,
                                        color = PrimaryBackground.copy(alpha = 0.78f),
                                        modifier = Modifier.size(30.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = FontAwesomeIcons.Solid.Play,
                                                contentDescription = null,
                                                tint = LiveGreen,
                                                modifier = Modifier.size(11.dp)
                                            )
                                        }
                                    }
                                }

                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = item.competition,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = LiveGreen,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = PrimaryText,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = item.sourceName,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SecondaryText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private tailrec fun Context.findHighlightHostActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findHighlightHostActivity()
    else -> null
}
