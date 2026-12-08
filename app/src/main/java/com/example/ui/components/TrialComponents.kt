package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import com.example.util.PrivacyPolicyHelper
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ads.UnityAdsUiState
import com.example.model.MembershipPassIntent
import com.example.model.MobileMoneyNetwork
import com.example.model.TrialEntitlementState
import com.example.model.UgandaPassPlan
import com.example.ui.theme.CardSurface
import com.example.ui.theme.CharcoalBorder
import com.example.ui.theme.ElevatedSurface
import com.example.ui.theme.ErrorContainer
import com.example.ui.theme.ErrorOnContainer
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.GoldContainer
import com.example.ui.theme.GoldHighlight
import com.example.ui.theme.LiveGreen
import com.example.ui.theme.LiveGreenContainer
import com.example.ui.theme.PrimaryBackground
import com.example.ui.theme.PrimaryGold
import com.example.ui.theme.PrimaryText
import com.example.ui.theme.SecondaryBackground
import com.example.ui.theme.SecondaryGold
import com.example.ui.theme.SecondaryText
import com.example.ui.theme.SubtleGold
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.BroadcastTower
import compose.icons.fontawesomeicons.solid.CheckCircle
import compose.icons.fontawesomeicons.solid.Clock
import compose.icons.fontawesomeicons.solid.Crown
import compose.icons.fontawesomeicons.solid.Film
import compose.icons.fontawesomeicons.solid.Futbol
import compose.icons.fontawesomeicons.solid.Lock
import compose.icons.fontawesomeicons.solid.Newspaper
import compose.icons.fontawesomeicons.solid.PlayCircle
import compose.icons.fontawesomeicons.solid.Times
import java.text.DateFormat
import java.util.Date

