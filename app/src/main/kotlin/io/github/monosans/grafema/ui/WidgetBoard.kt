package io.github.monosans.grafema.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.monosans.grafema.data.Catalog
import io.github.monosans.grafema.data.Place
import io.github.monosans.grafema.data.Widget
import io.github.monosans.grafema.data.WidgetSizes
import io.github.monosans.grafema.data.Widgets
import kotlin.math.roundToInt

/**
 * Widgets with all of the height for themselves. If they need more, they scroll.
 *
 * @param columnPlace Where the widgets stand on a screen that is wider than they get.
 * @param rowPlace Where in its row a narrow one stands unless the user has chosen that.
 * @param arrangement How far the widgets are on the way from the [header] to the bottom.
 */
@Composable
fun WidgetBoard(
    catalog: Catalog,
    widgets: Widgets,
    shown: List<Widget>,
    area: WidgetArea,
    state: HomeState,
    color: Color,
    modifier: Modifier = Modifier,
    columnPlace: Place = Place.CENTER,
    rowPlace: Place = Place.START,
    arrangement: Lowered = MIDDLE,
    header: @Composable () -> Unit = {}
) {
    val sizes = rememberSizes(shown, widgets, catalog)
    var headerHeight by remember { mutableIntStateOf(0) }
    BoxWithConstraints(modifier) {
        val room = maxHeight
        val isWide = maxWidth >= MAX_ROW * 2
        val width = minOf(maxWidth, MAX_ROW)
        val sizeOf = shown.map(Widget::id).zip(sizes).toMap()
        val rows = rowsOf(shown, sizes)
        val rowHeights = rowHeightsOf(shown, sizes)
        val columns = columnsOf(rowHeights, isWide)
        val density = LocalDensity.current
        val free = room - with(density) { headerHeight.toDp() } - PADDING_ABOVE - PADDING_BELOW
        val arrange = { order: List<Widget>, orderSizes: List<WidgetSizes> ->
            arrangedInColumns(order, orderSizes, room, free, width, isWide, rowPlace)
        }
        val arranged = arrange(shown, sizes)
        val places = arranged.places
        val boxes = arranged.boxes
        val spots = arranged.spots
        val currentSpots = rememberGlidingSpots(shown, boxes, spots, width)
        SideEffect {
            area.room = arranged.most - WIDGET_GAP
            area.places = places
            area.spans = spansOf(spots, boxes)
            area.pagesFor = null
            area.arrange = { order ->
                order.mapNotNull { sizeOf[it.id] }.takeIf { it.size == order.size }?.let {
                    arrange(order, it)
                }
            }
            area.pageInSight = { 0 }
            area.turn = { false }
            if (area === state.homeWidgets) state.hasSpareHeight = arranged.spare > WIDGET_GAP
        }
        val scroll = area.scroll
        val isInSight = state.pages.isAside == (area === state.asideWidgets)
        val resized = state.resizedWidget
        // The sheet with the size covers the bottom of the screen.
        val sheetSpace by
            animateDpAsState(
                if (resized != null) room / 2 else 0.dp,
                if (resized != null) snap() else spring()
            )
        val followed = state.movedWidget ?: state.steeredWidget ?: resized
        val index = shown.indexOfFirst { it.id == followed }
        val top = topOf(index, columns, rows, rowHeights)
        val topPixels = top?.let { with(density) { it.roundToPx() } + headerHeight }
        LaunchedEffect(followed, topPixels) {
            if (topPixels == null) return@LaunchedEffect
            val height = PADDING_ABOVE + boxes[index].height + PADDING_BELOW
            val end = topPixels + with(density) { height.roundToPx() }
            // The sheet leaves the least space below the widget. Otherwise what is in sight stays.
            val least = if (resized != null) topPixels else end - scroll.viewportSize
            scroll.animateScrollTo(minOf(topPixels, maxOf(scroll.value, least)))
        }
        var known by remember { mutableIntStateOf(shown.size) }
        LaunchedEffect(shown.size) {
            if (shown.size > known && state.carried == null) {
                // The new widget has to be there first.
                withFrameNanos {}
                // It comes last, but the other column may reach further down.
                topOf(shown.lastIndex, columns, rows, rowHeights)?.let { added ->
                    scroll.animateScrollTo(with(density) { added.roundToPx() } + headerHeight)
                }
            }
            known = shown.size
        }
        Column(
            Modifier
                .fillMaxSize()
                .showsMore(scroll, color)
                .scrollsFor(state.carried.takeIf { isInSight }, scroll)
                // Without the check a page that fits would still stretch under a finger.
                .verticalScroll(scroll, enabled = scroll.maxValue > 0),
            arrangement
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .onSizeChanged { headerHeight = it.height }
                    .onGloballyPositioned {
                        area.top =
                            it.boundsWithoutClip().bottom + with(density) { PADDING_ABOVE.toPx() }
                    },
                horizontalAlignment = rememberGlidingAlignment(columnPlace)
            ) { header() }
            Column(
                Modifier.fillMaxWidth(),
                horizontalAlignment = rememberGlidingAlignment(columnPlace)
            ) {
                PlacedWidgets(
                    shown = shown,
                    sizes = sizes,
                    boxes = boxes,
                    spots = currentSpots,
                    columns = places,
                    width = width,
                    catalog = catalog,
                    widgets = widgets,
                    state = state,
                    modifier =
                        Modifier
                            .padding(top = PADDING_ABOVE, bottom = PADDING_BELOW + sheetSpace)
                            .onGloballyPositioned { area.bounds = it.boundsWithoutClip() }
                )
            }
        }
    }
}

