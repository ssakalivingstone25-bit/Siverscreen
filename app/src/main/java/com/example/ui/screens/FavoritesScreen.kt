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
import androidx.compose.material3.FilterChip
import com.example.ui.components.WrappingFlowRow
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
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.LocalAudioItem
import com.example.player.LocalAudioDeviceLoader
import com.example.player.RadioAudioManager
import com.example.recorder.ScreenRecordingItem
import com.example.recorder.ScreenRecordingStore
import compose.icons.fontawesomeicons.solid.Camera
import compose.icons.fontawesomeicons.solid.Crop
import compose.icons.fontawesomeicons.solid.Headphones
import compose.icons.fontawesomeicons.solid.Music
import compose.icons.fontawesomeicons.solid.Pause
import compose.icons.fontawesomeicons.solid.ShareAlt
import compose.icons.fontawesomeicons.solid.Video
import androidx.compose.ui.platform.LocalContext
import com.example.util.PrivacyPolicyHelper
import java.util.Locale

@Composable
fun FavoritesScreen(
    uiState: UiState<FavoritesUiModel>,
    isSignedIn: Boolean,
    downloads: Map<String, MovieDownloadState>,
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
    onPlayScreenRecording: (ScreenRecordingItem) -> Unit = {},
    onOpenScreenRecorder: () -> Unit = {},
    onRemoveDownload: (String) -> Unit,
    onRemoveFavorite: (PublishedMovie) -> Unit,
    onExploreClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) }
    var downloadCategory by remember { mutableStateOf("all") }

    val downloadList = remember(downloads) { downloads.values.toList() }
    val recordings by ScreenRecordingStore.recordings.collectAsStateWithLifecycle()
    val localAudioList by LocalAudioDeviceLoader.localAudioList.collectAsStateWithLifecycle()
    val radioState by RadioAudioManager.state.collectAsStateWithLifecycle()

    val audioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            val item = LocalAudioDeviceLoader.addSingleUriAudio(context, uri)
            if (item != null) {
                RadioAudioManager.playOrToggleLocalAudio(context, item)
            }
        }
    }

    val favoritesCount = ((uiState as? UiState.Success)?.data?.favorites?.size ?: 0)
    val totalDownloadsCount = downloadList.size + recordings.size + localAudioList.size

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
                    label = "Downloads",
                    icon = FontAwesomeIcons.Solid.Download,
                    badgeText = totalDownloadsCount.takeIf { it > 0 }?.toString(),
                    testTag = "tab_downloads"
                )
            ),
            selectedTabId = selectedTab.toString(),
            onSelectTab = { id -> selectedTab = id.toIntOrNull() ?: 0 },
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 4.dp)
        )

        if (selectedTab == 1) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Category Filter Chips
                item(key = "downloads_category_chips") {
                    WrappingFlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalSpacing = 8.dp,
                        verticalSpacing = 6.dp
                    ) {
                        FilterChip(
                            selected = downloadCategory == "all",
                            onClick = { downloadCategory = "all" },
                            label = { Text("All ($totalDownloadsCount)") },
                            modifier = Modifier.testTag("filter_downloads_all")
                        )
                        FilterChip(
                            selected = downloadCategory == "recordings",
                            onClick = { downloadCategory = "recordings" },
                            label = { Text("Clips (${recordings.size})") },
                            leadingIcon = {
                                Icon(
                                    imageVector = FontAwesomeIcons.Solid.Camera,
                                    contentDescription = null,
                                    modifier = Modifier.size(12.dp)
                                )
                            },
                            modifier = Modifier.testTag("filter_downloads_recordings")
                        )
                        FilterChip(
                            selected = downloadCategory == "audio",
                            onClick = { downloadCategory = "audio" },
                            label = { Text("Audio (${localAudioList.size})") },
                            leadingIcon = {
                                Icon(
                                    imageVector = FontAwesomeIcons.Solid.Music,
                                    contentDescription = null,
                                    modifier = Modifier.size(12.dp)
                                )
                            },
                            modifier = Modifier.testTag("filter_downloads_audio")
                        )
                        FilterChip(
                            selected = downloadCategory == "movies",
                            onClick = { downloadCategory = "movies" },
                            label = { Text("Movies (${downloadList.size})") },
                            leadingIcon = {
                                Icon(
                                    imageVector = FontAwesomeIcons.Solid.Film,
                                    contentDescription = null,
                                    modifier = Modifier.size(12.dp)
                                )
                            },
                            modifier = Modifier.testTag("filter_downloads_movies")
                        )
                    }
                }

                // SCREEN RECORDINGS SECTION
                if (downloadCategory == "all" || downloadCategory == "recordings") {
                    item(key = "screen_recordings_header") {
                        Card(
                            shape = MaterialTheme.shapes.medium,
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant
                            ),
                            border = BorderStroke(1.dp, AmberPrimary.copy(alpha = 0.5f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = AmberPrimary.copy(alpha = 0.2f),
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = FontAwesomeIcons.Solid.Camera,
                                                contentDescription = null,
                                                tint = AmberPrimary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                    Column {
                                        Text(
                                            text = "Screen & Region Recordings",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "${recordings.size} clips saved with sound & crop",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Button(
                                    onClick = onOpenScreenRecorder,
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = AmberPrimary,
                                        contentColor = Color.Black
                                    ),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier.testTag("record_new_clip_button")
                                ) {
                                    Icon(
                                        imageVector = FontAwesomeIcons.Solid.Video,
                                        contentDescription = null,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Record Clip", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                }
                            }
                        }
                    }

                    if (recordings.isEmpty() && downloadCategory == "recordings") {
                        item(key = "empty_recordings_view") {
                            Card(
                                shape = MaterialTheme.shapes.medium,
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(20.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = FontAwesomeIcons.Solid.Camera,
                                        contentDescription = null,
                                        tint = AmberPrimary,
                                        modifier = Modifier.size(28.dp)
                                    )
                                    Text(
                                        text = "No Screen Clips Yet",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Record full screen or select a custom portion of any movie, match, or stage broadcast.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    } else {
                        items(recordings, key = { "rec_${it.id}" }) { rec ->
                            ScreenRecordingRowCard(
                                item = rec,
                                onPlay = { onPlayScreenRecording(rec) },
                                onShare = { shareRecording(context, rec) },
                                onRemove = { ScreenRecordingStore.deleteRecording(context, rec.id) }
                            )
                        }
                    }
                }

                // LOCAL AUDIO DEVICE STORAGE SECTION
                if (downloadCategory == "all" || downloadCategory == "audio") {
                    item(key = "local_audio_header") {
                        Card(
                            shape = MaterialTheme.shapes.medium,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                            border = BorderStroke(1.dp, EmeraldMatch.copy(alpha = 0.5f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = EmeraldMatch.copy(alpha = 0.2f),
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = FontAwesomeIcons.Solid.Music,
                                                contentDescription = null,
                                                tint = EmeraldMatch,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                    Column {
                                        Text(
                                            text = "Device Audio Storage",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "Offline songs & voice tracks on your device",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                OutlinedButton(
                                    onClick = { audioPickerLauncher.launch("audio/*") },
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier.testTag("pick_device_audio_button")
                                ) {
                                    Icon(
                                        imageVector = FontAwesomeIcons.Solid.Headphones,
                                        contentDescription = null,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Pick Audio", fontSize = 13.sp)
                                }
                            }
                        }
                    }

                    // Active audio playback bar if currently playing local audio
                    radioState.activeLocalAudio?.let { activeAudio ->
                        item(key = "active_local_audio_player") {
                            ActiveAudioPlayerBar(
                                audio = activeAudio,
                                isPlaying = radioState.isPlaying,
                                onTogglePlay = {
                                    RadioAudioManager.playOrToggleLocalAudio(context, activeAudio)
                                }
                            )
                        }
                    }

                    if (localAudioList.isNotEmpty()) {
                        items(localAudioList, key = { "audio_${it.id}" }) { audio ->
                            val isCurrentlyPlaying = radioState.activeLocalAudio?.id == audio.id && radioState.isPlaying
                            LocalAudioRowCard(
                                audio = audio,
                                isPlaying = isCurrentlyPlaying,
                                onTogglePlay = {
                                    RadioAudioManager.playOrToggleLocalAudio(context, audio)
                                }
                            )
                        }
                    }
                }

                // OFFLINE MOVIES SECTION
                if (downloadCategory == "all" || downloadCategory == "movies") {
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
                                        text = "No Offline Movie Downloads",
                                        style = MaterialTheme.typography.titleLarge,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = if (isSignedIn) {
                                            "Tap Download on any movie or episode to save it on this device."
                                        } else {
                                            "Free hubs play directly. Sign in with Google to download VJ movies offline."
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

@Composable
private fun ScreenRecordingRowCard(
    item: ScreenRecordingItem,
    onPlay: () -> Unit,
    onShare: () -> Unit,
    onRemove: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        border = BorderStroke(1.dp, AmberPrimary.copy(alpha = 0.4f))
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(38.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (item.isCroppedRegion) FontAwesomeIcons.Solid.Crop else FontAwesomeIcons.Solid.Video,
                                contentDescription = null,
                                tint = AmberPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    Column {
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "⏱ ${item.formattedDuration}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "💾 ${item.formattedSize}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = if (item.isCroppedRegion) "📐 ${item.width}×${item.height}" else "📱 Full Screen",
                                style = MaterialTheme.typography.labelSmall,
                                color = AmberPrimary
                            )
                        }
                    }
                }

                IconButton(
                    onClick = onRemove,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("delete_rec_${item.id}")
                ) {
                    Icon(
                        imageVector = FontAwesomeIcons.Regular.TrashAlt,
                        contentDescription = "Delete Clip",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onShare,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .testTag("share_rec_${item.id}")
                ) {
                    Icon(
                        imageVector = FontAwesomeIcons.Solid.ShareAlt,
                        contentDescription = null,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Share", fontSize = 13.sp)
                }
                Button(
                    onClick = onPlay,
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AmberPrimary,
                        contentColor = Color.Black
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .testTag("play_rec_${item.id}")
                ) {
                    Icon(
                        imageVector = FontAwesomeIcons.Solid.Play,
                        contentDescription = null,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Play Clip", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }
        }
    }
}

@Composable
private fun LocalAudioRowCard(
    audio: LocalAudioItem,
    isPlaying: Boolean,
    onTogglePlay: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        border = BorderStroke(1.dp, if (isPlaying) EmeraldMatch.copy(alpha = 0.6f) else MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                Surface(
                    shape = CircleShape,
                    color = if (isPlaying) EmeraldMatch.copy(alpha = 0.2f) else MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(36.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = FontAwesomeIcons.Solid.Music,
                            contentDescription = null,
                            tint = if (isPlaying) EmeraldMatch else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
                Column {
                    Text(
                        text = audio.title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = audio.artist,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }

            IconButton(
                onClick = onTogglePlay,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("toggle_play_audio_${audio.id}")
            ) {
                Icon(
                    imageVector = if (isPlaying) FontAwesomeIcons.Solid.Pause else FontAwesomeIcons.Solid.Play,
                    contentDescription = if (isPlaying) "Pause" else "Play",
                    tint = if (isPlaying) EmeraldMatch else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun ActiveAudioPlayerBar(
    audio: LocalAudioItem,
    isPlaying: Boolean,
    onTogglePlay: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        border = BorderStroke(1.dp, EmeraldMatch),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("active_audio_player_bar")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                Surface(
                    shape = CircleShape,
                    color = EmeraldMatch,
                    modifier = Modifier.size(32.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = FontAwesomeIcons.Solid.Headphones,
                            contentDescription = null,
                            tint = Color.Black,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
                Column {
                    Text(
                        text = "NOW PLAYING: ${audio.title}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Device Audio Track • Offline Audio Player",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                    )
                }
            }

            IconButton(
                onClick = onTogglePlay,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("active_bar_toggle_play")
            ) {
                Icon(
                    imageVector = if (isPlaying) FontAwesomeIcons.Solid.Pause else FontAwesomeIcons.Solid.Play,
                    contentDescription = if (isPlaying) "Pause" else "Play",
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

private fun shareRecording(context: Context, item: ScreenRecordingItem) {
    try {
        val file = java.io.File(item.absoluteFilePath)
        val uri = if (file.exists()) {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        } else {
            Uri.parse(item.fileUriString)
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "video/mp4"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share Screen Recording"))
    } catch (_: Exception) {}
}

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

            WrappingFlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalSpacing = 8.dp,
                verticalSpacing = 6.dp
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
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("play_download_${download.movieId}")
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




