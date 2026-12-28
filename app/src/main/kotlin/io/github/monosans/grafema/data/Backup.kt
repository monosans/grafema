package io.github.monosans.grafema.data

import android.content.Context
import android.net.Uri
import java.io.IOException
import java.io.InputStream
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromStream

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

/**
 * The settings saved in [backup], or null if it is something else or from a later format. A file of
 * another kind, however large, is only read up to where it stops looking like one.
 */
@OptIn(ExperimentalSerializationApi::class)
fun preferencesFrom(backup: InputStream): Preferences? = try {
    backupJson
        .decodeFromStream<Backup>(backup)
        .takeIf { it.grafema == FORMAT }
        ?.preferences
        // Someone may have edited the file, and nothing can be in a list twice. A folder with the
        // key of an app would be. A picture that is no icon would be too much for the screens.
        ?.run {
            copy(
                favorites = favorites.distinct(),
                moreIconPacks = moreIconPacks.distinct(),
                customizations =
                    customizations.mapValues { (_, change) ->
                        val length = change.icon?.picture?.length ?: 0
                        if (length > LONGEST_PICTURE) change.copy(icon = null) else change
                    },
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

/** What [parse] makes of the file the user has picked, or null if it can't be read. */
fun <T> Context.read(uri: Uri, parse: (InputStream) -> T?): T? = try {
    contentResolver.openInputStream(uri)?.use(parse)
} catch (_: IOException) {
    null
} catch (_: RuntimeException) {
    null
}

private const val FORMAT = 1
