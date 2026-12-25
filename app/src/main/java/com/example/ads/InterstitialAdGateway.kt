package com.example.ads

import android.app.Activity
import android.content.Context
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback

/**
 * Callbacks emitted while presenting a full-screen interstitial ad.
 * Intentionally has NO reward callback — interstitial impressions never grant download credits.
 */
interface InterstitialAdShowCallbacks {
    fun onAdShowed()
    fun onAdImpression()
    fun onAdClicked()
    fun onAdDismissed()
    fun onAdFailedToShow(errorMessage: String)
}

/**
 * Thin handle wrapping a loaded Google Mobile Ads InterstitialAd instance.
 */
interface InterstitialAdHandle {
    fun show(activity: Activity, callbacks: InterstitialAdShowCallbacks)
}

/**
 * Thin loader wrapping Google Mobile Ads InterstitialAd.load().
 */
interface InterstitialAdLoader {
    fun load(
        adUnitId: String,
        onLoaded: (InterstitialAdHandle) -> Unit,
        onFailed: (errorCode: Int, errorMessage: String) -> Unit
    )
}

class AdMobInterstitialAdLoader(
    context: Context
) : InterstitialAdLoader {
    private val appContext: Context = context.applicationContext

    override fun load(
        adUnitId: String,
        onLoaded: (InterstitialAdHandle) -> Unit,
        onFailed: (errorCode: Int, errorMessage: String) -> Unit
    ) {
        android.util.Log.d("AdMobInterstitialLoader", "Calling InterstitialAd.load(adUnitId=$adUnitId)")
        val adRequest = AdRequest.Builder().build()
        InterstitialAd.load(
            appContext,
            adUnitId,
            adRequest,
            object : InterstitialAdLoadCallback() {
                override fun onAdLoaded(interstitialAd: InterstitialAd) {
                    val adapter = interstitialAd.responseInfo.mediationAdapterClassName ?: "unknown"
                    android.util.Log.d("AdMobInterstitialLoader", "InterstitialAd loaded (adUnitId=$adUnitId, adapter=$adapter)")
                    onLoaded(AdMobInterstitialAdHandle(interstitialAd))
                }

                override fun onAdFailedToLoad(loadAdError: LoadAdError) {
                    val details = "InterstitialAd failed to load: adUnitId=$adUnitId " +
                        "code=${loadAdError.code} " +
                        "domain=${loadAdError.domain} " +
                        "message=${loadAdError.message} " +
                        "cause=${loadAdError.cause} " +
                        "responseInfo=${loadAdError.responseInfo}"
                    if (loadAdError.code == AdRequest.ERROR_CODE_NO_FILL) {
                        android.util.Log.w("AdMobInterstitialLoader", details)
                    } else {
                        android.util.Log.e("AdMobInterstitialLoader", details)
                    }
                    onFailed(loadAdError.code, "${loadAdError.domain}: ${loadAdError.message}")
                }
            }
        )
    }
}

private class AdMobInterstitialAdHandle(
    private val interstitialAd: InterstitialAd
) : InterstitialAdHandle {
    override fun show(activity: Activity, callbacks: InterstitialAdShowCallbacks) {
        interstitialAd.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdShowedFullScreenContent() {
                callbacks.onAdShowed()
            }

            override fun onAdImpression() {
                callbacks.onAdImpression()
            }

            override fun onAdClicked() {
                callbacks.onAdClicked()
            }

            override fun onAdDismissedFullScreenContent() {
                callbacks.onAdDismissed()
            }

            override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                callbacks.onAdFailedToShow(adError.message)
            }
        }
        interstitialAd.show(activity)
    }
}
