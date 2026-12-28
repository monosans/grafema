package io.github.monosans.grafema.data

import android.content.Context
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** @property grafema Version of the format. It also tells the file from any other JSON. */
@Serializable
private data class Backup(val grafema: Int, val preferences: Preferences)

private val backupJson =
    Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        // The settings stay the same even if a later version starts with other ones.
        encodeDefaults = true
        prettyPrint = true
    }

fun backupOf(preferences: Preferences): String =
    backupJson.encodeToString(Backup(FORMAT, preferences.withStateOf(Preferences())))

/** These settings with what means something only on one device taken from [other]. */
fun Preferences.withStateOf(other: Preferences): Preferences =
    withGesturesOf(other).copy(widgets = other.widgets, seenVersion = other.seenVersion)

/** Whether the gestures are paused and the buttons hidden is up to the device. */
fun Preferences.withGesturesOf(other: Preferences): Preferences = copy(
    buttonsHidden = other.buttonsHidden,
    hidesButtons = other.hidesButtons,
    gesturesPaused = other.gesturesPaused
)

/** The settings saved in [backup], or null if it is something else or from a later format. */
fun preferencesFrom(backup: String): Preferences? = try {
    backupJson
        .decodeFromString<Backup>(backup)
        .takeIf { it.grafema == FORMAT }
        ?.preferences
        // Someone may have edited the file, and nothing can be in a list twice. A folder with the
        // key of an app would be.
        ?.run {
            copy(
                favorites = favorites.distinct(),
                folders = folders.filter { it.key.startsWith(FOLDER_KEY) }.distinctBy(Folder::key)
            )
        }
} catch (_: IllegalArgumentException) {
    null
}

/** Whether [text] is now in the file the user has picked. */
fun Context.writeText(uri: Uri, text: String): Boolean = try {
    // "wt" also cuts off what is left of a longer file.
    contentResolver.openOutputStream(uri, "wt")?.use { it.write(text.encodeToByteArray()) } != null
} catch (_: IOException) {
    false
} catch (_: RuntimeException) {
    // From the app the file is in, whatever goes wrong there.
    false
}

/** The beginning of the file the user has picked, enough for any backup, or null. */
fun Context.readText(uri: Uri): String? = try {
    contentResolver.openInputStream(uri)?.use { it.readAtMost(MAX_SIZE).decodeToString() }
} catch (_: IOException) {
    null
} catch (_: RuntimeException) {
    null
}

private fun InputStream.readAtMost(size: Int): ByteArray {
    val bytes = ByteArrayOutputStream()
    val chunk = ByteArray(DEFAULT_BUFFER_SIZE)
    while (bytes.size() < size) {
        val count = read(chunk)
        if (count < 0) break
        bytes.write(chunk, 0, count)
    }
    return bytes.toByteArray()
}

private const val FORMAT = 1
private const val MAX_SIZE = 4 shl 20
