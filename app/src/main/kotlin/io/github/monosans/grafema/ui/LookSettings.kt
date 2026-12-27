package io.github.monosans.grafema.ui

import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.monosans.grafema.R
import io.github.monosans.grafema.data.App
import io.github.monosans.grafema.data.Catalog
import io.github.monosans.grafema.data.IconShape
import io.github.monosans.grafema.data.IconSize
import io.github.monosans.grafema.data.Launcher
import io.github.monosans.grafema.data.NotificationDots
import io.github.monosans.grafema.data.Palette
import io.github.monosans.grafema.data.Preferences
import io.github.monosans.grafema.data.SettingsItem
import io.github.monosans.grafema.data.THEMED_ICONS
import io.github.monosans.grafema.data.Theme
import io.github.monosans.grafema.data.hasThemedIcons
import io.github.monosans.grafema.data.primaryTones
import io.github.monosans.grafema.gestures.mayBeRestricted
import kotlin.math.roundToInt

@Composable
fun LookSettings(
    catalog: Catalog,
    launcher: Launcher,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val preferences = catalog.preferences
    // The page shows the color under the finger before it is chosen.
    var hue by remember(preferences.hue) { mutableIntStateOf(preferences.hue) }
    GrafemaTheme(preferences.copy(hue = hue)) {
        Page(stringResource(R.string.look), onBack, modifier) {
            Header(stringResource(R.string.theme))
            Choices(
                listOf(
                    Theme.SYSTEM to stringResource(R.string.as_in_system),
                    Theme.LIGHT to stringResource(R.string.theme_light),
                    Theme.DARK to stringResource(R.string.theme_dark)
                ),
                preferences.theme,
                launcher::setTheme
            )
            Colors(preferences, launcher, onSlide = { hue = it })
            IconPacks(catalog, launcher)
            Dots()
        }
    }
}

@Composable
private fun ColumnScope.Colors(
    preferences: Preferences,
    launcher: Launcher,
    onSlide: (Int) -> Unit
) {
    Header(stringResource(R.string.colors))
    val palettes =
        buildList {
            if (hasWallpaperColors) {
                add(Palette.WALLPAPER to stringResource(R.string.wallpaper_colors))
            }
            add(Palette.OWN to stringResource(R.string.own_colors))
            add(Palette.NEUTRAL to stringResource(R.string.no_colors))
        }
    val palette = preferences.palette.takeIf { it != Palette.WALLPAPER || hasWallpaperColors }
    Choices(palettes, palette ?: Palette.OWN, launcher::setPalette)
    if (palette == null || palette == Palette.OWN) {
        HueSlider(preferences.hue, isDark(preferences.theme), onSlide, launcher::setHue)
    }
    Toggle(
        title = stringResource(R.string.black),
        summary = stringResource(R.string.black_summary),
        checked = preferences.black,
        onChange = launcher::setBlack,
        modifier = Modifier.padding(top = 8.dp)
    )
}

/** @param onSlide Gets every color on the way to the chosen one. */
@Composable
private fun HueSlider(hue: Int, dark: Boolean, onSlide: (Int) -> Unit, onChoose: (Int) -> Unit) {
    val state =
        remember(hue) { SliderState(hue.toFloat(), trackRange = 0f..MAX_HUE.toFloat()) }
    val tone = if (dark) 80 else 40
    val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
    val rainbow =
        remember(tone, isLtr) {
            val colors = (0..MAX_HUE step 15).map { primaryTones(it)[tone] }
            Brush.horizontalGradient(if (isLtr) colors else colors.reversed())
        }
    val description = stringResource(R.string.own_colors)
    val focus = LocalFocusManager.current
    Row(
        Modifier.padding(16.dp, 8.dp),
        Arrangement.spacedBy(16.dp),
        Alignment.CenterVertically
    ) {
        Slider(
            state = state,
            onValueChange = {
                focus.clearFocus()
                state.value = it
                onSlide(it.roundToInt())
            },
            modifier =
                Modifier.weight(1f).semantics { contentDescription = description },
            onValueChangeFinished = { onChoose(state.value.roundToInt()) },
            thumb = {
                Spacer(
                    Modifier
                        .size(32.dp)
                        .background(MaterialTheme.colorScheme.onSurface, CircleShape)
                        .padding(3.dp)
                        .background(primaryTones(state.value.roundToInt())[tone], CircleShape)
                )
            },
            track = {
                Spacer(Modifier.fillMaxWidth().height(16.dp).background(rainbow, CircleShape))
            }
        )
        NumberField(
            title = description,
            value = state.value.roundToInt(),
            range = 0..MAX_HUE,
            unit = "°",
            onChoose = onChoose
        )
    }
}

private const val MAX_HUE = 360
private const val PREVIEWED = 4

/** The least for a shape with its name, in heights of its letters. */
private const val SHAPE_WIDTH = 6.8f

