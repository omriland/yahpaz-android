package com.yahpz.responder

import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.view.WindowCompat

class MainActivity : ComponentActivity() {
    private val app: AppModel by viewModels()
    private val playUpdate by lazy { PlayFlexibleUpdate(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Our opening screen starts as an exact copy, so the system's fade would only make the emblem blink.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) splashScreen.setOnExitAnimationListener { it.remove() }
        AppearancePrefs.load(this)
        val modelIsFresh = !app.hasBootstrapped
        app.bootstrap(
            installedFromPlay = PlayInstallSource.installedFromPlay(this),
            skippedOptionalVersionCode = OptionalUpdatePrefs.skippedLatestVersionCode(this),
            savedNavigation = savedInstanceState?.getBundle(NAVIGATION_STATE_KEY)?.toStringMap(),
        )
        if (savedInstanceState == null || modelIsFresh) intent?.dataString?.let(app::applyIncomingUrl)
        setContent {
            val ui by app.state.collectAsState()
            val night = appearanceIsNight()
            // Blue fills the top of the main screens, the sign-in and the update, whatever the hour.
            val navyTop = ui.booting || ui.forceUpdate != null || (!ui.isSignedIn && !ui.sessionOffline) || ui.showsBlueHead(currentAdaptiveLayout().listDetail)
            SideEffect { showSystemBarIcons(lightOnTop = night || navyTop, lightAtBottom = night || ui.booting || ui.forceUpdate != null) }
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                YahpazTheme(night) {
                    RootScreen(
                        app = app,
                        ui = ui,
                        onPlayUpdate = {
                            playUpdate.startImmediateUpdate { PlayInstallSource.openPlayStore(this) }
                        },
                    )
                }
            }
        }
    }

    private fun showSystemBarIcons(lightOnTop: Boolean, lightAtBottom: Boolean) {
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = !lightOnTop
            isAppearanceLightNavigationBars = !lightAtBottom
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        if (app.state.value.isSignedIn) {
            outState.putBundle(NAVIGATION_STATE_KEY, app.navigationMap().toBundle())
        }
    }

    override fun onStart() {
        super.onStart()
        app.onForeground()
        if (app.state.value.forceUpdate != null) {
            playUpdate.startImmediateUpdate { PlayInstallSource.openPlayStore(this) }
        } else {
            playUpdate.startIfAvailable()
        }
    }

    override fun onResume() {
        super.onResume()
        playUpdate.resumeIfInProgress()
    }

    override fun onStop() {
        playUpdate.stop()
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.dataString?.let(app::applyIncomingUrl)
    }
}

private const val NAVIGATION_STATE_KEY = "navigation_snapshot"

private fun Map<String, String>.toBundle(): Bundle =
    Bundle().also { bundle -> forEach { (key, value) -> bundle.putString(key, value) } }

private fun Bundle.toStringMap(): Map<String, String> =
    keySet().mapNotNull { key -> getString(key)?.let { key to it } }.toMap()
