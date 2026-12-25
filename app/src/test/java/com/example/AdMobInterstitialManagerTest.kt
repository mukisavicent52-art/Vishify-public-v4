package com.example

import android.app.Activity
import com.example.ads.AdConsentGate
import com.example.ads.AdMobConfig
import com.example.ads.AdMobInterstitialManager
import com.example.ads.AdSdkInitializer
import com.example.ads.InterstitialAdHandle
import com.example.ads.InterstitialAdLoader
import com.example.ads.InterstitialAdShowCallbacks
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class AdMobInterstitialManagerTest {

    private class FakeConsentGate(var allowed: Boolean = true) : AdConsentGate {
        override fun canRequestAds(): Boolean = allowed
        override fun gatherConsent(activity: Activity, onComplete: (Boolean) -> Unit) {
            onComplete(allowed)
        }
    }

    private class FakeSdkInitializer(var initialized: Boolean = true) : AdSdkInitializer {
        override val isInitialized: Boolean get() = initialized
        override fun initializeOnce(onComplete: () -> Unit, onFailed: (String) -> Unit) {
            initialized = true
            onComplete()
        }
    }

    private class FakeInterstitialHandle(
        private val throwOnShow: Boolean = false
    ) : InterstitialAdHandle {
        var showCalls = 0
        var lastCallbacks: InterstitialAdShowCallbacks? = null
        override fun show(activity: Activity, callbacks: InterstitialAdShowCallbacks) {
            if (throwOnShow) throw IllegalStateException("Simulated show failure")
            showCalls += 1
            lastCallbacks = callbacks
        }
    }

    private class FakeInterstitialLoader : InterstitialAdLoader {
        var loadCalls = 0
        var lastAdUnitId: String? = null
        private var pendingLoaded: ((InterstitialAdHandle) -> Unit)? = null
        private var pendingFailed: ((Int, String) -> Unit)? = null

        override fun load(
            adUnitId: String,
            onLoaded: (InterstitialAdHandle) -> Unit,
            onFailed: (errorCode: Int, errorMessage: String) -> Unit
        ) {
            loadCalls += 1
            lastAdUnitId = adUnitId
            pendingLoaded = onLoaded
            pendingFailed = onFailed
        }

        fun completeLoad(handle: InterstitialAdHandle) {
            val cb = pendingLoaded
            pendingLoaded = null
            pendingFailed = null
            cb?.invoke(handle)
        }

        fun failLoad(code: Int = 3) {
            val cb = pendingFailed
            pendingLoaded = null
            pendingFailed = null
            cb?.invoke(code, "No fill")
        }
    }

    @Test
    fun debugBuildUsesRealAppIdAndGoogleTestAdUnitIdsWhileKeepingProductionConfig() {
        assertEquals("ca-app-pub-4402322906952043~8517889770", AdMobConfig.activeAppId)
        assertEquals("ca-app-pub-3940256099942544/5224354917", AdMobConfig.activeRewardedAdUnitId)
        assertEquals("ca-app-pub-3940256099942544/1033173712", AdMobConfig.activeInterstitialAdUnitId)

        assertEquals("ca-app-pub-4402322906952043~8517889770", AdMobConfig.PRODUCTION_APP_ID)
        assertEquals("ca-app-pub-4402322906952043/6081756130", AdMobConfig.PRODUCTION_REWARDED_AD_UNIT_ID)
        assertEquals("ca-app-pub-4402322906952043/1662854732", AdMobConfig.PRODUCTION_INTERSTITIAL_AD_UNIT_ID)
    }

    @Test
    fun neverInterruptsActiveMusicPlaybackOrCriticalFlow() {
        var nowMs = 1_000L
        val activity = Robolectric.buildActivity(Activity::class.java).create().resume().get()
        val loader = FakeInterstitialLoader()
        val handle = FakeInterstitialHandle()
        val manager = AdMobInterstitialManager(
            consentGate = FakeConsentGate(true),
            sdkInitializer = FakeSdkInitializer(true),
            adLoader = loader,
            mainDispatcher = UnconfinedTestDispatcher(),
            clockMs = { nowMs }
        )

        manager.preloadIfPermitted()
        assertEquals(AdMobConfig.TEST_INTERSTITIAL_AD_UNIT_ID, loader.lastAdUnitId)
        loader.completeLoad(handle)

        // Advance well past startup grace period
        nowMs += 60_000L

        var continued = 0
        repeat(4) {
            manager.showAtNaturalBreakIfEligible(
                activity = activity,
                isPlaybackActive = true,
                onContinue = { continued += 1 }
            )
        }
        assertEquals(0, handle.showCalls)
        assertEquals(4, continued)

        // Also blocked during critical flow even when playback is paused
        manager.showAtNaturalBreakIfEligible(
            activity = activity,
            isPlaybackActive = false,
            isCriticalFlowActive = true,
            onContinue = { continued += 1 }
        )
        assertEquals(0, handle.showCalls)
        assertEquals(5, continued)
    }

    @Test
    fun respectsGracePeriodNavigationThresholdCooldownAndContinuesOnceOnDismiss() {
        var nowMs = 1_000L
        val activity = Robolectric.buildActivity(Activity::class.java).create().resume().get()
        val loader = FakeInterstitialLoader()
        val handle1 = FakeInterstitialHandle()
        val handle2 = FakeInterstitialHandle()
        val manager = AdMobInterstitialManager(
            consentGate = FakeConsentGate(true),
            sdkInitializer = FakeSdkInitializer(true),
            adLoader = loader,
            mainDispatcher = UnconfinedTestDispatcher(),
            clockMs = { nowMs }
        )

        manager.preloadIfPermitted()
        loader.completeLoad(handle1)

        var continued = 0
        // Inside startup grace period (30s) -> skipped
        repeat(3) {
            manager.showAtNaturalBreakIfEligible(activity, isPlaybackActive = false) { continued += 1 }
        }
        assertEquals(0, handle1.showCalls)
        assertEquals(3, continued)

        // Past startup grace period -> eligible now
        nowMs += 40_000L
        var navAfterAd = 0
        manager.showAtNaturalBreakIfEligible(activity, isPlaybackActive = false) { navAfterAd += 1 }
        assertEquals(1, handle1.showCalls)
        assertEquals(0, navAfterAd)

        handle1.lastCallbacks!!.onAdShowed()
        handle1.lastCallbacks!!.onAdImpression()
        handle1.lastCallbacks!!.onAdDismissed()
        // Duplicate dismiss must not double-continue navigation
        handle1.lastCallbacks!!.onAdDismissed()
        assertEquals(1, navAfterAd)

        // Background preload triggered for next ad
        assertEquals(2, loader.loadCalls)
        loader.completeLoad(handle2)

        // Inside 3-minute cooldown -> skipped even after 3 navigations
        nowMs += 60_000L
        repeat(3) {
            manager.showAtNaturalBreakIfEligible(activity, isPlaybackActive = false) { continued += 1 }
        }
        assertEquals(0, handle2.showCalls)
        assertEquals(6, continued)

        // Past 3-minute cooldown -> eligible again
        nowMs += 130_000L
        manager.showAtNaturalBreakIfEligible(activity, isPlaybackActive = false) { navAfterAd += 1 }
        assertEquals(1, handle2.showCalls)
    }

    @Test
    fun handlesLoadFailureExpirationDestroyedActivityAndShowExceptionWithoutBlockingNavigation() {
        var nowMs = 1_000L
        val controller = Robolectric.buildActivity(Activity::class.java).create().resume()
        val activity = controller.get()
        val loader = FakeInterstitialLoader()
        val manager = AdMobInterstitialManager(
            consentGate = FakeConsentGate(true),
            sdkInitializer = FakeSdkInitializer(true),
            adLoader = loader,
            mainDispatcher = UnconfinedTestDispatcher(),
            clockMs = { nowMs },
            startupGracePeriodMs = 0L,
            minNavigationActionsBeforeAd = 1
        )

        var continued = 0
        // Load failure -> never blocks navigation
        manager.preloadIfPermitted()
        loader.failLoad(code = 3)
        manager.showAtNaturalBreakIfEligible(activity, isPlaybackActive = false) { continued += 1 }
        assertEquals(1, continued)

        // Expired ad -> discarded, never shown, reloads cleanly
        val expiredHandle = FakeInterstitialHandle()
        loader.completeLoad(expiredHandle)
        nowMs += AdMobInterstitialManager.AD_EXPIRATION_MS + 1_000L
        manager.showAtNaturalBreakIfEligible(activity, isPlaybackActive = false) { continued += 1 }
        assertEquals(0, expiredHandle.showCalls)
        assertEquals(2, continued)

        // Throwing show() -> caught safely, continues navigation once
        val throwingHandle = FakeInterstitialHandle(throwOnShow = true)
        loader.completeLoad(throwingHandle)
        manager.showAtNaturalBreakIfEligible(activity, isPlaybackActive = false) { continued += 1 }
        assertEquals(3, continued)
        assertFalse(manager.isAdCurrentlyShowing)

        // Destroyed Activity -> never shows, continues navigation immediately
        val validHandle = FakeInterstitialHandle()
        loader.completeLoad(validHandle)
        controller.pause().stop().destroy()
        manager.clearCurrentActivity(activity)
        manager.showAtNaturalBreakIfEligible(activity, isPlaybackActive = false) { continued += 1 }
        assertEquals(0, validHandle.showCalls)
        assertEquals(4, continued)
    }

    @Test
    fun consentDeniedAndRewardedAdActivePreventInterstitialDisplay() {
        val activity = Robolectric.buildActivity(Activity::class.java).create().resume().get()
        val consent = FakeConsentGate(allowed = false)
        val loader = FakeInterstitialLoader()
        var rewardedShowing = false
        val manager = AdMobInterstitialManager(
            consentGate = consent,
            sdkInitializer = FakeSdkInitializer(true),
            adLoader = loader,
            isRewardedAdShowingProvider = { rewardedShowing },
            mainDispatcher = UnconfinedTestDispatcher(),
            startupGracePeriodMs = 0L,
            minNavigationActionsBeforeAd = 1
        )

        var continued = 0
        manager.preloadIfPermitted()
        assertEquals(0, loader.loadCalls)
        manager.showAtNaturalBreakIfEligible(activity, isPlaybackActive = false) { continued += 1 }
        assertEquals(1, continued)

        consent.allowed = true
        rewardedShowing = true
        val handle = FakeInterstitialHandle()
        manager.preloadIfPermitted()
        loader.completeLoad(handle)
        assertTrue(manager.hasReadyAd)
        manager.showAtNaturalBreakIfEligible(activity, isPlaybackActive = false) { continued += 1 }
        assertEquals(0, handle.showCalls)
        assertEquals(2, continued)
    }
}
