package com.example.ads

/**
 * Unity Ads configuration for SilverScreen.
 * Game ID and placement IDs are public client identifiers issued by Unity Cloud.
 */
object SilverScreenAdsConfig {
    const val UNITY_GAME_ID = "800460799"

    const val BANNER_PLACEMENT_ID = "BP_Banner_Android"
    const val REWARDED_PLACEMENT_ID = "BP_Rewarded_Android"
    const val INTERSTITIAL_PLACEMENT_ID = "BP_Interstitial_Android"

    /** Minimum gap between interstitial ads so viewing never feels intrusive. */
    const val INTERSTITIAL_COOLDOWN_MS = 3L * 60L * 1000L

    /** Completing a rewarded video grants 2 hours of ad-free cinema & live sports access. */
    const val REWARDED_PASS_DURATION_MS = 2L * 60L * 60L * 1000L
}
