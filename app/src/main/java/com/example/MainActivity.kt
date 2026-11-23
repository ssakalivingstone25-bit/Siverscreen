package com.example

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
import com.example.data.repository.MovieRepository
import com.example.data.repository.PublishedMovieRepository
import com.example.data.repository.VjRepository
import com.example.data.repository.WatchlistRepository
import com.example.model.MoodPreset
import com.example.model.PublishedMovie
import com.example.model.UiState
import com.example.ui.components.SignInPromptSheet
import com.example.ui.components.SilverScreenBottomBar
import com.example.ui.components.SilverScreenNavRail
import com.example.ui.components.SilverScreenTopBar
import com.example.ui.components.TopDestination
import com.example.ui.screens.CuratorStudioScreen
import com.example.ui.screens.DiscoverScreen
import com.example.ui.screens.MovieDetailScreen
import com.example.ui.screens.MoviePlayerScreen
import com.example.ui.screens.SearchFilterScreen
import com.example.ui.screens.VjHubScreen
import com.example.ui.screens.WatchlistScreen
import com.example.ui.theme.SilverScreenTheme
import com.example.ui.viewmodel.CuratorStudioViewModel
import com.example.ui.viewmodel.DiscoverViewModel
import com.example.ui.viewmodel.MovieDetailViewModel
import com.example.ui.viewmodel.SearchFilterViewModel
import com.example.ui.viewmodel.VjHubViewModel
import com.example.ui.viewmodel.WatchlistViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private data class SignInPromptRequest(
    val headline: String,
    val subtitle: String,
    val pendingDownloadMovie: PublishedMovie? = null
)

private object DetailRoutes {
    const val MOVIE_DETAIL = "movie_detail/{movieId}?publishedId={publishedId}"
    const val CURATOR_STUDIO = "studio"
    const val MOVIE_PLAYER = "movie_player?title={title}&subtitle={subtitle}&streamUrl={streamUrl}"

    fun movieDetail(movieId: Int, publishedDocId: String = ""): String =
        if (publishedDocId.isBlank()) "movie_detail/$movieId"
        else "movie_detail/$movieId?publishedId=${Uri.encode(publishedDocId)}"

    fun moviePlayer(movie: PublishedMovie): String {
        val subtitle = listOfNotNull(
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
        runCatching { com.google.android.gms.ads.MobileAds.initialize(this) {} }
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

    var currentUser by remember { mutableStateOf(auth.currentUser) }
    var signInPrompt by remember { mutableStateOf<SignInPromptRequest?>(null) }
    var pendingDownloadAfterAuth by remember { mutableStateOf<PublishedMovie?>(null) }
    var pendingBannerMessage by remember { mutableStateOf<String?>(null) }

    DisposableEffect(auth) {
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            currentUser = firebaseAuth.currentUser
        }
        auth.addAuthStateListener(listener)
        onDispose { auth.removeAuthStateListener(listener) }
    }

    LaunchedEffect(Unit) {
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
                "Downloading \"${movie.title}\" — track progress in notifications or Watchlist."
            is DownloadStartResult.AlreadyDownloaded ->
                "\"${movie.title}\" is already downloaded for offline viewing."
            is DownloadStartResult.AlreadyInProgress ->
                "\"${movie.title}\" is currently downloading (${result.state.progressPercent}%)."
            is DownloadStartResult.UnsupportedStream -> result.message
            is DownloadStartResult.Failed -> result.message
        }
    }

    // Resume a requested download automatically once Google Sign-In completes
    LaunchedEffect(currentUser?.uid, pendingDownloadAfterAuth) {
        val queuedMovie = pendingDownloadAfterAuth
        if (currentUser != null && queuedMovie != null) {
            pendingBannerMessage = startMovieDownload(queuedMovie)
            pendingDownloadAfterAuth = null
        }
    }

    val user = currentUser
    key(user?.uid ?: "guest") {
        SilverScreenAppShell(
            user = user,
            credentialManager = credentialManager,
            downloads = downloads,
            pendingBannerMessage = pendingBannerMessage,
            onConsumeBannerMessage = { pendingBannerMessage = null },
            onRequestSignIn = { request ->
                signInPrompt = request
            },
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
                signInPrompt = null
                currentUser = auth.currentUser
                if (movieToDownload != null) {
                    if (auth.currentUser != null) {
                        pendingBannerMessage = startMovieDownload(movieToDownload)
                    } else {
                        pendingDownloadAfterAuth = movieToDownload
                    }
                } else {
                    pendingBannerMessage = "Signed in! Downloads and watchlist sync are unlocked."
                }
            }
        )
    }
}

