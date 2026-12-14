package com.example

import android.Manifest
import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.auth.WelcomeEmailService
import com.example.auth.attemptAutoSignIn
import com.example.auth.signOut
import com.example.data.download.DownloadPhase
import com.example.data.download.DownloadStartResult
import com.example.data.download.MovieDownloadManager
import com.example.data.download.MovieDownloadState
import androidx.compose.foundation.layout.Column
import com.example.data.local.DataSaverStore
import com.example.data.local.DownloadScheduleMode
import com.example.data.local.WatchProgressStore
import com.example.data.remote.ApkMetadataInspector
import com.example.data.repository.AppUpdateRepository
import com.example.data.repository.AudioDramaRepository
import com.example.data.repository.DocumentariesRepository
import com.example.data.repository.FavoritesRepository
import com.example.data.repository.FootballHighlightsRepository
import com.example.data.repository.FootballRepository
import com.example.data.repository.LiveMatchChannelRepository
import com.example.data.repository.LiveNewsBroadcastRepository
import com.example.data.repository.LiveRadioRepository
import com.example.data.repository.MembershipRepository
import com.example.data.repository.MovieRatingsRepository
import com.example.data.repository.MovieStatsRepository
import com.example.data.repository.NewsRepository
import com.example.data.repository.PublishedMovieRepository
import com.example.data.repository.WatchPartyRepository
import com.example.model.AppUpdateInfo
import com.example.model.FootballHighlight
import com.example.model.LiveMatchChannel
import com.example.model.LiveNewsBroadcast
import com.example.model.PlayerMode
import com.example.model.PublishedMovie
import com.example.model.TrialEntitlementState
import com.example.model.UiState
import com.example.model.WatchProgressEntry
import com.example.model.WatchProgressRules
import com.example.ads.SilverScreenAdsManager
import com.example.ads.UnityAdsUiState
import com.example.notifications.FootballGoalAlertBus
import com.example.notifications.FootballMatchReminderScheduler
import com.example.notifications.FootballMatchReminderStore
import com.example.notifications.NewMovieAlertScheduler
import com.example.notifications.NewMovieMonitorStore
import com.example.notifications.ParentalControlStore
import com.example.notifications.SilverScreenNotifications
import com.example.player.ActivePlaybackBridge
import androidx.compose.runtime.saveable.rememberSaveable
import com.example.data.repository.LiveSessionRepository
import com.example.model.DiscoverTabMode
import com.example.model.LiveSessionFormat
import com.example.model.LocalVideoItem
import com.example.player.LocalAudioDeviceLoader
import com.example.player.LocalVideoDeviceLoader
import com.example.player.PipWindowHelper
import com.example.player.RadioAudioManager
import com.example.player.SilverScreenCastManager
import com.example.data.remote.formatByteCount
import com.example.ui.components.AppSettingsDialog
import com.example.ui.components.AppUpdateDialog
import com.example.ui.components.CastDeviceDialog
import com.example.ui.components.FootballGoalPopupBanner
import com.example.ui.components.LocalAudioMiniPlayerBar
import com.example.ui.components.FestiveSplashAnimationOverlay
import com.example.ui.components.LiveSessionMiniBar
import com.example.ui.components.StartLiveSessionSheet
import com.example.ui.screens.LiveSessionRoomScreen
import com.example.ui.components.ParentalControlSettingsDialog
import com.example.ui.components.SignInPromptSheet
import com.example.ui.components.SilverScreenBottomBar
import com.example.ui.components.SilverScreenNavRail
import com.example.ui.components.SilverScreenTopBar
import com.example.ui.components.TopDestination
import com.example.ui.components.TrialOptInSheet
import com.example.ui.components.TrialPaywallSheet
import com.example.ui.components.UnityBannerAdBar
import com.example.ui.components.WhatsAppSupportWidget
import com.example.ui.components.findActivity
import com.example.util.FestiveSeasonHelper
import com.example.util.WhatsAppSupportHelper
import com.example.ui.screens.AudioPlayerScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CuratorStudioScreen
import com.example.ui.screens.DiscoverScreen
import com.example.ui.screens.FavoritesScreen
import com.example.ui.screens.FootballMatchDetailScreen
import com.example.data.repository.KidsCartoonChannelRepository
import com.example.ui.screens.HighlightPlayerScreen
import com.example.ui.screens.KidsCartoonsScreen
import com.example.ui.screens.MovieDetailScreen
import com.example.ui.screens.MoviePlayerScreen
import com.example.ui.screens.PulseHubScreen
import com.example.ui.screens.PulseHubTab
import com.example.ui.screens.RadioMiniPlayerBar
import com.example.ui.screens.SearchFilterScreen
import com.example.ui.screens.VjHubScreen
import com.example.ui.theme.SilverScreenTheme
import com.example.ui.viewmodel.CuratorStudioViewModel
import com.example.ui.viewmodel.DiscoverViewModel
import com.example.ui.viewmodel.FavoritesViewModel
import com.example.ui.viewmodel.FootballViewModel
import com.example.ui.viewmodel.MovieDetailViewModel
import com.example.ui.viewmodel.LiveSessionViewModel
import com.example.ui.viewmodel.NewsViewModel
import com.example.ui.viewmodel.RadioViewModel
import com.example.ui.viewmodel.SearchFilterViewModel
import com.example.ui.viewmodel.VjHubViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private sealed interface PendingPremiumAction {
    data class WatchMovie(val movie: PublishedMovie, val startPosMs: Long = 0L) : PendingPremiumAction
    data class PlayOffline(val download: MovieDownloadState, val startPosMs: Long = 0L) : PendingPremiumAction
    data class WatchLiveChannel(val channel: LiveMatchChannel) : PendingPremiumAction
    data class WatchHighlight(val highlight: FootballHighlight) : PendingPremiumAction
}

private data class SignInPromptRequest(
    val headline: String,
    val subtitle: String,
    val pendingDownloadMovie: PublishedMovie? = null,
    val pendingFavoriteMovie: Pair<PublishedMovie, Boolean>? = null,
    val pendingRating: Pair<PublishedMovie, Int>? = null,
    val pendingPremiumAction: PendingPremiumAction? = null
)

private object DetailRoutes {
    const val MOVIE_DETAIL = "movie_detail/{movieId}?publishedId={publishedId}"
    const val CURATOR_STUDIO = "studio"
    const val HIGHLIGHT_PLAYER = "highlight_player/{highlightId}"
    const val MATCH_DETAIL = "football_match_detail"
    const val AUDIO_PLAYER = "audio_player"
    const val MOVIE_PLAYER =
        "movie_player?mode={mode}&title={title}&subtitle={subtitle}&streamUrl={streamUrl}" +
            "&overview={overview}&competition={competition}&qualityLabel={qualityLabel}" +
            "&channelId={channelId}&movieId={movieId}&posterUrl={posterUrl}&startPosMs={startPosMs}"

    fun movieDetail(movie: PublishedMovie): String =
        "movie_detail/${movie.stableNumericId}?publishedId=${Uri.encode(movie.id)}"

    fun moviePlayer(movie: PublishedMovie, startPositionMs: Long = 0L): String {
        val isOriginal = movie.id.startsWith("orig_") ||
            movie.vjName.equals("Original Audio", ignoreCase = true)
        val mode = if (isOriginal) PlayerMode.ORIGINAL else PlayerMode.CINEMA
        val seriesInfo = movie.formattedSeasonEpisode.takeIf { it.isNotBlank() }
        val subtitle = if (isOriginal) {
            listOfNotNull(
                "Original Audio",
                movie.releaseYear.takeIf { it.isNotBlank() }
            ).joinToString(" • ")
        } else {
            listOfNotNull(
                seriesInfo,
                movie.vjName.takeIf { it.isNotBlank() }?.let { "Narrated by $it" },
                movie.releaseYear.takeIf { it.isNotBlank() }
            ).joinToString(" • ")
        }
        return "movie_player?mode=${Uri.encode(mode.routeValue)}" +
            "&title=${Uri.encode(movie.title)}" +
            "&subtitle=${Uri.encode(subtitle)}" +
            "&streamUrl=${Uri.encode(movie.streamUrl)}" +
            "&overview=${Uri.encode(movie.overview.take(800))}" +
            "&competition=${Uri.encode("")}" +
            "&qualityLabel=${Uri.encode("")}" +
            "&channelId=${Uri.encode("")}" +
            "&movieId=${Uri.encode(movie.id)}" +
            "&posterUrl=${Uri.encode(movie.posterUrl)}" +
            "&startPosMs=${startPositionMs.coerceAtLeast(0L)}"
    }

    fun offlineMoviePlayer(download: MovieDownloadState, startPositionMs: Long = 0L): String {
        return "movie_player?mode=${Uri.encode(PlayerMode.CINEMA.routeValue)}" +
            "&title=${Uri.encode(download.title)}" +
            "&subtitle=${Uri.encode("Offline Downloaded Copy")}" +
            "&streamUrl=${Uri.encode(download.localUri.orEmpty())}" +
            "&overview=${Uri.encode("")}" +
            "&competition=${Uri.encode("")}" +
            "&qualityLabel=${Uri.encode("")}" +
            "&channelId=${Uri.encode("")}" +
            "&movieId=${Uri.encode(download.movieId)}" +
            "&posterUrl=${Uri.encode("")}" +
            "&startPosMs=${startPositionMs.coerceAtLeast(0L)}"
    }

    fun offlineVideoItemPlayer(video: LocalVideoItem): String {
        val subtitle = listOfNotNull(
            video.resolutionLabel.takeIf { it.isNotBlank() },
            video.formattedDuration.takeIf { video.durationMs > 0L }
        ).joinToString(" • ").ifBlank { "Device Video" }
        return "movie_player?mode=${Uri.encode(PlayerMode.CINEMA.routeValue)}" +
            "&title=${Uri.encode(video.title)}" +
            "&subtitle=${Uri.encode(subtitle)}" +
            "&streamUrl=${Uri.encode(video.contentUri)}" +
            "&overview=${Uri.encode("")}" +
            "&competition=${Uri.encode("")}" +
            "&qualityLabel=${Uri.encode(video.resolutionLabel)}" +
            "&channelId=${Uri.encode("")}" +
            "&movieId=${Uri.encode(video.id)}" +
            "&posterUrl=${Uri.encode("")}" +
            "&startPosMs=0"
    }

    fun liveFootballPlayer(channel: LiveMatchChannel): String {
        val displayTitle = channel.matchTitle.ifBlank {
            listOf(channel.homeTeam, channel.awayTeam)
                .filter { it.isNotBlank() }
                .joinToString(" vs ")
        }.ifBlank { "Live Football Match" }
        val subtitle = listOfNotNull(
            channel.competition.takeIf { it.isNotBlank() },
            channel.kickoffInfo.takeIf { it.isNotBlank() }
        ).joinToString(" • ")
        return "movie_player?mode=${Uri.encode(PlayerMode.LIVE_FOOTBALL.routeValue)}" +
            "&title=${Uri.encode(displayTitle)}" +
            "&subtitle=${Uri.encode(subtitle)}" +
            "&streamUrl=${Uri.encode(channel.streamUrl)}" +
            "&overview=${Uri.encode("")}" +
            "&competition=${Uri.encode(channel.competition)}" +
            "&qualityLabel=${Uri.encode(channel.qualityLabel)}" +
            "&channelId=${Uri.encode(channel.id)}" +
            "&movieId=${Uri.encode("")}" +
            "&posterUrl=${Uri.encode("")}" +
            "&startPosMs=0"
    }

    fun liveNewsPlayer(broadcast: LiveNewsBroadcast): String {
        return "movie_player?mode=${Uri.encode(PlayerMode.LIVE_NEWS.routeValue)}" +
            "&title=${Uri.encode(broadcast.title)}" +
            "&subtitle=${Uri.encode(broadcast.broadcasterName)}" +
            "&streamUrl=${Uri.encode(broadcast.streamUrl)}" +
            "&overview=${Uri.encode(broadcast.description)}" +
            "&competition=${Uri.encode(broadcast.category)}" +
            "&qualityLabel=${Uri.encode(broadcast.qualityLabel)}" +
            "&channelId=${Uri.encode(broadcast.id)}" +
            "&movieId=${Uri.encode("")}" +
            "&posterUrl=${Uri.encode("")}" +
            "&startPosMs=0"
    }

    fun highlightPlayer(highlight: FootballHighlight): String {
        return "highlight_player/${Uri.encode(highlight.id)}"
    }
}

class MainActivity : ComponentActivity() {
    private var pendingDeepLinkRoute by mutableStateOf<String?>(null)

