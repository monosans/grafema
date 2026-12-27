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
 * @property pack Package of the icon pack to take them from, [THEMED_ICONS], or null for the apps'
 * own.
 * @property colors Those of [THEMED_ICONS], or null for any others.
 * @property shape What the apps' own icons are cut out to.
 * @property size How big they are shown beside a name, in dp.
 * @property gridSize The same in a grid.
 * @property drawnSize How big they are drawn, which is the largest size they are shown at.
 * @property density That of the screen, in dots per inch.
 */
data class IconStyle(
    val pack: String?,
    val colors: IconColors?,
    val shape: IconShape,
    val size: Int,
    val gridSize: Int,
    val drawnSize: Int,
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
    private val pack = style.pack
    private val shape = style.shape

    /** See [IconStyle.size]. */
    val size = style.size

    /** See [IconStyle.gridSize]. */
    val gridSize = style.gridSize

    /** [IconStyle.drawnSize] in pixels. */
    private val drawnSize =
        (style.drawnSize * style.density / DisplayMetrics.DENSITY_DEFAULT.toFloat()).roundToInt()
    private val packUpdate = context.updateTimeOf(pack)
    private val launcherApps = context.getSystemService(LauncherApps::class.java)
    private val iconPack by lazy { pack?.let { IconPack.load(context, it) } }
    private val cache = LruCache<String, ImageBitmap>(CAPACITY)

    /** See [IconShape.corner]. Icon packs don't tell theirs, but few differ much from the system. */
    val corner by lazy {
        (if (pack == null || pack == THEMED_ICONS) shape else IconShape.SYSTEM).corner()
    }

    private val dispatcher = Dispatchers.IO.limitedParallelism(PARALLELISM)

    /** Whether [style] still gives these icons. A pack may be updated or removed. */
    fun isCurrent(style: IconStyle): Boolean =
        style == this.style && context.updateTimeOf(pack) == packUpdate

    fun cached(app: Installed): ImageBitmap? = cache[app.iconKey]

    suspend fun load(app: Installed): ImageBitmap = cached(app) ?: when (app) {
        is InstalledApp -> loadIcon(app, app.info.componentName) { app.info.getIcon(0) }

        is PinnedShortcut ->
            loadIcon(app, ComponentName(app.info.`package`, app.info.id)) {
                launcherApps.iconOf(app.info, style.density)
            }

        is AppFolder -> loadFolder(app)
    }

    /** @param own Null for a shortcut whose icon the system doesn't give at the moment. */
    private suspend fun loadIcon(
        app: Installed,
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
    private suspend fun loadFolder(folder: AppFolder): ImageBitmap {
        val icons = folder.content.take(AppFolder.ICONS).map { load(it.installed) }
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
                    val isComplete = folder.content.take(AppFolder.ICONS).all { app ->
                        cached(app.installed) != null
                    }
                    if (isComplete) cache.put(folder.iconKey, it)
                }
        }
    }

    /** Draws the icons ahead of time, so they are there as soon as the list opens. */
    suspend fun loadAll(apps: List<App>) {
        for (app in apps.take(CAPACITY)) load(app.installed)
    }

    private fun draw(app: Installed, component: ComponentName, own: Drawable): Bitmap {
        val size = drawnSize
        val icon =
            themed(own)?.cutOut(size)
                ?: iconPack?.iconFor(component, style.density)?.toBitmap(size, size)
                ?: own.cutOut(size).let {
                    iconPack?.dress(it, component, style.density) ?: it
                }
        // The mark of the work profile.
        return context.packageManager
            .getUserBadgedIcon(icon.toDrawable(context.resources), app.user)
            .toBitmap(size, size)
    }

    private fun themed(icon: Drawable): Drawable? {
        val colors = style.colors ?: return null
        if (!hasThemedIcons) return null
        val shape = (icon as? AdaptiveIconDrawable)?.monochrome?.mutate() ?: return null
        shape.setTint(colors.foreground)
        return AdaptiveIconDrawable(colors.background.toDrawable(), shape)
    }

    private fun Drawable.cutOut(size: Int): Bitmap {
        if (this !is AdaptiveIconDrawable || shape == IconShape.SYSTEM) return toBitmap(size, size)
        // The layers reach beyond the outline on every side, whatever its shape.
        val margin = (size * AdaptiveIconDrawable.getExtraInsetFraction()).roundToInt()
        val layers =
            createBitmap(size, size).applyCanvas {
                for (layer in listOfNotNull(background, foreground)) {
                    layer.setBounds(-margin, -margin, size + margin, size + margin)
                    layer.draw(this)
                }
            }
        val scale = size / IconShape.SIZE
        val outline = shape.path().apply { transform(Matrix().apply { setScale(scale, scale) }) }
        // Filling the outline, unlike clipping to it, gives smooth edges.
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.shader = BitmapShader(layers, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        return createBitmap(size, size).applyCanvas { drawPath(outline, paint) }
    }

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
