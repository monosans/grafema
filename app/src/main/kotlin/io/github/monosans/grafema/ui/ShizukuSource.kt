package io.github.monosans.grafema.ui

import android.content.Context
import android.os.Build
import io.github.monosans.grafema.R
import io.github.monosans.grafema.gestures.shizukuPackage

/**
 * Where to get Shizuku.
 *
 * @property text What the user does there.
 */
enum class ShizukuSource(val text: Int, val page: String) {
    /** The original. The Play app opens this link itself. */
    PLAY(
        R.string.shizuku_install_play,
        "https://play.google.com/store/apps/details?id=moe.shizuku.privileged.api"
    ),

    /** A fork that is kept up to date. The original stumbles over Android 17. */
    NEXT(
        R.string.shizuku_install_fork,
        "https://github.com/rushiranpise/Shizuku-Next/releases/latest/download/shizuku-next.apk"
    )
}

/** Those who have Grafema from a store are better off in a store with Shizuku, too. */
val Context.shizukuSource: ShizukuSource
    get() {
        val hasPlay = packageManager.getLaunchIntentForPackage("com.android.vending") != null
        val isOld = Build.VERSION.SDK_INT < Build.VERSION_CODES.CINNAMON_BUN
        return if (isOld && hasPlay && store != null) ShizukuSource.PLAY else ShizukuSource.NEXT
    }

/** Whether the Shizuku that is installed is [ShizukuSource.NEXT], or null without any. */
val Context.isShizukuNext: Boolean?
    get() =
        shizukuPackage?.let {
            packageManager.getPackageInfo(it, 0).versionName?.endsWith("-next") == true
        }
