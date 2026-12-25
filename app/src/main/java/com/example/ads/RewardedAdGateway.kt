package com.example.ads

import android.app.Activity
import android.content.Context
import android.util.Log
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.OnUserEarnedRewardListener
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Structured error information captured from Google Mobile Ads LoadAdError.
 */
data class AdLoadErrorInfo(
    val code: Int,
    val domain: String,
    val message: String,
    val responseInfo: String? = null
) {
    fun formatForDisplay(prefix: String = "Ad load failed"): String {
        val cleanMessage = message.ifBlank { "No additional error message" }
        val cleanDomain = domain.ifBlank { "unknown" }
        return "$prefix [code=$code, domain=$cleanDomain]: $cleanMessage"
    }
}

/**
 * Callbacks emitted while presenting a rewarded video ad.
 */
interface RewardedAdShowCallbacks {
    fun onAdShowed()
    fun onAdImpression()
    fun onAdClicked()
    fun onAdDismissed()
    fun onAdFailedToShow(errorMessage: String)
    fun onUserEarnedReward()
}

/**
 * Thin handle wrapping a loaded rewarded video ad instance.
 */
interface RewardedAdHandle {
    fun show(activity: Activity, callbacks: RewardedAdShowCallbacks)
}

/**
 * Thin loader wrapping Google Mobile Ads RewardedAd.load().
 */
interface RewardedAdLoader {
    fun load(
        adUnitId: String,
        onLoaded: (RewardedAdHandle) -> Unit,
        onFailed: (error: AdLoadErrorInfo) -> Unit
    )
}

/**
 * Ensures MobileAds.initialize() runs once and completes before any ad request is sent.
 */
interface AdSdkInitializer {
    val isInitialized: Boolean
    fun initializeOnce(
        onComplete: () -> Unit,
        onFailed: (String) -> Unit = {}
    )
}

class GoogleMobileAdsInitializer(
    context: Context,
    private val ioScope: CoroutineScope
) : AdSdkInitializer {
    private val appContext: Context = context.applicationContext
    private val initStarted = AtomicBoolean(false)
    private val initCompleted = AtomicBoolean(false)
    private val pendingSuccessCallbacks = ArrayList<() -> Unit>()
    private val pendingFailureCallbacks = ArrayList<(String) -> Unit>()
    private val lock = Any()

    override val isInitialized: Boolean
        get() = initCompleted.get()

    override fun initializeOnce(
        onComplete: () -> Unit,
        onFailed: (String) -> Unit
    ) {
        if (initCompleted.get()) {
            onComplete()
            return
        }
        synchronized(lock) {
            if (initCompleted.get()) {
                onComplete()
                return
            }
            pendingSuccessCallbacks.add(onComplete)
            pendingFailureCallbacks.add(onFailed)
        }
        if (!initStarted.compareAndSet(false, true)) {
            Log.d(TAG, "MobileAds.initialize() already running; waiting for completion.")
            return
        }
        Log.d(TAG, "Starting MobileAds.initialize()...")
        ioScope.launch(Dispatchers.IO) {
            runCatching {
                MobileAds.initialize(appContext) { initializationStatus ->
                    val statusSummary = initializationStatus.adapterStatusMap.entries.joinToString { (adapter, status) ->
                        "$adapter=${status.initializationState}(${status.latency}ms)"
                    }
                    Log.d(TAG, "MobileAds.initialize() completed. Adapters: $statusSummary")
                    completeInitialization()
                }
            }.onFailure { err ->
                val detail = "MobileAds.initialize() failed [${err.javaClass.simpleName}]: ${err.message ?: "unknown error"}"
                Log.e(TAG, detail, err)
                failInitialization(detail)
            }
        }
    }

    private fun completeInitialization() {
        val callbacksToRun: List<() -> Unit>
        synchronized(lock) {
            initCompleted.set(true)
            callbacksToRun = pendingSuccessCallbacks.toList()
            pendingSuccessCallbacks.clear()
            pendingFailureCallbacks.clear()
        }
        callbacksToRun.forEach { it() }
    }

    private fun failInitialization(message: String) {
        val callbacksToRun: List<(String) -> Unit>
        synchronized(lock) {
            initStarted.set(false)
            callbacksToRun = pendingFailureCallbacks.toList()
            pendingSuccessCallbacks.clear()
            pendingFailureCallbacks.clear()
        }
        callbacksToRun.forEach { it(message) }
    }

    companion object {
        private const val TAG = "GmaInitializer"
    }
}

