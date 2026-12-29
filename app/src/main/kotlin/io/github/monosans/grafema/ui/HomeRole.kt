package io.github.monosans.grafema.ui

import android.app.Activity
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResult
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.monosans.grafema.gestures.canHaveGestures
import java.util.Locale

/** Whether this is the default home screen, and the way to become one. */
@Stable
class HomeRole(
    private val context: Context,
    private val launcher: ManagedActivityResultLauncher<Intent, ActivityResult>
) {
    private val roles = context.getSystemService(RoleManager::class.java)

    var isHeld by mutableStateOf(roles.isRoleHeld(RoleManager.ROLE_HOME))
        private set

    private var askedAt = 0L

    fun request() = context.tryOpen {
        askedAt = SystemClock.elapsedRealtime()
        launcher.launch(roles.createRequestRoleIntent(RoleManager.ROLE_HOME))
    }

    /** After "Don't ask again" the system refuses on its own, faster than anyone could. */
    fun onRefused() {
        if (SystemClock.elapsedRealtime() - askedAt < INSTANT) {
            context.tryStart(Intent(Settings.ACTION_HOME_SETTINGS))
        }
    }

    fun refresh() {
        isHeld = roles.isRoleHeld(RoleManager.ROLE_HOME)
    }

    private companion object {
        /** In milliseconds. */
        const val INSTANT = 500
    }
}

@Composable
fun rememberHomeRole(): HomeRole {
    val context = LocalContext.current
    var onRefused by remember { mutableStateOf({}) }
    val launcher =
        rememberLauncherForActivityResult(StartActivityForResult()) {
            if (it.resultCode != Activity.RESULT_OK) onRefused()
        }
    val role =
        remember(context, launcher) {
            HomeRole(context, launcher).also { onRefused = it::onRefused }
        }
    // The user may also change it in the system settings.
    LifecycleResumeEffect(role) {
        role.refresh()
        onPauseOrDispose {}
    }
    return role
}

val Context.isDefaultHome: Boolean
    get() = getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_HOME)

/** Opens the home screen of this app, whichever one is the default. */
fun Context.openHome() {
    val intent =
        if (isDefaultHome) {
            // Any other intent would open it a second time, as an ordinary app.
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        } else {
            Intent(this, HomeActivity::class.java)
        }
    startActivity(intent)
}

/**
 * Whether the system replaces gestures with buttons when another home screen is chosen and this one
 * has gestures to offer instead.
 */
val losesGestures get() = isXiaomi && canHaveGestures

/** Whether the system's own gestures show another home screen only after a second or two. */
val delaysHome get() = Build.MANUFACTURER.lowercase(Locale.ROOT) in
    setOf("oneplus", "oppo", "realme")
