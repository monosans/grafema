package io.github.monosans.grafema.data

import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.content.pm.LauncherUserInfo
import android.os.Build
import android.os.UserHandle
import android.os.UserManager
import androidx.annotation.ChecksSdkIntAtLeast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.withContext

/** Android has had a private space since 15. */
@get:ChecksSdkIntAtLeast(api = Build.VERSION_CODES.VANILLA_ICE_CREAM)
val hasPrivateSpace get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM

/**
 * The profile for apps that nobody else should see. The system shows it to the default home screen,
 * which has to keep it apart from everything else.
 *
 * @property isSecret Whether nothing may tell about it while it is locked.
 */
data class PrivateSpace(val user: UserHandle, val isLocked: Boolean, val isSecret: Boolean)

/** All profiles but the private space. */
val LauncherApps.openProfiles: List<UserHandle> get() = profiles.filterNot(::isPrivate)

/**
 * The private space, sent again after every change and every [refresh]: null if there is none or this
 * isn't the default home screen.
 */
fun privateSpace(context: Context, refresh: Flow<Unit>): Flow<PrivateSpace?> {
    if (!hasPrivateSpace) return flowOf(null)
    val launcherApps = context.getSystemService(LauncherApps::class.java)
    val userManager = context.getSystemService(UserManager::class.java)
    val changes =
        callbackFlow {
            val receiver =
                context.receive(
                    Intent.ACTION_PROFILE_ADDED,
                    Intent.ACTION_PROFILE_REMOVED,
                    Intent.ACTION_PROFILE_AVAILABLE,
                    Intent.ACTION_PROFILE_UNAVAILABLE
                ) { trySend(Unit) }
            trySend(Unit)
            awaitClose { context.unregisterReceiver(receiver) }
        }
    return merge(changes, refresh)
        .conflate()
        .map { launcherApps.privateSpace(userManager) }
        .distinctUntilChanged()
        .flowOn(Dispatchers.IO)
}

private fun LauncherApps.privateSpace(userManager: UserManager): PrivateSpace? {
    val user = profiles.find(::isPrivate) ?: return null
    val isLocked = userManager.isQuietModeEnabled(user)
    return PrivateSpace(user, isLocked, isSecret = isLocked && hidesWhenLocked(user))
}

/** Read only when the user looks at them, and never while they are locked. */
suspend fun Context.appsIn(space: PrivateSpace): List<App> = withContext(Dispatchers.IO) {
    if (space.isLocked) return@withContext emptyList()
    appsOf(space.user).map { App(it, it.label) }
}

private fun LauncherApps.isPrivate(user: UserHandle): Boolean = hasPrivateSpace &&
    getLauncherUserInfo(user)?.userType == UserManager.USER_TYPE_PROFILE_PRIVATE

private fun LauncherApps.hidesWhenLocked(user: UserHandle): Boolean =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA &&
        getLauncherUserInfo(user)
            ?.userConfig
            ?.getBoolean(LauncherUserInfo.PRIVATE_SPACE_ENTRYPOINT_HIDDEN) == true
