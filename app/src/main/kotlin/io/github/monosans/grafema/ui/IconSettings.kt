package io.github.monosans.grafema.ui

import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.SliderState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.monosans.grafema.R
import io.github.monosans.grafema.data.ANDROID_ICON
import io.github.monosans.grafema.data.App
import io.github.monosans.grafema.data.Catalog
import io.github.monosans.grafema.data.ICON_SIZES
import io.github.monosans.grafema.data.IconShape
import io.github.monosans.grafema.data.InstalledApp
import io.github.monosans.grafema.data.Launcher
import io.github.monosans.grafema.data.ListLayoutChoice
import io.github.monosans.grafema.data.NotificationDots
import io.github.monosans.grafema.data.Preferences
import io.github.monosans.grafema.data.SettingsItem
import io.github.monosans.grafema.data.THEMED_ICONS
import io.github.monosans.grafema.data.hasThemedIcons
import io.github.monosans.grafema.data.isTablet
import io.github.monosans.grafema.data.suitedIcon
import io.github.monosans.grafema.gestures.mayBeRestricted

/**
 * Everything about the icons. They stay in sight, since the last of the choices are a long way down.
 */
@Composable
fun IconSettings(
    catalog: Catalog,
    launcher: Launcher,
    onOpenChanged: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isTablet = LocalConfiguration.current.isTablet
    val size = rememberSliderState(catalog.preferences.iconOn(isTablet), ICON_SIZES)
    Page(
        title = stringResource(R.string.icons),
        onBack = onBack,
        modifier = modifier,
        preview = { PreviewCard { IconPreview(catalog, size.number.dp) } }
    ) {
        IconPacks(catalog, launcher)
        OwnIcons(catalog, onOpenChanged)
        IconSize(catalog, launcher, size)
        Dots()
    }
}

/** As high as the icons can get, or the slider would move away from the finger. */
@Composable
private fun IconPreview(catalog: Catalog, size: Dp) {
    BoxWithConstraints(Modifier.fillMaxWidth().clearAndSetSemantics {}) {
        val most = ICON_SIZES.last.dp
        val count = (maxWidth / (most + 8.dp)).toInt().coerceIn(1, PREVIEWED)
        Row(
            Modifier.fillMaxWidth().height(most),
            Arrangement.SpaceEvenly,
            Alignment.CenterVertically
        ) {
            val apps = (catalog.favorites + catalog.apps).distinctBy(App::key).take(count)
            for (app in apps) AppIcon(app, catalog.icons, size = size)
        }
    }
}

@Composable
private fun IconPacks(catalog: Catalog, launcher: Launcher) {
    val packs =
        buildList {
            if (hasThemedIcons) add(THEMED_ICONS to stringResource(R.string.icons_themed))
            catalog.iconPacks.mapTo(this) { it.packageName to it.label }
        }
    // Some may have been removed.
    val sources =
        catalog.preferences.iconSources.filter { pack -> packs.any { it.first == pack } }
    val chosen = sources.firstOrNull()
    val apps = catalog.apps.mapNotNull { it.installed as? InstalledApp }
    // An empty line until it is counted, or the rows would jump.
    val covered by
        produceState(emptyMap<String, Set<String>>(), catalog.iconPacks) {
            for ((pack) in packs) value += pack to catalog.icons.coveredBy(pack, apps)
        }
    Choices(
        listOf(null to stringResource(R.string.icons_own)) + packs,
        chosen,
        { pack ->
            val others = catalog.preferences.moreIconPacks
            launcher.setIconSources(pack?.let { listOf(it) + (others - it) }.orEmpty())
        },
        summaries =
            packs.associate { (pack) ->
                val count = covered[pack]?.size
                val text = count?.let { stringResource(R.string.icons_covered, it, apps.size) }
                pack to text.orEmpty()
            }
    )
    Note(stringResource(R.string.icons_summary))
    if (chosen != null && packs.size > 1) {
        MorePacks(packs.filter { it.first != chosen }, sources, covered, launcher::setIconSources)
    }
    // Icon packs have shapes of their own.
    if (chosen == null || chosen == THEMED_ICONS) {
        ShapeChoices(catalog.preferences.iconShape, launcher::setIconShape)
    }
}

/** Where icons come from that the first of the [sources] lacks. */
@Composable
private fun MorePacks(
    packs: List<Pair<String, String>>,
    sources: List<String>,
    covered: Map<String, Set<String>>,
    onChoose: (List<String>) -> Unit
) {
    Header(stringResource(R.string.icons_more_packs))
    Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
        packs.forEachIndexed { index, (pack, label) ->
            val place = sources.indexOf(pack)
            val before = if (place < 0) sources else sources.take(place)
            val missing = before.fold(covered[pack]) { left, other ->
                covered[other]?.let { left?.minus(it) }
            }
            SegmentedListItem(
                checked = place >= 0,
                onCheckedChange = { onChoose(if (it) sources + pack else sources - pack) },
                shapes = ListItemDefaults.segmentedShapes(index, packs.size),
                leadingContent = { PlaceMark(place) },
                supportingContent = {
                    val count = missing?.size
                    Text(count?.let { stringResource(R.string.icons_added, it) }.orEmpty())
                },
                colors = itemColors()
            ) { Text(label) }
        }
    }
    Note(stringResource(R.string.icons_more_packs_summary))
}

