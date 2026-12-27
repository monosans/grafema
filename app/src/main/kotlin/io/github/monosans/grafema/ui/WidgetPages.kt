package io.github.monosans.grafema.ui

import android.view.ViewGroup
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.viewinterop.AndroidView
import io.github.monosans.grafema.data.Catalog
import io.github.monosans.grafema.data.CellRange
import io.github.monosans.grafema.data.HomePlace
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
    place: HomePlace,
    lack: Dp,
    modifier: Modifier = Modifier
) {
    val shown = catalog.preferences.homeWidgets
    if (shown.isEmpty()) return
    val sizes = rememberSizes(shown, widgets, catalog)
    BoxWithConstraints(modifier.widthIn(max = MAX_ROW).fillMaxWidth()) {
        if (maxHeight < LEAST_ROOM) return@BoxWithConstraints
        val width = maxWidth
        val heights = heightsOf(shown, sizes)
        val rows = rowsOf(shown, sizes)
        val dots = if (rows.size > 1) DOTS_HEIGHT else 0.dp
        val most = (maxHeight - dots).coerceAtLeast(WIDGET_GAP)
        val stack =
            stackOf(rows.map { it.maxOf(heights::get) }, room = maxHeight - lack, most = most)
        val places = stack.pages.map { it.map(rows::get) }
        val spare = maxHeight - lack - stack.height - dots
        SideEffect {
            state.homeWidgets.room = most - WIDGET_GAP
            state.homeWidgets.places = places
            state.hasSpareHeight = spare > WIDGET_GAP
        }
        val pager = rememberPagerState(state.widgetPage) { stack.pages.size }
        LaunchedEffect(pager) {
            snapshotFlow { pager.settledPage }.collect { state.widgetPage = it }
        }
        var known by remember { mutableIntStateOf(shown.size) }
        LaunchedEffect(shown.size) {
            // Otherwise a new widget could seem to be missing.
            if (shown.size > known) pager.animateScrollToPage(stack.pages.lastIndex)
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
                Modifier.fillMaxWidth().height(stack.height),
                verticalAlignment = Alignment.Top,
                // One page would still take a finger that goes up a little aslant.
                userScrollEnabled = stack.pages.size > 1
            ) { page ->
                Column(Modifier.fillMaxWidth().height(stack.height)) {
                    for (row in places[page]) {
                        WidgetRow(placeOf(row, shown) ?: place) {
                            for (index in row) {
                                WidgetItem(
                                    widget = shown[index],
                                    width = width,
                                    height = minOf(heights[index], stack.height),
                                    sizes = sizes[index],
                                    catalog = catalog,
                                    widgets = widgets,
                                    state = state
                                )
                            }
                        }
                    }
                }
            }
            if (stack.pages.size > 1) {
                PageDots(
                    count = stack.pages.size,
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

@Composable
fun WidgetRow(
    place: HomePlace,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit
) {
    Row(
        modifier.fillMaxWidth().padding(horizontal = WIDGET_PADDING),
        Arrangement.spacedBy(WIDGET_GAP, rememberGlidingAlignment(place)),
        content = content
    )
}

/**
 * @param width That of a whole row.
 * @param height With less than the [sizes] allow it is shown smaller.
 */
@Composable
fun WidgetItem(
    widget: Widget,
    width: Dp,
    height: Dp,
    sizes: WidgetSizes,
    catalog: Catalog,
    widgets: Widgets,
    state: HomeState
) {
    val least = WidgetSizes.heightOf(sizes.rows.choices.first).dp
    val modifier =
        Modifier
            .padding(vertical = WIDGET_GAP / 2)
            .size(columnWidth(width) * sizes.columnsOf(widget) - WIDGET_GAP, height - WIDGET_GAP)
            .then(
                if (widget.id == state.menuWidget) {
                    Modifier.onGloballyPositioned {
                        state.widgetBounds = Rect(it.positionInRoot(), it.size.toSize())
                    }
                } else {
                    Modifier
                }
            )
    // The system may have changed the widget along with its app.
    key(widget.id, catalog.apps) { WidgetContent(widget.id, least, widgets, state, modifier) }
}

@Composable
private fun WidgetContent(
    id: Int,
    least: Dp,
    widgets: Widgets,
    state: HomeState,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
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

/** Where a [row] that isn't full stands, or null if the user hasn't chosen that. */
fun placeOf(row: List<Int>, widgets: List<Widget>): HomePlace? =
    row.firstNotNullOfOrNull { widgets[it].place }

/**
 * @property pages The indexes of the rows on each page.
 * @property height That of every page.
 */
data class WidgetStack(val pages: List<List<Int>>, val height: Dp)

/**
 * Puts rows of these [heights] on one page if they fit into the [room], and otherwise on as many
 * as it takes. The highest one then sets the height, but none gets more than [most].
 */
fun stackOf(heights: List<Dp>, room: Dp, most: Dp): WidgetStack {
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
