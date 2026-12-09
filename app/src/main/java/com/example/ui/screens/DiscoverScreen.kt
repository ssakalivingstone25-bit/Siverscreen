package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import com.example.R
import com.example.data.download.DownloadPhase
import com.example.data.download.MovieDownloadState
import com.example.model.AppUpdateInfo
import com.example.model.DiscoverTabMode
import com.example.model.LiveMatchChannel
import com.example.model.MovieRatingStats
import com.example.model.PublishedMovie
import com.example.model.SeriesSummary
import com.example.model.TrialEntitlementState
import com.example.model.UiState
import com.example.model.WatchProgressEntry
import com.example.ui.components.ErrorStateCard
import com.example.ui.components.FestiveHolidayBanner
import com.example.ui.components.PosterFallback
import com.example.ui.components.PublishedMoviePosterCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.ShimmerBox
import com.example.ui.components.SilverScreenBadge
import com.example.ui.components.SilverScreenBadgeStyle
import com.example.ui.components.SilverScreenModeTab
import com.example.ui.components.SilverScreenModeTabs
import com.example.ui.components.SilverScreenPrimaryButton
import com.example.ui.components.TrialStatusBannerCard
import com.example.ui.theme.CardSurface
import com.example.ui.theme.CharcoalBorder
import com.example.ui.theme.ElevatedSurface
import com.example.ui.theme.GoldContainer
import com.example.ui.theme.LiveGreen
import com.example.ui.theme.LiveGreenContainer
import com.example.ui.theme.LiveGreenText
import com.example.ui.theme.PrimaryBackground
import com.example.ui.theme.PrimaryGold
import com.example.ui.theme.PrimaryText
import com.example.ui.theme.SecondaryBackground
import com.example.ui.theme.SecondaryText
import com.example.ui.theme.SubtleGold
import com.example.ui.viewmodel.DiscoverUiModel
import com.example.util.FestiveSeasonHelper
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Regular
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.regular.Heart
import compose.icons.fontawesomeicons.solid.ArrowCircleDown
import compose.icons.fontawesomeicons.solid.BroadcastTower
import compose.icons.fontawesomeicons.solid.CheckCircle
import compose.icons.fontawesomeicons.solid.Download
import compose.icons.fontawesomeicons.solid.Film
import compose.icons.fontawesomeicons.solid.Futbol
import compose.icons.fontawesomeicons.solid.Heart
import compose.icons.fontawesomeicons.solid.MicrophoneAlt
import compose.icons.fontawesomeicons.solid.Newspaper
import compose.icons.fontawesomeicons.solid.Play
import compose.icons.fontawesomeicons.solid.Plus
import compose.icons.fontawesomeicons.solid.ShieldAlt
import compose.icons.fontawesomeicons.solid.Star
import compose.icons.fontawesomeicons.solid.Times
import compose.icons.fontawesomeicons.solid.Video
import java.util.Locale

