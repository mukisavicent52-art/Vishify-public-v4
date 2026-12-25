package com.example.ads

import android.app.Activity
import android.content.Context
import android.util.Log
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.FormError
import com.google.android.ump.UserMessagingPlatform
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Abstraction for ad-request consent gating so rewarded/interstitial ad logic can be unit tested
 * on the JVM without requiring Android UMP runtime classes.
 */
interface AdConsentGate {
    val lastConsentError: String?
        get() = null

    fun canRequestAds(): Boolean
    fun gatherConsent(activity: Activity, onComplete: (Boolean) -> Unit)
}

/**
 * Google User Messaging Platform (UMP) consent manager for AdMob.
 *
 * Ensures:
 * - Overlapping gatherConsent() callers wait for the active request instead of receiving a
 *   premature false result.
 * - Detailed error code and message are logged and exposed via [lastConsentError] so errors are
 *   never hidden behind a generic message.
 */
class GoogleMobileAdsConsentManager private constructor(
    context: Context
) : AdConsentGate {

    private val consentInformation: ConsentInformation =
        UserMessagingPlatform.getConsentInformation(context.applicationContext)

    private val isGathering = AtomicBoolean(false)
    private val pendingCallbacks = ArrayList<(Boolean) -> Unit>()
    private val lock = Any()

    @Volatile
    override var lastConsentError: String? = null
        private set

    override fun canRequestAds(): Boolean = runCatching {
        consentInformation.canRequestAds()
    }.getOrDefault(false)

    val isPrivacyOptionsRequired: Boolean
        get() = runCatching {
            consentInformation.privacyOptionsRequirementStatus ==
                ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED
        }.getOrDefault(false)

    override fun gatherConsent(activity: Activity, onComplete: (Boolean) -> Unit) {
        if (activity.isFinishing || activity.isDestroyed) {
            val message = "UMP consent skipped: host Activity is finishing or destroyed."
            lastConsentError = message
            Log.w(TAG, message)
            onComplete(canRequestAds())
            return
        }

        synchronized(lock) {
            pendingCallbacks.add(onComplete)
        }
        if (!isGathering.compareAndSet(false, true)) {
            Log.d(TAG, "UMP consent gathering already in progress; queued caller.")
            return
        }

        val params = ConsentRequestParameters.Builder().build()
        Log.d(TAG, "Starting UMP requestConsentInfoUpdate (canRequestAds=${canRequestAds()})")

        runCatching {
            consentInformation.requestConsentInfoUpdate(
                activity,
                params,
                {
                    if (activity.isFinishing || activity.isDestroyed) {
                        val message = "UMP form skipped: host Activity closed during consent check."
                        lastConsentError = message
                        Log.w(TAG, message)
                        finishGathering(canRequestAds())
                        return@requestConsentInfoUpdate
                    }
                    UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) { formError: FormError? ->
                        if (formError != null) {
                            val detail = "UMP consent form error [code=${formError.errorCode}]: ${formError.message}"
                            lastConsentError = detail
                            Log.e(TAG, detail)
                        } else {
                            lastConsentError = null
                            Log.d(TAG, "UMP consent form check finished cleanly (canRequestAds=${canRequestAds()})")
                        }
                        finishGathering(canRequestAds())
                    }
                },
                { requestError: FormError ->
                    val detail = "UMP consent update failed [code=${requestError.errorCode}]: ${requestError.message}"
                    lastConsentError = detail
                    Log.e(TAG, detail)
                    finishGathering(canRequestAds())
                }
            )
        }.onFailure { err ->
            val detail = "UMP consent flow threw ${err.javaClass.simpleName}: ${err.message ?: "unknown error"}"
            lastConsentError = detail
            Log.e(TAG, detail, err)
            finishGathering(canRequestAds())
        }
    }

    private fun finishGathering(canRequestAds: Boolean) {
        val callbacksToRun: List<(Boolean) -> Unit>
        synchronized(lock) {
            isGathering.set(false)
            callbacksToRun = pendingCallbacks.toList()
            pendingCallbacks.clear()
        }
        Log.d(TAG, "UMP consent gathering complete: canRequestAds=$canRequestAds lastError=${lastConsentError ?: "none"}")
        callbacksToRun.forEach { it(canRequestAds) }
    }

    fun showPrivacyOptionsForm(activity: Activity, onDismissed: (FormError?) -> Unit = {}) {
        if (activity.isFinishing || activity.isDestroyed) {
            onDismissed(null)
            return
        }
        UserMessagingPlatform.showPrivacyOptionsForm(activity) { formError ->
            if (formError != null) {
                Log.e(TAG, "UMP privacy options form error [code=${formError.errorCode}]: ${formError.message}")
            }
            onDismissed(formError)
        }
    }

    companion object {
        private const val TAG = "AdConsentManager"

        @Volatile
        private var instance: GoogleMobileAdsConsentManager? = null

        fun getInstance(context: Context): GoogleMobileAdsConsentManager {
            return instance ?: synchronized(this) {
                instance ?: GoogleMobileAdsConsentManager(context.applicationContext)
                    .also { instance = it }
            }
        }
    }
}
