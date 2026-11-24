package com.example

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
import com.example.auth.attemptAutoSignIn
import com.example.auth.signOut
import com.example.data.download.DownloadStartResult
import com.example.data.download.MovieDownloadManager
import com.example.data.download.MovieDownloadState
import com.example.data.repository.AppUpdateRepository
import com.example.data.repository.FavoritesRepository
import com.example.data.repository.MovieRatingsRepository
import com.example.data.repository.NewsRepository
import com.example.data.repository.PublishedMovieRepository
import com.example.model.AppUpdateInfo
import com.example.model.PublishedMovie
import com.example.model.UiState
import com.example.ui.components.AdMobInterstitialManager
import com.example.ui.components.AppUpdateDialog
import com.example.ui.components.SignInPromptSheet
import com.example.ui.components.SilverScreenBottomBar
import com.example.ui.components.SilverScreenNavRail
import com.example.ui.components.SilverScreenTopBar
import com.example.ui.components.TopDestination
import com.example.ui.screens.CuratorStudioScreen
import com.example.ui.screens.DiscoverScreen
import com.example.ui.screens.FavoritesScreen
import com.example.ui.screens.MovieDetailScreen
import com.example.ui.screens.MoviePlayerScreen
import com.example.ui.screens.NewsScreen
import com.example.ui.screens.SearchFilterScreen
import com.example.ui.screens.VjHubScreen
import com.example.ui.theme.SilverScreenTheme
import com.example.ui.viewmodel.CuratorStudioViewModel
import com.example.ui.viewmodel.DiscoverViewModel
import com.example.ui.viewmodel.FavoritesViewModel
import com.example.ui.viewmodel.MovieDetailViewModel
import com.example.ui.viewmodel.NewsViewModel
import com.example.ui.viewmodel.SearchFilterViewModel
import com.example.ui.viewmodel.VjHubViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private data class SignInPromptRequest(
    val headline: String,
    val subtitle: String,
    val pendingDownloadMovie: PublishedMovie? = null,
    val pendingFavoriteMovie: Pair<PublishedMovie, Boolean>? = null,
    val pendingRating: Pair<PublishedMovie, Int>? = null
)

private object DetailRoutes {
    const val MOVIE_DETAIL = "movie_detail/{movieId}?publishedId={publishedId}"
    const val CURATOR_STUDIO = "studio"
    const val MOVIE_PLAYER = "movie_player?title={title}&subtitle={subtitle}&streamUrl={streamUrl}"

    fun movieDetail(movie: PublishedMovie): String =
        "movie_detail/${movie.stableNumericId}?publishedId=${Uri.encode(movie.id)}"

    fun moviePlayer(movie: PublishedMovie): String {
        val seriesInfo = movie.formattedSeasonEpisode.takeIf { it.isNotBlank() }
        val subtitle = listOfNotNull(
            seriesInfo,
            movie.vjName.takeIf { it.isNotBlank() }?.let { "Narrated by $it" },
            movie.releaseYear.takeIf { it.isNotBlank() }
        ).joinToString(" • ")
        return "movie_player?title=${Uri.encode(movie.title)}" +
            "&subtitle=${Uri.encode(subtitle)}" +
            "&streamUrl=${Uri.encode(movie.streamUrl)}"
    }

    fun offlineMoviePlayer(download: MovieDownloadState): String {
        return "movie_player?title=${Uri.encode(download.title)}" +
            "&subtitle=${Uri.encode("Offline Downloaded Copy")}" +
            "&streamUrl=${Uri.encode(download.localUri.orEmpty())}"
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lifecycleScope.launch(Dispatchers.IO) {
            runCatching {
                val reqConfig = com.google.android.gms.ads.RequestConfiguration.Builder()
                    .setTestDeviceIds(listOf(com.google.android.gms.ads.AdRequest.DEVICE_ID_EMULATOR))
                    .build()
                com.google.android.gms.ads.MobileAds.setRequestConfiguration(reqConfig)
                com.google.android.gms.ads.MobileAds.initialize(applicationContext) {}
            }
        }
        enableEdgeToEdge()
        setContent {
            SilverScreenTheme {
                SilverScreenRoot()
            }
        }
    }
}