@Composable
fun DiscoverScreen(
    uiState: UiState<DiscoverUiModel>,
    downloads: Map<String, MovieDownloadState>,
    continueWatching: List<WatchProgressEntry> = emptyList(),
    onResumeWatching: (WatchProgressEntry) -> Unit = {},
    onRemoveContinueWatching: (WatchProgressEntry) -> Unit = {},
    availableAppUpdate: AppUpdateInfo? = null,
    onTriggerAppUpdate: (AppUpdateInfo) -> Unit = {},
    onOpenMovieDetail: (PublishedMovie) -> Unit,
    onWatchMovie: (PublishedMovie) -> Unit,
    onDownloadMovie: (PublishedMovie) -> Unit,
    onPlayDownloadedMovie: (MovieDownloadState) -> Unit,
    onToggleFavorite: (PublishedMovie, Boolean) -> Unit,
    onOpenCuratorStudio: () -> Unit,
    onSelectQuickGenre: (Int?) -> Unit,
    onOpenVjNarrator: (String) -> Unit,
    onOpenNews: () -> Unit = {},
    onOpenFootballHub: () -> Unit = {},
    onOpenRadioHub: () -> Unit = {},
    entitlementState: TrialEntitlementState = TrialEntitlementState.Guest,
    onOpenMembershipDetails: () -> Unit = {},
    selectedMode: DiscoverTabMode = DiscoverTabMode.VJ_MOVIES,
    onSelectMode: (DiscoverTabMode) -> Unit = {},
    liveBroadcastChannels: List<LiveMatchChannel> = emptyList(),
    isCuratorAdmin: Boolean = (uiState as? UiState.Success)?.data?.isCuratorAdmin == true,
    onWatchLiveBroadcastChannel: (LiveMatchChannel) -> Unit = {},
    onRefreshLiveBroadcasts: () -> Unit = {},
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    val vjCount = (uiState as? UiState.Success)?.data?.publishedMovies?.size ?: 0
    val activeBroadcasts = remember(liveBroadcastChannels) {
        liveBroadcastChannels.distinctBy { it.id }.filter { it.active }
    }
    val liveCount = remember(activeBroadcasts) {
        activeBroadcasts.count { it.liveNow }.takeIf { it > 0 } ?: activeBroadcasts.size
    }
    var dismissedTrialBanner by rememberSaveable { mutableStateOf(false) }
    var dismissedFestiveBanner by rememberSaveable { mutableStateOf(false) }
    val currentFestiveSeason = remember { FestiveSeasonHelper.getCurrentSeason() }

    val discoverTabs = remember(vjCount, liveCount) {
        listOf(
            SilverScreenModeTab(
                id = DiscoverTabMode.VJ_MOVIES.id,
                label = "VJ Movies",
                icon = FontAwesomeIcons.Solid.Film,
                badgeText = if (vjCount > 0) vjCount.toString() else null,
                testTag = "discover_mode_vj_movies"
            ),
            SilverScreenModeTab(
                id = DiscoverTabMode.LIVE_BROADCASTS.id,
                label = "Live Broadcasts",
                icon = FontAwesomeIcons.Solid.BroadcastTower,
                badgeText = if (liveCount > 0) liveCount.toString() else "LIVE",
                isLiveBadge = true,
                testTag = "discover_mode_live_broadcasts"
            )
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(PrimaryBackground)
    ) {
        SilverScreenModeTabs(
            tabs = discoverTabs,
            selectedTabId = selectedMode.id,
            onSelectTab = { tabId ->
                val nextMode = DiscoverTabMode.entries.firstOrNull { it.id == tabId }
                    ?: DiscoverTabMode.VJ_MOVIES
                onSelectMode(nextMode)
            },
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
        )

        if (selectedMode == DiscoverTabMode.LIVE_BROADCASTS) {
            LiveBroadcastsDiscoverContent(
                channels = liveBroadcastChannels,
                isCuratorAdmin = isCuratorAdmin,
                onWatchChannel = onWatchLiveBroadcastChannel,
                onOpenCuratorStudio = onOpenCuratorStudio,
                onRefreshChannels = onRefreshLiveBroadcasts,
                modifier = Modifier.weight(1f)
            )
            return@Column
        }

        when (uiState) {
            is UiState.Loading -> DiscoverSkeleton(modifier = Modifier.weight(1f))
            is UiState.Error -> ErrorStateCard(
                message = uiState.message,
                onRetry = onRetry,
                modifier = Modifier.weight(1f)
            )
            is UiState.Success -> {
                val data = uiState.data

                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(top = 4.dp, bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    if (currentFestiveSeason.isFestive && !dismissedFestiveBanner) {
                        item(key = "festive_holiday_banner") {
                            val holidayGenreId = remember(data.availableGenres) {
                                data.availableGenres.firstOrNull { genre ->
                                    genre.name.contains("Family", ignoreCase = true) ||
                                        genre.name.contains("Comedy", ignoreCase = true) ||
                                        genre.name.contains("Animation", ignoreCase = true)
                                }?.id
                            }
                            FestiveHolidayBanner(
                                season = currentFestiveSeason,
                                onExploreClick = holidayGenreId?.let { gid ->
                                    { onSelectQuickGenre(gid) }
                                },
                                onDismiss = { dismissedFestiveBanner = true }
                            )
                        }
                    }

                    if (data.isKidsMode) {
                        item(key = "kids_mode_active_banner") {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = LiveGreenContainer,
                                border = BorderStroke(1.dp, LiveGreen.copy(alpha = 0.55f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = LiveGreen.copy(alpha = 0.2f),
                                        modifier = Modifier
                                            .padding(end = 12.dp)
                                            .size(36.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = FontAwesomeIcons.Solid.ShieldAlt,
                                                contentDescription = null,
                                                tint = LiveGreenText,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Kids Mode Active",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = LiveGreenText
                                        )
                                        Text(
                                            text = "Displaying family-friendly animation & comedy titles. Mature ratings restricted.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = LiveGreenText.copy(alpha = 0.86f)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (availableAppUpdate != null) {
                        item(key = "discover_app_update_banner") {
                            DiscoverAppUpdateBannerCard(
                                updateInfo = availableAppUpdate,
                                onUpdateClick = { onTriggerAppUpdate(availableAppUpdate) },
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                        }
                    }

                    val showTrialBanner = (entitlementState is TrialEntitlementState.ActiveTrial &&
                        entitlementState.isExpiringSoon && !dismissedTrialBanner) ||
                        entitlementState is TrialEntitlementState.TrialExpired
                    if (showTrialBanner) {
                        item(key = "discover_trial_status_banner") {
                            TrialStatusBannerCard(
                                entitlementState = entitlementState,
                                onOpenDetails = onOpenMembershipDetails,
                                onDismiss = { dismissedTrialBanner = true },
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                        }
                    }

                    if (data.isCuratorAdmin) {
                        item(key = "curator_studio_card") {
                            CuratorStudioBannerCard(
                                publishedCount = data.publishedMovies.size,
                                onOpenStudio = onOpenCuratorStudio,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                        }
                    }

                    if (data.publishedMovies.isEmpty()) {
                        item(key = "empty_catalog") {
                            EmptyCatalogCard(
                                isCuratorAdmin = data.isCuratorAdmin,
                                onOpenCuratorStudio = onOpenCuratorStudio,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                            )
                        }
                        return@LazyColumn
                    }

                    if (data.featuredMovies.isNotEmpty()) {
                        item(key = "hero_pager") {
                            val pagerState = rememberPagerState(pageCount = { data.featuredMovies.size })
                            Column {
                                HorizontalPager(
                                    state = pagerState,
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                    pageSpacing = 12.dp
                                ) { page ->
                                    val movie = data.featuredMovies[page]
                                    val isFav = movie.id in data.favoriteMovieIds
                                    val dlState = downloads[movie.id]
                                    val stats = data.ratingStatsByMovieId[movie.id]
                                    val seriesSummary = data.seriesSummariesByMovieId[movie.id]
                                    FeaturedMovieHeroBanner(
                                        movie = movie,
                                        seriesSummary = seriesSummary,
                                        ratingStats = stats,
                                        isFavorite = isFav,
                                        downloadState = dlState,
                                        onCardClick = { onOpenMovieDetail(movie) },
                                        onWatchOnline = { onWatchMovie(movie) },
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
                                if (data.featuredMovies.size > 1) {
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        repeat(data.featuredMovies.size) { index ->
                                            val selected = pagerState.currentPage == index
                                            Box(
                                                modifier = Modifier
                                                    .padding(horizontal = 3.dp)
                                                    .height(6.dp)
                                                    .width(if (selected) 22.dp else 6.dp)
                                                    .clip(CircleShape)
                                                    .background(
                                                        if (selected) PrimaryGold else CharcoalBorder
                                                    )
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (continueWatching.isNotEmpty()) {
                        item(key = "continue_watching_shelf") {
                            ContinueWatchingShelf(
                                entries = continueWatching,
                                onResume = onResumeWatching,
                                onRemove = onRemoveContinueWatching
                            )
                        }
                    }

                    if (data.availableGenres.isNotEmpty()) {
                        item(key = "genre_chips") {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                SectionHeader(
                                    title = "Browse by Genre",
                                    subtitle = "${data.publishedMovies.size} live ${if (data.publishedMovies.size == 1) "movie" else "movies"} ready to stream"
                                )
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    item {
                                        val isAllSelected = data.selectedQuickGenreId == null
                                        FilterChip(
                                            selected = isAllSelected,
                                            onClick = { onSelectQuickGenre(null) },
                                            label = {
                                                Text(
                                                    text = "All Movies",
                                                    fontWeight = if (isAllSelected) FontWeight.Bold else FontWeight.Medium
                                                )
                                            },
                                            border = FilterChipDefaults.filterChipBorder(
                                                enabled = true,
                                                selected = isAllSelected,
                                                borderColor = CharcoalBorder,
                                                selectedBorderColor = PrimaryGold
                                            ),
                                            colors = FilterChipDefaults.filterChipColors(
                                                containerColor = CardSurface,
                                                labelColor = SecondaryText,
                                                selectedContainerColor = PrimaryGold,
                                                selectedLabelColor = PrimaryBackground
                                            )
                                        )
                                    }
                                    items(data.availableGenres.distinctBy { it.id }, key = { it.id }) { genre ->
                                        val isSelected = data.selectedQuickGenreId == genre.id
                                        FilterChip(
                                            selected = isSelected,
                                            onClick = {
                                                val next = if (isSelected) null else genre.id
                                                onSelectQuickGenre(next)
                                            },
                                            label = {
                                                Text(
                                                    text = genre.name,
                                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                                )
                                            },
                                            border = FilterChipDefaults.filterChipBorder(
                                                enabled = true,
                                                selected = isSelected,
                                                borderColor = CharcoalBorder,
                                                selectedBorderColor = PrimaryGold
                                            ),
                                            colors = FilterChipDefaults.filterChipColors(
                                                containerColor = CardSurface,
                                                labelColor = SecondaryText,
                                                selectedContainerColor = PrimaryGold,
                                                selectedLabelColor = PrimaryBackground
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (data.selectedQuickGenreId != null) {
                        val genreName = data.availableGenres
                            .firstOrNull { it.id == data.selectedQuickGenreId }?.name ?: "Filtered"
                        item(key = "filtered_genre_shelf") {
                            PublishedPosterShelf(
                                title = "$genreName Movies",
                                subtitle = "${data.filteredMovies.size} available to stream & download",
                                movies = data.filteredMovies,
                                seriesSummariesByMovieId = data.seriesSummariesByMovieId,
                                ratingStatsByMovieId = data.ratingStatsByMovieId,
                                favoriteMovieIds = data.favoriteMovieIds,
                                onMovieClick = onOpenMovieDetail,
                                onToggleFavorite = onToggleFavorite
                            )
                        }
                    } else {
                        item(key = "recently_uploaded_shelf") {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                SectionHeader(
                                    title = "Recently Uploaded",
                                    subtitle = "Watch online free or download for offline playback"
                                )
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    items(data.publishedMovies.distinctBy { it.id }, key = { it.id }) { movie ->
                                        val dlState = downloads[movie.id]
                                        val isFav = movie.id in data.favoriteMovieIds
                                        PublishedMovieWatchCard(
                                            movie = movie,
                                            seriesSummary = data.seriesSummariesByMovieId[movie.id],
                                            ratingStats = data.ratingStatsByMovieId[movie.id],
                                            isFavorite = isFav,
                                            downloadState = dlState,
                                            onWatchNow = { onWatchMovie(movie) },
                                            onDownloadOrPlayOffline = {
                                                if (dlState?.phase == DownloadPhase.COMPLETED && !dlState.localUri.isNullOrBlank()) {
                                                    onPlayDownloadedMovie(dlState)
                                                } else {
                                                    onDownloadMovie(movie)
                                                }
                                            },
                                            onToggleFavorite = { onToggleFavorite(movie, isFav) },
                                            onOpenDetails = { onOpenMovieDetail(movie) }
                                        )
                                    }
                                }
                            }
                        }

                        if (data.topRatedMovies.isNotEmpty()) {
                            item(key = "top_rated_shelf") {
                                PublishedPosterShelf(
                                    title = "Top Rated by Viewers",
                                    subtitle = "Live ratings from SilverScreen viewers",
                                    movies = data.topRatedMovies,
                                    seriesSummariesByMovieId = data.seriesSummariesByMovieId,
                                    ratingStatsByMovieId = data.ratingStatsByMovieId,
                                    favoriteMovieIds = data.favoriteMovieIds,
                                    onMovieClick = onOpenMovieDetail,
                                    onToggleFavorite = onToggleFavorite
                                )
                            }
                        }

                        if (data.vjNarrators.isNotEmpty()) {
                            item(key = "vj_narrators_strip") {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    SectionHeader(
                                        title = "Featured VJs",
                                        subtitle = "Browse films by narrator"
                                    )
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 16.dp),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        items(data.vjNarrators.distinctBy { it.lowercase() }, key = { it }) { vjName ->
                                            val count = data.publishedMovies.count {
                                                it.vjName.equals(vjName, ignoreCase = true)
                                            }
                                            Surface(
                                                shape = RoundedCornerShape(14.dp),
                                                color = CardSurface,
                                                border = BorderStroke(1.dp, CharcoalBorder),
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(14.dp))
                                                    .clickable { onOpenVjNarrator(vjName) }
                                                    .testTag("discover_vj_chip_$vjName")
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                                ) {
                                                    Surface(
                                                        shape = CircleShape,
                                                        color = GoldContainer,
                                                        border = BorderStroke(1.dp, SubtleGold.copy(alpha = 0.7f)),
                                                        modifier = Modifier.size(36.dp)
                                                    ) {
                                                        Box(contentAlignment = Alignment.Center) {
                                                            Icon(
                                                                imageVector = FontAwesomeIcons.Solid.MicrophoneAlt,
                                                                contentDescription = null,
                                                                tint = PrimaryGold,
                                                                modifier = Modifier.size(14.dp)
                                                            )
                                                        }
                                                    }
                                                    Column {
                                                        Text(
                                                            text = vjName,
                                                            style = MaterialTheme.typography.titleSmall,
                                                            color = PrimaryText
                                                        )
                                                        Text(
                                                            text = "$count ${if (count == 1) "Movie" else "Movies"}",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = PrimaryGold
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        data.genreShelves.distinctBy { it.genre.id }.forEach { shelf ->
                            item(key = "genre_shelf_${shelf.genre.id}") {
                                PublishedPosterShelf(
                                    title = shelf.genre.name,
                                    subtitle = "${shelf.movies.size} uploaded ${if (shelf.movies.size == 1) "title" else "titles"}",
                                    movies = shelf.movies,
                                    seriesSummariesByMovieId = data.seriesSummariesByMovieId,
                                    ratingStatsByMovieId = data.ratingStatsByMovieId,
                                    favoriteMovieIds = data.favoriteMovieIds,
                                    onMovieClick = onOpenMovieDetail,
                                    onToggleFavorite = onToggleFavorite
                                )
                            }
                        }
                    }

                    item(key = "discover_pulse_shortcuts") {
                        PulseQuickAccessRow(
                            onOpenFootballHub = onOpenFootballHub,
                            onOpenNews = onOpenNews,
                            onOpenRadio = onOpenRadioHub,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DiscoverAppUpdateBannerCard(
    updateInfo: AppUpdateInfo,
    onUpdateClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = CardSurface),
        border = BorderStroke(1.dp, SubtleGold)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            GoldContainer.copy(alpha = 0.65f),
                            CardSurface
                        )
                    )
                )
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = GoldContainer,
                        border = BorderStroke(1.dp, SubtleGold),
                        modifier = Modifier.size(36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = FontAwesomeIcons.Solid.ArrowCircleDown,
                                contentDescription = null,
                                tint = PrimaryGold,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }
                    Column {
                        Text(
                            text = "App Update Ready (v${updateInfo.latestVersionName})",
                            style = MaterialTheme.typography.titleMedium,
                            color = PrimaryText,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Release available now",
                            style = MaterialTheme.typography.labelSmall,
                            color = PrimaryGold
                        )
                    }
                }

                SilverScreenBadge(
                    text = "NEW",
                    style = SilverScreenBadgeStyle.NEW
                )
            }

            Text(
                text = updateInfo.changelog.ifBlank {
                    "A new version of SilverScreen is available. Tap below to download and install the update."
                },
                style = MaterialTheme.typography.bodySmall,
                color = SecondaryText,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            SilverScreenPrimaryButton(
                text = "Download & Update to v${updateInfo.latestVersionName}",
                icon = FontAwesomeIcons.Solid.Download,
                onClick = onUpdateClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("discover_update_app_button")
            )
        }
    }
}

@Composable
private fun EmptyCatalogCard(
    isCuratorAdmin: Boolean,
    onOpenCuratorStudio: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = CardSurface),
        border = BorderStroke(1.dp, CharcoalBorder)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(148.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_auth_cinema_banner),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    CardSurface.copy(alpha = 0.72f),
                                    CardSurface
                                )
                            )
                        )
                )
                Surface(
                    shape = CircleShape,
                    color = GoldContainer,
                    border = BorderStroke(1.5.dp, PrimaryGold),
                    modifier = Modifier
                        .size(60.dp)
                        .align(Alignment.BottomCenter)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = FontAwesomeIcons.Solid.Film,
                            contentDescription = null,
                            tint = PrimaryGold,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "No Movies Published Yet",
                    style = MaterialTheme.typography.headlineSmall,
                    color = PrimaryText,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = if (isCuratorAdmin) {
                        "Your SilverScreen catalog is live. Open Curator Studio to upload your first movie stream for viewers."
                    } else {
                        "New movies uploaded to SilverScreen will appear here in real time. Check back soon!"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = SecondaryText,
                    textAlign = TextAlign.Center
                )
                if (isCuratorAdmin) {
                    Spacer(modifier = Modifier.height(4.dp))
                    SilverScreenPrimaryButton(
                        text = "Upload First Movie",
                        icon = FontAwesomeIcons.Solid.Plus,
                        onClick = onOpenCuratorStudio,
                        modifier = Modifier.testTag("empty_open_curator_studio")
                    )
                }
            }
        }
    }
}

@Composable
private fun PulseQuickAccessRow(
    onOpenFootballHub: () -> Unit,
    onOpenNews: () -> Unit,
    onOpenRadio: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        SectionHeader(
            title = "Live Hub",
            subtitle = "Matches, daily news & Uganda FM"
        )
        Row(
            modifier = modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            PulseShortcutTile(
                title = "Football",
                subtitle = "Scores & Clips",
                accent = LiveGreen,
                icon = FontAwesomeIcons.Solid.Futbol,
                onClick = onOpenFootballHub,
                modifier = Modifier
                    .weight(1f)
                    .testTag("discover_football_hub_card")
            )
            PulseShortcutTile(
                title = "News",
                subtitle = "Headlines & TV",
                accent = PrimaryGold,
                icon = FontAwesomeIcons.Solid.Newspaper,
                onClick = onOpenNews,
                modifier = Modifier
                    .weight(1f)
                    .testTag("discover_daily_news_card")
            )
            PulseShortcutTile(
                title = "Radio FM",
                subtitle = "Live Audio",
                accent = PrimaryGold,
                icon = FontAwesomeIcons.Solid.BroadcastTower,
                onClick = onOpenRadio,
                modifier = Modifier
                    .weight(1f)
                    .testTag("discover_uganda_radio_card")
            )
        }
    }
}

@Composable
private fun PulseShortcutTile(
    title: String,
    subtitle: String,
    accent: Color,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = CardSurface),
        border = BorderStroke(1.dp, CharcoalBorder),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clickable { onClick() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = ElevatedSurface,
                border = BorderStroke(1.dp, CharcoalBorder),
                modifier = Modifier.size(36.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = accent,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = PrimaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = SecondaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ContinueWatchingShelf(
    entries: List<WatchProgressEntry>,
    onResume: (WatchProgressEntry) -> Unit,
    onRemove: (WatchProgressEntry) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionHeader(
            title = "Continue Watching",
            subtitle = "Pick up right where you paused"
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(entries.distinctBy { it.key }, key = { it.key }) { entry ->
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = CardSurface),
                    border = BorderStroke(1.dp, CharcoalBorder),
                    modifier = Modifier
                        .width(248.dp)
                        .clickable { onResume(entry) }
                        .testTag("continue_watching_card_${entry.key}")
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(124.dp)
                                .background(PrimaryBackground)
                        ) {
                            if (entry.posterUrl.isNotBlank()) {
                                SubcomposeAsyncImage(
                                    model = entry.posterUrl,
                                    contentDescription = entry.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                PosterFallback(title = entry.title, modifier = Modifier.fillMaxSize())
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.verticalGradient(
                                            colors = listOf(
                                                PrimaryBackground.copy(alpha = 0.2f),
                                                PrimaryBackground.copy(alpha = 0.82f)
                                            )
                                        )
                                    )
                            )
                            IconButton(
                                onClick = { onRemove(entry) },
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .minimumInteractiveComponentSize()
                                    .testTag("continue_watching_remove_${entry.key}")
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = PrimaryBackground.copy(alpha = 0.78f),
                                    border = BorderStroke(1.dp, CharcoalBorder)
                                ) {
                                    Icon(
                                        imageVector = FontAwesomeIcons.Solid.Times,
                                        contentDescription = "Remove from Continue Watching",
                                        tint = PrimaryText,
                                        modifier = Modifier
                                            .padding(6.dp)
                                            .size(11.dp)
                                    )
                                }
                            }
                            Surface(
                                shape = CircleShape,
                                color = PrimaryGold,
                                modifier = Modifier
                                    .size(40.dp)
                                    .align(Alignment.Center)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = FontAwesomeIcons.Solid.Play,
                                        contentDescription = "Resume ${entry.title}",
                                        tint = PrimaryBackground,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = PrimaryBackground.copy(alpha = 0.84f),
                                border = BorderStroke(1.dp, CharcoalBorder),
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(8.dp)
                            ) {
                                Text(
                                    text = entry.remainingLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = PrimaryGold,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                )
                            }
                        }

                        LinearProgressIndicator(
                            progress = { entry.progressFraction },
                            color = PrimaryGold,
                            trackColor = ElevatedSurface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = entry.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = PrimaryText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val pct = (entry.progressFraction * 100f).toInt().coerceIn(1, 99)
                                val epDetail = entry.subtitle.ifBlank {
                                    if (entry.isSeries) "S${entry.seasonNumber} E${entry.episodeNumber}" else "Paused"
                                }
                                Text(
                                    text = "$pct% watched • $epDetail",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SecondaryText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = GoldContainer,
                                border = BorderStroke(1.dp, SubtleGold)
                            ) {
                                Text(
                                    text = "Resume",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = PrimaryGold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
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
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = CardSurface),
        border = BorderStroke(1.dp, SubtleGold),
        modifier = modifier
            .fillMaxWidth()
            .testTag("discover_curator_studio_card")
            .clickable { onOpenStudio() }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            GoldContainer.copy(alpha = 0.55f),
                            CardSurface
                        )
                    )
                )
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = GoldContainer,
                border = BorderStroke(1.dp, SubtleGold),
                modifier = Modifier.size(42.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = FontAwesomeIcons.Solid.Video,
                        contentDescription = null,
                        tint = PrimaryGold,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "Curator Studio",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = PrimaryText
                )
                Text(
                    text = if (publishedCount == 0) {
                        "Upload & manage your first movie stream"
                    } else {
                        "$publishedCount live ${if (publishedCount == 1) "film" else "films"} • Upload & manage"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = SecondaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Button(
                onClick = onOpenStudio,
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = PrimaryGold,
                    contentColor = PrimaryBackground
                ),
                contentPadding = PaddingValues(horizontal = 14.dp),
                modifier = Modifier.height(42.dp)
            ) {
                Text(
                    text = "Studio",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun FeaturedMovieHeroBanner(
    movie: PublishedMovie,
    seriesSummary: SeriesSummary?,
    ratingStats: MovieRatingStats?,
    isFavorite: Boolean,
    downloadState: MovieDownloadState?,
    onCardClick: () -> Unit,
    onWatchOnline: () -> Unit,
    onDownloadOrPlayOffline: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    val hasRatings = (ratingStats?.ratingCount ?: 0) > 0
    val isDlDone = downloadState?.phase == DownloadPhase.COMPLETED && !downloadState.localUri.isNullOrBlank()
    val isDlBusy = downloadState?.phase == DownloadPhase.QUEUED || downloadState?.phase == DownloadPhase.DOWNLOADING

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .height(304.dp)
            .testTag("hero_movie_${movie.id}")
            .clickable { onCardClick() },
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = CardSurface),
        border = BorderStroke(1.dp, SubtleGold)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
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
                                PrimaryBackground.copy(alpha = 0.16f),
                                PrimaryBackground.copy(alpha = 0.56f),
                                PrimaryBackground.copy(alpha = 0.96f)
                            )
                        )
                    )
            )

            Canvas(modifier = Modifier.fillMaxSize()) {
                val glowCenter = Offset(size.width * 0.18f, size.height * 0.72f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            PrimaryGold.copy(alpha = 0.14f),
                            Color.Transparent
                        ),
                        center = glowCenter,
                        radius = size.maxDimension * 0.52f
                    ),
                    center = glowCenter,
                    radius = size.maxDimension * 0.52f
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp)
                    .align(Alignment.TopCenter),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SilverScreenBadge(
                    text = if (movie.vjName.isNotBlank()) movie.vjName else "Streaming Free",
                    style = SilverScreenBadgeStyle.LIVE,
                    leadingIcon = FontAwesomeIcons.Solid.BroadcastTower
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = PrimaryBackground.copy(alpha = 0.88f),
                        border = BorderStroke(1.dp, CharcoalBorder)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Icon(
                                imageVector = FontAwesomeIcons.Solid.Star,
                                contentDescription = null,
                                tint = PrimaryGold,
                                modifier = Modifier.size(11.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (hasRatings) {
                                    String.format(
                                        Locale.US,
                                        "%.1f (%d)",
                                        ratingStats?.averageRating ?: 0.0,
                                        ratingStats?.ratingCount ?: 0
                                    )
                                } else {
                                    "New"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = PrimaryText
                            )
                        }
                    }

                    IconButton(
                        onClick = onToggleFavorite,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("hero_favorite_${movie.id}")
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = PrimaryBackground.copy(alpha = 0.88f),
                            border = BorderStroke(
                                1.dp,
                                if (isFavorite) PrimaryGold.copy(alpha = 0.6f) else CharcoalBorder
                            ),
                            modifier = Modifier.size(36.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (isFavorite) FontAwesomeIcons.Solid.Heart else FontAwesomeIcons.Regular.Heart,
                                    contentDescription = if (isFavorite) "Remove from Favorites" else "Add to Favorites",
                                    tint = if (isFavorite) PrimaryGold else PrimaryText,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                    }
                }
            }

            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SilverScreenBadge(
                        text = "FEATURED PREMIERE",
                        style = SilverScreenBadgeStyle.FEATURED
                    )
                    if (seriesSummary != null) {
                        SilverScreenBadge(
                            text = seriesSummary.formattedBadge,
                            style = SilverScreenBadgeStyle.SERIES
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = movie.title,
                    style = MaterialTheme.typography.headlineMedium,
                    color = PrimaryText,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (movie.overview.isNotBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = movie.overview,
                        style = MaterialTheme.typography.bodySmall,
                        color = SecondaryText,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.height(14.dp))
                if (seriesSummary != null) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = onCardClick,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = PrimaryGold,
                                contentColor = PrimaryBackground
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("hero_episodes_${movie.id}")
                        ) {
                            Icon(
                                imageVector = FontAwesomeIcons.Solid.Film,
                                contentDescription = null,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Episodes", fontWeight = FontWeight.Bold, maxLines = 1)
                        }

                        OutlinedButton(
                            onClick = onWatchOnline,
                            border = BorderStroke(1.dp, SubtleGold),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = SecondaryBackground.copy(alpha = 0.85f),
                                contentColor = PrimaryGold
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("hero_watch_${movie.id}")
                        ) {
                            Icon(
                                imageVector = FontAwesomeIcons.Solid.Play,
                                contentDescription = null,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(modifier = Modifier.width(7.dp))
                            Text("Watch S${movie.seasonNumber} E${movie.episodeNumber}", maxLines = 1)
                        }
                    }
                } else {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = onWatchOnline,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = PrimaryGold,
                                contentColor = PrimaryBackground
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("hero_watch_${movie.id}")
                        ) {
                            Icon(
                                imageVector = FontAwesomeIcons.Solid.Play,
                                contentDescription = null,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.action_watch_movie),
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }

                        OutlinedButton(
                            onClick = onDownloadOrPlayOffline,
                            border = BorderStroke(
                                1.dp,
                                if (isDlDone) LiveGreen else CharcoalBorder
                            ),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = SecondaryBackground.copy(alpha = 0.88f),
                                contentColor = if (isDlDone) LiveGreen else PrimaryText
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("hero_download_${movie.id}")
                        ) {
                            Icon(
                                imageVector = if (isDlDone) FontAwesomeIcons.Solid.CheckCircle else FontAwesomeIcons.Solid.Download,
                                contentDescription = null,
                                tint = if (isDlDone) LiveGreen else PrimaryGold,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(7.dp))
                            Text(
                                text = when {
                                    isDlDone -> "Play Offline"
                                    isDlBusy -> "${downloadState.progressPercent}%"
                                    else -> stringResource(R.string.action_download_movie)
                                },
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PublishedMovieWatchCard(
    movie: PublishedMovie,
    seriesSummary: SeriesSummary?,
    ratingStats: MovieRatingStats?,
    isFavorite: Boolean,
    downloadState: MovieDownloadState?,
    onWatchNow: () -> Unit,
    onDownloadOrPlayOffline: () -> Unit,
    onToggleFavorite: () -> Unit,
    onOpenDetails: () -> Unit
) {
    val hasRatings = (ratingStats?.ratingCount ?: 0) > 0

    Card(
        modifier = Modifier
            .width(256.dp)
            .testTag("streaming_now_card_${movie.id}")
            .clickable { onOpenDetails() },
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = CardSurface),
        border = BorderStroke(1.dp, CharcoalBorder)
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(138.dp)
                    .background(ElevatedSurface)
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
                                    PrimaryBackground.copy(alpha = 0.62f)
                                )
                            )
                        )
                )

                if (hasRatings) {
                    Surface(
                        shape = RoundedCornerShape(7.dp),
                        color = PrimaryBackground.copy(alpha = 0.9f),
                        border = BorderStroke(1.dp, CharcoalBorder),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Icon(
                                imageVector = FontAwesomeIcons.Solid.Star,
                                contentDescription = null,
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
                            .padding(10.dp)
                    )
                }

                IconButton(
                    onClick = onToggleFavorite,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .minimumInteractiveComponentSize()
                        .padding(4.dp)
                        .testTag("watch_card_favorite_${movie.id}")
                ) {
                    Surface(
                        shape = CircleShape,
                        color = PrimaryBackground.copy(alpha = 0.88f),
                        border = BorderStroke(1.dp, CharcoalBorder),
                        modifier = Modifier.size(34.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isFavorite) FontAwesomeIcons.Solid.Heart else FontAwesomeIcons.Regular.Heart,
                                contentDescription = if (isFavorite) "Remove from Favorites" else "Add to Favorites",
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
                            .padding(10.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (seriesSummary != null) {
                    SilverScreenBadge(
                        text = seriesSummary.compactBadge,
                        style = SilverScreenBadgeStyle.SERIES
                    )
                }

                Text(
                    text = movie.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = PrimaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                val meta = if (seriesSummary != null) {
                    listOfNotNull(
                        movie.releaseYear.takeIf { it.isNotBlank() },
                        if (seriesSummary.seasonCount > 1) "${seriesSummary.seasonCount} Seasons" else "Season ${seriesSummary.seasonNumbers.firstOrNull() ?: 1}",
                        "${seriesSummary.episodeCount} ${if (seriesSummary.episodeCount == 1) "Episode" else "Episodes"}"
                    ).joinToString(" • ")
                } else {
                    listOfNotNull(
                        movie.releaseYear.takeIf { it.isNotBlank() },
                        movie.runtimeMinutes.takeIf { it > 0L }?.let { movie.formattedRuntime }
                    ).joinToString(" • ")
                }

                if (meta.isNotBlank()) {
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.bodySmall,
                        color = SecondaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (seriesSummary != null) {
                    Button(
                        onClick = onOpenDetails,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = PrimaryGold,
                            contentColor = PrimaryBackground
                        ),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("browse_series_episodes_${movie.id}")
                    ) {
                        Icon(
                            imageVector = FontAwesomeIcons.Solid.Film,
                            contentDescription = null,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(7.dp))
                        Text(
                            text = "View Seasons & Episodes",
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onWatchNow,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = PrimaryGold,
                                contentColor = PrimaryBackground
                            ),
                            shape = RoundedCornerShape(10.dp),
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
                                fontWeight = FontWeight.Bold,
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
                                if (isDone) LiveGreen else CharcoalBorder
                            ),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = ElevatedSurface,
                                contentColor = if (isDone) LiveGreen else PrimaryText
                            ),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("download_published_movie_${movie.id}")
                        ) {
                            Icon(
                                imageVector = if (isDone) FontAwesomeIcons.Solid.CheckCircle else FontAwesomeIcons.Solid.Download,
                                contentDescription = null,
                                tint = if (isDone) LiveGreen else PrimaryGold,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = when {
                                    isDone -> "Downloaded"
                                    isBusy -> "${downloadState.progressPercent}%"
                                    else -> "Download"
                                },
                                color = if (isDone) LiveGreen else PrimaryText,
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

@Composable
private fun PublishedPosterShelf(
    title: String,
    subtitle: String,
    movies: List<PublishedMovie>,
    seriesSummariesByMovieId: Map<String, SeriesSummary> = emptyMap(),
    ratingStatsByMovieId: Map<String, MovieRatingStats>,
    favoriteMovieIds: Set<String>,
    onMovieClick: (PublishedMovie) -> Unit,
    onToggleFavorite: (PublishedMovie, Boolean) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionHeader(title = title, subtitle = subtitle)
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(movies.distinctBy { it.id }, key = { it.id }) { movie ->
                PublishedMoviePosterCard(
                    movie = movie,
                    seriesSummary = seriesSummariesByMovieId[movie.id],
                    ratingStats = ratingStatsByMovieId[movie.id],
                    isFavorite = movie.id in favoriteMovieIds,
                    onMovieClick = onMovieClick,
                    onToggleFavorite = onToggleFavorite,
                    modifier = Modifier.width(146.dp)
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
                    .height(280.dp)
                    .clip(RoundedCornerShape(18.dp))
            )
        }
        items(2) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ShimmerBox(
                    modifier = Modifier
                        .width(180.dp)
                        .height(22.dp)
                        .clip(RoundedCornerShape(8.dp))
                )
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    repeat(3) {
                        ShimmerBox(
                            modifier = Modifier
                                .width(146.dp)
                                .height(228.dp)
                                .clip(RoundedCornerShape(16.dp))
                        )
                    }
                }
            }
        }
    }
}
