package com.example.ads

import android.app.Activity
import android.content.Context
import com.example.data.local.SettingsDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Single centralized coordinator for Google AdMob in VISHIFY UG.
 *
 * Ensures:
 * - Only Rewarded video and Interstitial ad formats exist (no banners).
 * - Google UMP consent runs once before initializing the SDK or requesting any ads.
 * - MobileAds.initialize() runs strictly ONCE across both ad formats.
 * - Activity lifecycle references use WeakReference and never leak.
 */
class AdMobCoordinator private constructor(
    context: Context,
    settingsDataStore: SettingsDataStore
) {
    private val appContext: Context = context.applicationContext
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val consentManager: GoogleMobileAdsConsentManager =
        GoogleMobileAdsConsentManager.getInstance(appContext)

    private val sdkInitializer: AdSdkInitializer =
        GoogleMobileAdsInitializer(appContext, ioScope)

    val rewardedManager: AdMobRewardedManager = AdMobRewardedManager(
        rewardedDownloadManager = RewardedDownloadManager(
            DataStoreRewardEntitlementStore(settingsDataStore)
        ),
        consentGate = consentManager,
        sdkInitializer = sdkInitializer,
        adLoader = AdMobRewardedAdLoader(appContext),
        adUnitId = AdMobConfig.activeRewardedAdUnitId
    )

    val interstitialManager: AdMobInterstitialManager = AdMobInterstitialManager(
        consentGate = consentManager,
        sdkInitializer = sdkInitializer,
        adLoader = AdMobInterstitialAdLoader(appContext),
        adUnitId = AdMobConfig.activeInterstitialAdUnitId,
        isRewardedAdShowingProvider = { rewardedManager.isAdCurrentlyShowing }
    )

    fun setCurrentActivity(activity: Activity?) {
        rewardedManager.setCurrentActivity(activity)
        interstitialManager.setCurrentActivity(activity)
    }

    fun clearCurrentActivity(activity: Activity) {
        rewardedManager.clearCurrentActivity(activity)
        interstitialManager.clearCurrentActivity(activity)
    }

    /**
     * Initializes MobileAds once at application startup if consent already permits ads.
     */
    fun initializeIfPermitted() {
        rewardedManager.initializeIfPermitted()
    }

    /**
     * Gathers UMP consent on the host Activity, initializes MobileAds once, and preloads
     * both rewarded and interstitial ads when permitted.
     */
    fun gatherConsentAndPrepareAds(activity: Activity) {
        setCurrentActivity(activity)
        consentManager.gatherConsent(activity) { canRequestAds ->
            if (canRequestAds) {
                sdkInitializer.initializeOnce(
                    onComplete = {
                        mainScope.launch {
                            rewardedManager.preloadRewardedVideo()
                            interstitialManager.preloadIfPermitted()
                        }
                    },
                    onFailed = { initError ->
                        mainScope.launch {
                            rewardedManager.markConsentUnavailable(initError)
                        }
                    }
                )
            } else {
                mainScope.launch {
                    rewardedManager.markConsentUnavailable(consentManager.lastConsentError)
                }
            }
        }
    }

    fun showInterstitialAtNaturalBreak(
        activity: Activity? = null,
        isPlaybackActive: Boolean,
        isCriticalFlowActive: Boolean = false,
        onContinue: () -> Unit
    ) {
        interstitialManager.showAtNaturalBreakIfEligible(
            activity = activity,
            isPlaybackActive = isPlaybackActive,
            isCriticalFlowActive = isCriticalFlowActive,
            onContinue = onContinue
        )
    }

    companion object {
        @Volatile
        private var instance: AdMobCoordinator? = null

        fun getInstance(
            context: Context,
            settingsDataStore: SettingsDataStore = SettingsDataStore(context.applicationContext)
        ): AdMobCoordinator {
            return instance ?: synchronized(this) {
                instance ?: AdMobCoordinator(context.applicationContext, settingsDataStore)
                    .also { instance = it }
            }
        }
    }
}
