package com.example.ads

import android.app.Activity
import android.util.Log
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.lang.ref.WeakReference
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * Manages Google AdMob interstitial ads at natural navigation breaks.
 *
 * Strict safeguards:
 * - Preloads silently once UMP consent permits and MobileAds is initialized.
 * - NEVER interrupts active music playback or critical user flows (auth, uploads, downloads, admin).
 * - NEVER blocks navigation when an ad is unavailable, expired, loading, or skipped.
 * - Enforces startup grace period, minimum cooldown interval, navigation threshold, and session cap.
 * - NEVER grants rewards or download credits for interstitial impressions or dismissals.
 * - Lifecycle-safe via WeakReference<Activity>.
 */
class AdMobInterstitialManager internal constructor(
    private val consentGate: AdConsentGate,
    private val sdkInitializer: AdSdkInitializer,
    private val adLoader: InterstitialAdLoader,
    private val adUnitId: String = AdMobConfig.activeInterstitialAdUnitId,
    private val isRewardedAdShowingProvider: () -> Boolean = { false },
    private val mainDispatcher: CoroutineDispatcher = Dispatchers.Main.immediate,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val startupGracePeriodMs: Long = STARTUP_GRACE_PERIOD_MS,
    private val minIntervalBetweenAdsMs: Long = MIN_INTERVAL_BETWEEN_ADS_MS,
    private val minNavigationActionsBeforeAd: Int = MIN_NAVIGATION_ACTIONS_BEFORE_AD,
    private val maxInterstitialsPerSession: Int = MAX_INTERSTITIALS_PER_SESSION
) {
    private val scope = CoroutineScope(SupervisorJob() + mainDispatcher)
    private val sessionStartedAtMs: Long = clockMs()

    private val isLoading = AtomicBoolean(false)
    private val isShowing = AtomicBoolean(false)
    private val loadGeneration = AtomicLong(0L)
    private val navigationCountSinceLastAd = AtomicInteger(0)
    private val shownCountInSession = AtomicInteger(0)

    private var lastShownAtEpochMs: Long = 0L
    private var nextAllowedLoadAtEpochMs: Long = 0L
    private var loadedInterstitialAd: InterstitialAdHandle? = null
    private var loadedAtEpochMs: Long = 0L
    private var activeActivityRef: WeakReference<Activity>? = null

    val isAdCurrentlyShowing: Boolean
        get() = isShowing.get()

    val hasReadyAd: Boolean
        get() = hasValidLoadedAd()

    fun setCurrentActivity(activity: Activity?) {
        activeActivityRef = activity?.let { WeakReference(it) }
    }

    fun clearCurrentActivity(activity: Activity) {
        if (activeActivityRef?.get() === activity) {
            activeActivityRef = null
        }
    }

    fun preloadIfPermitted() {
        if (!consentGate.canRequestAds()) return
        if (!sdkInitializer.isInitialized) return
        if (isShowing.get()) return
        discardIfExpired()
        if (loadedInterstitialAd != null) return
        if (shownCountInSession.get() >= maxInterstitialsPerSession) return
        if (clockMs() < nextAllowedLoadAtEpochMs) return
        if (!isLoading.compareAndSet(false, true)) return

        val myGen = loadGeneration.incrementAndGet()
        runCatching {
            adLoader.load(
                adUnitId = adUnitId,
                onLoaded = { handle ->
                    scope.launch {
                        if (myGen != loadGeneration.get()) return@launch
                        isLoading.set(false)
                        nextAllowedLoadAtEpochMs = 0L
                        loadedInterstitialAd = handle
                        loadedAtEpochMs = clockMs()
                    }
                },
                onFailed = { errorCode, _ ->
                    scope.launch {
                        if (myGen != loadGeneration.get()) return@launch
                        Log.w(TAG, "Interstitial ad failed to load (code=$errorCode); backing off before retry")
                        isLoading.set(false)
                        loadedInterstitialAd = null
                        loadedAtEpochMs = 0L
                        nextAllowedLoadAtEpochMs = clockMs() + LOAD_FAILURE_BACKOFF_MS
                    }
                }
            )
        }.onFailure { err ->
            Log.w(TAG, "Unexpected error while loading interstitial ad", err)
            isLoading.set(false)
            loadedInterstitialAd = null
            loadedAtEpochMs = 0L
            nextAllowedLoadAtEpochMs = clockMs() + LOAD_FAILURE_BACKOFF_MS
        }
    }

    /**
     * Evaluates whether an interstitial may be shown at a natural navigation break.
     *
     * [onContinue] is ALWAYS invoked — immediately if skipped, or once the ad is dismissed/fails
     * to show — so navigation is never blocked.
     */
    fun showAtNaturalBreakIfEligible(
        activity: Activity? = null,
        isPlaybackActive: Boolean,
        isCriticalFlowActive: Boolean = false,
        onContinue: () -> Unit
    ) {
        val continueOnceFlag = AtomicBoolean(false)
        val safeContinue: () -> Unit = {
            if (continueOnceFlag.compareAndSet(false, true)) {
                onContinue()
            }
        }

        if (activity != null) {
            setCurrentActivity(activity)
        }

        val currentNavCount = navigationCountSinceLastAd.incrementAndGet()
        val now = clockMs()

        // Hard safety gates: never interrupt playback, critical flows, or rewarded ads.
        if (isPlaybackActive || isCriticalFlowActive || isRewardedAdShowingProvider() || isShowing.get()) {
            safeContinue()
            return
        }

        // Consent gate
        if (!consentGate.canRequestAds()) {
            safeContinue()
            return
        }

        // Frequency caps
        val withinStartupGrace = (now - sessionStartedAtMs) < startupGracePeriodMs
        val withinCooldown = lastShownAtEpochMs > 0L && (now - lastShownAtEpochMs) < minIntervalBetweenAdsMs
        val underNavThreshold = currentNavCount < minNavigationActionsBeforeAd
        val reachedSessionCap = shownCountInSession.get() >= maxInterstitialsPerSession

        if (withinStartupGrace || withinCooldown || underNavThreshold || reachedSessionCap) {
            preloadIfPermitted()
            safeContinue()
            return
        }

        discardIfExpired()
        val readyAd = loadedInterstitialAd
        val hostActivity = resolveUsableActivity(activity)

        if (readyAd == null || hostActivity == null) {
            preloadIfPermitted()
            safeContinue()
            return
        }

        if (!isShowing.compareAndSet(false, true)) {
            safeContinue()
            return
        }

        loadedInterstitialAd = null
        loadedAtEpochMs = 0L

        val callbacks = object : InterstitialAdShowCallbacks {
            override fun onAdShowed() {
                lastShownAtEpochMs = clockMs()
                navigationCountSinceLastAd.set(0)
                shownCountInSession.incrementAndGet()
            }

            override fun onAdImpression() {
                // Impressions NEVER grant rewards or download credits.
            }

            override fun onAdClicked() {
                // Clicks NEVER grant rewards or download credits.
            }

            override fun onAdDismissed() {
                scope.launch {
                    isShowing.set(false)
                    safeContinue()
                    preloadIfPermitted()
                }
            }

            override fun onAdFailedToShow(errorMessage: String) {
                scope.launch {
                    Log.w(TAG, "Interstitial ad failed to show")
                    isShowing.set(false)
                    safeContinue()
                    preloadIfPermitted()
                }
            }
        }

        runCatching {
            readyAd.show(hostActivity, callbacks)
        }.onFailure { err ->
            Log.e(TAG, "Failed to present interstitial ad", err)
            isShowing.set(false)
            safeContinue()
            preloadIfPermitted()
        }
    }

    private fun hasValidLoadedAd(): Boolean = loadedInterstitialAd != null && !isAdExpired()

    private fun isAdExpired(): Boolean {
        if (loadedInterstitialAd == null) return false
        return clockMs() - loadedAtEpochMs >= AD_EXPIRATION_MS
    }

    private fun discardIfExpired() {
        if (isAdExpired()) {
            loadedInterstitialAd = null
            loadedAtEpochMs = 0L
        }
    }

    private fun resolveUsableActivity(explicitActivity: Activity?): Activity? {
        val candidate = explicitActivity ?: activeActivityRef?.get()
        return if (candidate != null && !candidate.isFinishing && !candidate.isDestroyed) {
            candidate
        } else {
            null
        }
    }

    companion object {
        private const val TAG = "AdMobInterstitialMgr"

        const val STARTUP_GRACE_PERIOD_MS = 30_000L
        const val MIN_INTERVAL_BETWEEN_ADS_MS = 180_000L
        const val MIN_NAVIGATION_ACTIONS_BEFORE_AD = 3
        const val MAX_INTERSTITIALS_PER_SESSION = 6
        const val AD_EXPIRATION_MS = 55L * 60L * 1000L
        const val LOAD_FAILURE_BACKOFF_MS = 30_000L
    }
}