@Composable
fun SilverScreenRoot(auth: FirebaseAuth = Firebase.auth) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val downloadManager = remember(appContext) { MovieDownloadManager(appContext) }
    val downloads by downloadManager.downloads.collectAsStateWithLifecycle()

    val firestore = remember(appContext) {
        FirebaseFirestore.getInstance(appContext.getString(R.string.firestore_database_id))
    }
    val publishedMovieRepository = remember(firestore) { PublishedMovieRepository(firestore) }
    val movieRatingsRepository = remember(firestore) { MovieRatingsRepository(firestore) }
    val favoritesRepository = remember(firestore) { FavoritesRepository(firestore) }
    val appUpdateRepository = remember(firestore) { AppUpdateRepository(firestore) }
    val newsRepository = remember { NewsRepository() }
    val appUpdateInfo by appUpdateRepository.observeUpdateInfo().collectAsStateWithLifecycle(initialValue = null)
    var dismissedUpdateVersion by remember { mutableStateOf<Long?>(null) }

    var currentUser by remember { mutableStateOf(auth.currentUser) }
    var signInPrompt by remember { mutableStateOf<SignInPromptRequest?>(null) }
    var pendingDownloadAfterAuth by remember { mutableStateOf<PublishedMovie?>(null) }
    var pendingFavoriteAfterAuth by remember { mutableStateOf<Pair<PublishedMovie, Boolean>?>(null) }
    var pendingRatingAfterAuth by remember { mutableStateOf<Pair<PublishedMovie, Int>?>(null) }
    var pendingBannerMessage by remember { mutableStateOf<String?>(null) }

    DisposableEffect(auth) {
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            currentUser = firebaseAuth.currentUser
        }
        auth.addAuthStateListener(listener)
        onDispose { auth.removeAuthStateListener(listener) }
    }

    LaunchedEffect(Unit) {
        AdMobInterstitialManager.loadAd(context)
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


    // Poll Android DownloadManager while any movie download is active
    LaunchedEffect(downloads) {
        if (downloadManager.hasActiveDownloads()) {
            while (isActive && downloadManager.hasActiveDownloads()) {
                delay(1200L)
                downloadManager.refreshStatuses()
            }
        }
    }

    val startMovieDownload: (PublishedMovie) -> String = { movie ->
        when (val result = downloadManager.startDownload(movie)) {
            is DownloadStartResult.Started ->
                "Downloading \"${movie.title}\" — track progress in Favorites → Downloads."
            is DownloadStartResult.AlreadyDownloaded ->
                "\"${movie.title}\" is already downloaded for offline viewing."
            is DownloadStartResult.AlreadyInProgress ->
                "\"${movie.title}\" is currently downloading (${result.state.progressPercent}%)."
            is DownloadStartResult.UnsupportedStream -> result.message
            is DownloadStartResult.Failed -> result.message
        }
    }

    // Automatically execute any queued download / favorite / rating right after Google Sign-In completes
    LaunchedEffect(
        currentUser?.uid,
        pendingDownloadAfterAuth,
        pendingFavoriteAfterAuth,
        pendingRatingAfterAuth
    ) {
        val signedInUser = currentUser ?: return@LaunchedEffect

        pendingDownloadAfterAuth?.let { queuedMovie ->
            pendingBannerMessage = startMovieDownload(queuedMovie)
            pendingDownloadAfterAuth = null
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
    val availableAppUpdate = appUpdateInfo?.takeIf { it.hasNewerVersion(BuildConfig.VERSION_CODE) }
    key(user?.uid ?: "guest") {
        SilverScreenAppShell(
            user = user,
            credentialManager = credentialManager,
            publishedMovieRepository = publishedMovieRepository,
            movieRatingsRepository = movieRatingsRepository,
            favoritesRepository = favoritesRepository,
            appUpdateRepository = appUpdateRepository,
            newsRepository = newsRepository,
            availableAppUpdate = availableAppUpdate,
            downloads = downloads,
            pendingBannerMessage = pendingBannerMessage,
            onConsumeBannerMessage = { pendingBannerMessage = null },
            onRequestSignIn = { request -> signInPrompt = request },
            onStartDownload = startMovieDownload,
            onRemoveDownload = { movieId ->
                downloadManager.removeDownload(movieId)
                pendingBannerMessage = "Removed downloaded file."
            }
        )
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
                signInPrompt = null
                currentUser = auth.currentUser
                if (movieToDownload != null) {
                    if (auth.currentUser != null) {
                        pendingBannerMessage = startMovieDownload(movieToDownload)
                    } else {
                        pendingDownloadAfterAuth = movieToDownload
                    }
                }
                if (pendingFav != null) {
                    pendingFavoriteAfterAuth = pendingFav
                }
                if (pendingRate != null) {
                    pendingRatingAfterAuth = pendingRate
                }
                if (movieToDownload == null && pendingFav == null && pendingRate == null) {
                    pendingBannerMessage = "Signed in! Downloads, Favorites, and ratings are unlocked."
                }
            }
        )
    }

    val currentUpdate = appUpdateInfo
    if (currentUpdate != null && currentUpdate.hasNewerVersion(BuildConfig.VERSION_CODE) && dismissedUpdateVersion != currentUpdate.latestVersionCode) {
        AppUpdateDialog(
            updateInfo = currentUpdate,
            currentVersionName = BuildConfig.VERSION_NAME,
            onDismiss = { dismissedUpdateVersion = currentUpdate.latestVersionCode }
        )
    }
}

