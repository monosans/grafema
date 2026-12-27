package io.github.monosans.grafema.ui

import android.view.ViewGroup
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import io.github.monosans.grafema.data.Catalog
import io.github.monosans.grafema.data.Widget
import io.github.monosans.grafema.data.WidgetFrame
import io.github.monosans.grafema.data.Widgets
import kotlin.math.abs
import kotlinx.coroutines.launch

/**
 * The widgets, one below the other as long as the apps have enough space left. Otherwise they go on
 * pages to swipe through sideways, so that nothing but the apps ever scrolls up and down.
 *
 * @param lack How much of the height open to the widgets the apps would need as well.
 */
@Composable
fun WidgetPages(
    catalog: Catalog,
    widgets: Widgets,
    state: HomeState,
    color: Color,
    lack: Dp,
    modifier: Modifier = Modifier
) {
    val shown = catalog.preferences.widgets
    if (shown.isEmpty()) return
    val limits =
        remember(shown.map(Widget::id), catalog.apps) {
            shown.map { widgets.heightsOf(it.id)?.range ?: it.height..it.height }
        }
    BoxWithConstraints(modifier.widthIn(max = MAX_ROW).fillMaxWidth()) {
        if (maxHeight < LEAST_ROOM) return@BoxWithConstraints
        val heights =
            shown.mapIndexed { index, widget ->
                val chosen = state.widgetHeight?.takeIf { widget.id == state.menuWidget }
                (chosen ?: widget.height).coerceIn(limits[index]).dp + WIDGET_GAP
            }
        val dots = if (shown.size > 1) DOTS_HEIGHT else 0.dp
        val most = (maxHeight - dots).coerceAtLeast(WIDGET_GAP)
        val stack = stackOf(heights, room = maxHeight - lack, most = most)
        SideEffect {
            state.widgetRoom = most - WIDGET_GAP
            state.widgetPages = stack.pages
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
        val menuPage = stack.pages.indexOfFirst { page ->
            page.any { shown[it].id == (state.menuWidget ?: state.movedWidget) }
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
                    for (index in stack.pages[page]) {
                        val widget = shown[index]
                        val height = minOf(heights[index], stack.height)
                        // The system may have changed the widget along with its app.
                        key(widget.id, catalog.apps) {
                            WidgetItem(widget, height, limits[index].first.dp, widgets, state)
                        }
                    }
                }
            }
            if (stack.pages.size > 1) PageDots(pager, color)
        }
    }
}

/** A tap on them turns the page too, for those who find swiping hard. */
@Composable
private fun PageDots(pager: PagerState, color: Color) {
    val scope = rememberCoroutineScope()
    Spacer(
        Modifier
            .size(DOT_SPACING * pager.pageCount + DOTS_HEIGHT, DOTS_HEIGHT)
            // The pages themselves can be turned without a finger.
            .clearAndSetSemantics {}
            .clickable(interactionSource = null, indication = null) {
                scope.launch {
                    pager.animateScrollToPage((pager.targetPage + 1) % pager.pageCount)
                }
            }.drawBehind {
                val position = pager.currentPage + pager.currentPageOffsetFraction
                val shadow = shadowFor(color)
                for (page in 0..<pager.pageCount) {
                    val shift = (page - (pager.pageCount - 1) / 2f) * DOT_SPACING.toPx()
                    val isLtr = layoutDirection == LayoutDirection.Ltr
                    val middle = center + Offset(if (isLtr) shift else -shift, 0f)
                    val distance = abs(page - position).coerceAtMost(1f)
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

/** @param least The height it needs. With less it is shown smaller. */
@Composable
private fun WidgetItem(widget: Widget, height: Dp, least: Dp, widgets: Widgets, state: HomeState) {
    val context = LocalContext.current
    val view =
        remember {
            state.widgetViews[widget.id]
                ?: widgets
                    .createView(context, widget.id)
                    ?.also { state.widgetViews[widget.id] = it }
        } ?: return
    val leastPixels = with(LocalDensity.current) { least.roundToPx() }
    AndroidView(
        factory = {
            (view.parent as? ViewGroup)?.removeView(view)
            WidgetFrame(it).apply { addView(view) }
        },
        modifier =
            Modifier
                .padding(horizontal = WIDGET_PADDING, vertical = WIDGET_GAP / 2)
                .fillMaxWidth()
                .height(height - WIDGET_GAP)
    ) {
        it.least = leastPixels
        view.onHold = { state.openWidgetMenu(widget.id) }
    }
}

/**
 * @property pages The indexes of the widgets on each page.
 * @property height That of every page.
 */
data class WidgetStack(val pages: List<List<Int>>, val height: Dp)

/**
 * Puts widgets of these [heights] on one page if they fit into the [room], and otherwise on as many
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

private val WIDGET_GAP = 8.dp

/** With less there is no point in showing any widgets. */
private val LEAST_ROOM = 64.dp

/** Together with the padding widgets have of their own, this lines them up with the clock. */
private val WIDGET_PADDING = 16.dp

private val DOT = 3.dp
private val DOT_SPACING = 14.dp
private val DOTS_HEIGHT = 24.dp
