package com.example

import android.app.Activity
import android.app.Application
import android.os.Bundle
import com.example.ads.AdMobCoordinator

class VishifyApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        val adCoordinator = AdMobCoordinator.getInstance(this)
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
                adCoordinator.setCurrentActivity(activity)
            }

            override fun onActivityStarted(activity: Activity) {
                adCoordinator.setCurrentActivity(activity)
            }

            override fun onActivityResumed(activity: Activity) {
                adCoordinator.setCurrentActivity(activity)
            }

            override fun onActivityPaused(activity: Activity) {
                // Keep WeakReference until destroyed or another Activity resumes.
            }

            override fun onActivityStopped(activity: Activity) = Unit

            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit

            override fun onActivityDestroyed(activity: Activity) {
                adCoordinator.clearCurrentActivity(activity)
            }
        })

        // Initializes MobileAds once at startup only when privacy consent already permits ads.
        adCoordinator.initializeIfPermitted()
    }
}
