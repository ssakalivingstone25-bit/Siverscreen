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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import com.example.R
import com.example.data.download.DownloadPhase
import com.example.data.download.MovieDownloadState
import com.example.model.AppUpdateInfo
import com.example.model.MovieRatingStats
import com.example.model.PublishedMovie
import com.example.model.SeriesSummary
import com.example.model.TrialEntitlementState
import com.example.model.UiState
import com.example.ui.components.ErrorStateCard
import com.example.ui.components.FestiveHolidayBanner
import com.example.ui.components.PosterFallback
import com.example.ui.components.PublishedMoviePosterCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.ShimmerBox
import com.example.ui.components.SilverScreenModeTab
import com.example.ui.components.SilverScreenModeTabs
import com.example.ui.components.TrialStatusBannerCard
import com.example.util.FestiveSeasonHelper
import com.example.ui.theme.AmberPrimary
import com.example.ui.theme.CinemaBrandFontFamily
import com.example.ui.theme.EmeraldMatch
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import com.example.model.AudiusTrack
import com.example.model.DiscoverTabMode
import com.example.model.MusicGenreFilter
import com.example.model.MusicSubTabMode
import com.example.model.MusicVideoItem
import com.example.model.WatchProgressEntry
import com.example.player.MusicPlaybackState
import com.example.ui.viewmodel.DiscoverUiModel
import com.example.ui.viewmodel.MusicUiState
import compose.icons.fontawesomeicons.solid.Music
import compose.icons.fontawesomeicons.solid.Times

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
    musicUiState: MusicUiState = MusicUiState(),
    musicPlaybackState: MusicPlaybackState = MusicPlaybackState(),
    onEnsureMusicLoaded: () -> Unit = {},
    onSelectMusicGenre: (MusicGenreFilter) -> Unit = {},
    onMusicSearchQueryChange: (String) -> Unit = {},
    onRefreshMusic: () -> Unit = {},
    onPlayMusicTrack: (AudiusTrack, List<AudiusTrack>) -> Unit = { _, _ -> },
    onToggleMusicPlayPause: () -> Unit = {},
    onNextMusicTrack: () -> Unit = {},
    onPrevMusicTrack: () -> Unit = {},
    onToggleMusicMute: () -> Unit = {},
    onSeekMusicFraction: (Float) -> Unit = {},
    onStopMusic: () -> Unit = {},
    onPlayCuratorMusicAudio: (PublishedMovie) -> Unit = {},
    onDownloadMusicTrack: (AudiusTrack) -> Unit = {},
    onPlayDownloadedMusicTrack: (MovieDownloadState) -> Unit = {},
    onSelectMusicSubTab: (MusicSubTabMode) -> Unit = {},
    onWatchMusicVideo: (MusicVideoItem) -> Unit = {},
    onDownloadMusicVideo: (MusicVideoItem) -> Unit = {},
    onDownloadCuratorMusicRelease: (PublishedMovie) -> Unit = onDownloadMovie,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    val vjCount = (uiState as? UiState.Success)?.data?.publishedMovies?.size ?: 0
    val curatorMusicReleases = (uiState as? UiState.Success)?.data?.curatorMusicReleases.orEmpty()
    val isCuratorAdmin = (uiState as? UiState.Success)?.data?.isCuratorAdmin ?: false
    var dismissedTrialBanner by rememberSaveable { mutableStateOf(false) }
    var dismissedFestiveBanner by rememberSaveable { mutableStateOf(false) }
    val currentFestiveSeason = remember { FestiveSeasonHelper.getCurrentSeason() }

    LaunchedEffect(selectedMode) {
        if (selectedMode == DiscoverTabMode.MUSIC_VIDEOS) {
            onEnsureMusicLoaded()
        }
    }

    val discoverTabs = remember(vjCount) {
        listOf(
            SilverScreenModeTab(
                id = DiscoverTabMode.VJ_MOVIES.id,
                label = "VJ Movies",
                icon = FontAwesomeIcons.Solid.Film,
                badgeText = if (vjCount > 0) vjCount.toString() else null,
                testTag = "discover_mode_vj_movies"
            ),
            SilverScreenModeTab(
                id = DiscoverTabMode.MUSIC_VIDEOS.id,
                label = "Music & Videos",
                icon = FontAwesomeIcons.Solid.Music,
                badgeText = "LIVE",
                isLiveBadge = true,
                testTag = "discover_mode_music_videos"
            )
        )
    }

    Column(modifier = modifier.fillMaxSize()) {
        SilverScreenModeTabs(
            tabs = discoverTabs,
            selectedTabId = selectedMode.id,
            onSelectTab = { tabId ->
                val nextMode = DiscoverTabMode.entries.firstOrNull { it.id == tabId }
                    ?: DiscoverTabMode.VJ_MOVIES
                onSelectMode(nextMode)
            },
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
        )

        if (selectedMode == DiscoverTabMode.MUSIC_VIDEOS) {
            MusicVideosDiscoverFeed(
                musicUiState = musicUiState,
                musicPlaybackState = musicPlaybackState,
                curatorMusicReleases = curatorMusicReleases,
                isCuratorAdmin = isCuratorAdmin,
                onSelectSubTab = onSelectMusicSubTab,
                onSelectGenre = onSelectMusicGenre,
                onSearchQueryChange = onMusicSearchQueryChange,
                onRefresh = onRefreshMusic,
                onPlayTrack = onPlayMusicTrack,
                onTogglePlayPause = onToggleMusicPlayPause,
                onNextTrack = onNextMusicTrack,
                onPrevTrack = onPrevMusicTrack,
                onToggleMute = onToggleMusicMute,
                onSeekFraction = onSeekMusicFraction,
                onStopMusic = onStopMusic,
                onWatchCuratorVideo = onWatchMovie,
                onPlayCuratorAudio = onPlayCuratorMusicAudio,
                onOpenMovieDetail = onOpenMovieDetail,
                onOpenCuratorStudio = onOpenCuratorStudio,
                downloads = downloads,
                onDownloadTrack = onDownloadMusicTrack,
                onPlayDownloadedTrack = onPlayDownloadedMusicTrack,
                onDownloadCuratorRelease = onDownloadCuratorMusicRelease,
                onPlayDownloadedMovie = onPlayDownloadedMovie,
                onWatchMusicVideo = onWatchMusicVideo,
                onDownloadMusicVideo = onDownloadMusicVideo,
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
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(top = 6.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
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
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.tertiaryContainer,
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
                                    color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.14f),
                                    modifier = Modifier
                                        .padding(end = 12.dp)
                                        .size(38.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = FontAwesomeIcons.Solid.ShieldAlt,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Kids Mode Active",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer
                                    )
                                    Text(
                                        text = "Displaying family-friendly animation & comedy titles. Mature ratings restricted.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.85f)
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

                // 1. Featured Uploaded Movies Hero Carousel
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
                }

                // 1b. Continue Watching Row (local saved playback positions)
                if (continueWatching.isNotEmpty()) {
                    item(key = "continue_watching_shelf") {
                        ContinueWatchingShelf(
                            entries = continueWatching,
                            onResume = onResumeWatching,
                            onRemove = onRemoveContinueWatching
                        )
                    }
                }

                // 2. Genre Filter Chips (derived strictly from uploaded movies)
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
                                    FilterChip(
                                        selected = data.selectedQuickGenreId == null,
                                        onClick = { onSelectQuickGenre(null) },
                                        label = { Text("All Movies") },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                        )
                                    )
                                }
                                items(data.availableGenres.distinctBy { it.id }, key = { it.id }) { genre ->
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

                // 3. Filtered Genre Shelf OR Standard Production Shelves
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
                    // Recently Uploaded Watch Cards (Watch Online + Download)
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

                    // Top Rated by Viewers (only shown once real community ratings exist)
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

                    // Active VJ Narrators Strip (only from real uploaded movies)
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
                                            shape = MaterialTheme.shapes.medium,
                                            color = MaterialTheme.colorScheme.surfaceVariant,
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                                            modifier = Modifier
                                                .clip(MaterialTheme.shapes.medium)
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
                                                    color = MaterialTheme.colorScheme.primaryContainer,
                                                    modifier = Modifier.size(36.dp)
                                                ) {
                                                    Box(contentAlignment = Alignment.Center) {
                                                        Icon(
                                                            imageVector = FontAwesomeIcons.Solid.MicrophoneAlt,
                                                            contentDescription = null,
                                                            tint = MaterialTheme.colorScheme.primary,
                                                            modifier = Modifier.size(15.dp)
                                                        )
                                                    }
                                                }
                                                Column {
                                                    Text(
                                                        text = vjName,
                                                        style = MaterialTheme.typography.titleSmall,
                                                        color = MaterialTheme.colorScheme.onSurface
                                                    )
                                                    Text(
                                                        text = "$count ${if (count == 1) "Movie" else "Movies"}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.primary
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Dynamic Genre Shelves from uploaded catalog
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

                // Compact Live Football, News & FM Radio Quick Access Strip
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
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.65f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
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
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = FontAwesomeIcons.Solid.ArrowCircleDown,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "App Update Ready (v${updateInfo.latestVersionName})",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Bold
                    )
                }

                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.primary
                ) {
                    Text(
                        text = "NEW",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimary,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Text(
                text = updateInfo.changelog.ifBlank {
                    "A new version of SilverScreen is available. Tap below to download and install the update automatically."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )

            Button(
                onClick = onUpdateClick,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("discover_update_app_button")
            ) {
                Icon(
                    imageVector = FontAwesomeIcons.Solid.Download,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Download & Update to v${updateInfo.latestVersionName}")
            }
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
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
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
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
                                    MaterialTheme.colorScheme.surfaceVariant
                                )
                            )
                        )
                )
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
                    modifier = Modifier
                        .size(62.dp)
                        .align(Alignment.BottomCenter)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = FontAwesomeIcons.Solid.Film,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(26.dp)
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
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = if (isCuratorAdmin) {
                        "Your SilverScreen catalog is live. Open Curator Studio to upload your first movie stream for viewers."
                    } else {
                        "New movies uploaded to SilverScreen will appear here in real time. Check back soon!"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                if (isCuratorAdmin) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Button(
                        onClick = onOpenCuratorStudio,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("empty_open_curator_studio")
                    ) {
                        Icon(
                            imageVector = FontAwesomeIcons.Solid.Plus,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Upload First Movie")
                    }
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
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PulseShortcutTile(
                title = "Football",
                subtitle = "Scores & Clips",
                accent = EmeraldMatch,
                icon = FontAwesomeIcons.Solid.Futbol,
                onClick = onOpenFootballHub,
                modifier = Modifier
                    .weight(1f)
                    .testTag("discover_football_hub_card")
            )
            PulseShortcutTile(
                title = "News",
                subtitle = "Headlines & TV",
                accent = MaterialTheme.colorScheme.primary,
                icon = FontAwesomeIcons.Solid.Newspaper,
                onClick = onOpenNews,
                modifier = Modifier
                    .weight(1f)
                    .testTag("discover_daily_news_card")
            )
            PulseShortcutTile(
                title = "Radio FM",
                subtitle = "Live Audio",
                accent = AmberPrimary,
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
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outline),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clickable { onClick() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = accent.copy(alpha = 0.16f),
                modifier = Modifier.size(34.dp)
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
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    border = BorderStroke(1.dp, AmberPrimary.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .width(244.dp)
                        .clickable { onResume(entry) }
                        .testTag("continue_watching_card_${entry.key}")
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(118.dp)
                                .background(Color.Black)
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
                                            colors = listOf(Color.Black.copy(alpha = 0.2f), Color.Black.copy(alpha = 0.78f))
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
                                    color = Color.Black.copy(alpha = 0.72f)
                                ) {
                                    Icon(
                                        imageVector = FontAwesomeIcons.Solid.Times,
                                        contentDescription = "Remove from Continue Watching",
                                        tint = Color.White,
                                        modifier = Modifier
                                            .padding(6.dp)
                                            .size(11.dp)
                                    )
                                }
                            }
                            Surface(
                                shape = CircleShape,
                                color = AmberPrimary,
                                modifier = Modifier
                                    .size(40.dp)
                                    .align(Alignment.Center)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = FontAwesomeIcons.Solid.Play,
                                        contentDescription = "Resume ${entry.title}",
                                        tint = Color.Black,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = Color.Black.copy(alpha = 0.76f),
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(8.dp)
                            ) {
                                Text(
                                    text = entry.remainingLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = AmberPrimary,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                )
                            }
                        }

                        LinearProgressIndicator(
                            progress = { entry.progressFraction },
                            color = AmberPrimary,
                            trackColor = MaterialTheme.colorScheme.outlineVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                        )

                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = entry.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = entry.subtitle.ifBlank {
                                    if (entry.isSeries) "S${entry.seasonNumber} E${entry.episodeNumber}" else "Tap to resume"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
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
private fun CuratorStudioBannerCard(
    publishedCount: Int,
    onOpenStudio: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("discover_curator_studio_card")
            .clickable { onOpenStudio() }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                modifier = Modifier.size(38.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = FontAwesomeIcons.Solid.Video,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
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
                        "Publish your first movie stream"
                    } else {
                        "$publishedCount live ${if (publishedCount == 1) "film" else "films"} • Upload & manage"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Button(
                onClick = onOpenStudio,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                contentPadding = PaddingValues(horizontal = 14.dp),
                modifier = Modifier.height(42.dp)
            ) {
                Text("Studio", style = MaterialTheme.typography.labelLarge)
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
            .height(290.dp)
            .testTag("hero_movie_${movie.id}")
            .clickable { onCardClick() },
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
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
                                Color.Transparent,
                                MaterialTheme.colorScheme.background.copy(alpha = 0.52f),
                                MaterialTheme.colorScheme.background.copy(alpha = 0.96f)
                            )
                        )
                    )
            )

            // Warm cinema spotlight radial accent
            Canvas(modifier = Modifier.fillMaxSize()) {
                val glowCenter = Offset(size.width * 0.18f, size.height * 0.72f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            AmberPrimary.copy(alpha = 0.18f),
                            Color.Transparent
                        ),
                        center = glowCenter,
                        radius = size.maxDimension * 0.55f
                    ),
                    center = glowCenter,
                    radius = size.maxDimension * 0.55f
                )
            }

            // Top row pills: Watch Now / VJ + Live Rating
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
                            imageVector = FontAwesomeIcons.Solid.BroadcastTower,
                            contentDescription = null,
                            tint = EmeraldMatch,
                            modifier = Modifier.size(11.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (movie.vjName.isNotBlank()) movie.vjName else "Streaming Free",
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldMatch,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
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
                                color = MaterialTheme.colorScheme.onSurface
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
                            color = MaterialTheme.colorScheme.background.copy(alpha = 0.85f),
                            modifier = Modifier.size(36.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (isFavorite) FontAwesomeIcons.Solid.Heart else FontAwesomeIcons.Regular.Heart,
                                    contentDescription = if (isFavorite) "Remove from Favorites" else "Add to Favorites",
                                    tint = if (isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Bottom content & CTAs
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
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.88f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f))
                    ) {
                        Text(
                            text = "FEATURED PREMIERE",
                            fontFamily = CinemaBrandFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp,
                            letterSpacing = 1.4.sp,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    if (seriesSummary != null) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.94f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f))
                        ) {
                            Text(
                                text = seriesSummary.formattedBadge,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = movie.title,
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (movie.overview.isNotBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = movie.overview,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            shape = MaterialTheme.shapes.small,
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
                            Text("Episodes", maxLines = 1)
                        }

                        OutlinedButton(
                            onClick = onWatchOnline,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f),
                                contentColor = MaterialTheme.colorScheme.primary
                            ),
                            shape = MaterialTheme.shapes.small,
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
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            shape = MaterialTheme.shapes.small,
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
                            Text(stringResource(R.string.action_watch_movie), maxLines = 1)
                        }

                        OutlinedButton(
                            onClick = onDownloadOrPlayOffline,
                            border = BorderStroke(
                                1.dp,
                                if (isDlDone) EmeraldMatch else MaterialTheme.colorScheme.primary
                            ),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f),
                                contentColor = if (isDlDone) EmeraldMatch else MaterialTheme.colorScheme.primary
                            ),
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("hero_download_${movie.id}")
                        ) {
                            Icon(
                                imageVector = if (isDlDone) FontAwesomeIcons.Solid.CheckCircle else FontAwesomeIcons.Solid.Download,
                                contentDescription = null,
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
            .width(254.dp)
            .testTag("streaming_now_card_${movie.id}")
            .clickable { onOpenDetails() },
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(134.dp)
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

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.background.copy(alpha = 0.88f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        if (hasRatings) {
                            Icon(
                                imageVector = FontAwesomeIcons.Solid.Star,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(11.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = String.format(Locale.US, "%.1f", ratingStats?.averageRating ?: 0.0),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.Bold
                            )
                        } else {
                            Text(
                                text = "HD",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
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
                        color = MaterialTheme.colorScheme.background.copy(alpha = 0.85f),
                        modifier = Modifier.size(34.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isFavorite) FontAwesomeIcons.Solid.Heart else FontAwesomeIcons.Regular.Heart,
                                contentDescription = if (isFavorite) "Remove from Favorites" else "Add to Favorites",
                                tint = if (isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }

                if (movie.vjName.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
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
                                color = MaterialTheme.colorScheme.onSurface,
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
                if (seriesSummary != null) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer
                    ) {
                        Text(
                            text = seriesSummary.compactBadge,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                }

                Text(
                    text = movie.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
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
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (seriesSummary != null) {
                    Button(
                        onClick = onOpenDetails,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        shape = MaterialTheme.shapes.small,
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
                                if (isDone) EmeraldMatch else MaterialTheme.colorScheme.outlineVariant
                            ),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = MaterialTheme.colorScheme.surface,
                                contentColor = if (isDone) EmeraldMatch else MaterialTheme.colorScheme.onSurface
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
                                    isDone -> "Downloaded"
                                    isBusy -> "${downloadState.progressPercent}%"
                                    else -> "Download"
                                },
                                color = if (isDone) EmeraldMatch else MaterialTheme.colorScheme.onSurface,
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
                    modifier = Modifier.width(132.dp)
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
        items(2) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ShimmerBox(
                    modifier = Modifier
                        .width(180.dp)
                        .height(22.dp)
                        .clip(MaterialTheme.shapes.small)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    repeat(3) {
                        ShimmerBox(
                            modifier = Modifier
                                .width(148.dp)
                                .height(220.dp)
                                .clip(MaterialTheme.shapes.medium)
                        )
                    }
                }
            }
        }
    }
}
