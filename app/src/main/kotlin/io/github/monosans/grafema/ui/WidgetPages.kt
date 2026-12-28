package io.github.monosans.grafema.ui

import android.view.ViewGroup
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateValueAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import io.github.monosans.grafema.R
import io.github.monosans.grafema.data.Catalog
import io.github.monosans.grafema.data.CellRange
import io.github.monosans.grafema.data.Place
import io.github.monosans.grafema.data.Widget
import io.github.monosans.grafema.data.WidgetFrame
import io.github.monosans.grafema.data.WidgetSizes
import io.github.monosans.grafema.data.Widgets
import kotlin.math.abs
import kotlinx.coroutines.launch

/**
 * The widgets, one below the other as long as the apps have enough space left. Otherwise they go on
 * pages to swipe through sideways, so that nothing but the apps ever scrolls up and down.
 *
 * @param place Where one that is narrower than the screen stands.
 * @param lack How much of the height open to the widgets the apps would need as well.
 */
@Composable
fun WidgetPages(
    catalog: Catalog,
    widgets: Widgets,
    state: HomeState,
    color: Color,
    place: Place,
    lack: Dp,
    modifier: Modifier = Modifier
) {
    val shown = catalog.preferences.homeWidgets
    if (shown.isEmpty()) return
    val sizes = rememberSizes(shown, widgets, catalog)
    BoxWithConstraints(modifier.widthIn(max = MAX_ROW).fillMaxWidth()) {
        if (maxHeight < LEAST_ROOM) return@BoxWithConstraints
        val width = maxWidth
        val sizeOf = shown.map(Widget::id).zip(sizes).toMap()
        val arrange = { order: List<Widget>, orderSizes: List<WidgetSizes> ->
            arrangedOnPages(order, orderSizes, maxHeight, lack, width, place)
        }
        val arranged = arrange(shown, sizes)
        val places = arranged.places
        val boxes = arranged.boxes
        val spots = arranged.spots
        val currentSpots = rememberGlidingSpots(shown, boxes, spots, width)
        val pager = rememberPagerState(state.widgetPage) { places.size }
        val area = state.homeWidgets
        SideEffect {
            area.room = arranged.most - WIDGET_GAP
            area.places = places
            area.spans = spansOf(spots, boxes)
            area.pagesFor =
                { order -> arrange(order.map(shown::get), order.map(sizes::get)).places }
            area.arrange = { order ->
                order.mapNotNull { sizeOf[it.id] }.takeIf { it.size == order.size }?.let {
                    arrange(order, it)
                }
            }
            area.pageInSight = { pager.currentPage.takeUnless { pager.isScrollInProgress } }
            area.turn = { isForth ->
                val page = pager.settledPage + if (isForth) 1 else -1
                (page in 0..<pager.pageCount).also { if (it) pager.animateScrollToPage(page) }
            }
            state.hasSpareHeight = arranged.spare > WIDGET_GAP
        }
        LaunchedEffect(pager) {
            snapshotFlow { pager.settledPage }.collect { state.widgetPage = it }
        }
        var known by remember { mutableIntStateOf(shown.size) }
        LaunchedEffect(shown.size) {
            // Otherwise a new widget could seem to be missing.
            if (shown.size > known && state.carried == null) {
                pager.animateScrollToPage(places.lastIndex)
            }
            known = shown.size
        }
        val menuPage = places.indexOfFirst { page ->
            page.flatten().any { shown[it].id == (state.menuWidget ?: state.movedWidget) }
        }
        LaunchedEffect(menuPage) {
            // A widget that gets higher or changes places may have to go on another page.
            if (menuPage >= 0) pager.animateScrollToPage(menuPage)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            HorizontalPager(
                pager,
                Modifier
                    .fillMaxWidth()
                    .height(arranged.height)
                    .onGloballyPositioned { area.bounds = it.boundsWithoutClip() },
                // The page that a widget may go to has to be there before the widget leaves.
                beyondViewportPageCount =
                    if ((state.menuWidget ?: state.movedWidget ?: state.carried) != null) 1 else 0,
                verticalAlignment = Alignment.Top,
                // One page would still take a finger that goes up a little aslant.
                userScrollEnabled = places.size > 1
            ) { page ->
                val hasMoved = page == menuPage
                PlacedWidgets(
                    shown = shown,
                    sizes = sizes,
                    boxes = boxes,
                    spots = currentSpots,
                    columns = listOf(places[page]),
                    width = width,
                    catalog = catalog,
                    widgets = widgets,
                    state = state,
                    modifier = Modifier.zIndex(if (hasMoved) 1f else 0f),
                    first = page
                )
            }
            if (places.size > 1) {
                PageDots(
                    count = places.size,
                    color = color,
                    distanceOf = { it - pager.currentPage - pager.currentPageOffsetFraction },
                    onTurn = {
                        pager.animateScrollToPage((pager.targetPage + 1) % pager.pageCount)
                    }
                )
            }
        }
    }
}

