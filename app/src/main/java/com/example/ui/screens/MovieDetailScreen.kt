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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import com.example.R
import com.example.data.local.DataUsageEstimator
import com.example.data.local.DownloadScheduleMode
import com.example.data.download.DownloadPhase
import com.example.data.download.MovieDownloadState
import com.example.model.MovieStats
import com.example.model.PublishedMovie
import com.example.model.UiState
import com.example.model.WatchPartyMessage
import com.example.model.WatchPartyReaction
import com.example.ui.components.ErrorStateCard
import com.example.ui.components.PosterFallback
import com.example.ui.components.PublishedMoviePosterCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.SeriesEpisodesSection
import com.example.ui.components.ShimmerBox
import com.example.ui.components.SilverScreenBadge
import com.example.ui.components.SilverScreenBadgeStyle
import com.example.ui.components.WatchPartyChatCard
import com.example.ui.components.WrappingFlowRow
import com.example.ui.theme.CardSurface
import com.example.ui.theme.CharcoalBorder
import com.example.ui.theme.ElevatedSurface
import com.example.ui.theme.LiveGreen
import com.example.ui.theme.PrimaryBackground
import com.example.ui.theme.PrimaryGold
import com.example.ui.theme.PrimaryText
import com.example.ui.theme.SecondaryText
import com.example.ui.theme.SubtleGold
import com.example.ui.viewmodel.MovieDetailUiModel
import com.example.util.MediaShareHelper
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Regular
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.regular.CalendarAlt
import compose.icons.fontawesomeicons.regular.Heart
import compose.icons.fontawesomeicons.regular.Star
import compose.icons.fontawesomeicons.regular.TrashAlt
import compose.icons.fontawesomeicons.solid.ArrowLeft
import compose.icons.fontawesomeicons.solid.BroadcastTower
import compose.icons.fontawesomeicons.solid.CheckCircle
import compose.icons.fontawesomeicons.solid.Clock
import compose.icons.fontawesomeicons.solid.Download
import compose.icons.fontawesomeicons.solid.Eye
import compose.icons.fontawesomeicons.solid.Headphones
import compose.icons.fontawesomeicons.solid.Heart
import compose.icons.fontawesomeicons.solid.MicrophoneAlt
import compose.icons.fontawesomeicons.solid.Music
import compose.icons.fontawesomeicons.solid.Play
import compose.icons.fontawesomeicons.solid.ShareAlt
import compose.icons.fontawesomeicons.solid.Star
import java.util.Locale

