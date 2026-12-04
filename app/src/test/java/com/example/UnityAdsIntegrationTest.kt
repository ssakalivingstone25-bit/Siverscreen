package com.example

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.test.core.app.ApplicationProvider
import com.example.ads.SilverScreenAdsConfig
import com.example.ads.SilverScreenAdsManager
import com.example.ads.UnityAdsUiState
import com.example.data.local.TrialDecision
import com.example.data.local.TrialDecisionStore
import com.example.model.TrialEntitlementState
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
        SilverScreenAdsManager.clearPrefsForTests(context)
        SilverScreenAdsManager.bypassNativeSdkForTests = true
    }

    @After
    fun tearDown() {
        SilverScreenAdsManager.clearPrefsForTests(context)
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

    @Test
    fun `ad-supported entitlements show interstitials while active trial and paid plans suppress them`() {
        val now = 2_000_000L
        val readyState = UnityAdsUiState(
            isSupported = true,
            isInitialized = true,
            isInterstitialReady = true
        )

        fun isAdFree(state: TrialEntitlementState): Boolean =
            state is TrialEntitlementState.CuratorUnlimited ||
                state is TrialEntitlementState.ActiveSubscription ||
                state is TrialEntitlementState.ActiveTrial

        assertTrue(
            SilverScreenAdsManager.canShowInterstitial(
                stateSnapshot = readyState,
                isKidsMode = false,
                hasPaidSubscription = isAdFree(TrialEntitlementState.FreeAdSupported()),
                nowMs = now
            )
        )

        assertTrue(
            SilverScreenAdsManager.canShowInterstitial(
                stateSnapshot = readyState,
                isKidsMode = false,
                hasPaidSubscription = isAdFree(TrialEntitlementState.TrialExpired()),
                nowMs = now
            )
        )

        assertFalse(
            SilverScreenAdsManager.canShowInterstitial(
                stateSnapshot = readyState,
                isKidsMode = false,
                hasPaidSubscription = isAdFree(TrialEntitlementState.ActiveTrial(daysRemaining = 7)),
                nowMs = now
            )
        )

        assertFalse(
            SilverScreenAdsManager.canShowInterstitial(
                stateSnapshot = readyState,
                isKidsMode = false,
                hasPaidSubscription = isAdFree(TrialEntitlementState.CuratorUnlimited),
                nowMs = now
            )
        )
    }

    @Test
    fun `trial decision store persists per-user choice and emits update ticks`() {
        val store = TrialDecisionStore(context)
        val initialTick = TrialDecisionStore.decisionUpdateTick.value
        assertEquals(TrialDecision.UNDECIDED, store.getDecision("user_1"))
        assertEquals(TrialDecision.UNDECIDED, store.getDecision("user_2"))

        store.setDecision("user_1", TrialDecision.DECLINED_AD_SUPPORTED)
        assertEquals(TrialDecision.DECLINED_AD_SUPPORTED, store.getDecision("user_1"))
        assertEquals(TrialDecision.UNDECIDED, store.getDecision("user_2"))
        assertTrue(TrialDecisionStore.decisionUpdateTick.value > initialTick)

        store.setDecision("user_2", TrialDecision.ACCEPTED_TRIAL)
        assertEquals(TrialDecision.ACCEPTED_TRIAL, store.getDecision("user_2"))
    }

    @Test
    fun `rewarded pass allows 5 completions in 24h, blocks 6th before ad show, and resets after 24h`() {
        val baseNow = System.currentTimeMillis() - 600_000L
        repeat(5) { idx ->
            val granted = SilverScreenAdsManager.recordRewardedPassCompletion(
                context = context,
                nowMs = baseNow + idx * 60_000L
            )
            assertTrue("Expected pass #${idx + 1} to be granted", granted)
        }

        // 6th attempt inside 24h window must be rejected
        assertFalse(
            SilverScreenAdsManager.recordRewardedPassCompletion(
                context = context,
                nowMs = baseNow + 300_000L
            )
        )
        assertEquals(5, SilverScreenAdsManager.state.value.rewardedPassesUsedInWindow)
        assertTrue(SilverScreenAdsManager.state.value.isDailyRewardedCapReached(baseNow + 300_000L))
        assertEquals(0, SilverScreenAdsManager.state.value.remainingDailyRewardedPasses(baseNow + 300_000L))

        // Calling showRewardedAd when daily cap is reached must immediately call onNotCompleted without starting an ad
        val activity = Robolectric.buildActivity(Activity::class.java).create().get()
        SilverScreenAdsManager.setStateForTests {
            it.copy(
                isSupported = true,
                isInitialized = true,
                isRewardedReady = true
            )
        }

        var deniedMessage: String? = null
        SilverScreenAdsManager.showRewardedAd(
            activity = activity,
            onRewardGranted = {},
            onNotCompleted = { msg -> deniedMessage = msg }
        )
        assertNotNull(deniedMessage)
        assertTrue(deniedMessage!!.contains("Daily limit reached"))
        assertFalse(SilverScreenAdsManager.state.value.isShowingFullScreenAd)

        // Reset after 24h window expires
        val after24h = baseNow + SilverScreenAdsManager.DAY_WINDOW_MS + 1_000L
        assertFalse(SilverScreenAdsManager.state.value.isDailyRewardedCapReached(after24h))
        assertEquals(5, SilverScreenAdsManager.state.value.remainingDailyRewardedPasses(after24h))

        val grantedAfterReset = SilverScreenAdsManager.recordRewardedPassCompletion(
            context = context,
            nowMs = after24h
        )
        assertTrue(grantedAfterReset)
        assertEquals(1, SilverScreenAdsManager.state.value.rewardedPassesUsedInWindow)
    }
}
