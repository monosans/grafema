package io.github.monosans.grafema.gestures

import android.Manifest.permission.WRITE_SECURE_SETTINGS
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.annotation.WorkerThread
import io.github.monosans.grafema.BuildConfig
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/** A setting that only those with the rights of a computer connected over adb may write. */
data class SystemSetting(val table: Table, val name: String, val value: String) {
    enum class Table { GLOBAL, SECURE }
}

/** Whether this build may be given the right to write them for good. RuStore takes no such apps. */
const val CAN_OWN_SETTINGS = BuildConfig.FLAVOR == "github"

/** Whether it has been. */
val Context.ownsSettings: Boolean
    get() = checkSelfPermission(WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED

/** Whether they can be written now, if only through Shizuku. */
val Context.canWriteSettings: Boolean
    get() = ownsSettings || shizukuState == ShizukuState.READY

/** What to run on a computer to give the right. Without Shizuku it is the only way. */
val Context.grantCommand: String
    get() = "pm grant $packageName $WRITE_SECURE_SETTINGS"

/** Has Shizuku give the right. Returns what the phone has against it, if anything. */
@WorkerThread
fun Context.takeSettings(): String? = runWithShizuku(grantCommand)

/** Returns what the phone has against it, if anything. */
@WorkerThread
fun Context.write(settings: List<SystemSetting>): String? {
    if (!ownsSettings) {
        return runWithShizuku(
            settings.joinToString(" && ") {
                val value = it.value.replace("'", "'\\''")
                "settings put ${it.table.name.lowercase()} ${it.name} '$value'"
            }
        )
    }
    return try {
        for ((table, name, value) in settings) {
            when (table) {
                SystemSetting.Table.GLOBAL ->
                    Settings.Global.putString(contentResolver, name, value)

                SystemSetting.Table.SECURE ->
                    Settings.Secure.putString(contentResolver, name, value)
            }
        }
        null
    } catch (e: SecurityException) {
        e.toString()
    }
}

/** Emits at once and whenever the setting at [uri] changes. */
fun Context.settingChanges(uri: Uri): Flow<Unit> = callbackFlow {
    val observer =
        object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                trySend(Unit)
            }
        }
    contentResolver.registerContentObserver(uri, false, observer)
    trySend(Unit)
    awaitClose { contentResolver.unregisterContentObserver(observer) }
}
