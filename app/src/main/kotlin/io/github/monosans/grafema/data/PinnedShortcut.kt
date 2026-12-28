package io.github.monosans.grafema.data

import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.content.pm.LauncherApps.ShortcutQuery
import android.content.pm.ShortcutInfo
import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.Looper
import android.os.UserHandle
import android.os.UserManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge

/** A web page, a chat or anything else an app has put on the home screen. */
class PinnedShortcut(val info: ShortcutInfo, userSerial: Long) : Installed {
    override val key = "shortcut:${info.`package`}/${info.id}#$userSerial"
    override val label = info.shortLabel?.toString().orEmpty().trim()
    override val user: UserHandle get() = info.userHandle
    override val iconKey = key + info.lastChangedTimestamp
}

/**
 * The shortcuts pinned to this home screen, sent again after every change and every [refresh].
 *
 * The system keeps them, not the app, and shows them only to the default home screen.
 */
fun pinnedShortcuts(context: Context, refresh: Flow<Unit>): Flow<List<PinnedShortcut>> {
    val launcherApps = context.getSystemService(LauncherApps::class.java)
    val userManager = context.getSystemService(UserManager::class.java)
    val changes =
        callbackFlow {
            val callback =
                object : PackageCallback({ trySend(Unit) }) {
                    override fun onShortcutsChanged(
                        packageName: String,
                        shortcuts: List<ShortcutInfo>,
                        user: UserHandle
                    ) = onChange()
                }
            launcherApps.registerCallback(callback, Handler(Looper.getMainLooper()))
            // A locked or paused profile keeps its shortcuts to itself.
            val receiver =
                context.receive(
                    Intent.ACTION_MANAGED_PROFILE_AVAILABLE,
                    Intent.ACTION_MANAGED_PROFILE_UNLOCKED
                ) { trySend(Unit) }
            trySend(Unit)
            awaitClose {
                context.unregisterReceiver(receiver)
                launcherApps.unregisterCallback(callback)
            }
        }
    return merge(changes, refresh)
        .conflate()
        .map {
            launcherApps.openProfiles.flatMap { user ->
                val serial = userManager.getSerialNumberForUser(user)
                launcherApps.pinnedShortcuts(user).map { PinnedShortcut(it, serial) }
            }
        }.distinctUntilChangedBy { shortcuts -> shortcuts.map { it.iconKey to it.label } }
        .flowOn(Dispatchers.IO)
}

/** Null for a shortcut without an icon and once the system doesn't show shortcuts to this app. */
fun LauncherApps.iconOf(shortcut: ShortcutInfo, density: Int): Drawable? = try {
    getShortcutIconDrawable(shortcut, density)
} catch (_: IllegalStateException) {
    // The profile is locked or paused.
    null
} catch (_: SecurityException) {
    // Another app is the default home screen now.
    null
}

/** Takes [shortcut] off this home screen. */
fun Context.unpin(shortcut: PinnedShortcut) {
    val launcherApps = getSystemService(LauncherApps::class.java)
    val info = shortcut.info
    val others =
        launcherApps.pinnedShortcuts(info.userHandle, info.`package`).map { it.id } - info.id
    launcherApps.pinShortcuts(info.`package`, others, info.userHandle)
}

private fun LauncherApps.pinnedShortcuts(
    user: UserHandle,
    packageName: String? = null
): List<ShortcutInfo> {
    if (!hasShortcutHostPermission()) return emptyList()
    val query =
        ShortcutQuery().setPackage(packageName).setQueryFlags(ShortcutQuery.FLAG_MATCH_PINNED)
    // A locked or paused profile has no shortcuts to give.
    return try {
        getShortcuts(query, user).orEmpty()
    } catch (_: IllegalStateException) {
        emptyList()
    } catch (_: SecurityException) {
        // Another home screen has just become the default one.
        emptyList()
    }
}
