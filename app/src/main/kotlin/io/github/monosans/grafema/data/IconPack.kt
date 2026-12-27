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
    private val drawables = HashMap<String, String>()
    private val backgrounds = mutableListOf<String>()
    private val masks = mutableListOf<String>()
    private val overlays = mutableListOf<String>()
    private var scale = 1f

    init {
        try {
            read(parser())
        } catch (_: XmlPullParserException) {
            // A broken file still gives the icons listed before the mistake.
        } catch (_: IOException) {
            // A pack without the file has no icons to give.
        } catch (_: Resources.NotFoundException) {
            // Neither does one whose file can't be read.
        }
    }

    /** The icon the pack has for [component], or null. */
    fun iconFor(component: ComponentName, density: Int): Drawable? =
        drawables[component.flattenToString()]?.let { drawable(it, density) }

    /** Dresses [icon], which belongs to an app the pack doesn't know, to match the others. */
    fun dress(icon: Bitmap, component: ComponentName, density: Int): Bitmap {
        val background = backgrounds.pick(component)?.let { drawable(it, density) }
        val mask = masks.pick(component)?.let { drawable(it, density) }
        val overlay = overlays.pick(component)?.let { drawable(it, density) }
        if (background == null && mask == null && overlay == null) return icon

        val size = icon.width
        val margin = size * (1 - scale) / 2
        val content =
            createBitmap(size, size).applyCanvas {
                translate(margin, margin)
                scale(scale, scale)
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

    private fun drawable(name: String, density: Int): Drawable? {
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

    private fun parser(): XmlPullParser {
        val id = identifier("appfilter", "xml")
        if (id != 0) return resources.getXml(id)
        return XmlPullParserFactory.newInstance().newPullParser().apply {
            setInput(resources.assets.open("appfilter.xml"), null)
        }
    }

    private fun read(parser: XmlPullParser) {
        while (parser.next() != XmlPullParser.END_DOCUMENT) {
            if (parser.eventType != XmlPullParser.START_TAG) continue
            when (parser.name) {
                "item" -> {
                    val drawable = parser.getAttributeValue(null, "drawable") ?: continue
                    componentIn(parser.getAttributeValue(null, "component"))
                        ?.let { drawables.putIfAbsent(it, drawable) }
                }

                "iconback" -> backgrounds += parser.attributes()

                "iconmask" -> masks += parser.attributes()

                "iconupon" -> overlays += parser.attributes()

                "scale" ->
                    parser.getAttributeValue(null, "factor")?.toFloatOrNull()?.let {
                        scale = it.coerceIn(0.1f, 1f)
                    }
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

    companion object {
        fun load(context: Context, packageName: String): IconPack? = try {
            IconPack(packageName, context.packageManager.getResourcesForApplication(packageName))
        } catch (_: PackageManager.NameNotFoundException) {
            null
        }
    }
}

/** The manifest lists the same actions in `queries`. */
private val ICON_PACK_ACTIONS =
    listOf(
        "org.adw.launcher.THEMES",
        "com.novalauncher.THEME",
        "com.gau.go.launcherex.theme",
        "com.anddoes.launcher.THEME"
    )