@Composable
fun MovieDetailScreen(
    uiState: UiState<MovieDetailUiModel>,
    downloads: Map<String, MovieDownloadState>,
    downloadScheduleMode: DownloadScheduleMode = DownloadScheduleMode.ANY_NETWORK,
    isSignedIn: Boolean = false,
    currentUserName: String = "",
    onBack: () -> Unit,
    onWatchMovie: (PublishedMovie) -> Unit,
    onDownloadMovie: (PublishedMovie) -> Unit,
    onPlayDownloadedMovie: (MovieDownloadState) -> Unit,
    onRemoveDownload: (String) -> Unit,
    onOpenMovieDetail: (PublishedMovie) -> Unit,
    onToggleFavorite: (PublishedMovie, Boolean) -> Unit,
    onRateMovie: (PublishedMovie, Int) -> Unit,
    onRemoveRating: (PublishedMovie) -> Unit = {},
    onSendWatchPartyMessage: (String, WatchPartyReaction) -> Unit = { _, _ -> },
    onCheerWatchPartyMessage: (String) -> Unit = {},
    onPromptSignIn: () -> Unit = {},
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    when (uiState) {
        is UiState.Loading -> {
            Column(
                modifier = modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                ShimmerBox(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp)
                        .clip(MaterialTheme.shapes.large)
                )
                ShimmerBox(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp)
                        .clip(MaterialTheme.shapes.medium)
                )
            }
        }
        is UiState.Error -> Box(
            modifier = modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .padding(12.dp)
                    .minimumInteractiveComponentSize()
            ) {
                Icon(
                    imageVector = FontAwesomeIcons.Solid.ArrowLeft,
                    contentDescription = "Back",
                    modifier = Modifier.size(18.dp)
                )
            }
            ErrorStateCard(
                message = uiState.message,
                onRetry = onRetry
            )
        }
        is UiState.Success -> {
            val context = LocalContext.current
            val data = uiState.data
            val movie = data.movie
            val stats = data.ratingStats
            val hasRatings = stats.ratingCount > 0
            val isFavorite = data.isFavorite
            val dlState = downloads[movie.id]
            val isDlDone = dlState?.phase == DownloadPhase.COMPLETED && !dlState.localUri.isNullOrBlank()
            val isDlBusy = dlState?.phase == DownloadPhase.QUEUED || dlState?.phase == DownloadPhase.DOWNLOADING
            val isDlNight = dlState?.phase == DownloadPhase.SCHEDULED_NIGHT
            var selectedSeasonNumber by remember(movie.id, data.seasonGroups) {
                mutableStateOf(
                    movie.seasonNumber.takeIf { s -> data.seasonGroups.any { it.seasonNumber == s } }
                        ?: data.seasonGroups.firstOrNull()?.seasonNumber
                        ?: 1
                )
            }

            LazyColumn(
                modifier = modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .testTag("detail_lazy_list"),
                contentPadding = PaddingValues(bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                // Hero Backdrop + Poster
                item(key = "detail_hero") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(310.dp)
                    ) {
                        val backdropUrl = movie.effectiveBackdropUrl
                        if (!backdropUrl.isNullOrBlank()) {
                            SubcomposeAsyncImage(
                                model = backdropUrl,
                                contentDescription = movie.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                                loading = { ShimmerBox(Modifier.fillMaxSize()) }
                            )
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            PrimaryBackground.copy(alpha = 0.22f),
                                            PrimaryBackground.copy(alpha = 0.65f),
                                            PrimaryBackground
                                        )
                                    )
                                )
                        )

                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .height(2.dp)
                                .background(
                                    Brush.horizontalGradient(
                                        colors = listOf(
                                            PrimaryGold,
                                            LiveGreen,
                                            Color.Transparent
                                        )
                                    )
                                )
                        )

                        IconButton(
                            onClick = onBack,
                            modifier = Modifier
                                .windowInsetsPadding(WindowInsets.statusBars)
                                .padding(12.dp)
                                .minimumInteractiveComponentSize()
                                .align(Alignment.TopStart)
                                .testTag("detail_back_button")
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = PrimaryBackground.copy(alpha = 0.82f),
                                border = BorderStroke(1.dp, CharcoalBorder),
                                modifier = Modifier.size(40.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = FontAwesomeIcons.Solid.ArrowLeft,
                                        contentDescription = "Back",
                                        tint = PrimaryText,
                                        modifier = Modifier.size(17.dp)
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.Bottom
                        ) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = CardSurface,
                                border = BorderStroke(1.3.dp, PrimaryGold.copy(alpha = 0.68f)),
                                shadowElevation = 10.dp,
                                modifier = Modifier
                                    .width(106.dp)
                                    .height(158.dp)
                            ) {
                                val posterUrl = movie.effectivePosterUrl
                                if (!posterUrl.isNullOrBlank()) {
                                    SubcomposeAsyncImage(
                                        model = posterUrl,
                                        contentDescription = movie.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                        error = { PosterFallback(movie.title) }
                                    )
                                } else {
                                    PosterFallback(movie.title)
                                }
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                if (movie.vjName.isNotBlank()) {
                                    SilverScreenBadge(
                                        text = "Narrated by ${movie.vjName}",
                                        style = SilverScreenBadgeStyle.VJ_MOVIES,
                                        leadingIcon = FontAwesomeIcons.Solid.MicrophoneAlt
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                }

                                if (movie.isSeries) {
                                    SilverScreenBadge(
                                        text = data.seriesSummary?.formattedBadge ?: movie.formattedSeasonEpisode,
                                        style = SilverScreenBadgeStyle.SERIES
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                }

                                Text(
                                    text = movie.title,
                                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                                    color = PrimaryText,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )

                                Spacer(modifier = Modifier.height(6.dp))
                                val formattedViews = MovieStats.formatViewCount(data.viewCount)
                                WrappingFlowRow(
                                    horizontalSpacing = 8.dp,
                                    verticalSpacing = 6.dp
                                ) {
                                    if (movie.releaseYear.isNotBlank()) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                imageVector = FontAwesomeIcons.Regular.CalendarAlt,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(12.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = movie.releaseYear,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    if (movie.runtimeMinutes > 0L) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                imageVector = FontAwesomeIcons.Solid.Clock,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(12.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = "${movie.runtimeMinutes}m",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = FontAwesomeIcons.Solid.Star,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = if (hasRatings) {
                                                String.format(Locale.US, "%.1f (%d)", stats.averageRating, stats.ratingCount)
                                            } else {
                                                "New"
                                            },
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(7.dp),
                                        color = CardSurface,
                                        border = BorderStroke(1.dp, LiveGreen.copy(alpha = 0.45f)),
                                        modifier = Modifier.testTag("detail_view_count")
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                        ) {
                                            Icon(
                                                imageVector = FontAwesomeIcons.Solid.Eye,
                                                contentDescription = if (data.viewCount == 1L) "1 viewer" else "$formattedViews viewers",
                                                tint = LiveGreen,
                                                modifier = Modifier.size(11.dp)
                                            )
                                            Text(
                                                text = if (data.viewCount == 1L) "1 view" else "$formattedViews views",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = PrimaryText,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Action CTAs: Watch Online, Download Offline, Favorite
                item(key = "detail_ctas") {
                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = { onWatchMovie(movie) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = PrimaryGold,
                                contentColor = PrimaryBackground
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("detail_watch_movie")
                        ) {
                            Icon(
                                imageVector = FontAwesomeIcons.Solid.Play,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(9.dp))
                            Text(
                                text = if (movie.isSeries) {
                                    "Watch S${movie.seasonNumber} E${movie.episodeNumber}"
                                } else {
                                    stringResource(R.string.action_watch_movie)
                                },
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = {
                                    if (isDlDone && dlState != null) {
                                        onPlayDownloadedMovie(dlState)
                                    } else {
                                        onDownloadMovie(movie)
                                    }
                                },
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = CardSurface,
                                    contentColor = if (isDlDone) LiveGreen else PrimaryGold
                                ),
                                border = BorderStroke(
                                    1.dp,
                                    if (isDlDone) LiveGreen else SubtleGold
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("detail_download_movie")
                            ) {
                                Icon(
                                    imageVector = when {
                                        isDlDone -> FontAwesomeIcons.Solid.CheckCircle
                                        isDlNight -> FontAwesomeIcons.Solid.Clock
                                        else -> FontAwesomeIcons.Solid.Download
                                    },
                                    contentDescription = null,
                                    tint = if (isDlDone) LiveGreen else PrimaryGold,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = when {
                                        isDlDone -> "Play Downloaded Offline"
                                        isDlBusy -> "Downloading (${dlState?.progressPercent ?: 0}%)"
                                        isDlNight -> "Scheduled (12–6 AM / Wi-Fi)"
                                        else -> "Download to Watch Offline"
                                    },
                                    color = if (isDlDone) LiveGreen else PrimaryGold,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            if (isDlDone || isDlBusy || isDlNight) {
                                IconButton(
                                    onClick = { onRemoveDownload(movie.id) },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("detail_remove_download")
                                ) {
                                    Icon(
                                        imageVector = FontAwesomeIcons.Regular.TrashAlt,
                                        contentDescription = "Remove download",
                                        tint = SecondaryText,
                                        modifier = Modifier.size(17.dp)
                                    )
                                }
                            }
                        }

                        if (!isDlDone) {
                            val estSize = DataUsageEstimator.formatMovieEstimate(movie.runtimeMinutes)
                            Text(
                                text = "Est. file size: $estSize • Mode: ${downloadScheduleMode.shortLabel} (Favorites → Downloads)",
                                style = MaterialTheme.typography.labelSmall,
                                color = SecondaryText
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = { onToggleFavorite(movie, isFavorite) },
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = CardSurface,
                                    contentColor = if (isFavorite) PrimaryGold else SecondaryText
                                ),
                                border = BorderStroke(
                                    1.dp,
                                    if (isFavorite) SubtleGold else CharcoalBorder
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("detail_favorite_button")
                            ) {
                                Icon(
                                    imageVector = if (isFavorite) FontAwesomeIcons.Solid.Heart else FontAwesomeIcons.Regular.Heart,
                                    contentDescription = null,
                                    tint = if (isFavorite) PrimaryGold else PrimaryText,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (isFavorite) stringResource(R.string.action_favorited) else stringResource(R.string.action_add_favorite),
                                    color = if (isFavorite) PrimaryGold else PrimaryText,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            OutlinedButton(
                                onClick = {
                                    MediaShareHelper.sharePublishedTitle(
                                        context = context,
                                        title = movie.title,
                                        vjName = movie.vjName,
                                        overview = movie.overview,
                                        viewCount = data.viewCount
                                    )
                                },
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = CardSurface,
                                    contentColor = LiveGreen
                                ),
                                border = BorderStroke(1.dp, LiveGreen.copy(alpha = 0.5f)),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("detail_share_button")
                            ) {
                                Icon(
                                    imageVector = FontAwesomeIcons.Solid.ShareAlt,
                                    contentDescription = null,
                                    tint = LiveGreen,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Share",
                                    color = PrimaryText,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                // Seasons & Episodes browser for Series
                if (data.seasonGroups.isNotEmpty()) {
                    item(key = "detail_series_episodes") {
                        SeriesEpisodesSection(
                            seasonGroups = data.seasonGroups,
                            selectedSeasonNumber = selectedSeasonNumber,
                            onSelectSeason = { selectedSeasonNumber = it },
                            downloads = downloads,
                            onWatchEpisode = onWatchMovie,
                            onDownloadOrPlayOffline = { episode, epDlState ->
                                if (epDlState?.phase == DownloadPhase.COMPLETED && !epDlState.localUri.isNullOrBlank()) {
                                    onPlayDownloadedMovie(epDlState)
                                } else {
                                    onDownloadMovie(episode)
                                }
                            }
                        )
                    }
                }

                // Genres & Synopsis
                item(key = "detail_synopsis") {
                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (data.genres.isNotEmpty()) {
                            LazyRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(data.genres.distinctBy { it.id }, key = { it.id }) { genre ->
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = ElevatedSurface,
                                        border = BorderStroke(1.dp, CharcoalBorder)
                                    ) {
                                        Text(
                                            text = genre.name,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = SecondaryText,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                        )
                                    }
                                }
                            }
                        }
                        Text(
                            text = movie.overview.ifBlank { "No synopsis provided for this movie." },
                            style = MaterialTheme.typography.bodyLarge,
                            color = SecondaryText
                        )
                    }
                }

                // VJ / Curator Note
                if (movie.vjName.isNotBlank() || movie.vjNote.isNotBlank()) {
                    item(key = "detail_vj_note") {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = CardSurface),
                            border = BorderStroke(1.dp, SubtleGold.copy(alpha = 0.7f))
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = FontAwesomeIcons.Solid.MicrophoneAlt,
                                        contentDescription = null,
                                        tint = PrimaryGold,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = movie.vjName.ifBlank { "Curator Note" },
                                        style = MaterialTheme.typography.titleSmall,
                                        color = PrimaryGold
                                    )
                                }
                                if (movie.vjNote.isNotBlank()) {
                                    Text(
                                        text = "\"${movie.vjNote}\"",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontStyle = FontStyle.Italic,
                                        color = PrimaryText
                                    )
                                }
                            }
                        }
                    }
                }

                // Real-Time Community Rating (1..5 Stars)
                item(key = "detail_realtime_rating") {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = CardSurface),
                        border = BorderStroke(
                            1.dp,
                            if (stats.userRating != null) SubtleGold else CharcoalBorder
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = "Viewer Rating",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = PrimaryText
                                        )
                                        if (data.isSubmittingRating) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(14.dp),
                                                strokeWidth = 2.dp,
                                                color = PrimaryGold
                                            )
                                        }
                                    }
                                    Text(
                                        text = when {
                                            data.isSubmittingRating -> "Saving your rating…"
                                            stats.userRating != null ->
                                                "Your rating: ${stats.userRating} / 5 ★ • Tap same star to clear"
                                            else -> "Tap 1 to 5 stars to rate this film"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = SecondaryText
                                    )
                                }

                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = ElevatedSurface,
                                    border = BorderStroke(
                                        1.dp,
                                        if (hasRatings) SubtleGold.copy(alpha = 0.7f) else CharcoalBorder
                                    )
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.End,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            Icon(
                                                imageVector = FontAwesomeIcons.Solid.Star,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Text(
                                                text = if (hasRatings) {
                                                    String.format(Locale.US, "%.1f", stats.averageRating)
                                                } else {
                                                    "—"
                                                },
                                                style = MaterialTheme.typography.displaySmall,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                        Text(
                                            text = if (hasRatings) {
                                                "${stats.ratingCount} ${if (stats.ratingCount == 1) "rating" else "ratings"}"
                                            } else {
                                                "Be the first"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                (1..5).forEach { star ->
                                    val selected = (stats.userRating ?: 0) >= star
                                    val exactMatch = stats.userRating == star
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (exactMatch) MaterialTheme.colorScheme.primary
                                        else if (selected) MaterialTheme.colorScheme.primaryContainer
                                        else MaterialTheme.colorScheme.surfaceContainer,
                                        border = BorderStroke(
                                            1.dp,
                                            if (selected) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.outline
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable(enabled = !data.isSubmittingRating) {
                                                if (exactMatch) {
                                                    onRemoveRating(movie)
                                                } else {
                                                    onRateMovie(movie, star)
                                                }
                                            }
                                            .testTag("rate_star_$star")
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Text(
                                                    text = "$star",
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = if (exactMatch) MaterialTheme.colorScheme.onPrimary
                                                    else MaterialTheme.colorScheme.onSurface
                                                )
                                                Icon(
                                                    imageVector = if (selected) FontAwesomeIcons.Solid.Star else FontAwesomeIcons.Regular.Star,
                                                    contentDescription = "Rate $star stars",
                                                    tint = if (exactMatch) MaterialTheme.colorScheme.onPrimary
                                                    else MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(13.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            if (stats.userRating != null) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        repeat(5) { idx ->
                                            val filled = idx < (stats.userRating ?: 0)
                                            Icon(
                                                imageVector = if (filled) FontAwesomeIcons.Solid.Star else FontAwesomeIcons.Regular.Star,
                                                contentDescription = null,
                                                tint = if (filled) MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                                                modifier = Modifier.size(12.dp)
                                            )
                                        }
                                    }
                                    TextButton(
                                        onClick = { onRemoveRating(movie) },
                                        enabled = !data.isSubmittingRating,
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("clear_movie_rating")
                                    ) {
                                        Text(
                                            text = "Clear Rating",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Live Watch Party & Fan Chat
                item(key = "detail_watch_party") {
                    WatchPartyChatCard(
                        roomId = WatchPartyMessage.movieRoomId(movie.id),
                        targetTitle = movie.title,
                        messages = data.watchPartyMessages,
                        isSignedIn = isSignedIn,
                        currentUserName = currentUserName,
                        onSendMessage = onSendWatchPartyMessage,
                        onCheerMessage = onCheerWatchPartyMessage,
                        onPromptSignIn = onPromptSignIn,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }

                // Related / More Uploaded Movies
                if (data.relatedMovies.isNotEmpty()) {
                    item(key = "detail_related") {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            SectionHeader(
                                title = "More Movies",
                                subtitle = "Available to watch and download"
                            )
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                items(data.relatedMovies.distinctBy { it.id }, key = { it.id }) { related ->
                                    PublishedMoviePosterCard(
                                        movie = related,
                                        ratingStats = data.ratingStatsByMovieId[related.id],
                                        viewCount = data.relatedViewCountsByMovieId[related.id] ?: 0L,
                                        isFavorite = related.id in data.favoriteMovieIds,
                                        seriesSummary = data.relatedSeriesSummariesByMovieId[related.id],
                                        onMovieClick = onOpenMovieDetail,
                                        onToggleFavorite = onToggleFavorite,
                                        modifier = Modifier.width(156.dp)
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