class AdMobRewardedAdLoader(
    context: Context
) : RewardedAdLoader {
    private val appContext: Context = context.applicationContext

    override fun load(
        adUnitId: String,
        onLoaded: (RewardedAdHandle) -> Unit,
        onFailed: (error: AdLoadErrorInfo) -> Unit
    ) {
        Log.d(TAG, "Calling RewardedAd.load(adUnitId=$adUnitId)")
        val adRequest = AdRequest.Builder().build()
        RewardedAd.load(
            appContext,
            adUnitId,
            adRequest,
            object : RewardedAdLoadCallback() {
                override fun onAdLoaded(rewardedAd: RewardedAd) {
                    val adapter = rewardedAd.responseInfo.mediationAdapterClassName ?: "unknown"
                    Log.d(TAG, "RewardedAd loaded successfully (adUnitId=$adUnitId, adapter=$adapter)")
                    onLoaded(AdMobRewardedAdHandle(rewardedAd))
                }

                override fun onAdFailedToLoad(loadAdError: LoadAdError) {
                    val responseSummary = loadAdError.responseInfo?.toString()
                    val details = "RewardedAd failed to load: adUnitId=$adUnitId " +
                        "code=${loadAdError.code} " +
                        "domain=${loadAdError.domain} " +
                        "message=${loadAdError.message} " +
                        "cause=${loadAdError.cause} " +
                        "responseInfo=$responseSummary"
                    if (loadAdError.code == AdRequest.ERROR_CODE_NO_FILL) {
                        Log.w(TAG, details)
                    } else {
                        Log.e(TAG, details)
                    }
                    onFailed(
                        AdLoadErrorInfo(
                            code = loadAdError.code,
                            domain = loadAdError.domain,
                            message = loadAdError.message,
                            responseInfo = responseSummary
                        )
                    )
                }
            }
        )
    }

    companion object {
        private const val TAG = "AdMobRewardedLoader"
    }
}

private class AdMobRewardedAdHandle(
    private val rewardedAd: RewardedAd
) : RewardedAdHandle {
    override fun show(activity: Activity, callbacks: RewardedAdShowCallbacks) {
        rewardedAd.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdShowedFullScreenContent() {
                Log.d(TAG, "RewardedAd showed full-screen content.")
                callbacks.onAdShowed()
            }

            override fun onAdImpression() {
                Log.d(TAG, "RewardedAd recorded impression.")
                callbacks.onAdImpression()
            }

            override fun onAdClicked() {
                Log.d(TAG, "RewardedAd clicked.")
                callbacks.onAdClicked()
            }

            override fun onAdDismissedFullScreenContent() {
                Log.d(TAG, "RewardedAd dismissed.")
                callbacks.onAdDismissed()
            }

            override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                val detail = "Ad show failed [code=${adError.code}, domain=${adError.domain}]: ${adError.message}"
                Log.e(TAG, detail)
                callbacks.onAdFailedToShow(detail)
            }
        }

        val rewardListener = OnUserEarnedRewardListener { rewardItem ->
            Log.d(TAG, "OnUserEarnedRewardListener fired: type=${rewardItem.type} amount=${rewardItem.amount}")
            callbacks.onUserEarnedReward()
        }
        rewardedAd.show(activity, rewardListener)
    }

    companion object {
        private const val TAG = "AdMobRewardedHandle"
    }
}
