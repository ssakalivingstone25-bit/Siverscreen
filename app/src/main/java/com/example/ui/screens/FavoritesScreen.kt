package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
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
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.LocalVideoItem
import com.example.player.LocalAudioDeviceLoader
import com.example.player.LocalVideoDeviceLoader
import com.example.player.RadioAudioManager
import com.example.ui.components.DedicatedAudioPlayerCard
import com.example.ui.components.LocalAudioTrackRowCard
import com.example.ui.components.LocalVideoTrackRowCard
import com.example.ui.components.SilverScreenBadge
import com.example.ui.components.SilverScreenBadgeStyle
import com.example.ui.components.SilverScreenEmptyStateCard
import com.example.ui.components.SilverScreenPageHeader
import com.example.ui.components.SilverScreenPrimaryButton
import com.example.ui.components.SilverScreenSecondaryButton
import com.example.ui.theme.CardSurface
import com.example.ui.theme.CharcoalBorder
import com.example.ui.theme.ElevatedSurface
import com.example.ui.theme.GoldContainer
import com.example.ui.theme.LiveGreen
import com.example.ui.theme.LiveGreenContainer
import com.example.ui.theme.PrimaryBackground
import com.example.ui.theme.PrimaryGold
import com.example.ui.theme.PrimaryText
import com.example.ui.theme.SecondaryText
import com.example.ui.theme.SubtleGold
import compose.icons.fontawesomeicons.solid.Headphones
import compose.icons.fontawesomeicons.solid.Music
import androidx.compose.ui.platform.LocalContext
import com.example.util.PrivacyPolicyHelper
import java.util.Locale

import androidx.compose.material3.LinearProgressIndicator
import com.example.data.remote.formatByteCount
import com.example.ui.theme.ErrorRed
import compose.icons.fontawesomeicons.solid.Pause
import compose.icons.fontawesomeicons.solid.Redo

