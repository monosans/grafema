package io.github.monosans.grafema.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

/**
 * Shows that there is more above or below: what is cut off fades out, and an arrow points at it. The
 * fading alone can't be seen when the edge is between two rows.
 *
 * @param isReversed Whether the content begins at the bottom.
 */
fun Modifier.showsMore(scroll: ScrollState, color: Color, isReversed: Boolean = false): Modifier =
    showsMore(
        color,
        isReversed,
        before = { scroll.value },
        after = { scroll.maxValue - scroll.value }
    )

fun Modifier.showsMore(list: LazyListState, color: Color, isReversed: Boolean = false): Modifier =
    showsMore(color, isReversed, list::before, list::after)

/** @param before How many pixels are out of sight before what shows, and [after] behind it. */
private fun Modifier.showsMore(
    color: Color,
    isReversed: Boolean,
    before: () -> Int,
    after: () -> Int
): Modifier = graphicsLayer {
    if (before() > 0 || after() > 0) compositingStrategy = CompositingStrategy.Offscreen
}.drawWithContent {
    drawContent()
    val (above, below) = if (isReversed) after() to before() else before() to after()
    showMoreAbove(above, color)
    scale(1f, -1f) { this@drawWithContent.showMoreAbove(below, color) }
}

/** Comes gradually over the first [hidden] pixels. */
private fun ContentDrawScope.showMoreAbove(hidden: Int, color: Color) {
    if (hidden <= 0) return
    val share = (hidden / FADE.toPx()).coerceAtMost(1f)
    val height = (ARROW_SPACE + FADE).toPx() * share
    drawRect(
        Brush.verticalGradient(
            ARROW_SPACE / (ARROW_SPACE + FADE) to Color.Transparent,
            1f to Color.Black,
            endY = height
        ),
        size = Size(size.width, height),
        blendMode = BlendMode.DstIn
    )
    val top = (ARROW_SPACE.toPx() - ARROW_HEIGHT.toPx()) / 2
    val tip = Offset(size.width / 2, top)
    val side = Offset(ARROW_HEIGHT.toPx() * 2, ARROW_HEIGHT.toPx())
    val arrow =
        Path().apply {
            moveTo(tip.x - side.x, tip.y + side.y)
            lineTo(tip.x, tip.y)
            lineTo(tip.x + side.x, tip.y + side.y)
        }
    drawPath(
        arrow,
        color,
        alpha = share,
        style = Stroke(LINE.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
}

private val LazyListState.before: Int
    get() = if (firstVisibleItemIndex > 0) Int.MAX_VALUE else firstVisibleItemScrollOffset

private val LazyListState.after: Int
    get() {
        val last = layoutInfo.visibleItemsInfo.lastOrNull() ?: return 0
        if (last.index < layoutInfo.totalItemsCount - 1) return Int.MAX_VALUE
        val end = layoutInfo.viewportEndOffset - layoutInfo.afterContentPadding
        return last.offset + last.size - end
    }

/** The arrow has this much for itself. */
private val ARROW_SPACE = 16.dp
private val ARROW_HEIGHT = 5.dp
private val LINE = 2.dp
private val FADE = 24.dp
