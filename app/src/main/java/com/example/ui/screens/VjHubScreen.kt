package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import com.example.R
import com.example.data.download.DownloadPhase
import com.example.data.download.MovieDownloadState
import com.example.model.MovieRatingStats
import com.example.model.MovieStats
import com.example.model.PublishedMovie
import com.example.model.SeriesSummary
import com.example.model.UiState
import com.example.ui.components.ErrorStateCard
import com.example.ui.components.PosterFallback
import com.example.ui.components.ShimmerBox
import com.example.ui.components.SilverScreenBadge
import com.example.ui.components.SilverScreenBadgeStyle
import com.example.ui.components.SilverScreenEmptyStateCard
import com.example.ui.components.SilverScreenPageHeader
import com.example.ui.components.ViewerCountPill
import com.example.ui.components.WrappingFlowRow
import com.example.ui.theme.CardSurface
import com.example.ui.theme.CharcoalBorder
import com.example.ui.theme.ElevatedSurface
import com.example.ui.theme.GoldContainer
import com.example.ui.theme.LiveGreen
import com.example.ui.theme.PrimaryBackground
import com.example.ui.theme.PrimaryGold
import com.example.ui.theme.PrimaryText
import com.example.ui.theme.SecondaryText
import com.example.ui.theme.SubtleGold
import com.example.ui.viewmodel.VjHubUiModel
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Regular
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.regular.Heart
import compose.icons.fontawesomeicons.solid.CheckCircle
import compose.icons.fontawesomeicons.solid.Download
import compose.icons.fontawesomeicons.solid.Film
import compose.icons.fontawesomeicons.solid.Heart
import compose.icons.fontawesomeicons.solid.MicrophoneAlt
import compose.icons.fontawesomeicons.solid.Play
import compose.icons.fontawesomeicons.solid.Star
import java.util.Locale

