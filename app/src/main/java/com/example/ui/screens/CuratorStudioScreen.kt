package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import com.example.data.remote.CompletedVideoUploadDraft
import com.example.notifications.SilverScreenNotifications
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import com.example.ui.components.WrappingFlowRow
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.SubcomposeAsyncImage
import com.example.data.remote.R2Config
import com.example.data.remote.R2UploadState
import com.example.data.remote.R2UploadTarget
import com.example.data.remote.StreamCheckState
import com.example.data.remote.StreamUrlValidator
import com.example.model.LiveMatchChannel
import com.example.model.MovieStats
import com.example.model.PublishedMovie
import com.example.model.SeriesGrouping
import com.example.ui.components.PosterFallback
import com.example.ui.components.ViewerCountPill
import com.example.ui.theme.CardSurface
import com.example.ui.theme.CharcoalBorder
import com.example.ui.theme.ElevatedSurface
import com.example.ui.theme.ErrorContainer
import com.example.ui.theme.ErrorOnContainer
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.GoldContainer
import com.example.ui.theme.GoldHighlight
import com.example.ui.theme.LiveGreen
import com.example.ui.theme.LiveGreenContainer
import com.example.ui.theme.PrimaryBackground
import com.example.ui.theme.PrimaryGold
import com.example.ui.theme.PrimaryText
import com.example.ui.theme.SecondaryBackground
import com.example.ui.theme.SecondaryText
import com.example.ui.theme.SubtleGold
import com.example.ui.viewmodel.CuratorStudioUiModel
import com.example.ui.viewmodel.PublishingState
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.ArrowLeft
import compose.icons.fontawesomeicons.solid.BroadcastTower
import compose.icons.fontawesomeicons.solid.CheckCircle
import compose.icons.fontawesomeicons.solid.CloudUploadAlt
import compose.icons.fontawesomeicons.solid.Edit
import compose.icons.fontawesomeicons.solid.ExclamationTriangle
import compose.icons.fontawesomeicons.solid.ExternalLinkAlt
import compose.icons.fontawesomeicons.solid.Eye
import compose.icons.fontawesomeicons.solid.EyeSlash
import compose.icons.fontawesomeicons.solid.Film
import compose.icons.fontawesomeicons.solid.Play
import compose.icons.fontawesomeicons.solid.Plus
import compose.icons.fontawesomeicons.solid.Star
import compose.icons.fontawesomeicons.solid.Times
import compose.icons.fontawesomeicons.solid.Trash
import compose.icons.fontawesomeicons.solid.Video

private const val CLOUDFLARE_R2_DASHBOARD_URL = "https://dash.cloudflare.com/?to=/:account/r2"
private const val CLOUDFLARE_R2_TOKENS_URL = "https://dash.cloudflare.com/?to=/:account/r2/api-tokens"

private enum class StudioCatalogFilter(val id: String, val label: String) {
    ALL("all", "All"),
    PUBLISHED("published", "Published"),
    DRAFTS("drafts", "Drafts"),
    SERIES("series", "Series")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CuratorStudioScreen(
    uiState: CuratorStudioUiModel,
    onBack: () -> Unit,
    onSaveAndTestR2Config: (R2Config, onConnected: () -> Unit) -> Unit,
    onDisconnectR2: () -> Unit,
    onRefreshR2Bucket: () -> Unit,
    onUploadMediaToR2: (Uri, R2UploadTarget, onUploaded: (String, String?, String?, String?, Long) -> Unit) -> Unit,
    onCancelR2Upload: () -> Unit,
    onResetR2UploadState: () -> Unit,
    onDismissPendingDraft: () -> Unit = {},
    onVerifyStreamUrl: (String) -> Unit,
    onResetStreamCheck: () -> Unit,
    onDismissPublishing: () -> Unit = {},
    onSaveMovie: (
        existingId: String?,
        title: String,
        overview: String,
        streamUrl: String,
        posterUrl: String,
        backdropUrl: String,
        releaseYear: String,
        runtimeMinutes: Int,
        runtimeSeconds: Long,
        genreIds: List<Int>,
        vjName: String,
        vjNote: String,
        isPublished: Boolean,
        isSeries: Boolean,
        seasonNumber: Int,
        episodeNumber: Int,
        episodeTitle: String,
        onSaved: () -> Unit
    ) -> Unit,
    onTogglePublished: (PublishedMovie) -> Unit,
    onDeleteMovie: (PublishedMovie) -> Unit,
    onTestPlay: (PublishedMovie) -> Unit,
    onPublishAppUpdate: (
        latestVersionCode: Long,
        latestVersionName: String,
        updateUrl: String,
        changelog: String,
        isMandatory: Boolean,
        apkSha256: String,
        onComplete: () -> Unit
    ) -> Unit,
    onSaveLiveChannel: (
        existingId: String?,
        matchTitle: String,
        competition: String,
        homeTeam: String,
        awayTeam: String,
        streamUrl: String,
        qualityLabel: String,
        kickoffInfo: String,
        liveNow: Boolean,
        active: Boolean,
        onSaved: () -> Unit
    ) -> Unit = { _, _, _, _, _, _, _, _, _, _, _ -> },
    onToggleLiveChannelActive: (LiveMatchChannel) -> Unit = {},
    onDeleteLiveChannel: (LiveMatchChannel) -> Unit = {},
    onTestPlayLiveChannel: (LiveMatchChannel) -> Unit = {},
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    var showEditor by remember { mutableStateOf(false) }
    var showR2ConfigDialog by remember { mutableStateOf(false) }
    var showR2BucketBrowser by remember { mutableStateOf(false) }
    var showUpdateBroadcastDialog by remember { mutableStateOf(false) }
    var showLiveChannelEditor by remember { mutableStateOf(false) }
    var editingLiveChannel by remember { mutableStateOf<LiveMatchChannel?>(null) }
    var deleteLiveChannelCandidate by remember { mutableStateOf<LiveMatchChannel?>(null) }
    var editingMovie by remember { mutableStateOf<PublishedMovie?>(null) }
    var prefilledSeriesTemplate by remember { mutableStateOf<PublishedMovie?>(null) }
    var prefilledTitle by remember { mutableStateOf("") }
    var prefilledStreamUrl by remember { mutableStateOf("") }
    var prefilledPosterUrl by remember { mutableStateOf("") }
    var prefilledBackdropUrl by remember { mutableStateOf("") }
    var prefilledRuntimeSeconds by remember { mutableStateOf(0L) }
    var deleteCandidate by remember { mutableStateOf<PublishedMovie?>(null) }
    var selectedCatalogFilter by remember { mutableStateOf(StudioCatalogFilter.ALL) }
    var notificationsGranted by remember {
        mutableStateOf(SilverScreenNotifications.hasNotificationPermission(context))
    }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        notificationsGranted = granted || SilverScreenNotifications.hasNotificationPermission(context)
    }