@Composable
private fun SilverScreenAppShell(
    user: FirebaseUser?,
    credentialManager: CredentialManager,
    publishedMovieRepository: PublishedMovieRepository,
    movieRatingsRepository: MovieRatingsRepository,
    favoritesRepository: FavoritesRepository,
    appUpdateRepository: AppUpdateRepository,
    newsRepository: NewsRepository,
    availableAppUpdate: AppUpdateInfo?,
    downloads: Map<String, MovieDownloadState>,
    pendingBannerMessage: String?,
    onConsumeBannerMessage: () -> Unit,
    onRequestSignIn: (SignInPromptRequest) -> Unit,
    onStartDownload: (PublishedMovie) -> String,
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

    val discoverViewModel: DiscoverViewModel = viewModel(
        key = "discover_$shellKey",
        factory = viewModelFactory {
            initializer {
                DiscoverViewModel(
                    publishedMovieRepository = publishedMovieRepository,
                    movieRatingsRepository = movieRatingsRepository,
                    favoritesRepository = favoritesRepository,
                    currentUserId = uid,
                    currentUserEmail = userEmail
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
                    currentUserId = uid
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
                NewsViewModel(newsRepository = newsRepository)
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

    val discoverUiState by discoverViewModel.uiState.collectAsStateWithLifecycle()
    val discoverSuccess = (discoverUiState as? UiState.Success)?.data
    val isCuratorAdmin = discoverSuccess?.isCuratorAdmin ?: false

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val isFullBleedScreen = currentRoute?.startsWith("movie_detail") == true ||
        currentRoute?.startsWith("movie_player") == true ||
        currentRoute == DetailRoutes.CURATOR_STUDIO

    val navigateToTopDestination: (TopDestination) -> Unit = { dest ->
        navController.navigate(dest.route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    val promptDownloadSignIn: (PublishedMovie) -> Unit = { movie ->
        if (!isSignedIn) {
            onRequestSignIn(
                SignInPromptRequest(
                    headline = "Sign in to Download",
                    subtitle = "Watching online is free for all visitors. Sign in with Google to download \"${movie.title}\" for offline viewing.",
                    pendingDownloadMovie = movie
                )
            )
        } else {
            val msg = onStartDownload(movie)
            scope.launch { snackbarHostState.showSnackbar(msg) }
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
                headline = "Sign in to SilverScreen",
                subtitle = "Streaming online is free for visitors. Sign in with Google to download movies offline, save Favorites, and rate films."
            )
        )
    }

    val handleWatchMovie: (PublishedMovie) -> Unit = { movie ->
        val activity = context as? Activity
        if (activity != null) {
            AdMobInterstitialManager.showAd(activity) {
                navController.navigate(DetailRoutes.moviePlayer(movie))
            }
        } else {
            navController.navigate(DetailRoutes.moviePlayer(movie))
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                if (!isFullBleedScreen) {
                    SilverScreenTopBar(
                        isSignedIn = isSignedIn,
                        userDisplayName = user?.displayName,
                        userEmail = user?.email,
                        userPhotoUrl = user?.photoUrl?.toString(),
                        isCuratorAdmin = isCuratorAdmin,
                        onOpenStudioClick = {
                            if (isSignedIn) {
                                navController.navigate(DetailRoutes.CURATOR_STUDIO)
                            } else {
                                promptAccountSignIn()
                            }
                        },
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
                if (!isFullBleedScreen && !useNavRail) {
                    SilverScreenBottomBar(
                        currentRoute = currentRoute,
                        onNavigate = navigateToTopDestination
                    )
                }
            }
        ) { innerPadding ->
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
                            DiscoverScreen(
                                uiState = discoverUiState,
                                downloads = downloads,
                                availableAppUpdate = availableAppUpdate,
                                onTriggerAppUpdate = { info ->
                                    val raw = info.updateUrl.trim()
                                    val safeUrl = if (raw.startsWith("http://") || raw.startsWith("https://")) {
                                        raw
                                    } else {
                                        "https://$raw"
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
                                    navController.navigate(DetailRoutes.movieDetail(movie))
                                },
                                onWatchMovie = handleWatchMovie,
                                onDownloadMovie = promptDownloadSignIn,
                                onPlayDownloadedMovie = { dl ->
                                    navController.navigate(DetailRoutes.offlineMoviePlayer(dl))
                                },
                                onToggleFavorite = { movie, isCurrentlyFav ->
                                    promptFavoriteSignIn(movie, isCurrentlyFav) {
                                        discoverViewModel.toggleFavorite(movie, isCurrentlyFav)
                                    }
                                },
                                onOpenCuratorStudio = {
                                    if (isSignedIn) {
                                        navController.navigate(DetailRoutes.CURATOR_STUDIO)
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
                                    navigateToTopDestination(TopDestination.NEWS)
                                },
                                onRetry = {}
                            )
                        }

                        composable(TopDestination.SEARCH.route) {
                            val filterState by searchViewModel.filterState.collectAsStateWithLifecycle()
                            val searchUiState by searchViewModel.uiState.collectAsStateWithLifecycle()
                            SearchFilterScreen(
                                filterState = filterState,
                                uiState = searchUiState,
                                onQueryChange = searchViewModel::onQueryChange,
                                onToggleQuickGenre = searchViewModel::toggleQuickGenre,
                                onApplyFilters = searchViewModel::applyFilters,
                                onClearFilters = searchViewModel::clearFilters,
                                onMovieClick = { movie ->
                                    navController.navigate(DetailRoutes.movieDetail(movie))
                                },
                                onToggleFavorite = { movie, isCurrentlyFav ->
                                    promptFavoriteSignIn(movie, isCurrentlyFav) {
                                        searchViewModel.toggleFavorite(movie, isCurrentlyFav)
                                    }
                                },
                                onRetry = {}
                            )
                        }

                        composable(TopDestination.NEWS.route) {
                            val newsUiState by newsViewModel.uiState.collectAsStateWithLifecycle()
                            NewsScreen(
                                uiState = newsUiState,
                                onSelectCategory = newsViewModel::selectCategory,
                                onSearchQueryChange = newsViewModel::onSearchQueryChange,
                                onRefresh = { newsViewModel.refresh(force = true) },
                                onOpenArticle = { article ->
                                    runCatching {
                                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(article.link)).apply {
                                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        }
                                        context.startActivity(intent)
                                    }.onFailure {
                                        scope.launch {
                                            snackbarHostState.showSnackbar("Unable to open article link in browser.")
                                        }
                                    }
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
                                    navController.navigate(DetailRoutes.movieDetail(movie))
                                },
                                onWatchMovie = handleWatchMovie,
                                onDownloadMovie = promptDownloadSignIn,
                                onPlayDownloadedMovie = { dl ->
                                    navController.navigate(DetailRoutes.offlineMoviePlayer(dl))
                                },
                                onToggleFavorite = { movie, isCurrentlyFav ->
                                    promptFavoriteSignIn(movie, isCurrentlyFav) {
                                        vjHubViewModel.toggleFavorite(movie, isCurrentlyFav)
                                    }
                                },
                                onRetry = {}
                            )
                        }

                        composable(TopDestination.FAVORITES.route) {
                            val favUiState by favoritesViewModel.uiState.collectAsStateWithLifecycle()
                            FavoritesScreen(
                                uiState = favUiState,
                                isSignedIn = isSignedIn,
                                downloads = downloads,
                                onSignInClick = promptAccountSignIn,
                                onOpenMovieDetail = { movie ->
                                    navController.navigate(DetailRoutes.movieDetail(movie))
                                },
                                onWatchMovie = handleWatchMovie,
                                onDownloadMovie = promptDownloadSignIn,
                                onPlayDownloadedMovie = { dl ->
                                    navController.navigate(DetailRoutes.offlineMoviePlayer(dl))
                                },
                                onRemoveDownload = onRemoveDownload,
                                onRemoveFavorite = favoritesViewModel::removeFavorite,
                                onExploreClick = { navigateToTopDestination(TopDestination.DISCOVER) }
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
                                            currentUserId = uid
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
                                onBack = { navController.popBackStack() },
                                onWatchMovie = handleWatchMovie,
                                onDownloadMovie = promptDownloadSignIn,
                                onPlayDownloadedMovie = { dl ->
                                    navController.navigate(DetailRoutes.offlineMoviePlayer(dl))
                                },
                                onRemoveDownload = onRemoveDownload,
                                onOpenMovieDetail = { related ->
                                    navController.navigate(DetailRoutes.movieDetail(related))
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
                                            appUpdateRepository = appUpdateRepository,
                                            publisherId = uid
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
                                onVerifyStreamUrl = studioViewModel::verifyStreamUrl,
                                onResetStreamCheck = studioViewModel::resetStreamCheck,
                                onDismissPublishing = studioViewModel::dismissPublishingState,
                                onSaveMovie = studioViewModel::saveMovie,
                                onTogglePublished = studioViewModel::togglePublished,
                                onDeleteMovie = studioViewModel::deleteMovie,
                                onTestPlay = { movie ->
                                    navController.navigate(DetailRoutes.moviePlayer(movie))
                                },
                                onPublishAppUpdate = studioViewModel::publishAppUpdate
                            )
                        }

                        composable(
                            route = DetailRoutes.MOVIE_PLAYER,
                            arguments = listOf(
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
                                }
                            )
                        ) { entry ->
                            val title = Uri.decode(entry.arguments?.getString("title").orEmpty())
                            val subtitle = Uri.decode(entry.arguments?.getString("subtitle").orEmpty())
                            val streamUrl = Uri.decode(entry.arguments?.getString("streamUrl").orEmpty())
                            MoviePlayerScreen(
                                title = title,
                                subtitle = subtitle,
                                streamUrl = streamUrl,
                                onBack = { navController.popBackStack() }
                            )
                        }
                    }
                }
            }
        }
    }
}
