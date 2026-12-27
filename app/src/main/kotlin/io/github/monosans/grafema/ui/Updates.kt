package io.github.monosans.grafema.ui

import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.net.toUri
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.milliseconds

const val SOURCE_CODE = "https://github.com/monosans/grafema"

/** When this version was installed. */
val Context.installedAt: Long
    get() = packageManager.getPackageInfo(packageName, 0).lastUpdateTime

/** Long enough for a newer version to be likely. Without the internet it's only a guess. */
val Context.isLikelyOutdated: Boolean
    get() = (System.currentTimeMillis() - installedAt).milliseconds > 90.days

/** Opens Grafema in the store it came from, or its latest release if it came from a file. */
fun Context.openUpdates() {
    when (val store = store) {
        null -> openPage(LATEST_RELEASE)
        RUSTORE -> openPage(RUSTORE_PAGE + packageName)
        else -> tryStart(pageIn(store))
    }
}

/** The store Grafema came from. A file is installed by an app of the system, which is none. */
val Context.store: String?
    get() =
        installer?.takeIf {
            it == RUSTORE || packageManager.resolveActivity(pageIn(it), 0) != null
        }

private fun Context.pageIn(store: String): Intent =
    Intent(Intent.ACTION_VIEW, "market://details?id=$packageName".toUri()).setPackage(store)

private val Context.installer: String?
    get() =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            packageManager.getInstallSourceInfo(packageName).installingPackageName
        } else {
            @Suppress("DEPRECATION")
            packageManager.getInstallerPackageName(packageName)
        }

private const val LATEST_RELEASE = "$SOURCE_CODE/releases/latest"
private const val RUSTORE = "ru.vk.store"
private const val RUSTORE_PAGE = "https://www.rustore.ru/catalog/app/"