@Composable
fun TrialStatusBannerCard(
    entitlementState: TrialEntitlementState,
    onOpenDetails: () -> Unit,
    onDismiss: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val isExpiring = entitlementState is TrialEntitlementState.ActiveTrial && entitlementState.isExpiringSoon
    val isExpired = entitlementState is TrialEntitlementState.TrialExpired
    if (!isExpiring && !isExpired) return

    val accentColor = if (isExpired) SecondaryGold else PrimaryGold
    val headline = when (entitlementState) {
        is TrialEntitlementState.ActiveTrial -> {
            val dayUnit = if (entitlementState.daysRemaining == 1) "day" else "days"
            "Free Trial Ending Soon • ${entitlementState.daysRemaining} $dayUnit left"
        }
        is TrialEntitlementState.TrialExpired -> "7-Day Free Trial Ended"
        else -> return
    }
    val subline = if (isExpired) {
        "Radio, Live News & Football Scores remain free forever. Tap to view pass options."
    } else {
        "Enjoying VJ Movies & Live Football? Your free Radio, News & Scores always stay open."
    }

    Surface(
        onClick = onOpenDetails,
        shape = RoundedCornerShape(16.dp),
        color = CardSurface,
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.55f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("trial_status_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            accentColor.copy(alpha = 0.12f),
                            Color.Transparent
                        )
                    )
                )
                .padding(start = 14.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = GoldContainer,
                border = BorderStroke(1.dp, SubtleGold),
                modifier = Modifier.size(36.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (isExpired) FontAwesomeIcons.Solid.Lock else FontAwesomeIcons.Solid.Clock,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = headline,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = PrimaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subline,
                    style = MaterialTheme.typography.bodySmall,
                    color = SecondaryText,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (isExpiring && onDismiss != null) {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("dismiss_trial_banner_button")
                ) {
                    Icon(
                        imageVector = FontAwesomeIcons.Solid.Times,
                        contentDescription = "Dismiss trial reminder",
                        tint = SecondaryText,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun MembershipStatusPill(
    entitlementState: TrialEntitlementState,
    modifier: Modifier = Modifier
) {
    val (label, bgColor, textColor) = when (entitlementState) {
        is TrialEntitlementState.CuratorUnlimited -> Triple(
            "Curator Pass • Unlimited",
            LiveGreenContainer,
            LiveGreen
        )
        is TrialEntitlementState.ActiveSubscription -> Triple(
            "Pro Active • ${entitlementState.daysRemaining}d left",
            LiveGreenContainer,
            LiveGreen
        )
        is TrialEntitlementState.ActiveTrial -> Triple(
            "7-Day Free Trial • ${entitlementState.daysRemaining}d left",
            GoldContainer,
            GoldHighlight
        )
        is TrialEntitlementState.TrialExpired -> Triple(
            "Trial Ended • Free Tier Active",
            GoldContainer,
            SecondaryGold
        )
        is TrialEntitlementState.Loading -> Triple(
            "Verifying Membership...",
            CardSurface,
            SecondaryText
        )
        is TrialEntitlementState.Error -> Triple(
            "Membership Check Needed",
            ErrorContainer,
            ErrorOnContainer
        )
        is TrialEntitlementState.FreeAdSupported -> Triple(
            "Free • Ad-Supported",
            CardSurface,
            SecondaryText
        )
        is TrialEntitlementState.Guest -> Triple(
            "Free Tier • Sign in for 7d Trial",
            CardSurface,
            SecondaryText
        )
    }

    Surface(
        shape = RoundedCornerShape(8.dp),
        color = bgColor,
        border = BorderStroke(1.dp, textColor.copy(alpha = 0.4f)),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = if (entitlementState.hasPremiumAccess) {
                    FontAwesomeIcons.Solid.Crown
                } else {
                    FontAwesomeIcons.Solid.Clock
                },
                contentDescription = null,
                tint = textColor,
                modifier = Modifier.size(11.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = textColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrialPaywallSheet(
    featureLabel: String,
    entitlementState: TrialEntitlementState,
    isSignedIn: Boolean = false,
    activePassIntent: MembershipPassIntent? = null,
    isSubmittingPassIntent: Boolean = false,
    passFeedbackMessage: String? = null,
    onSubmitPassIntent: (UgandaPassPlan, MobileMoneyNetwork, String) -> Unit = { _, _, _ -> },
    onCancelPassIntent: (String) -> Unit = {},
    onRequestSignInForPass: () -> Unit = {},
    adsUiState: UnityAdsUiState = UnityAdsUiState(),
    rewardedAdFeedback: String? = null,
    onWatchRewardedAd: () -> Unit = {},
    onAcceptFreeTrial: (() -> Unit)? = null,
    isAcceptingTrial: Boolean = false,
    onOpenFreeRadio: () -> Unit,
    onOpenFreeNews: () -> Unit,
    onOpenFreeFootballScores: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showTermsSheet by remember { mutableStateOf(false) }
    val expiredState = entitlementState as? TrialEntitlementState.TrialExpired
    val activeTrialState = entitlementState as? TrialEntitlementState.ActiveTrial
    val activeSubState = entitlementState as? TrialEntitlementState.ActiveSubscription
    val fmt = DateFormat.getDateInstance(DateFormat.MEDIUM)
    val dateSummary = when {
        expiredState != null && expiredState.startedAtMillis > 0L && expiredState.expiredAtMillis > 0L ->
            "Trial active ${fmt.format(Date(expiredState.startedAtMillis))} – ${fmt.format(Date(expiredState.expiredAtMillis))}"
        activeTrialState != null && activeTrialState.startedAtMillis > 0L && activeTrialState.expiresAtMillis > 0L ->
            "Trial started ${fmt.format(Date(activeTrialState.startedAtMillis))} • Ends ${fmt.format(Date(activeTrialState.expiresAtMillis))}"
        activeSubState != null && activeSubState.expiresAtMillis > 0L ->
            "Active until ${fmt.format(Date(activeSubState.expiresAtMillis))}"
        else -> null
    }

    val sheetTitle = when (entitlementState) {
        is TrialEntitlementState.TrialExpired -> "7-Day Free Trial Completed"
        is TrialEntitlementState.FreeAdSupported -> "Free Ad-Supported Tier"
        is TrialEntitlementState.ActiveTrial -> {
            val unit = if (entitlementState.daysRemaining == 1) "Day" else "Days"
            "Free Trial Active • ${entitlementState.daysRemaining} $unit Left"
        }
        is TrialEntitlementState.ActiveSubscription -> "SilverScreen Pro Active"
        is TrialEntitlementState.CuratorUnlimited -> "Curator Unlimited Pass"
        is TrialEntitlementState.Error -> "Membership Verification"
        else -> "SilverScreen Pass"
    }

    val statusBadgeLabel = when (entitlementState) {
        is TrialEntitlementState.ActiveTrial -> "7-DAY FREE TRIAL • ACTIVE"
        is TrialEntitlementState.ActiveSubscription -> "PRO PASS • ACTIVE"
        is TrialEntitlementState.CuratorUnlimited -> "CURATOR ADMIN • UNLIMITED"
        is TrialEntitlementState.FreeAdSupported -> "FREE TIER • AD-SUPPORTED"
        is TrialEntitlementState.Error -> "VERIFICATION PAUSED"
        else -> "UGX PASSES • MOBILE MONEY LAUNCHING SOON"
    }

    val statusBodyText = when (entitlementState) {
        is TrialEntitlementState.ActiveTrial ->
            "Your 7-day free trial unlocks every film, offline download, and live football channel. Pick a flexible UGX Mobile Money pass below to reserve ahead of renewal."
        is TrialEntitlementState.ActiveSubscription ->
            "Your SilverScreen Pro subscription is active with full access to VJ movies, offline downloads, and live football."
        is TrialEntitlementState.CuratorUnlimited ->
            "Your Curator account has unrestricted access to all SilverScreen cinema, live sports, and publishing tools."
        is TrialEntitlementState.FreeAdSupported ->
            if (!entitlementState.hasAcceptedTrialBefore && onAcceptFreeTrial != null) {
                "You're on the free ad-supported tier (Radio, News & Scores stay free with ads). You can activate your 7-day ad-free trial below, watch a short rewarded video for 2-hour access, or reserve a UGX Mobile Money pass."
            } else {
                "You're on the free ad-supported tier. Watch a short rewarded video to unlock 2 hours of ad-free movies and live football, or reserve an affordable UGX Mobile Money pass below."
            }
        is TrialEntitlementState.Error ->
            "${entitlementState.message} Check your internet connection and try again."
        else ->
            "Your 7-day free trial has finished. Reserve an affordable UGX Mobile Money pass below (Daily UGX 1,500, Weekend Kibanda UGX 4,000, or Monthly UGX 12,000) — your Favorites and progress remain safely saved."
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = SecondaryBackground,
        contentColor = PrimaryText
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 24.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = GoldContainer,
                    border = BorderStroke(1.dp, SubtleGold),
                    modifier = Modifier.size(46.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = FontAwesomeIcons.Solid.Crown,
                            contentDescription = null,
                            tint = GoldHighlight,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = sheetTitle,
                        style = MaterialTheme.typography.titleLarge,
                        color = PrimaryText
                    )
                    if (featureLabel.isNotBlank()) {
                        Text(
                            text = "Requested: $featureLabel",
                            style = MaterialTheme.typography.labelMedium,
                            color = PrimaryGold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (dateSummary != null) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = CardSurface,
                    border = BorderStroke(1.dp, CharcoalBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = dateSummary,
                        style = MaterialTheme.typography.bodySmall,
                        color = SecondaryText,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            // Premium Tier Summary Card
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = CardSurface,
                border = BorderStroke(1.dp, SubtleGold),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = statusBadgeLabel,
                        style = MaterialTheme.typography.labelSmall,
                        letterSpacing = 1.2.sp,
                        fontWeight = FontWeight.Bold,
                        color = GoldHighlight
                    )
                    Text(
                        text = statusBodyText,
                        style = MaterialTheme.typography.bodySmall,
                        color = SecondaryText
                    )
                    HorizontalDivider(
                        color = CharcoalBorder,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                    PaywallBulletRow(
                        icon = FontAwesomeIcons.Solid.Film,
                        tint = PrimaryGold,
                        text = "Full VJ Translated Movies & Series Library"
                    )
                    PaywallBulletRow(
                        icon = FontAwesomeIcons.Solid.Futbol,
                        tint = PrimaryGold,
                        text = "Live Football Match Channels & Match Highlights"
                    )
                    PaywallBulletRow(
                        icon = FontAwesomeIcons.Solid.Lock,
                        tint = PrimaryGold,
                        text = "Offline Movie Downloads & Saved Library Playback"
                    )
                }
            }

            if (entitlementState is TrialEntitlementState.FreeAdSupported &&
                !entitlementState.hasAcceptedTrialBefore &&
                onAcceptFreeTrial != null
            ) {
                Button(
                    onClick = onAcceptFreeTrial,
                    enabled = !isAcceptingTrial,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PrimaryGold,
                        contentColor = PrimaryBackground
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("paywall_accept_free_trial_button")
                ) {
                    if (isAcceptingTrial) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = PrimaryBackground,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            imageVector = FontAwesomeIcons.Solid.Crown,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Accept 7-Day Free Trial (Ad-Free)",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            if (entitlementState !is TrialEntitlementState.CuratorUnlimited) {
                UgandaPassSelectorSection(
                    isSignedIn = isSignedIn,
                    activePassIntent = activePassIntent,
                    isSubmitting = isSubmittingPassIntent,
                    feedbackMessage = passFeedbackMessage,
                    onSubmitPassIntent = onSubmitPassIntent,
                    onCancelPassIntent = onCancelPassIntent,
                    onRequestSignIn = onRequestSignInForPass
                )
            }

            if (entitlementState !is TrialEntitlementState.ActiveSubscription) {
                val rewardedRemaining = adsUiState.rewardedPassRemainingLabel()
                val passesRemainingToday = adsUiState.remainingDailyRewardedPasses()
                val isDailyCapReached = adsUiState.isDailyRewardedCapReached()
                val resetLabel = adsUiState.dailyCapResetRemainingLabel()
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = CardSurface,
                    border = BorderStroke(1.dp, SubtleGold),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = when {
                                rewardedRemaining != null ->
                                    "REWARDED PASS ACTIVE • $rewardedRemaining"
                                isDailyCapReached ->
                                    "DAILY LIMIT REACHED • 5 OF 5 USED TODAY"
                                else ->
                                    "QUICK REWARDED ACCESS • $passesRemainingToday OF ${adsUiState.rewardedDailyLimit} LEFT TODAY"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            letterSpacing = 1.1.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isDailyCapReached && rewardedRemaining == null) SecondaryGold else GoldHighlight
                        )
                        Text(
                            text = when {
                                isDailyCapReached && rewardedRemaining != null ->
                                    "Your 2-hour Rewarded Pass is active. You have used all 5 daily passes (10h max / 24h)${resetLabel?.let { " • Resets in $it" }.orEmpty()}."
                                isDailyCapReached ->
                                    "You have used all 5 rewarded passes (10 hours) for this 24-hour window${resetLabel?.let { ". Next pass unlocks in $it" }.orEmpty()}. Radio, News & Scores stay free!"
                                rewardedRemaining != null ->
                                    "Your 2-hour Rewarded Pass is active ($passesRemainingToday of ${adsUiState.rewardedDailyLimit} daily passes left)."
                                else ->
                                    "Watch one short rewarded video to unlock 2 hours of movies, live football, offline downloads, and ad-free browsing (up to 5 times / 10h per 24h)."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = SecondaryText
                        )
                        val isBusy = adsUiState.isShowingFullScreenAd || adsUiState.isWaitingToShowRewarded
                        Button(
                            onClick = onWatchRewardedAd,
                            enabled = !isBusy && !isDailyCapReached,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = PrimaryGold,
                                contentColor = PrimaryBackground,
                                disabledContainerColor = ElevatedSurface,
                                disabledContentColor = SecondaryText
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("paywall_watch_rewarded_ad_button")
                        ) {
                            if (adsUiState.isWaitingToShowRewarded) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    color = PrimaryBackground,
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(
                                    imageVector = if (isDailyCapReached) FontAwesomeIcons.Solid.Lock else FontAwesomeIcons.Solid.PlayCircle,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = when {
                                    isDailyCapReached -> resetLabel?.let { "Daily Limit Reached • Resets in $it" }
                                        ?: "Daily Limit Reached (5/5 in 24h)"
                                    adsUiState.isShowingFullScreenAd -> "Playing Rewarded Ad..."
                                    adsUiState.isWaitingToShowRewarded -> "Loading & Starting Ad..."
                                    rewardedRemaining != null -> "Watch Ad to Extend 2h Pass"
                                    adsUiState.isRewardedReady -> "Watch Short Ad • Unlock 2h Pass"
                                    adsUiState.isLoadingRewarded -> "Loading Rewarded Ad..."
                                    else -> "Watch Short Ad • Unlock 2h Pass"
                                },
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (!rewardedAdFeedback.isNullOrBlank()) {
                            Text(
                                text = rewardedAdFeedback,
                                style = MaterialTheme.typography.bodySmall,
                                color = ErrorRed,
                                modifier = Modifier.testTag("paywall_rewarded_ad_feedback")
                            )
                        }
                    }
                }
            }

            // Always-Free Features Card
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = LiveGreenContainer.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, LiveGreen.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "ALWAYS FREE FOREVER",
                        style = MaterialTheme.typography.labelSmall,
                        letterSpacing = 1.2.sp,
                        fontWeight = FontWeight.Bold,
                        color = LiveGreen
                    )
                    PaywallBulletRow(
                        icon = FontAwesomeIcons.Solid.CheckCircle,
                        tint = LiveGreen,
                        text = "Ugandan & International FM Radio Stations"
                    )
                    PaywallBulletRow(
                        icon = FontAwesomeIcons.Solid.CheckCircle,
                        tint = LiveGreen,
                        text = "Live Breaking News Headlines & Free News TV"
                    )
                    PaywallBulletRow(
                        icon = FontAwesomeIcons.Solid.CheckCircle,
                        tint = LiveGreen,
                        text = "Live Football Scores, League Tables & Alerts"
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                onDismiss()
                                onOpenFreeRadio()
                            },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, CharcoalBorder),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                                .testTag("paywall_open_free_radio")
                        ) {
                            Icon(
                                imageVector = FontAwesomeIcons.Solid.BroadcastTower,
                                contentDescription = null,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = "Radio",
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                onDismiss()
                                onOpenFreeNews()
                            },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, CharcoalBorder),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                                .testTag("paywall_open_free_news")
                        ) {
                            Icon(
                                imageVector = FontAwesomeIcons.Solid.Newspaper,
                                contentDescription = null,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = "News",
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                onDismiss()
                                onOpenFreeFootballScores()
                            },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, CharcoalBorder),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                                .testTag("paywall_open_free_scores")
                        ) {
                            Icon(
                                imageVector = FontAwesomeIcons.Solid.Futbol,
                                contentDescription = null,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = "Scores",
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            Button(
                onClick = onDismiss,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = PrimaryGold,
                    contentColor = PrimaryBackground
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("trial_paywall_close_button")
            ) {
                Text(
                    text = "Continue Exploring Free Features",
                    fontWeight = FontWeight.SemiBold
                )
            }

            WrappingFlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalSpacing = 4.dp,
                verticalSpacing = 2.dp,
                centerRows = true
            ) {
                TextButton(
                    onClick = { showTermsSheet = true },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("trial_paywall_terms_button")
                ) {
                    Text(
                        text = "Terms of Service",
                        maxLines = 1,
                        color = PrimaryGold
                    )
                }
                Text(
                    text = "•",
                    color = CharcoalBorder
                )
                TextButton(
                    onClick = { PrivacyPolicyHelper.openPrivacyPolicy(context) },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("trial_paywall_privacy_policy_button")
                ) {
                    Text(
                        text = "Privacy Policy",
                        maxLines = 1,
                        color = PrimaryGold
                    )
                }
                Text(
                    text = "•",
                    color = CharcoalBorder
                )
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                ) {
                    Text(
                        text = "Close",
                        maxLines = 1,
                        color = SecondaryText
                    )
                }
            }
        }
    }

    if (showTermsSheet) {
        TermsOfServiceSheet(onDismiss = { showTermsSheet = false })
    }
}

@Composable
private fun PaywallBulletRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    text: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(14.dp)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrialOptInSheet(
    hasAcceptedTrialBefore: Boolean,
    isAcceptingTrial: Boolean,
    errorMessage: String?,
    onAcceptTrial: () -> Unit,
    onDeclineTrial: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showTermsSheet by remember { mutableStateOf(false) }
    val title = if (hasAcceptedTrialBefore) {
        "Confirm Your 7-Day Free Trial"
    } else {
        "Choose Your SilverScreen Tier"
    }
    val subtitle = if (hasAcceptedTrialBefore) {
        "We updated our membership options. Accept below to keep your ad-free 7-day trial, or decline to use the free ad-supported tier."
    } else {
        "Would you like to activate a 7-day ad-free trial, or continue on the free ad-supported tier?"
    }

    ModalBottomSheet(
        onDismissRequest = { if (!isAcceptingTrial) onDeclineTrial() },
        sheetState = sheetState,
        containerColor = SecondaryBackground,
        contentColor = PrimaryText
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 24.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = GoldContainer,
                    border = BorderStroke(1.dp, SubtleGold),
                    modifier = Modifier.size(46.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = FontAwesomeIcons.Solid.Crown,
                            contentDescription = null,
                            tint = GoldHighlight,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        color = PrimaryText
                    )
                    Text(
                        text = "One-time membership choice",
                        style = MaterialTheme.typography.labelMedium,
                        color = PrimaryGold
                    )
                }
            }

            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = SecondaryText
            )

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = CardSurface,
                border = BorderStroke(1.dp, SubtleGold),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "7-DAY FREE TRIAL • AD-FREE",
                        style = MaterialTheme.typography.labelSmall,
                        letterSpacing = 1.1.sp,
                        fontWeight = FontWeight.Bold,
                        color = GoldHighlight
                    )
                    PaywallBulletRow(
                        icon = FontAwesomeIcons.Solid.CheckCircle,
                        tint = LiveGreen,
                        text = "Ad-free browsing, VJ movies, offline downloads & live football"
                    )
                    HorizontalDivider(color = CharcoalBorder)
                    Text(
                        text = "DECLINE TRIAL • FREE AD-SUPPORTED",
                        style = MaterialTheme.typography.labelSmall,
                        letterSpacing = 1.1.sp,
                        fontWeight = FontWeight.Bold,
                        color = SecondaryText
                    )
                    PaywallBulletRow(
                        icon = FontAwesomeIcons.Solid.BroadcastTower,
                        tint = PrimaryGold,
                        text = "Radio, Live News & Football Scores free with Unity Ads (plus optional 2h rewarded ad passes)"
                    )
                }
            }

            if (!errorMessage.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = ErrorContainer,
                    border = BorderStroke(1.dp, ErrorRed.copy(alpha = 0.65f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = ErrorOnContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    )
                }
            }

            Button(
                onClick = onAcceptTrial,
                enabled = !isAcceptingTrial,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = PrimaryGold,
                    contentColor = PrimaryBackground
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("trial_opt_in_accept_button")
            ) {
                if (isAcceptingTrial) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = PrimaryBackground,
                        strokeWidth = 2.dp
                    )
                } else {
                    Text(
                        text = "Accept 7-Day Free Trial (Ad-Free)",
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            OutlinedButton(
                onClick = onDeclineTrial,
                enabled = !isAcceptingTrial,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, CharcoalBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("trial_opt_in_decline_button")
            ) {
                Text(
                    text = "Decline Trial • Continue with Ads (Free Tier)",
                    fontWeight = FontWeight.SemiBold
                )
            }

            Text(
                text = "You won't be asked again on future sign-ins.",
                style = MaterialTheme.typography.bodySmall,
                color = SecondaryText,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = { showTermsSheet = true },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("trial_opt_in_terms_button")
                ) {
                    Text(
                        text = "Terms of Service",
                        style = MaterialTheme.typography.bodySmall,
                        color = PrimaryGold
                    )
                }
                Text(
                    text = "•",
                    color = CharcoalBorder
                )
                TextButton(
                    onClick = { PrivacyPolicyHelper.openPrivacyPolicy(context) },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("trial_opt_in_privacy_policy_button")
                ) {
                    Text(
                        text = "Privacy Policy",
                        style = MaterialTheme.typography.bodySmall,
                        color = PrimaryGold
                    )
                }
            }
        }
    }

    if (showTermsSheet) {
        TermsOfServiceSheet(onDismiss = { showTermsSheet = false })
    }
}

