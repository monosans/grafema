package io.github.monosans.grafema.gestures

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * What a finger that comes up from the bottom edge opens over the home screen when it lets go. Until
 * then it may still pause for the recent apps.
 */
interface BottomPull {
    /** Whether there is something to open, or else the swipe goes home as everywhere. */
    val isReady: Boolean

    /** The finger is [distance] pixels away from the edge. Returns whether there is still a use for it. */
    fun follow(distance: Float): Boolean

    /** The finger lets go while it moves down at [velocity] pixels per second. */
    fun release(velocity: Float)

    /** Takes everything back to where it was. */
    fun cancel()
}

/** What the home screen and the settings tell the gestures. */
class GestureLink {
    /** The edges with letters while the home screen is in front. */
    val letters = MutableStateFlow(emptySet<Edge>())

    /** Null unless the home screen is in front with nothing over it. */
    var bottomPull: BottomPull? = null

    /** Puts the app that was in front before back there. Null unless the home screen shows. */
    var leaveHome: (() -> Unit)? = null

    /** Outlives the service, which stops for some apps. */
    val recentApps = RecentApps(SystemClock::elapsedRealtime)

    /** Whether the service runs in this process, whatever the system settings say. */
    val isRunning = MutableStateFlow(false)

    /** Asks the service to turn itself off. */
    val stop = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** The same for a while, see [pauseGestures]. */
    val pause = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
}

val canHaveGestures = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R

val Context.gestureService: ComponentName
    get() = ComponentName(this, "io.github.monosans.grafema.gestures.GestureService")

/** Whether the user has begun to turn the gestures on. Before that the system doesn't list them. */
val Context.areGesturesOffered: Boolean
    get() =
        packageManager.getComponentEnabledSetting(gestureService) ==
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED

fun Context.offerGestures(offered: Boolean) {
    val state =
        if (offered) {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        } else {
            PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
        }
    packageManager.setComponentEnabledSetting(gestureService, state, PackageManager.DONT_KILL_APP)
}

/** Where the user turns them on. Settings that know these extras go right to the gestures. */
fun Context.gestureSettings(): Intent {
    val name = gestureService.flattenToString()
    return Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
        .putExtra(HIGHLIGHT, name)
        .putExtra(":settings:show_fragment_args", Bundle().apply { putString(HIGHLIGHT, name) })
}

private const val HIGHLIGHT = ":settings:fragment_args_key"

/** Whether the user has turned the gestures on in the system settings. */
val Context.areGesturesOn: Boolean
    get() = enabledServices.any(::isGestureService)

/** All services of this kind that are on. */
internal val Context.enabledServices: List<String>
    get() =
        Settings.Secure
            .getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            .orEmpty()
            .split(':')
            .filter(String::isNotEmpty)

internal fun Context.isGestureService(name: String): Boolean =
    ComponentName.unflattenFromString(name) == gestureService

/**
 * Whether the system may refuse to turn the gestures on until the user allows it. Android 13 and
 * later do so with apps from a file, Android 15 also with those from stores the phone came without.
 */
val Context.mayBeRestricted: Boolean
    get() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return false
        val source = packageManager.getInstallSourceInfo(packageName)
        return when (source.packageSource) {
            PackageInstaller.PACKAGE_SOURCE_LOCAL_FILE,
            PackageInstaller.PACKAGE_SOURCE_DOWNLOADED_FILE -> true

            else ->
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM &&
                    !isPreinstalled(source.installingPackageName)
        }
    }

private fun Context.isPreinstalled(packageName: String?): Boolean = try {
    val flags = packageManager.getApplicationInfo(packageName.orEmpty(), 0).flags
    flags and ApplicationInfo.FLAG_SYSTEM != 0
} catch (_: PackageManager.NameNotFoundException) {
    false
}
