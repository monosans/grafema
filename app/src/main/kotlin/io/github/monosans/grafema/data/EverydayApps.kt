package io.github.monosans.grafema.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Process
import android.provider.MediaStore
import androidx.core.net.toUri

/**
 * The apps for calls, messages, web pages and photos, so that the home screen isn't empty on the
 * first day. Those without a default are left out.
 */
fun Context.everydayApps(apps: List<App>): List<App> {
    val own =
        apps.mapNotNull { app ->
            (app.installed as? InstalledApp)
                ?.takeIf { it.user == Process.myUserHandle() }
                ?.let { it.info.componentName to app }
        }
    val intents =
        listOf(
            Intent(Intent.ACTION_DIAL),
            Intent(Intent.ACTION_SENDTO, "smsto:".toUri()),
            Intent(Intent.ACTION_VIEW, "https://example.com".toUri()),
            Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
        )
    return intents
        .mapNotNull { intent ->
            val activity =
                packageManager
                    .resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
                    ?.activityInfo ?: return@mapNotNull null
            val candidates = own.filter { it.first.packageName == activity.packageName }
            // On some phones calls and contacts are two icons of one app.
            (candidates.find { it.first.className == activity.name } ?: candidates.firstOrNull())
                ?.second
        }.distinct()
}
