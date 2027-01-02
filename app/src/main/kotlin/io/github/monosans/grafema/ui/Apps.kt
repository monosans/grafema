package io.github.monosans.grafema.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateValueAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.zIndex
import io.github.monosans.grafema.data.App
import io.github.monosans.grafema.data.Catalog
import io.github.monosans.grafema.data.Icons
import io.github.monosans.grafema.data.Preferences
import io.github.monosans.grafema.data.isTablet
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.filterNotNull

/**
 * The apps on the home screen, one below the other or in a grid. They glide to their
 * new places when the order changes.
 *
 * @param mover Lets the user change the order instead of opening the apps.
 * @param columns How many stand side by side, or null for as many as fit.
 * @param carried What a finger takes along. The [mover] is for the same app then.
 * @param isAtBottom Whether the last row stays where it is when there are more rows or fewer.
 */
@Composable
fun Apps(
    apps: List<App>,
    catalog: Catalog,
    color: Color,
    onOpen: (App) -> Unit,
    onMenu: (App) -> Unit,
    modifier: Modifier = Modifier,
    mover: Mover? = null,
    columns: Int? = null,
    carried: Carried? = null,
    isAtBottom: Boolean = false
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
        GlidingApps(
            apps = apps,
            cells = cells,
            shrink = grid,
            modifier =
                Modifier
                    .dragWith(mover.takeIf { carried == null }, cells)
                    .makesWayFor(carried, mover, cells),
            isAtBottom = isAtBottom,
            isQuick = mover != null,
            extra = { mover?.let { KeepInSight(cells.placeOf(it.index), cells) } }
        ) { app, isGone, modifier ->
            val press = { if (mover == null) onOpen(app) else mover.onPick(app) }
            val click = press.takeUnless { isGone }
            val hold = { if (mover == null) onMenu(app) else mover.onPick(app) }
            val taken = carried?.takeIf { app.key == mover?.key }
            val looks = if (mover == null) modifier else modifier.lookOf(app, mover, taken)
            val onIconPlaced =
                taken?.let { { icon: LayoutCoordinates -> it.slot = icon.boundsWithoutClip() } }
            if (grid) {
                AppTile(app, icons, iconSize, color, click, hold, looks, hasName, onIconPlaced)
            } else {
                AppRow(app, icons, color, click, hold, looks, onIconPlaced = onIconPlaced)
            }
        }
    }
}

/**
 * Apps in [cells]. They glide to their new places when others come or go, and those that go fade
 * where they were.
 *
 * @param shrink Whether they also get smaller then.
 * @param isAtBottom Whether the last row stays where it is when there are more rows or fewer.
 * @param isQuick Whether they have to keep up with a finger.
 * @param extra What else is there, with places from the top.
 * @param content An app, which can't be touched any more once it has gone.
 */
@Composable
fun GlidingApps(
    apps: List<App>,
    cells: AppCells,
    shrink: Boolean,
    modifier: Modifier = Modifier,
    isAtBottom: Boolean = false,
    isQuick: Boolean = false,
    extra: @Composable () -> Unit = {},
    content: @Composable (app: App, isGone: Boolean, modifier: Modifier) -> Unit
) {
    val leaving = remember { LeavingApps() }
    val rows = glidingRows(cells.rowsOf(apps.size))
    Box(modifier.width(cells.total).heightAtLeast { cells.height * rows.value }) {
        for (placed in leaving.with(apps)) {
            val app = placed.app
            key(app.key) {
                val top = cells.placeOf(placed.index)
                val below = cells.height * (cells.rowsOf(placed.count) - 1)
                val target = if (isAtBottom) top.copy(y = top.y - below) else top
                val stiffness = if (isQuick) Spring.StiffnessMedium else GLIDE_STIFFNESS
                val place =
                    animateValueAsState(
                        placed.goneAt ?: target,
                        DpOffset.VectorConverter,
                        if (placed.isGone) snap() else spring(stiffness = stiffness),
                        DpOffset(0.1.dp, 0.1.dp)
                    )
                placed.place = place
                val presence =
                    animateFloatAsState(if (placed.isGone) 0f else 1f) {
                        placed.hasFaded = it == 0f
                    }
                content(
                    app,
                    placed.isGone,
                    Modifier
                        .align(if (isAtBottom) Alignment.BottomStart else Alignment.TopStart)
                        .offset { IntOffset(place.value.x.roundToPx(), place.value.y.roundToPx()) }
                        .size(cells.width, cells.height)
                        .then(
                            if (placed.isGone) Modifier.fades(presence::value, shrink) else Modifier
                        )
                )
            }
        }
        extra()
    }
}