    private val pipActionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                ActivePlaybackBridge.ACTION_PIP_TOGGLE_PLAY -> {
                    ActivePlaybackBridge.triggerTogglePlayPause()
                    PipWindowHelper.syncActivityPipParams(this@MainActivity)
                }
                ActivePlaybackBridge.ACTION_PIP_SECONDARY -> {
                    ActivePlaybackBridge.triggerSecondaryAction()
                    PipWindowHelper.syncActivityPipParams(this@MainActivity)
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SilverScreenNotifications.ensureChannels(applicationContext)
        SilverScreenAdsManager.initialize(
            context = applicationContext,
            testMode = BuildConfig.DEBUG,
            isKidsMode = ParentalControlStore(applicationContext).isKidsModeEnabled()
        )
        SilverScreenCastManager.initialize(applicationContext)
        NewMovieAlertScheduler.schedulePeriodicChecks(applicationContext)
        FootballMatchReminderScheduler.schedulePeriodicSync(applicationContext)
        runCatching { handleNotificationIntent(intent) }

        val pipFilter = IntentFilter().apply {
            addAction(ActivePlaybackBridge.ACTION_PIP_TOGGLE_PLAY)
            addAction(ActivePlaybackBridge.ACTION_PIP_SECONDARY)
        }
        runCatching {
            ContextCompat.registerReceiver(
                this,
                pipActionReceiver,
                pipFilter,
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
        }
        ActivePlaybackBridge.onPipParamsDirty = {
            PipWindowHelper.syncActivityPipParams(this)
        }
        PipWindowHelper.syncActivityPipParams(this)

        lifecycleScope.launch(Dispatchers.IO) {
            runCatching {
                FootballMatchReminderScheduler.scheduleAlarmsFromSavedMatches(applicationContext)
            }
        }

        enableEdgeToEdge()
        setContent {
            SilverScreenTheme {
                SilverScreenRoot(
                    pendingDeepLinkRoute = pendingDeepLinkRoute,
                    onConsumeDeepLinkRoute = { pendingDeepLinkRoute = null }
                )
            }
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT in Build.VERSION_CODES.O until Build.VERSION_CODES.S &&
            ActivePlaybackBridge.shouldAutoEnterPip()
        ) {
            PipWindowHelper.enterPipWindow(this)
        }
    }

    override fun onDestroy() {
        ActivePlaybackBridge.onPipParamsDirty = null
        runCatching { unregisterReceiver(pipActionReceiver) }
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleNotificationIntent(intent)
    }

    private fun handleNotificationIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.action == Intent.ACTION_VIEW) {
            val mimeType = intent.type.orEmpty().lowercase()
            val audioUri = intent.data
            if (audioUri != null && (mimeType.startsWith("audio/") || isAudioUriPath(audioUri))) {
                val imported = LocalAudioDeviceLoader.addPickedAudioUri(applicationContext, audioUri)
                if (imported != null) {
                    RadioAudioManager.playOrToggleLocalAudio(
                        context = applicationContext,
                        audio = imported,
                        queue = LocalAudioDeviceLoader.localAudioList.value
                    )
                }
                pendingDeepLinkRoute = DetailRoutes.AUDIO_PLAYER
                intent.action = Intent.ACTION_MAIN
                intent.data = null
                return
            }
        }
        if (intent.getBooleanExtra(SilverScreenNotifications.EXTRA_OPEN_AUDIO_PLAYER, false)) {
            pendingDeepLinkRoute = DetailRoutes.AUDIO_PLAYER
            intent.removeExtra(SilverScreenNotifications.EXTRA_OPEN_AUDIO_PLAYER)
            return
        }
        if (intent.getBooleanExtra(SilverScreenNotifications.EXTRA_OPEN_FOOTBALL_HUB, false)) {
            val leagueCode = intent.getStringExtra(SilverScreenNotifications.EXTRA_MATCH_LEAGUE_CODE).orEmpty()
            val matchId = intent.getStringExtra(SilverScreenNotifications.EXTRA_MATCH_ID).orEmpty()
            pendingDeepLinkRoute = "football_hub?league=${Uri.encode(leagueCode)}&matchId=${Uri.encode(matchId)}"
            intent.removeExtra(SilverScreenNotifications.EXTRA_OPEN_FOOTBALL_HUB)
            intent.removeExtra(SilverScreenNotifications.EXTRA_MATCH_LEAGUE_CODE)
            intent.removeExtra(SilverScreenNotifications.EXTRA_MATCH_ID)
            return
        }
        if (intent.getBooleanExtra(SilverScreenNotifications.EXTRA_OPEN_STUDIO, false)) {
            pendingDeepLinkRoute = DetailRoutes.CURATOR_STUDIO
            intent.removeExtra(SilverScreenNotifications.EXTRA_OPEN_STUDIO)
            return
        }
        val movieDocId = intent.getStringExtra(SilverScreenNotifications.EXTRA_MOVIE_DOC_ID).orEmpty()
        val movieNumericId = intent.getIntExtra(SilverScreenNotifications.EXTRA_MOVIE_NUMERIC_ID, 0)
        if (movieDocId.isNotBlank()) {
            pendingDeepLinkRoute = "movie_detail/$movieNumericId?publishedId=${Uri.encode(movieDocId)}"
            intent.removeExtra(SilverScreenNotifications.EXTRA_MOVIE_DOC_ID)
            intent.removeExtra(SilverScreenNotifications.EXTRA_MOVIE_NUMERIC_ID)
        }
    }

    private fun isAudioUriPath(uri: Uri): Boolean {
        val path = uri.lastPathSegment.orEmpty().lowercase()
        return path.endsWith(".mp3") || path.endsWith(".m4a") || path.endsWith(".wav") ||
            path.endsWith(".flac") || path.endsWith(".ogg") || path.endsWith(".aac") ||
            path.endsWith(".opus") || path.endsWith(".wma")
    }
}

