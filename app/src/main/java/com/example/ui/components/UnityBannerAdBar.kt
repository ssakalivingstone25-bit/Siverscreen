package com.example.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ads.SilverScreenAdsConfig
import com.example.ads.SilverScreenAdsManager
import com.example.ui.theme.CharcoalBorder
import com.example.ui.theme.GoldHighlight
import com.example.ui.theme.PrimaryGold
import com.example.ui.theme.SecondaryBackground
import com.unity3d.ads.UnityAds
import com.unity3d.services.banners.BannerErrorInfo
import com.unity3d.services.banners.BannerView
import com.unity3d.services.banners.UnityBannerSize
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.Crown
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
 * Ensures Unity Ads initialization, attaches the [BannerView] with full 320x50 layout bounds
 * before calling `load()`, marshals listener callbacks to the main thread, and displays a
 * clickable 2-hour rewarded pass strip underneath while loading or if fill is unavailable.
 */
@Composable
fun UnityBannerAdBar(
    visible: Boolean,
    onOpenPassOptions: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val adsState by SilverScreenAdsManager.state.collectAsStateWithLifecycle()

    if (!visible) return

    LaunchedEffect(visible) {
        SilverScreenAdsManager.ensureInitialized(context.applicationContext)
    }

    var isBannerLoaded by remember(activity) { mutableStateOf(false) }
    var loadFailed by remember(activity) { mutableStateOf(false) }
    var retryAttempt by remember(activity) { mutableIntStateOf(0) }
    val mainHandler = remember { Handler(Looper.getMainLooper()) }

    val bannerView = remember(activity, adsState.isSupported) {
        if (activity == null || !adsState.isSupported || SilverScreenAdsManager.bypassNativeSdkForTests) {
            return@remember null
        }
        runCatching {
            if (!UnityAds.isSupported) return@runCatching null
            BannerView(
                activity,
                SilverScreenAdsConfig.BANNER_PLACEMENT_ID,
                UnityBannerSize(320, 50)
            ).apply {
                listener = object : BannerView.IListener {
                    override fun onBannerLoaded(bannerAdView: BannerView?) {
                        mainHandler.post {
                            isBannerLoaded = true
                            loadFailed = false
                        }
                    }

                    override fun onBannerFailedToLoad(
                        bannerAdView: BannerView?,
                        errorInfo: BannerErrorInfo?
                    ) {
                        Log.d(
                            "UnityBannerAdBar",
                            "Banner load skipped/failed: ${errorInfo?.errorMessage}"
                        )
                        mainHandler.post {
                            isBannerLoaded = false
                            loadFailed = true
                        }
                    }

                    override fun onBannerShown(bannerAdView: BannerView?) = Unit

                    override fun onBannerClick(bannerAdView: BannerView?) = Unit

                    override fun onBannerLeftApplication(bannerAdView: BannerView?) = Unit
                }
            }
        }.onFailure { err ->
            Log.w("UnityBannerAdBar", "Unable to initialize Unity BannerView", err)
        }.getOrNull()
    }

    LaunchedEffect(bannerView, adsState.isInitialized) {
        if (bannerView != null && adsState.isInitialized && !isBannerLoaded) {
            loadFailed = false
            bannerView.post {
                runCatching { bannerView.load() }
            }
        }
    }

    LaunchedEffect(bannerView, adsState.isInitialized, loadFailed, retryAttempt) {
        if (bannerView != null && adsState.isInitialized && loadFailed && !isBannerLoaded && retryAttempt < 5) {
            delay(6_000L)
            loadFailed = false
            retryAttempt += 1
            bannerView.post {
                runCatching { bannerView.load() }
            }
        }
    }

    if (bannerView != null) {
        DisposableEffect(bannerView) {
            onDispose {
                runCatching {
                    (bannerView.parent as? ViewGroup)?.removeView(bannerView)
                    bannerView.destroy()
                }
            }
        }
    }

    Surface(
        color = SecondaryBackground,
        modifier = modifier
            .fillMaxWidth()
            .testTag("unity_banner_ad_bar")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(
                color = CharcoalBorder,
                thickness = 1.dp
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp)
                    .padding(vertical = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                if (bannerView != null) {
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

                if (!isBannerLoaded) {
                    Surface(
                        color = SecondaryBackground,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .clickable(onClick = onOpenPassOptions)
                                .padding(horizontal = 16.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = FontAwesomeIcons.Solid.Crown,
                                contentDescription = null,
                                tint = PrimaryGold,
                                modifier = Modifier
                                    .padding(end = 8.dp)
                                    .size(13.dp)
                            )
                            Text(
                                text = "Free Ad-Supported Tier • Tap to watch ad for 2h Ad-Free Pass",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = GoldHighlight,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}
