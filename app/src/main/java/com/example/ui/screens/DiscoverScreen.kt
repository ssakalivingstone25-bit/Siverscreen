package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import com.example.R
import com.example.domain.RankedMovie
import com.example.model.MovieSummary
import com.example.model.PublishedMovie
import com.example.model.UiState
import com.example.model.VjProfile
import com.example.ui.components.MoviePosterCard
import com.example.ui.components.PosterFallback
import com.example.ui.components.SectionHeader
import com.example.ui.components.ShimmerBox
import com.example.ui.components.TmdbErrorOrMissingKeyCard
import com.example.ui.components.openYoutubeTrailer
import com.example.ui.theme.EmeraldMatch
import com.example.ui.viewmodel.DiscoverUiModel
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Regular
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.regular.Bookmark
import compose.icons.fontawesomeicons.solid.Bookmark
import compose.icons.fontawesomeicons.solid.BroadcastTower
import compose.icons.fontawesomeicons.solid.Dna
import compose.icons.fontawesomeicons.solid.MicrophoneAlt
import compose.icons.fontawesomeicons.solid.Play
import compose.icons.fontawesomeicons.solid.Star
import com.example.data.download.DownloadPhase
import com.example.data.download.MovieDownloadState
import compose.icons.fontawesomeicons.solid.CheckCircle
import compose.icons.fontawesomeicons.solid.Download
import compose.icons.fontawesomeicons.solid.SyncAlt
import compose.icons.fontawesomeicons.solid.Video
import java.util.Locale

