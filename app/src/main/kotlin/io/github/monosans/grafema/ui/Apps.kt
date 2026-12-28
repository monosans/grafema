package io.github.monosans.grafema.ui

import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateValueAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import io.github.monosans.grafema.data.App
import io.github.monosans.grafema.data.Catalog
import io.github.monosans.grafema.data.Icons
import io.github.monosans.grafema.data.Preferences
import io.github.monosans.grafema.data.isTablet

/**
 * The apps on the home screen, one below the other or in a grid. They glide to their
 * new places when the order changes.
 *
 * @param onTake Gets an app that a finger has held and now takes elsewhere.
 * @param onDrop Is called when that lets go. The order is on its way to be saved then.
 * @param mover Lets the user change the order instead of opening the apps.
 * @param columns How many stand side by side, or null for as many as fit.
 */
@Composable
fun Apps(
    apps: List<App>,
    catalog: Catalog,
    color: Color,
    onOpen: (App) -> Unit,
    onMenu: (App) -> Unit,
    onTake: (App) -> Unit,
    onDrop: () -> Unit,
    modifier: Modifier = Modifier,
    mover: Mover? = null,
    columns: Int? = null
) {
    val grid = catalog.preferences.grid
    val icons = catalog.icons
    val hasName = catalog.preferences.gridNames
    BoxWithConstraints(modifier) {
        val count = columns ?: columnsIn(catalog.preferences, maxWidth)
        val width = minOf(maxWidth, if (grid) gridWidth(count) else MAX_LIST)
        // Many columns on a narrow screen leave less than the icons ask for.
        val iconSize = minOf(icons.size.dp, iconRoom(count, maxWidth))
        val cells = AppCells(count, width, appHeight(catalog, iconSize))
        val drag = if (mover == null) Modifier else Modifier.dragWith(mover, cells)
        Box(
            Modifier
                .size(width, cells.height * cells.rowsOf(apps.size))
                .takesHeld(apps, mover, cells, onTake, onDrop)
                .then(drag)
        ) {
            apps.forEachIndexed { index, app ->
                key(app.key) {
                    val place by animateValueAsState(cells.placeOf(index), DpOffset.VectorConverter)
                    val modifier =
                        Modifier
                            .offset { IntOffset(place.x.roundToPx(), place.y.roundToPx()) }
                            .size(cells.width, cells.height)
                    val click = { if (mover == null) onOpen(app) else mover.onPick(app) }
                    val hold = { if (mover == null) onMenu(app) else mover.onPick(app) }
                    val looks = if (mover == null) modifier else modifier.lookOf(app, mover)
                    if (grid) {
                        AppTile(app, icons, iconSize, color, click, hold, looks, hasName)
                    } else {
                        AppRow(app, icons, color, click, hold, looks)
                    }
                }
            }
            mover?.let { KeepInSight(cells.placeOf(it.index), cells) }
        }
    }
}

/** Scrolls to the app that moves. */
@Composable
private fun KeepInSight(place: DpOffset, cells: AppCells) {
    val requester = remember { BringIntoViewRequester() }
    Spacer(
        Modifier
            .offset(place.x, place.y)
            .size(cells.width, cells.height)
            .bringIntoViewRequester(requester)
    )
    LaunchedEffect(place) { requester.bringIntoView() }
}

/** The app that moves stands out from the others. */
@Composable
private fun Modifier.lookOf(app: App, mover: Mover): Modifier {
    val isMoving = app.key == mover.key
    val plate = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
    return zIndex(if (isMoving) 1f else 0f)
        .semantics { selected = isMoving }
        .then(
            if (isMoving) Modifier.clip(MaterialTheme.shapes.large).background(plate) else Modifier
        )
}

/** Only the picked app follows a finger, so that a finger on the others still scrolls. */
@Composable
private fun Modifier.dragWith(mover: Mover, cells: AppCells): Modifier {
    val currentMover by rememberUpdatedState(mover)
    val haptics = LocalHapticFeedback.current
    val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
    return pointerInput(cells, isLtr) {
        awaitEachGesture {
            fun cellAt(position: Offset): Int {
                val x = if (isLtr) position.x else size.width - position.x
                return cells.indexAt(x.toDp(), position.y.toDp(), currentMover.apps.size)
            }

            val down = awaitFirstDown(requireUnconsumed = false)
            if (cellAt(down.position) != currentMover.index) return@awaitEachGesture
            val start =
                awaitTouchSlopOrCancellation(down.id) { change, _ -> change.consume() }
                    ?: return@awaitEachGesture
            var last = currentMover.index
            drag(start.id) {
                it.consume()
                val cell = cellAt(it.position)
                if (cell == last) return@drag
                last = cell
                haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
                currentMover.onMove(cell)
            }
            currentMover.onSave()
        }
    }
}

