package com.example.ads

import android.app.Activity
import android.content.Context
import android.util.Log
import com.example.data.local.SettingsDataStore
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.lang.ref.WeakReference
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Manages Google AdMob rewarded video ads, UMP consent gating, lifecycle safety,
 * expiration/reloading, and single-use download credit rewards.
 *
 * Development note:
 * - Uses Google's official sample test App ID (in AndroidManifest.xml) and test rewarded ad unit ID.
 * - Replace both with real production IDs only when supplied by the developer.
 * - Optional production hardening: enable AdMob Server-Side Verification (SSV) on the rewarded
 *   ad unit to validate rewards server-side against abuse.
 */
class AdMobRewardedManager internal constructor(
    val rewardedDownloadManager: RewardedDownloadManager,
    private val consentGate: AdConsentGate,
    private val sdkInitializer: AdSdkInitializer,
    private val adLoader: RewardedAdLoader,
    private val adUnitId: String = AdMobConfig.activeRewardedAdUnitId,
    private val mainDispatcher: CoroutineDispatcher = Dispatchers.Main.immediate,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val sessionIdProvider: () -> String = { UUID.randomUUID().toString() }
) {
    private val scope = CoroutineScope(SupervisorJob() + mainDispatcher)

    private val isShowing = AtomicBoolean(false)
    private val isLoading = AtomicBoolean(false)
    private val loadGeneration = AtomicLong(0L)

    private val _adState = MutableStateFlow<RewardedAdState>(RewardedAdState.Initializing)
    val adState: StateFlow<RewardedAdState> = _adState.asStateFlow()

    val creditsFlow = rewardedDownloadManager.creditsFlow

    private var loadedRewardedAd: RewardedAdHandle? = null
    private var loadedAtEpochMs: Long = 0L
    private var autoShowWhenLoaded = false
    private var pendingRewardCallback: (() -> Unit)? = null
    private var activeActivityRef: WeakReference<Activity>? = null
    private var pendingGrantJob: Job? = null

    val isAdCurrentlyShowing: Boolean
        get() = isShowing.get()

    internal fun markConsentUnavailable(detail: String? = null) {
        val reason = detail?.takeIf { it.isNotBlank() }
            ?: consentGate.lastConsentError?.takeIf { it.isNotBlank() }
            ?: CONSENT_BLOCKED_MESSAGE
        Log.e(TAG, "Ad requests blocked by consent state: $reason")
        _adState.value = RewardedAdState.NotAvailable(reason)
    }

    fun setCurrentActivity(activity: Activity?) {
        activeActivityRef = activity?.let { WeakReference(it) }
    }

    fun clearCurrentActivity(activity: Activity) {
        if (activeActivityRef?.get() === activity) {
            activeActivityRef = null
        }
    }

    /**
     * Initializes MobileAds once at startup ONLY if consent already permits requesting ads
     * (e.g., from a previous session or regions where no consent prompt is required).
     */
    fun initializeIfPermitted() {
        if (!consentGate.canRequestAds()) {
            return
        }
        sdkInitializer.initializeOnce(
            onComplete = {
                scope.launch {
                    if (_adState.value is RewardedAdState.Initializing) {
                        _adState.value = RewardedAdState.Ready
                    }
                }
            },
            onFailed = { initError ->
                scope.launch {
                    Log.e(TAG, "Startup MobileAds initialization failed: $initError")
                    _adState.value = RewardedAdState.Failed(message = initError)
                }
            }
        )
    }

    /**
     * Gathers privacy consent via UMP on the host Activity before initializing MobileAds
     * or requesting any rewarded ad.
     */
    fun gatherConsentAndPrepareAds(activity: Activity) {
        setCurrentActivity(activity)
        consentGate.gatherConsent(activity) { canRequestAds ->
            scope.launch {
                if (canRequestAds) {
                    sdkInitializer.initializeOnce(
                        onComplete = {
                            scope.launch {
                                if (_adState.value is RewardedAdState.Initializing) {
                                    _adState.value = RewardedAdState.Ready
                                }
                                if (!hasValidLoadedAd() && !isLoading.get() && !isShowing.get()) {
                                    loadRewardedVideoInternal(showWhenReady = false, onRewardGranted = null)
                                }
                            }
                        },
                        onFailed = { initError ->
                            scope.launch {
                                Log.e(TAG, "Cannot preload rewarded ad: $initError")
                                _adState.value = RewardedAdState.Failed(message = initError)
                            }
                        }
                    )
                } else {
                    markConsentUnavailable(consentGate.lastConsentError)
                }
            }
        }
    }

    fun preloadRewardedVideo() {
        if (!consentGate.canRequestAds()) {
            val activity = resolveUsableActivity(null)
            if (activity != null) {
                gatherConsentAndPrepareAds(activity)
            } else {
                markConsentUnavailable(consentGate.lastConsentError ?: MISSING_ACTIVITY_MESSAGE)
            }
            return
        }
        ensureInitializedAndLoad(showWhenReady = false, onRewardGranted = null)
    }

    fun retryLoadRewardedVideo() {
        if (isShowing.get() || isLoading.get()) return
        discardIfExpired()
        if (hasValidLoadedAd()) {
            _adState.value = RewardedAdState.AdAvailable
            return
        }
        preloadRewardedVideo()
    }

    fun watchRewardedVideoForDownload(
        activity: Activity? = null,
        onRewardGranted: (() -> Unit)? = null
    ) {
        if (activity != null) {
            setCurrentActivity(activity)
        }
        if (isShowing.get()) return

        if (!consentGate.canRequestAds()) {
            val hostActivity = resolveUsableActivity(activity)
            if (hostActivity == null) {
                Log.e(TAG, MISSING_ACTIVITY_MESSAGE)
                _adState.value = RewardedAdState.NotAvailable(MISSING_ACTIVITY_MESSAGE)
                return
            }
            autoShowWhenLoaded = true
            if (onRewardGranted != null) {
                pendingRewardCallback = onRewardGranted
            }
            _adState.value = RewardedAdState.Loading
            consentGate.gatherConsent(hostActivity) { canRequestAds ->
                scope.launch {
                    if (!canRequestAds) {
                        autoShowWhenLoaded = false
                        pendingRewardCallback = null
                        markConsentUnavailable(consentGate.lastConsentError)
                        return@launch
                    }
                    if (!autoShowWhenLoaded) {
                        ensureInitializedAndLoad(showWhenReady = false, onRewardGranted = null)
                        return@launch
                    }
                    val callback = pendingRewardCallback
                    ensureInitializedAndLoad(showWhenReady = true, onRewardGranted = callback)
                }
            }
            return
        }

        discardIfExpired()
        val readyAd = loadedRewardedAd
        if (readyAd != null) {
            showLoadedAdInternal(readyAd, resolveUsableActivity(activity), onRewardGranted)
            return
        }

        ensureInitializedAndLoad(showWhenReady = true, onRewardGranted = onRewardGranted)
    }

    fun cancelPendingWatchRequest() {
        autoShowWhenLoaded = false
        pendingRewardCallback = null
    }

    fun resetFeedbackState() {
        discardIfExpired()
        _adState.value = when {
            isShowing.get() -> RewardedAdState.Showing
            isLoading.get() -> RewardedAdState.Loading
            hasValidLoadedAd() -> RewardedAdState.AdAvailable
            sdkInitializer.isInitialized -> RewardedAdState.Ready
            else -> RewardedAdState.Initializing
        }
    }

    private fun ensureInitializedAndLoad(
        showWhenReady: Boolean,
        onRewardGranted: (() -> Unit)?
    ) {
        if (!sdkInitializer.isInitialized) {
            if (showWhenReady) {
                autoShowWhenLoaded = true
                if (onRewardGranted != null) {
                    pendingRewardCallback = onRewardGranted
                }
                _adState.value = RewardedAdState.Loading
            }
            sdkInitializer.initializeOnce(
                onComplete = {
                    scope.launch {
                        loadRewardedVideoInternal(
                            showWhenReady = autoShowWhenLoaded || showWhenReady,
                            onRewardGranted = pendingRewardCallback ?: onRewardGranted
                        )
                    }
                },
                onFailed = { initError ->
                    scope.launch {
                        autoShowWhenLoaded = false
                        pendingRewardCallback = null
                        Log.e(TAG, "Rewarded ad blocked because MobileAds init failed: $initError")
                        _adState.value = RewardedAdState.Failed(message = initError)
                    }
                }
            )
            return
        }
        loadRewardedVideoInternal(showWhenReady = showWhenReady, onRewardGranted = onRewardGranted)
    }

    private fun loadRewardedVideoInternal(
        showWhenReady: Boolean,
        onRewardGranted: (() -> Unit)?
    ) {
        if (!consentGate.canRequestAds()) {
            autoShowWhenLoaded = false
            pendingRewardCallback = null
            markConsentUnavailable(consentGate.lastConsentError)
            return
        }
        if (isShowing.get()) return

        if (showWhenReady) {
            autoShowWhenLoaded = true
            if (onRewardGranted != null) {
                pendingRewardCallback = onRewardGranted
            }
        }

        discardIfExpired()
        val existingAd = loadedRewardedAd
        if (existingAd != null) {
            _adState.value = RewardedAdState.AdAvailable
            if (autoShowWhenLoaded) {
                val callback = pendingRewardCallback
                autoShowWhenLoaded = false
                pendingRewardCallback = null
                showLoadedAdInternal(existingAd, resolveUsableActivity(null), callback)
            }
            return
        }

        if (!isLoading.compareAndSet(false, true)) {
            _adState.value = RewardedAdState.Loading
            return
        }

        val myGen = loadGeneration.incrementAndGet()
        loadedRewardedAd = null
        loadedAtEpochMs = 0L
        _adState.value = RewardedAdState.Loading

        runCatching {
            adLoader.load(
                adUnitId = adUnitId,
                onLoaded = { handle ->
                    scope.launch {
                        if (myGen != loadGeneration.get()) return@launch
                        isLoading.set(false)
                        loadedRewardedAd = handle
                        loadedAtEpochMs = clockMs()
                        _adState.value = RewardedAdState.AdAvailable

                        if (autoShowWhenLoaded && !isShowing.get()) {
                            val callback = pendingRewardCallback
                            autoShowWhenLoaded = false
                            pendingRewardCallback = null
                            showLoadedAdInternal(handle, resolveUsableActivity(null), callback)
                        }
                    }
                },
                onFailed = { error ->
                    scope.launch {
                        if (myGen != loadGeneration.get()) return@launch
                        val detailed = error.formatForDisplay("Ad load failed")
                        val isNoFill = (error.code == ERROR_CODE_NO_FILL)
                        val logMessage =
                            "Rewarded ad failed to load: unitId=$adUnitId code=${error.code} " +
                                "domain=${error.domain} message=${error.message} responseInfo=${error.responseInfo}"
                        if (isNoFill) {
                            Log.w(TAG, logMessage)
                        } else {
                            Log.e(TAG, logMessage)
                        }
                        isLoading.set(false)
                        loadedRewardedAd = null
                        loadedAtEpochMs = 0L
                        autoShowWhenLoaded = false
                        pendingRewardCallback = null
                        _adState.value = RewardedAdState.Failed(
                            message = detailed,
                            isNoFill = isNoFill
                        )
                    }
                }
            )
        }.onFailure { err ->
            val detailed = "Unexpected ad load error [${err.javaClass.simpleName}]: ${err.message ?: "unknown error"}"
            Log.e(TAG, detailed, err)
            isLoading.set(false)
            loadedRewardedAd = null
            loadedAtEpochMs = 0L
            autoShowWhenLoaded = false
            pendingRewardCallback = null
            _adState.value = RewardedAdState.Failed(message = detailed)
        }
    }

    private fun showLoadedAdInternal(
        ad: RewardedAdHandle,
        activity: Activity?,
        onRewardGranted: (() -> Unit)?
    ) {
        if (isAdExpired()) {
            loadedRewardedAd = null
            loadedAtEpochMs = 0L
            loadRewardedVideoInternal(showWhenReady = true, onRewardGranted = onRewardGranted)
            return
        }

        if (activity == null || activity.isFinishing || activity.isDestroyed) {
            autoShowWhenLoaded = false
            pendingRewardCallback = null
            Log.e(TAG, MISSING_ACTIVITY_MESSAGE)
            _adState.value = RewardedAdState.NotAvailable(MISSING_ACTIVITY_MESSAGE)
            return
        }

        if (!isShowing.compareAndSet(false, true)) return

        val showSessionId = sessionIdProvider()
        val rewardEarnedForSession = AtomicBoolean(false)
        autoShowWhenLoaded = false
        pendingRewardCallback = null

        _adState.value = RewardedAdState.Showing

        val callbacks = object : RewardedAdShowCallbacks {
            override fun onAdShowed() {
                scope.launch {
                    _adState.value = RewardedAdState.Showing
                }
            }

            override fun onAdImpression() {
                // Impressions never grant rewards.
            }

            override fun onAdClicked() {
                // Clicks never grant rewards.
            }

            override fun onUserEarnedReward() {
                // Reward is granted strictly and exclusively inside OnUserEarnedRewardListener.
                if (rewardEarnedForSession.compareAndSet(false, true)) {
                    pendingGrantJob = scope.launch {
                        when (val outcome = rewardedDownloadManager.grantRewardForCompletedVideo(showSessionId)) {
                            is GrantOutcome.Granted -> {
                                _adState.value = RewardedAdState.RewardEarned(
                                    creditsAvailable = outcome.creditsAvailable,
                                    grantedAtEpochMs = clockMs()
                                )
                                onRewardGranted?.invoke()
                            }
                            is GrantOutcome.DuplicateIgnored -> {
                                Log.w(TAG, "Duplicate reward callback ignored")
                            }
                            GrantOutcome.Rejected -> {
                                Log.w(TAG, "Reward callback rejected")
                            }
                        }
                    }
                }
            }

            override fun onAdDismissed() {
                scope.launch {
                    isShowing.set(false)
                    loadedRewardedAd = null
                    loadedAtEpochMs = 0L
                    pendingGrantJob?.join()
                    pendingGrantJob = null

                    if (!rewardEarnedForSession.get()) {
                        _adState.value = RewardedAdState.NotAvailable(CLOSED_EARLY_MESSAGE)
                    } else if (_adState.value !is RewardedAdState.RewardEarned) {
                        val credits = rewardedDownloadManager.getAvailableCredits()
                        _adState.value = RewardedAdState.RewardEarned(
                            creditsAvailable = credits,
                            grantedAtEpochMs = clockMs()
                        )
                    }

                    // Preload the next rewarded video quietly in the background without clobbering
                    // the immediate post-watch feedback state.
                    if (consentGate.canRequestAds() && !isLoading.get() && !hasValidLoadedAd()) {
                        preloadNextQuietly()
                    }
                }
            }

            override fun onAdFailedToShow(errorMessage: String) {
                scope.launch {
                    val detailed = errorMessage.ifBlank { "Ad failed to display full-screen content." }
                    Log.e(TAG, "Rewarded ad failed to show: $detailed")
                    isShowing.set(false)
                    loadedRewardedAd = null
                    loadedAtEpochMs = 0L
                    _adState.value = RewardedAdState.Failed(message = detailed)
                    if (consentGate.canRequestAds() && !isLoading.get()) {
                        preloadNextQuietly()
                    }
                }
            }
        }

        runCatching {
            ad.show(activity, callbacks)
        }.onFailure { err ->
            val detailed = "Failed to present rewarded ad [${err.javaClass.simpleName}]: ${err.message ?: "unknown error"}"
            Log.e(TAG, detailed, err)
            isShowing.set(false)
            loadedRewardedAd = null
            loadedAtEpochMs = 0L
            _adState.value = RewardedAdState.Failed(message = detailed)
        }
    }

    private fun preloadNextQuietly() {
        if (!consentGate.canRequestAds() || isShowing.get() || !isLoading.compareAndSet(false, true)) {
            return
        }
        val myGen = loadGeneration.incrementAndGet()
        runCatching {
            adLoader.load(
                adUnitId = adUnitId,
                onLoaded = { handle ->
                    scope.launch {
                        if (myGen != loadGeneration.get()) return@launch
                        isLoading.set(false)
                        loadedRewardedAd = handle
                        loadedAtEpochMs = clockMs()
                        if (_adState.value !is RewardedAdState.RewardEarned) {
                            _adState.value = RewardedAdState.AdAvailable
                        }
                    }
                },
                onFailed = { error ->
                    scope.launch {
                        if (myGen != loadGeneration.get()) return@launch
                        val logMessage =
                            "Background rewarded ad preload failed: unitId=$adUnitId code=${error.code} " +
                                "domain=${error.domain} message=${error.message} responseInfo=${error.responseInfo}"
                        if (error.code == ERROR_CODE_NO_FILL) {
                            Log.w(TAG, logMessage)
                        } else {
                            Log.e(TAG, logMessage)
                        }
                        isLoading.set(false)
                        loadedRewardedAd = null
                        loadedAtEpochMs = 0L
                    }
                }
            )
        }.onFailure { err ->
            Log.w(TAG, "Background rewarded ad preload threw error", err)
            isLoading.set(false)
        }
    }

    private fun hasValidLoadedAd(): Boolean = loadedRewardedAd != null && !isAdExpired()

    private fun isAdExpired(): Boolean {
        if (loadedRewardedAd == null) return false
        return clockMs() - loadedAtEpochMs >= AD_EXPIRATION_MS
    }

    private fun discardIfExpired() {
        if (isAdExpired()) {
            loadedRewardedAd = null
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
        private const val TAG = "AdMobRewardedManager"
        private const val ERROR_CODE_NO_FILL = 3

        /** Google's official sample test App ID (used automatically in debug builds). */
        const val ADMOB_TEST_APP_ID = AdMobConfig.TEST_APP_ID

        /** Google's official sample test Rewarded Video Ad Unit ID (used automatically in debug builds). */
        const val ADMOB_TEST_REWARDED_AD_UNIT_ID = AdMobConfig.TEST_REWARDED_AD_UNIT_ID

        const val UNAVAILABLE_MESSAGE = "Video ad unavailable right now. Please try again later."
        const val CONSENT_BLOCKED_MESSAGE = "Ad consent is required before ads can load."
        const val MISSING_ACTIVITY_MESSAGE = "Cannot show rewarded ad: no active screen is available."
        const val CLOSED_EARLY_MESSAGE = "Ad closed before completion. Watch the full video to earn 1 download."

        /** Discard cached rewarded ads after 55 minutes (safely before AdMob's 1-hour expiry). */
        const val AD_EXPIRATION_MS = 55L * 60L * 1000L

        fun getInstance(
            context: Context,
            settingsDataStore: SettingsDataStore = SettingsDataStore(context.applicationContext)
        ): AdMobRewardedManager = AdMobCoordinator.getInstance(context, settingsDataStore).rewardedManager
    }
}
