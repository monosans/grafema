package io.github.monosans.grafema.ui

import android.content.Intent
import android.content.pm.ActivityInfo
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalConfiguration
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.monosans.grafema.GrafemaApplication
import io.github.monosans.grafema.data.isTablet

class HomeActivity : ComponentActivity() {
    private val state = HomeState()
    private val launcher by lazy { (application as GrafemaApplication).launcher }

    /** Whether another app has been in front until now. */
    private var isReturning = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.isNavigationBarContrastEnforced = false
        if (savedInstanceState == null) launcher.cleanUpWidgets()
        setContent {
            val catalog = launcher.catalog.collectAsStateWithLifecycle().value ?: return@setContent
            GrafemaTheme(catalog.preferences) {
                RotateWithPhone(catalog.preferences.rotate)
                HomeScreen(catalog, launcher, state)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        launcher.forgetGoneWidgets()
        launcher.onHomeShown()
        launcher.widgets.startListening()
    }

    override fun onResume() {
        super.onResume()
        isReturning = false
    }

    override fun onStop() {
        super.onStop()
        isReturning = true
        launcher.widgets.stopListening()
    }

    /** The home button or gesture. Going back from an app only starts the activity again. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        state.goHome(animated = !isReturning)
        if (!isReturning) state.homePresses++
    }
}

/** Phones hold their home screen still unless told otherwise, tablets always turn it. */
@Composable
private fun ComponentActivity.RotateWithPhone(enabled: Boolean) {
    val isTablet = LocalConfiguration.current.isTablet
    SideEffect {
        requestedOrientation =
            if (enabled || isTablet) {
                ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            } else {
                ActivityInfo.SCREEN_ORIENTATION_NOSENSOR
            }
    }
}
