package com.example

import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.example.ads.AdMobCoordinator
import com.example.data.local.SettingsDataStore
import com.example.data.local.VishifyCacheConfig
import com.example.notifications.VishifyPushManager
import com.example.ui.VishifyApp
import com.example.ui.theme.VishifyTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )
        VishifyCacheConfig.installGlobalImageLoader(this)
        AdMobCoordinator.getInstance(applicationContext).gatherConsentAndPrepareAds(this)
        lifecycleScope.launch(Dispatchers.IO) {
            VishifyPushManager.ensureChannel(applicationContext)
        }
        val isFreshTaskLaunch = savedInstanceState == null
        setContent {
            val darkModeFlow = remember {
                SettingsDataStore(applicationContext).settingsFlow
                    .map { it.darkModeEnabled }
                    .distinctUntilChanged()
            }
            val darkModeEnabled by darkModeFlow.collectAsStateWithLifecycle(initialValue = true)
            var appliedDarkBars by remember { mutableStateOf(true) }

            LaunchedEffect(darkModeEnabled) {
                if (darkModeEnabled != appliedDarkBars) {
                    appliedDarkBars = darkModeEnabled
                    val controller = WindowCompat.getInsetsController(window, window.decorView)
                    controller.isAppearanceLightStatusBars = !darkModeEnabled
                    controller.isAppearanceLightNavigationBars = !darkModeEnabled
                }
            }

            VishifyTheme(darkTheme = darkModeEnabled) {
                VishifyApp(isFreshTaskLaunch = isFreshTaskLaunch)
            }
        }
    }
}