private fun rowHeightsOf(shown: List<Widget>, sizes: List<WidgetSizes>): List<Dp> {
    val heights = heightsOf(shown, sizes)
    return rowsOf(shown, sizes).map { it.maxOf(heights::get) }
}

/**
 * @param most How high one of the widgets [shown] can be.
 * @param room How much of the height they can take without a need to scroll.
 */
private fun arrangedInColumns(
    shown: List<Widget>,
    sizes: List<WidgetSizes>,
    most: Dp,
    room: Dp,
    width: Dp,
    isWide: Boolean,
    place: Place
): Arranged {
    val rows = rowsOf(shown, sizes)
    val heights = rowHeightsOf(shown, sizes)
    val columns = columnsOf(heights, isWide)
    val places = columns.map { it.map(rows::get) }
    val boxes = boxesOf(shown, sizes, heightsOf(shown, sizes), width)
    val height = columns.maxOf { column -> column.fold(0.dp) { sum, row -> sum + heights[row] } }
    return Arranged(
        places = places,
        boxes = boxes,
        spots = spotsOf(places, boxes, width) { placeOf(it, shown) ?: place },
        height = height,
        most = most,
        spare = room - height
    )
}

/** The first item stays at the top, the second goes [lowness] of the way from it to the bottom. */
class Lowered(private val lowness: () -> Float) : Arrangement.Vertical {
    override fun Density.arrange(totalSize: Int, sizes: IntArray, outPositions: IntArray) {
        if (sizes.size < 2) return
        outPositions[1] = sizes[0] + ((totalSize - sizes.sum()) * lowness()).roundToInt()
    }
}

/** Where the widget at [index] begins, or null if it isn't there. */
private fun topOf(
    index: Int,
    columns: List<List<Int>>,
    rows: List<List<Int>>,
    heights: List<Dp>
): Dp? {
    val row = rows.indexOfFirst { index in it }
    val column = columns.find { row in it } ?: return null
    return column.takeWhile { it < row }.fold(0.dp) { sum, other -> sum + heights[other] }
}

/** Spreads rows of these [heights] over one column or two, in order and as evenly as possible. */
fun columnsOf(heights: List<Dp>, isWide: Boolean): List<List<Int>> {
    val rows = heights.indices.toList()
    if (!isWide || rows.size < 2) return listOf(rows)

    fun heightOf(part: List<Int>) = part.fold(0.dp) { sum, row -> sum + heights[row] }
    return (1..<rows.size)
        .map { listOf(rows.take(it), rows.drop(it)) }
        .minBy { it.maxOf(::heightOf) }
}

private val MIDDLE = Lowered { 0.5f }
private val PADDING_ABOVE = 8.dp
private val PADDING_BELOW = 16.dp