/**
 * How some widgets stand, from the start of the first page or column.
 *
 * @property boxes How much space each takes, with the gap to the next one.
 * @property spots Where each is, by its index.
 * @property height That of every page.
 * @property most How high a page can be.
 * @property spare How much of the height they leave.
 */
class Arranged(
    val places: WidgetPlaces,
    val boxes: List<DpSize>,
    val spots: Map<Int, DpOffset>,
    val height: Dp,
    val most: Dp,
    val spare: Dp
) {
    fun middleOf(index: Int): DpOffset =
        spots.getValue(index) + boxes[index].run { DpOffset(width / 2, height / 2) }
}

/**
 * @param height How much the widgets [shown] can take.
 * @param lack How much of that the apps would need as well.
 */
private fun arrangedOnPages(
    shown: List<Widget>,
    sizes: List<WidgetSizes>,
    height: Dp,
    lack: Dp,
    width: Dp,
    place: Place
): Arranged {
    val dots = if (rowsOf(shown, sizes).size > 1) DOTS_HEIGHT else 0.dp
    val room = height - lack
    val most = (height - dots).coerceAtLeast(WIDGET_GAP)
    val stack = pagesOf(shown, sizes, room, most)
    val heights = heightsOf(shown, sizes).map { minOf(it, stack.height) }
    val boxes = boxesOf(shown, sizes, heights, width)
    return Arranged(
        places = stack.pages,
        boxes = boxes,
        spots = spotsOf(stack.pages, boxes, width) { placeOf(it, shown) ?: place },
        height = stack.height,
        most = most,
        spare = room - stack.height - dots
    )
}

/** Of a widget that is gone only the size it had is known. */
@Composable
fun rememberSizes(shown: List<Widget>, widgets: Widgets, catalog: Catalog): List<WidgetSizes> =
    remember(shown.map(Widget::id), catalog.apps) {
        shown.map {
            widgets.sizesOf(it.id)
                ?: WidgetSizes(
                    CellRange(it.columns, it.columns..it.columns),
                    CellRange(it.rows, it.rows..it.rows)
                )
        }
    }

/** How high the widgets [shown] are, each with the space around it. */
fun heightsOf(shown: List<Widget>, sizes: List<WidgetSizes>): List<Dp> =
    shown.zip(sizes) { widget, size ->
        WidgetSizes.heightOf(size.rowsOf(widget)).dp + WIDGET_GAP
    }

/**
 * A tap on them turns the page too, for those who find swiping hard.
 *
 * @param distanceOf How far a page is from its place, in pages.
 */
@Composable
fun PageDots(
    count: Int,
    color: Color,
    distanceOf: (Int) -> Float,
    onTurn: suspend () -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    Spacer(
        modifier
            .size(DOT_SPACING * count + DOTS_HEIGHT, DOTS_HEIGHT)
            // The pages themselves can be turned without a finger.
            .clearAndSetSemantics {}
            .clickable(interactionSource = null, indication = null) {
                scope.launch { onTurn() }
            }.drawBehind {
                val shadow = shadowFor(color)
                for (page in 0..<count) {
                    val shift = (page - (count - 1) / 2f) * DOT_SPACING.toPx()
                    val isLtr = layoutDirection == LayoutDirection.Ltr
                    val middle = center + Offset(if (isLtr) shift else -shift, 0f)
                    val distance = abs(distanceOf(page)).coerceAtMost(1f)
                    if (shadow.blurRadius > 0f) {
                        drawCircle(
                            shadow.color.copy(alpha = 0.2f),
                            DOT.toPx() + 1.dp.toPx(),
                            middle
                        )
                    }
                    drawCircle(color, DOT.toPx(), middle, alpha = 1f - 0.6f * distance)
                }
            }
    )
}

/** How far apart two columns are where a whole row has this [width]. */
fun columnWidth(width: Dp): Dp = (width - WIDGET_PADDING * 2 + WIDGET_GAP) / WidgetSizes.COLUMNS

/** How much space each of the widgets [shown] takes in a row of this [width], gaps included. */
fun boxesOf(
    shown: List<Widget>,
    sizes: List<WidgetSizes>,
    heights: List<Dp>,
    width: Dp
): List<DpSize> =
    shown.indices.map { DpSize(columnWidth(width) * sizes[it].columnsOf(shown[it]), heights[it]) }

