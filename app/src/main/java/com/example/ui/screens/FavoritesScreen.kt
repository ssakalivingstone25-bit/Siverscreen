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
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import com.example.ui.components.SilverScreenModeTab
import com.example.ui.components.SilverScreenModeTabs
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import com.example.R
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Switch
import androidx.compose.ui.text.font.FontWeight
import com.example.data.local.DataUsageEstimator
import com.example.data.local.DownloadScheduleMode
import compose.icons.fontawesomeicons.solid.Clock
import compose.icons.fontawesomeicons.solid.Wifi
import com.example.data.download.DownloadPhase
import com.example.data.download.MovieDownloadState
import com.example.model.MovieRatingStats
import com.example.model.OriginalCinemaFilm
import com.example.model.PublishedMovie
import com.example.model.UiState
import com.example.ui.components.ErrorStateCard
import com.example.ui.components.PosterFallback
import com.example.ui.components.ShimmerBox
import com.example.ui.theme.AmberPrimary
import com.example.ui.theme.EmeraldMatch
import com.example.ui.viewmodel.FavoritesUiModel
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Regular
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.regular.TrashAlt
import compose.icons.fontawesomeicons.solid.Bookmark
import compose.icons.fontawesomeicons.solid.CheckCircle
import compose.icons.fontawesomeicons.solid.Download
import compose.icons.fontawesomeicons.solid.Film
import compose.icons.fontawesomeicons.solid.Heart
import compose.icons.fontawesomeicons.solid.Play
import compose.icons.fontawesomeicons.solid.SignInAlt
import compose.icons.fontawesomeicons.solid.ShieldAlt
import compose.icons.fontawesomeicons.solid.Star
import androidx.compose.ui.platform.LocalContext
import com.example.util.PrivacyPolicyHelper
import java.util.Locale

