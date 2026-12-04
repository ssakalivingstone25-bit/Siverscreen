package com.example.ads

import android.app.Activity
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.compose.runtime.Immutable
import com.example.BuildConfig
import com.example.notifications.ParentalControlStore
import com.unity3d.ads.IUnityAdsInitializationListener
import com.unity3d.ads.IUnityAdsLoadListener
import com.unity3d.ads.IUnityAdsShowListener
import com.unity3d.ads.UnityAds
import com.unity3d.ads.UnityAdsShowOptions
import com.unity3d.ads.metadata.MetaData
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.lang.ref.WeakReference
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

@Immutable
data class UnityAdsUiState(
    val isSupported: Boolean = true,
    val isInitialized: Boolean = false,
    val isInitializing: Boolean = false,
    val isTestMode: Boolean = BuildConfig.DEBUG,
    val isKidsMode: Boolean = false,
    val isInterstitialReady: Boolean = false,
    val isRewardedReady: Boolean = false,
    val isLoadingInterstitial: Boolean = false,
    val isLoadingRewarded: Boolean = false,
    val isWaitingToShowRewarded: Boolean = false,
    val isShowingFullScreenAd: Boolean = false,
    val rewardedUnlockUntilMs: Long = 0L,
    val rewardedPassesUsedInWindow: Int = 0,
    val rewardedWindowStartMs: Long = 0L,
    val rewardedDailyLimit: Int = SilverScreenAdsManager.DAILY_REWARDED_PASS_LIMIT,
    val lastInterstitialShownAtMs: Long = 0L,
    val lastError: String? = null
) {
    fun hasActiveRewardedPass(nowMs: Long = System.currentTimeMillis()): Boolean =
        rewardedUnlockUntilMs > nowMs

    fun isRewardedWindowActive(nowMs: Long = System.currentTimeMillis()): Boolean =
        rewardedWindowStartMs > 0L &&
            nowMs >= rewardedWindowStartMs &&
            (nowMs - rewardedWindowStartMs) < SilverScreenAdsManager.DAY_WINDOW_MS

    fun effectivePassesUsedToday(nowMs: Long = System.currentTimeMillis()): Int =
        if (isRewardedWindowActive(nowMs)) rewardedPassesUsedInWindow.coerceAtLeast(0) else 0

    fun remainingDailyRewardedPasses(nowMs: Long = System.currentTimeMillis()): Int =
        (rewardedDailyLimit - effectivePassesUsedToday(nowMs)).coerceAtLeast(0)

    fun isDailyRewardedCapReached(nowMs: Long = System.currentTimeMillis()): Boolean =
        remainingDailyRewardedPasses(nowMs) <= 0

    fun dailyCapResetRemainingLabel(nowMs: Long = System.currentTimeMillis()): String? {
        if (!isRewardedWindowActive(nowMs) || !isDailyRewardedCapReached(nowMs)) return null
        val remainingMs = (rewardedWindowStartMs + SilverScreenAdsManager.DAY_WINDOW_MS) - nowMs
        if (remainingMs <= 0L) return null
        val totalMinutes = ((remainingMs + 59_999L) / 60_000L).toInt().coerceAtLeast(1)
        val hours = totalMinutes / 60
        val mins = totalMinutes % 60
        return when {
            hours > 0 && mins > 0 -> "${hours}h ${mins}m"
            hours > 0 -> "${hours}h"
            else -> "${mins}m"
        }
    }

    fun rewardedPassRemainingLabel(nowMs: Long = System.currentTimeMillis()): String? {
        val remainingMs = rewardedUnlockUntilMs - nowMs
        if (remainingMs <= 0L) return null
        val totalMinutes = ((remainingMs + 59_999L) / 60_000L).toInt().coerceAtLeast(1)
        val hours = totalMinutes / 60
        val mins = totalMinutes % 60
        return when {
            hours > 0 && mins > 0 -> "${hours}h ${mins}m left"
            hours > 0 -> "${hours}h left"
            else -> "${mins}m left"
        }
    }
}

/**
 * Lifecycle-safe coordinator for Unity Ads SDK initialization, preloading,
 * frequency-capped interstitials, and rewarded video passes.
 */