@Composable
fun SilverScreenRoot(
    auth: FirebaseAuth = Firebase.auth,
    pendingDeepLinkRoute: String? = null,
    onConsumeDeepLinkRoute: () -> Unit = {}
) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { }
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val downloadManager = remember(appContext) { MovieDownloadManager(appContext) }
    val downloads by downloadManager.downloads.collectAsStateWithLifecycle()

    val firestore = remember(appContext) {
        runCatching {
            val dbId = appContext.getString(R.string.firestore_database_id)
            if (dbId.isNotBlank()) {
                FirebaseFirestore.getInstance(dbId)
            } else {
                FirebaseFirestore.getInstance()
            }
        }.getOrElse {
            FirebaseFirestore.getInstance()
        }
    }
    val publishedMovieRepository = remember(firestore) { PublishedMovieRepository(firestore) }
    val movieRatingsRepository = remember(firestore) { MovieRatingsRepository(firestore) }
    val movieStatsRepository = remember(firestore) { MovieStatsRepository(firestore) }
    val favoritesRepository = remember(firestore) { FavoritesRepository(firestore) }
    val appUpdateRepository = remember(firestore) { AppUpdateRepository(firestore) }
    val liveMatchChannelRepository = remember(firestore) { LiveMatchChannelRepository(firestore) }
    val liveNewsBroadcastRepository = remember(firestore) { LiveNewsBroadcastRepository(firestore) }
    val membershipRepository = remember(firestore, appContext) { MembershipRepository(firestore, appContext) }
    val watchPartyRepository = remember(firestore) { WatchPartyRepository(firestore) }
    val newsRepository = remember { NewsRepository() }
    val dataSaverStore = remember(appContext) { DataSaverStore(appContext) }
    val footballRepository = remember { FootballRepository() }
    val appUpdateInfo by appUpdateRepository.observeUpdateInfo().collectAsStateWithLifecycle(initialValue = null)
    val updatePrefs = remember(appContext) {
        appContext.getSharedPreferences("silverscreen_update_prefs", Context.MODE_PRIVATE)
    }
    var dismissedUpdateKey by remember {
        mutableStateOf(updatePrefs.getString("dismissed_update_key", "").orEmpty())
    }
    var installedApkSha256 by remember { mutableStateOf("") }
    var hasComputedInstalledHash by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        installedApkSha256 = ApkMetadataInspector.computeInstalledApkSha256(appContext)
        hasComputedInstalledHash = true
    }
    val rootScope = rememberCoroutineScope()
    var isDisablingMandatoryLock by remember { mutableStateOf(false) }

    var currentUser by remember { mutableStateOf(auth.currentUser) }
    val ownerEmailResolved = currentUser?.email?.takeIf { it.isNotBlank() }
        ?: currentUser?.providerData?.firstNotNullOfOrNull { it.email?.takeIf(String::isNotBlank) }
    val rootAdminFlow = remember(publishedMovieRepository, currentUser?.uid, ownerEmailResolved) {
        publishedMovieRepository.observeCuratorAccess(
            uid = currentUser?.uid.orEmpty(),
            email = ownerEmailResolved
        )
    }
    val isRootFirestoreAdmin by rootAdminFlow.collectAsStateWithLifecycle(initialValue = false)
    val isAdminUser = PublishedMovieRepository.isBootstrappedOwnerUser(currentUser) || isRootFirestoreAdmin

    val membershipFlow = remember(membershipRepository, currentUser?.uid, isAdminUser) {
        membershipRepository.observeMembership(
            userId = currentUser?.uid.orEmpty(),
            isCuratorAdmin = isAdminUser
        )
    }
    val adsUiState by SilverScreenAdsManager.state.collectAsStateWithLifecycle()
    val entitlementState by membershipFlow.collectAsStateWithLifecycle(
        initialValue = when {
            currentUser == null -> TrialEntitlementState.Guest
            isAdminUser -> TrialEntitlementState.CuratorUnlimited
            else -> TrialEntitlementState.Loading
        }
    )
    val hasEffectivePremiumAccess = entitlementState.hasPremiumAccess || adsUiState.hasActiveRewardedPass()

    val passIntentFlow = remember(membershipRepository, currentUser?.uid) {
        val uid = currentUser?.uid.orEmpty()
        if (uid.isBlank()) flowOf(null) else membershipRepository.observeLatestPassIntent(uid)
    }
    val activePassIntent by passIntentFlow.collectAsStateWithLifecycle(initialValue = null)
    var isSubmittingPassIntent by remember { mutableStateOf(false) }
    var passFeedbackMessage by remember { mutableStateOf<String?>(null) }
    var rewardedAdFeedback by remember { mutableStateOf<String?>(null) }
    var isAcceptingTrial by remember { mutableStateOf(false) }
    var trialOptInError by remember { mutableStateOf<String?>(null) }
    val awaitingTrialChoice = currentUser != null &&
        !isAdminUser &&
        (entitlementState as? TrialEntitlementState.FreeAdSupported)?.awaitingTrialChoice == true

    var signInPrompt by remember { mutableStateOf<SignInPromptRequest?>(null) }
    var paywallFeatureLabel by remember { mutableStateOf<String?>(null) }
    var pendingDownloadAfterAuth by remember { mutableStateOf<PublishedMovie?>(null) }
    var pendingFavoriteAfterAuth by remember { mutableStateOf<Pair<PublishedMovie, Boolean>?>(null) }
    var pendingRatingAfterAuth by remember { mutableStateOf<Pair<PublishedMovie, Int>?>(null) }
    var pendingPremiumActionAfterAuth by remember { mutableStateOf<PendingPremiumAction?>(null) }
    var pendingPostAuthRoute by remember { mutableStateOf<String?>(null) }
    var pendingFreeHubTab by remember { mutableStateOf<PulseHubTab?>(null) }
    var pendingBannerMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        LocalAudioDeviceLoader.loadSavedPickedAudio(appContext)
        LocalVideoDeviceLoader.loadSavedPickedVideos(appContext)
        LocalAudioDeviceLoader.scanDeviceAudio(appContext)
    }

    DisposableEffect(auth) {
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            currentUser = firebaseAuth.currentUser
        }
        auth.addAuthStateListener(listener)
        onDispose { auth.removeAuthStateListener(listener) }
    }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !SilverScreenNotifications.hasNotificationPermission(appContext)
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        if (auth.currentUser == null) {
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = { currentUser = auth.currentUser },
                onUnauthenticated = {},
                scope = this
            )
        }
    }

    LaunchedEffect(currentUser?.uid) {
        WelcomeEmailService.retryPendingIfNeeded(appContext, currentUser)
    }


    // Process any Night-Bundle scheduled downloads when app opens inside 12 AM–6 AM or on Wi-Fi
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            runCatching { downloadManager.processScheduledNightDownloads() }
        }
    }

    // Poll Android DownloadManager while any movie download is active
    LaunchedEffect(downloads) {
        if (downloadManager.hasActiveDownloads()) {
            while (isActive && downloadManager.hasActiveDownloads()) {
                delay(1200L)
                withContext(Dispatchers.IO) {
                    runCatching { downloadManager.refreshStatuses() }
                }
            }
        }
    }

    val formatDownloadResultMessage: (String, DownloadStartResult) -> String = { title, result ->
        when (result) {
            is DownloadStartResult.Started ->
                "Downloading \"$title\" — track progress in Favorites → Downloads."
            is DownloadStartResult.ScheduledForNight ->
                "\"$title\" scheduled for 12:00 AM–6:00 AM Night Bundle or Wi-Fi (Favorites → Downloads)."
            is DownloadStartResult.AlreadyDownloaded ->
                "\"$title\" is already downloaded for offline viewing."
            is DownloadStartResult.AlreadyInProgress ->
                "\"$title\" is currently downloading (${result.state.progressPercent}%)."
            is DownloadStartResult.UnsupportedStream -> result.message
            is DownloadStartResult.Failed -> result.message
        }
    }

    val startMovieDownload: (PublishedMovie) -> String = { movie ->
        formatDownloadResultMessage(movie.title, downloadManager.startDownload(movie))
    }

    // Automatically execute any queued download / premium playback / favorite / rating right after Google Sign-In & cloud entitlement check
    LaunchedEffect(
        currentUser?.uid,
        entitlementState,
        adsUiState.rewardedUnlockUntilMs,
        pendingDownloadAfterAuth,
        pendingFavoriteAfterAuth,
        pendingRatingAfterAuth,
        pendingPremiumActionAfterAuth
    ) {
        val signedInUser = currentUser ?: return@LaunchedEffect

        pendingDownloadAfterAuth?.let { queuedMovie ->
            when {
                (entitlementState is TrialEntitlementState.Loading || awaitingTrialChoice) &&
                    !adsUiState.hasActiveRewardedPass() -> Unit
                hasEffectivePremiumAccess -> {
                    pendingBannerMessage = startMovieDownload(queuedMovie)
                    pendingDownloadAfterAuth = null
                }
                else -> {
                    pendingDownloadAfterAuth = null
                    paywallFeatureLabel = "Offline Download • ${queuedMovie.title}"
                }
            }
        }

        pendingPremiumActionAfterAuth?.let { queuedAction ->
            when {
                (entitlementState is TrialEntitlementState.Loading || awaitingTrialChoice) &&
                    !adsUiState.hasActiveRewardedPass() -> Unit
                hasEffectivePremiumAccess -> {
                    when (queuedAction) {
                        is PendingPremiumAction.WatchMovie -> {
                            val movie = queuedAction.movie
                            if (RadioAudioManager.isAudioMediaUri(movie.streamUrl)) {
                                RadioAudioManager.playOnlineAudioTrack(appContext, movie)
                                pendingPostAuthRoute = DetailRoutes.AUDIO_PLAYER
                            } else {
                                pendingPostAuthRoute = DetailRoutes.moviePlayer(
                                    movie = movie,
                                    startPositionMs = queuedAction.startPosMs
                                )
                            }
                        }
                        is PendingPremiumAction.PlayOffline -> {
                            val dl = queuedAction.download
                            if (RadioAudioManager.isAudioMediaUri(dl.localUri ?: dl.streamUrl)) {
                                RadioAudioManager.playDownloadedAudio(appContext, dl)
                                pendingPostAuthRoute = DetailRoutes.AUDIO_PLAYER
                            } else {
                                pendingPostAuthRoute = DetailRoutes.offlineMoviePlayer(
                                    download = dl,
                                    startPositionMs = queuedAction.startPosMs
                                )
                            }
                        }
                        is PendingPremiumAction.WatchLiveChannel -> {
                            pendingPostAuthRoute = DetailRoutes.liveFootballPlayer(queuedAction.channel)
                        }
                        is PendingPremiumAction.WatchHighlight -> {
                            pendingPostAuthRoute = DetailRoutes.highlightPlayer(queuedAction.highlight)
                        }
                    }
                    pendingPremiumActionAfterAuth = null
                }
                else -> {
                    pendingPremiumActionAfterAuth = null
                    paywallFeatureLabel = when (queuedAction) {
                        is PendingPremiumAction.WatchMovie -> queuedAction.movie.title
                        is PendingPremiumAction.PlayOffline -> queuedAction.download.title
                        is PendingPremiumAction.WatchLiveChannel -> "Live Football Channels"
                        is PendingPremiumAction.WatchHighlight -> "Football Match Highlights"
                    }
                }
            }
        }

        pendingFavoriteAfterAuth?.let { (movie, isCurrentlyFavorite) ->
            favoritesRepository.toggleFavorite(movie, isCurrentlyFavorite)
                .onSuccess { nowFav ->
                    pendingBannerMessage = if (nowFav) {
                        "Added \"${movie.title}\" to Favorites"
                    } else {
                        "Removed \"${movie.title}\" from Favorites"
                    }
                }
                .onFailure { err ->
                    pendingBannerMessage = err.localizedMessage ?: "Failed to update favorites"
                }
            pendingFavoriteAfterAuth = null
        }

        pendingRatingAfterAuth?.let { (movie, stars) ->
            if (signedInUser.uid.isNotBlank()) {
                movieRatingsRepository.submitRating(movie.id, stars)
                    .onSuccess {
                        pendingBannerMessage = "Rated \"${movie.title}\" $stars ★"
                    }
                    .onFailure { err ->
                        pendingBannerMessage = err.localizedMessage ?: "Failed to submit rating"
                    }
            }
            pendingRatingAfterAuth = null
        }
    }

    val user = currentUser
    val availableAppUpdate = appUpdateInfo?.takeIf {
        it.hasNewerVersion(BuildConfig.VERSION_CODE, installedApkSha256)
    }
    val currentFestiveSeason = remember { FestiveSeasonHelper.getCurrentSeason() }
    var showSplashAnimation by remember { mutableStateOf(currentFestiveSeason.isFestive) }

    Box(modifier = Modifier.fillMaxSize()) {
        if (user == null) {
            AuthScreen(
                onAuthSuccess = {
                    currentUser = auth.currentUser
                }
            )
        } else {
            key(user.uid) {
                SilverScreenAppShell(
                    user = user,
                    isRootAdmin = isAdminUser,
                    entitlementState = entitlementState,
                    adsUiState = adsUiState,
                    credentialManager = credentialManager,
                    publishedMovieRepository = publishedMovieRepository,
                    movieRatingsRepository = movieRatingsRepository,
                    movieStatsRepository = movieStatsRepository,
                    favoritesRepository = favoritesRepository,
                    appUpdateRepository = appUpdateRepository,
                    liveMatchChannelRepository = liveMatchChannelRepository,
                    liveNewsBroadcastRepository = liveNewsBroadcastRepository,
                    watchPartyRepository = watchPartyRepository,
                    firestore = firestore,
                    dataSaverStore = dataSaverStore,
                    newsRepository = newsRepository,
                    footballRepository = footballRepository,
                    availableAppUpdate = availableAppUpdate,
                    downloads = downloads,
                    offlineStorageBytes = remember(downloads) { downloadManager.getTotalOfflineStorageBytes() },
                    pendingBannerMessage = pendingBannerMessage,
                    pendingDeepLinkRoute = pendingDeepLinkRoute ?: pendingPostAuthRoute,
                    pendingFreeHubTab = pendingFreeHubTab,
                    onConsumeDeepLinkRoute = {
                        onConsumeDeepLinkRoute()
                        pendingPostAuthRoute = null
                    },
                    onConsumeFreeHubTab = { pendingFreeHubTab = null },
                    onConsumeBannerMessage = { pendingBannerMessage = null },
                    onRequestSignIn = { request -> signInPrompt = request },
                    onShowTrialPaywall = { feature ->
                        passFeedbackMessage = null
                        rewardedAdFeedback = null
                        paywallFeatureLabel = feature
                    },
                    onStartDownload = startMovieDownload,
                    onDownloadNowOverride = { movieId ->
                        val dlTitle = downloads[movieId]?.title ?: "Movie"
                        val msg = formatDownloadResultMessage(dlTitle, downloadManager.enqueueNowOverride(movieId))
                        pendingBannerMessage = msg
                    },
                    onProcessNightDownloads = {
                        downloadManager.processScheduledNightDownloads()
                    },
                    onPauseDownload = { movieId ->
                        downloadManager.pauseOrCancelDownload(movieId)
                        pendingBannerMessage = "Download paused."
                    },
                    onRetryDownload = { movieId ->
                        val dlTitle = downloads[movieId]?.title ?: "Movie"
                        val msg = formatDownloadResultMessage(dlTitle, downloadManager.retryDownload(movieId))
                        pendingBannerMessage = msg
                    },
                    onClearCompletedDownloads = {
                        val cleared = downloadManager.clearCompletedRecords()
                        pendingBannerMessage = if (cleared > 0) {
                            "Cleared $cleared completed download(s)."
                        } else {
                            "No completed downloads to clear."
                        }
                    },
                    onRemoveDownload = { movieId ->
                        downloadManager.removeDownload(movieId)
                        pendingBannerMessage = "Removed downloaded file."
                    }
                )
            }
        }

        if (showSplashAnimation) {
            FestiveSplashAnimationOverlay(
                season = currentFestiveSeason,
                onAnimationFinished = { showSplashAnimation = false }
            )
        }
    }

    val activePrompt = signInPrompt
    if (activePrompt != null) {
        SignInPromptSheet(
            headline = activePrompt.headline,
            subtitle = activePrompt.subtitle,
            pendingDownloadMovie = activePrompt.pendingDownloadMovie,
            onDismiss = { signInPrompt = null },
            onAuthSuccess = {
                val movieToDownload = activePrompt.pendingDownloadMovie
                val pendingFav = activePrompt.pendingFavoriteMovie
                val pendingRate = activePrompt.pendingRating
                val pendingAction = activePrompt.pendingPremiumAction
                signInPrompt = null
                currentUser = auth.currentUser
                if (movieToDownload != null) {
                    pendingDownloadAfterAuth = movieToDownload
                }
                if (pendingAction != null) {
                    pendingPremiumActionAfterAuth = pendingAction
                }
                if (pendingFav != null) {
                    pendingFavoriteAfterAuth = pendingFav
                }
                if (pendingRate != null) {
                    pendingRatingAfterAuth = pendingRate
                }
                if (movieToDownload == null && pendingFav == null && pendingRate == null && pendingAction == null) {
                    pendingBannerMessage = "Signed in! Cloud membership & Favorites synced."
                }
            }
        )
    }

    val freeAdSupportedState = entitlementState as? TrialEntitlementState.FreeAdSupported
    val activePaywallFeature = paywallFeatureLabel
    if (activePaywallFeature != null) {
        val canOfferTrialFromPaywall = freeAdSupportedState != null &&
            !freeAdSupportedState.hasAcceptedTrialBefore &&
            currentUser != null &&
            !isAdminUser
        val signedInUidForPaywall = currentUser?.uid.orEmpty()
        TrialPaywallSheet(
            featureLabel = activePaywallFeature,
            entitlementState = entitlementState,
            isSignedIn = currentUser != null,
            activePassIntent = activePassIntent,
            isSubmittingPassIntent = isSubmittingPassIntent,
            passFeedbackMessage = passFeedbackMessage,
            onSubmitPassIntent = { plan, network, phone ->
                if (!isSubmittingPassIntent) {
                    rootScope.launch {
                        isSubmittingPassIntent = true
                        passFeedbackMessage = null
                        membershipRepository.submitPassIntent(plan, network, phone)
                            .onSuccess { intent ->
                                passFeedbackMessage = "Saved ${intent.planLabel} (${network.displayName}) reservation. We'll notify you as soon as Mobile Money USSD checkout activates."
                            }
                            .onFailure { err ->
                                passFeedbackMessage = err.localizedMessage ?: "Unable to save Mobile Money pass reservation."
                            }
                        isSubmittingPassIntent = false
                    }
                }
            },
            onCancelPassIntent = { requestId ->
                if (!isSubmittingPassIntent) {
                    rootScope.launch {
                        isSubmittingPassIntent = true
                        passFeedbackMessage = null
                        membershipRepository.cancelPassIntent(requestId)
                            .onSuccess {
                                passFeedbackMessage = "Reservation cancelled."
                            }
                            .onFailure { err ->
                                passFeedbackMessage = err.localizedMessage ?: "Unable to cancel reservation right now."
                            }
                        isSubmittingPassIntent = false
                    }
                }
            },
            onRequestSignInForPass = {
                paywallFeatureLabel = null
                signInPrompt = SignInPromptRequest(
                    headline = "Sign in to Reserve Pass",
                    subtitle = "Sign in with Google to save your MTN MoMo or Airtel Money pass reservation to your account."
                )
            },
            adsUiState = adsUiState,
            rewardedAdFeedback = rewardedAdFeedback,
            onWatchRewardedAd = {
                rewardedAdFeedback = null
                SilverScreenAdsManager.showRewardedAd(
                    activity = context.findActivity(),
                    onRewardGranted = {
                        passFeedbackMessage = null
                        rewardedAdFeedback = null
                        paywallFeatureLabel = null
                        pendingBannerMessage = "2-hour Rewarded Pass unlocked! Enjoy ad-free movies, live football, and downloads."
                    },
                    onNotCompleted = { reason ->
                        rewardedAdFeedback = reason
                    }
                )
            },
            onAcceptFreeTrial = if (canOfferTrialFromPaywall && signedInUidForPaywall.isNotBlank()) {
                {
                    if (!isAcceptingTrial) {
                        rootScope.launch {
                            isAcceptingTrial = true
                            passFeedbackMessage = null
                            membershipRepository.acceptFreeTrial(signedInUidForPaywall)
                                .onSuccess {
                                    paywallFeatureLabel = null
                                    pendingBannerMessage = "7-day ad-free trial activated! Enjoy all movies and live football."
                                }
                                .onFailure { err ->
                                    passFeedbackMessage = err.localizedMessage ?: "Unable to activate free trial right now."
                                }
                            isAcceptingTrial = false
                        }
                    }
                }
            } else {
                null
            },
            isAcceptingTrial = isAcceptingTrial,
            onOpenFreeRadio = { pendingFreeHubTab = PulseHubTab.RADIO },
            onOpenFreeNews = { pendingFreeHubTab = PulseHubTab.HEADLINES },
            onOpenFreeFootballScores = { pendingFreeHubTab = PulseHubTab.FOOTBALL },
            onDismiss = {
                SilverScreenAdsManager.cancelPendingRewarded()
                passFeedbackMessage = null
                rewardedAdFeedback = null
                paywallFeatureLabel = null
            }
        )
    }

    if (awaitingTrialChoice &&
        signInPrompt == null &&
        activePaywallFeature == null &&
        freeAdSupportedState != null
    ) {
        val signedInUid = currentUser?.uid.orEmpty()
        TrialOptInSheet(
            hasAcceptedTrialBefore = freeAdSupportedState.hasAcceptedTrialBefore,
            isAcceptingTrial = isAcceptingTrial,
            errorMessage = trialOptInError,
            onAcceptTrial = {
                if (!isAcceptingTrial && signedInUid.isNotBlank()) {
                    rootScope.launch {
                        isAcceptingTrial = true
                        trialOptInError = null
                        membershipRepository.acceptFreeTrial(signedInUid)
                            .onSuccess {
                                pendingBannerMessage = "7-day ad-free trial activated! Enjoy all movies and live football."
                            }
                            .onFailure { err ->
                                trialOptInError = err.localizedMessage ?: "Unable to activate free trial right now."
                            }
                        isAcceptingTrial = false
                    }
                }
            },
            onDeclineTrial = {
                if (!isAcceptingTrial && signedInUid.isNotBlank()) {
                    trialOptInError = null
                    membershipRepository.declineFreeTrial(signedInUid)
                    SilverScreenAdsManager.ensureInitialized(
                        context = appContext,
                        isKidsMode = adsUiState.isKidsMode
                    )
                    SilverScreenAdsManager.preloadInterstitial(appContext)
                    SilverScreenAdsManager.preloadRewarded(appContext)
                    pendingBannerMessage = "Free ad-supported tier active. Radio, News & Scores stay free with ads."
                }
            }
        )
    }

    val currentUpdate = appUpdateInfo
    val currentUpdateKey = currentUpdate?.let { "${it.latestVersionCode}_${it.apkSha256}" }.orEmpty()
    if (hasComputedInstalledHash &&
        signInPrompt == null &&
        currentUpdate != null &&
        currentUpdate.hasNewerVersion(BuildConfig.VERSION_CODE, installedApkSha256) &&
        dismissedUpdateKey != currentUpdateKey
    ) {
        AppUpdateDialog(
            updateInfo = currentUpdate,
            currentVersionName = BuildConfig.VERSION_NAME,
            isAdminBypass = isAdminUser,
            isSignedIn = currentUser != null,
            isDisablingMandatory = isDisablingMandatoryLock,
            onRequestAdminSignIn = {
                signInPrompt = SignInPromptRequest(
                    headline = "Admin Sign-In",
                    subtitle = "Sign in with your Curator/Owner Google account to manage or bypass app updates."
                )
            },
            onDisableMandatoryLock = {
                if (!isDisablingMandatoryLock) {
                    rootScope.launch {
                        isDisablingMandatoryLock = true
                        appUpdateRepository.publishUpdate(
                            latestVersionCode = currentUpdate.latestVersionCode,
                            latestVersionName = currentUpdate.latestVersionName,
                            updateUrl = currentUpdate.updateUrl,
                            changelog = currentUpdate.changelog,
                            isMandatory = false,
                            apkSha256 = currentUpdate.apkSha256
                        ).onSuccess {
                            pendingBannerMessage = "Mandatory update lock turned off for all users."
                            dismissedUpdateKey = currentUpdateKey
                            updatePrefs.edit().putString("dismissed_update_key", currentUpdateKey).apply()
                        }.onFailure { err ->
                            pendingBannerMessage = err.localizedMessage ?: "Failed to update force-lock setting."
                        }
                        isDisablingMandatoryLock = false
                    }
                }
            },
            onDismiss = {
                dismissedUpdateKey = currentUpdateKey
                if (!currentUpdate.isMandatory || isAdminUser) {
                    updatePrefs.edit().putString("dismissed_update_key", currentUpdateKey).apply()
                }
            }
        )
    }
}

