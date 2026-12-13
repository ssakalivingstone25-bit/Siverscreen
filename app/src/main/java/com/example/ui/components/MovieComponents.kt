package com.example.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import com.example.R
import com.example.model.MovieRatingStats
import com.example.model.MovieStats
import com.example.model.PublishedMovie
import com.example.model.SeriesSummary
import com.example.ui.theme.CardSurface
import com.example.ui.theme.CharcoalBorder
import com.example.ui.theme.EditorialSerifFontFamily
import com.example.ui.theme.ElevatedSurface
import com.example.ui.theme.ErrorContainer
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.LiveGreen
import com.example.ui.theme.PrimaryBackground
import com.example.ui.theme.PrimaryGold
import com.example.ui.theme.PrimaryText
import com.example.ui.theme.SecondaryText
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Regular
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.regular.Heart
import compose.icons.fontawesomeicons.solid.Eye
import compose.icons.fontawesomeicons.solid.Film
import compose.icons.fontawesomeicons.solid.Heart
import compose.icons.fontawesomeicons.solid.MicrophoneAlt
import compose.icons.fontawesomeicons.solid.Star
import compose.icons.fontawesomeicons.solid.SyncAlt
import java.util.Locale

@Composable
fun SectionHeader(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .width(3.5.dp)
                        .height(18.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    com.example.ui.theme.PrimaryGold,
                                    com.example.ui.theme.LiveGreen
                                )
                            )
                        )
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall,
                    color = PrimaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = SecondaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 11.5.dp)
                )
            }
        }
        if (trailing != null) {
            Spacer(modifier = Modifier.width(8.dp))
            trailing()
        }
    }
}