/** @param place Which one it is, from 0, or less than that if it isn't in use. */
@Composable
private fun PlaceMark(place: Int) {
    val colors = MaterialTheme.colorScheme
    val isUsed = place >= 0
    Box(
        Modifier
            .size(24.dp)
            .background(if (isUsed) colors.primary else Color.Transparent, CircleShape)
            .border(2.dp, if (isUsed) colors.primary else colors.onSurfaceVariant, CircleShape),
        Alignment.Center
    ) {
        if (isUsed) {
            Text(
                "${place + 1}",
                color = colors.onPrimary,
                style = MaterialTheme.typography.labelMedium
            )
        }
    }
}

/** Leads to the apps that don't go by these settings. */
@Composable
private fun OwnIcons(catalog: Catalog, onOpenChanged: () -> Unit) {
    val count = catalog.preferences.customizations.values.count { it.icon != null }
    if (count > 0) {
        LinkRow(
            title = stringResource(R.string.changed_apps),
            onClick = onOpenChanged,
            modifier = Modifier.padding(top = 24.dp),
            summary = stringResource(R.string.icons_changed_count, count)
        )
    }
    Note(stringResource(R.string.icons_single, stringResource(R.string.name_and_letters)))
}

@Composable
private fun IconSize(catalog: Catalog, launcher: Launcher, size: SliderState) {
    val preferences = catalog.preferences
    val isTablet = LocalConfiguration.current.isTablet
    val suited = suitedIcon(isTablet, preferences.grid)
    val known =
        if (isTablet) {
            listOf(Mark(76, "iPad"))
        } else {
            listOf(Mark(ANDROID_ICON, "Android"), Mark(60, "iPhone"))
        }
    NumberSlider(
        title = stringResource(R.string.icon_size),
        state = size,
        range = ICON_SIZES,
        onChoose = { chosen -> launcher.setIcon(chosen.takeIf { it != suited }) },
        modifier = Modifier.padding(top = 24.dp),
        unit = " dp",
        marks =
            listOf(Mark(suited)) +
                known.filter { it.value != suited },
        notes = {
            if (preferences.grid) {
                for (isSideways in waysToHold(preferences)) {
                    HomeRow(preferences, launcher, size.number, isSideways)
                }
            }
            val room =
                waysToHold(preferences).minOf {
                    listIconRoom(preferences, listGridColumns(catalog, it), it)
                }
            if (preferences.listLayout != ListLayoutChoice.LIST && size.number.dp > room) {
                SliderNote(stringResource(R.string.icons_list_room, room.value.toInt()))
            }
        }
    )
}

/** What an [icon] of that size does to the grid on the home screen. */
@Composable
private fun HomeRow(preferences: Preferences, launcher: Launcher, icon: Int, isSideways: Boolean) {
    val sized = preferences.copy(icon = icon)
    val width = homeAppsWidth(sized, isSideways)
    val columns = columnsIn(sized, width, isSideways)
    val room = iconRoom(columns, width)
    val way = wayName(isSideways).takeIf { turnsHome(sized) }
    val text = if (room < icon.dp) {
        stringResource(R.string.icons_room, columns, room.value.toInt())
    } else {
        stringResource(R.string.icons_row, columns)
    }
    SliderNote(listOfNotNull(way, text).joinToString("\n"))
    if (room >= icon.dp) return
    val fewer = columnsOn(width).filter { it < columns && iconRoom(it, width) >= icon.dp }
    if (fewer.isEmpty()) return
    val suited = suitedColumns(sized, width)
    TextButton({
        launcher.setFit(isSideways) { copy(columns = fewer.last().takeIf { it != suited }) }
    }) { Text(stringResource(R.string.icons_fewer, fewer.last())) }
}

/** Shapes are easier to tell by sight than by name. */
@Composable
private fun ShapeChoices(chosen: IconShape, onChoose: (IconShape) -> Unit) {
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
                    Row(Modifier.height(IntrinsicSize.Min)) {
                        for ((shape, name) in row) {
                            ShapeChoice(
                                shape = shape,
                                name = name,
                                isChosen = shape == chosen,
                                onChoose = { onChoose(shape) },
                                modifier = Modifier.weight(1f).fillMaxHeight()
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

private const val PREVIEWED = 4

/** The least for a shape with its name, in heights of its letters. */
private const val SHAPE_WIDTH = 7.4f