@Composable
fun DiscoverScreen(
    uiState: UiState<DiscoverUiModel>,
    downloads: Map<String, MovieDownloadState>,
    onMovieClick: (Int) -> Unit,
    onOpenPublishedDetail: (Int, String) -> Unit,
    onWatchPublishedMovie: (PublishedMovie) -> Unit,
    onDownloadPublishedMovie: (PublishedMovie) -> Unit,
    onPlayDownloadedMovie: (MovieDownloadState) -> Unit,
    onOpenCuratorStudio: () -> Unit,
    onToggleWatchlist: (MovieSummary, Boolean) -> Unit,
    onSelectQuickGenre: (Int?) -> Unit,
    onOpenVjProfile: (String) -> Unit,
    onRetry: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    when (uiState) {
        is UiState.Loading -> DiscoverSkeleton(modifier = modifier)
        is UiState.Error -> TmdbErrorOrMissingKeyCard(
            message = uiState.message,
            isMissingApiKey = uiState.isMissingApiKey,
            onRetry = onRetry,
            modifier = modifier
        )
        is UiState.Success -> {
            val data = uiState.data
            val context = LocalContext.current

            LazyColumn(
                modifier = modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(24.dp)
            ) {
                // 0. Curator Studio Card (only visible to owner/admin curators)
                if (data.isCuratorAdmin) {
                    item(key = "curator_studio_card") {
                        CuratorStudioBannerCard(
                            publishedCount = data.publishedMovies.size,
                            onOpenStudio = onOpenCuratorStudio,
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp)
                        )
                    }
                }

                // 0b. Live Streaming Now Shelf (Real Watchable Movies)
                if (data.publishedMovies.isNotEmpty()) {
                    item(key = "streaming_now_shelf") {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            SectionHeader(
                                title = "Streaming Now",
                                subtitle = "Full-length features ready to watch in-app"
                            )
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                items(data.publishedMovies, key = { it.id }) { movie ->
                                    val dlState = downloads[movie.id]
                                    PublishedMovieWatchCard(
                                        movie = movie,
                                        downloadState = dlState,
                                        onWatchNow = { onWatchPublishedMovie(movie) },
                                        onDownloadOrPlayOffline = {
                                            if (dlState?.phase == DownloadPhase.COMPLETED && !dlState.localUri.isNullOrBlank()) {
                                                onPlayDownloadedMovie(dlState)
                                            } else {
                                                onDownloadPublishedMovie(movie)
                                            }
                                        },
                                        onOpenDetails = {
                                            onOpenPublishedDetail(movie.stableNumericId, movie.id)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                // 1. Hero Featured Carousel
                if (data.heroMovies.isNotEmpty()) {
                    item(key = "hero_pager") {
                        val pagerState = rememberPagerState(pageCount = { data.heroMovies.size })
                        Column {
                            HorizontalPager(
                                state = pagerState,
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                pageSpacing = 12.dp
                            ) { page ->
                                val ranked = data.heroMovies[page]
                                val isSaved = ranked.movie.id in data.savedMovieIds
                                HeroMovieBanner(
                                    rankedMovie = ranked,
                                    isSaved = isSaved,
                                    onCardClick = { onMovieClick(ranked.movie.id) },
                                    onWatchTrailer = {
                                        openYoutubeTrailer(
                                            context = context,
                                            trailer = null,
                                            movieTitle = ranked.movie.title,
                                            onFeedback = onShowMessage
                                        )
                                    },
                                    onToggleWatchlist = { onToggleWatchlist(ranked.movie, isSaved) }
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                repeat(data.heroMovies.size) { index ->
                                    val selected = pagerState.currentPage == index
                                    Box(
                                        modifier = Modifier
                                            .padding(horizontal = 3.dp)
                                            .height(6.dp)
                                            .width(if (selected) 20.dp else 6.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (selected) MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.outline
                                            )
                                    )
                                }
                            }
                        }
                    }
                }

                // 2. Quick Genre Filter Bar
                if (data.genres.isNotEmpty()) {
                    item(key = "genre_chips") {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            SectionHeader(
                                title = "Explore Genres",
                                subtitle = "Tap any genre for real-time TMDb picks"
                            )
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                item {
                                    FilterChip(
                                        selected = data.selectedQuickGenreId == null,
                                        onClick = { onSelectQuickGenre(null) },
                                        label = { Text("All Genres") },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                        )
                                    )
                                }
                                items(data.genres, key = { it.id }) { genre ->
                                    FilterChip(
                                        selected = data.selectedQuickGenreId == genre.id,
                                        onClick = {
                                            val next = if (data.selectedQuickGenreId == genre.id) null else genre.id
                                            onSelectQuickGenre(next)
                                        },
                                        label = { Text(genre.name) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                        )
                                    )
                                }
                            }
                        }
                    }
                }

                // Dynamic Quick Genre Shelf when selected
                if (data.selectedQuickGenreId != null && data.quickGenreMovies.isNotEmpty()) {
                    val genreName = data.genreNameLookup[data.selectedQuickGenreId] ?: "Genre"
                    item(key = "quick_genre_shelf") {
                        MovieShelf(
                            title = "$genreName Spotlight",
                            subtitle = "Live TMDb picks ranked by your Taste DNA",
                            movies = data.quickGenreMovies,
                            savedIds = data.savedMovieIds,
                            onMovieClick = onMovieClick,
                            onToggleWatchlist = onToggleWatchlist
                        )
                    }
                }

                // 3. Taste DNA Personalized Shelf
                if (data.tasteDnaForYou.isNotEmpty()) {
                    item(key = "taste_dna_shelf") {
                        MovieShelf(
                            title = "Taste DNA For You",
                            subtitle = "${data.selectedMood.label} • Tuned to your watchlist & VJs",
                            movies = data.tasteDnaForYou,
                            savedIds = data.savedMovieIds,
                            onMovieClick = onMovieClick,
                            onToggleWatchlist = onToggleWatchlist
                        )
                    }
                }

                // 4. Featured VJs Rail
                item(key = "featured_vjs") {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        SectionHeader(
                            title = "Featured VJs",
                            subtitle = "Narrators & curators shaping your feed"
                        )
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(data.featuredVjs, key = { it.id }) { vj ->
                                VjSpotlightCard(
                                    vj = vj,
                                    isFollowed = vj.id in data.followedVjIds,
                                    onClick = { onOpenVjProfile(vj.id) }
                                )
                            }
                        }
                    }
                }

                // 5. Genre Shelves
                if (data.actionMovies.isNotEmpty()) {
                    item(key = "action_shelf") {
                        MovieShelf(
                            title = "Action & Adventure",
                            subtitle = "High-octane cinema",
                            movies = data.actionMovies,
                            savedIds = data.savedMovieIds,
                            onMovieClick = onMovieClick,
                            onToggleWatchlist = onToggleWatchlist
                        )
                    }
                }

                if (data.sciFiMovies.isNotEmpty()) {
                    item(key = "scifi_shelf") {
                        MovieShelf(
                            title = "Sci-Fi & Mind-Benders",
                            subtitle = "Worlds beyond imagination",
                            movies = data.sciFiMovies,
                            savedIds = data.savedMovieIds,
                            onMovieClick = onMovieClick,
                            onToggleWatchlist = onToggleWatchlist
                        )
                    }
                }

                if (data.dramaMovies.isNotEmpty()) {
                    item(key = "drama_shelf") {
                        MovieShelf(
                            title = "Prestige Drama",
                            subtitle = "Powerful performances & storytelling",
                            movies = data.dramaMovies,
                            savedIds = data.savedMovieIds,
                            onMovieClick = onMovieClick,
                            onToggleWatchlist = onToggleWatchlist
                        )
                    }
                }

                if (data.comedyAnimationMovies.isNotEmpty()) {
                    item(key = "comedy_shelf") {
                        MovieShelf(
                            title = "Comedy & Animation",
                            subtitle = "Feel-good nights & vibrant worlds",
                            movies = data.comedyAnimationMovies,
                            savedIds = data.savedMovieIds,
                            onMovieClick = onMovieClick,
                            onToggleWatchlist = onToggleWatchlist
                        )
                    }
                }

                if (data.topRatedMovies.isNotEmpty()) {
                    item(key = "top_rated_shelf") {
                        MovieShelf(
                            title = "All-Time Top Rated",
                            subtitle = "Highest rated on TMDb",
                            movies = data.topRatedMovies,
                            savedIds = data.savedMovieIds,
                            onMovieClick = onMovieClick,
                            onToggleWatchlist = onToggleWatchlist
                        )
                    }
                }

                if (data.tmdbErrorMessage != null) {
                    item(key = "tmdb_notice_banner") {
                        Card(
                            shape = MaterialTheme.shapes.medium,
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant
                            ),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (data.isTmdbMissingKey) "Catalog Notice" else "Catalog Offline",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = data.tmdbErrorMessage,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                OutlinedButton(
                                    onClick = onRetry,
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Icon(
                                        imageVector = FontAwesomeIcons.Solid.SyncAlt,
                                        contentDescription = null,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Retry")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CuratorStudioBannerCard(
    publishedCount: Int,
    onOpenStudio: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("discover_curator_studio_card")
            .clickable { onOpenStudio() }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                modifier = Modifier.size(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = FontAwesomeIcons.Solid.Video,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Curator Studio",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (publishedCount == 0) {
                        "Publish your first full movie stream for users"
                    } else {
                        "$publishedCount live ${if (publishedCount == 1) "film" else "films"} • Tap to manage"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Button(
                onClick = onOpenStudio,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                contentPadding = PaddingValues(horizontal = 14.dp),
                modifier = Modifier.height(48.dp)
            ) {
                Text("Studio")
            }
        }
    }
}

@Composable
private fun PublishedMovieWatchCard(
    movie: PublishedMovie,
    downloadState: MovieDownloadState?,
    onWatchNow: () -> Unit,
    onDownloadOrPlayOffline: () -> Unit,
    onOpenDetails: () -> Unit
) {
    Card(
        modifier = Modifier
            .width(292.dp)
            .testTag("streaming_now_card_${movie.id}")
            .clickable { onOpenDetails() },
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(148.dp)
                    .background(MaterialTheme.colorScheme.surfaceContainer)
            ) {
                val imageUrl = movie.effectiveBackdropUrl
                if (!imageUrl.isNullOrBlank()) {
                    SubcomposeAsyncImage(
                        model = imageUrl,
                        contentDescription = movie.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                        loading = { ShimmerBox(Modifier.fillMaxSize()) },
                        error = { PosterFallback(movie.title) }
                    )
                } else {
                    PosterFallback(movie.title)
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    MaterialTheme.colorScheme.background.copy(alpha = 0.72f)
                                )
                            )
                        )
                )

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.background.copy(alpha = 0.88f),
                    border = BorderStroke(1.dp, EmeraldMatch.copy(alpha = 0.7f)),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            imageVector = FontAwesomeIcons.Solid.BroadcastTower,
                            contentDescription = null,
                            tint = EmeraldMatch,
                            modifier = Modifier.size(11.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "Watch Now",
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldMatch,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                if (movie.vjName.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f),
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(10.dp)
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
                                text = movie.vjName,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = movie.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                val meta = listOfNotNull(
                    movie.releaseYear.takeIf { it.isNotBlank() },
                    movie.runtimeMinutes.takeIf { it > 0L }?.let { "${it}m" }
                ).joinToString(" • ")

                if (meta.isNotBlank()) {
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onWatchNow,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        shape = MaterialTheme.shapes.small,
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("watch_published_movie_${movie.id}")
                    ) {
                        Icon(
                            imageVector = FontAwesomeIcons.Solid.Play,
                            contentDescription = null,
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Watch",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    val isDone = downloadState?.phase == DownloadPhase.COMPLETED
                    val isBusy = downloadState?.phase == DownloadPhase.QUEUED ||
                        downloadState?.phase == DownloadPhase.DOWNLOADING
                    OutlinedButton(
                        onClick = onDownloadOrPlayOffline,
                        border = BorderStroke(
                            1.dp,
                            if (isDone) EmeraldMatch else MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
                        ),
                        shape = MaterialTheme.shapes.small,
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("download_published_movie_${movie.id}")
                    ) {
                        Icon(
                            imageVector = if (isDone) FontAwesomeIcons.Solid.CheckCircle else FontAwesomeIcons.Solid.Download,
                            contentDescription = null,
                            tint = if (isDone) EmeraldMatch else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = when {
                                isDone -> "Offline"
                                isBusy -> "${downloadState?.progressPercent ?: 0}%"
                                else -> stringResource(R.string.action_download_movie)
                            },
                            color = if (isDone) EmeraldMatch else MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroMovieBanner(
    rankedMovie: RankedMovie,
    isSaved: Boolean,
    onCardClick: () -> Unit,
    onWatchTrailer: () -> Unit,
    onToggleWatchlist: () -> Unit
) {
    val movie = rankedMovie.movie
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .height(290.dp)
            .testTag("hero_movie_${movie.id}")
            .clickable { onCardClick() },
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (movie.backdropUrl != null) {
                SubcomposeAsyncImage(
                    model = movie.backdropUrl,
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
                                Color.Transparent,
                                MaterialTheme.colorScheme.background.copy(alpha = 0.55f),
                                MaterialTheme.colorScheme.background.copy(alpha = 0.96f)
                            )
                        )
                    )
            )

            // Top row pills
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp)
                    .align(Alignment.TopCenter),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.background.copy(alpha = 0.85f),
                    border = BorderStroke(1.dp, EmeraldMatch.copy(alpha = 0.65f))
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Icon(
                            imageVector = FontAwesomeIcons.Solid.Dna,
                            contentDescription = null,
                            tint = EmeraldMatch,
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "${rankedMovie.tasteMatch.scorePercent}% Match • ${rankedMovie.tasteMatch.primaryReason}",
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldMatch,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.background.copy(alpha = 0.85f)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                    ) {
                        Icon(
                            imageVector = FontAwesomeIcons.Solid.Star,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = String.format(Locale.US, "%.1f", movie.voteAverage),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            // Bottom content & CTA buttons
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                Text(
                    text = movie.title,
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = movie.overview,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = onWatchTrailer,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("hero_watch_trailer_${movie.id}")
                    ) {
                        Icon(
                            imageVector = FontAwesomeIcons.Solid.Play,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.action_watch_trailer))
                    }

                    OutlinedButton(
                        onClick = onToggleWatchlist,
                        border = BorderStroke(
                            1.dp,
                            if (isSaved) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outline
                        ),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                            contentColor = if (isSaved) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurface
                        ),
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("hero_watchlist_${movie.id}")
                    ) {
                        Icon(
                            imageVector = if (isSaved) FontAwesomeIcons.Solid.Bookmark else FontAwesomeIcons.Regular.Bookmark,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(7.dp))
                        Text(
                            if (isSaved) stringResource(R.string.action_in_watchlist)
                            else stringResource(R.string.action_add_watchlist)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MovieShelf(
    title: String,
    subtitle: String,
    movies: List<RankedMovie>,
    savedIds: Set<Int>,
    onMovieClick: (Int) -> Unit,
    onToggleWatchlist: (MovieSummary, Boolean) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionHeader(title = title, subtitle = subtitle)
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(movies, key = { it.movie.id }) { ranked ->
                MoviePosterCard(
                    rankedMovie = ranked,
                    isSaved = ranked.movie.id in savedIds,
                    onMovieClick = onMovieClick,
                    onToggleWatchlist = onToggleWatchlist,
                    modifier = Modifier.width(154.dp)
                )
            }
        }
    }
}

@Composable
private fun VjSpotlightCard(
    vj: VjProfile,
    isFollowed: Boolean,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .width(236.dp)
            .testTag("vj_spotlight_${vj.id}")
            .clickable { onClick() },
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        ),
        border = BorderStroke(
            1.dp,
            if (isFollowed) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Image(
                painter = painterResource(id = vj.avatarRes),
                contentDescription = vj.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(58.dp)
                    .clip(CircleShape)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = vj.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
                Text(
                    text = vj.specialty,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (isFollowed) "Following • ${vj.picks.size} Picks" else "${vj.picks.size} Curated Picks",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun DiscoverSkeleton(modifier: Modifier = Modifier) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        item {
            ShimmerBox(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(270.dp)
                    .clip(MaterialTheme.shapes.large)
            )
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                repeat(3) {
                    ShimmerBox(
                        modifier = Modifier
                            .width(146.dp)
                            .height(225.dp)
                            .clip(MaterialTheme.shapes.medium)
                    )
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                repeat(3) {
                    ShimmerBox(
                        modifier = Modifier
                            .width(146.dp)
                            .height(225.dp)
                            .clip(MaterialTheme.shapes.medium)
                    )
                }
            }
        }
    }
}