/** Without [onClick] a touch goes to what lies below. */
fun Modifier.pressable(onClick: (() -> Unit)?, onLongClick: () -> Unit): Modifier =
    if (onClick == null) this else combinedClickable(onClick = onClick, onLongClick = onLongClick)

/** Ends the last moments of an app that has gone. It is only a picture by then. */
fun Modifier.fades(presence: () -> Float, shrink: Boolean): Modifier =
    clearAndSetSemantics {}.graphicsLayer {
        alpha = presence()
        if (shrink) {
            scaleX = lerp(GONE_SIZE, 1f, presence())
            scaleY = scaleX
        }
    }

/** @property count How many there were when it had this [index]. */
private class PlacedApp(val app: App, val index: Int, val count: Int) {
    /** Where it is drawn, maybe on its way. */
    lateinit var place: State<DpOffset>

    /** Where it was drawn when it went. */
    var goneAt: DpOffset? = null
        private set

    val isGone get() = goneAt != null

    var hasFaded by mutableStateOf(false)

    fun leave() {
        if (!isGone) goneAt = Snapshot.withoutReadObservation { place.value }
    }
}

/** Remembers the apps that have just gone, until they have faded. */
private class LeavingApps {
    private var shown = emptyList<PlacedApp>()

    /** All that show now that these are the [apps]. They come last, in front of those that go. */
    fun with(apps: List<App>): List<PlacedApp> {
        val keys = apps.mapTo(mutableSetOf(), App::key)
        val gone = shown.filter { it.app.key !in keys && !it.hasFaded }
        gone.forEach(PlacedApp::leave)
        shown = gone + apps.mapIndexed { index, app -> PlacedApp(app, index, apps.size) }
        return shown
    }
}

/** The number of [rows] of apps, on its way to another one at the pace of the apps themselves. */
@Composable
fun glidingRows(rows: Int): State<Float> = animateFloatAsState(
    rows.toFloat(),
    spring(stiffness = GLIDE_STIFFNESS),
    visibilityThreshold = 0.001f
)

/** Like the usual one, but a [height] that changes with each frame composes nothing anew. */
fun Modifier.heightAtLeast(height: () -> Dp): Modifier = layout { measurable, constraints ->
    val least = height().roundToPx().coerceIn(constraints.minHeight, constraints.maxHeight)
    val placeable = measurable.measure(constraints.copy(minHeight = least))
    layout(placeable.width, placeable.height) { placeable.place(0, 0) }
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

/**
 * The app that moves stands out from the others.
 *
 * @param taken The app itself in the hand, which leaves only a trace here.
 */
@Composable
@ReadOnlyComposable
private fun Modifier.lookOf(app: App, mover: Mover, taken: Carried?): Modifier {
    val isMoving = app.key == mover.key
    val plate = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
    return zIndex(if (isMoving) 1f else 0f)
        .semantics { selected = isMoving }
        .then(
            if (isMoving) Modifier.clip(MaterialTheme.shapes.large).background(plate) else Modifier
        ).then(
            if (taken == null) {
                Modifier
            } else {
                Modifier.graphicsLayer { alpha = 1f - (1f - TRACE) * taken.share }
            }
        )
}

/**
 * Takes the picked app along with a finger that begins on it or has held it to pick it. A finger on
 * the others still scrolls.
 */
@Composable
private fun Modifier.dragWith(mover: Mover?, cells: AppCells): Modifier {
    val currentMover by rememberUpdatedState(mover)
    val haptics = LocalHapticFeedback.current
    val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
    return pointerInput(cells, isLtr) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, PointerEventPass.Initial)
            val start = leaves(down) ?: return@awaitEachGesture
            val first = cells.indexAt(down.position, size.width, isLtr, this)
            if (first != currentMover?.index) return@awaitEachGesture
            start.consume()
            var last = first
            while (true) {
                val change = nextOf(down) ?: break
                change.consume()
                val mover = currentMover ?: continue
                val cell =
                    cells
                        .indexAt(change.position, size.width, isLtr, this)
                        .coerceAtMost(mover.apps.lastIndex)
                if (cell == last) continue
                last = cell
                haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
                mover.onMove(cell)
            }
            currentMover?.onSave()
        }
    }
}