/**
 * Where each of the widgets [shown] is right now. They glide to their new places when the order
 * changes, but keep up with a finger that changes a size.
 *
 * @param spots Where they belong.
 * @param width That of a page or column.
 */
@Composable
fun rememberGlidingSpots(
    shown: List<Widget>,
    boxes: List<DpSize>,
    spots: Map<Int, DpOffset>,
    width: Dp
): List<State<DpOffset>> {
    val measures = shown.map(Widget::id).zip(boxes).toMap()
    return shown.mapIndexed { index, widget ->
        key(widget.id, width, measures) {
            animateValueAsState(spots.getValue(index), DpOffset.VectorConverter)
        }
    }
}

/**
 * The widgets in some of the [columns] of this [width].
 *
 * @param spots Where each of the widgets [shown] is.
 * @param first How many columns there are before these.
 */
@Composable
fun PlacedWidgets(
    shown: List<Widget>,
    sizes: List<WidgetSizes>,
    boxes: List<DpSize>,
    spots: List<State<DpOffset>>,
    columns: WidgetPlaces,
    width: Dp,
    catalog: Catalog,
    widgets: Widgets,
    state: HomeState,
    modifier: Modifier = Modifier,
    first: Int = 0
) {
    val height = columns.maxOf { rows ->
        rows.fold(0.dp) { sum, row -> sum + heightOf(row, boxes) }
    }
    Box(modifier.size(width * columns.size, height)) {
        for (index in columns.flatten().flatten()) {
            val widget = shown[index]
            key(widget.id) {
                val spot by spots[index]
                WidgetItem(
                    widget = widget,
                    size = boxes[index],
                    least = WidgetSizes.heightOf(sizes[index].rows.choices.first).dp,
                    catalog = catalog,
                    widgets = widgets,
                    state = state,
                    modifier =
                        Modifier
                            // It passes in front of the one it changes places with.
                            .zIndex(
                                if (widget.id == (state.menuWidget ?: state.movedWidget)) 1f else 0f
                            )
                            .offset {
                                IntOffset((spot.x - width * first).roundToPx(), spot.y.roundToPx())
                            }
                )
            }
        }
    }
}

/** @param size With the gap around the widget. */
@Composable
private fun WidgetItem(
    widget: Widget,
    size: DpSize,
    least: Dp,
    catalog: Catalog,
    widgets: Widgets,
    state: HomeState,
    modifier: Modifier = Modifier
) {
    val sized =
        modifier
            .padding(vertical = WIDGET_GAP / 2)
            .size(size.width - WIDGET_GAP, size.height - WIDGET_GAP)
            .then(
                if (widget.id == state.menuWidget) {
                    Modifier.onGloballyPositioned {
                        state.widgetBounds = it.boundsWithoutClip()
                    }
                } else {
                    Modifier
                }
            )
    val carried = state.carried?.takeIf { it.widget == widget.id }
    if (carried != null) {
        DisposableEffect(carried) { onDispose { carried.slot = null } }
        Spacer(
            sized
                .onGloballyPositioned {
                    val isInSight = !it.boundsInRoot().isEmpty
                    carried.slot = if (isInSight) it.boundsWithoutClip() else null
                }
                .graphicsLayer { alpha = carried.share }
                .background(
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                    MaterialTheme.shapes.extraLarge
                )
        )
        return
    }
    // The system may have changed the widget along with its app.
    key(catalog.apps) { WidgetContent(widget.id, least, widgets, state, sized) }
}

/** @param least How high it has to be for all of it to show. */
@Composable
fun WidgetContent(
    id: Int,
    least: Dp,
    widgets: Widgets,
    state: HomeState,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    if (LocalWindowInfo.current is MiniatureWindow) {
        val name = remember { widgets.infoOf(id)?.loadLabel(context.packageManager) }
        WidgetPlate(name ?: stringResource(R.string.widget_gone), modifier)
        return
    }
    val view =
        remember {
            state.widgetViews[id]
                ?: widgets.createView(context, id)?.also { state.widgetViews[id] = it }
        } ?: return
    val leastPixels = with(LocalDensity.current) { least.roundToPx() }
    AndroidView(
        factory = {
            (view.parent as? ViewGroup)?.removeView(view)
            WidgetFrame(it).apply { addView(view) }
        },
        modifier = modifier
    ) {
        it.least = leastPixels
        view.onHold = { state.openWidgetMenu(id) }
    }
}