@Composable
private fun SilverScreenAppShell(
    user: FirebaseUser?,
    credentialManager: CredentialManager,
    downloads: Map<String, MovieDownloadState>,
    pendingBannerMessage: String?,
    onConsumeBannerMessage: () -> Unit,
    onRequestSignIn: (SignInPromptRequest) -> Unit,
    onStartDownload: (PublishedMovie) -> String,
    onRemoveDownload: (String) -> Unit
) {
    val isSignedIn = user != null
    val uid = user?.uid.orEmpty()
    val userEmail = user?.email
    val shellKey = uid.ifBlank { "guest" }
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val context = LocalContext.current
    val appContext = context.applicationContext
    val movieRepository = remember { MovieRepository() }
    val vjRepository = remember(movieRepository) { VjRepository(movieRepository) }
    val firestore = remember(appContext) {
        FirebaseFirestore.getInstance(appContext.getString(R.string.firestore_database_id))
    }
    val watchlistRepository = remember(firestore) { WatchlistRepository(firestore) }
    val publishedMovieRepository = remember(firestore) { PublishedMovieRepository(firestore) }

    val discoverViewModel: DiscoverViewModel = viewModel(
        key = "discover_$shellKey",
        factory = viewModelFactory {
            initializer {
                DiscoverViewModel(
                    movieRepository = movieRepository,
                    watchlistRepository = watchlistRepository,
                    publishedMovieRepository = publishedMovieRepository,
                    vjRepository = vjRepository,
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
                SearchFilterViewModel(movieRepository, watchlistRepository, vjRepository, uid)
            }
        }
    )

    val vjHubViewModel: VjHubViewModel = viewModel(
        key = "vjhub_$shellKey",
        factory = viewModelFactory {
            initializer {
                VjHubViewModel(vjRepository, movieRepository, watchlistRepository, uid)
            }
        }
    )

    val watchlistViewModel: WatchlistViewModel = viewModel(
        key = "watchlist_$shellKey",
        factory = viewModelFactory {
            initializer {
                WatchlistViewModel(watchlistRepository, movieRepository, uid)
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

    LaunchedEffect(discoverViewModel, searchViewModel, vjHubViewModel, watchlistViewModel) {
        discoverViewModel.events.collect { msg -> snackbarHostState.showSnackbar(msg) }
    }
    LaunchedEffect(searchViewModel) {
        searchViewModel.events.collect { msg -> snackbarHostState.showSnackbar(msg) }
    }
    LaunchedEffect(vjHubViewModel) {
        vjHubViewModel.events.collect { msg -> snackbarHostState.showSnackbar(msg) }
    }
    LaunchedEffect(watchlistViewModel) {
        watchlistViewModel.events.collect { msg -> snackbarHostState.showSnackbar(msg) }
    }

    val discoverUiState by discoverViewModel.uiState.collectAsStateWithLifecycle()
    val discoverSuccess = (discoverUiState as? UiState.Success)?.data
    val activeMood = discoverSuccess?.selectedMood ?: MoodPreset.ALL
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
                    subtitle = "Watching online is free for all visitors. Sign in or create an account with Google to download \"${movie.title}\" for offline viewing.",
                    pendingDownloadMovie = movie
                )
            )
        } else {
            val msg = onStartDownload(movie)
            scope.launch { snackbarHostState.showSnackbar(msg) }
        }
    }

    val promptAccountSignIn: () -> Unit = {
        onRequestSignIn(
            SignInPromptRequest(
                headline = "Sign in to SilverScreen",
                subtitle = "Streaming online is free for visitors. Sign in with Google to download movies offline, save your watchlist, and sync your Taste DNA."
            )
        )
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
                        activeMood = activeMood,
                        isCuratorAdmin = isCuratorAdmin,
                        onOpenStudioClick = {
                            if (isSignedIn) {
                                navController.navigate(DetailRoutes.CURATOR_STUDIO)
                            } else {
                                promptAccountSignIn()
                            }
                        },
                        onMoodSelected = { mood -> discoverViewModel.selectMood(mood) },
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
                                onMovieClick = { id -> navController.navigate(DetailRoutes.movieDetail(id)) },
                                onOpenPublishedDetail = { numericId, docId ->
                                    navController.navigate(DetailRoutes.movieDetail(numericId, docId))
                                },
                                onWatchPublishedMovie = { movie ->
                                    navController.navigate(DetailRoutes.moviePlayer(movie))
                                },
                                onDownloadPublishedMovie = promptDownloadSignIn,
                                onPlayDownloadedMovie = { dl ->
                                    navController.navigate(DetailRoutes.offlineMoviePlayer(dl))
                                },
                                onOpenCuratorStudio = {
                                    if (isSignedIn) {
                                        navController.navigate(DetailRoutes.CURATOR_STUDIO)
                                    } else {
                                        promptAccountSignIn()
                                    }
                                },
                                onToggleWatchlist = { movie, saved ->
                                    if (!isSignedIn) {
                                        promptAccountSignIn()
                                    } else {
                                        discoverViewModel.toggleWatchlist(movie, saved)
                                    }
                                },
                                onSelectQuickGenre = { gid -> discoverViewModel.selectQuickGenre(gid) },
                                onOpenVjProfile = { vjId ->
                                    vjHubViewModel.selectVj(vjId)
                                    navigateToTopDestination(TopDestination.VJS)
                                },
                                onRetry = { discoverViewModel.refresh() },
                                onShowMessage = { msg ->
                                    scope.launch { snackbarHostState.showSnackbar(msg) }
                                }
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
                                onMovieClick = { id -> navController.navigate(DetailRoutes.movieDetail(id)) },
                                onToggleWatchlist = { movie, saved ->
                                    if (!isSignedIn) {
                                        promptAccountSignIn()
                                    } else {
                                        searchViewModel.toggleWatchlist(movie, saved)
                                    }
                                },
                                onRetry = searchViewModel::retry
                            )
                        }

                        composable(TopDestination.VJS.route) {
                            val vjUiState by vjHubViewModel.uiState.collectAsStateWithLifecycle()
                            VjHubScreen(
                                uiState = vjUiState,
                                onSelectVj = vjHubViewModel::selectVj,
                                onToggleFollowVj = { vj, following ->
                                    if (!isSignedIn) {
                                        promptAccountSignIn()
                                    } else {
                                        vjHubViewModel.toggleFollowVj(vj, following)
                                    }
                                },
                                onMovieClick = { id -> navController.navigate(DetailRoutes.movieDetail(id)) },
                                onToggleWatchlist = { movie, vjId, saved ->
                                    if (!isSignedIn) {
                                        promptAccountSignIn()
                                    } else {
                                        vjHubViewModel.toggleWatchlist(movie, vjId, saved)
                                    }
                                },
                                onRetry = vjHubViewModel::refresh,
                                onShowMessage = { msg ->
                                    scope.launch { snackbarHostState.showSnackbar(msg) }
                                }
                            )
                        }

                        composable(TopDestination.WATCHLIST.route) {
                            val wlUiState by watchlistViewModel.uiState.collectAsStateWithLifecycle()
                            WatchlistScreen(
                                uiState = wlUiState,
                                isSignedIn = isSignedIn,
                                downloads = downloads.values.toList(),
                                onSignInClick = promptAccountSignIn,
                                onPlayDownloadedMovie = { dl ->
                                    navController.navigate(DetailRoutes.offlineMoviePlayer(dl))
                                },
                                onRemoveDownload = onRemoveDownload,
                                onMovieClick = { id -> navController.navigate(DetailRoutes.movieDetail(id)) },
                                onToggleWatchedStatus = watchlistViewModel::toggleWatchedStatus,
                                onRemoveMovie = watchlistViewModel::removeMovie,
                                onSelectMood = watchlistViewModel::selectMood,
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
                                            movieId = movieId,
                                            publishedDocId = publishedId,
                                            movieRepository = movieRepository,
                                            watchlistRepository = watchlistRepository,
                                            publishedMovieRepository = publishedMovieRepository,
                                            vjRepository = vjRepository,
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
                                onWatchMovie = { movie ->
                                    navController.navigate(DetailRoutes.moviePlayer(movie))
                                },
                                onDownloadMovie = promptDownloadSignIn,
                                onPlayDownloadedMovie = { dl ->
                                    navController.navigate(DetailRoutes.offlineMoviePlayer(dl))
                                },
                                onRemoveDownload = onRemoveDownload,
                                onMovieClick = { id -> navController.navigate(DetailRoutes.movieDetail(id)) },
                                onToggleWatchlist = { detail, saved ->
                                    if (!isSignedIn) {
                                        promptAccountSignIn()
                                    } else {
                                        detailViewModel.toggleWatchlist(detail, saved)
                                    }
                                },
                                onToggleSimilarWatchlist = { summary, saved ->
                                    if (!isSignedIn) {
                                        promptAccountSignIn()
                                    } else {
                                        detailViewModel.toggleSummaryWatchlist(summary, saved)
                                    }
                                },
                                onToggleWatched = { detail, watched ->
                                    if (!isSignedIn) {
                                        promptAccountSignIn()
                                    } else {
                                        detailViewModel.toggleWatched(detail, watched)
                                    }
                                },
                                onRateMovie = { detail, score ->
                                    if (!isSignedIn) {
                                        promptAccountSignIn()
                                    } else {
                                        detailViewModel.rateMovie(detail, score)
                                    }
                                },
                                onRetry = detailViewModel::refresh,
                                onShowMessage = { msg ->
                                    scope.launch { snackbarHostState.showSnackbar(msg) }
                                }
                            )
                        }

                        composable(DetailRoutes.CURATOR_STUDIO) {
                            val studioViewModel: CuratorStudioViewModel = viewModel(
                                key = "studio_$shellKey",
                                factory = viewModelFactory {
                                    initializer {
                                        CuratorStudioViewModel(
                                            publishedMovieRepository = publishedMovieRepository,
                                            movieRepository = movieRepository,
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
                                onTmdbQueryChange = studioViewModel::onTmdbQueryChange,
                                onSearchTmdb = studioViewModel::searchTmdbCatalog,
                                onClearTmdbSearch = studioViewModel::clearTmdbSearch,
                                onSaveMovie = studioViewModel::saveMovie,
                                onTogglePublished = studioViewModel::togglePublished,
                                onDeleteMovie = studioViewModel::deleteMovie,
                                onTestPlay = { movie ->
                                    navController.navigate(DetailRoutes.moviePlayer(movie))
                                }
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
