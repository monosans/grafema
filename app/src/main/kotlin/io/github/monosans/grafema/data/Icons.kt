package io.github.monosans.grafema.data

import android.content.ComponentName
import android.content.Context
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.util.DisplayMetrics
import android.util.LruCache
import androidx.annotation.ChecksSdkIntAtLeast
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.applyCanvas
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.toBitmap
import androidx.core.graphics.drawable.toDrawable
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext

/** Stands in for an icon pack: the apps' own icons in the colors of the theme. */
const val THEMED_ICONS = "themed"

/** Android has icons that can be recolored since 13. */
@get:ChecksSdkIntAtLeast(api = Build.VERSION_CODES.TIRAMISU)
val hasThemedIcons get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

/** The colors of [THEMED_ICONS]. */
data class IconColors(val background: Int, val foreground: Int)

/**
 * What decides about the [IconColors] apart from the preferences.
 *
 * @property light Those of the wallpaper for the light theme, [night] the ones for the dark theme.
 */
data class SystemColors(val dark: Boolean, val light: IconColors?, val night: IconColors?) {
    fun iconColors(preferences: Preferences): IconColors? {
        val dark = if (preferences.theme == Theme.SYSTEM) dark else preferences.theme == Theme.DARK
        return when (preferences.palette) {
            Palette.WALLPAPER -> if (dark) night else light

            Palette.OWN -> {
                val primary = primaryTones(preferences.hue)
                if (dark) {
                    val background = secondaryTones(preferences.hue)[20]
                    IconColors(background.toArgb(), primary[80].toArgb())
                } else {
                    IconColors(primary[90].toArgb(), primary[30].toArgb())
                }
            }

            Palette.NEUTRAL -> if (dark) IconColors(DARK, LIGHT) else IconColors(LIGHT, DARK)
        }
    }

    companion object {
        private const val LIGHT = 0xFFE2E2E2.toInt()
        private const val DARK = 0xFF303030.toInt()

        fun of(context: Context): SystemColors {
            val mode = context.resources.configuration.uiMode
            val dark = mode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
            if (!hasThemedIcons) return SystemColors(dark, null, null)
            return SystemColors(
                dark = dark,
                light = IconColors(
                    context.getColor(android.R.color.system_accent1_100),
                    context.getColor(android.R.color.system_accent1_700)
                ),
                night = IconColors(
                    context.getColor(android.R.color.system_accent2_800),
                    context.getColor(android.R.color.system_accent1_200)
                )
            )
        }
    }
}

/**
 * What icons look like.
 *
 * @property sources See [Preferences.iconSources].
 * @property colors Those of [THEMED_ICONS], or null without them.
 * @property shape What the apps' own icons are cut out to.
 * @property size How big they are, in dp.
 * @property density That of the screen, in dots per inch.
 */
data class IconStyle(
    val sources: List<String>,
    val colors: IconColors?,
    val shape: IconShape,
    val size: Int,
    val density: Int
)

/**
 * App icons, each drawn once.
 *
 * @property notified The apps whose icons get a dot.
 */
