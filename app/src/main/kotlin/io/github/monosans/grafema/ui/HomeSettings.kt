package io.github.monosans.grafema.ui

import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import io.github.monosans.grafema.R
import io.github.monosans.grafema.data.App
import io.github.monosans.grafema.data.Catalog
import io.github.monosans.grafema.data.Launcher
import io.github.monosans.grafema.data.Place
import io.github.monosans.grafema.data.Preferences
import io.github.monosans.grafema.data.Widget
import io.github.monosans.grafema.data.isTablet

/** Everything on the home screen. */
@Composable
fun HomeSettings(
    catalog: Catalog,
    launcher: Launcher,
    onOpenClock: () -> Unit,
    onOpenApps: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val preferences = catalog.preferences
    val previewState = rememberPreviewState(preferences)
    val rotate = { rotates: Boolean ->
        launcher.setRotate(rotates)
        previewState.isSideways = rotates
    }
    Page(
        title = stringResource(R.string.home_screen),
        onBack = onBack,
        modifier = modifier,
        preview = {
            ScreenPreview(preferences, previewState) {
                HomeMiniature(catalog, launcher, it)
            }
        },
        previewState = previewState,
        onResize = launcher::setPreviewSize
    ) {
        val context = LocalContext.current
        // A tablet always rotates.
        val isPhone = !LocalConfiguration.current.isTablet
        val count = if (isPhone) 4 else 3
        LinkRow(
            title = stringResource(R.string.home_apps),
            shapes = ListItemDefaults.segmentedShapes(0, count),
            onClick = onOpenApps
        )
        LinkRow(
            title = stringResource(R.string.clock),
            summary = stringResource(R.string.clock_summary),
            shapes = ListItemDefaults.segmentedShapes(1, count),
            onClick = onOpenClock
        )
        LinkRow(
            title = stringResource(R.string.wallpaper),
            shapes = ListItemDefaults.segmentedShapes(2, count),
            onClick = { context.tryStart(context.wallpaperChooser()) }
        )
        if (isPhone) {
            Toggle(
                title = stringResource(R.string.rotate),
                summary = stringResource(R.string.rotate_summary),
                checked = preferences.rotate,
                onChange = rotate,
                shapes = ListItemDefaults.segmentedShapes(3, count)
            )
        }
        Header(stringResource(R.string.apps))
        val layouts =
            listOf(
                false to stringResource(R.string.layout_list),
                true to stringResource(R.string.layout_grid)
            )
        Segments(layouts, preferences.grid, launcher::setGrid)
        if (preferences.grid) {
            Header(stringResource(R.string.columns))
            val turns = turnsHome(preferences)
            for (isSideways in listOf(false, true)) {
                val isChangeable = turns || !isSideways
                Caption(wayName(isSideways))
                ColumnChoices(preferences, isSideways, isChangeable) { columns ->
                    launcher.setFit(isSideways) { copy(columns = columns) }
                    previewState.isSideways = isSideways
                }
                if (isSideways) TurnOffer(!isChangeable, onTurn = { rotate(true) })
            }
            StarNote()
            Toggle(
                title = stringResource(R.string.grid_names),
                checked = preferences.gridNames,
                onChange = launcher::setGridNames,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
        if (!isPhone) {
            val place = homeLayout(preferences).apps
            PlaceChoices(stringResource(R.string.rail_position), place, launcher::setPlace)
        }
        WidgetSettings(catalog, launcher)
    }
}

/** Which apps are on the home screen and in what order. */
@Composable
fun HomeAppsSettings(
    catalog: Catalog,
    launcher: Launcher,
    onAddApps: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    Page(stringResource(R.string.home_apps), onBack, modifier) {
        AppsOnHome(catalog, launcher)
        LinkRow(
            title = stringResource(R.string.add_apps),
            modifier = Modifier.padding(top = 8.dp),
            onClick = onAddApps
        )
    }
}

/**
 * How many apps are in a row, and what else that changes.
 *
 * @param onChoose Gets null for what suits the screen, which goes on following it.
 */
@Composable
private fun ColumnScope.ColumnChoices(
    preferences: Preferences,
    isSideways: Boolean,
    enabled: Boolean,
    onChoose: (Int?) -> Unit
) {
    val width = homeAppsWidth(preferences, isSideways)
    val columns = columnsIn(preferences, width, isSideways)
    val suited = suitedColumns(preferences, width)
    val icon = iconSize(preferences)
    val room = iconRoom(columns, width)
    val isCut = preferences.gridNames && columns > suited && !hasNameRoom(columns, width)
    val notes =
        listOfNotNull(
            stringResource(R.string.row_icons, icon.value.toInt(), room.value.toInt())
                .takeIf { room < icon },
            stringResource(R.string.row_names).takeIf { isCut },
            stringResource(R.string.row_names_off).takeIf { isCut }
        )
    RowChoices(columnsOn(width), columns, suited, notes, onChoose, enabled)
}

@Composable
fun PlaceChoices(title: String, place: Place, onChoose: (Place) -> Unit) {
    Header(title)
    Segments(placeNames(), place, onChoose)
}

/** In the order they are on the screen. */
@Composable
fun placeNames(): List<Pair<Place, String>> {
    val left = stringResource(R.string.rail_left)
    val right = stringResource(R.string.rail_right)
    val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
    return listOf(
        Place.START to if (isLtr) left else right,
        Place.CENTER to stringResource(R.string.place_center),
        Place.END to if (isLtr) right else left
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

/** The apps the way they are on the home screen. A tap picks the one to move or remove. */
@Composable
private fun ColumnScope.AppsOnHome(catalog: Catalog, launcher: Launcher) {
    if (catalog.favorites.isEmpty()) return
    var moving by rememberSaveable { mutableStateOf<String?>(null) }
    val mover = rememberMover(catalog, launcher, moving) { moving = it }
    val width = homeAppsWidth(catalog.preferences)
    val columns = columnsIn(catalog.preferences, width)
    Surface(
        Modifier.fillMaxWidth(),
        MaterialTheme.shapes.extraLarge,
        MaterialTheme.colorScheme.surfaceBright
    ) {
        Apps(
            apps = mover?.apps ?: catalog.favorites,
            catalog = catalog,
            color = MaterialTheme.colorScheme.onSurface,
            onOpen = { moving = it.key },
            onMenu = { moving = it.key },
            onTake = { moving = it.key },
            onDrop = {},
            modifier =
                Modifier
                    .padding(vertical = 8.dp)
                    .wrapContentWidth()
                    .width(width),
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
    if (preferences.widgets.isNotEmpty()) Note(stringResource(R.string.widgets_summary))
    Header(stringResource(R.string.widget_page))
    WidgetRows(preferences.asideWidgets, launcher, isAside = true)
    Note(stringResource(R.string.widget_page_summary))
}

@Composable
private fun WidgetRows(widgets: List<Widget>, launcher: Launcher, isAside: Boolean) {
    val context = LocalContext.current
    var moved by remember { mutableStateOf<Int?>(null) }
    widgets.forEachIndexed { index, widget ->
        key(widget.id) {
            val name =
                remember {
                    launcher.widgets.infoOf(widget.id)?.loadLabel(context.packageManager)
                }
            val current by animateFloatAsState(index.toFloat())
            EditRow(
                name = name ?: stringResource(R.string.widget_gone),
                position = index,
                count = widgets.size + 1,
                onMove = {
                    moved = widget.id
                    launcher.swapWidgets(widget, widgets[index + it])
                },
                onRemove = { launcher.removeWidget(widget) },
                modifier =
                    Modifier
                        // It passes in front of the one it changes places with.
                        .zIndex(if (widget.id == moved) 1f else 0f)
                        .graphicsLayer {
                            val row = size.height + ListItemDefaults.SegmentedGap.toPx()
                            translationY = (current - index) * row
                        }
            )
        }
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
    onRemove: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier,
        shape = ListItemDefaults.segmentedShapes(position, count).shape,
        color = MaterialTheme.colorScheme.surfaceBright
    ) {
        Row(
            Modifier.padding(16.dp, 8.dp, 4.dp, 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                name,
                Modifier.weight(1f).padding(end = 12.dp),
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
