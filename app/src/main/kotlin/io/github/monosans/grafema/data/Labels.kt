package io.github.monosans.grafema.data

import android.content.Context
import android.content.pm.LauncherActivityInfo
import android.os.Build
import android.util.AtomicFile
import androidx.core.util.readText
import androidx.core.util.writeText
import java.io.File
import java.io.IOException
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/**
 * The names of the apps, kept from one start to the next.
 *
 * Reading a name opens the APK of its app. For all of them this takes longer than the rest of the
 * start, and the home screen has to wait.
 */
class Labels(private val context: Context) {
    private val file = AtomicFile(File(context.cacheDir, "labels.json"))
    private var last: Saved? = null

    /** The names come in the language of the phone, and an update of the system may change them. */
    private val origin: String
        get() = "${context.resources.configuration.locales.toLanguageTags()} ${Build.FINGERPRINT}"

    /** The names that still hold, by [placeOf]. */
    fun load(): Map<String, String> {
        val origin = origin
        val saved = (last ?: read())?.takeIf { it.origin == origin } ?: Saved(origin)
        last = saved
        return saved.labels
    }

    /** Keeps the names of these [apps], which were read after [load], and forgets all others. */
    fun save(apps: List<InstalledApp>) {
        val before = last ?: return
        val labels =
            apps
                .filterNot { it.label.isStandIn(it.info) }
                .associate { placeOf(it.info) to it.label }
        // Some of the names may be in the old language if it has changed meanwhile.
        if (labels == before.labels || origin != before.origin) return
        val saved = Saved(before.origin, labels)
        try {
            file.writeText(Json.encodeToString(saved))
            last = saved
        } catch (_: IOException) {
            // The next change of the apps tries again.
        }
    }

    private fun read(): Saved? = try {
        Json.decodeFromString<Saved>(file.readText())
    } catch (_: IOException) {
        null
    } catch (_: SerializationException) {
        null
    }

    /** What the system gives for an app whose name it can't read at the moment. */
    private fun String.isStandIn(info: LauncherActivityInfo) =
        isEmpty() || this == info.componentName.packageName || this == info.componentName.className

    @Serializable
    private class Saved(val origin: String, val labels: Map<String, String> = emptyMap())

    companion object {
        /** Where the name is read from. An update of the app moves it to another folder. */
        fun placeOf(info: LauncherActivityInfo): String =
            "${info.componentName.flattenToShortString()} ${info.applicationInfo.sourceDir}"
    }
}
