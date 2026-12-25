package com.example.ads

import com.example.BuildConfig

/**
 * Centralized AdMob configuration for VISHIFY UG.
 *
 * Supported formats ONLY:
 * - Rewarded video ads (download credits)
 * - Interstitial ads (natural navigation breaks, playback-safe)
 *
 * No banner ads are configured or used in this project.
 *
 * Debug builds automatically resolve to Google's official sample test IDs via BuildConfig
 * and manifestPlaceholders. Release builds resolve to the official VISHIFY UG production IDs.
 */
object AdMobConfig {
    // Official Google sample test IDs (used in debug/development & tests)
    const val TEST_APP_ID = "ca-app-pub-3940256099942544~3347511713"
    const val TEST_REWARDED_AD_UNIT_ID = "ca-app-pub-3940256099942544/5224354917"
    const val TEST_INTERSTITIAL_AD_UNIT_ID = "ca-app-pub-3940256099942544/1033173712"

    // Official VISHIFY UG production IDs (injected automatically in release builds)
    const val PRODUCTION_APP_ID = "ca-app-pub-4402322906952043~8517889770"
    const val PRODUCTION_REWARDED_AD_UNIT_ID = "ca-app-pub-4402322906952043/6081756130"
    const val PRODUCTION_INTERSTITIAL_AD_UNIT_ID = "ca-app-pub-4402322906952043/1662854732"

    val activeAppId: String
        get() = BuildConfig.ADMOB_APP_ID

    val activeRewardedAdUnitId: String
        get() = BuildConfig.ADMOB_REWARDED_AD_UNIT_ID

    val activeInterstitialAdUnitId: String
        get() = BuildConfig.ADMOB_INTERSTITIAL_AD_UNIT_ID
}
