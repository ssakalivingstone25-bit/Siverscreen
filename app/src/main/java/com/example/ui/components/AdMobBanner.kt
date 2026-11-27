package com.example.ui.components

import android.util.Log
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.LoadAdError

private const val TEST_BANNER_AD_UNIT_ID = "ca-app-pub-3940256099942544/6300978111"
private const val PRODUCTION_BANNER_AD_UNIT_ID = "ca-app-pub-4740792527987743/8151006963"

@Composable
fun AdMobBanner(
    modifier: Modifier = Modifier,
    adUnitId: String = PRODUCTION_BANNER_AD_UNIT_ID
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    var adViewRef by remember(adUnitId) { mutableStateOf<AdView?>(null) }

    DisposableEffect(lifecycleOwner, adViewRef) {
        val currentAdView = adViewRef
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> runCatching { currentAdView?.resume() }
                Lifecycle.Event.ON_PAUSE -> runCatching { currentAdView?.pause() }
                else -> Unit
            }
        }
        if (currentAdView != null) {
            lifecycleOwner.lifecycle.addObserver(observer)
        }
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            runCatching { currentAdView?.pause() }
        }
    }

    AndroidView(
        modifier = modifier.fillMaxWidth(),
        factory = { context ->
            runCatching {
                AdView(context).apply {
                    setAdSize(AdSize.BANNER)
                    this.adUnitId = adUnitId
                    this.adListener = object : AdListener() {
                        override fun onAdLoaded() {
                            Log.d("AdMobBanner", "Banner ad loaded successfully ($adUnitId)")
                        }

                        override fun onAdFailedToLoad(error: LoadAdError) {
                            Log.w("AdMobBanner", "Banner ad failed to load: ${error.message} (code: ${error.code})")
                        }
                    }
                    loadAd(AdRequest.Builder().build())
                    adViewRef = this
                }
            }.getOrElse { err ->
                Log.w("AdMobBanner", "AdView unavailable on this device", err)
                View(context)
            }
        },
        onRelease = { view ->
            adViewRef = null
            if (view is AdView) {
                runCatching {
                    view.pause()
                    view.adListener = object : AdListener() {}
                    (view.parent as? ViewGroup)?.removeView(view)
                    view.destroy()
                }
            }
        }
    )
}