@Composable
private fun SilverScreenAppShell(
    user: FirebaseUser?,
    isRootAdmin: Boolean,
    entitlementState: TrialEntitlementState,
    adsUiState: UnityAdsUiState,
    credentialManager: CredentialManager,
    publishedMovieRepository: PublishedMovieRepository,
    movieRatingsRepository: MovieRatingsRepository,
    movieStatsRepository: MovieStatsRepository,
    favoritesRepository: FavoritesRepository,
    appUpdateRepository: AppUpdateRepository,
    liveMatchChannelRepository: LiveMatchChannelRepository,
    liveNewsBroadcastRepository: LiveNewsBroadcastRepository,
    watchPartyRepository: WatchPartyRepository,
    firestore: FirebaseFirestore,
    dataSaverStore: DataSaverStore,
    newsRepository: NewsRepository,
    footballRepository: FootballRepository,
    availableAppUpdate: AppUpdateInfo?,
    downloads: Map<String, MovieDownloadState>,
    offlineStorageBytes: Long,
    pendingBannerMessage: String?,
    pendingDeepLinkRoute: String?,
    pendingFreeHubTab: PulseHubTab?,
    onConsumeDeepLinkRoute: () -> Unit,
    onConsumeFreeHubTab: () -> Unit,
    onConsumeBannerMessage: () -> Unit,
    onRequestSignIn: (SignInPromptRequest) -> Unit,
    onShowTrialPaywall: (String) -> Unit,
    onStartDownload: (PublishedMovie) -> String,
    onDownloadNowOverride: (String) -> Unit,
    onProcessNightDownloads: () -> Int,
    onPauseDownload: (String) -> Unit,
    onRetryDownload: (String) -> Unit,
    onClearCompletedDownloads: () -> Unit,
    onRemoveDownload: (String) -> Unit
) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val isSignedIn = user != null
    val uid = user?.uid.orEmpty()
    val userEmail = user?.email
    val shellKey = uid.ifBlank { "guest" }
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var pulseHubTab by remember { mutableStateOf(PulseHubTab.HEADLINES) }
    var discoverTabMode by rememberSaveable { mutableStateOf(DiscoverTabMode.VJ_MOVIES) }
    var showParentalDialog by remember { mutableStateOf(false) }
    var showAppSettingsDialog by remember { mutableStateOf(false) }
    var showCastDialog by remember { mutableStateOf(false) }
    var openAudioPlayerToken by remember { mutableStateOf(0) }

    val discoverViewModel: DiscoverViewModel = viewModel(
        key = "discover_$shellKey",
        factory = viewModelFactory {
            initializer {
                DiscoverViewModel(
                    publishedMovieRepository = publishedMovieRepository,
                    movieRatingsRepository = movieRatingsRepository,
                    favoritesRepository = favoritesRepository,
                    currentUserId = uid,
                    currentUserEmail = userEmail,
                    movieStatsRepository = movieStatsRepository
                )
            }
        }
    )

    val searchViewModel: SearchFilterViewModel = viewModel(
        key = "search_$shellKey",
        factory = viewModelFactory {
            initializer {
                SearchFilterViewModel(
                    publishedMovieRepository = publishedMovieRepository,
                    movieRatingsRepository = movieRatingsRepository,
                    favoritesRepository = favoritesRepository,
                    currentUserId = uid
                )
            }
        }
    )

    val vjHubViewModel: VjHubViewModel = viewModel(
        key = "vjhub_$shellKey",
        factory = viewModelFactory {
            initializer {
                VjHubViewModel(
                    publishedMovieRepository = publishedMovieRepository,
                    movieRatingsRepository = movieRatingsRepository,
                    favoritesRepository = favoritesRepository,
                    currentUserId = uid,
                    movieStatsRepository = movieStatsRepository
                )
            }
        }
    )

    val favoritesViewModel: FavoritesViewModel = viewModel(
        key = "favorites_$shellKey",
        factory = viewModelFactory {
            initializer {
                FavoritesViewModel(
                    favoritesRepository = favoritesRepository,
                    publishedMovieRepository = publishedMovieRepository,
                    movieRatingsRepository = movieRatingsRepository,
                    currentUserId = uid
                )
            }
        }
    )

    val newsViewModel: NewsViewModel = viewModel(
        key = "news_feed",
        factory = viewModelFactory {
            initializer {
                NewsViewModel(
                    newsRepository = newsRepository,
                    broadcastRepository = liveNewsBroadcastRepository
                )
            }
        }
    )



    val footballViewModel: FootballViewModel = viewModel(
        key = "football_hub",
        factory = viewModelFactory {
            initializer {
                FootballViewModel(
                    footballRepository = footballRepository,
                    liveChannelRepository = liveMatchChannelRepository,
                    watchPartyRepository = watchPartyRepository,
                    appContext = appContext
                )
            }
        }
    )

    LaunchedEffect(isSignedIn) {
        footballViewModel.updateWatchPartySignedInState(isSignedIn)
    }

    LaunchedEffect(Unit) {
        footballViewModel.ensureLiveMonitorRunning()
    }

    val watchProgressStore = remember(appContext) { WatchProgressStore(appContext) }
    val liveRadioRepository = remember { LiveRadioRepository() }
    val liveSessionRepository = remember(firestore) { LiveSessionRepository(firestore) }

    val radioViewModel: RadioViewModel = viewModel(
        key = "uganda_radio_hub",
        factory = viewModelFactory {
            initializer {
                RadioViewModel(repository = liveRadioRepository)
            }
        }
    )

    val liveSessionViewModel: LiveSessionViewModel = viewModel(
        key = "livesession_$shellKey",
        factory = viewModelFactory {
            initializer {
                LiveSessionViewModel(
                    appContext = appContext,
                    liveSessionRepository = liveSessionRepository,
                    watchPartyRepository = watchPartyRepository,
                    currentUserId = uid,
                    currentUserName = user?.displayName.orEmpty(),
                    currentUserPhotoUrl = user?.photoUrl?.toString().orEmpty()
                )
            }
        }
    )

    LaunchedEffect(pendingBannerMessage) {
        if (!pendingBannerMessage.isNullOrBlank()) {
            val msg = pendingBannerMessage
            onConsumeBannerMessage()
            snackbarHostState.showSnackbar(msg)
        }
    }

    LaunchedEffect(discoverViewModel) {
        discoverViewModel.events.collect { msg -> snackbarHostState.showSnackbar(msg) }
    }
    LaunchedEffect(searchViewModel) {
        searchViewModel.events.collect { msg -> snackbarHostState.showSnackbar(msg) }
    }
    LaunchedEffect(vjHubViewModel) {
        vjHubViewModel.events.collect { msg -> snackbarHostState.showSnackbar(msg) }
    }
    LaunchedEffect(favoritesViewModel) {
        favoritesViewModel.events.collect { msg -> snackbarHostState.showSnackbar(msg) }
    }
    LaunchedEffect(newsViewModel) {
        newsViewModel.events.collect { msg -> snackbarHostState.showSnackbar(msg) }
    }
    LaunchedEffect(footballViewModel) {
        footballViewModel.events.collect { msg -> snackbarHostState.showSnackbar(msg) }
    }
    LaunchedEffect(liveSessionViewModel) {
        liveSessionViewModel.events.collect { msg -> snackbarHostState.showSnackbar(msg) }
    }

    val discoverUiState by discoverViewModel.uiState.collectAsStateWithLifecycle()
    val shellFootballUiState by footballViewModel.uiState.collectAsStateWithLifecycle()
    val liveLobbyState by liveSessionViewModel.lobbyState.collectAsStateWithLifecycle()
    val activeStageState by liveSessionViewModel.activeStageState.collectAsStateWithLifecycle()
    val roomMinimized by liveSessionViewModel.roomMinimized.collectAsStateWithLifecycle()
    val isCreatingLiveSession by liveSessionViewModel.isCreatingSession.collectAsStateWithLifecycle()
    val createLiveError by liveSessionViewModel.createSessionError.collectAsStateWithLifecycle()
    var showStartLiveSheet by remember { mutableStateOf(false) }
    var startLiveInitialFormat by remember { mutableStateOf(LiveSessionFormat.PODCAST_DESK) }

    val continueWatching by watchProgressStore.entries.collectAsStateWithLifecycle()
    val autoDataSaverOnMobileData by dataSaverStore.autoDataSaverOnMobileData.collectAsStateWithLifecycle()
    val downloadScheduleMode by dataSaverStore.downloadScheduleMode.collectAsStateWithLifecycle()
    val radioPlaybackState by RadioAudioManager.state.collectAsStateWithLifecycle()
    val discoverSuccess = (discoverUiState as? UiState.Success)?.data
    val allRawLiveMovies = discoverSuccess?.allLiveMovies.orEmpty()
    val isCuratorAdmin = isRootAdmin || (discoverSuccess?.isCuratorAdmin ?: false)

    LaunchedEffect(allRawLiveMovies) {
        if (allRawLiveMovies.isNotEmpty()) {
            val monitorStore = NewMovieMonitorStore(appContext)
            runCatching {
                val newReleases = monitorStore.syncAndDetectNewMovies(allRawLiveMovies)
                newReleases.forEach { movie ->
                    SilverScreenNotifications.showNewMoviePublishedNotification(appContext, movie)
                }
            }
        }
    }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val activeSession = activeStageState.session
    val isFullBleedScreen = currentRoute?.startsWith("movie_detail") == true ||
        currentRoute?.startsWith("movie_player") == true ||
        currentRoute?.startsWith("highlight_player") == true ||
        currentRoute == DetailRoutes.AUDIO_PLAYER ||
        currentRoute == DetailRoutes.MATCH_DETAIL ||
        currentRoute == DetailRoutes.CURATOR_STUDIO ||
        (activeSession != null && !roomMinimized)

    val hasEffectivePremiumAccess = entitlementState.hasPremiumAccess || adsUiState.hasActiveRewardedPass()
    val isAdFree = entitlementState is TrialEntitlementState.CuratorUnlimited ||
        entitlementState is TrialEntitlementState.ActiveSubscription ||
        entitlementState is TrialEntitlementState.ActiveTrial ||
        adsUiState.hasActiveRewardedPass()
    val isSubjectToAds = entitlementState !is TrialEntitlementState.Loading && !isAdFree
    val hostActivity = remember(context) { context.findActivity() }

    val navigateToTopDestination: (TopDestination) -> Unit = { dest ->
        val navigateNow = {
            runCatching {
                navController.navigate(dest.route) {
                    popUpTo(navController.graph.findStartDestination().id) {
                        saveState = true
                    }
                    launchSingleTop = true
                    restoreState = true
                }
            }
            Unit
        }
        if (currentRoute != null && currentRoute != dest.route && isSubjectToAds) {
            SilverScreenAdsManager.showInterstitialIfReady(
                activity = hostActivity,
                isKidsMode = adsUiState.isKidsMode,
                hasPaidSubscription = false,
                onProceed = navigateNow
            )
        } else {
            navigateNow()
        }
    }

    val navigateWithOptionalInterstitial: (String) -> Unit = { targetRoute ->
        SilverScreenAdsManager.showInterstitialIfReady(
            activity = hostActivity,
            isKidsMode = adsUiState.isKidsMode,
            hasPaidSubscription = !isSubjectToAds,
            onProceed = {
                runCatching {
                    navController.navigate(targetRoute) {
                        launchSingleTop = true
                    }
                }
            }
        )
    }

    val requirePremiumAccess: (String, PendingPremiumAction?, () -> Unit) -> Unit = { featureLabel, pendingAction, onGranted ->
        when {
            hasEffectivePremiumAccess -> onGranted()
            !isSignedIn || entitlementState is TrialEntitlementState.Guest -> {
                onRequestSignIn(
                    SignInPromptRequest(
                        headline = "Start Your 7-Day Free Trial",
                        subtitle = "Sign in with Google to activate your 7-day free trial for $featureLabel. Radio, Live News & Football Scores remain free anytime.",
                        pendingPremiumAction = pendingAction
                    )
                )
            }
            entitlementState is TrialEntitlementState.Loading -> {
                scope.launch {
                    snackbarHostState.showSnackbar("Checking your SilverScreen membership...")
                }
            }
            else -> {
                onShowTrialPaywall(featureLabel)
            }
        }
    }

    val promptDownloadSignIn: (PublishedMovie) -> Unit = { movie ->
        when {
            hasEffectivePremiumAccess -> {
                val msg = onStartDownload(movie)
                scope.launch { snackbarHostState.showSnackbar(msg) }
            }
            !isSignedIn || entitlementState is TrialEntitlementState.Guest -> {
                onRequestSignIn(
                    SignInPromptRequest(
                        headline = "Start 7-Day Trial to Download",
                        subtitle = "Sign in with Google to activate your 7-day free trial and download \"${movie.title}\" for offline viewing. Radio, News & Scores stay free anytime.",
                        pendingDownloadMovie = movie
                    )
                )
            }
            entitlementState is TrialEntitlementState.Loading -> {
                scope.launch {
                    snackbarHostState.showSnackbar("Checking your SilverScreen membership...")
                }
            }
            else -> {
                onShowTrialPaywall("Offline Download • ${movie.title}")
            }
        }
    }

    val promptFavoriteSignIn: (PublishedMovie, Boolean, () -> Unit) -> Unit = { movie, isCurrentlyFav, whenSignedIn ->
        if (!isSignedIn) {
            onRequestSignIn(
                SignInPromptRequest(
                    headline = "Sign in to Save Favorites",
                    subtitle = "Sign in with Google to save \"${movie.title}\" to your real-time Favorites list.",
                    pendingFavoriteMovie = movie to isCurrentlyFav
                )
            )
        } else {
            whenSignedIn()
        }
    }

    val promptRatingSignIn: (PublishedMovie, Int, () -> Unit) -> Unit = { movie, stars, whenSignedIn ->
        if (!isSignedIn) {
            onRequestSignIn(
                SignInPromptRequest(
                    headline = "Sign in to Rate Movies",
                    subtitle = "Sign in with Google to submit your $stars ★ rating for \"${movie.title}\".",
                    pendingRating = movie to stars
                )
            )
        } else {
            whenSignedIn()
        }
    }

    val promptAccountSignIn: () -> Unit = {
        onRequestSignIn(
            SignInPromptRequest(
                headline = "Sign in for Your 7-Day Trial",
                subtitle = "Sign in with Google to start your 7-day free trial for movies, offline downloads, and live football. Radio, Live News & Scores remain free anytime."
            )
        )
    }

    LaunchedEffect(pendingFreeHubTab) {
        val targetTab = pendingFreeHubTab ?: return@LaunchedEffect
        onConsumeFreeHubTab()
        pulseHubTab = targetTab
        navigateToTopDestination(TopDestination.NEWS)
    }

    LaunchedEffect(pendingDeepLinkRoute) {
        val route = pendingDeepLinkRoute
        if (!route.isNullOrBlank()) {
            onConsumeDeepLinkRoute()
            when {
                route.startsWith("football_hub") -> {
                    val uri = Uri.parse(route)
                    val leagueCode = uri.getQueryParameter("league").orEmpty()
                    val targetMatchId = uri.getQueryParameter("matchId").orEmpty()
                    pulseHubTab = PulseHubTab.FOOTBALL
                    if (leagueCode.isNotBlank() || targetMatchId.isNotBlank()) {
                        footballViewModel.selectLeagueByCode(leagueCode, targetMatchId)
                    } else {
                        footballViewModel.refresh()
                    }
                    navigateToTopDestination(TopDestination.NEWS)
                }
                route == DetailRoutes.CURATOR_STUDIO && !isSignedIn -> {
                    promptAccountSignIn()
                }
                else -> {
                    runCatching {
                        navController.navigate(route) {
                            launchSingleTop = true
                        }
                    }
                }
            }
        }
    }

    val handleWatchMovie: (PublishedMovie) -> Unit = { movie ->
        if (movie.id.isNotBlank()) {
            scope.launch(Dispatchers.IO) {
                movieStatsRepository.recordView(movie.id)
            }
        }
        if (RadioAudioManager.isAudioMediaUri(movie.streamUrl)) {
            RadioAudioManager.playOnlineAudioTrack(appContext, movie)
            runCatching {
                navController.navigate(DetailRoutes.AUDIO_PLAYER) {
                    launchSingleTop = true
                }
            }
        } else {
            val savedStartPos = watchProgressStore.getSavedPositionMs(movie.id, movie.streamUrl)
            val label = movie.title.ifBlank { "Cinema Streaming" }
            requirePremiumAccess(
                label,
                PendingPremiumAction.WatchMovie(movie, savedStartPos)
            ) {
                navigateWithOptionalInterstitial(
                    DetailRoutes.moviePlayer(movie, startPositionMs = savedStartPos)
                )
            }
        }
    }

    val handlePlayDownloadedMovie: (MovieDownloadState) -> Unit = { dl ->
        if (RadioAudioManager.isAudioMediaUri(dl.localUri ?: dl.streamUrl)) {
            RadioAudioManager.playDownloadedAudio(appContext, dl)
            runCatching {
                navController.navigate(DetailRoutes.AUDIO_PLAYER) {
                    launchSingleTop = true
                }
            }
        } else {
            val savedPos = watchProgressStore.getSavedPositionMs(dl.movieId, dl.localUri.orEmpty())
            val label = dl.title.ifBlank { "Offline Playback" }
            requirePremiumAccess(
                label,
                PendingPremiumAction.PlayOffline(dl, savedPos)
            ) {
                navigateWithOptionalInterstitial(
                    DetailRoutes.offlineMoviePlayer(dl, startPositionMs = savedPos)
                )
            }
        }
    }

    val handlePlayPickedVideo: (LocalVideoItem) -> Unit = { video ->
        navigateWithOptionalInterstitial(
            DetailRoutes.offlineVideoItemPlayer(video)
        )
    }

    val handleWatchLiveChannel: (LiveMatchChannel) -> Unit = { channel ->
        requirePremiumAccess(
            "Live Football Channels",
            PendingPremiumAction.WatchLiveChannel(channel)
        ) {
            navigateWithOptionalInterstitial(DetailRoutes.liveFootballPlayer(channel))
        }
    }

    val handleWatchHighlight: (FootballHighlight) -> Unit = { highlight ->
        requirePremiumAccess(
            "Football Match Highlights",
            PendingPremiumAction.WatchHighlight(highlight)
        ) {
            navigateWithOptionalInterstitial(DetailRoutes.highlightPlayer(highlight))
        }
    }

    // Live News TV stays 100% Free Forever (Option 3.1 Freemium)
    val handleWatchLiveBroadcast: (LiveNewsBroadcast) -> Unit = { broadcast ->
        navigateWithOptionalInterstitial(DetailRoutes.liveNewsPlayer(broadcast))
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            floatingActionButton = {
                if (!isFullBleedScreen) {
                    WhatsAppSupportWidget(
                        onClick = { WhatsAppSupportHelper.openSupportChat(context) },
                        onPublishInquiryClick = { WhatsAppSupportHelper.openPublishInquiryChat(context) }
                    )
                }
            },
            topBar = {
                if (!isFullBleedScreen) {
                    SilverScreenTopBar(
                        isSignedIn = isSignedIn,
                        userDisplayName = user?.displayName,
                        userEmail = user?.email,
                        userPhotoUrl = user?.photoUrl?.toString(),
                        isCuratorAdmin = isCuratorAdmin,
                        entitlementState = entitlementState,
                        onOpenStudioClick = {
                            if (isSignedIn) {
                                runCatching {
                                    navController.navigate(DetailRoutes.CURATOR_STUDIO) {
                                        launchSingleTop = true
                                    }
                                }
                            } else {
                                promptAccountSignIn()
                            }
                        },
                        onOpenMembershipDetails = { onShowTrialPaywall("") },
                        onOpenAppSettings = { showAppSettingsDialog = true },
                        onOpenParentalControls = { showParentalDialog = true },
                        onOpenCast = { showCastDialog = true },
                        onSignInClick = promptAccountSignIn,
                        onSignOutClick = {
                            signOut(
                                credentialManager = credentialManager,
                                scope = scope
                            )
                        }
                    )
                }
            },
            bottomBar = {
                if (!isFullBleedScreen) {
                    Column {
                        if (radioPlaybackState.activeStation != null) {
                            RadioMiniPlayerBar(
                                playbackState = radioPlaybackState,
                                onOpenRadioTab = {
                                    pulseHubTab = PulseHubTab.RADIO
                                    navigateToTopDestination(TopDestination.NEWS)
                                },
                                onTogglePlayPause = { RadioAudioManager.togglePlayPause() },
                                onStop = { RadioAudioManager.stop() }
                            )
                        } else if (radioPlaybackState.activeLocalAudio != null) {
                            LocalAudioMiniPlayerBar(
                                playbackState = radioPlaybackState,
                                onOpenAudioPlayer = {
                                    runCatching {
                                        navController.navigate(DetailRoutes.AUDIO_PLAYER) {
                                            launchSingleTop = true
                                        }
                                    }
                                },
                                onTogglePlayPause = { RadioAudioManager.togglePlayPause() },
                                onNext = { RadioAudioManager.playNextLocalAudio(appContext) },
                                onStop = { RadioAudioManager.stop() }
                            )
                        } else if (activeSession != null && roomMinimized) {
                            LiveSessionMiniBar(
                                session = activeSession,
                                isMuted = activeStageState.isMuted,
                                canBroadcast = activeStageState.canBroadcastOnStage,
                                onReturnToStage = { liveSessionViewModel.restoreMinimizedRoom {} },
                                onToggleMute = liveSessionViewModel::toggleMute,
                                onLeaveStage = { liveSessionViewModel.leaveOrDismissStage(endForEveryone = false) }
                            )
                        }
                        UnityBannerAdBar(
                            visible = isSubjectToAds,
                            onOpenPassOptions = { onShowTrialPaywall("Ad-Free 2h Pass") }
                        )
                        if (!useNavRail) {
                            SilverScreenBottomBar(
                                currentRoute = currentRoute,
                                onNavigate = navigateToTopDestination
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            if (showParentalDialog) {
                ParentalControlSettingsDialog(onDismiss = { showParentalDialog = false })
            }
            if (showAppSettingsDialog) {
                AppSettingsDialog(
                    autoDataSaverOnMobileData = autoDataSaverOnMobileData,
                    downloadScheduleMode = downloadScheduleMode,
                    autoMatchAlertsEnabled = shellFootballUiState.autoMatchAlertsEnabled,
                    offlineDownloadsBytes = offlineStorageBytes,
                    onToggleAutoDataSaver = { enabled ->
                        dataSaverStore.setAutoDataSaverOnMobileData(enabled)
                        scope.launch {
                            snackbarHostState.showSnackbar(
                                if (enabled) "Mobile Data Saver enabled (360p start on cellular)"
                                else "Mobile Data Saver turned off"
                            )
                        }
                    },
                    onSelectDownloadScheduleMode = { mode ->
                        dataSaverStore.setDownloadScheduleMode(mode)
                        if (mode != DownloadScheduleMode.NIGHT_BUNDLE_OR_WIFI) {
                            onProcessNightDownloads()
                        }
                        scope.launch {
                            snackbarHostState.showSnackbar("Download mode: ${mode.shortLabel}")
                        }
                    },
                    onToggleAutoMatchAlerts = { footballViewModel.toggleAutoMatchAlerts() },
                    onOpenFootballRadar = {
                        showAppSettingsDialog = false
                        pulseHubTab = PulseHubTab.FOOTBALL
                        navigateToTopDestination(TopDestination.NEWS)
                    },
                    onOpenParentalControls = {
                        showAppSettingsDialog = false
                        showParentalDialog = true
                    },
                    onOpenDownloadsLibrary = {
                        showAppSettingsDialog = false
                        navigateToTopDestination(TopDestination.FAVORITES)
                    },
                    onCacheCleared = { freedBytes ->
                        val sizeText = if (freedBytes > 0L) formatByteCount(freedBytes) else "0 B"
                        scope.launch {
                            snackbarHostState.showSnackbar("Cleared $sizeText of app cache.")
                        }
                    },
                    onDismiss = { showAppSettingsDialog = false }
                )
            }
            if (showCastDialog) {
                CastDeviceDialog(
                    mediaTitle = ActivePlaybackBridge.title.ifBlank { "SilverScreen Live" },
                    onDismiss = { showCastDialog = false }
                )
            }
            if (showStartLiveSheet) {
                StartLiveSessionSheet(
                    initialFormat = startLiveInitialFormat,
                    isSubmitting = isCreatingLiveSession,
                    submitError = createLiveError,
                    onClearError = liveSessionViewModel::clearCreateSessionError,
                    onDismiss = {
                        liveSessionViewModel.clearCreateSessionError()
                        showStartLiveSheet = false
                    },
                    onCreateSession = { title, desc, format, quality, streamUrl, chapters, isPublic, cameraOn, scheduled ->
                        liveSessionViewModel.startAndEnterLiveSession(
                            title = title,
                            description = desc,
                            format = format,
                            qualityPreset = quality,
                            streamUrl = streamUrl,
                            agendaItems = chapters,
                            isPublic = isPublic,
                            enableCameraOnStart = cameraOn,
                            startScheduled = scheduled,
                            onEnteredRoom = {
                                showStartLiveSheet = false
                            }
                        )
                    }
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (!isFullBleedScreen && useNavRail) {
                    SilverScreenNavRail(
                        currentRoute = currentRoute,
                        onNavigate = navigateToTopDestination,
                        modifier = Modifier.fillMaxHeight()
                    )
                    VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }

                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    if (activeSession != null && !roomMinimized) {
                        LiveSessionRoomScreen(
                            stageState = activeStageState,
                            onMinimize = liveSessionViewModel::minimizeRoom,
                            onLeaveOrEnd = liveSessionViewModel::leaveOrDismissStage,
                            onToggleMute = liveSessionViewModel::toggleMute,
                            onSyncMicMonitor = liveSessionViewModel::syncMicMonitor,
                            onSetCameraEnabled = liveSessionViewModel::setCameraEnabled,
                            onBindCameraPreview = liveSessionViewModel::bindCameraPreview,
                            onUnbindCamera = liveSessionViewModel.mediaEngine::unbindStudioCamera,
                            onFlipCamera = liveSessionViewModel::flipCamera,
                            onToggleTorch = liveSessionViewModel::toggleTorch,
                            onToggleHdRecording = liveSessionViewModel::toggleHdRecording,
                            onSelectZoom = liveSessionViewModel::setBoothZoom,
                            onSelectCaptureMode = liveSessionViewModel::selectCaptureMode,
                            onToggleRaiseHand = liveSessionViewModel::toggleRaiseHand,
                            onPromoteToCoHost = liveSessionViewModel::promoteToCoHost,
                            onMoveToAudience = liveSessionViewModel::moveToAudience,
                            onToggleMuteParticipant = liveSessionViewModel::toggleMuteParticipantByHost,
                            onSelectAgendaChapter = liveSessionViewModel::selectAgendaChapter,
                            onGoLiveFromScheduled = liveSessionViewModel::goLiveFromScheduled,
                            onSendLoungeMessage = liveSessionViewModel::sendLoungeMessage,
                            onCheerLoungeMessage = liveSessionViewModel::cheerLoungeMessage,
                            onUploadTakeAsReplay = liveSessionViewModel::publishTakeAsCloudReplay,
                            onPlayLocalTake = { take ->
                                if (RadioAudioManager.isAudioMediaUri(take.contentUri)) {
                                    RadioAudioManager.playOrToggleLocalAudio(
                                        appContext,
                                        com.example.model.LocalAudioItem(
                                            id = "take_${take.id}",
                                            title = take.title,
                                            artist = "Studio Take",
                                            contentUri = take.contentUri,
                                            durationMs = take.durationMs,
                                            sizeBytes = take.sizeBytes,
                                            createdAtMs = take.createdAtMs,
                                            sourceLabel = "Studio Audio"
                                        )
                                    )
                                    navController.navigate(DetailRoutes.AUDIO_PLAYER) {
                                        launchSingleTop = true
                                    }
                                } else {
                                    val dlState = MovieDownloadState(
                                        movieId = take.id,
                                        title = take.title,
                                        localUri = take.contentUri,
                                        phase = DownloadPhase.COMPLETED
                                    )
                                    navigateWithOptionalInterstitial(DetailRoutes.offlineMoviePlayer(dlState))
                                }
                            },
                            onPromptSignIn = promptAccountSignIn,
                            onSelectBoothFilter = liveSessionViewModel::selectBoothFilter,
                            onFilterIntensityChange = liveSessionViewModel::setBoothFilterIntensity,
                            onSelectEmojiLens = liveSessionViewModel::selectBoothEmojiLens,
                            onTriggerEmojiBurst = { emoji -> liveSessionViewModel.triggerEmojiBurst(emoji) },
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        NavHost(
                            navController = navController,
                            startDestination = TopDestination.DISCOVER.route,
                            modifier = Modifier
                                .fillMaxSize()
                                .let { mod ->
                                    if (currentRoute?.startsWith("movie_player") == true) mod
                                    else mod.widthIn(max = 1140.dp)
                                }
                        ) {
                        composable(TopDestination.DISCOVER.route) {
                            val docsRepo = remember { DocumentariesRepository.shared }
                            val docsUiState by docsRepo.state.collectAsStateWithLifecycle()
                            val docsScope = rememberCoroutineScope()
                            LaunchedEffect(discoverTabMode) {
                                if (discoverTabMode == DiscoverTabMode.DOCUMENTARIES) {
                                    docsRepo.ensureLoaded(forceRefresh = false)
                                }
                            }
                            DiscoverScreen(
                                uiState = discoverUiState,
                                downloads = downloads,
                                continueWatching = continueWatching,
                                onResumeWatching = { entry ->
                                    val resolvedMovie = allRawLiveMovies.firstOrNull { movie ->
                                        (entry.movieId.isNotBlank() && movie.id == entry.movieId) ||
                                            movie.streamUrl == entry.streamUrl
                                    } ?: entry.toPublishedMovie()
                                    if (resolvedMovie.id.isNotBlank()) {
                                        scope.launch(Dispatchers.IO) {
                                            movieStatsRepository.recordView(resolvedMovie.id)
                                        }
                                    }
                                    requirePremiumAccess(
                                        resolvedMovie.title.ifBlank { "Continue Watching" },
                                        PendingPremiumAction.WatchMovie(resolvedMovie, entry.positionMs)
                                    ) {
                                        navigateWithOptionalInterstitial(
                                            DetailRoutes.moviePlayer(
                                                movie = resolvedMovie,
                                                startPositionMs = entry.positionMs
                                            )
                                        )
                                    }
                                },
                                onRemoveContinueWatching = { entry ->
                                    watchProgressStore.removeProgress(entry.key)
                                },
                                availableAppUpdate = availableAppUpdate,
                                onTriggerAppUpdate = { info ->
                                    val raw = info.updateUrl.trim()
                                    val safeUrl = when {
                                        raw.startsWith("https://", ignoreCase = true) -> raw
                                        raw.startsWith("http://", ignoreCase = true) -> "https://" + raw.substring(7)
                                        else -> "https://$raw"
                                    }
                                    runCatching {
                                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(safeUrl)).apply {
                                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        }
                                        context.startActivity(intent)
                                    }.onFailure {
                                        scope.launch {
                                            snackbarHostState.showSnackbar("Unable to open update link. Please check your browser.")
                                        }
                                    }
                                },
                                onOpenMovieDetail = { movie ->
                                    navigateWithOptionalInterstitial(DetailRoutes.movieDetail(movie))
                                },
                                onWatchMovie = handleWatchMovie,
                                onDownloadMovie = promptDownloadSignIn,
                                onPlayDownloadedMovie = handlePlayDownloadedMovie,
                                onToggleFavorite = { movie, isCurrentlyFav ->
                                    promptFavoriteSignIn(movie, isCurrentlyFav) {
                                        discoverViewModel.toggleFavorite(movie, isCurrentlyFav)
                                    }
                                },
                                onOpenCuratorStudio = {
                                    if (isSignedIn) {
                                        runCatching {
                                            navController.navigate(DetailRoutes.CURATOR_STUDIO) {
                                                launchSingleTop = true
                                            }
                                        }
                                    } else {
                                        promptAccountSignIn()
                                    }
                                },
                                onSelectQuickGenre = { gid -> discoverViewModel.selectQuickGenre(gid) },
                                onOpenVjNarrator = { vjName ->
                                    vjHubViewModel.selectVj(vjName)
                                    navigateToTopDestination(TopDestination.VJS)
                                },
                                onOpenNews = {
                                    pulseHubTab = PulseHubTab.HEADLINES
                                    navigateToTopDestination(TopDestination.NEWS)
                                },
                                onOpenFootballHub = {
                                    pulseHubTab = PulseHubTab.FOOTBALL
                                    navigateToTopDestination(TopDestination.NEWS)
                                },
                                onOpenRadioHub = {
                                    pulseHubTab = PulseHubTab.RADIO
                                    navigateToTopDestination(TopDestination.NEWS)
                                },
                                entitlementState = entitlementState,
                                onOpenMembershipDetails = { onShowTrialPaywall("") },
                                selectedMode = discoverTabMode,
                                onSelectMode = { mode -> discoverTabMode = mode },
                                liveBroadcastChannels = shellFootballUiState.liveChannels,
                                isCuratorAdmin = isCuratorAdmin,
                                onWatchLiveBroadcastChannel = handleWatchLiveChannel,
                                onRefreshLiveBroadcasts = footballViewModel::refresh,
                                documentariesUiState = docsUiState,
                                onWatchDocumentary = handleWatchLiveBroadcast,
                                onRefreshDocumentaries = {
                                    docsScope.launch {
                                        docsRepo.ensureLoaded(forceRefresh = true)
                                    }
                                },
                                onRetry = discoverViewModel::retry
                            )
                        }

                        composable(TopDestination.KIDS.route) {
                            val kidsRepo = remember { KidsCartoonChannelRepository.shared }
                            val kidsUiState by kidsRepo.state.collectAsStateWithLifecycle()
                            val kidsScope = rememberCoroutineScope()

                            LaunchedEffect(Unit) {
                                kidsRepo.ensureLoaded(forceRefresh = false)
                            }

                            KidsCartoonsScreen(
                                uiState = kidsUiState,
                                onWatchChannel = { channel ->
                                    handleWatchLiveBroadcast(channel)
                                },
                                onRefresh = {
                                    kidsScope.launch {
                                        kidsRepo.ensureLoaded(forceRefresh = true)
                                    }
                                }
                            )
                        }

                        composable(TopDestination.NEWS.route) {
                            val newsUiState by newsViewModel.uiState.collectAsStateWithLifecycle()
                            val footballUiState by footballViewModel.uiState.collectAsStateWithLifecycle()
                            val radioUiState by radioViewModel.uiState.collectAsStateWithLifecycle()
                            val audioDramaRepo = remember { AudioDramaRepository.shared }
                            val audioDramasUiState by audioDramaRepo.state.collectAsStateWithLifecycle()
                            val dramasScope = rememberCoroutineScope()
                            var dramaSearchJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }

                            LaunchedEffect(pulseHubTab) {
                                when (pulseHubTab) {
                                    PulseHubTab.HEADLINES -> newsViewModel.ensureLoaded()
                                    PulseHubTab.FOOTBALL -> footballViewModel.ensureLoaded()
                                    PulseHubTab.RADIO -> radioViewModel.ensureLoaded()
                                    PulseHubTab.DRAMAS -> audioDramaRepo.ensureLoaded()
                                }
                            }

                            PulseHubScreen(
                                selectedTab = pulseHubTab,
                                onSelectTab = { pulseHubTab = it },
                                newsUiState = newsUiState,
                                onSelectNewsCategory = newsViewModel::selectCategory,
                                onNewsSearchQueryChange = newsViewModel::onSearchQueryChange,
                                onRefreshNews = { newsViewModel.refresh(force = true) },
                                onToggleExpandArticle = newsViewModel::toggleArticleExpanded,
                                onWatchLiveBroadcast = handleWatchLiveBroadcast,
                                footballUiState = footballUiState,
                                isCuratorAdmin = isCuratorAdmin,
                                onSelectLeague = footballViewModel::selectLeague,
                                onSelectFootballSubTab = footballViewModel::selectSubTab,
                                onSelectHighlightFilter = footballViewModel::selectHighlightFilter,
                                onRefreshHighlights = footballViewModel::refreshHighlights,
                                onRefreshFootball = footballViewModel::refresh,
                                onWatchLiveChannel = handleWatchLiveChannel,
                                onToggleAutoMatchAlerts = footballViewModel::toggleAutoMatchAlerts,
                                onToggleAutoAlertLeague = footballViewModel::toggleAutoAlertLeague,
                                onEnableAllTopLeagues = footballViewModel::enableAllTopLeagueAlerts,
                                onSetGoalSoundEnabled = footballViewModel::setGoalSoundEnabled,
                                onSetGoalVibrationEnabled = footballViewModel::setGoalVibrationEnabled,
                                onSetInAppGoalPopupEnabled = footballViewModel::setInAppGoalPopupEnabled,
                                onSendTestGoalAlert = footballViewModel::sendTestGoalAlert,
                                onRefreshBatteryStatus = footballViewModel::refreshBatteryOptimizationStatus,
                                onToggleMatchReminder = footballViewModel::toggleMatchReminder,
                                onSelectMatch = { match ->
                                    footballViewModel.openMatchDetail(match)
                                    navigateWithOptionalInterstitial(DetailRoutes.MATCH_DETAIL)
                                },
                                onWatchHighlight = handleWatchHighlight,
                                onOpenManageChannels = {
                                    if (isSignedIn) {
                                        runCatching {
                                            navController.navigate(DetailRoutes.CURATOR_STUDIO) {
                                                launchSingleTop = true
                                            }
                                        }
                                    } else {
                                        promptAccountSignIn()
                                    }
                                },
                                radioUiState = radioUiState,
                                radioPlaybackState = radioPlaybackState,
                                onSelectRadioCategory = radioViewModel::selectCategory,
                                onRadioSearchQueryChange = radioViewModel::onSearchQueryChange,
                                onRefreshRadio = { radioViewModel.refresh(forceRefresh = true) },
                                onPlayOrToggleRadio = { station ->
                                    val isStartingNew = radioPlaybackState.activeStation?.id != station.id
                                    if (isStartingNew && isSubjectToAds) {
                                        SilverScreenAdsManager.showInterstitialIfReady(
                                            activity = hostActivity,
                                            isKidsMode = adsUiState.isKidsMode,
                                            hasPaidSubscription = false,
                                            onProceed = { RadioAudioManager.playOrToggle(appContext, station) }
                                        )
                                    } else {
                                        RadioAudioManager.playOrToggle(appContext, station)
                                    }
                                },
                                onToggleRadioMute = { RadioAudioManager.toggleMute() },
                                audioDramasUiState = audioDramasUiState,
                                onSelectDramaCategory = { category ->
                                    dramasScope.launch { audioDramaRepo.ensureLoaded(category = category) }
                                },
                                onDramaSearchQueryChange = { query ->
                                    dramaSearchJob?.cancel()
                                    dramaSearchJob = dramasScope.launch {
                                        if (query.trim().isNotEmpty()) {
                                            kotlinx.coroutines.delay(300L)
                                        }
                                        audioDramaRepo.searchShows(query)
                                    }
                                },
                                onRefreshDramas = {
                                    dramasScope.launch { audioDramaRepo.ensureLoaded(forceRefresh = true) }
                                },
                                onOpenDramaShow = { show ->
                                    dramasScope.launch { audioDramaRepo.openShow(show) }
                                },
                                onCloseDramaShow = { audioDramaRepo.closeShow() },
                                onPlayDramaEpisode = { ep, allEps ->
                                    val queue = allEps.map { it.toLocalAudioItem() }
                                    RadioAudioManager.playOrToggleLocalAudio(appContext, ep.toLocalAudioItem(), queue)
                                }
                            )
                        }

                        composable(TopDestination.VJS.route) {
                            val vjUiState by vjHubViewModel.uiState.collectAsStateWithLifecycle()
                            VjHubScreen(
                                uiState = vjUiState,
                                downloads = downloads,
                                onSelectVj = vjHubViewModel::selectVj,
                                onOpenMovieDetail = { movie ->
                                    navigateWithOptionalInterstitial(DetailRoutes.movieDetail(movie))
                                },
                                onWatchMovie = handleWatchMovie,
                                onDownloadMovie = promptDownloadSignIn,
                                onPlayDownloadedMovie = handlePlayDownloadedMovie,
                                onToggleFavorite = { movie, isCurrentlyFav ->
                                    promptFavoriteSignIn(movie, isCurrentlyFav) {
                                        vjHubViewModel.toggleFavorite(movie, isCurrentlyFav)
                                    }
                                },
                                onRetry = vjHubViewModel::retry
                            )
                        }

                        composable(TopDestination.FAVORITES.route) {
                            val favUiState by favoritesViewModel.uiState.collectAsStateWithLifecycle()
                            FavoritesScreen(
                                uiState = favUiState,
                                isSignedIn = isSignedIn,
                                downloads = downloads,
                                autoDataSaverOnMobileData = autoDataSaverOnMobileData,
                                downloadScheduleMode = downloadScheduleMode,
                                openAudioPlayerToken = openAudioPlayerToken,
                                onConsumeOpenAudioPlayer = { openAudioPlayerToken = 0 },
                                onOpenFullAudioPlayer = {
                                    runCatching {
                                        navController.navigate(DetailRoutes.AUDIO_PLAYER) {
                                            launchSingleTop = true
                                        }
                                    }
                                },
                                onToggleAutoDataSaver = { enabled ->
                                    dataSaverStore.setAutoDataSaverOnMobileData(enabled)
                                    scope.launch {
                                        snackbarHostState.showSnackbar(
                                            if (enabled) "Mobile Data Saver enabled (360p start on cellular)"
                                             else "Mobile Data Saver turned off"
                                        )
                                    }
                                },
                                onSelectDownloadScheduleMode = { mode ->
                                    dataSaverStore.setDownloadScheduleMode(mode)
                                    if (mode != DownloadScheduleMode.NIGHT_BUNDLE_OR_WIFI) {
                                        onProcessNightDownloads()
                                    }
                                    scope.launch {
                                        snackbarHostState.showSnackbar("Download mode: ${mode.shortLabel}")
                                    }
                                },
                                onDownloadNowOverride = onDownloadNowOverride,
                                onPauseDownload = onPauseDownload,
                                onRetryDownload = onRetryDownload,
                                onClearCompletedDownloads = onClearCompletedDownloads,
                                offlineStorageBytes = offlineStorageBytes,
                                onSignInClick = promptAccountSignIn,
                                onOpenMovieDetail = { movie ->
                                    navigateWithOptionalInterstitial(DetailRoutes.movieDetail(movie))
                                },
                                onWatchMovie = handleWatchMovie,
                                onDownloadMovie = promptDownloadSignIn,
                                onPlayDownloadedMovie = handlePlayDownloadedMovie,
                                onPlayPickedVideo = handlePlayPickedVideo,
                                onRemoveDownload = onRemoveDownload,
                                onRemoveFavorite = favoritesViewModel::removeFavorite,
                                onExploreClick = {
                                    navigateToTopDestination(TopDestination.DISCOVER)
                                }
                            )
                        }

                        composable(DetailRoutes.AUDIO_PLAYER) {
                            AudioPlayerScreen(
                                onBack = {
                                    if (navController.previousBackStackEntry != null) {
                                        navController.popBackStack()
                                    }
                                }
                            )
                        }

                        composable(
                            route = DetailRoutes.MOVIE_DETAIL,
                            arguments = listOf(
                                navArgument("movieId") { type = NavType.IntType },
                                navArgument("publishedId") {
                                    type = NavType.StringType
                                    defaultValue = ""
                                }
                            )
                        ) { entry ->
                            val movieId = entry.arguments?.getInt("movieId") ?: 0
                            val publishedId = entry.arguments?.getString("publishedId").orEmpty()
                            val detailViewModel: MovieDetailViewModel = viewModel(
                                key = "detail_${shellKey}_${movieId}_$publishedId",
                                factory = viewModelFactory {
                                    initializer {
                                        MovieDetailViewModel(
                                            publishedDocId = publishedId,
                                            fallbackNumericId = movieId,
                                            publishedMovieRepository = publishedMovieRepository,
                                            movieRatingsRepository = movieRatingsRepository,
                                            favoritesRepository = favoritesRepository,
                                            currentUserId = uid,
                                            watchPartyRepository = watchPartyRepository,
                                            movieStatsRepository = movieStatsRepository
                                        )
                                    }
                                }
                            )
                            LaunchedEffect(detailViewModel) {
                                detailViewModel.events.collect { msg -> snackbarHostState.showSnackbar(msg) }
                            }
                            val detailUiState by detailViewModel.uiState.collectAsStateWithLifecycle()
                            MovieDetailScreen(
                                uiState = detailUiState,
                                downloads = downloads,
                                downloadScheduleMode = downloadScheduleMode,
                                isSignedIn = isSignedIn,
                                currentUserName = user?.displayName.orEmpty(),
                                onBack = { navController.popBackStack() },
                                onWatchMovie = handleWatchMovie,
                                onDownloadMovie = promptDownloadSignIn,
                                onPlayDownloadedMovie = handlePlayDownloadedMovie,
                                onRemoveDownload = onRemoveDownload,
                                onOpenMovieDetail = { related ->
                                    navigateWithOptionalInterstitial(DetailRoutes.movieDetail(related))
                                },
                                onToggleFavorite = { movie, isCurrentlyFav ->
                                    promptFavoriteSignIn(movie, isCurrentlyFav) {
                                        detailViewModel.toggleFavorite(movie, isCurrentlyFav)
                                    }
                                },
                                onRateMovie = { movie, stars ->
                                    promptRatingSignIn(movie, stars) {
                                        detailViewModel.submitRating(movie.id, movie.title, stars)
                                    }
                                },
                                onRemoveRating = { movie ->
                                    if (isSignedIn) {
                                        detailViewModel.removeRating(movie.id, movie.title)
                                    } else {
                                        promptAccountSignIn()
                                    }
                                },
                                onSendWatchPartyMessage = { msgText, reaction ->
                                    if (isSignedIn) {
                                        detailViewModel.postWatchPartyMessage(
                                            senderName = user?.displayName.orEmpty(),
                                            text = msgText,
                                            reaction = reaction
                                        )
                                    } else {
                                        promptAccountSignIn()
                                    }
                                },
                                onCheerWatchPartyMessage = { msgId ->
                                    if (isSignedIn) {
                                        detailViewModel.cheerWatchPartyMessage(msgId)
                                    } else {
                                        promptAccountSignIn()
                                    }
                                },
                                onPromptSignIn = promptAccountSignIn,
                                onRetry = { navController.popBackStack() }
                            )
                        }

                        composable(DetailRoutes.CURATOR_STUDIO) {
                            val studioViewModel: CuratorStudioViewModel = viewModel(
                                key = "studio_$shellKey",
                                factory = viewModelFactory {
                                    initializer {
                                        CuratorStudioViewModel(
                                            appContext = appContext,
                                            publishedMovieRepository = publishedMovieRepository,
                                            liveMatchChannelRepository = liveMatchChannelRepository,
                                            appUpdateRepository = appUpdateRepository,
                                            publisherId = uid,
                                            movieStatsRepository = movieStatsRepository
                                        )
                                    }
                                }
                            )
                            LaunchedEffect(studioViewModel) {
                                studioViewModel.events.collect { msg -> snackbarHostState.showSnackbar(msg) }
                            }
                            val studioUiState by studioViewModel.uiState.collectAsStateWithLifecycle()
                            CuratorStudioScreen(
                                uiState = studioUiState,
                                onBack = { navController.popBackStack() },
                                onSaveAndTestR2Config = studioViewModel::saveAndTestR2Config,
                                onDisconnectR2 = studioViewModel::disconnectR2,
                                onRefreshR2Bucket = studioViewModel::refreshR2Bucket,
                                onUploadMediaToR2 = studioViewModel::uploadFileToR2,
                                onCancelR2Upload = studioViewModel::cancelR2Upload,
                                onResetR2UploadState = studioViewModel::resetR2UploadState,
                                onDismissPendingDraft = studioViewModel::dismissPendingVideoDraft,
                                onVerifyStreamUrl = studioViewModel::verifyStreamUrl,
                                onResetStreamCheck = studioViewModel::resetStreamCheck,
                                onDismissPublishing = studioViewModel::dismissPublishingState,
                                onSaveMovie = studioViewModel::saveMovie,
                                onTogglePublished = studioViewModel::togglePublished,
                                onDeleteMovie = studioViewModel::deleteMovie,
                                onTestPlay = { movie ->
                                    runCatching {
                                        navController.navigate(DetailRoutes.moviePlayer(movie)) {
                                            launchSingleTop = true
                                        }
                                    }
                                },
                                onPublishAppUpdate = studioViewModel::publishAppUpdate,
                                onSaveLiveChannel = studioViewModel::saveLiveMatchChannel,
                                onToggleLiveChannelActive = studioViewModel::toggleLiveChannelActive,
                                onDeleteLiveChannel = studioViewModel::deleteLiveChannel,
                                onTestPlayLiveChannel = { channel ->
                                    runCatching {
                                        navController.navigate(DetailRoutes.liveFootballPlayer(channel)) {
                                            launchSingleTop = true
                                        }
                                    }
                                }
                            )
                        }

                        composable(
                            route = DetailRoutes.MOVIE_PLAYER,
                            arguments = listOf(
                                navArgument("mode") {
                                    type = NavType.StringType
                                    defaultValue = PlayerMode.CINEMA.routeValue
                                },
                                navArgument("title") {
                                    type = NavType.StringType
                                    defaultValue = ""
                                },
                                navArgument("subtitle") {
                                    type = NavType.StringType
                                    defaultValue = ""
                                },
                                navArgument("streamUrl") {
                                    type = NavType.StringType
                                    defaultValue = ""
                                },
                                navArgument("overview") {
                                    type = NavType.StringType
                                    defaultValue = ""
                                },
                                navArgument("competition") {
                                    type = NavType.StringType
                                    defaultValue = ""
                                },
                                navArgument("qualityLabel") {
                                    type = NavType.StringType
                                    defaultValue = ""
                                },
                                navArgument("channelId") {
                                    type = NavType.StringType
                                    defaultValue = ""
                                },
                                navArgument("movieId") {
                                    type = NavType.StringType
                                    defaultValue = ""
                                },
                                navArgument("posterUrl") {
                                    type = NavType.StringType
                                    defaultValue = ""
                                },
                                navArgument("startPosMs") {
                                    type = NavType.LongType
                                    defaultValue = 0L
                                }
                            )
                        ) { entry ->
                            val mode = PlayerMode.fromRoute(
                                entry.arguments?.getString("mode").orEmpty()
                            )
                            val title = entry.arguments?.getString("title").orEmpty()
                            val subtitle = entry.arguments?.getString("subtitle").orEmpty()
                            val streamUrl = entry.arguments?.getString("streamUrl").orEmpty()
                            val overview = entry.arguments?.getString("overview").orEmpty()
                            val competition = entry.arguments?.getString("competition").orEmpty()
                            val qualityLabel = entry.arguments?.getString("qualityLabel").orEmpty()
                            val channelId = entry.arguments?.getString("channelId").orEmpty()
                            val movieId = entry.arguments?.getString("movieId").orEmpty()
                            val posterUrl = entry.arguments?.getString("posterUrl").orEmpty()
                            val routeStartPosMs = entry.arguments?.getLong("startPosMs") ?: 0L

                            val effectiveStartPosMs = remember(movieId, streamUrl, routeStartPosMs) {
                                if (routeStartPosMs > 0L) routeStartPosMs
                                else watchProgressStore.getSavedPositionMs(movieId, streamUrl)
                            }
                            val currentMovie = remember(allRawLiveMovies, movieId, streamUrl) {
                                allRawLiveMovies.firstOrNull { movie ->
                                    (movieId.isNotBlank() && movie.id == movieId) ||
                                        (streamUrl.isNotBlank() && movie.streamUrl == streamUrl)
                                }
                            }
                            val nextEpisode = remember(allRawLiveMovies, movieId, streamUrl, title, mode) {
                                if (mode == PlayerMode.CINEMA || mode == PlayerMode.ORIGINAL) {
                                    WatchProgressRules.resolveNextEpisode(
                                        allLiveMovies = allRawLiveMovies,
                                        currentMovieId = movieId,
                                        currentStreamUrl = streamUrl,
                                        currentTitle = title
                                    )
                                } else {
                                    null
                                }
                            }

                            val footballUiState by footballViewModel.uiState.collectAsStateWithLifecycle()
                            val newsUiState by newsViewModel.uiState.collectAsStateWithLifecycle()
                            val kidsUiState by KidsCartoonChannelRepository.shared.state.collectAsStateWithLifecycle()
                            val docsUiState by DocumentariesRepository.shared.state.collectAsStateWithLifecycle()
                            val isKidsCartoonChannel = channelId.startsWith("kids_") ||
                                channelId == KidsCartoonChannelRepository.AKILI_KIDS_ID
                            val isDocChannel = channelId.startsWith("doc_")
                            LaunchedEffect(mode, isKidsCartoonChannel, isDocChannel, entitlementState, adsUiState.rewardedUnlockUntilMs) {
                                RadioAudioManager.stop()
                                if (mode == PlayerMode.LIVE_FOOTBALL) footballViewModel.ensureLoaded()
                                if (mode == PlayerMode.LIVE_NEWS) {
                                    when {
                                        isKidsCartoonChannel -> KidsCartoonChannelRepository.shared.ensureLoaded()
                                        isDocChannel -> DocumentariesRepository.shared.ensureLoaded()
                                        else -> newsViewModel.ensureLoaded()
                                    }
                                }
                                if (mode != PlayerMode.LIVE_NEWS &&
                                    !hasEffectivePremiumAccess &&
                                    entitlementState !is TrialEntitlementState.Loading
                                ) {
                                    if (navController.previousBackStackEntry != null) {
                                        navController.popBackStack()
                                    }
                                    if (!isSignedIn || entitlementState is TrialEntitlementState.Guest) {
                                        promptAccountSignIn()
                                    } else {
                                        onShowTrialPaywall(title.ifBlank { "Premium Playback" })
                                    }
                                }
                            }

                            MoviePlayerScreen(
                                mode = mode,
                                movieId = movieId,
                                title = title,
                                subtitle = subtitle,
                                streamUrl = streamUrl,
                                overview = overview,
                                competition = competition,
                                qualityLabel = qualityLabel,
                                channelId = channelId,
                                runtimeMinutes = currentMovie?.runtimeMinutes ?: 0L,
                                startPositionMs = effectiveStartPosMs,
                                nextEpisode = nextEpisode,
                                currentUserId = uid,
                                currentUserDisplayName = user?.displayName.orEmpty(),
                                isCuratorAdmin = isCuratorAdmin,
                                isSignedIn = isSignedIn,
                                onRequestSignIn = promptAccountSignIn,
                                onSaveWatchProgress = { posMs, durMs ->
                                    if (mode == PlayerMode.CINEMA || mode == PlayerMode.ORIGINAL) {
                                        watchProgressStore.saveProgress(
                                            WatchProgressEntry(
                                                key = WatchProgressRules.stableKey(movieId, streamUrl),
                                                movieId = movieId,
                                                title = title,
                                                subtitle = subtitle,
                                                posterUrl = currentMovie?.posterUrl?.ifBlank { posterUrl } ?: posterUrl,
                                                streamUrl = streamUrl,
                                                overview = overview,
                                                vjName = currentMovie?.vjName.orEmpty(),
                                                isOriginal = mode == PlayerMode.ORIGINAL,
                                                isSeries = currentMovie?.isSeries == true,
                                                seasonNumber = currentMovie?.seasonNumber ?: 1,
                                                episodeNumber = currentMovie?.episodeNumber ?: 1,
                                                episodeTitle = currentMovie?.episodeTitle.orEmpty(),
                                                positionMs = posMs,
                                                durationMs = durMs,
                                                updatedAtMs = System.currentTimeMillis()
                                            )
                                        )
                                    }
                                },
                                onPlayNextEpisode = { nextEp ->
                                    val nextStartPos = watchProgressStore.getSavedPositionMs(nextEp.id, nextEp.streamUrl)
                                    runCatching {
                                        navController.navigate(DetailRoutes.moviePlayer(nextEp, startPositionMs = nextStartPos)) {
                                            popUpTo(DetailRoutes.MOVIE_PLAYER) { inclusive = true }
                                            launchSingleTop = true
                                        }
                                    }
                                },
                                liveChannels = footballUiState.liveChannels,
                                liveMatches = footballUiState.matches,
                                liveNewsBroadcasts = when {
                                    isKidsCartoonChannel -> kidsUiState.channels
                                    isDocChannel -> docsUiState.channels
                                    else -> newsUiState.liveBroadcasts
                                },
                                onBack = {
                                    if (navController.previousBackStackEntry != null) {
                                        navController.popBackStack()
                                    }
                                }
                            )
                        }

                        composable(
                            route = DetailRoutes.HIGHLIGHT_PLAYER,
                            arguments = listOf(
                                navArgument("highlightId") {
                                    type = NavType.StringType
                                    defaultValue = ""
                                }
                            )
                        ) { entry ->
                            val footballUiState by footballViewModel.uiState.collectAsStateWithLifecycle()
                            LaunchedEffect(entitlementState, adsUiState.rewardedUnlockUntilMs) {
                                RadioAudioManager.stop()
                                footballViewModel.ensureHighlightsLoaded()
                                if (!hasEffectivePremiumAccess &&
                                    entitlementState !is TrialEntitlementState.Loading
                                ) {
                                    if (navController.previousBackStackEntry != null) {
                                        navController.popBackStack()
                                    }
                                    if (!isSignedIn || entitlementState is TrialEntitlementState.Guest) {
                                        promptAccountSignIn()
                                    } else {
                                        onShowTrialPaywall("Football Match Highlights")
                                    }
                                }
                            }
                            val highlightId = entry.arguments?.getString("highlightId").orEmpty()
                            val targetHighlight = remember(highlightId, footballUiState.highlights) {
                                footballUiState.highlights.firstOrNull { it.id == highlightId }
                                    ?: FootballHighlightsRepository.SEED_HIGHLIGHTS.firstOrNull { it.id == highlightId }
                                    ?: footballUiState.highlights.firstOrNull()
                                    ?: FootballHighlightsRepository.SEED_HIGHLIGHTS.firstOrNull()
                            }
                            if (targetHighlight != null) {
                                HighlightPlayerScreen(
                                    initialHighlight = targetHighlight,
                                    relatedHighlights = footballUiState.highlights.ifEmpty {
                                        FootballHighlightsRepository.SEED_HIGHLIGHTS
                                    },
                                    onBack = {
                                        if (navController.previousBackStackEntry != null) {
                                            navController.popBackStack()
                                        }
                                    }
                                )
                            } else {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    androidx.compose.material3.Button(
                                        onClick = {
                                            if (navController.previousBackStackEntry != null) {
                                                navController.popBackStack()
                                            }
                                        }
                                    ) {
                                        androidx.compose.material3.Text("Back to Football")
                                    }
                                }
                            }
                        }
                        composable(DetailRoutes.MATCH_DETAIL) {
                            val footballUiState by footballViewModel.uiState.collectAsStateWithLifecycle()
                            val matchDetailState by footballViewModel.matchDetailState.collectAsStateWithLifecycle()
                            val activeMatch = matchDetailState.summary?.match ?: matchDetailState.match
                            val isReminderArmed = activeMatch != null &&
                                FootballMatchReminderStore.stableMatchKey(activeMatch) in footballUiState.activeReminderMatchKeys

                            DisposableEffect(Unit) {
                                onDispose {
                                    footballViewModel.closeMatchDetail()
                                }
                            }

                            FootballMatchDetailScreen(
                                uiState = matchDetailState,
                                liveChannels = footballUiState.liveChannels,
                                isReminderArmed = isReminderArmed,
                                isSignedIn = isSignedIn,
                                currentUserName = user?.displayName.orEmpty(),
                                onBack = {
                                    footballViewModel.closeMatchDetail()
                                    if (navController.previousBackStackEntry != null) {
                                        navController.popBackStack()
                                    }
                                },
                                onRefresh = footballViewModel::refreshMatchDetail,
                                onSelectTab = footballViewModel::selectMatchDetailTab,
                                onToggleReminder = footballViewModel::toggleMatchReminder,
                                onWatchLiveChannel = handleWatchLiveChannel,
                                onWatchHighlight = handleWatchHighlight,
                                onSendWatchPartyMessage = { msgText, reaction ->
                                    if (isSignedIn && uid.isNotBlank()) {
                                        footballViewModel.postMatchWatchPartyMessage(
                                            userId = uid,
                                            senderName = user?.displayName.orEmpty(),
                                            text = msgText,
                                            reaction = reaction
                                        )
                                    } else {
                                        promptAccountSignIn()
                                    }
                                },
                                onCheerWatchPartyMessage = { msgId ->
                                    if (isSignedIn) {
                                        footballViewModel.cheerMatchWatchPartyMessage(msgId)
                                    } else {
                                        promptAccountSignIn()
                                    }
                                },
                                onPromptSignIn = promptAccountSignIn
                            )
                        }
                    }
                }
            }
        }

        val activeGoalPopup by FootballGoalAlertBus.activePopup.collectAsStateWithLifecycle()
        FootballGoalPopupBanner(
            goalAlert = activeGoalPopup,
            soundEnabled = shellFootballUiState.goalSoundEnabled,
            vibrationEnabled = shellFootballUiState.goalVibrationEnabled,
            onOpenMatch = { alert ->
                FootballGoalAlertBus.dismissPopup(alert.id)
                footballViewModel.openMatchDetail(alert.match)
                navigateWithOptionalInterstitial(DetailRoutes.MATCH_DETAIL)
            },
            onDismiss = { id -> FootballGoalAlertBus.dismissPopup(id) }
        )
    }
}
}