@Composable
fun VjHubScreen(
    uiState: UiState<VjHubUiModel>,
    downloads: Map<String, MovieDownloadState>,
    onSelectVj: (String) -> Unit,
    onOpenMovieDetail: (PublishedMovie) -> Unit,
    onWatchMovie: (PublishedMovie) -> Unit,
    onDownloadMovie: (PublishedMovie) -> Unit,
    onPlayDownloadedMovie: (MovieDownloadState) -> Unit,
    onToggleFavorite: (PublishedMovie, Boolean) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    when (uiState) {
        is UiState.Loading -> {
            LazyColumn(
                modifier = modifier
                    .fillMaxSize()
                    .background(PrimaryBackground),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                item {
                    ShimmerBox(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp)
                            .clip(RoundedCornerShape(16.dp))
                    )
                }
                items(3) {
                    ShimmerBox(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp)
                            .clip(RoundedCornerShape(16.dp))
                    )
                }
            }
        }
        is UiState.Error -> ErrorStateCard(
            message = uiState.message,
            onRetry = onRetry,
            modifier = modifier
        )
        is UiState.Success -> {
            val data = uiState.data
            if (data.groups.isEmpty()) {
                Box(
                    modifier = modifier
                        .fillMaxSize()
                        .background(PrimaryBackground)
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    SilverScreenEmptyStateCard(
                        icon = FontAwesomeIcons.Solid.MicrophoneAlt,
                        title = "No VJ Narrators Yet",
                        description = "When movies with a VJ narrator are published to SilverScreen, they will be grouped here for easy streaming and downloading."
                    )
                }
                return
            }

            val selectedGroup = data.groups.firstOrNull {
                it.vjName.equals(data.selectedVjName, ignoreCase = true)
            } ?: data.groups.first()

            LazyColumn(
                modifier = modifier
                    .fillMaxSize()
                    .background(PrimaryBackground),
                contentPadding = PaddingValues(top = 12.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item(key = "vj_header") {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        SilverScreenPageHeader(
                            title = "VJ Narrators",
                            subtitle = "Active: ${selectedGroup.vjName} (${selectedGroup.movies.size} ${if (selectedGroup.movies.size == 1) "title" else "titles"})",
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(data.groups.distinctBy { it.vjName }, key = { it.vjName }) { group ->
                                val active = group.vjName.equals(selectedGroup.vjName, ignoreCase = true)
                                VjChipCard(
                                    vjName = group.vjName,
                                    movieCount = group.movies.size,
                                    selected = active,
                                    onClick = { onSelectVj(group.vjName) }
                                )
                            }
                        }

                        val ratedStats = selectedGroup.movies
                            .mapNotNull { data.ratingStatsByMovieId[it.id] }
                            .filter { it.ratingCount > 0 }
                        val totalRatings = ratedStats.sumOf { it.ratingCount }
                        val weightedAvg = if (totalRatings > 0) {
                            ratedStats.sumOf { it.averageRating * it.ratingCount } / totalRatings
                        } else null
                        val seriesCount = selectedGroup.movies.count { it.isSeries }
                        val totalViews = selectedGroup.movies.sumOf { data.viewCountsByMovieId[it.id] ?: 0L }

                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = CardSurface),
                            border = BorderStroke(1.dp, PrimaryGold.copy(alpha = 0.55f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(2.5.dp)
                                        .background(
                                            Brush.horizontalGradient(
                                                colors = listOf(PrimaryGold, LiveGreen)
                                            )
                                        )
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(
                                            Brush.horizontalGradient(
                                                colors = listOf(
                                                    GoldContainer.copy(alpha = 0.58f),
                                                    CardSurface
                                                )
                                            )
                                        )
                                        .padding(16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = GoldContainer,
                                        border = BorderStroke(1.5.dp, PrimaryGold),
                                        modifier = Modifier.size(54.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = FontAwesomeIcons.Solid.MicrophoneAlt,
                                                contentDescription = selectedGroup.vjName,
                                                tint = PrimaryGold,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                    }
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        SilverScreenBadge(
                                            text = "CREATOR CATALOG",
                                            style = SilverScreenBadgeStyle.LIVE
                                        )
                                        Text(
                                            text = selectedGroup.vjName,
                                            style = MaterialTheme.typography.headlineSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = PrimaryText,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val metaParts = buildList {
                                            add("${selectedGroup.movies.size} ${if (selectedGroup.movies.size == 1) "Title" else "Titles"}")
                                            if (seriesCount > 0) add("$seriesCount Series")
                                            if (totalViews > 0L) add("${MovieStats.formatViewCount(totalViews)} views")
                                            if (weightedAvg != null) {
                                                add(String.format(Locale.US, "★ %.1f (%d)", weightedAvg, totalRatings))
                                            }
                                        }
                                        Text(
                                            text = metaParts.joinToString(" • "),
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = LiveGreen,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                items(selectedGroup.movies.distinctBy { it.id }, key = { "${selectedGroup.vjName}_${it.id}" }) { movie ->
                    val isFav = movie.id in data.favoriteMovieIds
                    val dlState = downloads[movie.id]
                    val ratingStats = data.ratingStatsByMovieId[movie.id]
                    val seriesSummary = data.seriesSummariesByMovieId[movie.id]
                    VjMovieRowCard(
                        movie = movie,
                        seriesSummary = seriesSummary,
                        ratingStats = ratingStats,
                        viewCount = data.viewCountsByMovieId[movie.id] ?: 0L,
                        isFavorite = isFav,
                        downloadState = dlState,
                        onOpenDetails = { onOpenMovieDetail(movie) },
                        onWatchNow = { onWatchMovie(movie) },
                        onDownloadOrPlayOffline = {
                            if (dlState?.phase == DownloadPhase.COMPLETED && !dlState.localUri.isNullOrBlank()) {
                                onPlayDownloadedMovie(dlState)
                            } else {
                                onDownloadMovie(movie)
                            }
                        },
                        onToggleFavorite = { onToggleFavorite(movie, isFav) }
                    )
                }
            }
        }
    }
}

@Composable
private fun VjChipCard(
    vjName: String,
    movieCount: Int,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (selected) GoldContainer else CardSurface,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) PrimaryGold else CharcoalBorder
        ),
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable { onClick() }
            .testTag("select_vj_$vjName")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = CircleShape,
                color = if (selected) PrimaryGold else ElevatedSurface,
                border = BorderStroke(1.dp, if (selected) PrimaryGold else CharcoalBorder),
                modifier = Modifier.size(36.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = FontAwesomeIcons.Solid.MicrophoneAlt,
                        contentDescription = vjName,
                        tint = if (selected) PrimaryBackground else PrimaryGold,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(
                    text = vjName,
                    style = MaterialTheme.typography.titleSmall,
                    color = PrimaryText
                )
                Text(
                    text = "$movieCount ${if (movieCount == 1) "Movie" else "Movies"}",
                    style = MaterialTheme.typography.labelSmall,
                    color = PrimaryGold
                )
            }
        }
    }
}

