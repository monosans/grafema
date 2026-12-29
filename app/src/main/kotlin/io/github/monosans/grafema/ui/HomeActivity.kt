package io.github.monosans.grafema.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.monosans.grafema.GrafemaApplication

class HomeActivity : ComponentActivity() {
    private val state = HomeState()
    private val launcher by lazy { (application as GrafemaApplication).launcher }

    /** Whether another app has been in front until now. */
    private var isReturning = false

    /** The phone wakes up with the home screen, whatever was open there. */
    private val screenOff =
        object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                state.startOver(animated = false)
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.isNavigationBarContrastEnforced = false
        registerReceiver(screenOff, IntentFilter(Intent.ACTION_SCREEN_OFF))
        if (savedInstanceState == null) launcher.cleanUpWidgets()
        setContent {
            val catalog = launcher.catalog.collectAsStateWithLifecycle().value ?: return@setContent
            GrafemaTheme(catalog.preferences) {
                TurnWithDevice(turnsHome(catalog.preferences))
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
        launcher.gestures.leaveHome = { moveTaskToBack(true) }
    }

    override fun onPause() {
        super.onPause()
        launcher.gestures.leaveHome = null
    }

    override fun onStop() {
        super.onStop()
        isReturning = true
        launcher.widgets.stopListening()
    }

    override fun onDestroy() {
        super.onDestroy()
        unregisterReceiver(screenOff)
    }

    /** The home button or gesture. Going back from an app only starts the activity again. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        state.startOver(animated = !isReturning)
    }
}

@Composable
private fun ComponentActivity.TurnWithDevice(enabled: Boolean) {
    SideEffect {
        requestedOrientation =
            if (enabled) {
                ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            } else {
                ActivityInfo.SCREEN_ORIENTATION_NOSENSOR
            }
    }
}