@Composable
fun FavoritesScreen(
    uiState: UiState<FavoritesUiModel>,
    isSignedIn: Boolean,
    downloads: Map<String, MovieDownloadState>,
    originalBookmarks: List<OriginalCinemaFilm> = emptyList(),
    autoDataSaverOnMobileData: Boolean = true,
    downloadScheduleMode: DownloadScheduleMode = DownloadScheduleMode.ANY_NETWORK,
    onToggleAutoDataSaver: (Boolean) -> Unit = {},
    onSelectDownloadScheduleMode: (DownloadScheduleMode) -> Unit = {},
    onDownloadNowOverride: (String) -> Unit = {},
    onSignInClick: () -> Unit,
    onOpenMovieDetail: (PublishedMovie) -> Unit,
    onWatchMovie: (PublishedMovie) -> Unit,
    onDownloadMovie: (PublishedMovie) -> Unit,
    onPlayDownloadedMovie: (MovieDownloadState) -> Unit,
    onRemoveDownload: (String) -> Unit,
    onRemoveFavorite: (PublishedMovie) -> Unit,
    onWatchOriginalFilm: (OriginalCinemaFilm) -> Unit = {},
    onDownloadOriginalFilm: (OriginalCinemaFilm) -> Unit = {},
    onRemoveOriginalBookmark: (OriginalCinemaFilm) -> Unit = {},
    onExploreOriginalsClick: () -> Unit = {},
    onExploreClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) }
    val downloadList = remember(downloads) { downloads.values.toList() }
    val favoritesCount = ((uiState as? UiState.Success)?.data?.favorites?.size ?: 0)

    Column(modifier = modifier.fillMaxSize()) {
        SilverScreenModeTabs(
            tabs = listOf(
                SilverScreenModeTab(
                    id = "0",
                    label = "Favorites",
                    icon = FontAwesomeIcons.Solid.Heart,
                    badgeText = favoritesCount.takeIf { it > 0 }?.toString(),
                    testTag = "tab_favorites"
                ),
                SilverScreenModeTab(
                    id = "1",
                    label = "Originals",
                    icon = FontAwesomeIcons.Solid.Film,
                    badgeText = originalBookmarks.size.takeIf { it > 0 }?.toString(),
                    testTag = "tab_original_bookmarks"
                ),
                SilverScreenModeTab(
                    id = "2",
                    label = "Downloads",
                    icon = FontAwesomeIcons.Solid.Download,
                    badgeText = downloadList.size.takeIf { it > 0 }?.toString(),
                    testTag = "tab_downloads"
                )
            ),
            selectedTabId = selectedTab.toString(),
            onSelectTab = { id -> selectedTab = id.toIntOrNull() ?: 0 },
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 4.dp)
        )

        if (selectedTab == 1) {
            if (originalBookmarks.isEmpty()) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    item(key = "empty_original_bookmarks") {
                        Card(
                            shape = MaterialTheme.shapes.large,
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant
                            ),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = FontAwesomeIcons.Solid.Film,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(34.dp)
                                )
                                Text(
                                    text = "No Saved Originals Yet",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Save full-length Original Cinema movies from Discover → Original Cinema to revisit or download them anytime.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Button(
                                    onClick = onExploreOriginalsClick,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                ) {
                                    Text("Browse Original Cinema")
                                }
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(originalBookmarks.distinctBy { it.id }, key = { "orig_bm_${it.id}" }) { film ->
                        val dlState = downloads["orig_${film.id}"]
                        OriginalBookmarkRowCard(
                            film = film,
                            downloadState = dlState,
                            onWatchNow = { onWatchOriginalFilm(film) },
                            onDownloadOrPlayOffline = {
                                if (dlState?.phase == DownloadPhase.COMPLETED && !dlState.localUri.isNullOrBlank()) {
                                    onPlayDownloadedMovie(dlState)
                                } else {
                                    onDownloadOriginalFilm(film)
                                }
                            },
                            onRemoveBookmark = { onRemoveOriginalBookmark(film) }
                        )
                    }
                }
            }
            return@Column
        }

        if (selectedTab == 2) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item(key = "data_saver_settings_card") {
                    DataSaverSettingsCard(
                        autoDataSaverOnMobileData = autoDataSaverOnMobileData,
                        downloadScheduleMode = downloadScheduleMode,
                        onToggleAutoDataSaver = onToggleAutoDataSaver,
                        onSelectDownloadScheduleMode = onSelectDownloadScheduleMode
                    )
                }

                if (downloadList.isEmpty()) {
                    item(key = "empty_downloads") {
                        Card(
                            shape = MaterialTheme.shapes.large,
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant
                            ),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = FontAwesomeIcons.Solid.Download,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(34.dp)
                                )
                                Text(
                                    text = "No Offline Downloads",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (isSignedIn) {
                                        "Tap Download on any movie to save it on this device for offline viewing."
                                    } else {
                                        "Watching online is free for visitors. Sign in with Google to download movies for offline viewing."
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Button(
                                    onClick = if (isSignedIn) onExploreClick else onSignInClick,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                ) {
                                    if (!isSignedIn) {
                                        Icon(
                                            imageVector = FontAwesomeIcons.Solid.SignInAlt,
                                            contentDescription = null,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Sign In to Download")
                                    } else {
                                        Text("Browse Movies")
                                    }
                                }
                            }
                        }
                    }
                } else {
                    items(downloadList.distinctBy { it.movieId }, key = { "dl_${it.movieId}" }) { dl ->
                        DownloadRowCard(
                            download = dl,
                            onPlay = { onPlayDownloadedMovie(dl) },
                            onDownloadNow = { onDownloadNowOverride(dl.movieId) },
                            onRemove = { onRemoveDownload(dl.movieId) }
                        )
                    }
                }
            }
            return@Column
        }

        // Favorites Tab
        if (!isSignedIn) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                item(key = "guest_favorites_signin") {
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant
                        ),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = FontAwesomeIcons.Solid.Heart,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(34.dp)
                            )
                            Text(
                                text = "Sign In for Favorites & Downloads",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "You can browse and watch movies online for free as a visitor. Sign in with Google to save Favorites in real time and download movies offline.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(
                                onClick = onSignInClick,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("favorites_guest_sign_in")
                            ) {
                                Icon(
                                    imageVector = FontAwesomeIcons.Solid.SignInAlt,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Sign In with Google")
                            }

                            OutlinedButton(
                                onClick = { PrivacyPolicyHelper.openPrivacyPolicy(context) },
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(44.dp)
                                    .testTag("favorites_guest_privacy_policy")
                            ) {
                                Icon(
                                    imageVector = FontAwesomeIcons.Solid.ShieldAlt,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.action_privacy_policy),
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                    }
                }
            }
            return@Column
        }

        when (uiState) {
            is UiState.Loading -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(4) {
                        ShimmerBox(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(118.dp)
                                .clip(MaterialTheme.shapes.medium)
                        )
                    }
                }
            }
            is UiState.Error -> ErrorStateCard(
                message = uiState.message,
                onRetry = onExploreClick
            )
            is UiState.Success -> {
                val favorites = uiState.data.favorites
                if (favorites.isEmpty()) {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp)
                    ) {
                        item(key = "empty_favorites") {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = MaterialTheme.shapes.large,
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                                ),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(28.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(
                                        imageVector = FontAwesomeIcons.Solid.Heart,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(38.dp)
                                    )
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Text(
                                        text = "No Favorites Yet",
                                        style = MaterialTheme.typography.titleLarge,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = "Tap the heart icon on any movie to save it to your Favorites in real time.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(modifier = Modifier.height(18.dp))
                                    Button(
                                        onClick = onExploreClick,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.primary,
                                            contentColor = MaterialTheme.colorScheme.onPrimary
                                        ),
                                        modifier = Modifier.height(48.dp)
                                    ) {
                                        Text("Browse Movies")
                                    }
                                }
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(favorites.distinctBy { it.id }, key = { it.id }) { movie ->
                            val dlState = downloads[movie.id]
                            FavoriteMovieRowCard(
                                movie = movie,
                                ratingStats = uiState.data.ratingStatsByMovieId[movie.id],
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
                                onRemoveFavorite = { onRemoveFavorite(movie) }
                            )
                        }

                        item(key = "favorites_privacy_policy_footer") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 12.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TextButton(
                                    onClick = { PrivacyPolicyHelper.openPrivacyPolicy(context) },
                                    modifier = Modifier.testTag("favorites_privacy_policy_footer_button")
                                ) {
                                    Icon(
                                        imageVector = FontAwesomeIcons.Solid.ShieldAlt,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.action_privacy_policy),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DataSaverSettingsCard(
    autoDataSaverOnMobileData: Boolean,
    downloadScheduleMode: DownloadScheduleMode,
    onToggleAutoDataSaver: (Boolean) -> Unit,
    onSelectDownloadScheduleMode: (DownloadScheduleMode) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        border = BorderStroke(1.dp, AmberPrimary.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Uganda Data Saver & Night Bundle",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Auto-start mobile streams at 360p (~234 MB/hr) & schedule offline downloads",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = autoDataSaverOnMobileData,
                    onCheckedChange = onToggleAutoDataSaver,
                    modifier = Modifier.testTag("auto_data_saver_switch")
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                DownloadScheduleMode.entries.forEach { mode ->
                    val selected = mode == downloadScheduleMode
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectDownloadScheduleMode(mode) },
                        label = {
                            Text(
                                text = mode.shortLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = when (mode) {
                                    DownloadScheduleMode.NIGHT_BUNDLE_OR_WIFI -> FontAwesomeIcons.Solid.Clock
                                    DownloadScheduleMode.WIFI_ONLY -> FontAwesomeIcons.Solid.Wifi
                                    DownloadScheduleMode.ANY_NETWORK -> FontAwesomeIcons.Solid.Download
                                },
                                contentDescription = null,
                                modifier = Modifier.size(12.dp)
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                            selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier.testTag("schedule_mode_${mode.code}")
                    )
                }
            }

            Text(
                text = downloadScheduleMode.description,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun DownloadRowCard(
    download: MovieDownloadState,
    onPlay: () -> Unit,
    onDownloadNow: () -> Unit,
    onRemove: () -> Unit
) {
    val isNightScheduled = download.phase == DownloadPhase.SCHEDULED_NIGHT
    val isDone = download.phase == DownloadPhase.COMPLETED
    val sizeEstimate = if (download.runtimeMinutes > 0L) {
        " • ${DataUsageEstimator.formatMovieEstimate(download.runtimeMinutes)}"
    } else {
        ""
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        ),
        border = BorderStroke(
            1.dp,
            when {
                isDone -> EmeraldMatch.copy(alpha = 0.55f)
                isNightScheduled -> AmberPrimary.copy(alpha = 0.55f)
                else -> MaterialTheme.colorScheme.outlineVariant
            }
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = when {
                    isDone -> FontAwesomeIcons.Solid.CheckCircle
                    isNightScheduled -> FontAwesomeIcons.Solid.Clock
                    else -> FontAwesomeIcons.Solid.Download
                },
                contentDescription = null,
                tint = when {
                    isDone -> EmeraldMatch
                    isNightScheduled -> AmberPrimary
                    else -> MaterialTheme.colorScheme.primary
                },
                modifier = Modifier.size(20.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = download.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = when (download.phase) {
                        DownloadPhase.COMPLETED -> "Ready to play offline$sizeEstimate"
                        DownloadPhase.DOWNLOADING -> "Downloading (${download.progressPercent}%)$sizeEstimate"
                        DownloadPhase.QUEUED -> (download.errorMessage ?: "Queued...") + sizeEstimate
                        DownloadPhase.SCHEDULED_NIGHT -> "Scheduled 12–6 AM / Wi-Fi$sizeEstimate"
                        DownloadPhase.FAILED -> download.errorMessage ?: "Download failed"
                        DownloadPhase.IDLE -> "Pending$sizeEstimate"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isNightScheduled) AmberPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (isNightScheduled) {
                OutlinedButton(
                    onClick = onDownloadNow,
                    contentPadding = PaddingValues(horizontal = 10.dp),
                    border = BorderStroke(1.dp, AmberPrimary),
                    modifier = Modifier
                        .height(40.dp)
                        .testTag("download_now_${download.movieId}")
                ) {
                    Text(
                        text = "Now",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = AmberPrimary
                    )
                }
            }
            if (download.phase == DownloadPhase.COMPLETED && !download.localUri.isNullOrBlank()) {
                IconButton(
                    onClick = onPlay,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        imageVector = FontAwesomeIcons.Solid.Play,
                        contentDescription = "Play offline",
                        tint = EmeraldMatch,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            IconButton(
                onClick = onRemove,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Icon(
                    imageVector = FontAwesomeIcons.Regular.TrashAlt,
                    contentDescription = "Delete download",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun FavoriteMovieRowCard(
    movie: PublishedMovie,
    ratingStats: MovieRatingStats?,
    downloadState: MovieDownloadState?,
    onOpenDetails: () -> Unit,
    onWatchNow: () -> Unit,
    onDownloadOrPlayOffline: () -> Unit,
    onRemoveFavorite: () -> Unit
) {
    val hasRatings = (ratingStats?.ratingCount ?: 0) > 0
    val isDlDone = downloadState?.phase == DownloadPhase.COMPLETED && !downloadState.localUri.isNullOrBlank()
    val isDlBusy = downloadState?.phase == DownloadPhase.QUEUED || downloadState?.phase == DownloadPhase.DOWNLOADING
    val isDlNight = downloadState?.phase == DownloadPhase.SCHEDULED_NIGHT
    val posterUrl = movie.effectivePosterUrl

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("favorite_item_${movie.id}")
            .clickable { onOpenDetails() },
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(76.dp)
                    .height(112.dp)
                    .clip(MaterialTheme.shapes.small)
                    .background(MaterialTheme.colorScheme.surfaceContainer)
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
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = onRemoveFavorite,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("remove_favorite_${movie.id}")
                    ) {
                        Icon(
                            imageVector = FontAwesomeIcons.Solid.Heart,
                            contentDescription = "Remove from Favorites",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = movie.releaseYear.ifBlank { "Feature" },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (hasRatings) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = FontAwesomeIcons.Solid.Star,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = String.format(
                                    Locale.US,
                                    "%.1f (%d)",
                                    ratingStats?.averageRating ?: 0.0,
                                    ratingStats?.ratingCount ?: 0
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onWatchNow,
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Icon(
                            imageVector = FontAwesomeIcons.Solid.Play,
                            contentDescription = null,
                            modifier = Modifier.size(11.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("Watch", maxLines = 1, style = MaterialTheme.typography.labelMedium)
                    }

                    OutlinedButton(
                        onClick = onDownloadOrPlayOffline,
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        border = BorderStroke(
                            1.dp,
                            if (isDlDone) EmeraldMatch else MaterialTheme.colorScheme.primary
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Icon(
                            imageVector = if (isDlDone) FontAwesomeIcons.Solid.CheckCircle else FontAwesomeIcons.Solid.Download,
                            contentDescription = null,
                            tint = if (isDlDone) EmeraldMatch else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = when {
                                isDlDone -> "Offline"
                                isDlBusy -> "${downloadState?.progressPercent ?: 0}%"
                                isDlNight -> "Night"
                                else -> stringResource(R.string.action_download_movie)
                            },
                            color = if (isDlDone) EmeraldMatch else MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OriginalBookmarkRowCard(
    film: OriginalCinemaFilm,
    downloadState: MovieDownloadState?,
    onWatchNow: () -> Unit,
    onDownloadOrPlayOffline: () -> Unit,
    onRemoveBookmark: () -> Unit
) {
    val isDlDone = downloadState?.phase == DownloadPhase.COMPLETED && !downloadState.localUri.isNullOrBlank()
    val isDlBusy = downloadState?.phase == DownloadPhase.QUEUED || downloadState?.phase == DownloadPhase.DOWNLOADING
    val isDlNight = downloadState?.phase == DownloadPhase.SCHEDULED_NIGHT

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("original_bookmark_item_${film.id}")
            .clickable { onWatchNow() },
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(76.dp)
                    .height(112.dp)
                    .clip(MaterialTheme.shapes.small)
                    .background(MaterialTheme.colorScheme.surfaceContainer)
            ) {
                if (film.posterUrl.isNotBlank()) {
                    SubcomposeAsyncImage(
                        model = film.posterUrl,
                        contentDescription = film.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                        loading = { ShimmerBox(Modifier.fillMaxSize()) },
                        error = { PosterFallback(film.title) }
                    )
                } else {
                    PosterFallback(film.title)
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Text(
                        text = film.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = onRemoveBookmark,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("remove_original_bookmark_${film.id}")
                    ) {
                        Icon(
                            imageVector = FontAwesomeIcons.Solid.Bookmark,
                            contentDescription = "Remove from Original Bookmarks",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                Text(
                    text = listOfNotNull(
                        film.releaseYear.takeIf { it.isNotBlank() },
                        film.runtimeLabel.takeIf { it.isNotBlank() },
                        "Original Audio"
                    ).joinToString(" • "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.height(10.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onWatchNow,
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Icon(
                            imageVector = FontAwesomeIcons.Solid.Play,
                            contentDescription = null,
                            modifier = Modifier.size(11.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("Watch", maxLines = 1, style = MaterialTheme.typography.labelMedium)
                    }

                    OutlinedButton(
                        onClick = onDownloadOrPlayOffline,
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        border = BorderStroke(
                            1.dp,
                            if (isDlDone) EmeraldMatch else MaterialTheme.colorScheme.primary
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Icon(
                            imageVector = if (isDlDone) FontAwesomeIcons.Solid.CheckCircle else FontAwesomeIcons.Solid.Download,
                            contentDescription = null,
                            tint = if (isDlDone) EmeraldMatch else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = when {
                                isDlDone -> "Offline"
                                isDlBusy -> "${downloadState?.progressPercent ?: 0}%"
                                isDlNight -> "Night"
                                else -> stringResource(R.string.action_download_movie)
                            },
                            color = if (isDlDone) EmeraldMatch else MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }
        }
    }
}

