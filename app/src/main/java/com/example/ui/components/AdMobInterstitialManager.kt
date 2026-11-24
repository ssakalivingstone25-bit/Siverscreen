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

    private const val TEST_INTERSTITIAL_ID = "ca-app-pub-3940256099942544/1033173712"
    const val LIVE_INTERSTITIAL_ID = "ca-app-pub-4740792527987743/9728008634"

    // When sharing APK with users, this ensures real live ads are requested
    var useLiveAdsAlways: Boolean = true

    fun loadAd(context: Context) {
        if (interstitialAd != null || isLoading) return
        isLoading = true
        val adUnitId = if (useLiveAdsAlways || !BuildConfig.DEBUG) LIVE_INTERSTITIAL_ID else TEST_INTERSTITIAL_ID
        val adRequest = AdRequest.Builder().build()

        InterstitialAd.load(
            context.applicationContext,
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
    }

    fun showAd(activity: Activity, onAdDismissed: () -> Unit) {
        val ad = interstitialAd
        if (ad != null) {
            ad.fullScreenContentCallback = object : FullScreenContentCallback() {
                override fun onAdDismissedFullScreenContent() {
                    interstitialAd = null
                    onAdDismissed()
                    loadAd(activity)
                }

                override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                    interstitialAd = null
                    onAdDismissed()
                    loadAd(activity)
                }
            }
            ad.show(activity)
        } else {
            onAdDismissed()
            loadAd(activity)
        }
    }
}
