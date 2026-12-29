package io.github.monosans.grafema.gestures

import android.content.Context
import android.content.pm.PackageManager
import android.os.ParcelFileDescriptor.AutoCloseInputStream
import android.os.RemoteException
import android.os.SystemClock
import android.provider.Settings
import androidx.annotation.WorkerThread
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.withContext
import moe.shizuku.server.IShizukuService
import rikka.shizuku.Shizuku
import rikka.shizuku.ShizukuProvider

/**
 * How far Shizuku is from hiding the navigation buttons. It is an app that hands on the rights of a
 * computer connected over adb, the only ones besides the system's that can do so on Xiaomi phones.
 */
enum class ShizukuState { MISSING, STOPPED, NOT_ALLOWED, READY }

/** Forks of Shizuku may have another name but share its permission. */
val Context.shizukuPackage: String?
    get() = try {
        packageManager.getPermissionInfo(ShizukuProvider.PERMISSION, 0).packageName
    } catch (_: PackageManager.NameNotFoundException) {
        null
    }

val Context.shizukuState: ShizukuState
    get() = when {
        Shizuku.pingBinder() ->
            if (isShizukuAllowed()) ShizukuState.READY else ShizukuState.NOT_ALLOWED

        shizukuPackage == null -> ShizukuState.MISSING

        else -> ShizukuState.STOPPED
    }

private fun isShizukuAllowed(): Boolean = try {
    !Shizuku.isPreV11() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
} catch (_: RuntimeException) {
    // It has just stopped.
    false
}

/** Emits at once and whenever Shizuku starts, stops or decides about this app. */
val shizukuChanges: Flow<Unit> =
    callbackFlow {
        val started = Shizuku.OnBinderReceivedListener { trySend(Unit) }
        val stopped = Shizuku.OnBinderDeadListener { trySend(Unit) }
        val decided = Shizuku.OnRequestPermissionResultListener { _, _ -> trySend(Unit) }
        Shizuku.addBinderReceivedListener(started)
        Shizuku.addBinderDeadListener(stopped)
        Shizuku.addRequestPermissionResultListener(decided)
        trySend(Unit)
        awaitClose {
            Shizuku.removeBinderReceivedListener(started)
            Shizuku.removeBinderDeadListener(stopped)
            Shizuku.removeRequestPermissionResultListener(decided)
        }
    }.conflate()

/** Whether the phone has been told to hide the buttons, by its own settings or from here. */
val Context.areButtonsOff: Boolean
    get() = Settings.Global.getInt(contentResolver, FULL_SCREEN, 0) == 1

/** Emits at once and whenever [areButtonsOff] changes. */
val Context.buttonChanges: Flow<Unit>
    get() = settingChanges(Settings.Global.getUriFor(FULL_SCREEN))

/** Hides the buttons or brings them back. Returns what the phone has against it, if anything. */
@WorkerThread
fun Context.switchButtons(hidden: Boolean): String? = synchronized(switching) {
    write(
        listOf(
            SystemSetting(SystemSetting.Table.GLOBAL, FULL_SCREEN, if (hidden) "1" else "0"),
            SystemSetting(SystemSetting.Table.SECURE, MODE, if (hidden) GESTURES else BUTTONS)
        )
    )
}

/** Has one switch wait for the other, which may take a while. */
private val switching = Any()

/** Returns what went wrong, if anything. */
@WorkerThread
fun runWithShizuku(command: String): String? = try {
    val process =
        IShizukuService.Stub
            .asInterface(Shizuku.getBinder())
            .newProcess(arrayOf("sh", "-c", command), null, null)
    val errors = AutoCloseInputStream(process.errorStream).bufferedReader().readLines()
    if (process.waitFor() == 0) null else errors.reason()
} catch (e: RuntimeException) {
    // Shizuku has stopped or forbids it after all.
    e.toString()
} catch (e: RemoteException) {
    e.toString()
}

/** The line of a stack trace that says what happened. */
private fun List<String>.reason(): String =
    (firstOrNull { "Exception: " in it } ?: firstOrNull(String::isNotBlank)).orEmpty().trim()

/**
 * Hides the buttons again whenever the phone has brought them back while they are [unwanted], as
 * after a restart. [homeShown] tells that this home screen may have become the default one.
 */
suspend fun Context.keepButtonsHidden(
    unwanted: Flow<Boolean>,
    homeShown: Flow<*>,
    isDefaultHome: () -> Boolean
) {
    var hiddenAt = -STUBBORN
    combine(
        unwanted,
        homeShown,
        shizukuChanges,
        buttonChanges
    ) { isUnwanted, _, _, _ ->
        isUnwanted
    }.collectLatest { isUnwanted ->
        if (!isUnwanted || areButtonsOff) return@collectLatest
        // The user may be bringing them back right now.
        delay(MOMENT)
        val now = SystemClock.elapsedRealtime()
        // Without the gestures of this home screen there would be no way out of an app.
        if (now - hiddenAt < STUBBORN || !isDefaultHome()) return@collectLatest
        if (!canWriteSettings) return@collectLatest
        hiddenAt = now
        withContext(Dispatchers.IO) {
            synchronized(switching) {
                // The gestures may have gone off and brought the buttons back.
                ensureActive()
                switchButtons(hidden = true)
            }
        }
    }
}

/** Whether the phone has been told to hide the line it shows at the bottom without buttons. */
val Context.isSystemLineHidden: Boolean
    get() = Settings.Global.getInt(contentResolver, HIDDEN_LINE, 0) == 1

/** Emits at once and whenever [isSystemLineHidden] changes. */
val Context.lineChanges: Flow<Unit>
    get() = settingChanges(Settings.Global.getUriFor(HIDDEN_LINE))

/** Has the line of the phone go and come back along with ours, which is [shown] or not. */
suspend fun Context.keepSystemLine(shown: Flow<Boolean>) {
    // One that the user has hidden in the settings of the phone stays so until they ask for it.
    var wasHidden = false
    combine(shown, shizukuChanges, buttonChanges) { isShown, _, _ -> isShown }
        .collectLatest { isShown ->
            if (!isShown) wasHidden = true
            // Only Xiaomi phones know this setting.
            if (!areButtonsOff || isSystemLineHidden != isShown) return@collectLatest
            if (!wasHidden || !canWriteSettings) return@collectLatest
            val hidden = if (isShown) "0" else "1"
            withContext(Dispatchers.IO) {
                write(listOf(SystemSetting(SystemSetting.Table.GLOBAL, HIDDEN_LINE, hidden)))
            }
        }
}

/** Xiaomi's switch between gestures and buttons. */
private const val FULL_SCREEN = "force_fsg_nav_bar"

/** Xiaomi's switch for the line at the bottom. */
private const val HIDDEN_LINE = "hide_gesture_line"

/** Android's own one, with its values. */
private const val MODE = "navigation_mode"
private const val BUTTONS = "0"
private const val GESTURES = "2"

/** In milliseconds. */
private const val MOMENT = 500L

/** If the buttons are back sooner, the phone insists on them. */
private const val STUBBORN = 5000L
