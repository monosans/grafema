package io.github.monosans.grafema.data

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Build
import android.os.LocaleList
import io.github.monosans.grafema.letters.Romanizer
import java.util.Locale

/**
 * Finds apps by any of their names: the one on the screen, the original one and [otherNames], each
 * as it is and in Latin letters. So "tatneft" finds Татнефть, and "camera" finds Камера.
 */
class SearchIndex(apps: List<App>, otherNames: Map<String, Set<String>>) {
    private val entries =
        apps.map { app ->
            val names =
                setOf(app.name, app.installed.label) + otherNames[app.installed.iconKey].orEmpty()
            app to names.flatMapTo(mutableSetOf(), ::spellings)
        }

    /** The apps that fit [query], best first. */
    fun search(query: String): List<App> {
        val spellings = spellings(query.trim())
        if (spellings.isEmpty()) return emptyList()
        return entries
            .mapNotNull { (app, names) -> rank(names, spellings)?.let { app to it } }
            .sortedBy { it.second }
            .map { it.first }
    }

    private fun spellings(text: String): Set<String> =
        setOf(text.lowercase(), Romanizer.romanize(text)) - ""

    /** 0 if a name starts with the query, 1 if a word does, 2 if it is somewhere inside. */
    private fun rank(names: Set<String>, query: Set<String>): Int? = names
        .flatMap { name ->
            query.map { part ->
                when {
                    name.startsWith(part) -> 0
                    " $part" in name -> 1
                    part in name -> 2
                    else -> null
                }
            }
        }.filterNotNull()
        .minOrNull()
}

private fun Context.resourcesOf(app: ApplicationInfo, configuration: Configuration): Resources =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        packageManager.getResourcesForApplication(app, configuration)
    } else {
        createPackageContext(app.packageName, 0).createConfigurationContext(configuration).resources
    }

/** What the app calls itself in [locales]. The translations are in its own resources. */
fun Installed.namesIn(context: Context, locales: List<Locale>): Set<String> {
    val info = (this as? InstalledApp)?.info ?: return emptySet()
    return try {
        // Until Android 12 only the apps outside the work profile can be asked.
        val activity =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                info.activityInfo
            } else {
                context.packageManager.getActivityInfo(info.componentName, 0)
            }
        val app = activity.applicationInfo
        val label = activity.labelRes.takeIf { it != 0 } ?: app.labelRes
        if (label == 0) return emptySet()
        locales.mapTo(mutableSetOf()) {
            context.resourcesOf(app, Configuration().apply { setLocales(LocaleList(it)) })
                .getString(label)
        }
    } catch (_: PackageManager.NameNotFoundException) {
        emptySet()
    } catch (_: Resources.NotFoundException) {
        emptySet()
    }
}
