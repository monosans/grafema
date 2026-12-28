package io.github.monosans.grafema.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.pageLeft
import androidx.compose.ui.semantics.pageRight
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * The home screen, which is page 0, and the page of widgets beside it, page 1. A swipe either way
 * leads from one to the other, so that nobody has to remember a side.
 */
@Stable
class HomePages {
    /** Where the user is, in pages. The even ones are all the home screen, the odd ones widgets. */
    private var position by mutableFloatStateOf(0f)

    /** How often [jumpTo] has put an end to whatever was moving. */
    private var jumps = 0

    /** In pixels. */
    internal var width = 1

    /** Whether there are widgets on the second page. */
    var hasAside by mutableStateOf(false)

    internal val scroll =
        ScrollableState { moved ->
            position -= moved / width
            moved
        }

    /** Whether the user has turned to the second page. */
    val isAside: Boolean by derivedStateOf { position.roundToInt().mod(2) == 1 }

    val isTurning: Boolean get() = scroll.isScrollInProgress

    /** Whether there are two. The second one stays until it is out of sight. */
    val areTwo: Boolean by derivedStateOf { hasAside || isAside || scroll.isScrollInProgress }

    /** How far [page] is from its place, from -1, one page to the left, to 1. */
    fun distanceOf(page: Int): Float = (page - position + 1f).mod(2f) - 1f

    /** Without a way to be seen. */
    fun jumpTo(page: Int) {
        jumps++
        position = page.toFloat()
    }

    /** Goes the shorter way to [page] or, if both are the same, [toRight] or not. */
    suspend fun turnTo(page: Int, toRight: Boolean = true) {
        val distance = distanceOf(page)
        // Even a turn to nowhere would show the second page for a moment.
        if (distance == 0f && !scroll.isScrollInProgress) return
        scroll.scroll { settleAt(position + if (abs(distance) == 1f && toRight) 1f else distance) }
    }

    internal suspend fun settleAt(end: Float, speed: Float = 0f) {
        val before = jumps
        animate(position, end, speed, spring(stiffness = Spring.StiffnessMediumLow)) { value, _ ->
            if (jumps == before) position = value
        }
        // It would lose precision far from the beginning.
        if (jumps == before) position = end.mod(2f)
    }

    /** Where a finger leaves for that lets go at this [speed], in pages. */
    internal fun endOf(speed: Float, quick: Float): Float = when {
        speed > quick -> ceil(position)
        speed < -quick -> floor(position)
        else -> position.roundToInt().toFloat()
    }
}

/** @param quick The speed in pixels from which a swipe turns the page however short it is. */
private class PageFling(private val pages: HomePages, private val quick: Float) : FlingBehavior {
    override suspend fun ScrollScope.performFling(initialVelocity: Float): Float {
        val speed = -initialVelocity / pages.width
        pages.settleAt(pages.endOf(speed, quick / pages.width), speed)
        return 0f
    }
}

/** @param enabled Whether a finger can turn the page. */
@Composable
fun HomePager(
    pages: HomePages,
    enabled: Boolean,
    home: @Composable () -> Unit,
    aside: @Composable () -> Unit,
    modifier: Modifier = Modifier
) {
    val quick = with(LocalDensity.current) { QUICK.toPx() }
    val scope = rememberCoroutineScope()
    Layout(
        content = {
            Page(pages, 0, home)
            // Its widgets take too long to make while a finger turns the page.
            if (pages.areTwo) Page(pages, 1, aside)
        },
        modifier
            .scrollable(
                state = pages.scroll,
                orientation = Orientation.Horizontal,
                enabled = enabled,
                flingBehavior = remember(pages, quick) { PageFling(pages, quick) }
            ).then(if (enabled) Modifier.turnsWithoutSwipe(pages, scope) else Modifier)
    ) { measurables, constraints ->
        pages.width = constraints.maxWidth
        val placeables = measurables.map { it.measure(constraints) }
        layout(constraints.maxWidth, constraints.maxHeight) {
            placeables.forEachIndexed { page, placeable ->
                placeable.place((pages.distanceOf(page) * constraints.maxWidth).roundToInt(), 0)
            }
        }
    }
}

@Composable
private fun Page(pages: HomePages, page: Int, content: @Composable () -> Unit) {
    // On its way it goes under the letters.
    Box(Modifier.graphicsLayer { alpha = 1f - abs(pages.distanceOf(page)) }) { content() }
}

/** For screen readers. */
private fun Modifier.turnsWithoutSwipe(pages: HomePages, scope: CoroutineScope) = semantics {
    fun turn(toRight: Boolean): Boolean {
        scope.launch { pages.turnTo(if (pages.isAside) 0 else 1, toRight) }
        return true
    }
    pageLeft { turn(toRight = false) }
    pageRight { turn(toRight = true) }
}

/** As in the pages of Compose itself. */
private val QUICK = 400.dp
