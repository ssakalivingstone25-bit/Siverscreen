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
import com.example.model.PublishedMovie
import com.example.model.UiState
import com.example.model.WatchPartyMessage
import com.example.model.WatchPartyReaction
import com.example.model.isAudioOnlyRelease
import com.example.model.isMusicRelease
import com.example.model.parseArtistSpotlight
import com.example.ui.components.ErrorStateCard
import com.example.ui.components.PosterFallback
import com.example.ui.components.PublishedMoviePosterCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.SeriesEpisodesSection
import com.example.ui.components.ShimmerBox
import com.example.ui.components.WatchPartyChatCard
import com.example.ui.theme.AmberPrimary
import com.example.ui.theme.EmeraldMatch
import com.example.ui.viewmodel.MovieDetailUiModel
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
import compose.icons.fontawesomeicons.solid.Headphones
import compose.icons.fontawesomeicons.solid.Heart
import compose.icons.fontawesomeicons.solid.MicrophoneAlt
import compose.icons.fontawesomeicons.solid.Music
import compose.icons.fontawesomeicons.solid.Play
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
            val data = uiState.data
            val movie = data.movie
            val stats = data.ratingStats
            val hasRatings = stats.ratingCount > 0
            val isFavorite = data.isFavorite
            val dlState = downloads[movie.id]
            val isDlDone = dlState?.phase == DownloadPhase.COMPLETED && !dlState.localUri.isNullOrBlank()
            val isDlBusy = dlState?.phase == DownloadPhase.QUEUED || dlState?.phase == DownloadPhase.DOWNLOADING
            val isDlNight = dlState?.phase == DownloadPhase.SCHEDULED_NIGHT
            val isMusic = movie.isMusicRelease()
            val isAudioOnly = movie.isAudioOnlyRelease()
            val spotlight = remember(movie) { movie.parseArtistSpotlight() }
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
                                            MaterialTheme.colorScheme.background.copy(alpha = 0.4f),
                                            MaterialTheme.colorScheme.background.copy(alpha = 0.65f),
                                            MaterialTheme.colorScheme.background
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
                                color = MaterialTheme.colorScheme.background.copy(alpha = 0.78f),
                                modifier = Modifier.size(40.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = FontAwesomeIcons.Solid.ArrowLeft,
                                        contentDescription = "Back",
                                        tint = MaterialTheme.colorScheme.onSurface,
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
                            Box(
                                modifier = Modifier
                                    .width(104.dp)
                                    .height(156.dp)
                                    .clip(MaterialTheme.shapes.medium)
                                    .background(MaterialTheme.colorScheme.surfaceContainer)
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
                                if (isMusic) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.9f),
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            ) {
                                                Icon(
                                                    imageVector = if (isAudioOnly) FontAwesomeIcons.Solid.Headphones else FontAwesomeIcons.Solid.Music,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(11.dp)
                                                )
                                                Spacer(modifier = Modifier.width(5.dp))
                                                Text(
                                                    text = "Artist: ${spotlight.artistName.ifBlank { "SilverScreen Artist" }}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                        if (spotlight.spotlightTag.isNotBlank()) {
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = AmberPrimary
                                            ) {
                                                Text(
                                                    text = spotlight.spotlightTag,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color.Black,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                )
                                            }
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                } else if (movie.vjName.isNotBlank()) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.9f),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        ) {
                                            Icon(
                                                imageVector = FontAwesomeIcons.Solid.MicrophoneAlt,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(11.dp)
                                            )
                                            Spacer(modifier = Modifier.width(5.dp))
                                            Text(
                                                text = "Narrated by ${movie.vjName}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                }

                                if (movie.isSeries) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = MaterialTheme.colorScheme.tertiaryContainer,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.5f))
                                    ) {
                                        Text(
                                            text = data.seriesSummary?.formattedBadge ?: movie.formattedSeasonEpisode,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                }

                                Text(
                                    text = movie.title,
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )

                                Spacer(modifier = Modifier.height(6.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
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
                                                "No ratings yet"
                                            },
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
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
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("detail_watch_movie")
                        ) {
                            Icon(
                                imageVector = if (isAudioOnly) FontAwesomeIcons.Solid.Headphones else FontAwesomeIcons.Solid.Play,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(9.dp))
                            Text(
                                text = when {
                                    isAudioOnly -> "Listen to Track"
                                    isMusic -> "Watch Music Video"
                                    movie.isSeries -> "Watch S${movie.seasonNumber} E${movie.episodeNumber}"
                                    else -> stringResource(R.string.action_watch_movie)
                                },
                                style = MaterialTheme.typography.labelLarge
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
                                border = BorderStroke(
                                    1.dp,
                                    if (isDlDone) EmeraldMatch else MaterialTheme.colorScheme.primary
                                ),
                                shape = MaterialTheme.shapes.medium,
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
                                    tint = if (isDlDone) EmeraldMatch else MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = when {
                                        isDlDone -> if (isAudioOnly) "Play Downloaded Song" else "Play Downloaded Offline"
                                        isDlBusy -> "Downloading (${dlState?.progressPercent ?: 0}%)"
                                        isDlNight -> "Scheduled (12–6 AM / Wi-Fi)"
                                        isAudioOnly -> "Download Song Offline"
                                        isMusic -> "Download Video Offline"
                                        else -> "Download to Watch Offline"
                                    },
                                    color = if (isDlDone) EmeraldMatch else MaterialTheme.colorScheme.primary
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
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(17.dp)
                                    )
                                }
                            }
                        }

                        if (!isDlDone) {
                            val estSize = if (isAudioOnly) {
                                "~${(movie.runtimeMinutes.coerceAtLeast(1L) * 2L)} MB audio"
                            } else {
                                DataUsageEstimator.formatMovieEstimate(movie.runtimeMinutes)
                            }
                            Text(
                                text = "Est. file size: $estSize • Mode: ${downloadScheduleMode.shortLabel} (Favorites → Downloads)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        OutlinedButton(
                            onClick = { onToggleFavorite(movie, isFavorite) },
                            border = BorderStroke(
                                1.dp,
                                if (isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                            ),
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("detail_favorite_button")
                        ) {
                            Icon(
                                imageVector = if (isFavorite) FontAwesomeIcons.Solid.Heart else FontAwesomeIcons.Regular.Heart,
                                contentDescription = null,
                                tint = if (isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (isFavorite) stringResource(R.string.action_favorited) else stringResource(R.string.action_add_favorite),
                                color = if (isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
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
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                    ) {
                                        Text(
                                            text = genre.name,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                        )
                                    }
                                }
                            }
                        }
                        Text(
                            text = movie.overview.ifBlank { "No synopsis provided for this movie." },
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Artist Spotlight (Music) or VJ / Curator Note (Movies)
                if (isMusic) {
                    val hasSpotlightDetails = spotlight.artistName.isNotBlank() ||
                        spotlight.originCity.isNotBlank() ||
                        spotlight.bookingContact.isNotBlank() ||
                        spotlight.spotlightTag.isNotBlank() ||
                        spotlight.artistBio.isNotBlank()
                    if (hasSpotlightDetails) {
                        item(key = "detail_artist_spotlight") {
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp)
                                    .testTag("detail_artist_spotlight_card"),
                                shape = MaterialTheme.shapes.medium,
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                ),
                                border = BorderStroke(1.dp, AmberPrimary.copy(alpha = 0.6f))
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(
                                                imageVector = FontAwesomeIcons.Solid.Star,
                                                contentDescription = null,
                                                tint = AmberPrimary,
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = spotlight.artistName.ifBlank { "Artist Spotlight" },
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                        if (spotlight.spotlightTag.isNotBlank()) {
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = AmberPrimary
                                            ) {
                                                Text(
                                                    text = spotlight.spotlightTag,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color.Black,
                                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }

                                    if (spotlight.originCity.isNotBlank()) {
                                        Text(
                                            text = "Based in ${spotlight.originCity}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }

                                    if (spotlight.artistBio.isNotBlank()) {
                                        Text(
                                            text = spotlight.artistBio,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }

                                    if (spotlight.bookingContact.isNotBlank()) {
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = EmeraldMatch.copy(alpha = 0.14f),
                                            border = BorderStroke(1.dp, EmeraldMatch.copy(alpha = 0.55f)),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Icon(
                                                    imageVector = FontAwesomeIcons.Solid.BroadcastTower,
                                                    contentDescription = null,
                                                    tint = EmeraldMatch,
                                                    modifier = Modifier.size(13.dp)
                                                )
                                                Text(
                                                    text = "Bookings & Promo: ${spotlight.bookingContact}",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else if (movie.vjName.isNotBlank() || movie.vjNote.isNotBlank()) {
                    item(key = "detail_vj_note") {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp),
                            shape = MaterialTheme.shapes.medium,
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                            ),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = FontAwesomeIcons.Solid.MicrophoneAlt,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = movie.vjName.ifBlank { "Curator Note" },
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                if (movie.vjNote.isNotBlank()) {
                                    Text(
                                        text = "\"${movie.vjNote}\"",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontStyle = FontStyle.Italic,
                                        color = MaterialTheme.colorScheme.onSurface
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
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant
                        ),
                        border = BorderStroke(
                            1.dp,
                            if (stats.userRating != null) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                            else MaterialTheme.colorScheme.outlineVariant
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
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        if (data.isSubmittingRating) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(14.dp),
                                                strokeWidth = 2.dp,
                                                color = MaterialTheme.colorScheme.primary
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
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    border = BorderStroke(
                                        1.dp,
                                        if (hasRatings) MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                                        else MaterialTheme.colorScheme.outlineVariant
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
