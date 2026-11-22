package com.example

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
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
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
import com.example.auth.authStateFlow
import com.example.auth.signOut
import com.example.data.repository.MovieRepository
import com.example.data.repository.VjRepository
import com.example.data.repository.WatchlistRepository
import com.example.model.MoodPreset
import com.example.model.UiState
import com.example.ui.components.SilverScreenBottomBar
import com.example.ui.components.SilverScreenNavRail
import com.example.ui.components.SilverScreenTopBar
import com.example.ui.components.TopDestination
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.DiscoverScreen
import com.example.ui.screens.MovieDetailScreen
import com.example.ui.screens.SearchFilterScreen
import com.example.ui.screens.VjHubScreen
import com.example.ui.screens.WatchlistScreen
import com.example.ui.theme.SilverScreenTheme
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
import kotlinx.coroutines.launch

private object DetailRoutes {
    const val MOVIE_DETAIL = "movie_detail/{movieId}"
    fun movieDetail(movieId: Int): String = "movie_detail/$movieId"
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)

    LaunchedEffect(Unit) {
        if (auth.currentUser == null) {
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = {},
                onUnauthenticated = {},
                scope = this
            )
        }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = {})
    } else {
        key(user.uid) {
            SilverScreenAppShell(user = user, credentialManager = credentialManager)
        }
    }
}

@Composable
private fun SilverScreenAppShell(
    user: FirebaseUser,
    credentialManager: CredentialManager
) {
    val uid = user.uid
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val movieRepository = remember { MovieRepository() }
    val vjRepository = remember(movieRepository) { VjRepository(movieRepository) }

    val discoverViewModel: DiscoverViewModel = viewModel(
        key = "discover_$uid",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                DiscoverViewModel(movieRepository, WatchlistRepository(db), vjRepository, uid)
            }
        }
    )

    val searchViewModel: SearchFilterViewModel = viewModel(
        key = "search_$uid",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                SearchFilterViewModel(movieRepository, WatchlistRepository(db), vjRepository, uid)
            }
        }
    )

    val vjHubViewModel: VjHubViewModel = viewModel(
        key = "vjhub_$uid",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                VjHubViewModel(vjRepository, movieRepository, WatchlistRepository(db), uid)
            }
        }
    )

    val watchlistViewModel: WatchlistViewModel = viewModel(
        key = "watchlist_$uid",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                WatchlistViewModel(WatchlistRepository(db), movieRepository, uid)
            }
        }
    )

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
    val activeMood = (discoverUiState as? UiState.Success)?.data?.selectedMood ?: MoodPreset.ALL

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val isDetailScreen = currentRoute?.startsWith("movie_detail") == true

    val navigateToTopDestination: (TopDestination) -> Unit = { dest ->
        navController.navigate(dest.route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                if (!isDetailScreen) {
                    SilverScreenTopBar(
                        userDisplayName = user.displayName,
                        userEmail = user.email,
                        userPhotoUrl = user.photoUrl?.toString(),
                        activeMood = activeMood,
                        onMoodSelected = { mood -> discoverViewModel.selectMood(mood) },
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
                if (!isDetailScreen && !useNavRail) {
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
                if (!isDetailScreen && useNavRail) {
                    SilverScreenNavRail(
                        currentRoute = currentRoute,
                        onNavigate = navigateToTopDestination,
                        modifier = Modifier.fillMaxHeight()
                    )
                    VerticalDivider(color = androidx.compose.material3.MaterialTheme.colorScheme.outlineVariant)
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
                            .widthIn(max = 1140.dp)
                    ) {
                        composable(TopDestination.DISCOVER.route) {
                            DiscoverScreen(
                                uiState = discoverUiState,
                                onMovieClick = { id -> navController.navigate(DetailRoutes.movieDetail(id)) },
                                onToggleWatchlist = { movie, saved ->
                                    discoverViewModel.toggleWatchlist(movie, saved)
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
                                onToggleWatchlist = searchViewModel::toggleWatchlist,
                                onRetry = searchViewModel::retry
                            )
                        }

                        composable(TopDestination.VJS.route) {
                            val vjUiState by vjHubViewModel.uiState.collectAsStateWithLifecycle()
                            VjHubScreen(
                                uiState = vjUiState,
                                onSelectVj = vjHubViewModel::selectVj,
                                onToggleFollowVj = vjHubViewModel::toggleFollowVj,
                                onMovieClick = { id -> navController.navigate(DetailRoutes.movieDetail(id)) },
                                onToggleWatchlist = vjHubViewModel::toggleWatchlist,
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
                                onMovieClick = { id -> navController.navigate(DetailRoutes.movieDetail(id)) },
                                onToggleWatchedStatus = watchlistViewModel::toggleWatchedStatus,
                                onRemoveMovie = watchlistViewModel::removeMovie,
                                onSelectMood = watchlistViewModel::selectMood,
                                onExploreClick = { navigateToTopDestination(TopDestination.DISCOVER) }
                            )
                        }

                        composable(
                            route = DetailRoutes.MOVIE_DETAIL,
                            arguments = listOf(navArgument("movieId") { type = NavType.IntType })
                        ) { entry ->
                            val movieId = entry.arguments?.getInt("movieId") ?: 0
                            val detailViewModel: MovieDetailViewModel = viewModel(
                                key = "detail_${uid}_$movieId",
                                factory = viewModelFactory {
                                    initializer {
                                        val app = checkNotNull(this[APPLICATION_KEY])
                                        val db = FirebaseFirestore.getInstance(
                                            app.getString(R.string.firestore_database_id)
                                        )
                                        MovieDetailViewModel(
                                            movieId = movieId,
                                            movieRepository = movieRepository,
                                            watchlistRepository = WatchlistRepository(db),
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
                                onBack = { navController.popBackStack() },
                                onMovieClick = { id -> navController.navigate(DetailRoutes.movieDetail(id)) },
                                onToggleWatchlist = detailViewModel::toggleWatchlist,
                                onToggleSimilarWatchlist = detailViewModel::toggleSummaryWatchlist,
                                onToggleWatched = detailViewModel::toggleWatched,
                                onRateMovie = detailViewModel::rateMovie,
                                onRetry = detailViewModel::refresh,
                                onShowMessage = { msg ->
                                    scope.launch { snackbarHostState.showSnackbar(msg) }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