    val openUrl: (String) -> Unit = { url ->
        runCatching {
            val parsed = Uri.parse(url.trim())
            require(parsed.scheme == "https" || parsed.scheme == "http") { "Invalid URL" }
            val intent = Intent(Intent.ACTION_VIEW, parsed).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.onFailure {
            android.widget.Toast.makeText(
                context,
                "Unable to open browser link on this device.",
                android.widget.Toast.LENGTH_SHORT
            ).show()
        }
    }
    val openCloudflareR2: () -> Unit = { openUrl(CLOUDFLARE_R2_DASHBOARD_URL) }
    val openCloudflareR2Tokens: () -> Unit = { openUrl(CLOUDFLARE_R2_TOKENS_URL) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = PrimaryBackground,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets.statusBars,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = SecondaryBackground,
                    titleContentColor = PrimaryText,
                    navigationIconContentColor = PrimaryText
                ),
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("studio_back_button")
                    ) {
                        Icon(
                            imageVector = FontAwesomeIcons.Solid.ArrowLeft,
                            contentDescription = "Back",
                            modifier = Modifier.size(17.dp)
                        )
                    }
                },
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = FontAwesomeIcons.Solid.Video,
                            contentDescription = null,
                            tint = PrimaryGold,
                            modifier = Modifier.size(18.dp)
                        )
                        Column {
                            Text(
                                text = "Curator Studio",
                                style = MaterialTheme.typography.titleLarge,
                                color = PrimaryText
                            )
                            Text(
                                text = "${uiState.studioMovies.count { it.isPublished }} live • ${uiState.studioMovies.size} total",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = LiveGreen
                            )
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    editingMovie = null
                    prefilledSeriesTemplate = null
                    prefilledTitle = ""
                    prefilledStreamUrl = ""
                    prefilledPosterUrl = ""
                    prefilledBackdropUrl = ""
                    prefilledRuntimeSeconds = 0L
                    onResetStreamCheck()
                    onResetR2UploadState()
                    showEditor = true
                },
                shape = RoundedCornerShape(16.dp),
                containerColor = PrimaryGold,
                contentColor = PrimaryBackground,
                modifier = Modifier
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .testTag("studio_add_movie_fab")
            ) {
                Icon(
                    imageVector = FontAwesomeIcons.Solid.Plus,
                    contentDescription = "Publish movie",
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .testTag("studio_catalog_list"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(key = "studio_banner") {
                val liveCount = uiState.studioMovies.count { it.isPublished }
                val draftCount = uiState.studioMovies.count { !it.isPublished }
                val seriesCount = uiState.studioMovies.count { it.isSeries }
                val totalStudioViews = uiState.studioMovies
                    .distinctBy { it.id }
                    .sumOf { uiState.viewCountsByMovieId[it.id] ?: 0L }
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = CardSurface),
                    border = BorderStroke(1.dp, PrimaryGold.copy(alpha = 0.58f))
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .background(
                                    Brush.horizontalGradient(
                                        colors = listOf(PrimaryGold, LiveGreen)
                                    )
                                )
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    Brush.horizontalGradient(
                                        colors = listOf(
                                            GoldContainer.copy(alpha = 0.52f),
                                            CardSurface
                                        )
                                    )
                                )
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = FontAwesomeIcons.Solid.BroadcastTower,
                                    contentDescription = null,
                                    tint = PrimaryGold,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Creator Distribution Studio",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = PrimaryText
                                )
                            }
                            Text(
                                text = "Publish HD films, series, and live broadcasts straight to SilverScreen viewers with auto-detected runtime and instant artwork.",
                                style = MaterialTheme.typography.bodySmall,
                                color = SecondaryText
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = LiveGreenContainer.copy(alpha = 0.72f),
                                    border = BorderStroke(1.dp, LiveGreen.copy(alpha = 0.55f)),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(
                                            text = liveCount.toString(),
                                            style = MaterialTheme.typography.titleLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = LiveGreen
                                        )
                                        Text(
                                            text = "Live",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = PrimaryText
                                        )
                                    }
                                }
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = GoldContainer.copy(alpha = 0.85f),
                                    border = BorderStroke(1.dp, SubtleGold),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(
                                            text = draftCount.toString(),
                                            style = MaterialTheme.typography.titleLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = PrimaryGold
                                        )
                                        Text(
                                            text = "Drafts",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = PrimaryText
                                        )
                                    }
                                }
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = ElevatedSurface,
                                    border = BorderStroke(1.dp, CharcoalBorder),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(
                                            text = seriesCount.toString(),
                                            style = MaterialTheme.typography.titleLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = PrimaryText
                                        )
                                        Text(
                                            text = "Series",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = SecondaryText
                                        )
                                    }
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = LiveGreenContainer.copy(alpha = 0.45f),
                                border = BorderStroke(1.dp, LiveGreen.copy(alpha = 0.42f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("studio_total_views_banner")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = FontAwesomeIcons.Solid.Eye,
                                            contentDescription = "Total live views",
                                            tint = LiveGreen,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = "Total Live Views",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = PrimaryText
                                        )
                                    }
                                    Text(
                                        text = MovieStats.formatViewCount(totalStudioViews),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = LiveGreen
                                    )
                                }
                            }
                            Button(
                                onClick = {
                                    editingMovie = null
                                    prefilledSeriesTemplate = null
                                    prefilledTitle = ""
                                    prefilledStreamUrl = ""
                                    prefilledPosterUrl = ""
                                    prefilledBackdropUrl = ""
                                    prefilledRuntimeSeconds = 0L
                                    onResetStreamCheck()
                                    onResetR2UploadState()
                                    showEditor = true
                                },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = PrimaryGold,
                                    contentColor = PrimaryBackground
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("studio_publish_cta")
                            ) {
                                Icon(
                                    imageVector = FontAwesomeIcons.Solid.Plus,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Add & Publish Movie", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !notificationsGranted) {
                item(key = "studio_notification_permission") {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = CardSurface,
                        border = BorderStroke(1.dp, SubtleGold),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = FontAwesomeIcons.Solid.BroadcastTower,
                                contentDescription = null,
                                tint = PrimaryGold,
                                modifier = Modifier.size(16.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Enable Background Upload Alerts",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = PrimaryText
                                )
                                Text(
                                    text = "See live progress and get notified when your movie finishes uploading.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SecondaryText
                                )
                            }
                            Button(
                                onClick = {
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = PrimaryGold,
                                    contentColor = PrimaryBackground
                                ),
                                contentPadding = PaddingValues(horizontal = 12.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("studio_enable_notifications_button")
                            ) {
                                Text("Enable", fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }

            if (uiState.r2State.uploadState is R2UploadState.Preparing ||
                uiState.r2State.uploadState is R2UploadState.Uploading ||
                uiState.r2State.uploadState is R2UploadState.Failed
            ) {
                item(key = "studio_bg_upload_progress") {
                    R2UploadProgressCard(
                        uploadState = uiState.r2State.uploadState,
                        onCancel = onCancelR2Upload
                    )
                }
            }

            uiState.r2State.pendingVideoDraft?.let { draft ->
                item(key = "studio_pending_completed_draft") {
                    CompletedUploadReadyCard(
                        draft = draft,
                        onFinalizePublish = {
                            editingMovie = null
                            prefilledSeriesTemplate = null
                            prefilledTitle = draft.suggestedTitle
                            prefilledStreamUrl = draft.publicUrl
                            prefilledPosterUrl = draft.posterUrl
                            prefilledBackdropUrl = draft.backdropUrl
                            prefilledRuntimeSeconds = draft.runtimeSeconds
                            onResetStreamCheck()
                            onResetR2UploadState()
                            showEditor = true
                        },
                        onDismiss = onDismissPendingDraft
                    )
                }
            }

            if (uiState.publishingState !is PublishingState.Idle) {
                item(key = "studio_publishing_progress") {
                    PublishProgressCard(
                        publishingState = uiState.publishingState,
                        onDismiss = onDismissPublishing
                    )
                }
            }

            item(key = "studio_hosting_guide") {
                R2ConnectionCard(
                    r2State = uiState.r2State,
                    onOpenConfig = { showR2ConfigDialog = true },
                    onOpenBucketBrowser = {
                        onRefreshR2Bucket()
                        showR2BucketBrowser = true
                    },
                    onOpenCloudflareR2 = openCloudflareR2
                )
            }

            item(key = "studio_app_updater") {
                AppUpdateManagerCard(
                    appUpdateInfo = uiState.appUpdateInfo,
                    onOpenPublishDialog = { showUpdateBroadcastDialog = true }
                )
            }

            item(key = "studio_live_football_channels") {
                LiveChannelsStudioCard(
                    channels = uiState.liveChannels,
                    onAddChannel = {
                        editingLiveChannel = null
                        showLiveChannelEditor = true
                    },
                    onTestPlayChannel = onTestPlayLiveChannel,
                    onEditChannel = { ch ->
                        editingLiveChannel = ch
                        showLiveChannelEditor = true
                    },
                    onToggleActive = onToggleLiveChannelActive,
                    onDeleteChannel = { ch -> deleteLiveChannelCandidate = ch }
                )
            }

            if (uiState.studioMovies.isNotEmpty()) {
                item(key = "studio_catalog_filter_tabs") {
                    val distinctMovies = uiState.studioMovies.distinctBy { it.id }
                    val counts = mapOf(
                        StudioCatalogFilter.ALL to distinctMovies.size,
                        StudioCatalogFilter.PUBLISHED to distinctMovies.count { it.isPublished },
                        StudioCatalogFilter.DRAFTS to distinctMovies.count { !it.isPublished },
                        StudioCatalogFilter.SERIES to distinctMovies.count { it.isSeries }
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StudioCatalogFilter.entries.forEach { tab ->
                            val selected = selectedCatalogFilter == tab
                            val count = counts[tab] ?: 0
                            FilterChip(
                                selected = selected,
                                onClick = { selectedCatalogFilter = tab },
                                label = {
                                    Text(
                                        text = "${tab.label} ($count)",
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = CardSurface,
                                    labelColor = SecondaryText,
                                    selectedContainerColor = GoldContainer,
                                    selectedLabelColor = PrimaryGold
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = selected,
                                    borderColor = CharcoalBorder,
                                    selectedBorderColor = PrimaryGold
                                ),
                                modifier = Modifier.testTag("studio_filter_chip_${tab.id}")
                            )
                        }
                    }
                }
            }

            val filteredStudioMovies = when (selectedCatalogFilter) {
                StudioCatalogFilter.ALL -> uiState.studioMovies.distinctBy { it.id }
                StudioCatalogFilter.PUBLISHED -> uiState.studioMovies.distinctBy { it.id }.filter { it.isPublished }
                StudioCatalogFilter.DRAFTS -> uiState.studioMovies.distinctBy { it.id }.filter { !it.isPublished }
                StudioCatalogFilter.SERIES -> uiState.studioMovies.distinctBy { it.id }.filter { it.isSeries }
            }

            if (filteredStudioMovies.isEmpty()) {
                item(key = "studio_empty") {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = CardSurface,
                        border = BorderStroke(1.dp, CharcoalBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = FontAwesomeIcons.Solid.Film,
                                contentDescription = null,
                                tint = PrimaryGold,
                                modifier = Modifier.size(30.dp)
                            )
                            Text(
                                text = if (uiState.studioMovies.isEmpty()) {
                                    "No Movies Published Yet"
                                } else {
                                    "No ${selectedCatalogFilter.label} Titles"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = PrimaryText
                            )
                            Text(
                                text = if (uiState.studioMovies.isEmpty()) {
                                    "Connect R2 and upload your first movie stream for viewers."
                                } else {
                                    "Switch filters above or tap + to publish a new title."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = SecondaryText
                            )
                        }
                    }
                }
            } else {
                items(
                    items = filteredStudioMovies.distinctBy { it.id.ifBlank { "${it.title}_${it.streamUrl}" } },
                    key = { it.id.ifBlank { "${it.title}_${it.streamUrl}" } }
                ) { movie ->
                    StudioMovieItemCard(
                        movie = movie,
                        viewCount = uiState.viewCountsByMovieId[movie.id] ?: 0L,
                        onTestPlay = { onTestPlay(movie) },
                        onEdit = {
                            editingMovie = movie
                            prefilledSeriesTemplate = null
                            prefilledTitle = ""
                            prefilledStreamUrl = ""
                            prefilledPosterUrl = ""
                            prefilledBackdropUrl = ""
                            prefilledRuntimeSeconds = 0L
                            onResetStreamCheck()
                            onResetR2UploadState()
                            showEditor = true
                        },
                        onAddNextEpisode = {
                            val normalizedTarget = SeriesGrouping.normalizeTitle(movie.title)
                            val sameSeasonMaxEp = uiState.studioMovies
                                .filter {
                                    it.isSeries &&
                                        SeriesGrouping.normalizeTitle(it.title) == normalizedTarget &&
                                        it.seasonNumber == movie.seasonNumber
                                }
                                .maxOfOrNull { it.episodeNumber } ?: movie.episodeNumber
                            editingMovie = null
                            prefilledTitle = ""
                            prefilledStreamUrl = ""
                            prefilledPosterUrl = ""
                            prefilledBackdropUrl = ""
                            prefilledRuntimeSeconds = 0L
                            prefilledSeriesTemplate = movie.copy(
                                id = "",
                                streamUrl = "",
                                episodeNumber = sameSeasonMaxEp + 1,
                                episodeTitle = "",
                                runtimeMinutes = 0L,
                                runtimeSeconds = 0L
                            )
                            onResetStreamCheck()
                            onResetR2UploadState()
                            showEditor = true
                        },
                        onTogglePublished = { onTogglePublished(movie) },
                        onDelete = { deleteCandidate = movie }
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(72.dp)) }
        }
    }

    if (showEditor) {
        MovieEditorDialog(
            initial = editingMovie,
            prefilledSeriesTemplate = prefilledSeriesTemplate,
            prefilledTitle = prefilledTitle,
            prefilledStreamUrl = prefilledStreamUrl,
            prefilledPosterUrl = prefilledPosterUrl,
            prefilledBackdropUrl = prefilledBackdropUrl,
            prefilledRuntimeSeconds = prefilledRuntimeSeconds,
            uiState = uiState,
            onVerifyStreamUrl = onVerifyStreamUrl,
            onResetStreamCheck = onResetStreamCheck,
            onDismissPublishing = onDismissPublishing,
            onUploadMediaToR2 = onUploadMediaToR2,
            onCancelR2Upload = onCancelR2Upload,
            onRefreshR2Bucket = onRefreshR2Bucket,
            onOpenR2Config = { showR2ConfigDialog = true },
            onOpenCloudflareR2 = openCloudflareR2,
            onDismiss = {
                // Keep active background uploads running when closing the editor dialog
                showEditor = false
            },
            onSave = { title, overview, streamUrl, posterUrl, backdropUrl, year, runtimeMinutes, runtimeSeconds, genres, vjName, vjNote, isPublished, isSeries, seasonNumber, episodeNumber, episodeTitle ->
                onSaveMovie(
                    editingMovie?.id,
                    title,
                    overview,
                    streamUrl,
                    posterUrl,
                    backdropUrl,
                    year,
                    runtimeMinutes,
                    runtimeSeconds,
                    genres,
                    vjName,
                    vjNote,
                    isPublished,
                    isSeries,
                    seasonNumber,
                    episodeNumber,
                    episodeTitle
                ) {
                    showEditor = false
                }
            }
        )
    }

    if (showR2ConfigDialog) {
        R2ConfigDialog(
            initialConfig = uiState.r2State.config,
            r2State = uiState.r2State,
            onOpenCloudflareR2 = openCloudflareR2,
            onOpenR2Tokens = openCloudflareR2Tokens,
            onSaveAndTest = { cfg ->
                onSaveAndTestR2Config(cfg) {
                    showR2ConfigDialog = false
                }
            },
            onDisconnect = onDisconnectR2,
            onDismiss = { showR2ConfigDialog = false }
        )
    }

    if (showR2BucketBrowser) {
        R2BucketBrowserDialog(
            r2State = uiState.r2State,
            onRefresh = onRefreshR2Bucket,
            onSelectObject = { obj ->
                showR2BucketBrowser = false
                editingMovie = null
                prefilledSeriesTemplate = null
                prefilledTitle = R2Config.suggestTitleFromFileName(obj.fileName)
                prefilledStreamUrl = obj.publicUrl
                prefilledPosterUrl = ""
                prefilledBackdropUrl = ""
                prefilledRuntimeSeconds = 0L
                onResetStreamCheck()
                onResetR2UploadState()
                showEditor = true
            },
            onDismiss = { showR2BucketBrowser = false }
        )
    }

    if (showUpdateBroadcastDialog) {
        PublishUpdateDialog(
            initialInfo = uiState.appUpdateInfo,
            isPublishing = uiState.isPublishingUpdate,
            r2State = uiState.r2State,
            onUploadApkToR2 = { uri, onUploaded ->
                onUploadMediaToR2(uri, R2UploadTarget.APK) { publicUrl, _, _, _, _ ->
                    onUploaded(publicUrl)
                }
            },
            onCancelR2Upload = onCancelR2Upload,
            onOpenR2Config = { showR2ConfigDialog = true },
            onPublish = { code, name, url, log, mandatory, sha256 ->
                onPublishAppUpdate(code, name, url, log, mandatory, sha256) {
                    showUpdateBroadcastDialog = false
                }
            },
            onDismiss = {
                showUpdateBroadcastDialog = false
            }
        )
    }

    deleteCandidate?.let { movie ->
        AlertDialog(
            onDismissRequest = { deleteCandidate = null },
            containerColor = CardSurface,
            titleContentColor = PrimaryText,
            textContentColor = SecondaryText,
            title = { Text("Delete \"${movie.title}\"?") },
            text = { Text("This permanently removes the movie from SilverScreen.") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteMovie(movie)
                        deleteCandidate = null
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ErrorContainer,
                        contentColor = ErrorOnContainer
                    )
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteCandidate = null }) {
                    Text("Cancel", color = SecondaryText)
                }
            }
        )
    }

    if (showLiveChannelEditor) {
        LiveMatchChannelEditorDialog(
            initial = editingLiveChannel,
            isSaving = uiState.isSaving,
            onDismiss = { showLiveChannelEditor = false },
            onSave = { matchTitle, competition, homeTeam, awayTeam, streamUrl, qualityLabel, kickoffInfo, liveNow, active ->
                onSaveLiveChannel(
                    editingLiveChannel?.id,
                    matchTitle,
                    competition,
                    homeTeam,
                    awayTeam,
                    streamUrl,
                    qualityLabel,
                    kickoffInfo,
                    liveNow,
                    active
                ) {
                    showLiveChannelEditor = false
                }
            }
        )
    }

    deleteLiveChannelCandidate?.let { channel ->
        AlertDialog(
            onDismissRequest = { deleteLiveChannelCandidate = null },
            containerColor = CardSurface,
            titleContentColor = PrimaryText,
            textContentColor = SecondaryText,
            title = { Text("Remove \"${channel.matchTitle}\"?") },
            text = { Text("This deletes the live match channel from Football Hub.") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteLiveChannel(channel)
                        deleteLiveChannelCandidate = null
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ErrorContainer,
                        contentColor = ErrorOnContainer
                    )
                ) {
                    Text("Remove")
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteLiveChannelCandidate = null }) {
                    Text("Cancel", color = SecondaryText)
                }
            }
        )
    }
}

