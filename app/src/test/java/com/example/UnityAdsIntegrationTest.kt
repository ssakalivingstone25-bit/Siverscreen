package com.example

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.test.core.app.ApplicationProvider
import com.example.ads.SilverScreenAdsConfig
import com.example.ads.SilverScreenAdsManager
import com.example.ads.UnityAdsUiState
import com.example.ui.components.findActivity
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class UnityAdsIntegrationTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        SilverScreenAdsManager.resetForTests()
    }

    @After
    fun tearDown() {
        SilverScreenAdsManager.resetForTests()
    }

    @Test
    fun `unity ads config uses configured game id and placement ids`() {
        assertEquals("800460799", SilverScreenAdsConfig.UNITY_GAME_ID)
        assertEquals("BP_Banner_Android", SilverScreenAdsConfig.BANNER_PLACEMENT_ID)
        assertEquals("BP_Rewarded_Android", SilverScreenAdsConfig.REWARDED_PLACEMENT_ID)
        assertEquals("BP_Interstitial_Android", SilverScreenAdsConfig.INTERSTITIAL_PLACEMENT_ID)
    }

    @Test
    fun `canShowInterstitial respects readiness, kids mode, paid plan, rewarded pass, and cooldown`() {
        val now = 1_000_000L
        val readyState = UnityAdsUiState(
            isSupported = true,
            isInitialized = true,
            isInterstitialReady = true,
            isShowingFullScreenAd = false,
            lastInterstitialShownAtMs = 0L,
            rewardedUnlockUntilMs = 0L
        )

        assertTrue(
            SilverScreenAdsManager.canShowInterstitial(
                stateSnapshot = readyState,
                isKidsMode = false,
                hasPaidSubscription = false,
                nowMs = now
            )
        )

        // Blocked during Kids Mode
        assertFalse(
            SilverScreenAdsManager.canShowInterstitial(
                stateSnapshot = readyState,
                isKidsMode = true,
                hasPaidSubscription = false,
                nowMs = now
            )
        )

        // Blocked for active Paid Subscribers
        assertFalse(
            SilverScreenAdsManager.canShowInterstitial(
                stateSnapshot = readyState,
                isKidsMode = false,
                hasPaidSubscription = true,
                nowMs = now
            )
        )

        // Blocked while Rewarded Pass is active
        assertFalse(
            SilverScreenAdsManager.canShowInterstitial(
                stateSnapshot = readyState.copy(rewardedUnlockUntilMs = now + 60_000L),
                isKidsMode = false,
                hasPaidSubscription = false,
                nowMs = now
            )
        )

        // Blocked within 3-minute cooldown
        assertFalse(
            SilverScreenAdsManager.canShowInterstitial(
                stateSnapshot = readyState.copy(lastInterstitialShownAtMs = now - 30_000L),
                isKidsMode = false,
                hasPaidSubscription = false,
                nowMs = now
            )
        )

        // Allowed again once cooldown elapsed
        assertTrue(
            SilverScreenAdsManager.canShowInterstitial(
                stateSnapshot = readyState.copy(
                    lastInterstitialShownAtMs = now - SilverScreenAdsConfig.INTERSTITIAL_COOLDOWN_MS
                ),
                isKidsMode = false,
                hasPaidSubscription = false,
                nowMs = now
            )
        )
    }

    @Test
    fun `rewarded pass remaining label formats hours and minutes cleanly`() {
        val now = 10_000_000L
        val expired = UnityAdsUiState(rewardedUnlockUntilMs = now - 1L)
        assertFalse(expired.hasActiveRewardedPass(now))
        assertNull(expired.rewardedPassRemainingLabel(now))

        val twoHours = UnityAdsUiState(rewardedUnlockUntilMs = now + 2L * 60L * 60L * 1000L)
        assertTrue(twoHours.hasActiveRewardedPass(now))
        assertEquals("2h left", twoHours.rewardedPassRemainingLabel(now))

        val ninetyMins = UnityAdsUiState(rewardedUnlockUntilMs = now + 90L * 60L * 1000L)
        assertEquals("1h 30m left", ninetyMins.rewardedPassRemainingLabel(now))
    }

    @Test
    fun `manager handles null activity and initialization safely without crashing`() {
        SilverScreenAdsManager.initialize(context, testMode = true, isKidsMode = false)
        SilverScreenAdsManager.setKidsMode(context, true)
        assertTrue(SilverScreenAdsManager.state.value.isKidsMode)

        var proceeded = false
        SilverScreenAdsManager.showInterstitialIfReady(
            activity = null,
            isKidsMode = false,
            hasPaidSubscription = false,
            onProceed = { proceeded = true }
        )
        assertTrue(proceeded)

        var notCompletedMessage: String? = null
        SilverScreenAdsManager.showRewardedAd(
            activity = null,
            onRewardGranted = {},
            onNotCompleted = { msg -> notCompletedMessage = msg }
        )
        assertNotNull(notCompletedMessage)
    }

    @Test
    fun `findActivity safely unwraps wrapped activity or returns null for application context`() {
        assertNull(context.findActivity())

        val activity = Robolectric.buildActivity(Activity::class.java).create().get()
        val wrapped = ContextWrapper(ContextWrapper(activity))
        assertSame(activity, wrapped.findActivity())
    }
}
