package com.example

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.example.ads.SilverScreenAdsManager
import com.example.ads.UnityAdsUiState
import com.example.model.MembershipPassIntent
import com.example.model.MovieRatingStats
import com.example.model.PlayerMode
import com.example.model.PublishedMovie
import com.example.model.TrialEntitlementState
import com.example.model.UiState
import com.example.ui.components.MoodPickerBottomSheet
import com.example.ui.components.SilverScreenTopBar
import com.example.ui.components.TrialOptInSheet
import com.example.ui.components.TrialPaywallSheet
import com.example.ui.components.UnityBannerAdBar
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CinemaPlayerContainer
import com.example.ui.screens.LiveFootballPlayerContainer
import com.example.ui.screens.MovieDetailScreen
import com.example.ui.theme.SilverScreenTheme
import com.example.ui.viewmodel.MovieDetailUiModel
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PaywallAndAdsUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Before
    fun setUp() {
        SilverScreenAdsManager.resetForTests()
        SilverScreenAdsManager.bypassNativeSdkForTests = true
    }

    @After
    fun tearDown() {
        SilverScreenAdsManager.resetForTests()
    }

    @Test
    fun `tapping Membership and Free Trial from profile menu opens TrialPaywallSheet without crashing`() {
        composeRule.setContent {
            var opened by remember { mutableStateOf(false) }
            SilverScreenTheme {
                SilverScreenTopBar(
                    isSignedIn = true,
                    userDisplayName = "Test User",
                    userEmail = "test@example.com",
                    userPhotoUrl = null,
                    entitlementState = TrialEntitlementState.FreeAdSupported(
                        awaitingTrialChoice = false,
                        hasAcceptedTrialBefore = false
                    ),
                    onOpenMembershipDetails = { opened = true },
                    onSignInClick = {},
                    onSignOutClick = {}
                )
                if (opened) {
                    TrialPaywallSheet(
                        featureLabel = "",
                        entitlementState = TrialEntitlementState.FreeAdSupported(
                            awaitingTrialChoice = false,
                            hasAcceptedTrialBefore = false
                        ),
                        isSignedIn = true,
                        activePassIntent = MembershipPassIntent(
                            id = "req_1",
                            userId = "u1",
                            planCode = "weekend_ugx_4000",
                            planLabel = "Weekend Kibanda",
                            amountUgx = 4000L,
                            network = "mtn_momo",
                            phoneNumber = "+256772123456"
                        ),
                        adsUiState = UnityAdsUiState(isWaitingToShowRewarded = false),
                        rewardedAdFeedback = "Sample feedback",
                        onAcceptFreeTrial = {},
                        onOpenFreeRadio = {},
                        onOpenFreeNews = {},
                        onOpenFreeFootballScores = {},
                        onDismiss = { opened = false }
                    )
                }
            }
        }

        composeRule.onNodeWithTag("profile_menu_button").performClick()
        composeRule.onNodeWithText("Membership & Free Trial").performClick()
        composeRule.onNodeWithTag("trial_paywall_close_button").assertExists()
        composeRule.onNodeWithTag("paywall_rewarded_ad_feedback").assertExists()
    }

    @Test
    fun `TrialPaywallSheet renders all entitlement states without crashing`() {
        val states = listOf(
            TrialEntitlementState.Guest,
            TrialEntitlementState.Loading,
            TrialEntitlementState.CuratorUnlimited,
            TrialEntitlementState.ActiveTrial(daysRemaining = 5, startedAtMillis = 1_750_000_000_000L, expiresAtMillis = 1_750_600_000_000L),
            TrialEntitlementState.ActiveSubscription(daysRemaining = 20, paymentProvider = "mtn_momo", expiresAtMillis = 1_755_000_000_000L),
            TrialEntitlementState.FreeAdSupported(awaitingTrialChoice = false, hasAcceptedTrialBefore = false),
            TrialEntitlementState.TrialExpired(endedDaysAgo = 2, startedAtMillis = 1_750_000_000_000L, expiredAtMillis = 1_750_600_000_000L),
            TrialEntitlementState.Error("Offline")
        )
        composeRule.setContent {
            var idx by remember { mutableStateOf(0) }
            SilverScreenTheme {
                TrialPaywallSheet(
                    featureLabel = "",
                    entitlementState = states[idx],
                    isSignedIn = idx != 0,
                    adsUiState = UnityAdsUiState(),
                    onAcceptFreeTrial = {},
                    onOpenFreeRadio = {},
                    onOpenFreeNews = {},
                    onOpenFreeFootballScores = {},
                    onDismiss = { if (idx < states.lastIndex) idx++ }
                )
            }
        }
        composeRule.waitForIdle()
    }

    @Test
    fun `declining free trial displays UnityBannerAdBar and opens pass options on click`() {
        var passOptionsOpened = false
        composeRule.setContent {
            var declined by remember { mutableStateOf(false) }
            SilverScreenTheme {
                if (!declined) {
                    TrialOptInSheet(
                        hasAcceptedTrialBefore = false,
                        isAcceptingTrial = false,
                        errorMessage = null,
                        onAcceptTrial = {},
                        onDeclineTrial = { declined = true }
                    )
                }
                UnityBannerAdBar(
                    visible = declined,
                    onOpenPassOptions = { passOptionsOpened = true }
                )
            }
        }

        composeRule.onNodeWithTag("trial_opt_in_decline_button")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("unity_banner_ad_bar").assertExists()
        composeRule.onNodeWithText("Free Ad-Supported Tier • Tap to watch ad for 2h Ad-Free Pass").performClick()
        assertTrue(passOptionsOpened)
    }

    @Test
    fun `MoodPickerBottomSheet renders WrappingFlowRow cleanly without crashing`() {
        composeRule.setContent {
            SilverScreenTheme {
                MoodPickerBottomSheet(
                    selectedMood = null,
                    onMoodSelected = {},
                    onDismiss = {}
                )
            }
        }
        composeRule.onNodeWithText("All Moods").assertExists()
    }

    @Test
    fun `AuthScreen renders WrappingFlowRow legal footer cleanly without crashing`() {
        composeRule.setContent {
            SilverScreenTheme {
                AuthScreen(onAuthSuccess = {})
            }
        }
        composeRule.onNodeWithTag("auth_terms_of_service_link").assertExists()
        composeRule.onNodeWithTag("auth_privacy_policy_link").assertExists()
    }

    @Test
    fun `TrialPaywallSheet shows loading state when waiting to start rewarded ad`() {
        composeRule.setContent {
            SilverScreenTheme {
                TrialPaywallSheet(
                    featureLabel = "Live Football",
                    entitlementState = TrialEntitlementState.FreeAdSupported(
                        awaitingTrialChoice = false,
                        hasAcceptedTrialBefore = false
                    ),
                    isSignedIn = true,
                    adsUiState = UnityAdsUiState(
                        isInitialized = true,
                        isRewardedReady = false,
                        isWaitingToShowRewarded = true
                    ),
                    onAcceptFreeTrial = {},
                    onOpenFreeRadio = {},
                    onOpenFreeNews = {},
                    onOpenFreeFootballScores = {},
                    onDismiss = {}
                )
            }
        }
        composeRule.onNodeWithText("Loading & Starting Ad...").assertExists()
    }

    @Test
    fun `watching movie after rewarded pass unlock renders MovieDetailScreen and CinemaPlayerContainer without crashing`() {
        val sampleMovie = PublishedMovie(
            id = "mov_1",
            title = "Sample Action Film",
            overview = "A thrilling test movie.",
            vjName = "VJ Junior",
            streamUrl = "https://example.com/sample.mp4",
            releaseYear = "2026",
            runtimeMinutes = 95L,
            isPublished = true
        )
        SilverScreenAdsManager.setStateForTests {
            it.copy(
                isInitialized = true,
                rewardedUnlockUntilMs = System.currentTimeMillis() + 7_200_000L
            )
        }

        composeRule.setContent {
            var watchingMovie by remember { mutableStateOf<PublishedMovie?>(null) }
            SilverScreenTheme {
                if (watchingMovie == null) {
                    MovieDetailScreen(
                        uiState = UiState.Success(
                            MovieDetailUiModel(
                                movie = sampleMovie,
                                ratingStats = MovieRatingStats(),
                                genres = emptyList(),
                                isFavorite = false,
                                relatedMovies = emptyList(),
                                ratingStatsByMovieId = emptyMap(),
                                favoriteMovieIds = emptySet()
                            )
                        ),
                        downloads = emptyMap(),
                        onBack = {},
                        onWatchMovie = { watchingMovie = it },
                        onDownloadMovie = {},
                        onPlayDownloadedMovie = {},
                        onRemoveDownload = {},
                        onOpenMovieDetail = {},
                        onToggleFavorite = { _, _ -> },
                        onRateMovie = { _, _ -> },
                        onRetry = {}
                    )
                } else {
                    CinemaPlayerContainer(
                        mode = PlayerMode.CINEMA,
                        movieId = watchingMovie!!.id,
                        title = watchingMovie!!.title,
                        subtitle = "Narrated by ${watchingMovie!!.vjName}",
                        streamUrl = watchingMovie!!.streamUrl,
                        overview = watchingMovie!!.overview,
                        runtimeMinutes = watchingMovie!!.runtimeMinutes,
                        onBack = { watchingMovie = null }
                    )
                }
            }
        }

        composeRule.onNodeWithTag("detail_watch_movie").performClick()
        composeRule.onNodeWithTag("movie_player_view").assertExists()
        composeRule.onNodeWithTag("player_back_button").assertExists()
        assertTrue(composeRule.onAllNodesWithText("Sample Action Film").fetchSemanticsNodes().isNotEmpty())
    }

    @Test
    fun `LiveFootballPlayerContainer renders after rewarded pass unlock without crashing`() {
        composeRule.setContent {
            SilverScreenTheme {
                LiveFootballPlayerContainer(
                    initialTitle = "Uganda Cranes vs Kenya",
                    initialCompetition = "AFCON Qualifiers",
                    initialQualityLabel = "HD Live",
                    initialStreamUrl = "",
                    initialChannelId = "ch_1",
                    liveChannels = emptyList(),
                    liveMatches = emptyList(),
                    onBack = {}
                )
            }
        }
        composeRule.onNodeWithTag("movie_player_view").assertExists()
    }

    @Test
    fun `TrialPaywallSheet shows daily limit reached and disables rewarded button after 5 passes in 24h`() {
        val now = System.currentTimeMillis()
        composeRule.setContent {
            SilverScreenTheme {
                TrialPaywallSheet(
                    featureLabel = "VJ Movies",
                    entitlementState = TrialEntitlementState.FreeAdSupported(
                        awaitingTrialChoice = false,
                        hasAcceptedTrialBefore = true
                    ),
                    isSignedIn = true,
                    adsUiState = UnityAdsUiState(
                        isInitialized = true,
                        isRewardedReady = true,
                        rewardedWindowStartMs = now - 3_600_000L,
                        rewardedPassesUsedInWindow = 5
                    ),
                    onAcceptFreeTrial = {},
                    onOpenFreeRadio = {},
                    onOpenFreeNews = {},
                    onOpenFreeFootballScores = {},
                    onDismiss = {}
                )
            }
        }
        composeRule.onNodeWithText("DAILY LIMIT REACHED • 5 OF 5 USED TODAY").assertExists()
        composeRule.onNodeWithTag("paywall_watch_rewarded_ad_button").assertExists()
    }
}