@Composable
private fun ColumnScope.IconPacks(catalog: Catalog, launcher: Launcher) {
    val packs =
        buildList {
            if (hasThemedIcons) add(THEMED_ICONS to stringResource(R.string.icons_themed))
            catalog.iconPacks.mapTo(this) { it.packageName to it.label }
        }
    // A pack that has been removed leaves the apps with their own icons.
    val chosen = catalog.preferences.iconPack?.takeIf { pack -> packs.any { it.first == pack } }
    Header(stringResource(R.string.icons))
    IconPreview(catalog)
    Choices(
        listOf(null to stringResource(R.string.icons_own)) + packs,
        chosen,
        launcher::setIconPack
    )
    Note(stringResource(R.string.icons_summary))
    Header(stringResource(R.string.icon_size))
    val sizes =
        listOf(
            IconSize.SMALL to stringResource(R.string.size_small),
            IconSize.MEDIUM to stringResource(R.string.size_medium),
            IconSize.LARGE to stringResource(R.string.size_large)
        )
    Segments(sizes, catalog.preferences.iconSize, launcher::setIconSize)
    // Icon packs have shapes of their own.
    if (chosen != null && chosen != THEMED_ICONS) return
    Header(stringResource(R.string.icon_shape))
    val shapes =
        listOf(
            IconShape.SYSTEM to stringResource(R.string.as_in_system),
            IconShape.CIRCLE to stringResource(R.string.shape_circle),
            IconShape.SQUARE to stringResource(R.string.shape_square),
            IconShape.SQUIRCLE to stringResource(R.string.shape_squircle),
            IconShape.COOKIE_4 to stringResource(R.string.shape_cookie_4),
            IconShape.COOKIE_7 to stringResource(R.string.shape_cookie_7),
            IconShape.ARCH to stringResource(R.string.shape_arch)
        )
    ShapeChoices(shapes, catalog.preferences.iconShape, launcher::setIconShape)
}

/** What the choices below it come to. */
@Composable
private fun IconPreview(catalog: Catalog) {
    val size =
        if (catalog.preferences.grid) {
            gridIconSize(catalog.preferences)
        } else {
            catalog.icons.size.dp
        }
    Surface(
        Modifier.fillMaxWidth().padding(bottom = 8.dp).clearAndSetSemantics {},
        MaterialTheme.shapes.large,
        MaterialTheme.colorScheme.surfaceBright
    ) {
        Row(Modifier.padding(8.dp, 16.dp), Arrangement.SpaceEvenly) {
            for (app in (catalog.favorites + catalog.apps).distinctBy(App::key).take(PREVIEWED)) {
                AppIcon(app, catalog.icons, size = size)
            }
        }
    }
}

/** Shapes are easier to tell by sight than by name. */
@Composable
private fun ShapeChoices(
    shapes: List<Pair<IconShape, String>>,
    chosen: IconShape,
    onChoose: (IconShape) -> Unit
) {
    Surface(
        Modifier.fillMaxWidth(),
        MaterialTheme.shapes.large,
        MaterialTheme.colorScheme.surfaceBright
    ) {
        BoxWithConstraints(Modifier.padding(8.dp)) {
            // Wide enough for the longest word at the font size of the system.
            val name = MaterialTheme.typography.labelMedium.fontSize
            val width = with(LocalDensity.current) { name.toDp() } * SHAPE_WIDTH
            val columns = (maxWidth / width).toInt().coerceIn(2, shapes.size)
            Column(Modifier.selectableGroup()) {
                for (row in shapes.chunked(columns)) {
                    Row {
                        for ((shape, name) in row) {
                            ShapeChoice(
                                shape = shape,
                                name = name,
                                isChosen = shape == chosen,
                                onChoose = { onChoose(shape) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun ShapeChoice(
    shape: IconShape,
    name: String,
    isChosen: Boolean,
    onChoose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val path = remember(shape) { shape.path().asComposePath() }
    val colors = MaterialTheme.colorScheme
    val background = if (isChosen) colors.secondaryContainer else Color.Transparent
    val color = if (isChosen) colors.primary else colors.onSurfaceVariant
    Column(
        modifier
            .clip(MaterialTheme.shapes.medium)
            .background(background)
            .selectable(isChosen, role = Role.RadioButton, onClick = onChoose)
            .padding(4.dp, 12.dp),
        Arrangement.spacedBy(8.dp),
        Alignment.CenterHorizontally
    ) {
        Spacer(
            Modifier.size(40.dp).drawBehind {
                scale(size.width / IconShape.SIZE, Offset.Zero) { drawPath(path, color) }
            }
        )
        Text(
            name,
            color = if (isChosen) colors.onSecondaryContainer else colors.onSurface,
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.labelMedium
        )
    }
}

/** Mirrors the access to notifications, which only the system settings can give or take. */
@Composable
private fun ColumnScope.Dots() {
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(NotificationDots.isAllowed(context)) }
    LifecycleResumeEffect(context) {
        allowed = NotificationDots.isAllowed(context)
        onPauseOrDispose {}
    }
    Toggle(
        title = stringResource(R.string.dots),
        summary = stringResource(R.string.dots_summary),
        checked = allowed,
        onChange = { context.tryStart(context.notificationAccess()) },
        modifier = Modifier.padding(top = 24.dp)
    )
    if (!allowed && context.mayBeRestricted) {
        val names = rememberPhoneNames()
        Note(stringResource(R.string.dots_restricted, names[SettingsItem.ALLOW_RESTRICTED]))
    }
}

private fun Context.notificationAccess(): Intent =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(
            Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
            NotificationDots.component(this).flattenToString()
        )
    } else {
        Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
    }