/** Takes an app along with the finger that has held it, without a stop at its menu. */
@Composable
private fun Modifier.takesHeld(
    apps: List<App>,
    mover: Mover?,
    cells: AppCells,
    onTake: (App) -> Unit,
    onDrop: () -> Unit
): Modifier {
    val currentApps by rememberUpdatedState(apps)
    val currentMover by rememberUpdatedState(mover)
    val currentOnTake by rememberUpdatedState(onTake)
    val currentOnDrop by rememberUpdatedState(onDrop)
    val haptics = LocalHapticFeedback.current
    val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
    return pointerInput(cells, isLtr) {
        fun cellAt(position: Offset): Int {
            val x = if (isLtr) position.x else size.width - position.x
            return cells.indexAt(x.toDp(), position.y.toDp(), Int.MAX_VALUE)
        }
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, PointerEventPass.Final)
            val first = cellAt(down.position)
            val app = currentApps.getOrNull(first) ?: return@awaitEachGesture
            if (app.key == currentMover?.key || !isHeld(down)) return@awaitEachGesture
            // The menu is open now. The app itself would take the finger for its own.
            if (!leaves(down)) return@awaitEachGesture
            currentOnTake(app)
            try {
                var last = first
                while (true) {
                    val change = nextOf(down) ?: break
                    change.consume()
                    val mover = currentMover?.takeIf { it.key == app.key } ?: continue
                    val cell = cellAt(change.position).coerceAtMost(mover.apps.lastIndex)
                    if (cell == last) continue
                    last = cell
                    haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
                    mover.onMove(cell)
                }
                currentMover?.takeIf { it.key == app.key }?.onSave()
            } finally {
                currentOnDrop()
            }
        }
    }
}

/** Whether the finger stays where it came [down] for as long as a long press takes. */
private suspend fun AwaitPointerEventScope.isHeld(down: PointerInputChange): Boolean =
    withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
        while (true) {
            val change = nextOf(down, PointerEventPass.Final) ?: break
            if (change.isConsumed || isAway(change, down)) break
        }
    } == null

/** Whether the finger goes elsewhere before it lets go. */
private suspend fun AwaitPointerEventScope.leaves(down: PointerInputChange): Boolean {
    while (true) {
        val change = nextOf(down) ?: return false
        if (isAway(change, down)) return true
    }
}

private fun AwaitPointerEventScope.isAway(change: PointerInputChange, down: PointerInputChange) =
    (change.position - down.position).getDistance() > viewConfiguration.touchSlop

/** What the finger does next, or null when it lets go. */
private suspend fun AwaitPointerEventScope.nextOf(
    down: PointerInputChange,
    pass: PointerEventPass = PointerEventPass.Initial
): PointerInputChange? =
    awaitPointerEvent(pass).changes.find { it.id == down.id }?.takeIf { it.pressed }

/** Where the apps are. */
private data class AppCells(val columns: Int, val total: Dp, val height: Dp) {
    private val side = if (columns > 1) GRID_PADDING else 0.dp
    val width = (total - side * 2) / columns

    fun rowsOf(count: Int): Int = (count + columns - 1) / columns

    fun placeOf(index: Int) = DpOffset(side + width * (index % columns), height * (index / columns))

    fun indexAt(x: Dp, y: Dp, count: Int): Int {
        val column = ((x - side) / width).toInt().coerceIn(0, columns - 1)
        val row = (y / height).toInt().coerceAtLeast(0)
        return (row * columns + column).coerceAtMost(count - 1)
    }
}

/** How high [count] apps get in [Apps] of this [width]. */
@Composable
@ReadOnlyComposable
fun appsHeight(count: Int, catalog: Catalog, width: Dp): Dp {
    val columns = columnsIn(catalog.preferences, width)
    val iconSize = minOf(catalog.icons.size.dp, iconRoom(columns, width))
    return appHeight(catalog, iconSize) * ((count + columns - 1) / columns)
}

@Composable
@ReadOnlyComposable
private fun appHeight(catalog: Catalog, iconSize: Dp): Dp {
    if (!catalog.preferences.grid) return rowHeight(catalog.icons)
    return if (catalog.preferences.gridNames) tileHeight(iconSize) else iconSize + TILE_GAP
}

/** How high an icon with the name below it is. */
@Composable
@ReadOnlyComposable
fun tileHeight(iconSize: Dp): Dp {
    val name = with(LocalDensity.current) { nameStyle().lineHeight.toDp() }
    return iconSize + NAME_GAP + name + TILE_GAP
}

/** The narrowest an icon with its name gets. */
@Composable
@ReadOnlyComposable
fun minTileWidth(iconSize: Dp): Dp = maxOf(minNameWidth(), iconSize + TILE_GAP)

