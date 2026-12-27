package io.github.monosans.grafema.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.monosans.grafema.data.Catalog
import io.github.monosans.grafema.data.HomePlace
import io.github.monosans.grafema.data.Widget
import io.github.monosans.grafema.data.Widgets

/** Widgets beside the home screen. There they have all of the height and can scroll. */
@Composable
fun AsidePage(
    catalog: Catalog,
    widgets: Widgets,
    state: HomeState,
    color: Color,
    modifier: Modifier = Modifier
) {
    val shown = catalog.preferences.asideWidgets
    val sizes = rememberSizes(shown, widgets, catalog)
    BoxWithConstraints(modifier) {
        val room = maxHeight
        val isWide = maxWidth >= MAX_ROW * 2
        val width = minOf(maxWidth, MAX_ROW)
        val heights = heightsOf(shown, sizes)
        val rows = rowsOf(shown, sizes)
        val rowHeights = rows.map { it.maxOf(heights::get) }
        val columns = columnsOf(rowHeights, isWide)
        SideEffect {
            state.asideRoom = room - WIDGET_GAP
            state.asideColumns = columns.map { it.map(rows::get) }
        }
        val scroll = state.asideScroll
        val resized = state.menuWidget?.takeIf { state.isResizing }
        // The sheet with the size covers the bottom of the screen.
        val sheetSpace by
            animateDpAsState(
                if (resized != null) room / 2 else 0.dp,
                if (resized != null) snap() else spring()
            )
        val followed = state.movedWidget ?: resized
        val top = topOf(shown.indexOfFirst { it.id == followed }, columns, rows, rowHeights)
        val density = LocalDensity.current
        val topPixels = top?.let { with(density) { it.roundToPx() } }
        LaunchedEffect(followed, topPixels) { topPixels?.let { scroll.animateScrollTo(it) } }
        var known by remember { mutableIntStateOf(shown.size) }
        LaunchedEffect(shown.size) {
            if (shown.size > known) {
                // The new widget has to be there first.
                withFrameNanos {}
                // It comes last, but the other column may reach further down.
                topOf(shown.lastIndex, columns, rows, rowHeights)?.let { added ->
                    scroll.animateScrollTo(with(density) { added.roundToPx() })
                }
            }
            known = shown.size
        }
        Row(
            Modifier
                .fillMaxSize()
                .showsMore(scroll, color)
                // Without the check a page that fits would still stretch under a finger.
                .verticalScroll(scroll, enabled = scroll.maxValue > 0),
            Arrangement.Center
        ) {
            for (column in columns) {
                Column(Modifier.width(width).padding(top = 8.dp, bottom = 16.dp)) {
                    for (row in column) {
                        WidgetRow(placeOf(rows[row], shown) ?: HomePlace.START) {
                            for (index in rows[row]) {
                                WidgetItem(
                                    widget = shown[index],
                                    width = width,
                                    height = heights[index],
                                    sizes = sizes[index],
                                    catalog = catalog,
                                    widgets = widgets,
                                    state = state
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(sheetSpace))
                }
            }
        }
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
