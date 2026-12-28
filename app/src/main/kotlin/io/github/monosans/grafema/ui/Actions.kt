package io.github.monosans.grafema.ui

import android.app.WallpaperColors
import android.app.WallpaperManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherApps
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.AlarmClock
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.core.net.toUri
import io.github.monosans.grafema.BuildConfig
import io.github.monosans.grafema.R
import io.github.monosans.grafema.data.App
import io.github.monosans.grafema.data.AppFolder
import io.github.monosans.grafema.data.InstalledApp
import io.github.monosans.grafema.data.PinnedShortcut

val Context.launcherApps: LauncherApps get() = getSystemService(LauncherApps::class.java)

fun Context.open(app: App) = tryOpen {
    when (val installed = app.installed) {
        is InstalledApp ->
            // From here its own icon opens the settings, even while another launcher is the default.
            if (installed.info.componentName.packageName == packageName) {
                startActivity(SettingsActivity.intent(this, SettingsPage.MAIN))
            } else if (!openCopy(installed.info)) {
                launcherApps.startMainActivity(
                    installed.info.componentName,
                    installed.user,
                    null,
                    null
                )
            }

        is PinnedShortcut -> launcherApps.startShortcut(installed.info, null, null)

        // It opens on the home screen, not in an app.
        is AppFolder -> Unit
    }
}

fun Context.openInfo(app: InstalledApp) = tryOpen {
    val info = app.info
    launcherApps.startAppDetailsActivity(info.componentName, info.user, null, null)
}

/** Whether the user can uninstall it. The settings of the launcher aren't the place to do so. */
fun Context.canUninstall(app: InstalledApp): Boolean = app.info.run {
    applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM == 0 &&
        componentName.packageName != packageName
}

/** The system asks the user first. */
fun Context.uninstall(app: InstalledApp) = tryStart(
    Intent(Intent.ACTION_DELETE, Uri.fromParts("package", app.info.componentName.packageName, null))
        .putExtra(Intent.EXTRA_USER, app.user)
)

fun Context.tryStart(intent: Intent) = tryOpen { startActivity(intent) }

fun Context.wallpaperChooser(): Intent =
    Intent.createChooser(Intent(Intent.ACTION_SET_WALLPAPER), getString(R.string.wallpaper))

/**
 * Android has no public way to open them, but leaves this one to apps with the permission. A phone
 * without it opens nothing: the notifications are still at the top of the screen.
 */
fun Context.openNotifications() {
    val statusBar = getSystemService("statusbar") ?: return
    try {
        statusBar.javaClass.getMethod("expandNotificationsPanel").invoke(statusBar)
    } catch (_: ReflectiveOperationException) {
    }
}

/** The alarm list takes a permission to open, the clock app itself doesn't. */
fun Context.openClock() {
    val clock =
        packageManager
            .queryIntentActivities(Intent(AlarmClock.ACTION_SHOW_ALARMS), 0)
            .firstNotNullOfOrNull {
                packageManager.getLaunchIntentForPackage(it.activityInfo.packageName)
            }
    if (clock == null) showCannotOpen() else tryStart(clock)
}

/**
 * The app may be gone or off limits by the time it is tapped.
 *
 * @return Whether it has opened.
 */
inline fun Context.tryOpen(open: () -> Unit): Boolean {
    try {
        open()
        return true
    } catch (_: ActivityNotFoundException) {
        showCannotOpen()
    } catch (_: IllegalStateException) {
        // The profile is locked or paused.
        showCannotOpen()
    } catch (_: SecurityException) {
        showCannotOpen()
    }
    return false
}

@PublishedApi
internal fun Context.showCannotOpen() {
    Toast.makeText(this, R.string.cannot_open, Toast.LENGTH_SHORT).show()
}

@Composable
fun rememberWallpaperContentColor(): Color = contentColorOn(rememberWallpaperColors())

/** Black on a light wallpaper, white on a dark one. */
fun contentColorOn(wallpaper: WallpaperColors?): Color =
    if (wallpaper?.supportsDarkText() == true) Color.Black else Color.White

/** The colors that stand out in the wallpaper. */
@Composable
fun rememberWallpaperColors(): WallpaperColors? {
    val context = LocalContext.current
    val wallpaper = remember(context) { WallpaperManager.getInstance(context) }
    var colors by remember(wallpaper) {
        mutableStateOf(wallpaper.getWallpaperColors(WallpaperManager.FLAG_SYSTEM))
    }
    DisposableEffect(wallpaper) {
        val listener =
            WallpaperManager.OnColorsChangedListener { changed, which ->
                if (which and WallpaperManager.FLAG_SYSTEM != 0) colors = changed
            }
        wallpaper.addOnColorsChangedListener(listener, Handler(Looper.getMainLooper()))
        onDispose { wallpaper.removeOnColorsChangedListener(listener) }
    }
    return colors
}

private fun WallpaperColors.supportsDarkText(): Boolean =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        colorHints and WallpaperColors.HINT_SUPPORTS_DARK_TEXT != 0
    } else {
        Color(primaryColor.toArgb()).luminance() > 0.6f
    }

/** Keeps white text readable where the wallpaper turns light. */
fun shadowFor(color: Color): Shadow {
    if (color != Color.White) return Shadow.None
    return Shadow(Color.Black.copy(alpha = 0.45f), blurRadius = 10f)
}

fun Context.openPage(url: String) = tryStart(Intent(Intent.ACTION_VIEW, url.toUri()))

/** Lets the user send [text] to a chat, a note or whatever else reaches the computer. */
fun Context.shareText(text: String) {
    val message = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    tryStart(Intent.createChooser(message, null))
}

/**
 * Starts a message to [address], with the versions that help to find a problem at its end.
 *
 * @param report Comes after them.
 * @return Whether there is an app for it.
 */
fun Context.writeEmail(address: String, report: String = ""): Boolean {
    val phone = "Android ${Build.VERSION.RELEASE}, ${Build.MANUFACTURER} ${Build.MODEL}"
    val subject = Uri.encode("Grafema ${BuildConfig.VERSION_NAME}")
    val body = Uri.encode("\n\n$phone\n\n$report".trimEnd())
    val letter = "mailto:$address?subject=$subject&body=$body".toUri()
    return tryStart(Intent(Intent.ACTION_SENDTO, letter))
}
