package io.github.monosans.grafema.data

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.drawable.Drawable
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.applyCanvas
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.toBitmap
import java.io.IOException
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserException
import org.xmlpull.v1.XmlPullParserFactory

class IconPackInfo(val packageName: String, val label: String)

/** Icon packs on the phone. They announce themselves with the actions of the launchers they suit. */
fun iconPacks(context: Context): List<IconPackInfo> {
    val packageManager = context.packageManager
    return ICON_PACK_ACTIONS
        .flatMap { packageManager.queryIntentActivities(Intent(it), 0) }
        .distinctBy { it.activityInfo.packageName }
        .map {
            val label = it.activityInfo.applicationInfo.loadLabel(packageManager).toString()
            IconPackInfo(it.activityInfo.packageName, label)
        }.sortedBy { it.label.lowercase() }
}

/**
 * Icons from another app.
 *
 * The format goes back to ADW Launcher: `appfilter.xml` names a drawable for each app, and for the
 * apps it leaves out a background, a mask and an overlay that make their own icons fit in.
 */
class IconPack private constructor(
    private val packageName: String,
    private val resources: Resources
) {
    private val filter by lazy { AppFilter().also { read("appfilter", it::add) } }

    /** The names of everything in it that can be chosen, in the order of the pack. */
    val icons: List<String> by lazy {
        val listed = mutableListOf<String>()
        read("drawable") { parser ->
            if (parser.name == "item") {
                parser.getAttributeValue(null, "drawable")?.let(listed::add)
            }
        }
        (listed + filter.drawables.values).distinct()
    }

    /** The name of the icon the pack has for [component], or null. */
    fun nameFor(component: ComponentName): String? = filter.drawables[component.flattenToString()]

    /** The name of the only icon the pack has for the app with this [packageName], or null. */
    fun nameFor(packageName: String): String? = filter.names[packageName]

    /** Dresses [icon], which belongs to an app the pack doesn't know, to match the others. */
    fun dress(icon: Bitmap, component: ComponentName, density: Int): Bitmap {
        val background = filter.backgrounds.pick(component)?.let { drawable(it, density) }
        val mask = filter.masks.pick(component)?.let { drawable(it, density) }
        val overlay = filter.overlays.pick(component)?.let { drawable(it, density) }
        if (background == null && mask == null && overlay == null) return icon

        val size = icon.width
        val margin = size * (1 - filter.scale) / 2
        val content =
            createBitmap(size, size).applyCanvas {
                translate(margin, margin)
                scale(filter.scale, filter.scale)
                drawBitmap(icon, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG))
                setMatrix(null)
                // Masks are opaque where the icon has to be cut away.
                val cut = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT) }
                mask?.let { drawBitmap(it.toBitmap(size, size), 0f, 0f, cut) }
            }
        return createBitmap(size, size).applyCanvas {
            background?.let { drawBitmap(it.toBitmap(size, size), 0f, 0f, null) }
            drawBitmap(content, 0f, 0f, null)
            overlay?.let { drawBitmap(it.toBitmap(size, size), 0f, 0f, null) }
        }
    }

    /** Always the same choice for the same app. */
    private fun List<String>.pick(component: ComponentName): String? =
        if (isEmpty()) null else this[component.hashCode().mod(size)]

    /** The one called [name], or null if it is gone. */
    fun drawable(name: String, density: Int): Drawable? {
        val id = identifier(name, "drawable").takeIf { it != 0 } ?: identifier(name, "mipmap")
        if (id == 0) return null
        return try {
            ResourcesCompat.getDrawableForDensity(resources, id, density, null)
        } catch (_: Resources.NotFoundException) {
            null
        }
    }

    // Another app's resources can only be found by name.
    @Suppress("DiscouragedApi")
    private fun identifier(name: String, type: String): Int =
        resources.getIdentifier(name, type, packageName)

    /** Hands every tag in the [file] of the pack to [onTag]. */
    private fun read(file: String, onTag: (XmlPullParser) -> Unit) {
        try {
            val id = identifier(file, "xml")
            if (id != 0) {
                resources.getXml(id).use { it.readTags(onTag) }
            } else {
                resources.assets.open("$file.xml").use {
                    val parser = XmlPullParserFactory.newInstance().newPullParser()
                    parser.setInput(it, null)
                    parser.readTags(onTag)
                }
            }
        } catch (_: XmlPullParserException) {
            // A broken file still gives what comes before the mistake.
        } catch (_: IOException) {
            // The pack doesn't have the file.
        } catch (_: Resources.NotFoundException) {
            // The file can't be read.
        }
    }

    private fun XmlPullParser.readTags(onTag: (XmlPullParser) -> Unit) {
        while (next() != XmlPullParser.END_DOCUMENT) {
            if (eventType == XmlPullParser.START_TAG) onTag(this)
        }
    }

    companion object {
        fun load(context: Context, packageName: String): IconPack? = try {
            IconPack(packageName, context.packageManager.getResourcesForApplication(packageName))
        } catch (_: PackageManager.NameNotFoundException) {
            null
        }
    }
}

/** What `appfilter.xml` says. */
class AppFilter {
    /** Their names by the component of the app. */
    val drawables = LinkedHashMap<String, String>()

    /** The same by the package. Null if its components have different ones. */
    val names = HashMap<String, String?>()
    val backgrounds = mutableListOf<String>()
    val masks = mutableListOf<String>()
    val overlays = mutableListOf<String>()
    var scale = 1f
        private set

    fun add(tag: XmlPullParser) {
        when (tag.name) {
            "item" -> {
                val drawable = tag.getAttributeValue(null, "drawable") ?: return
                val component = componentIn(tag.getAttributeValue(null, "component")) ?: return
                if (drawables.putIfAbsent(component, drawable) != null) return
                val name = component.substringBefore('/')
                names[name] = drawable.takeIf { names.getOrDefault(name, it) == it }
            }

            "iconback" -> backgrounds += tag.attributes()

            "iconmask" -> masks += tag.attributes()

            "iconupon" -> overlays += tag.attributes()

            "scale" ->
                tag.getAttributeValue(null, "factor")?.toFloatOrNull()?.let {
                    scale = it.coerceIn(0.1f, 1f)
                }
        }
    }

    /** "ComponentInfo{package/class}" with the class name in full. */
    private fun componentIn(value: String?): String? {
        val name = value?.substringAfter('{', "")?.substringBefore('}').orEmpty()
        return ComponentName.unflattenFromString(name)?.flattenToString()
    }

    private fun XmlPullParser.attributes(): List<String> =
        List(attributeCount) { getAttributeValue(it) }
}

/** The manifest lists the same actions in `queries`. */
private val ICON_PACK_ACTIONS =
    listOf(
        "org.adw.launcher.THEMES",
        "com.novalauncher.THEME",
        "com.gau.go.launcherex.theme",
        "com.anddoes.launcher.THEME"
    )