/** Stands for a widget in a [Miniature]: the system draws each of them in one place only. */
@Composable
private fun WidgetPlate(name: String, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier.background(colors.surfaceContainerHigh, MaterialTheme.shapes.extraLarge),
        Alignment.Center
    ) {
        Text(
            name,
            Modifier.padding(16.dp),
            colors.onSurface,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

/** The indexes of the widgets in each row of each page or column. */
typealias WidgetPlaces = List<List<List<Int>>>

/** Fills each row with as many of the [widgets] as fit, in their order. */
fun rowsOf(widgets: List<Widget>, sizes: List<WidgetSizes>): List<List<Int>> {
    val rows = mutableListOf<MutableList<Int>>()
    var left = 0
    widgets.zip(sizes) { widget, size -> size.columnsOf(widget) }.forEachIndexed { index, columns ->
        if (columns > left) {
            rows += mutableListOf<Int>()
            left = WidgetSizes.COLUMNS
        }
        rows.last() += index
        left -= columns
    }
    return rows
}

/**
 * Where each widget in the [columns] of this [width] stands, by its index.
 *
 * @param boxes How much space each takes, with the gap to the next one.
 * @param placeOf Where a row stands that isn't full.
 */
fun spotsOf(
    columns: WidgetPlaces,
    boxes: List<DpSize>,
    width: Dp,
    placeOf: (List<Int>) -> Place
): Map<Int, DpOffset> = buildMap {
    columns.forEachIndexed { column, rows ->
        var y = 0.dp
        for (row in rows) {
            val taken = row.fold(0.dp) { sum, index -> sum + boxes[index].width } - WIDGET_GAP
            val spare = width - WIDGET_PADDING * 2 - taken
            val before =
                when (placeOf(row)) {
                    Place.START -> 0.dp
                    Place.CENTER -> spare / 2
                    Place.END -> spare
                }
            var x = width * column + WIDGET_PADDING + before
            for (index in row) {
                put(index, DpOffset(x, y))
                x += boxes[index].width
            }
            y += heightOf(row, boxes)
        }
    }
}

/** From where to where each widget reaches sideways that is at one of the [spots]. */
fun spansOf(spots: Map<Int, DpOffset>, boxes: List<DpSize>): List<ClosedRange<Dp>> =
    boxes.mapIndexed { index, box ->
        val start = spots.getValue(index).x
        start..start + box.width - WIDGET_GAP
    }

private fun heightOf(row: List<Int>, boxes: List<DpSize>): Dp = row.maxOf { boxes[it].height }

/** Where a [row] that isn't full stands, or null if the user hasn't chosen that. */
fun placeOf(row: List<Int>, widgets: List<Widget>): Place? =
    row.firstNotNullOfOrNull { widgets[it].place }

/**
 * @property pages What is on each page.
 * @property height That of every page.
 */
data class WidgetStack<T>(val pages: List<T>, val height: Dp)

/** Puts the widgets [shown] on as many pages as it takes. */
fun pagesOf(
    shown: List<Widget>,
    sizes: List<WidgetSizes>,
    room: Dp,
    most: Dp
): WidgetStack<List<List<Int>>> {
    val rows = rowsOf(shown, sizes)
    val heights = heightsOf(shown, sizes)
    val stack = stackOf(rows.map { it.maxOf(heights::get) }, room, most)
    return WidgetStack(stack.pages.map { it.map(rows::get) }, stack.height)
}

/**
 * Puts rows of these [heights] on one page if they fit into the [room], and otherwise on as many
 * as it takes. The highest one then sets the height, but none gets more than [most].
 */
fun stackOf(heights: List<Dp>, room: Dp, most: Dp): WidgetStack<List<Int>> {
    val total = heights.fold(0.dp, Dp::plus)
    if (total <= room) return WidgetStack(listOf(heights.indices.toList()), total)
    val height = heights.max().coerceAtMost(most)
    val pages = mutableListOf<MutableList<Int>>()
    var left = 0.dp
    heights.forEachIndexed { index, wanted ->
        if (pages.isEmpty() || wanted > left) {
            pages += mutableListOf<Int>()
            left = height
        }
        pages.last() += index
        left -= wanted
    }
    return WidgetStack(pages, height)
}

/** Between two widgets. */
val WIDGET_GAP = 8.dp

/** With less there is no point in showing any widgets. */
private val LEAST_ROOM = 64.dp

/** Together with the padding widgets have of their own, this lines them up with the clock. */
private val WIDGET_PADDING = 16.dp

private val DOT = 3.dp
private val DOT_SPACING = 14.dp
val DOTS_HEIGHT = 24.dp