@Composable
private fun StudioMovieItemCard(
    movie: PublishedMovie,
    viewCount: Long = 0L,
    onTestPlay: () -> Unit,
    onEdit: () -> Unit,
    onAddNextEpisode: () -> Unit,
    onTogglePublished: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = CardSurface),
        border = BorderStroke(
            1.dp,
            if (movie.isPublished) LiveGreen.copy(alpha = 0.55f)
            else CharcoalBorder
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("studio_movie_card_${movie.id}")
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    modifier = Modifier
                        .width(72.dp)
                        .height(104.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(SecondaryBackground)
                ) {
                    if (movie.posterUrl.isNotBlank()) {
                        SubcomposeAsyncImage(
                            model = movie.posterUrl,
                            contentDescription = movie.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                            error = { PosterFallback(title = movie.title) }
                        )
                    } else {
                        PosterFallback(title = movie.title)
                    }
                }

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (movie.isPublished) LiveGreenContainer else ElevatedSurface
                        ) {
                            Text(
                                text = if (movie.isPublished) "Live for Viewers" else "Draft",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (movie.isPublished) LiveGreen else SecondaryText,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                            )
                        }

                        Text(
                            text = movie.formattedRuntime,
                            style = MaterialTheme.typography.labelSmall,
                            color = PrimaryGold,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    ViewerCountPill(
                        viewCount = viewCount,
                        compact = true,
                        modifier = Modifier.testTag("studio_view_count_${movie.id}")
                    )

                    if (movie.isSeries) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = GoldContainer
                        ) {
                            Text(
                                text = movie.formattedSeasonEpisode,
                                style = MaterialTheme.typography.labelSmall,
                                color = GoldHighlight,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }

                    Text(
                        text = if (movie.isSeries && movie.episodeTitle.isNotBlank()) {
                            "${movie.title} — ${movie.episodeTitle}"
                        } else {
                            movie.title
                        },
                        style = MaterialTheme.typography.titleSmall,
                        color = PrimaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    if (movie.vjName.isNotBlank()) {
                        Text(
                            text = "VJ: ${movie.vjName}",
                            style = MaterialTheme.typography.bodySmall,
                            color = PrimaryGold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Text(
                        text = movie.streamUrl,
                        style = MaterialTheme.typography.bodySmall,
                        color = SecondaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onTestPlay,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, CharcoalBorder),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = ElevatedSurface,
                        contentColor = PrimaryText
                    ),
                    contentPadding = PaddingValues(horizontal = 10.dp),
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
                    Text("Test Stream", maxLines = 1)
                }

                OutlinedButton(
                    onClick = onTogglePublished,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, CharcoalBorder),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = ElevatedSurface,
                        contentColor = PrimaryText
                    ),
                    contentPadding = PaddingValues(horizontal = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Icon(
                        imageVector = if (movie.isPublished) FontAwesomeIcons.Solid.EyeSlash else FontAwesomeIcons.Solid.Eye,
                        contentDescription = null,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (movie.isPublished) "Unpublish" else "Publish", maxLines = 1)
                }

                IconButton(
                    onClick = onEdit,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        imageVector = FontAwesomeIcons.Solid.Edit,
                        contentDescription = "Edit",
                        tint = PrimaryText,
                        modifier = Modifier.size(16.dp)
                    )
                }

                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        imageVector = FontAwesomeIcons.Solid.Trash,
                        contentDescription = "Delete",
                        tint = ErrorRed,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            if (movie.isSeries) {
                OutlinedButton(
                    onClick = onAddNextEpisode,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, SubtleGold),
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("studio_add_episode_${movie.id}")
                ) {
                    Icon(
                        imageVector = FontAwesomeIcons.Solid.Plus,
                        contentDescription = null,
                        tint = PrimaryGold,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Add Episode to \"${movie.title}\" (S${movie.seasonNumber})",
                        color = PrimaryGold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun CompletedUploadReadyCard(
    draft: CompletedVideoUploadDraft,
    onFinalizePublish: () -> Unit,
    onDismiss: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = LiveGreenContainer,
        border = BorderStroke(1.dp, LiveGreen.copy(alpha = 0.65f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("studio_completed_draft_card")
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
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = FontAwesomeIcons.Solid.CheckCircle,
                        contentDescription = null,
                        tint = LiveGreen,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Background Upload Ready to Publish",
                        style = MaterialTheme.typography.titleSmall,
                        color = LiveGreen,
                        fontWeight = FontWeight.Bold
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        imageVector = FontAwesomeIcons.Solid.Times,
                        contentDescription = "Dismiss finished draft",
                        tint = SecondaryText,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }

            Text(
                text = draft.suggestedTitle.ifBlank { draft.fileName },
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = PrimaryText
            )
            Text(
                text = "Your movie video, auto-generated poster/backdrop, and runtime are saved. Tap below to add VJ/genres and publish.",
                style = MaterialTheme.typography.bodySmall,
                color = SecondaryText
            )
            Button(
                onClick = onFinalizePublish,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = LiveGreen,
                    contentColor = PrimaryBackground
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("studio_finalize_draft_button")
            ) {
                Text("Review & Finalize Publishing", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun MovieEditorDialog(
    initial: PublishedMovie?,
    prefilledSeriesTemplate: PublishedMovie? = null,
    prefilledTitle: String,
    prefilledStreamUrl: String,
    prefilledPosterUrl: String = "",
    prefilledBackdropUrl: String = "",
    prefilledRuntimeSeconds: Long = 0L,
    uiState: CuratorStudioUiModel,
    onVerifyStreamUrl: (String) -> Unit,
    onResetStreamCheck: () -> Unit,
    onDismissPublishing: () -> Unit,
    onUploadMediaToR2: (Uri, R2UploadTarget, onUploaded: (String, String?, String?, String?, Long) -> Unit) -> Unit,
    onCancelR2Upload: () -> Unit,
    onRefreshR2Bucket: () -> Unit,
    onOpenR2Config: () -> Unit,
    onOpenCloudflareR2: () -> Unit,
    onDismiss: () -> Unit,
    onSave: (
        title: String,
        overview: String,
        streamUrl: String,
        posterUrl: String,
        backdropUrl: String,
        year: String,
        runtimeMinutes: Int,
        runtimeSeconds: Long,
        genres: List<Int>,
        vjName: String,
        vjNote: String,
        isPublished: Boolean,
        isSeries: Boolean,
        seasonNumber: Int,
        episodeNumber: Int,
        episodeTitle: String
    ) -> Unit
) {
    val seed = initial ?: prefilledSeriesTemplate
    var title by remember(initial, prefilledSeriesTemplate, prefilledTitle) {
        mutableStateOf(seed?.title ?: prefilledTitle)
    }
    var streamUrl by remember(initial, prefilledSeriesTemplate, prefilledStreamUrl) {
        mutableStateOf(initial?.streamUrl ?: prefilledStreamUrl)
    }
    var posterUrl by remember(initial, prefilledSeriesTemplate, prefilledPosterUrl) {
        mutableStateOf(seed?.posterUrl?.takeIf { it.isNotBlank() } ?: prefilledPosterUrl)
    }
    var backdropUrl by remember(initial, prefilledSeriesTemplate, prefilledBackdropUrl) {
        mutableStateOf(seed?.backdropUrl?.takeIf { it.isNotBlank() } ?: prefilledBackdropUrl)
    }
    var releaseYear by remember(initial, prefilledSeriesTemplate) { mutableStateOf(seed?.releaseYear.orEmpty()) }
    var runtimeText by remember(initial, prefilledSeriesTemplate, prefilledRuntimeSeconds) {
        val initialMins = initial?.runtimeMinutes?.takeIf { it > 0L }
            ?: prefilledRuntimeSeconds.takeIf { it > 0L }?.let { (it + 59L) / 60L }
        mutableStateOf(initialMins?.toString().orEmpty())
    }
    var extractedRuntimeSeconds by remember(initial, prefilledSeriesTemplate, prefilledRuntimeSeconds) {
        val secs = initial?.runtimeSeconds?.takeIf { it > 0L }
            ?: ((initial?.runtimeMinutes ?: 0L) * 60L).takeIf { it > 0L }
            ?: prefilledRuntimeSeconds
        mutableStateOf(secs)
    }
    var overview by remember(initial, prefilledSeriesTemplate) { mutableStateOf(seed?.overview.orEmpty()) }
    var vjName by remember(initial, prefilledSeriesTemplate) {
        mutableStateOf(seed?.vjName.orEmpty())
    }
    var vjNote by remember(initial, prefilledSeriesTemplate) {
        mutableStateOf(seed?.vjNote.orEmpty())
    }
    var genreIds by remember(initial, prefilledSeriesTemplate) { mutableStateOf(seed?.genreIds?.map { it.toInt() }.orEmpty()) }
    var isPublished by remember(initial, prefilledSeriesTemplate) { mutableStateOf(initial?.isPublished ?: true) }
    var isSeries by remember(initial, prefilledSeriesTemplate) { mutableStateOf(seed?.isSeries ?: false) }
    var seasonNumberText by remember(initial, prefilledSeriesTemplate) { mutableStateOf(seed?.seasonNumber?.toString() ?: "1") }
    var episodeNumberText by remember(initial, prefilledSeriesTemplate) { mutableStateOf(seed?.episodeNumber?.toString() ?: "1") }
    var episodeTitle by remember(initial, prefilledSeriesTemplate) { mutableStateOf(initial?.episodeTitle.orEmpty()) }
    var showBucketPickerInEditor by remember { mutableStateOf(false) }

    var validationError by remember { mutableStateOf<String?>(null) }

    val isUploading = uiState.r2State.uploadState is R2UploadState.Preparing ||
        uiState.r2State.uploadState is R2UploadState.Uploading
    val urlAnalysis = remember(streamUrl) { StreamUrlValidator.analyzeUrl(streamUrl) }

    val videoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let {
            onUploadMediaToR2(it, R2UploadTarget.VIDEO) { uploadedUrl, suggestedTitle, autoPoster, autoBackdrop, autoRuntimeSecs ->
                streamUrl = uploadedUrl
                if (title.isBlank() && !suggestedTitle.isNullOrBlank()) {
                    title = suggestedTitle
                }
                if (posterUrl.isBlank() && !autoPoster.isNullOrBlank()) {
                    posterUrl = autoPoster
                }
                if (backdropUrl.isBlank() && !autoBackdrop.isNullOrBlank()) {
                    backdropUrl = autoBackdrop
                }
                if (autoRuntimeSecs > 0L) {
                    extractedRuntimeSeconds = autoRuntimeSecs
                    runtimeText = ((autoRuntimeSecs + 59L) / 60L).toString()
                }
            }
        }
    }

    val posterPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        uri?.let {
            onUploadMediaToR2(it, R2UploadTarget.POSTER) { uploadedUrl, _, _, _, _ ->
                posterUrl = uploadedUrl
            }
        }
    }

    val backdropPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        uri?.let {
            onUploadMediaToR2(it, R2UploadTarget.BACKDROP) { uploadedUrl, _, _, _, _ ->
                backdropUrl = uploadedUrl
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .background(PrimaryBackground),
            color = PrimaryBackground
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .background(SecondaryBackground)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = FontAwesomeIcons.Solid.Times,
                                contentDescription = "Close",
                                tint = PrimaryText,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = when {
                                initial != null -> "Edit Movie"
                                prefilledSeriesTemplate != null -> "Add Episode (S${prefilledSeriesTemplate.seasonNumber} E${prefilledSeriesTemplate.episodeNumber})"
                                else -> "Publish New Movie"
                            },
                            style = MaterialTheme.typography.titleLarge,
                            color = PrimaryText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Button(
                        onClick = {
                            val cleanTitle = title.trim()
                            val cleanStream = streamUrl.trim()
                            if (cleanTitle.isBlank()) {
                                validationError = "Please enter a movie title."
                                return@Button
                            }
                            if (cleanStream.isBlank()) {
                                validationError = "Please enter or upload a video stream URL (.mp4 or .m3u8)."
                                return@Button
                            }
                            validationError = null
                            val mins = runtimeText.toIntOrNull() ?: 0
                            val finalSecs = if (extractedRuntimeSeconds > 0L) extractedRuntimeSeconds else (mins * 60L)
                            val seasonNum = seasonNumberText.toIntOrNull() ?: 1
                            val episodeNum = episodeNumberText.toIntOrNull() ?: 1
                            onSave(
                                cleanTitle,
                                overview,
                                cleanStream,
                                posterUrl,
                                backdropUrl,
                                releaseYear,
                                mins,
                                finalSecs,
                                genreIds,
                                vjName,
                                vjNote,
                                isPublished,
                                isSeries,
                                seasonNum,
                                episodeNum,
                                episodeTitle
                            )
                        },
                        enabled = !uiState.isSaving && uiState.publishingState !is PublishingState.Publishing && !isUploading,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = PrimaryGold,
                            contentColor = PrimaryBackground
                        ),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("studio_save_movie_button")
                    ) {
                        if (uiState.isSaving || uiState.publishingState is PublishingState.Publishing) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CircularProgressIndicator(
                                    color = PrimaryBackground,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text("Publishing...")
                            }
                        } else {
                            Text(if (isPublished) "Publish" else "Save Draft", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (uiState.publishingState !is PublishingState.Idle) {
                        PublishProgressCard(
                            publishingState = uiState.publishingState,
                            onDismiss = onDismissPublishing
                        )
                    }

                    if (validationError != null && uiState.publishingState is PublishingState.Idle) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = ErrorContainer,
                            border = BorderStroke(1.dp, ErrorRed.copy(alpha = 0.6f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = FontAwesomeIcons.Solid.ExclamationTriangle,
                                    contentDescription = null,
                                    tint = ErrorRed,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = validationError.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ErrorOnContainer
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = {
                            Text(if (isSeries) "Series Title *" else "Movie Title *")
                        },
                        supportingText = {
                            Text(
                                if (isSeries) {
                                    "Keep the exact same Series Title on all episodes so they group into one card."
                                } else {
                                    "Customized display title for viewers."
                                }
                            )
                        },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("studio_title_input")
                    )

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = CardSurface,
                        border = BorderStroke(1.dp, CharcoalBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Is this a Series Episode?",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = PrimaryText
                                        )
                                        Text(
                                            text = "Enable to organize under Seasons (S) and Episodes (E).",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = SecondaryText
                                        )
                                    }
                                    androidx.compose.material3.Switch(
                                        checked = isSeries,
                                        onCheckedChange = { isSeries = it }
                                    )
                                }

                                if (isSeries) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedTextField(
                                            value = seasonNumberText,
                                            onValueChange = { seasonNumberText = it },
                                            label = { Text("Season (S)") },
                                            singleLine = true,
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                            modifier = Modifier.weight(1f)
                                        )
                                        OutlinedTextField(
                                            value = episodeNumberText,
                                            onValueChange = { episodeNumberText = it },
                                            label = { Text("Episode (E)") },
                                            singleLine = true,
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    OutlinedTextField(
                                        value = episodeTitle,
                                        onValueChange = { episodeTitle = it },
                                        label = { Text("Episode Title (Optional)") },
                                        placeholder = { Text("e.g., The Awakening") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = streamUrl,
                            onValueChange = {
                                streamUrl = it
                                onResetStreamCheck()
                            },
                            label = { Text("Direct HTTPS Video URL (.mp4) *") },
                            placeholder = { Text("https://pub-xxxx.r2.dev/movies/film.mp4") },
                            singleLine = true,
                            isError = urlAnalysis.isBlockingError,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("studio_stream_url_input")
                        )

                        OutlinedButton(
                            onClick = { onVerifyStreamUrl(streamUrl) },
                            enabled = streamUrl.isNotBlank() && uiState.streamCheckState !is StreamCheckState.Checking,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, CharcoalBorder),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = ElevatedSurface,
                                contentColor = PrimaryText
                            ),
                            contentPadding = PaddingValues(horizontal = 12.dp),
                            modifier = Modifier
                                .height(56.dp)
                                .testTag("studio_verify_stream_button")
                        ) {
                            if (uiState.streamCheckState is StreamCheckState.Checking) {
                                CircularProgressIndicator(
                                    strokeWidth = 2.dp,
                                    color = PrimaryGold,
                                    modifier = Modifier.size(16.dp)
                                )
                            } else {
                                Text("Test Link")
                            }
                        }
                    }

                    if (urlAnalysis.message.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = when {
                                urlAnalysis.isBlockingError -> ErrorContainer
                                urlAnalysis.isWarning -> GoldContainer
                                else -> LiveGreenContainer
                            },
                            border = BorderStroke(
                                1.dp,
                                when {
                                    urlAnalysis.isBlockingError -> ErrorRed.copy(alpha = 0.6f)
                                    urlAnalysis.isWarning -> SubtleGold
                                    else -> LiveGreen.copy(alpha = 0.55f)
                                }
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (urlAnalysis.isBlockingError || urlAnalysis.isWarning) {
                                        FontAwesomeIcons.Solid.ExclamationTriangle
                                    } else {
                                        FontAwesomeIcons.Solid.CheckCircle
                                    },
                                    contentDescription = null,
                                    tint = when {
                                        urlAnalysis.isBlockingError -> ErrorRed
                                        urlAnalysis.isWarning -> PrimaryGold
                                        else -> LiveGreen
                                    },
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = urlAnalysis.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (urlAnalysis.isBlockingError) ErrorOnContainer else PrimaryText,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    when (val check = uiState.streamCheckState) {
                        is StreamCheckState.Verified -> {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = LiveGreenContainer,
                                border = BorderStroke(1.dp, LiveGreen.copy(alpha = 0.55f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = FontAwesomeIcons.Solid.CheckCircle,
                                        contentDescription = null,
                                        tint = LiveGreen,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = "Verified: ${check.summary}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = PrimaryText
                                    )
                                }
                            }
                        }
                        is StreamCheckState.Failed -> {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = ErrorContainer,
                                border = BorderStroke(1.dp, ErrorRed.copy(alpha = 0.6f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = FontAwesomeIcons.Solid.ExclamationTriangle,
                                        contentDescription = null,
                                        tint = ErrorRed,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = check.reason,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = ErrorOnContainer
                                    )
                                }
                            }
                        }
                        else -> Unit
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                if (uiState.r2State.isConnected) {
                                    videoPickerLauncher.launch(
                                        arrayOf(
                                            "video/mp4",
                                            "video/x-matroska",
                                            "video/webm",
                                            "video/quicktime",
                                            "video/*"
                                        )
                                    )
                                } else {
                                    onOpenR2Config()
                                }
                            },
                            enabled = !isUploading,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ElevatedSurface,
                                contentColor = PrimaryText
                            ),
                            border = BorderStroke(1.dp, SubtleGold),
                            contentPadding = PaddingValues(horizontal = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("studio_upload_video_r2_button")
                        ) {
                            Icon(
                                imageVector = FontAwesomeIcons.Solid.CloudUploadAlt,
                                contentDescription = null,
                                tint = PrimaryGold,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (!uiState.r2State.isConnected) {
                                    "Connect R2 to Upload"
                                } else {
                                    "Upload Video & Auto-Generate Art"
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (uiState.r2State.isConnected) {
                            OutlinedButton(
                                onClick = {
                                    onRefreshR2Bucket()
                                    showBucketPickerInEditor = true
                                },
                                enabled = !isUploading,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, CharcoalBorder),
                                contentPadding = PaddingValues(horizontal = 10.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("studio_pick_bucket_video_button")
                            ) {
                                Icon(
                                    imageVector = FontAwesomeIcons.Solid.Film,
                                    contentDescription = null,
                                    tint = PrimaryGold,
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("From R2", maxLines = 1, color = PrimaryText)
                            }
                        } else {
                            TextButton(
                                onClick = onOpenCloudflareR2,
                                modifier = Modifier.height(48.dp)
                            ) {
                                Text("Open R2", color = PrimaryGold)
                            }
                        }
                    }

                    R2UploadProgressCard(
                        uploadState = uiState.r2State.uploadState,
                        onCancel = onCancelR2Upload
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = posterUrl,
                            onValueChange = { posterUrl = it },
                            label = { Text("Poster Image HTTPS URL (auto-generated or optional)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                            modifier = Modifier.weight(1f)
                        )
                        if (uiState.r2State.isConnected) {
                            OutlinedButton(
                                onClick = {
                                    posterPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                enabled = !isUploading,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, CharcoalBorder),
                                contentPadding = PaddingValues(horizontal = 12.dp),
                                modifier = Modifier
                                    .height(56.dp)
                                    .testTag("studio_upload_poster_r2_button")
                            ) {
                                Text("Upload", color = PrimaryText)
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = backdropUrl,
                            onValueChange = { backdropUrl = it },
                            label = { Text("Backdrop Banner HTTPS URL (auto-generated or optional)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                            modifier = Modifier.weight(1f)
                        )
                        if (uiState.r2State.isConnected) {
                            OutlinedButton(
                                onClick = {
                                    backdropPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                enabled = !isUploading,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, CharcoalBorder),
                                contentPadding = PaddingValues(horizontal = 12.dp),
                                modifier = Modifier
                                    .height(56.dp)
                                    .testTag("studio_upload_backdrop_r2_button")
                            ) {
                                Text("Upload", color = PrimaryText)
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = releaseYear,
                            onValueChange = { releaseYear = it.take(4) },
                            label = { Text("Year") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = runtimeText,
                            onValueChange = { runtimeText = it.filter(Char::isDigit).take(3) },
                            label = { Text("Runtime (min / auto)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Genres (select up to 10)",
                            style = MaterialTheme.typography.labelLarge,
                            color = PrimaryText
                        )
                        WrappingFlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalSpacing = 8.dp,
                            verticalSpacing = 8.dp
                        ) {
                            uiState.genres.forEach { genre ->
                                val selected = genre.id in genreIds
                                FilterChip(
                                    selected = selected,
                                    onClick = {
                                        genreIds = if (selected) {
                                            genreIds - genre.id
                                        } else if (genreIds.size < 10) {
                                            genreIds + genre.id
                                        } else {
                                            genreIds
                                        }
                                    },
                                    label = { Text(genre.name) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        containerColor = CardSurface,
                                        labelColor = SecondaryText,
                                        selectedContainerColor = PrimaryGold,
                                        selectedLabelColor = PrimaryBackground
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = selected,
                                        borderColor = CharcoalBorder,
                                        selectedBorderColor = PrimaryGold
                                    )
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = overview,
                        onValueChange = { overview = it },
                        label = { Text("Synopsis") },
                        minLines = 3,
                        maxLines = 5,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = vjName,
                        onValueChange = { vjName = it },
                        label = { Text("VJ / Narrator Name (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = vjNote,
                        onValueChange = { vjNote = it },
                        label = { Text("Curator / VJ Note (optional)") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = CardSurface,
                        border = BorderStroke(1.dp, CharcoalBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isPublished) "Visible to All Viewers (Live)" else "Hidden Draft",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = PrimaryText
                                )
                                Text(
                                    text = if (isPublished) {
                                        "Immediately appears in the app for viewers"
                                    } else {
                                        "Only visible inside your Curator Studio"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SecondaryText
                                )
                            }
                            Switch(
                                checked = isPublished,
                                onCheckedChange = { isPublished = it }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(24.dp))
                }
            }
        }
    }

    if (showBucketPickerInEditor) {
        R2BucketBrowserDialog(
            r2State = uiState.r2State,
            onRefresh = onRefreshR2Bucket,
            onSelectObject = { obj ->
                streamUrl = obj.publicUrl
                onResetStreamCheck()
                if (title.isBlank()) {
                    title = R2Config.suggestTitleFromFileName(obj.fileName)
                }
                showBucketPickerInEditor = false
            },
            onDismiss = { showBucketPickerInEditor = false }
        )
    }
}

@Composable
fun PublishProgressCard(
    publishingState: PublishingState,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    when (publishingState) {
        PublishingState.Idle -> Unit
        is PublishingState.Publishing -> {
            val pct = (publishingState.progress * 100f).toInt().coerceIn(0, 100)
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = CardSurface,
                border = BorderStroke(1.dp, SubtleGold),
                modifier = modifier.fillMaxWidth()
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
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                color = PrimaryGold,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Publishing: ${publishingState.title} ($pct%)",
                                style = MaterialTheme.typography.titleSmall,
                                color = PrimaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Text(
                        text = publishingState.step,
                        style = MaterialTheme.typography.bodySmall,
                        color = SecondaryText
                    )
                    LinearProgressIndicator(
                        progress = { publishingState.progress },
                        color = PrimaryGold,
                        trackColor = ElevatedSurface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                    )
                }
            }
        }
        is PublishingState.Success -> {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = LiveGreenContainer,
                border = BorderStroke(1.dp, LiveGreen.copy(alpha = 0.6f)),
                modifier = modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = FontAwesomeIcons.Solid.CheckCircle,
                        contentDescription = null,
                        tint = LiveGreen,
                        modifier = Modifier.size(20.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (publishingState.isPublished) "Movie Published Successfully!" else "Draft Saved!",
                            style = MaterialTheme.typography.titleSmall,
                            color = LiveGreen,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = publishingState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = PrimaryText
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = FontAwesomeIcons.Solid.Times,
                            contentDescription = "Dismiss",
                            tint = LiveGreen,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }
        is PublishingState.Error -> {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = ErrorContainer,
                border = BorderStroke(1.dp, ErrorRed.copy(alpha = 0.6f)),
                modifier = modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = FontAwesomeIcons.Solid.ExclamationTriangle,
                        contentDescription = null,
                        tint = ErrorRed,
                        modifier = Modifier.size(20.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Publishing Failed",
                            style = MaterialTheme.typography.titleSmall,
                            color = ErrorRed,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = publishingState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = ErrorOnContainer
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = FontAwesomeIcons.Solid.Times,
                            contentDescription = "Dismiss",
                            tint = ErrorRed,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }
    }
}