@Composable
fun FavoritesScreen(
    uiState: UiState<FavoritesUiModel>,
    isSignedIn: Boolean,
    downloads: Map<String, MovieDownloadState>,
    autoDataSaverOnMobileData: Boolean = true,
    downloadScheduleMode: DownloadScheduleMode = DownloadScheduleMode.ANY_NETWORK,
    openAudioPlayerToken: Int = 0,
    onConsumeOpenAudioPlayer: () -> Unit = {},
    onOpenFullAudioPlayer: () -> Unit = {},
    onToggleAutoDataSaver: (Boolean) -> Unit = {},
    onSelectDownloadScheduleMode: (DownloadScheduleMode) -> Unit = {},
    onDownloadNowOverride: (String) -> Unit = {},
    onPauseDownload: (String) -> Unit = {},
    onRetryDownload: (String) -> Unit = {},
    onClearCompletedDownloads: () -> Unit = {},
    offlineStorageBytes: Long = 0L,
    onSignInClick: () -> Unit,
    onOpenMovieDetail: (PublishedMovie) -> Unit,
    onWatchMovie: (PublishedMovie) -> Unit,
    onDownloadMovie: (PublishedMovie) -> Unit,
    onPlayDownloadedMovie: (MovieDownloadState) -> Unit,
    onPlayPickedVideo: (LocalVideoItem) -> Unit = {},
    onRemoveDownload: (String) -> Unit,
    onRemoveFavorite: (PublishedMovie) -> Unit,
    onExploreClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(if (openAudioPlayerToken > 0) 1 else 0) }
    var downloadCategory by remember { mutableStateOf("audio") }
    var selectedAudioFolder by remember { mutableStateOf("All") }

    LaunchedEffect(openAudioPlayerToken) {
        if (openAudioPlayerToken > 0) {
            selectedTab = 1
            downloadCategory = "audio"
            onConsumeOpenAudioPlayer()
        }
    }

    val allDownloadList = remember(downloads) { downloads.values.distinctBy { it.movieId } }
    val audioDownloads = remember(allDownloadList) {
        allDownloadList.filter { dl ->
            RadioAudioManager.isAudioMediaUri(dl.localUri ?: dl.streamUrl)
        }
    }
    val videoDownloads = remember(allDownloadList) {
        allDownloadList.filterNot { dl ->
            RadioAudioManager.isAudioMediaUri(dl.localUri ?: dl.streamUrl)
        }
    }
    val localAudioList by LocalAudioDeviceLoader.localAudioList.collectAsStateWithLifecycle()
    val localVideoList by LocalVideoDeviceLoader.localVideoList.collectAsStateWithLifecycle()
    val radioState by RadioAudioManager.state.collectAsStateWithLifecycle()
    val combinedAudioQueue = remember(audioDownloads, localAudioList) {
        val dlAudioItems = audioDownloads
            .filter { it.phase == DownloadPhase.COMPLETED && !(it.localUri ?: it.streamUrl).isBlank() }
            .map { dl ->
                com.example.model.LocalAudioItem(
                    id = "dl_audio_${dl.movieId}",
                    title = dl.title.ifBlank { "Offline Audio" },
                    artist = "Downloaded Audio",
                    contentUri = dl.localUri?.takeIf { it.isNotBlank() } ?: dl.streamUrl,
                    durationMs = (dl.runtimeMinutes * 60_000L).coerceAtLeast(0L),
                    sizeBytes = 0L,
                    createdAtMs = 0L,
                    sourceLabel = "Offline Download"
                )
            }
        (dlAudioItems + localAudioList).distinctBy { it.contentUri }
    }

    val audioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            val added = LocalAudioDeviceLoader.addPickedAudioUris(context, uris)
            val first = added.firstOrNull()
            if (first != null) {
                selectedTab = 1
                downloadCategory = "audio"
                RadioAudioManager.playOrToggleLocalAudio(
                    context = context,
                    audio = first,
                    queue = LocalAudioDeviceLoader.localAudioList.value
                )
                onOpenFullAudioPlayer()
            }
        }
    }

    val videoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            val added = LocalVideoDeviceLoader.addPickedVideoUris(context, uris)
            val first = added.firstOrNull()
            if (first != null) {
                selectedTab = 1
                downloadCategory = "videos"
                onPlayPickedVideo(first)
            }
        }
    }

    val favoritesCount = ((uiState as? UiState.Success)?.data?.favorites?.size ?: 0)
    val totalAudioCount = localAudioList.size + audioDownloads.size
    val totalVideoCount = localVideoList.size + videoDownloads.size
    val totalDownloadsCount = totalAudioCount + totalVideoCount

    Column(modifier = modifier.fillMaxSize()) {
        SilverScreenPageHeader(
            title = if (selectedTab == 1) "Offline Library" else "Favorites",
            subtitle = if (selectedTab == 1) {
                "Dedicated Audio Player & offline Video library"
            } else {
                "Saved movies & series synced to your account"
            },
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp)
        )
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
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 4.dp)
        )

        if (selectedTab == 1) {
            // Completely separated Audio Player vs Video Player Switcher (never mixed)
            SilverScreenModeTabs(
                tabs = listOf(
                    SilverScreenModeTab(
                        id = "audio",
                        label = "Audio Player",
                        icon = FontAwesomeIcons.Solid.Headphones,
                        badgeText = totalAudioCount.takeIf { it > 0 }?.toString(),
                        testTag = "filter_downloads_audio"
                    ),
                    SilverScreenModeTab(
                        id = "videos",
                        label = "Video Player",
                        icon = FontAwesomeIcons.Solid.Film,
                        badgeText = totalVideoCount.takeIf { it > 0 }?.toString(),
                        testTag = "filter_downloads_movies"
                    )
                ),
                selectedTabId = downloadCategory,
                onSelectTab = { downloadCategory = it },
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("downloads_lazy_column"),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (downloadCategory == "audio") {
                    // DEDICATED AUDIO PLAYER LIBRARY
                    item(key = "local_audio_header") {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = CardSurface),
                            border = BorderStroke(1.dp, CharcoalBorder)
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
                                        shape = RoundedCornerShape(10.dp),
                                        color = LiveGreenContainer,
                                        border = BorderStroke(1.dp, LiveGreen.copy(alpha = 0.45f)),
                                        modifier = Modifier.size(38.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = FontAwesomeIcons.Solid.Music,
                                                contentDescription = null,
                                                tint = LiveGreen,
                                                modifier = Modifier.size(17.dp)
                                            )
                                        }
                                    }
                                    Column {
                                        Text(
                                            text = "Offline Audio Player",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = PrimaryText
                                        )
                                        Text(
                                            text = "Hi-Fi audio playback with Equalizer & Queue",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = SecondaryText
                                        )
                                    }
                                }
                                Button(
                                    onClick = { audioPickerLauncher.launch(arrayOf("audio/*")) },
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = LiveGreen,
                                        contentColor = PrimaryBackground
                                    ),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier.testTag("pick_device_audio_button")
                                ) {
                                    Icon(
                                        imageVector = FontAwesomeIcons.Solid.Headphones,
                                        contentDescription = null,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Pick Audio", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                }
                            }
                        }
                    }

                    if (radioState.activeLocalAudio != null) {
                        item(key = "dedicated_audio_player") {
                            DedicatedAudioPlayerCard(
                                playbackState = radioState,
                                hasQueueNavigation = combinedAudioQueue.size > 1,
                                onOpenFullPlayer = onOpenFullAudioPlayer,
                                onTogglePlayPause = { RadioAudioManager.togglePlayPause() },
                                onSeekTo = { posMs -> RadioAudioManager.seekTo(posMs) },
                                onSeekBy = { deltaMs -> RadioAudioManager.seekBy(deltaMs) },
                                onPrevious = { RadioAudioManager.playPreviousLocalAudio(context, combinedAudioQueue) },
                                onNext = { RadioAudioManager.playNextLocalAudio(context, combinedAudioQueue) },
                                onToggleRepeat = { RadioAudioManager.cycleRepeatMode() },
                                onToggleMute = { RadioAudioManager.toggleMute() },
                                onStop = { RadioAudioManager.stop() }
                            )
                        }
                    }

                    if (audioDownloads.isNotEmpty()) {
                        items(audioDownloads, key = { "dl_audio_${it.movieId}" }) { dl ->
                            val isActive = radioState.activeLocalAudio?.id == "dl_audio_${dl.movieId}"
                            DownloadRowCard(
                                download = dl,
                                isAudioTrack = true,
                                isAudioPlaying = isActive && radioState.isPlaying,
                                onPlay = {
                                    RadioAudioManager.playDownloadedAudio(context, dl, combinedAudioQueue)
                                    onOpenFullAudioPlayer()
                                },
                                onDownloadNow = { onDownloadNowOverride(dl.movieId) },
                                onPause = { onPauseDownload(dl.movieId) },
                                onRetry = { onRetryDownload(dl.movieId) },
                                onRemove = {
                                    if (isActive) RadioAudioManager.stop()
                                    onRemoveDownload(dl.movieId)
                                }
                            )
                        }
                    }

                    if (localAudioList.isNotEmpty()) {
                        val audioFolders = listOf("All") + localAudioList
                            .mapNotNull { it.folderName.trim().takeIf(String::isNotBlank) }
                            .distinct()
                        val effectiveAudioFolder = if (selectedAudioFolder in audioFolders) selectedAudioFolder else "All"
                        val visibleAudioList = if (effectiveAudioFolder == "All") {
                            localAudioList
                        } else {
                            localAudioList.filter { it.folderName.equals(effectiveAudioFolder, ignoreCase = true) }
                        }

                        if (audioFolders.size > 1) {
                            item(key = "audio_folder_filter_row") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    audioFolders.forEach { folder ->
                                        val isSel = effectiveAudioFolder == folder
                                        FilterChip(
                                            selected = isSel,
                                            onClick = { selectedAudioFolder = folder },
                                            label = { Text(folder, fontSize = 12.sp) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                containerColor = CardSurface,
                                                labelColor = SecondaryText,
                                                selectedContainerColor = LiveGreen,
                                                selectedLabelColor = PrimaryBackground
                                            ),
                                            border = FilterChipDefaults.filterChipBorder(
                                                enabled = true,
                                                selected = isSel,
                                                borderColor = CharcoalBorder,
                                                selectedBorderColor = LiveGreen
                                            ),
                                            modifier = Modifier.testTag("favorites_audio_folder_${folder.lowercase()}")
                                        )
                                    }
                                }
                            }
                        }

                        items(visibleAudioList, key = { "audio_${it.id}" }) { audio ->
                            val isActive = radioState.activeLocalAudio?.id == audio.id
                            val isCurrentlyPlaying = isActive && radioState.isPlaying
                            LocalAudioTrackRowCard(
                                audio = audio,
                                isActive = isActive,
                                isPlaying = isCurrentlyPlaying,
                                onTogglePlay = {
                                    RadioAudioManager.playOrToggleLocalAudio(context, audio, visibleAudioList)
                                    onOpenFullAudioPlayer()
                                },
                                onRemove = if (audio.id.startsWith("picked_")) {
                                    {
                                        if (isActive) RadioAudioManager.stop()
                                        LocalAudioDeviceLoader.removeAudio(context, audio.id)
                                    }
                                } else {
                                    null
                                }
                            )
                        }
                    } else if (audioDownloads.isEmpty()) {
                        item(key = "empty_audio_player_tip") {
                            SilverScreenEmptyStateCard(
                                icon = FontAwesomeIcons.Solid.Headphones,
                                title = "No Audio Files Loaded",
                                description = "Tap Pick Audio to select one or more MP3, M4A, AAC, WAV, or FLAC files from your device and open the dedicated Studio Audio Player.",
                                accentColor = LiveGreen
                            )
                        }
                    }
                } else {
                    // DEDICATED VIDEO PLAYER LIBRARY (DEVICE PICKED VIDEOS + OFFLINE MOVIES)
                    item(key = "local_video_header") {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = CardSurface),
                            border = BorderStroke(1.dp, CharcoalBorder)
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
                                        shape = RoundedCornerShape(10.dp),
                                        color = GoldContainer,
                                        border = BorderStroke(1.dp, SubtleGold),
                                        modifier = Modifier.size(38.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = FontAwesomeIcons.Solid.Film,
                                                contentDescription = null,
                                                tint = PrimaryGold,
                                                modifier = Modifier.size(17.dp)
                                            )
                                        }
                                    }
                                    Column {
                                        Text(
                                            text = "Device & Offline Video Player",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = PrimaryText
                                        )
                                        Text(
                                            text = "Pick MP4/MKV videos from storage or play saved movies",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = SecondaryText
                                        )
                                    }
                                }
                                Button(
                                    onClick = { videoPickerLauncher.launch(arrayOf("video/*")) },
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = PrimaryGold,
                                        contentColor = PrimaryBackground
                                    ),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier.testTag("pick_device_video_button")
                                ) {
                                    Icon(
                                        imageVector = FontAwesomeIcons.Solid.Film,
                                        contentDescription = null,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Pick Video", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                }
                            }
                        }
                    }

                    if (localVideoList.isNotEmpty()) {
                        items(localVideoList, key = { "video_${it.id}" }) { video ->
                            LocalVideoTrackRowCard(
                                video = video,
                                onPlay = { onPlayPickedVideo(video) },
                                onRemove = { LocalVideoDeviceLoader.removeVideo(context, video.id) }
                            )
                        }
                    }

                    item(key = "data_saver_settings_card") {
                        DataSaverSettingsCard(
                            autoDataSaverOnMobileData = autoDataSaverOnMobileData,
                            downloadScheduleMode = downloadScheduleMode,
                            onToggleAutoDataSaver = onToggleAutoDataSaver,
                            onSelectDownloadScheduleMode = onSelectDownloadScheduleMode
                        )
                    }

                    if (allDownloadList.isNotEmpty()) {
                        item(key = "offline_storage_summary_card") {
                            val completedCount = allDownloadList.count { it.phase == DownloadPhase.COMPLETED }
                            val activeCount = allDownloadList.count {
                                it.phase == DownloadPhase.DOWNLOADING || it.phase == DownloadPhase.QUEUED
                            }
                            val scheduledCount = allDownloadList.count { it.phase == DownloadPhase.SCHEDULED_NIGHT }
                            val failedCount = allDownloadList.count { it.phase == DownloadPhase.FAILED }

                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = CardSurface),
                                border = BorderStroke(1.dp, CharcoalBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("offline_storage_summary_card")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = "Downloads Manager • ${formatByteCount(offlineStorageBytes)}",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = PrimaryText
                                        )
                                        val summaryParts = listOfNotNull(
                                            "$completedCount ready".takeIf { completedCount > 0 },
                                            "$activeCount active".takeIf { activeCount > 0 },
                                            "$scheduledCount night".takeIf { scheduledCount > 0 },
                                            "$failedCount paused/failed".takeIf { failedCount > 0 }
                                        ).joinToString(" • ").ifBlank { "${allDownloadList.size} items" }
                                        Text(
                                            text = summaryParts,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = SecondaryText
                                        )
                                    }
                                    if (completedCount + failedCount > 0) {
                                        OutlinedButton(
                                            onClick = onClearCompletedDownloads,
                                            border = BorderStroke(1.dp, SubtleGold),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                            modifier = Modifier
                                                .height(36.dp)
                                                .testTag("clear_completed_downloads_button")
                                        ) {
                                            Text(
                                                text = "Clear Done",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = PrimaryGold
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (videoDownloads.isEmpty() && localVideoList.isEmpty()) {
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
                                        text = "No Offline Video Files Yet",
                                        style = MaterialTheme.typography.titleLarge,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = if (isSignedIn) {
                                            "Tap Pick Video above to open local video files, or download VJ movies from Discover."
                                        } else {
                                            "Tap Pick Video above to play local videos offline, or sign in to download VJ movies."
                                        },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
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
                    } else if (videoDownloads.isNotEmpty()) {
                        items(videoDownloads, key = { "dl_${it.movieId}" }) { dl ->
                            DownloadRowCard(
                                download = dl,
                                isAudioTrack = false,
                                isAudioPlaying = false,
                                onPlay = { onPlayDownloadedMovie(dl) },
                                onDownloadNow = { onDownloadNowOverride(dl.movieId) },
                                onPause = { onPauseDownload(dl.movieId) },
                                onRetry = { onRetryDownload(dl.movieId) },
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
private fun DataSaverSettingsCard(
    autoDataSaverOnMobileData: Boolean,
    downloadScheduleMode: DownloadScheduleMode,
    onToggleAutoDataSaver: (Boolean) -> Unit,
    onSelectDownloadScheduleMode: (DownloadScheduleMode) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = CardSurface),
        border = BorderStroke(1.dp, CharcoalBorder)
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
    isAudioTrack: Boolean = false,
    isAudioPlaying: Boolean = false,
    onPlay: () -> Unit,
    onDownloadNow: () -> Unit,
    onPause: () -> Unit = {},
    onRetry: () -> Unit = {},
    onRemove: () -> Unit
) {
    val isNightScheduled = download.phase == DownloadPhase.SCHEDULED_NIGHT
    val isDone = download.phase == DownloadPhase.COMPLETED
    val isDownloading = download.phase == DownloadPhase.DOWNLOADING
    val isFailed = download.phase == DownloadPhase.FAILED
    val sizeEstimate = if (download.runtimeMinutes > 0L) {
        " • ${DataUsageEstimator.formatMovieEstimate(download.runtimeMinutes)}"
    } else {
        ""
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = CardSurface),
        border = BorderStroke(
            1.dp,
            when {
                isDone -> EmeraldMatch.copy(alpha = 0.55f)
                isNightScheduled -> AmberPrimary.copy(alpha = 0.55f)
                isFailed -> ErrorRed.copy(alpha = 0.55f)
                else -> CharcoalBorder
            }
        )
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = when {
                        isAudioTrack && isDone -> FontAwesomeIcons.Solid.Headphones
                        isDone -> FontAwesomeIcons.Solid.CheckCircle
                        isNightScheduled -> FontAwesomeIcons.Solid.Clock
                        else -> FontAwesomeIcons.Solid.Download
                    },
                    contentDescription = null,
                    tint = when {
                        isDone -> EmeraldMatch
                        isNightScheduled -> AmberPrimary
                        isFailed -> ErrorRed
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
                            DownloadPhase.COMPLETED -> if (isAudioTrack) {
                                "Audio track ready • Offline Audio Player$sizeEstimate"
                            } else {
                                "Video ready to play offline$sizeEstimate"
                            }
                            DownloadPhase.DOWNLOADING -> "Downloading (${download.progressPercent}%)$sizeEstimate"
                            DownloadPhase.QUEUED -> (download.errorMessage ?: "Queued...") + sizeEstimate
                            DownloadPhase.SCHEDULED_NIGHT -> "Scheduled 12–6 AM / Wi-Fi$sizeEstimate"
                            DownloadPhase.FAILED -> download.errorMessage ?: "Download failed"
                            DownloadPhase.IDLE -> "Pending$sizeEstimate"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = when {
                            isNightScheduled -> AmberPrimary
                            isFailed -> ErrorRed
                            else -> SecondaryText
                        }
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
                if (isDownloading || download.phase == DownloadPhase.QUEUED) {
                    IconButton(
                        onClick = onPause,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("pause_download_${download.movieId}")
                    ) {
                        Icon(
                            imageVector = FontAwesomeIcons.Solid.Pause,
                            contentDescription = "Pause download",
                            tint = PrimaryGold,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
                if (isFailed) {
                    IconButton(
                        onClick = onRetry,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("retry_download_${download.movieId}")
                    ) {
                        Icon(
                            imageVector = FontAwesomeIcons.Solid.Redo,
                            contentDescription = "Retry download",
                            tint = PrimaryGold,
                            modifier = Modifier.size(14.dp)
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
                            imageVector = if (isAudioTrack) FontAwesomeIcons.Solid.Headphones else FontAwesomeIcons.Solid.Play,
                            contentDescription = if (isAudioTrack) "Play in Audio Player" else "Play video offline",
                            tint = if (isAudioPlaying) AmberPrimary else EmeraldMatch,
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
            if (isDownloading) {
                LinearProgressIndicator(
                    progress = { (download.progressPercent / 100f).coerceIn(0f, 1f) },
                    color = PrimaryGold,
                    trackColor = ElevatedSurface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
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
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = CardSurface
        ),
        border = BorderStroke(1.dp, CharcoalBorder)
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