class Icons(
    private val context: Context,
    private val style: IconStyle,
    val notified: StateFlow<Set<AppOwner>>
) {
    private val shape = style.shape

    /** See [IconStyle.size]. */
    val size = style.size

    /** [size] in pixels. */
    private val drawnSize =
        (size * style.density / DisplayMetrics.DENSITY_DEFAULT.toFloat()).roundToInt()
    private val launcherApps = context.getSystemService(LauncherApps::class.java)
    private val packs = ConcurrentHashMap<String, LoadedPack>()
    private val cache = LruCache<String, ImageBitmap>(CAPACITY)

    /** Those one looks through to choose, so that they don't push out the ones of the apps. */
    private val previews = LruCache<IconChoice, ImageBitmap>(CAPACITY)

    /** See [IconShape.corner]. Icon packs don't tell theirs, but few differ much from the system. */
    val corner by lazy {
        val main = style.sources.firstOrNull()
        (if (main == null || main == THEMED_ICONS) shape else IconShape.SYSTEM).corner()
    }

    private val dispatcher = Dispatchers.IO.limitedParallelism(PARALLELISM)

    /** Whether [style] still gives these icons. A pack may be updated or removed. */
    fun isCurrent(style: IconStyle): Boolean = style == this.style &&
        packs.all { (name, loaded) -> context.updateTimeOf(name) == loaded.updated }

    private fun packOf(name: String): IconPack? = packs
        .computeIfAbsent(name) {
            LoadedPack(IconPack.load(context, it), context.updateTimeOf(it))
        }.pack

    fun cached(app: App): ImageBitmap? = cache[app.iconKey]

    suspend fun load(app: App): ImageBitmap = cached(app) ?: when (val installed = app.installed) {
        is InstalledApp ->
            loadIcon(app, installed.info.componentName) { installed.info.getIcon(0) }

        is PinnedShortcut ->
            loadIcon(app, ComponentName(installed.info.`package`, installed.info.id)) {
                launcherApps.iconOf(installed.info, style.density)
            }

        is AppFolder -> loadFolder(app, installed)
    }

    /** What the icon packs with these [names] have for [app]. */
    suspend fun choicesFor(app: InstalledApp, names: List<String>): List<IconChoice> =
        withContext(dispatcher) {
            names.mapNotNull { name ->
                packOf(name)?.nameFor(app)?.let { IconChoice(name, it) }
            }
        }

    /** The keys of those [apps] that one of the [Preferences.iconSources] has an icon for. */
    suspend fun coveredBy(source: String, apps: List<InstalledApp>): Set<String> =
        withContext(dispatcher) {
            // It isn't kept, since it may be none of those in use.
            val pack = packs[source]?.pack ?: IconPack.load(context, source)
            apps
                .filter {
                    if (source == THEMED_ICONS) {
                        it.info.getIcon(0).monochrome != null
                    } else {
                        pack?.nameFor(it) != null
                    }
                }.mapTo(mutableSetOf(), InstalledApp::key)
        }

    /** Everything in the icon pack with this [name]. */
    suspend fun choicesIn(name: String): List<IconChoice> = withContext(dispatcher) {
        packOf(name)?.icons.orEmpty().map { IconChoice(name, it) }
    }

    fun cachedPreview(choice: IconChoice): ImageBitmap? = previews[choice]

    /** Null if the icon pack lists something it doesn't have. */
    suspend fun preview(choice: IconChoice): ImageBitmap? = cachedPreview(choice)
        ?: withContext(dispatcher) {
            chosen(choice)?.asImageBitmap()?.also {
                it.prepareToDraw()
                previews.put(choice, it)
            }
        }

    /** @param own Null for a shortcut whose icon the system doesn't give at the moment. */
    private suspend fun loadIcon(
        app: App,
        component: ComponentName,
        own: () -> Drawable?
    ): ImageBitmap = withContext(dispatcher) {
        val drawable = own()
        val icon = draw(app, component, drawable ?: Color.GRAY.toDrawable()).asImageBitmap()
        icon.prepareToDraw()
        if (drawable != null) cache.put(app.iconKey, icon)
        icon
    }

    /** The icons of the first apps in it, on a plate of the same shape as the icons. */
    private suspend fun loadFolder(app: App, folder: AppFolder): ImageBitmap {
        withContext(dispatcher) { app.icon?.let(::chosen)?.asImageBitmap() }?.let {
            cache.put(app.iconKey, it)
            return it
        }
        val icons = folder.content.take(AppFolder.ICONS).map { load(it) }
        return withContext(dispatcher) {
            val size = drawnSize
            val side = size * if (icons.size == 1) SINGLE_ICON else SMALL_ICON
            val step = side + size * SMALL_GAP
            val plate = AdaptiveIconDrawable(Color.GRAY.toDrawable(), null).cutOut(size)
            val translucent = Paint().apply { alpha = PLATE_ALPHA }
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            val rows = icons.chunked(2)
            createBitmap(size, size)
                .applyCanvas {
                    drawBitmap(plate, 0f, 0f, translucent)
                    rows.forEachIndexed { row, icons ->
                        val top = (size - side - step * (rows.size - 1)) / 2 + step * row
                        icons.forEachIndexed { index, icon ->
                            val left = (size - side - step * (icons.size - 1)) / 2 + step * index
                            val place = RectF(left, top, left + side, top + side)
                            drawBitmap(icon.asAndroidBitmap(), null, place, paint)
                        }
                    }
                }.asImageBitmap()
                .also {
                    it.prepareToDraw()
                    // One of the icons may be missing for now.
                    val isComplete = folder.content.take(AppFolder.ICONS).all { inside ->
                        cached(inside) != null
                    }
                    if (isComplete) cache.put(app.iconKey, it)
                }
        }
    }

    /** Draws the icons ahead of time, so they are there as soon as the list opens. */
    suspend fun loadAll(apps: List<App>) {
        for (app in apps.take(CAPACITY)) load(app)
    }

    /** Null if it can't be had, like one from an icon pack that is gone. */
    private fun chosen(choice: IconChoice): Bitmap? {
        val size = drawnSize
        choice.picture?.let { picture ->
            val bitmap = bitmapOf(picture) ?: return null
            if (!bitmap.hasOutline) return bitmap.croppedTo(size).cutOut()
            // All of it, as large as it can be.
            val scale = size / maxOf(bitmap.width, bitmap.height).toFloat()
            val (width, height) = bitmap.width * scale to bitmap.height * scale
            val place =
                RectF(
                    (size - width) / 2,
                    (size - height) / 2,
                    (size + width) / 2,
                    (size + height) / 2
                )
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            return createBitmap(size, size).applyCanvas { drawBitmap(bitmap, null, place, paint) }
        }
        val pack = choice.pack?.let(::packOf) ?: return null
        return choice.drawable?.let { pack.drawable(it, style.density) }?.toBitmap(size, size)
    }

    private fun draw(app: App, component: ComponentName, own: Drawable): Bitmap {
        val size = drawnSize
        val icon =
            app.icon?.let { chosen(it) ?: own.takeIf { _ -> it == IconChoice() }?.cutOut(size) }
                ?: style.sources.firstNotNullOfOrNull { source ->
                    if (source == THEMED_ICONS) {
                        themed(own)?.cutOut(size)
                    } else {
                        packOf(source)?.iconFor(app.installed, component)?.toBitmap(size, size)
                    }
                }
                ?: own.cutOut(size).let { icon ->
                    val pack = style.sources.firstOrNull { it != THEMED_ICONS }?.let(::packOf)
                    pack?.dress(icon, component, style.density) ?: icon
                }
        // The mark of the work profile.
        return context.packageManager
            .getUserBadgedIcon(icon.toDrawable(context.resources), app.installed.user)
            .toBitmap(size, size)
    }

    private fun IconPack.iconFor(installed: Installed, component: ComponentName): Drawable? {
        val name = if (installed is InstalledApp) nameFor(installed) else nameFor(component)
        return name?.let { drawable(it, style.density) }
    }

    private fun IconPack.nameFor(app: InstalledApp): String? {
        val component = app.info.componentName
        // Some apps change the activity they open with, often together with their own icon. One with
        // several of them, such as calls and contacts, could get the icon of the wrong one.
        return nameFor(component)
            ?: nameFor(component.packageName)?.takeIf {
                launcherApps.getActivityList(component.packageName, app.user).size == 1
            }
    }

    private val Drawable.monochrome: Drawable?
        get() = if (hasThemedIcons) (this as? AdaptiveIconDrawable)?.monochrome else null

    private fun themed(icon: Drawable): Drawable? {
        val colors = style.colors ?: return null
        val shape = icon.monochrome?.mutate() ?: return null
        shape.setTint(colors.foreground)
        return AdaptiveIconDrawable(colors.background.toDrawable(), shape)
    }

    private fun Drawable.cutOut(size: Int): Bitmap {
        if (this !is AdaptiveIconDrawable) return toBitmap(size, size)
        // The layers reach beyond the outline on every side, whatever its shape.
        val margin = (size * AdaptiveIconDrawable.getExtraInsetFraction()).roundToInt()
        val layers =
            createBitmap(size, size).applyCanvas {
                for (layer in listOfNotNull(background, foreground)) {
                    layer.setBounds(-margin, -margin, size + margin, size + margin)
                    layer.draw(this)
                }
            }
        return layers.cutOut()
    }

    /** Cuts a square to the chosen shape. */
    private fun Bitmap.cutOut(): Bitmap {
        val scale = width / IconShape.SIZE
        val outline = shape.path().apply { transform(Matrix().apply { setScale(scale, scale) }) }
        // Filling the outline, unlike clipping to it, gives smooth edges.
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.shader = BitmapShader(this, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        return createBitmap(width, height).applyCanvas { drawPath(outline, paint) }
    }

    /** @property updated When the pack was last updated, or null if there is no such app. */
    private class LoadedPack(val pack: IconPack?, val updated: Long?)

    private companion object {
        /** Enough for every app most people have. Medium icons take up to 20 MB on a dense screen. */
        const val CAPACITY = 200
        const val PARALLELISM = 4

        /** Enough to show on any wallpaper and in both themes. */
        const val PLATE_ALPHA = 110

        /** The sizes in a folder, as parts of its own. */
        const val SINGLE_ICON = 0.5f
        const val SMALL_ICON = 0.32f
        const val SMALL_GAP = 0.05f

        fun Context.updateTimeOf(packageName: String?): Long? = try {
            packageName?.let { packageManager.getPackageInfo(it, 0).lastUpdateTime }
        } catch (_: PackageManager.NameNotFoundException) {
            null
        }
    }
}
