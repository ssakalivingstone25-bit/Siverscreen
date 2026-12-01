package com.example.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import android.widget.Toast

data class TermsSection(
    val title: String,
    val body: String
)

/**
 * Helper providing the SilverScreen Terms of Service content for in-app viewing
 * and launching the hosted Terms of Service webpage when deployed.
 */
object TermsOfServiceHelper {
    const val TERMS_OF_SERVICE_URL =
        "https://ssakalivingstone25-bit.github.io/Silverscreenprivacypolicy/terms-of-service.html"
    const val TERMS_LAST_UPDATED = "December 1, 2026"
    const val CONTACT_EMAIL = "ssakalivingstone25@gmail.com"

    val sections: List<TermsSection> = listOf(
        TermsSection(
            title = "1. Acceptance of Terms & Eligibility",
            body = "By accessing or using SilverScreen, you agree to be bound by these Terms of Service and our Privacy Policy. You must be at least 13 years old (or the applicable age of digital consent in your jurisdiction) to maintain an account, or use the app under active parent or guardian supervision with Parental Controls / Kids Mode enabled."
        ),
        TermsSection(
            title = "2. Google Sign-In & Account Security",
            body = "SilverScreen authenticates accounts using Google Sign-In via Firebase Authentication. You are responsible for safeguarding your Google account credentials and all activity performed under your profile, including saved Favorites, movie ratings, and membership choices."
        ),
        TermsSection(
            title = "3. Free Tier, Opt-In 7-Day Trial & Passes",
            body = "Ugandan and international FM radio, live news headlines, live news TV, and football scores remain available on the free tier. Eligible accounts may choose once whether to activate a 7-day ad-free free trial (unlocking VJ-narrated movies, offline downloads, and live football channels) or decline and continue on the free ad-supported tier. Mobile Money pass reservations (Daily UGX 1,500, Weekend Kibanda UGX 4,000, or Monthly UGX 12,000) record your preferred plan while Mobile Money checkout integration is rolling out; no automatic mobile money charges occur without your explicit payment confirmation."
        ),
        TermsSection(
            title = "4. Advertising & Rewarded Passes",
            body = "Users on the free ad-supported or expired-trial tier are shown Unity Ads banners and frequency-capped interstitial ads. You may optionally watch a full rewarded video ad to unlock a temporary 2-hour ad-free pass for cinema, live football, and offline downloads. When Parental Controls / Kids Mode is enabled, SilverScreen configures ad requests for non-behavioral family-safe handling."
        ),
        TermsSection(
            title = "5. Content Rights & Offline Downloads",
            body = "Movies, series, live match channels, highlights, FM radio feeds, and news broadcasts are licensed or aggregated strictly for personal, non-commercial streaming inside SilverScreen. Offline movie downloads are stored for personal playback only and may not be copied, redistributed, re-uploaded, or used for commercial public exhibition."
        ),
        TermsSection(
            title = "6. Acceptable Use & Enforcement",
            body = "You agree not to tamper with device clocks to extend free trials, create multiple accounts to circumvent trial limits, scrape or restream media URLs, or disrupt Firebase services. SilverScreen reserves the right to suspend or revoke trial and membership privileges for violations of these Terms."
        ),
        TermsSection(
            title = "7. Availability, Updates & Disclaimers",
            body = "Streaming channels, third-party news RSS feeds, sports data, and FM radio broadcasts depend on third-party availability and network conditions and are provided \"as is\" without uninterrupted uptime guarantees. SilverScreen may require app updates when security, playback, or policy compliance requires it."
        ),
        TermsSection(
            title = "8. Limitation of Liability & Contact",
            body = "To the maximum extent permitted by applicable law, SilverScreen is not liable for indirect or incidental damages, mobile data carrier charges, or third-party broadcaster outages. Questions regarding these Terms may be sent to $CONTACT_EMAIL."
        )
    )

    fun openTermsOfServiceOnline(context: Context) {
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(TERMS_OF_SERVICE_URL)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.onFailure { error ->
            Log.e("TermsOfServiceHelper", "Failed to launch terms URL: $TERMS_OF_SERVICE_URL", error)
            Toast.makeText(
                context,
                "Unable to open browser. Please visit: $TERMS_OF_SERVICE_URL",
                Toast.LENGTH_LONG
            ).show()
        }
    }
}
