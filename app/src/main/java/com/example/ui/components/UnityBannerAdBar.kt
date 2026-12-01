package com.example.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ads.SilverScreenAdsConfig
import com.example.ads.SilverScreenAdsManager
import com.unity3d.ads.UnityAds
import com.unity3d.services.banners.BannerErrorInfo
import com.unity3d.services.banners.BannerView
import com.unity3d.services.banners.UnityBannerSize
import kotlinx.coroutines.delay

/**
 * Safely unwraps an [Activity] from any Compose [Context]. Returns null in non-Activity contexts
 * (such as previews or headless Robolectric tests) so ad calls never crash.
 */
tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * Adaptive bottom banner bar backed by Unity Ads [BannerView] (`BP_Banner_Android`).
 * Keeps [BannerView] attached to the Activity window while loading (clipped to zero height
 * until loaded), and retries transient failures automatically.
 */
@Composable
fun UnityBannerAdBar(
    visible: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val adsState by SilverScreenAdsManager.state.collectAsStateWithLifecycle()

    if (!visible || activity == null || !adsState.isSupported || !adsState.isInitialized) {
        return
    }

    var isBannerLoaded by remember(activity) { mutableStateOf(false) }
    var loadFailed by remember(activity) { mutableStateOf(false) }
    var retryAttempt by remember(activity) { mutableIntStateOf(0) }

    val bannerView = remember(activity) {
        runCatching {
            if (!UnityAds.isSupported) return@runCatching null
            BannerView(
                activity,
                SilverScreenAdsConfig.BANNER_PLACEMENT_ID,
                UnityBannerSize(320, 50)
            ).apply {
                listener = object : BannerView.IListener {
                    override fun onBannerLoaded(bannerAdView: BannerView?) {
                        isBannerLoaded = true
                        loadFailed = false
                    }

                    override fun onBannerFailedToLoad(
                        bannerAdView: BannerView?,
                        errorInfo: BannerErrorInfo?
                    ) {
                        Log.d(
                            "UnityBannerAdBar",
                            "Banner load skipped/failed: ${errorInfo?.errorMessage}"
                        )
                        isBannerLoaded = false
                        loadFailed = true
                    }

                    override fun onBannerShown(bannerAdView: BannerView?) = Unit

                    override fun onBannerClick(bannerAdView: BannerView?) = Unit

                    override fun onBannerLeftApplication(bannerAdView: BannerView?) = Unit
                }
                load()
            }
        }.onFailure { err ->
            Log.w("UnityBannerAdBar", "Unable to initialize Unity BannerView", err)
        }.getOrNull()
    } ?: return

    LaunchedEffect(bannerView, loadFailed, retryAttempt) {
        if (loadFailed && !isBannerLoaded && retryAttempt < 3) {
            delay(8_000L)
            loadFailed = false
            retryAttempt += 1
            runCatching { bannerView.load() }
        }
    }

    DisposableEffect(bannerView) {
        onDispose {
            runCatching {
                (bannerView.parent as? ViewGroup)?.removeView(bannerView)
                bannerView.destroy()
            }
        }
    }

    val animatedHeight by animateDpAsState(
        targetValue = if (isBannerLoaded) 59.dp else 0.dp,
        label = "unity_banner_height"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(animatedHeight)
            .clipToBounds()
            .alpha(if (isBannerLoaded) 1f else 0f)
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("unity_banner_ad_bar")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant,
                    thickness = 1.dp
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    AndroidView(
                        factory = { ctx ->
                            FrameLayout(ctx).apply {
                                (bannerView.parent as? ViewGroup)?.removeView(bannerView)
                                addView(
                                    bannerView,
                                    FrameLayout.LayoutParams(
                                        FrameLayout.LayoutParams.WRAP_CONTENT,
                                        FrameLayout.LayoutParams.WRAP_CONTENT,
                                        Gravity.CENTER
                                    )
                                )
                            }
                        },
                        modifier = Modifier
                            .width(320.dp)
                            .height(50.dp)
                    )
                }
            }
        }
    }
}