object SilverScreenAdsManager {
    private const val TAG = "SilverScreenAds"
    private const val PREFS_NAME = "silverscreen_ads_prefs"
    private const val KEY_REWARDED_UNTIL_MS = "rewarded_unlock_until_ms"
    private const val KEY_LAST_INTERSTITIAL_MS = "last_interstitial_shown_at_ms"
    private const val KEY_REWARDED_WINDOW_START_MS = "rewarded_window_start_ms"
    private const val KEY_REWARDED_DAILY_COUNT = "rewarded_daily_count"

    const val DAILY_REWARDED_PASS_LIMIT = 5
    const val DAY_WINDOW_MS = 24L * 60L * 60L * 1000L

    private const val MAX_AD_LOAD_RETRIES = 3
    private const val AD_RETRY_DELAY_MS = 10_000L
    private const val REWARDED_WAIT_TIMEOUT_MS = 12_000L

    private data class PendingRewardedRequest(
        val activityRef: WeakReference<Activity>,
        val onRewardGranted: () -> Unit,
        val onNotCompleted: (String) -> Unit
    )

    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }
    private val initRequested = AtomicBoolean(false)
    private val loadingInterstitial = AtomicBoolean(false)
    private val loadingRewarded = AtomicBoolean(false)
    private val interstitialRetryCount = AtomicInteger(0)
    private val rewardedRetryCount = AtomicInteger(0)

    @Volatile
    internal var bypassNativeSdkForTests: Boolean = false

    @Volatile
    private var pendingRewarded: PendingRewardedRequest? = null
    private val pendingRewardedTimeoutRunnable = Runnable {
        val pending = pendingRewarded ?: return@Runnable
        pendingRewarded = null
        _state.update { it.copy(isWaitingToShowRewarded = false) }
        pending.onNotCompleted("Rewarded ad is taking too long to load. Please check your connection and try again.")
    }

    private val _state = MutableStateFlow(UnityAdsUiState())
    val state: StateFlow<UnityAdsUiState> = _state.asStateFlow()

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    fun initialize(
        context: Context,
        testMode: Boolean = BuildConfig.DEBUG,
        isKidsMode: Boolean = runCatching {
            ParentalControlStore(context).isKidsModeEnabled()
        }.getOrDefault(false)
    ) {
        val appContext = context.applicationContext ?: context
        restorePersistedTimestamps(appContext, isKidsMode, testMode)

        val supported = runCatching { UnityAds.isSupported }.getOrDefault(false)
        if (!supported) {
            _state.update {
                it.copy(
                    isSupported = false,
                    isInitialized = false,
                    isInitializing = false,
                    lastError = "Unity Ads is not supported on this device."
                )
            }
            return
        }

        applyUnityPrivacyMetaData(appContext, isKidsMode)
        if (bypassNativeSdkForTests) {
            return
        }

        val alreadyInitialized = runCatching { UnityAds.isInitialized }.getOrDefault(false)
        if (alreadyInitialized) {
            _state.update {
                it.copy(
                    isSupported = true,
                    isInitialized = true,
                    isInitializing = false,
                    isTestMode = testMode,
                    isKidsMode = isKidsMode,
                    lastError = null
                )
            }
            preloadInterstitial(appContext)
            preloadRewarded(appContext)
            return
        }

        if (!initRequested.compareAndSet(false, true)) {
            return
        }

        _state.update {
            it.copy(
                isSupported = true,
                isInitializing = true,
                isTestMode = testMode,
                isKidsMode = isKidsMode,
                lastError = null
            )
        }

        runCatching {
            UnityAds.initialize(
                appContext,
                SilverScreenAdsConfig.UNITY_GAME_ID,
                testMode,
                object : IUnityAdsInitializationListener {
                    override fun onInitializationComplete() {
                        runOnMain {
                            _state.update {
                                it.copy(
                                    isInitialized = true,
                                    isInitializing = false,
                                    lastError = null
                                )
                            }
                            preloadInterstitial(appContext)
                            preloadRewarded(appContext)
                        }
                    }

                    override fun onInitializationFailed(
                        error: UnityAds.UnityAdsInitializationError?,
                        message: String?
                    ) {
                        Log.w(TAG, "Unity Ads init failed [$error]: $message")
                        initRequested.set(false)
                        runOnMain {
                            val pending = pendingRewarded
                            pendingRewarded = null
                            mainHandler.removeCallbacks(pendingRewardedTimeoutRunnable)
                            _state.update {
                                it.copy(
                                    isInitialized = false,
                                    isInitializing = false,
                                    isWaitingToShowRewarded = false,
                                    lastError = message ?: "Ads initialization failed"
                                )
                            }
                            pending?.onNotCompleted("Unable to reach Unity Ads (${message ?: "check internet"}). Try again.")
                        }
                    }
                }
            )
        }.onFailure { err ->
            Log.w(TAG, "Unity Ads initialize threw", err)
            initRequested.set(false)
            val pending = pendingRewarded
            pendingRewarded = null
            runCatching { mainHandler.removeCallbacks(pendingRewardedTimeoutRunnable) }
            _state.update {
                it.copy(
                    isInitialized = false,
                    isInitializing = false,
                    isWaitingToShowRewarded = false,
                    lastError = err.localizedMessage
                )
            }
            pending?.onNotCompleted("Unable to start Unity Ads right now.")
        }
    }

    fun ensureInitialized(
        context: Context,
        testMode: Boolean = _state.value.isTestMode,
        isKidsMode: Boolean = _state.value.isKidsMode
    ) {
        val appContext = context.applicationContext ?: context
        val current = _state.value
        if (!current.isInitialized && !current.isInitializing) {
            initialize(appContext, testMode = testMode, isKidsMode = isKidsMode)
        } else if (current.isInitialized) {
            if (!current.isInterstitialReady) {
                interstitialRetryCount.set(0)
                preloadInterstitial(appContext)
            }
            if (!current.isRewardedReady) {
                rewardedRetryCount.set(0)
                preloadRewarded(appContext)
            }
        }
    }

    fun setKidsMode(context: Context, enabled: Boolean) {
        val appContext = context.applicationContext ?: context
        _state.update { it.copy(isKidsMode = enabled) }
        applyUnityPrivacyMetaData(appContext, enabled)
    }

    private fun applyUnityPrivacyMetaData(context: Context, isKidsMode: Boolean) {
        runCatching {
            val userMetaData = MetaData(context)
            userMetaData["user.nonbehavioral"] = isKidsMode
            userMetaData.commit()
        }.onFailure { err ->
            Log.w(TAG, "Unable to apply Unity Ads MetaData", err)
        }
    }

    private fun restorePersistedTimestamps(context: Context, isKidsMode: Boolean, testMode: Boolean) {
        runCatching {
            val nowMs = System.currentTimeMillis()
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val savedRewardedUntil = prefs.getLong(KEY_REWARDED_UNTIL_MS, 0L)
            val savedLastInterstitial = prefs.getLong(KEY_LAST_INTERSTITIAL_MS, 0L)
            val savedWindowStart = prefs.getLong(KEY_REWARDED_WINDOW_START_MS, 0L)
            val savedDailyCount = prefs.getInt(KEY_REWARDED_DAILY_COUNT, 0)
            val windowExpired = savedWindowStart <= 0L || (nowMs - savedWindowStart) >= DAY_WINDOW_MS
            val activeWindowStart = if (windowExpired) 0L else savedWindowStart
            val activeDailyCount = if (windowExpired) 0 else savedDailyCount.coerceAtLeast(0)
            if (windowExpired && (savedWindowStart > 0L || savedDailyCount > 0)) {
                prefs.edit()
                    .putLong(KEY_REWARDED_WINDOW_START_MS, 0L)
                    .putInt(KEY_REWARDED_DAILY_COUNT, 0)
                    .apply()
            }
            _state.update {
                it.copy(
                    isKidsMode = isKidsMode,
                    isTestMode = testMode,
                    rewardedUnlockUntilMs = maxOf(it.rewardedUnlockUntilMs, savedRewardedUntil),
                    rewardedWindowStartMs = activeWindowStart,
                    rewardedPassesUsedInWindow = activeDailyCount,
                    lastInterstitialShownAtMs = maxOf(it.lastInterstitialShownAtMs, savedLastInterstitial)
                )
            }
        }
    }

    fun preloadInterstitial(context: Context) {
        val current = _state.value
        if (!current.isSupported || !current.isInitialized || current.isInterstitialReady) return
        if (!loadingInterstitial.compareAndSet(false, true)) return

        val appContext = context.applicationContext ?: context
        _state.update { it.copy(isLoadingInterstitial = true) }
        runCatching {
            UnityAds.load(
                SilverScreenAdsConfig.INTERSTITIAL_PLACEMENT_ID,
                object : IUnityAdsLoadListener {
                    override fun onUnityAdsAdLoaded(placementId: String?) {
                        loadingInterstitial.set(false)
                        interstitialRetryCount.set(0)
                        runOnMain {
                            _state.update {
                                it.copy(
                                    isInterstitialReady = true,
                                    isLoadingInterstitial = false
                                )
                            }
                        }
                    }

                    override fun onUnityAdsFailedToLoad(
                        placementId: String?,
                        error: UnityAds.UnityAdsLoadError?,
                        message: String?
                    ) {
                        loadingInterstitial.set(false)
                        Log.d(TAG, "Interstitial failed to load [$error]: $message")
                        runOnMain {
                            _state.update {
                                it.copy(
                                    isInterstitialReady = false,
                                    isLoadingInterstitial = false
                                )
                            }
                        }
                        if (interstitialRetryCount.incrementAndGet() <= MAX_AD_LOAD_RETRIES) {
                            mainHandler.postDelayed({ preloadInterstitial(appContext) }, AD_RETRY_DELAY_MS)
                        }
                    }
                }
            )
        }.onFailure { err ->
            loadingInterstitial.set(false)
            Log.w(TAG, "Interstitial load threw", err)
            _state.update {
                it.copy(
                    isInterstitialReady = false,
                    isLoadingInterstitial = false
                )
            }
        }
    }

    fun preloadRewarded(context: Context) {
        val current = _state.value
        if (!current.isSupported || !current.isInitialized || current.isRewardedReady) return
        if (!loadingRewarded.compareAndSet(false, true)) return

        val appContext = context.applicationContext ?: context
        _state.update { it.copy(isLoadingRewarded = true) }
        runCatching {
            UnityAds.load(
                SilverScreenAdsConfig.REWARDED_PLACEMENT_ID,
                object : IUnityAdsLoadListener {
                    override fun onUnityAdsAdLoaded(placementId: String?) {
                        loadingRewarded.set(false)
                        rewardedRetryCount.set(0)
                        runOnMain {
                            val pending = pendingRewarded
                            pendingRewarded = null
                            mainHandler.removeCallbacks(pendingRewardedTimeoutRunnable)
                            _state.update {
                                it.copy(
                                    isRewardedReady = true,
                                    isLoadingRewarded = false,
                                    isWaitingToShowRewarded = false
                                )
                            }
                            if (pending != null) {
                                showRewardedAd(
                                    activity = pending.activityRef.get(),
                                    onRewardGranted = pending.onRewardGranted,
                                    onNotCompleted = pending.onNotCompleted
                                )
                            }
                        }
                    }

                    override fun onUnityAdsFailedToLoad(
                        placementId: String?,
                        error: UnityAds.UnityAdsLoadError?,
                        message: String?
                    ) {
                        loadingRewarded.set(false)
                        Log.d(TAG, "Rewarded failed to load [$error]: $message")
                        val attempt = rewardedRetryCount.incrementAndGet()
                        runOnMain {
                            val pending = if (attempt > MAX_AD_LOAD_RETRIES) pendingRewarded else null
                            if (pending != null) {
                                pendingRewarded = null
                                mainHandler.removeCallbacks(pendingRewardedTimeoutRunnable)
                            }
                            _state.update {
                                it.copy(
                                    isRewardedReady = false,
                                    isLoadingRewarded = false,
                                    isWaitingToShowRewarded = pendingRewarded != null
                                )
                            }
                            pending?.onNotCompleted("No rewarded video ad is available right now. Please try again shortly.")
                        }
                        if (attempt <= MAX_AD_LOAD_RETRIES) {
                            mainHandler.postDelayed({ preloadRewarded(appContext) }, if (pendingRewarded != null) 2_000L else AD_RETRY_DELAY_MS)
                        }
                    }
                }
            )
        }.onFailure { err ->
            loadingRewarded.set(false)
            Log.w(TAG, "Rewarded load threw", err)
            val pending = pendingRewarded
            pendingRewarded = null
            runCatching { mainHandler.removeCallbacks(pendingRewardedTimeoutRunnable) }
            _state.update {
                it.copy(
                    isRewardedReady = false,
                    isLoadingRewarded = false,
                    isWaitingToShowRewarded = false
                )
            }
            pending?.onNotCompleted("Unable to load rewarded ad right now.")
        }
    }

    fun canShowInterstitial(
        stateSnapshot: UnityAdsUiState = _state.value,
        isKidsMode: Boolean = stateSnapshot.isKidsMode,
        hasPaidSubscription: Boolean = false,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        if (!stateSnapshot.isSupported || !stateSnapshot.isInitialized) return false
        if (!stateSnapshot.isInterstitialReady || stateSnapshot.isShowingFullScreenAd) return false
        if (isKidsMode || hasPaidSubscription) return false
        if (stateSnapshot.hasActiveRewardedPass(nowMs)) return false
        val elapsedSinceLast = nowMs - stateSnapshot.lastInterstitialShownAtMs
        return stateSnapshot.lastInterstitialShownAtMs == 0L ||
            elapsedSinceLast >= SilverScreenAdsConfig.INTERSTITIAL_COOLDOWN_MS
    }

    /**
     * Shows a preloaded interstitial when eligible and cooldown has elapsed, then invokes [onProceed].
     * Always invokes [onProceed] immediately if the ad is unavailable, suppressed, or errors out.
     */
    fun showInterstitialIfReady(
        activity: Activity?,
        isKidsMode: Boolean = _state.value.isKidsMode,
        hasPaidSubscription: Boolean = false,
        onProceed: () -> Unit
    ) {
        val current = _state.value
        val nowMs = System.currentTimeMillis()
        if (activity == null || activity.isFinishing || activity.isDestroyed) {
            onProceed()
            return
        }
        if (!canShowInterstitial(current, isKidsMode = isKidsMode, hasPaidSubscription = hasPaidSubscription, nowMs = nowMs)) {
            if (!isKidsMode && !hasPaidSubscription) {
                if (!current.isInitialized) {
                    initialize(activity.applicationContext, isKidsMode = isKidsMode)
                } else if (!current.isInterstitialReady) {
                    interstitialRetryCount.set(0)
                    preloadInterstitial(activity.applicationContext)
                }
            }
            onProceed()
            return
        }

        val appContext = activity.applicationContext
        val proceeded = AtomicBoolean(false)
        val finishAndProceed: () -> Unit = {
            if (proceeded.compareAndSet(false, true)) {
                runOnMain { onProceed() }
            }
        }

        _state.update {
            it.copy(
                isInterstitialReady = false,
                isShowingFullScreenAd = true
            )
        }

        runCatching {
            UnityAds.show(
                activity,
                SilverScreenAdsConfig.INTERSTITIAL_PLACEMENT_ID,
                UnityAdsShowOptions(),
                object : IUnityAdsShowListener {
                    override fun onUnityAdsShowStart(placementId: String?) = Unit

                    override fun onUnityAdsShowClick(placementId: String?) = Unit

                    override fun onUnityAdsShowComplete(
                        placementId: String?,
                        completionState: UnityAds.UnityAdsShowCompletionState?
                    ) {
                        val shownAt = System.currentTimeMillis()
                        persistLastInterstitialTimestamp(appContext, shownAt)
                        runOnMain {
                            _state.update {
                                it.copy(
                                    isShowingFullScreenAd = false,
                                    lastInterstitialShownAtMs = shownAt
                                )
                            }
                            preloadInterstitial(appContext)
                            finishAndProceed()
                        }
                    }

                    override fun onUnityAdsShowFailure(
                        placementId: String?,
                        error: UnityAds.UnityAdsShowError?,
                        message: String?
                    ) {
                        Log.w(TAG, "Interstitial show failed [$error]: $message")
                        runOnMain {
                            _state.update { it.copy(isShowingFullScreenAd = false) }
                            preloadInterstitial(appContext)
                            finishAndProceed()
                        }
                    }
                }
            )
        }.onFailure { err ->
            Log.w(TAG, "Interstitial show threw", err)
            _state.update { it.copy(isShowingFullScreenAd = false) }
            preloadInterstitial(appContext)
            finishAndProceed()
        }
    }

    /**
     * Launches a Rewarded Ad (`BP_Rewarded_Android`). On full completion, grants a persistent
     * 2-hour Rewarded Pass unlocking cinema, football, and ad-free viewing, capped at
     * [DAILY_REWARDED_PASS_LIMIT] passes (10 hours) per 24 hours.
     */
    fun showRewardedAd(
        activity: Activity?,
        onRewardGranted: () -> Unit,
        onNotCompleted: (String) -> Unit
    ) {
        if (activity == null || activity.isFinishing || activity.isDestroyed) {
            onNotCompleted("Ads require an active screen to play.")
            return
        }
        val appContext = activity.applicationContext
        val nowMs = System.currentTimeMillis()
        syncDailyQuotaFromPrefs(appContext, nowMs)
        val current = _state.value

        if (current.isDailyRewardedCapReached(nowMs)) {
            val resetLabel = current.dailyCapResetRemainingLabel(nowMs)
            val limitMsg = if (resetLabel != null) {
                "Daily limit reached: 5 of 5 rewarded passes (10 hours) used in 24h. Resets in $resetLabel."
            } else {
                "Daily limit reached: Maximum 5 rewarded passes (10 hours) per 24 hours."
            }
            onNotCompleted(limitMsg)
            return
        }

        if (!current.isSupported) {
            onNotCompleted("Unity Ads is not supported on this device.")
            return
        }
        if (current.isShowingFullScreenAd) {
            onNotCompleted("An ad is already open.")
            return
        }
        if (!current.isInitialized || !current.isRewardedReady) {
            pendingRewarded = PendingRewardedRequest(
                activityRef = WeakReference(activity),
                onRewardGranted = onRewardGranted,
                onNotCompleted = onNotCompleted
            )
            mainHandler.removeCallbacks(pendingRewardedTimeoutRunnable)
            mainHandler.postDelayed(pendingRewardedTimeoutRunnable, REWARDED_WAIT_TIMEOUT_MS)
            _state.update { it.copy(isWaitingToShowRewarded = true) }
            if (!current.isInitialized) {
                ensureInitialized(appContext)
            } else {
                rewardedRetryCount.set(0)
                preloadRewarded(appContext)
            }
            return
        }

        _state.update {
            it.copy(
                isRewardedReady = false,
                isShowingFullScreenAd = true
            )
        }

        runCatching {
            UnityAds.show(
                activity,
                SilverScreenAdsConfig.REWARDED_PLACEMENT_ID,
                UnityAdsShowOptions(),
                object : IUnityAdsShowListener {
                    override fun onUnityAdsShowStart(placementId: String?) = Unit

                    override fun onUnityAdsShowClick(placementId: String?) = Unit

                    override fun onUnityAdsShowComplete(
                        placementId: String?,
                        completionState: UnityAds.UnityAdsShowCompletionState?
                    ) {
                        val completed = completionState == UnityAds.UnityAdsShowCompletionState.COMPLETED
                        val completionNowMs = System.currentTimeMillis()
                        val granted = if (completed) {
                            recordRewardedPassCompletion(appContext, completionNowMs)
                        } else {
                            false
                        }
                        runOnMain {
                            _state.update { it.copy(isShowingFullScreenAd = false) }
                            preloadRewarded(appContext)
                            if (granted) {
                                onRewardGranted()
                            } else if (completed) {
                                onNotCompleted("Daily limit reached: Maximum 5 rewarded passes (10 hours) per 24 hours.")
                            } else {
                                onNotCompleted("Watch the full short ad to unlock your 2-hour Rewarded Pass.")
                            }
                        }
                    }

                    override fun onUnityAdsShowFailure(
                        placementId: String?,
                        error: UnityAds.UnityAdsShowError?,
                        message: String?
                    ) {
                        Log.w(TAG, "Rewarded show failed [$error]: $message")
                        runOnMain {
                            _state.update { it.copy(isShowingFullScreenAd = false) }
                            preloadRewarded(appContext)
                            onNotCompleted("Unable to show rewarded ad right now. Please try again.")
                        }
                    }
                }
            )
        }.onFailure { err ->
            Log.w(TAG, "Rewarded show threw", err)
            _state.update { it.copy(isShowingFullScreenAd = false) }
            preloadRewarded(appContext)
            onNotCompleted("Unable to start rewarded ad right now.")
        }
    }

    private fun syncDailyQuotaFromPrefs(context: Context, nowMs: Long) {
        runCatching {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val savedStart = prefs.getLong(KEY_REWARDED_WINDOW_START_MS, 0L)
            val savedCount = prefs.getInt(KEY_REWARDED_DAILY_COUNT, 0)
            val windowExpired = savedStart <= 0L || nowMs < savedStart || (nowMs - savedStart) >= DAY_WINDOW_MS
            val effectiveStart = if (windowExpired) 0L else savedStart
            val effectiveCount = if (windowExpired) 0 else savedCount.coerceAtLeast(0)
            if (windowExpired && (savedStart > 0L || savedCount > 0)) {
                prefs.edit()
                    .putLong(KEY_REWARDED_WINDOW_START_MS, 0L)
                    .putInt(KEY_REWARDED_DAILY_COUNT, 0)
                    .apply()
            }
            _state.update { current ->
                // Preserve any higher in-memory test state if prefs haven't been initialized yet
                val useWindowStart = if (current.isRewardedWindowActive(nowMs) && effectiveStart == 0L) {
                    current.rewardedWindowStartMs
                } else {
                    effectiveStart
                }
                val useCount = if (current.isRewardedWindowActive(nowMs) && effectiveStart == 0L) {
                    current.rewardedPassesUsedInWindow
                } else {
                    effectiveCount
                }
                current.copy(
                    rewardedWindowStartMs = useWindowStart,
                    rewardedPassesUsedInWindow = useCount
                )
            }
        }
    }

    @Synchronized
    internal fun recordRewardedPassCompletion(context: Context, nowMs: Long = System.currentTimeMillis()): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val savedStart = prefs.getLong(KEY_REWARDED_WINDOW_START_MS, 0L)
        val savedCount = prefs.getInt(KEY_REWARDED_DAILY_COUNT, 0)
        val windowExpired = savedStart <= 0L || nowMs < savedStart || (nowMs - savedStart) >= DAY_WINDOW_MS
        val currentStart = if (windowExpired) nowMs else savedStart
        val currentCount = if (windowExpired) 0 else savedCount.coerceAtLeast(0)

        if (currentCount >= DAILY_REWARDED_PASS_LIMIT) {
            _state.update {
                it.copy(
                    rewardedWindowStartMs = currentStart,
                    rewardedPassesUsedInWindow = currentCount
                )
            }
            return false
        }

        val nextCount = currentCount + 1
        val unlockUntil = maxOf(nowMs, _state.value.rewardedUnlockUntilMs) +
            SilverScreenAdsConfig.REWARDED_PASS_DURATION_MS

        prefs.edit()
            .putLong(KEY_REWARDED_WINDOW_START_MS, currentStart)
            .putInt(KEY_REWARDED_DAILY_COUNT, nextCount)
            .putLong(KEY_REWARDED_UNTIL_MS, unlockUntil)
            .apply()

        _state.update {
            it.copy(
                rewardedWindowStartMs = currentStart,
                rewardedPassesUsedInWindow = nextCount,
                rewardedUnlockUntilMs = unlockUntil
            )
        }
        return true
    }

    private fun persistLastInterstitialTimestamp(context: Context, shownAtMs: Long) {
        runCatching {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putLong(KEY_LAST_INTERSTITIAL_MS, shownAtMs)
                .apply()
        }
    }

    fun cancelPendingRewarded() {
        pendingRewarded = null
        runCatching { mainHandler.removeCallbacks(pendingRewardedTimeoutRunnable) }
        _state.update { it.copy(isWaitingToShowRewarded = false) }
    }

    internal fun setStateForTests(transform: (UnityAdsUiState) -> UnityAdsUiState) {
        _state.update(transform)
    }

    internal fun clearPrefsForTests(context: Context) {
        runCatching {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().clear().commit()
        }
    }

    internal fun resetForTests() {
        runCatching { mainHandler.removeCallbacksAndMessages(null) }
        bypassNativeSdkForTests = false
        pendingRewarded = null
        initRequested.set(false)
        loadingInterstitial.set(false)
        loadingRewarded.set(false)
        interstitialRetryCount.set(0)
        rewardedRetryCount.set(0)
        _state.value = UnityAdsUiState()
    }
}
