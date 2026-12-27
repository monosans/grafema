package io.github.monosans.grafema.ui

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.monosans.grafema.R
import io.github.monosans.grafema.data.App
import io.github.monosans.grafema.data.Catalog
import io.github.monosans.grafema.data.Clock
import io.github.monosans.grafema.data.ClockWeight
import io.github.monosans.grafema.data.HomePlace
import io.github.monosans.grafema.data.LOCK_SCREEN_CLOCK
import io.github.monosans.grafema.data.Launcher
import io.github.monosans.grafema.data.Widget
import io.github.monosans.grafema.data.clockSizesOn
import io.github.monosans.grafema.data.columnsOn
import io.github.monosans.grafema.data.isTablet
import io.github.monosans.grafema.data.suitedClockSize

/** Everything on the home screen. */
@Composable
fun HomeSettings(
    catalog: Catalog,
    launcher: Launcher,
    onAddApps: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    Page(stringResource(R.string.home_screen), onBack, modifier) {
        val context = LocalContext.current
        // A tablet always rotates.
        val isPhone = !LocalConfiguration.current.isTablet
        val count = if (isPhone) 2 else 1
        LinkRow(
            title = stringResource(R.string.wallpaper),
            shapes = ListItemDefaults.segmentedShapes(0, count),
            onClick = { context.tryStart(context.wallpaperChooser()) }
        )
        if (isPhone) {
            Toggle(
                title = stringResource(R.string.rotate),
                summary = stringResource(R.string.rotate_summary),
                checked = catalog.preferences.rotate,
                onChange = launcher::setRotate,
                shapes = ListItemDefaults.segmentedShapes(1, count)
            )
        }
        val layout = homeLayout(catalog.preferences)
        ClockSettings(catalog.preferences.clock, layout.top, launcher::setClock)
        PlaceChoices(stringResource(R.string.place_top), layout.top, launcher::setTopPlace)
        Header(stringResource(R.string.apps))
        val layouts =
            listOf(
                false to stringResource(R.string.layout_list),
                true to stringResource(R.string.layout_grid)
            )
        Segments(layouts, catalog.preferences.grid, launcher::setGrid)
        if (catalog.preferences.grid) {
            Header(stringResource(R.string.columns))
            val range = columnsOn(isTablet = !isPhone)
            Segments(
                listOf(null to stringResource(R.string.columns_auto)) + range.map { it to "$it" },
                catalog.preferences.columns?.coerceIn(range),
                launcher::setColumns
            )
            Toggle(
                title = stringResource(R.string.grid_names),
                checked = catalog.preferences.gridNames,
                onChange = launcher::setGridNames,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
        if (!isPhone) {
            PlaceChoices(stringResource(R.string.rail_position), layout.apps, launcher::setPlace)
        }
        AppsOnHome(catalog, launcher)
        LinkRow(
            title = stringResource(R.string.add_apps),
            modifier = Modifier.padding(top = 8.dp),
            onClick = onAddApps
        )
        WidgetSettings(catalog, launcher)
    }
}

@Composable
private fun ColumnScope.PlaceChoices(
    title: String,
    place: HomePlace,
    onChoose: (HomePlace) -> Unit
) {
    Header(title)
    Segments(placeNames(), place, onChoose)
}

/** In the order they are on the screen. */
@Composable
fun placeNames(): List<Pair<HomePlace, String>> {
    val left = stringResource(R.string.rail_left)
    val right = stringResource(R.string.rail_right)
    val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
    return listOf(
        HomePlace.START to if (isLtr) left else right,
        HomePlace.CENTER to stringResource(R.string.place_center),
        HomePlace.END to if (isLtr) right else left
    )
}

/** All apps with a switch for each. */
@Composable
fun FavoritesSettings(
    catalog: Catalog,
    launcher: Launcher,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val favorites = catalog.favorites.map(App::key).toSet()
    LazyPage(stringResource(R.string.add_apps), onBack, modifier) {
        itemsIndexed(catalog.apps, { _, app -> app.key }) { index, app ->
            Toggle(
                title = app.name,
                checked = app.key in favorites,
                onChange = { launcher.setFavorite(app.key, it) },
                shapes = ListItemDefaults.segmentedShapes(index, catalog.apps.size),
                icon = { AppIcon(app, catalog.icons) }
            )
        }
    }
}

@Composable
private fun ColumnScope.ClockSettings(
    clock: Clock,
    place: HomePlace,
    onChange: (Clock.() -> Clock) -> Unit
) {
    Header(stringResource(R.string.clock))
    val isTablet = LocalConfiguration.current.isTablet
    val sizes = clockSizesOn(isTablet)
    val suited = suitedClockSize(isTablet)
    val size = rememberSliderState(clock.digits?.coerceIn(sizes) ?: suited, sizes)
    if (clock.time || clock.date) {
        HomeClock(
            clock.copy(digits = size.number),
            MaterialTheme.colorScheme.onSurface,
            Modifier.align(place.toAlignment()).padding(16.dp, 8.dp, 16.dp, 16.dp),
            place.toAlignment()
        )
    }
    Toggle(
        title = stringResource(R.string.show_time),
        checked = clock.time,
        onChange = { onChange { copy(time = it) } },
        shapes = ListItemDefaults.segmentedShapes(0, 2)
    )
    Toggle(
        title = stringResource(R.string.show_date),
        checked = clock.date,
        onChange = { onChange { copy(date = it) } },
        shapes = ListItemDefaults.segmentedShapes(1, 2)
    )
    if (clock.time) {
        NumberSlider(
            title = stringResource(R.string.digit_size),
            state = size,
            range = sizes,
            onChoose = { chosen -> onChange { copy(digits = chosen.takeIf { it != suited }) } },
            modifier = Modifier.padding(top = 8.dp),
            unit = " sp",
            marks =
                listOfNotNull(
                    Mark(64, stringResource(R.string.mark_clock_app)),
                    Mark(LOCK_SCREEN_CLOCK, stringResource(R.string.mark_lock_screen)),
                    Mark(suited, stringResource(R.string.recommended)).takeIf { isTablet }
                )
        )
    }
    if (clock.time || clock.date) {
        val weights =
            listOf(
                ClockWeight.LIGHT to stringResource(R.string.weight_light),
                ClockWeight.MEDIUM to stringResource(R.string.weight_medium),
                ClockWeight.BOLD to stringResource(R.string.weight_bold)
            )
        Segments(weights, clock.weight, { onChange { copy(weight = it) } })
    }
}

/** The apps the way they are on the home screen. A tap picks the one to move or remove. */
@Composable
private fun ColumnScope.AppsOnHome(catalog: Catalog, launcher: Launcher) {
    if (catalog.favorites.isEmpty()) return
    var moving by rememberSaveable { mutableStateOf<String?>(null) }
    val mover = rememberMover(catalog, launcher, moving) { moving = it }
    val columns = columnsIn(catalog, homeAppsWidth(catalog.preferences))
    Surface(
        Modifier.fillMaxWidth().padding(top = 16.dp),
        MaterialTheme.shapes.extraLarge,
        MaterialTheme.colorScheme.surfaceBright
    ) {
        Apps(
            apps = mover?.apps ?: catalog.favorites,
            catalog = catalog,
            color = MaterialTheme.colorScheme.onSurface,
            onOpen = { moving = it.key },
            onMenu = { moving = it.key },
            modifier =
                Modifier
                    .padding(vertical = 8.dp)
                    .wrapContentWidth()
                    .width(homeAppsWidth(catalog.preferences)),
            mover = mover,
            // A page is narrower than a tablet, but the rows are the same.
            columns = columns
        )
    }
    if (mover == null) {
        Note(stringResource(R.string.move_pick))
    } else {
        MovePanel(
            mover = mover,
            columns = columns,
            onDone = { moving = null },
            modifier = Modifier.padding(top = 8.dp),
            onRemove = {
                launcher.setFavorite(mover.key, false)
                moving = null
            }
        )
    }
}

@Composable
private fun ColumnScope.WidgetSettings(catalog: Catalog, launcher: Launcher) {
    val preferences = catalog.preferences
    Header(stringResource(R.string.widgets))
    WidgetRows(preferences.homeWidgets, launcher, isAside = false)
    if (preferences.homeWidgets.isNotEmpty()) {
        val heights =
            listOf(
                false to stringResource(R.string.under_clock),
                true to stringResource(R.string.above_apps)
            )
        Segments(heights, preferences.widgetsLow, launcher::setWidgetsLow)
    }
    if (preferences.widgets.isNotEmpty()) Note(stringResource(R.string.widgets_summary))
    Header(stringResource(R.string.widget_page))
    WidgetRows(preferences.asideWidgets, launcher, isAside = true)
    Note(stringResource(R.string.widget_page_summary))
}

@Composable
private fun WidgetRows(widgets: List<Widget>, launcher: Launcher, isAside: Boolean) {
    val context = LocalContext.current
    widgets.forEachIndexed { index, widget ->
        val name =
            remember(widget.id) {
                launcher.widgets.infoOf(widget.id)?.loadLabel(context.packageManager)
            }
        EditRow(
            name = name ?: stringResource(R.string.widget_gone),
            position = index,
            count = widgets.size + 1,
            onMove = { launcher.swapWidgets(widget, widgets[index + it]) },
            onRemove = { launcher.removeWidget(widget) }
        )
    }
    LinkRow(
        title = stringResource(R.string.add_widget),
        shapes = ListItemDefaults.segmentedShapes(widgets.size, widgets.size + 1),
        onClick = { context.tryStart(WidgetsActivity.intent(context, isAside)) }
    )
}

/**
 * @param count Rows in the group, the one that adds more included.
 * @param onMove Gets -1 to move up and 1 to move down.
 */
@Composable
private fun EditRow(
    name: String,
    position: Int,
    count: Int,
    onMove: (Int) -> Unit,
    onRemove: () -> Unit
) {
    Surface(
        shape = ListItemDefaults.segmentedShapes(position, count).shape,
        color = MaterialTheme.colorScheme.surfaceBright
    ) {
        Row(
            Modifier.padding(16.dp, 8.dp, 4.dp, 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                name,
                Modifier.weight(1f).padding(horizontal = 12.dp),
                overflow = TextOverflow.Ellipsis,
                maxLines = 1
            )
            IconButton({ onMove(-1) }, enabled = position > 0) {
                Icon(painterResource(R.drawable.ic_up), stringResource(R.string.move_up))
            }
            IconButton({ onMove(1) }, enabled = position < count - 2) {
                Icon(painterResource(R.drawable.ic_down), stringResource(R.string.move_down))
            }
            IconButton(onRemove) {
                Icon(painterResource(R.drawable.ic_close), stringResource(R.string.remove))
            }
        }
    }
}