@Composable
fun PublishedMoviePosterCard(
    movie: PublishedMovie,
    ratingStats: MovieRatingStats?,
    isFavorite: Boolean,
    onMovieClick: (PublishedMovie) -> Unit,
    onToggleFavorite: (PublishedMovie, Boolean) -> Unit,
    modifier: Modifier = Modifier,
    seriesSummary: SeriesSummary? = null,
    viewCount: Long = 0L
) {
    val posterUrl = movie.effectivePosterUrl
    val hasRatings = (ratingStats?.ratingCount ?: 0) > 0

    Card(
        modifier = modifier
            .testTag("movie_card_${movie.id}")
            .clickable { onMovieClick(movie) },
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = CardSurface),
        border = BorderStroke(1.dp, CharcoalBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(2f / 3f)
                    .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
                    .background(ElevatedSurface)
            ) {
                if (!posterUrl.isNullOrBlank()) {
                    SubcomposeAsyncImage(
                        model = posterUrl,
                        contentDescription = movie.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                        loading = {
                            ShimmerBox(modifier = Modifier.fillMaxSize())
                        },
                        error = {
                            PosterFallback(title = movie.title)
                        }
                    )
                } else {
                    PosterFallback(title = movie.title)
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0.0f to Color.Transparent,
                                0.62f to Color.Transparent,
                                1.0f to PrimaryBackground.copy(alpha = 0.72f)
                            )
                        )
                )

                if (hasRatings) {
                    Surface(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp),
                        shape = RoundedCornerShape(7.dp),
                        color = PrimaryBackground.copy(alpha = 0.9f),
                        border = BorderStroke(1.dp, PrimaryGold.copy(alpha = 0.55f))
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        ) {
                            Icon(
                                imageVector = FontAwesomeIcons.Solid.Star,
                                contentDescription = "Average rating",
                                tint = PrimaryGold,
                                modifier = Modifier.size(10.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = String.format(Locale.US, "%.1f", ratingStats?.averageRating ?: 0.0),
                                style = MaterialTheme.typography.labelSmall,
                                color = PrimaryText,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                } else {
                    SilverScreenBadge(
                        text = "HD",
                        style = SilverScreenBadgeStyle.HD,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp)
                    )
                }

                IconButton(
                    onClick = { onToggleFavorite(movie, isFavorite) },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .minimumInteractiveComponentSize()
                        .padding(2.dp)
                        .testTag("favorite_toggle_${movie.id}")
                ) {
                    Surface(
                        shape = CircleShape,
                        color = PrimaryBackground.copy(alpha = 0.88f),
                        border = BorderStroke(
                            1.dp,
                            if (isFavorite) PrimaryGold.copy(alpha = 0.65f) else CharcoalBorder
                        ),
                        modifier = Modifier.size(34.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isFavorite) FontAwesomeIcons.Solid.Heart else FontAwesomeIcons.Regular.Heart,
                                contentDescription = if (isFavorite) {
                                    stringResource(R.string.action_favorited)
                                } else {
                                    stringResource(R.string.action_add_favorite)
                                },
                                tint = if (isFavorite) PrimaryGold else PrimaryText,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }

                if (movie.vjName.isNotBlank()) {
                    SilverScreenBadge(
                        text = movie.vjName,
                        style = SilverScreenBadgeStyle.VJ_MOVIES,
                        leadingIcon = FontAwesomeIcons.Solid.MicrophoneAlt,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(8.dp)
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 9.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = movie.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = PrimaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = listOfNotNull(
                            movie.releaseYear.takeIf { it.isNotBlank() },
                            movie.formattedRuntime.takeIf { it.isNotBlank() }
                        ).joinToString(" • ").ifBlank { "HD" },
                        style = MaterialTheme.typography.labelSmall,
                        color = SecondaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (viewCount > 0L) {
                        Spacer(modifier = Modifier.width(6.dp))
                        ViewerCountPill(
                            viewCount = viewCount,
                            compact = true,
                            modifier = Modifier.testTag("poster_view_count_${movie.id}")
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun PosterFallback(title: String, modifier: Modifier = Modifier) {
    val accent = MaterialTheme.colorScheme.primary
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        PrimaryBackground,
                        CardSurface,
                        ElevatedSurface
                    )
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width * 0.5f, size.height * 0.42f)
            val maxRadius = size.minDimension * 0.55f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        accent.copy(alpha = 0.16f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = maxRadius
                ),
                center = center,
                radius = maxRadius
            )
            drawCircle(
                color = accent.copy(alpha = 0.14f),
                radius = size.minDimension * 0.34f,
                center = center,
                style = Stroke(width = 1.dp.toPx())
            )
            val inset = 10.dp.toPx()
            val bracket = 12.dp.toPx()
            val strokeW = 1.2.dp.toPx()
            val frameColor = accent.copy(alpha = 0.32f)
            drawLine(frameColor, Offset(inset, inset), Offset(inset + bracket, inset), strokeW)
            drawLine(frameColor, Offset(inset, inset), Offset(inset, inset + bracket), strokeW)
            drawLine(frameColor, Offset(size.width - inset, inset), Offset(size.width - inset - bracket, inset), strokeW)
            drawLine(frameColor, Offset(size.width - inset, inset), Offset(size.width - inset, inset + bracket), strokeW)
            drawLine(frameColor, Offset(inset, size.height - inset), Offset(inset + bracket, size.height - inset), strokeW)
            drawLine(frameColor, Offset(inset, size.height - inset), Offset(inset, size.height - inset - bracket), strokeW)
            drawLine(frameColor, Offset(size.width - inset, size.height - inset), Offset(size.width - inset - bracket, size.height - inset), strokeW)
            drawLine(frameColor, Offset(size.width - inset, size.height - inset), Offset(size.width - inset, size.height - inset - bracket), strokeW)
        }
        Column(
            modifier = Modifier.padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = ElevatedSurface,
                border = BorderStroke(1.dp, accent.copy(alpha = 0.4f)),
                modifier = Modifier.size(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = FontAwesomeIcons.Solid.Film,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Text(
                text = title,
                fontFamily = EditorialSerifFontFamily,
                style = MaterialTheme.typography.titleSmall,
                color = PrimaryText,
                textAlign = TextAlign.Center,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun ShimmerBox(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "shimmer")
    val alpha by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.72f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 850),
            repeatMode = RepeatMode.Reverse
        ),
        label = "shimmer_alpha"
    )
    Box(
        modifier = modifier.background(ElevatedSurface.copy(alpha = alpha))
    )
}

@Composable
fun ErrorStateCard(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        SilverScreenCard(
            cornerRadius = 18.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    shape = CircleShape,
                    color = ErrorContainer,
                    border = BorderStroke(1.dp, ErrorRed.copy(alpha = 0.55f)),
                    modifier = Modifier.size(56.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = FontAwesomeIcons.Solid.Film,
                            contentDescription = null,
                            tint = ErrorRed,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "Unable to Load Movies",
                    style = MaterialTheme.typography.headlineSmall,
                    color = PrimaryText,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = SecondaryText,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(20.dp))
                SilverScreenPrimaryButton(
                    text = stringResource(R.string.action_retry),
                    onClick = onRetry,
                    icon = FontAwesomeIcons.Solid.SyncAlt,
                    modifier = Modifier.testTag("retry_movies_button")
                )
            }
        }
    }
}

@Composable
fun ViewerCountPill(
    viewCount: Long,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    val formatted = MovieStats.formatViewCount(viewCount)
    val countDesc = if (viewCount == 1L) "1 viewer" else "$formatted viewers"
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(7.dp),
        color = PrimaryBackground.copy(alpha = 0.88f),
        border = BorderStroke(1.dp, LiveGreen.copy(alpha = 0.45f))
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(
                horizontal = if (compact) 6.dp else 8.dp,
                vertical = if (compact) 3.dp else 4.dp
            )
        ) {
            Icon(
                imageVector = FontAwesomeIcons.Solid.Eye,
                contentDescription = countDesc,
                tint = LiveGreen,
                modifier = Modifier.size(if (compact) 10.dp else 11.dp)
            )
            Text(
                text = formatted,
                style = if (compact) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelMedium,
                color = PrimaryText,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }
    }
}