/** Has the app that a finger [carried] here stand below that finger. */
@Composable
private fun Modifier.makesWayFor(carried: Carried?, mover: Mover?, cells: AppCells): Modifier {
    if (carried == null || mover == null) return this
    val currentMover by rememberUpdatedState(mover)
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
    var bounds by remember { mutableStateOf<Rect?>(null) }
    LaunchedEffect(carried, cells, density, isLtr) {
        snapshotFlow {
            bounds?.takeUnless { carried.isDropped }?.let {
                cells.indexAt(carried.at - it.topLeft, it.width.roundToInt(), isLtr, density)
            }
        }.filterNotNull().collect { wanted ->
            val cell = wanted.coerceAtMost(currentMover.apps.lastIndex)
            if (cell == currentMover.index) return@collect
            haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
            currentMover.onMove(cell)
        }
    }
    return onGloballyPositioned { bounds = it.boundsWithoutClip() }
}

/**
 * Where the apps are.
 *
 * @property side What is free on either side.
 */
data class AppCells(
    val columns: Int,
    val total: Dp,
    val height: Dp,
    private val side: Dp = if (columns > 1) GRID_PADDING else 0.dp
) {
    val width = (total - side * 2) / columns

    fun rowsOf(count: Int): Int = (count + columns - 1) / columns

    fun placeOf(index: Int) = DpOffset(side + width * (index % columns), height * (index / columns))

    /** @param total How wide all of it is, in pixels like the [position]. */
    fun indexAt(position: Offset, total: Int, isLtr: Boolean, density: Density): Int =
        with(density) {
            val x = if (isLtr) position.x else total - position.x
            val column = ((x.toDp() - side) / width).toInt().coerceIn(0, columns - 1)
            val row = (position.y.toDp() / height).toInt().coerceAtLeast(0)
            row * columns + column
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

/** The same while they glide to their places. */
@Composable
fun glidingAppsHeight(count: Int, catalog: Catalog, width: Dp): () -> Dp {
    val columns = columnsIn(catalog.preferences, width)
    val row = appsHeight(1, catalog, width)
    val rows = glidingRows((count + columns - 1) / columns)
    return { row * rows.value }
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

/**
 * @param hasName Whether its name stands below the icon for all to see.
 * @param onIconPlaced Gets to know where the icon is whenever that changes.
 * @param onClick Null for one that can't be touched.
 */
@Composable
fun AppTile(
    app: App,
    icons: Icons,
    size: Dp,
    color: Color,
    onClick: (() -> Unit)?,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    hasName: Boolean = true,
    onIconPlaced: ((LayoutCoordinates) -> Unit)? = null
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
            .pressable(onClick, onLongClick)
            .then(description)
            .padding(TILE_PADDING, TILE_GAP / 2),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        AppIcon(app, icons, onIconPlaced?.let(Modifier::onGloballyPositioned) ?: Modifier, size)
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

/** How fast apps close a gap: slow enough to see what goes where. A lazy list does it like that. */
const val GLIDE_STIFFNESS = Spring.StiffnessMediumLow

/** How large an app is when it is gone, as a share of its size. */
private const val GONE_SIZE = 0.7f

/** How much of an app shows in the place it would take. */
private const val TRACE = 0.4f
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
