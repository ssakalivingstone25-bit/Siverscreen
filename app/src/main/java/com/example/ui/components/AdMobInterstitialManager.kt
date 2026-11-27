package com.example.ui.components

import android.app.Activity
import android.content.Context
import android.util.Log
import com.example.BuildConfig
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback

object AdMobInterstitialManager {
    private var interstitialAd: InterstitialAd? = null
    private var isLoading = false
    private var isShowing = false

    private const val TEST_INTERSTITIAL_ID = "ca-app-pub-3940256099942544/1033173712"
    const val LIVE_INTERSTITIAL_ID = "ca-app-pub-4740792527987743/9728008634"

    // When sharing APK with users, this ensures real live ads are requested
    var useLiveAdsAlways: Boolean = true

    fun loadAd(context: Context) {
        if (interstitialAd != null || isLoading) return
        isLoading = true
        val appContext = context.applicationContext
        val adUnitId = if (useLiveAdsAlways || !BuildConfig.DEBUG) LIVE_INTERSTITIAL_ID else TEST_INTERSTITIAL_ID
        val adRequest = AdRequest.Builder().build()

        runCatching {
            InterstitialAd.load(
                appContext,
                adUnitId,
                adRequest,
                object : InterstitialAdLoadCallback() {
                    override fun onAdLoaded(ad: InterstitialAd) {
                        interstitialAd = ad
                        isLoading = false
                        Log.d("AdMobInterstitial", "Interstitial ad loaded successfully.")
                    }

                    override fun onAdFailedToLoad(loadAdError: LoadAdError) {
                        interstitialAd = null
                        isLoading = false
                        Log.w("AdMobInterstitial", "Interstitial failed to load: ${loadAdError.message}")
                    }
                }
            )
        }.onFailure { err ->
            isLoading = false
            Log.w("AdMobInterstitial", "Failed to initialize Interstitial load", err)
        }
    }

    fun showAd(activity: Activity, onAdDismissed: () -> Unit) {
        if (activity.isFinishing || activity.isDestroyed) return
        if (isShowing) return

        val ad = interstitialAd
        if (ad != null) {
            isShowing = true
            val appCtx = activity.applicationContext
            var completed = false
            fun finishAdOnce() {
                if (completed) return
                completed = true
                isShowing = false
                interstitialAd = null
                if (!activity.isFinishing && !activity.isDestroyed) {
                    runCatching { onAdDismissed() }
                }
                loadAd(appCtx)
            }

            ad.fullScreenContentCallback = object : FullScreenContentCallback() {
                override fun onAdDismissedFullScreenContent() {
                    finishAdOnce()
                }

                override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                    finishAdOnce()
                }
            }
            runCatching {
                ad.show(activity)
            }.onFailure { err ->
                Log.w("AdMobInterstitial", "Interstitial show failed", err)
                finishAdOnce()
            }
        } else {
            runCatching { onAdDismissed() }
            loadAd(activity.applicationContext)
        }
    }
}
