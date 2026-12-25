package com.example

import android.app.Activity
import com.example.ads.AdConsentGate
import com.example.ads.AdLoadErrorInfo
import com.example.ads.AdMobRewardedManager
import com.example.ads.AdSdkInitializer
import com.example.ads.RewardEntitlementStore
import com.example.ads.RewardedAdHandle
import com.example.ads.RewardedAdLoader
import com.example.ads.RewardedAdShowCallbacks
import com.example.ads.RewardedAdState
import com.example.ads.RewardedDownloadManager
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class AdMobRewardedManagerTest {

    private class FakeEntitlementStore(initial: Int = 0) : RewardEntitlementStore {
        private val flow = MutableStateFlow(initial)
        override val creditsFlow: Flow<Int> = flow
        override suspend fun getCredits(): Int = flow.value
        override suspend fun grantCredit(): Int {
            flow.value += 1
            return flow.value
        }
        override suspend fun consumeCredit(): Boolean {
            if (flow.value <= 0) return false
            flow.value -= 1
            return true
        }
    }

    private class FakeConsentGate(
        var allowed: Boolean = true,
        override var lastConsentError: String? = null
    ) : AdConsentGate {
        var gatherCalls = 0
        override fun canRequestAds(): Boolean = allowed
        override fun gatherConsent(activity: Activity, onComplete: (Boolean) -> Unit) {
            gatherCalls += 1
            onComplete(allowed)
        }
    }

    private class FakeSdkInitializer(
        var initialized: Boolean = true,
        var autoComplete: Boolean = true,
        var failWithMessage: String? = null
    ) : AdSdkInitializer {
        var initCalls = 0
        private var pendingSuccess: (() -> Unit)? = null
        private var pendingFail: ((String) -> Unit)? = null

        override val isInitialized: Boolean get() = initialized
        override fun initializeOnce(onComplete: () -> Unit, onFailed: (String) -> Unit) {
            initCalls += 1
            val failure = failWithMessage
            if (failure != null) {
                onFailed(failure)
                return
            }
            if (autoComplete) {
                initialized = true
                onComplete()
            } else {
                pendingSuccess = onComplete
                pendingFail = onFailed
            }
        }

        fun finishInit() {
            initialized = true
            val cb = pendingSuccess
            pendingSuccess = null
            pendingFail = null
            cb?.invoke()
        }
    }

    private class FakeAdHandle : RewardedAdHandle {
        var showCalls = 0
        var lastCallbacks: RewardedAdShowCallbacks? = null
        override fun show(activity: Activity, callbacks: RewardedAdShowCallbacks) {
            showCalls += 1
            lastCallbacks = callbacks
        }
    }

    private class FakeAdLoader : RewardedAdLoader {
        var loadCalls = 0
        var lastAdUnitId: String? = null
        private var pendingLoaded: ((RewardedAdHandle) -> Unit)? = null
        private var pendingFailed: ((AdLoadErrorInfo) -> Unit)? = null

        override fun load(
            adUnitId: String,
            onLoaded: (RewardedAdHandle) -> Unit,
            onFailed: (error: AdLoadErrorInfo) -> Unit
        ) {
            loadCalls += 1
            lastAdUnitId = adUnitId
            pendingLoaded = onLoaded
            pendingFailed = onFailed
        }

        fun completeLoad(handle: RewardedAdHandle) {
            val cb = pendingLoaded
            pendingLoaded = null
            pendingFailed = null
            cb?.invoke(handle)
        }

        fun failLoad(
            code: Int = 3,
            domain: String = "com.google.android.gms.ads",
            message: String = "No fill."
        ) {
            val cb = pendingFailed
            pendingLoaded = null
            pendingFailed = null
            cb?.invoke(AdLoadErrorInfo(code = code, domain = domain, message = message))
        }
    }

    private fun createFixture(
        consentAllowed: Boolean = true,
        sdkInitialized: Boolean = true,
        clockProvider: () -> Long = { 1_000L }
    ): Triple<AdMobRewardedManager, FakeAdLoader, FakeEntitlementStore> {
        val store = FakeEntitlementStore(0)
        val loader = FakeAdLoader()
        val manager = AdMobRewardedManager(
            rewardedDownloadManager = RewardedDownloadManager(store),
            consentGate = FakeConsentGate(consentAllowed),
            sdkInitializer = FakeSdkInitializer(sdkInitialized),
            adLoader = loader,
            mainDispatcher = UnconfinedTestDispatcher(),
            clockMs = clockProvider
        )
        return Triple(manager, loader, store)
    }

    @Test
    fun usesOfficialGoogleTestRewardedAdUnitIdInDebug() {
        val activity = Robolectric.buildActivity(Activity::class.java).create().resume().get()
        val (manager, loader, _) = createFixture()
        manager.setCurrentActivity(activity)
        manager.preloadRewardedVideo()

        assertEquals(
            "ca-app-pub-3940256099942544/5224354917",
            loader.lastAdUnitId
        )
    }

    @Test
    fun waitsForMobileAdsInitializeBeforeLoadingRewardedAd() {
        val activity = Robolectric.buildActivity(Activity::class.java).create().resume().get()
        val store = FakeEntitlementStore(0)
        val init = FakeSdkInitializer(initialized = false, autoComplete = false)
        val loader = FakeAdLoader()
        val manager = AdMobRewardedManager(
            rewardedDownloadManager = RewardedDownloadManager(store),
            consentGate = FakeConsentGate(allowed = true),
            sdkInitializer = init,
            adLoader = loader,
            mainDispatcher = UnconfinedTestDispatcher()
        )

        manager.watchRewardedVideoForDownload(activity)
        assertEquals(1, init.initCalls)
        assertEquals(0, loader.loadCalls)
        assertEquals(RewardedAdState.Loading, manager.adState.value)

        init.finishInit()
        assertEquals(1, loader.loadCalls)
    }

    @Test
    fun mobileAdsInitFailureSurfacesRealErrorAndDoesNotHang() {
        val activity = Robolectric.buildActivity(Activity::class.java).create().resume().get()
        val store = FakeEntitlementStore(0)
        val init = FakeSdkInitializer(
            initialized = false,
            failWithMessage = "MobileAds.initialize() failed [IllegalStateException]: missing meta-data"
        )
        val loader = FakeAdLoader()
        val manager = AdMobRewardedManager(
            rewardedDownloadManager = RewardedDownloadManager(store),
            consentGate = FakeConsentGate(allowed = true),
            sdkInitializer = init,
            adLoader = loader,
            mainDispatcher = UnconfinedTestDispatcher()
        )

        manager.watchRewardedVideoForDownload(activity)
        assertEquals(0, loader.loadCalls)
        assertEquals(
            RewardedAdState.Failed("MobileAds.initialize() failed [IllegalStateException]: missing meta-data"),
            manager.adState.value
        )
    }

    @Test
    fun consentDeniedBlocksAdRequestAndSurfacesExactConsentError() = runTest {
        val activity = Robolectric.buildActivity(Activity::class.java).create().resume().get()
        val store = FakeEntitlementStore(0)
        val consent = FakeConsentGate(
            allowed = false,
            lastConsentError = "UMP consent update failed [code=2]: No form configured."
        )
        val init = FakeSdkInitializer(initialized = false)
        val loader = FakeAdLoader()
        val manager = AdMobRewardedManager(
            rewardedDownloadManager = RewardedDownloadManager(store),
            consentGate = consent,
            sdkInitializer = init,
            adLoader = loader,
            mainDispatcher = UnconfinedTestDispatcher()
        )

        manager.gatherConsentAndPrepareAds(activity)

        assertEquals(1, consent.gatherCalls)
        assertEquals(0, init.initCalls)
        assertEquals(0, loader.loadCalls)
        assertEquals(
            RewardedAdState.NotAvailable("UMP consent update failed [code=2]: No form configured."),
            manager.adState.value
        )
        assertEquals(0, store.getCredits())
    }

    @Test
    fun rewardGrantedStrictlyOnceInOnUserEarnedRewardAndNeverOnLoadShowImpressionClickOrDismiss() = runTest {
        val activity = Robolectric.buildActivity(Activity::class.java).create().resume().get()
        val (manager, loader, store) = createFixture()
        val handle = FakeAdHandle()
        var callbackCount = 0

        manager.watchRewardedVideoForDownload(activity) {
            callbackCount += 1
        }
        assertEquals(RewardedAdState.Loading, manager.adState.value)

        // Load completes -> auto-shows -> still 0 credits
        loader.completeLoad(handle)
        assertEquals(1, handle.showCalls)
        assertEquals(0, store.getCredits())

        val callbacks = handle.lastCallbacks!!
        callbacks.onAdShowed()
        callbacks.onAdImpression()
        callbacks.onAdClicked()
        assertEquals(0, store.getCredits())

        // Reward earned twice for same session -> strictly 1 credit
        callbacks.onUserEarnedReward()
        callbacks.onUserEarnedReward()
        assertEquals(1, store.getCredits())
        assertEquals(1, callbackCount)
        assertTrue(manager.adState.value is RewardedAdState.RewardEarned)

        // Dismiss preserves earned state and triggers background preload for next watch
        callbacks.onAdDismissed()
        assertEquals(1, store.getCredits())
        assertTrue(manager.adState.value is RewardedAdState.RewardEarned)
        assertEquals(2, loader.loadCalls)
    }

    @Test
    fun dismissalBeforeRewardGrantsZeroCreditsAndReloads() = runTest {
        val activity = Robolectric.buildActivity(Activity::class.java).create().resume().get()
        val (manager, loader, store) = createFixture()
        val handle = FakeAdHandle()

        manager.watchRewardedVideoForDownload(activity)
        loader.completeLoad(handle)

        val callbacks = handle.lastCallbacks!!
        callbacks.onAdShowed()
        callbacks.onAdDismissed()

        assertEquals(0, store.getCredits())
        assertEquals(
            RewardedAdState.NotAvailable(AdMobRewardedManager.CLOSED_EARLY_MESSAGE),
            manager.adState.value
        )
        assertEquals(2, loader.loadCalls)
    }

    @Test
    fun loadFailureSurfacesExactCodeDomainAndMessageAndRetryLoadsOnce() = runTest {
        val activity = Robolectric.buildActivity(Activity::class.java).create().resume().get()
        val (manager, loader, store) = createFixture()
        manager.setCurrentActivity(activity)

        // Rapid taps while loading must not trigger duplicate simultaneous loads
        manager.watchRewardedVideoForDownload(activity)
        manager.watchRewardedVideoForDownload(activity)
        manager.retryLoadRewardedVideo()
        assertEquals(1, loader.loadCalls)

        loader.failLoad(
            code = 3,
            domain = "com.google.android.gms.ads",
            message = "No fill."
        )
        assertEquals(
            RewardedAdState.Failed(
                message = "Ad load failed [code=3, domain=com.google.android.gms.ads]: No fill.",
                isNoFill = true
            ),
            manager.adState.value
        )
        assertEquals(0, store.getCredits())

        manager.retryLoadRewardedVideo()
        assertEquals(2, loader.loadCalls)
        assertEquals(RewardedAdState.Loading, manager.adState.value)
    }

    @Test
    fun expiredAdIsDiscardedAndReloadedBeforeShowing() = runTest {
        var nowMs = 1_000L
        val activity = Robolectric.buildActivity(Activity::class.java).create().resume().get()
        val (manager, loader, _) = createFixture(clockProvider = { nowMs })
        val firstHandle = FakeAdHandle()
        val freshHandle = FakeAdHandle()

        manager.setCurrentActivity(activity)
        manager.preloadRewardedVideo()
        loader.completeLoad(firstHandle)
        assertEquals(RewardedAdState.AdAvailable, manager.adState.value)

        // Advance clock past 55-minute TTL
        nowMs += AdMobRewardedManager.AD_EXPIRATION_MS + 1_000L

        manager.watchRewardedVideoForDownload(activity)
        assertEquals(0, firstHandle.showCalls)
        assertEquals(2, loader.loadCalls)

        loader.completeLoad(freshHandle)
        assertEquals(1, freshHandle.showCalls)
    }

    @Test
    fun cancelPendingWatchPreventsAutoShowWhenDialogClosesDuringLoad() = runTest {
        val activity = Robolectric.buildActivity(Activity::class.java).create().resume().get()
        val (manager, loader, store) = createFixture()
        val handle = FakeAdHandle()

        manager.watchRewardedVideoForDownload(activity)
        manager.cancelPendingWatchRequest()

        loader.completeLoad(handle)
        assertEquals(0, handle.showCalls)
        assertEquals(0, store.getCredits())
        assertEquals(RewardedAdState.AdAvailable, manager.adState.value)
    }

    @Test
    fun destroyedActivityDoesNotCrashOrShowAd() = runTest {
        val controller = Robolectric.buildActivity(Activity::class.java).create().resume()
        val activity = controller.get()
        val (manager, loader, store) = createFixture()
        val handle = FakeAdHandle()

        manager.preloadRewardedVideo()
        loader.completeLoad(handle)

        controller.pause().stop().destroy()
        manager.clearCurrentActivity(activity)
        manager.watchRewardedVideoForDownload(activity)

        assertEquals(0, handle.showCalls)
        assertEquals(0, store.getCredits())
        assertEquals(
            RewardedAdState.NotAvailable(AdMobRewardedManager.MISSING_ACTIVITY_MESSAGE),
            manager.adState.value
        )
    }
}