@Composable
private fun VjMovieRowCard(
    movie: PublishedMovie,
    seriesSummary: SeriesSummary?,
    ratingStats: MovieRatingStats?,
    viewCount: Long,
    isFavorite: Boolean,
    downloadState: MovieDownloadState?,
    onOpenDetails: () -> Unit,
    onWatchNow: () -> Unit,
    onDownloadOrPlayOffline: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    val hasRatings = (ratingStats?.ratingCount ?: 0) > 0
    val isDlDone = downloadState?.phase == DownloadPhase.COMPLETED && !downloadState.localUri.isNullOrBlank()
    val isDlBusy = downloadState?.phase == DownloadPhase.QUEUED || downloadState?.phase == DownloadPhase.DOWNLOADING
    val posterUrl = movie.effectivePosterUrl

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clickable { onOpenDetails() }
            .testTag("vj_movie_card_${movie.id}"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = CardSurface),
        border = BorderStroke(1.dp, CharcoalBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(86.dp)
                    .height(126.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(ElevatedSurface)
            ) {
                if (!posterUrl.isNullOrBlank()) {
                    SubcomposeAsyncImage(
                        model = posterUrl,
                        contentDescription = movie.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                        loading = { ShimmerBox(Modifier.fillMaxSize()) },
                        error = { PosterFallback(movie.title) }
                    )
                } else {
                    PosterFallback(movie.title)
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Text(
                        text = movie.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = PrimaryText,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = onToggleFavorite,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("vj_favorite_${movie.id}")
                    ) {
                        Icon(
                            imageVector = if (isFavorite) FontAwesomeIcons.Solid.Heart else FontAwesomeIcons.Regular.Heart,
                            contentDescription = if (isFavorite) {
                                stringResource(R.string.action_favorited)
                            } else {
                                stringResource(R.string.action_add_favorite)
                            },
                            tint = if (isFavorite) PrimaryGold else SecondaryText,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                if (seriesSummary != null) {
                    SilverScreenBadge(
                        text = seriesSummary.formattedBadge,
                        style = SilverScreenBadgeStyle.SERIES,
                        modifier = Modifier.padding(bottom = 6.dp)
                    )
                }

                WrappingFlowRow(
                    horizontalSpacing = 6.dp,
                    verticalSpacing = 5.dp
                ) {
                    Text(
                        text = buildString {
                            append(movie.releaseYear.ifBlank { "Feature" })
                            if (seriesSummary == null && movie.runtimeMinutes > 0L) {
                                append(" • ${movie.formattedRuntime}")
                            }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = SecondaryText
                    )
                    if (hasRatings) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = FontAwesomeIcons.Solid.Star,
                                contentDescription = null,
                                tint = PrimaryGold,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = String.format(
                                    Locale.US,
                                    "%.1f (%d)",
                                    ratingStats?.averageRating ?: 0.0,
                                    ratingStats?.ratingCount ?: 0
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                color = PrimaryText
                            )
                        }
                    } else {
                        SilverScreenBadge(
                            text = "HD",
                            style = SilverScreenBadgeStyle.HD
                        )
                    }
                    if (viewCount > 0L) {
                        ViewerCountPill(
                            viewCount = viewCount,
                            compact = true,
                            modifier = Modifier.testTag("vj_view_count_${movie.id}")
                        )
                    }
                }

                if (movie.vjNote.isNotBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "\"${movie.vjNote}\"",
                        style = MaterialTheme.typography.bodySmall,
                        fontStyle = FontStyle.Italic,
                        color = SecondaryText,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))
                if (seriesSummary != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onOpenDetails,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = PrimaryGold,
                                contentColor = PrimaryBackground
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("vj_series_episodes_${movie.id}")
                        ) {
                            Icon(
                                imageVector = FontAwesomeIcons.Solid.Film,
                                contentDescription = null,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Episodes",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                        OutlinedButton(
                            onClick = onWatchNow,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            border = BorderStroke(1.dp, SubtleGold),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = ElevatedSurface,
                                contentColor = PrimaryGold
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Icon(
                                imageVector = FontAwesomeIcons.Solid.Play,
                                contentDescription = null,
                                tint = PrimaryGold,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "S${movie.seasonNumber} E${movie.episodeNumber}",
                                color = PrimaryGold,
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1
                            )
                        }
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onWatchNow,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = PrimaryGold,
                                contentColor = PrimaryBackground
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Icon(
                                imageVector = FontAwesomeIcons.Solid.Play,
                                contentDescription = null,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Watch",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                        OutlinedButton(
                            onClick = onDownloadOrPlayOffline,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            border = BorderStroke(
                                1.dp,
                                if (isDlDone) LiveGreen else CharcoalBorder
                            ),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = ElevatedSurface,
                                contentColor = if (isDlDone) LiveGreen else PrimaryText
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Icon(
                                imageVector = if (isDlDone) FontAwesomeIcons.Solid.CheckCircle else FontAwesomeIcons.Solid.Download,
                                contentDescription = null,
                                tint = if (isDlDone) LiveGreen else PrimaryGold,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = when {
                                    isDlDone -> "Offline"
                                    isDlBusy -> "${downloadState.progressPercent}%"
                                    else -> stringResource(R.string.action_download_movie)
                                },
                                color = if (isDlDone) LiveGreen else PrimaryText,
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}