/** Large text takes more. */
@Composable
@ReadOnlyComposable
fun minNameWidth(): Dp {
    val name = if (LocalConfiguration.current.isTablet) MIN_TABLET_NAME else MIN_NAME
    // Android enlarges small text more than large, so the size of the names themselves counts.
    val font = nameStyle().fontSize
    val scale = with(LocalDensity.current) { font.toDp() } / font.value.dp
    return name * scale
}

/** How many apps of the home screen stand side by side on that much of the [width]. */
@Composable
@ReadOnlyComposable
fun columnsIn(
    preferences: Preferences,
    width: Dp,
    isSideways: Boolean = isSideways(preferences)
): Int {
    if (!preferences.grid) return 1
    val chosen = preferences.fitOn(isSideways).columns
    return chosen?.coerceIn(columnsOn(width)) ?: suitedColumns(preferences, width)
}

/** With large text or icons there are fewer, so that more of the names fits. */
@Composable
@ReadOnlyComposable
fun suitedColumns(preferences: Preferences, width: Dp): Int {
    val tile = minTileWidth(iconSize(preferences))
    val fitting = ((minOf(width, maxGrid()) - GRID_PADDING * 2) / tile).toInt()
    return fitting.coerceIn(columnsOn(width))
}

/**
 * The numbers of columns to choose from: from those that leave twice the space a name needs to those
 * that are just wide enough for a finger.
 */
@Composable
@ReadOnlyComposable
fun columnsOn(width: Dp): IntRange {
    val least = (minOf(width, maxGrid()) / (minNameWidth() * 2)).toInt().coerceAtLeast(3)
    val most = ((width - GRID_PADDING * 2) / MIN_TOUCH).toInt()
    return least..most.coerceIn(least, MOST_COLUMNS)
}

/** The largest icons that many [columns] have space for. */
@Composable
@ReadOnlyComposable
fun iconRoom(columns: Int, width: Dp): Dp = cellWidth(columns, width) - TILE_PADDING * 2

/** Whether the names have as much space as they need. */
@Composable
@ReadOnlyComposable
fun hasNameRoom(columns: Int, width: Dp): Boolean = cellWidth(columns, width) >= minNameWidth()

@Composable
@ReadOnlyComposable
private fun cellWidth(columns: Int, width: Dp): Dp =
    (minOf(width, gridWidth(columns)) - GRID_PADDING * 2) / columns

@Composable
@ReadOnlyComposable
fun iconSize(preferences: Preferences): Dp =
    preferences.iconOn(LocalConfiguration.current.isTablet).dp

/** Many columns may take more of the screen than suits it, so that the names fit. */
@Composable
@ReadOnlyComposable
private fun gridWidth(columns: Int): Dp =
    maxOf(maxGrid(), minNameWidth() * columns + GRID_PADDING * 2)

@Composable
@ReadOnlyComposable
private fun maxGrid(): Dp = if (LocalConfiguration.current.isTablet) MAX_TABLET_GRID else MAX_GRID

@Composable
@ReadOnlyComposable
private fun nameStyle(): TextStyle = MaterialTheme.typography.run {
    // Between the sizes of Material, as on Android's own home screen.
    if (LocalConfiguration.current.isTablet) {
        labelLarge
    } else {
        labelMedium.copy(fontSize = 13.sp, lineHeight = 18.sp)
    }
}

/** @param hasName Whether its name stands below the icon for all to see. */
@Composable
fun AppTile(
    app: App,
    icons: Icons,
    size: Dp,
    color: Color,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    hasName: Boolean = true
) {
    val description = if (hasName) {
        Modifier
    } else {
        Modifier.semantics {
            text =
                AnnotatedString(app.name)
        }
    }
    Column(
        modifier
            .clip(MaterialTheme.shapes.large)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .then(description)
            .padding(TILE_PADDING, TILE_GAP / 2),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        AppIcon(app, icons, size = size)
        if (hasName) {
            Text(
                app.name,
                Modifier.padding(top = NAME_GAP),
                color = color,
                overflow = TextOverflow.Ellipsis,
                maxLines = 1,
                style = nameStyle().copy(shadow = shadowFor(color))
            )
        }
    }
}

val MAX_LIST = 420.dp
private val MAX_GRID = 640.dp
private val MAX_TABLET_GRID = 840.dp

/** For text of the usual size. */
private val MIN_NAME = 72.dp
private val MIN_TABLET_NAME = 100.dp
val TILE_GAP = 16.dp

/** What Android recommends for everything a finger has to hit. */
private val MIN_TOUCH = 48.dp
private const val MOST_COLUMNS = 12
val TILE_PADDING = 4.dp
private val NAME_GAP = 8.dp

/** Lines the icons up with the clock, more or less. */
private val GRID_PADDING = 8.dp
