package io.github.monosans.grafema.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.os.Handler
import android.os.Looper
import android.os.UserHandle
import android.os.UserManager
import io.github.monosans.grafema.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.transform

/** Something the list opens: an app, a shortcut or a folder with them. */
sealed interface Installed {
    /** Identifies it across restarts and backups. */
    val key: String

    /** Its own name. */
    val label: String

    /** The profile it belongs to: that of the user or their work profile. */
    val user: UserHandle

    /** Changes whenever the icon may have changed. */
    val iconKey: Any
}

/** @property isOnly Whether the package has nothing else to open. */
class InstalledApp(
    override val key: String,
    override val label: String,
    val info: LauncherActivityInfo,
    val isOnly: Boolean
) : Installed {
    override val user: UserHandle get() = info.user
    val owner = AppOwner(info.componentName.packageName, info.user)
    override val iconKey = Triple(key, info.applicationInfo.sourceDir, isOnly)
}

class InstalledApps(val apps: List<InstalledApp>, val iconPacks: List<IconPackInfo>)

/** Apps of the user and their profiles, sent again after every change. */
fun installedApps(context: Context): Flow<InstalledApps> {
    val launcherApps = context.getSystemService(LauncherApps::class.java)
    val labels = Labels(context)
    return callbackFlow {
        val callback = PackageCallback { trySend(Unit) }
        launcherApps.registerCallback(callback, Handler(Looper.getMainLooper()))
        val receiver =
            context.receive(
                Intent.ACTION_LOCALE_CHANGED,
                Intent.ACTION_MANAGED_PROFILE_ADDED,
                Intent.ACTION_MANAGED_PROFILE_REMOVED
            ) { trySend(Unit) }
        trySend(Unit)
        awaitClose {
            context.unregisterReceiver(receiver)
            launcherApps.unregisterCallback(callback)
        }
    }.conflate()
        .transform {
            val known = labels.load()
            val apps = launcherApps.openProfiles.flatMap { context.appsOf(it, known) }
            emit(InstalledApps(apps, iconPacks(context)))
            labels.save(apps)
        }
        .flowOn(Dispatchers.IO)
}

/** @param labels The names that are known already, see [Labels]. */
suspend fun Context.appsOf(
    user: UserHandle,
    labels: Map<String, String> = emptyMap()
): List<InstalledApp> = coroutineScope {
    val serial = getSystemService(UserManager::class.java).getSerialNumberForUser(user)
    val activities = getSystemService(LauncherApps::class.java).getActivityList(null, user)
    val counts = activities.groupingBy { it.componentName.packageName }.eachCount()
    activities
        .map { info ->
            // A new label is read from the app's own APK, so the reads run side by side.
            async {
                val key = "${info.componentName.flattenToShortString()}#$serial"
                // The icon of this app opens the settings, and that is what one looks for.
                val isOwn = info.componentName.packageName == packageName
                val label =
                    if (isOwn) {
                        getString(R.string.own_settings)
                    } else {
                        labels[Labels.placeOf(info)] ?: info.label
                    }
                val isOnly = counts[info.componentName.packageName] == 1
                InstalledApp(key, label.toString().trim(), info, isOnly)
            }
        }.awaitAll()
}

/** Calls [onChange] whenever the system sends one of these [actions]. */
internal fun Context.receive(vararg actions: String, onChange: () -> Unit): BroadcastReceiver {
    val receiver =
        object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = onChange()
        }
    registerReceiver(receiver, IntentFilter().apply { actions.forEach(::addAction) })
    return receiver
}

internal open class PackageCallback(val onChange: () -> Unit) : LauncherApps.Callback() {
    override fun onPackageAdded(packageName: String, user: UserHandle) = onChange()

    override fun onPackageChanged(packageName: String, user: UserHandle) = onChange()

    override fun onPackageRemoved(packageName: String, user: UserHandle) = onChange()

    override fun onPackagesAvailable(
        packageNames: Array<out String>,
        user: UserHandle,
        replacing: Boolean
    ) = onChange()

    override fun onPackagesUnavailable(
        packageNames: Array<out String>,
        user: UserHandle,
        replacing: Boolean
    ) = onChange()
}
