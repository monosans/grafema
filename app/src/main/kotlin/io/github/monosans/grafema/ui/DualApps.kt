package io.github.monosans.grafema.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherActivityInfo
import android.os.Build
import android.os.Process

/** Its Redmi and POCO phones name the same manufacturer. */
val isXiaomi get() = Build.MANUFACTURER.equals("Xiaomi", ignoreCase = true)

/**
 * Opens an app that has a second copy, made with Xiaomi's "Dual apps". Returns false if the app has
 * no copy or can't be opened this way.
 *
 * The copies live in a profile of their own, yet the system asks which one to open even when it is
 * told the profile. It doesn't ask when the intent says that the user has already chosen.
 */
fun Context.openCopy(info: LauncherActivityInfo): Boolean {
    if (!isXiaomi) return false
    val copies = launcherApps.profiles.find { it.hashCode() == COPIES_USER } ?: return false
    // The app may also be in a work profile, which the system doesn't ask about.
    if (info.user != copies && info.user != Process.myUserHandle()) return false
    val component = info.componentName
    return try {
        if (!launcherApps.isPackageEnabled(component.packageName, copies)) return false
        startActivity(
            Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LAUNCHER)
                .setComponent(component)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .addFlags(Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
                .putExtra(EXTRA_IS_CHOSEN, true)
                // The hash code of a user is its number, which has no public name.
                .putExtra(EXTRA_CHOSEN_USER, info.user.hashCode())
        )
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        false
    }
}

private const val COPIES_USER = 999
private const val EXTRA_IS_CHOSEN = "android.intent.extra.xspace_userid_selected"
private const val EXTRA_CHOSEN_USER = "android.intent.extra.xspace_cached_uid"
