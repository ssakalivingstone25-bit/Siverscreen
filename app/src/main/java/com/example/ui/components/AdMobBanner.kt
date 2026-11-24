package com.example.ui.components

import android.util.Log
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.example.BuildConfig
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
    AndroidView(
        modifier = modifier.fillMaxWidth(),
        factory = { context ->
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
                runCatching { loadAd(AdRequest.Builder().build()) }
            }
        }
    )
}
