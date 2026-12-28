package io.github.monosans.grafema.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.monosans.grafema.R
import io.github.monosans.grafema.data.Launcher
import io.github.monosans.grafema.data.Place
import io.github.monosans.grafema.data.Preferences
import io.github.monosans.grafema.data.RailSide
import io.github.monosans.grafema.data.Widget
import kotlin.math.abs

/** A frame around the widget that moves, and arrows where the letters are at other times. */
@Composable
fun WidgetMover(
    preferences: Preferences,
    launcher: Launcher,
    state: HomeState,
    color: Color,
    modifier: Modifier = Modifier
) {
    val open = state.steeredWidget
    BackHandler(open != null, state::closeWidgetMenu)
    Crossfade(open, modifier) { id ->
        val widget = preferences.widgets.find { it.id == id } ?: return@Crossfade
        val steps = stepsOf(widget, preferences, state)
        val go = { move: WidgetMove ->
            steps[move]?.let { { launcher.arrangeWidgets(it.widgets, it.isLow) } }
        }
        // Another page comes only after the last place on this one, and the arrow says so.
        val ways =
            listOf(
                Way(R.string.move_up, 0f, go(WidgetMove.UP)),
                go(WidgetMove.PREVIOUS_PAGE)
                    ?.takeIf { WidgetMove.BACK !in steps }
                    ?.let { Way(R.string.to_previous_page, 180f, it, R.drawable.ic_next_page) }
                    ?: sideWay(isForth = false, go(WidgetMove.BACK)),
                go(WidgetMove.NEXT_PAGE)
                    ?.takeIf { WidgetMove.FORTH !in steps }
                    ?.let { Way(R.string.to_next_page, 0f, it, R.drawable.ic_next_page) }
                    ?: sideWay(isForth = true, go(WidgetMove.FORTH)),
                Way(R.string.move_down, 180f, go(WidgetMove.DOWN))
            )
        val isAtEnd = preferences.sides.last() == RailSide.END
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(state) { detectTapGestures { state.closeWidgetMenu() } }
                .framed(color) { state.widgetBounds }
        ) {
            MoveStrip(
                ways = ways,
                onDone = state::closeWidgetMenu,
                modifier =
                    Modifier
                        .align(if (isAtEnd) Alignment.BottomEnd else Alignment.BottomStart)
                        .windowInsetsPadding(screenInsets)
                        .padding(bottom = BOTTOM_PADDING)
            )
        }
    }
}

/** Ways for a widget to go. [BACK] and [FORTH] are along the row, as the text runs. */
enum class WidgetMove { UP, DOWN, BACK, FORTH, PREVIOUS_PAGE, NEXT_PAGE }

/**
 * Where the widget at [index] can go, and which one it changes places with there.
 *
 * @param spans How much of the width each widget takes.
 * @param pagesFor What another order would lead to if the [places] are pages, of which only one is
 * in sight, or null if they are columns.
 */
fun movesOf(
    index: Int,
    places: WidgetPlaces,
    spans: List<ClosedRange<Dp>>,
    pagesFor: ((List<Int>) -> WidgetPlaces)?
): Map<WidgetMove, Int> {
    val part = places.partOf(index)
    if (part < 0 || spans.size != places.flatten().flatten().size) return emptyMap()
    val rows = places[part]
    val row = rows.indexOfFirst { index in it }
    val spot = rows[row].indexOf(index)
    val before = places.getOrNull(part - 1)
    val after = places.getOrNull(part + 1)
    val middle = spans[index].run { (start + endInclusive) / 2 }

    fun nearest(row: List<Int>): Int =
        row.minBy { other -> spans[other].let { abs((middle - middle.coerceIn(it)).value) } }

    // In a new order there may be room for it on the same page again.
    fun pageAfter(other: Int, pagesFor: (List<Int>) -> WidgetPlaces): Int = pagesFor(
        spans.indices.map {
            when (it) {
                index -> other
                other -> index
                else -> it
            }
        }
    ).partOf(other)

    return buildMap {
        rows.getOrNull(row - 1)?.let { put(WidgetMove.UP, nearest(it)) }
        rows.getOrNull(row + 1)?.let { put(WidgetMove.DOWN, nearest(it)) }
        if (pagesFor != null) {
            before
                ?.flatten()
                ?.findLast { pageAfter(it, pagesFor) < part }
                ?.let { put(WidgetMove.PREVIOUS_PAGE, it) }
            after
                ?.flatten()
                ?.find { pageAfter(it, pagesFor) > part }
                ?.let { put(WidgetMove.NEXT_PAGE, it) }
        } else {
            before?.let { put(WidgetMove.BACK, it[row.coerceAtMost(it.lastIndex)].last()) }
            after?.let { put(WidgetMove.FORTH, it[row.coerceAtMost(it.lastIndex)].first()) }
        }
        rows[row].getOrNull(spot - 1)?.let { put(WidgetMove.BACK, it) }
        rows[row].getOrNull(spot + 1)?.let { put(WidgetMove.FORTH, it) }
    }
}

/** On which page or in which column the widget at [index] is, or -1. */
private fun WidgetPlaces.partOf(index: Int): Int = indexOfFirst { index in it.flatten() }

/**
 * The next place to either side for a row that isn't full.
 *
 * @param start Where it begins now.
 * @param starts Where it would begin in each place.
 */
fun placesBeside(start: Dp, starts: Map<Place, Dp>): Map<WidgetMove, Place> = buildMap {
    starts
        .filterValues { it < start - LEAST_STEP }
        .maxByOrNull { it.value }
        ?.let { put(WidgetMove.BACK, it.key) }
    starts
        .filterValues { it > start + LEAST_STEP }
        .minByOrNull { it.value }
        ?.let { put(WidgetMove.FORTH, it.key) }
}

/** How all widgets would stand after each step that [widget] can take. */
fun stepsOf(
    widget: Widget,
    preferences: Preferences,
    state: HomeState
): Map<WidgetMove, WidgetOrder> {
    val area = if (widget.isAside) state.asideWidgets else state.homeWidgets
    val (neighbors, places) = placesOf(widget, preferences, state)
    val index = neighbors.indexOf(widget)
    val row = places.flatten().find { index in it }.orEmpty().filter { it in neighbors.indices }
    val inRow = row.map { neighbors[it].id }.toSet()
    val others =
        movesOf(index, places, area.spans, area.pagesFor).filterValues { it in neighbors.indices }

    fun List<Widget>.at(place: Place) = map { if (it.id in inRow) it.copy(place = place) else it }

    fun startOf(order: List<Widget>) = area.arrange(order)?.spots?.get(index)?.x
    val starts = Place.entries.mapNotNull { place ->
        startOf(neighbors.at(place))?.let { place to it }
    }
    return buildMap {
        for ((move, other) in others) {
            val swapped = preferences.withSwappedWidgets(widget.id, neighbors[other].id)
            put(move, WidgetOrder(swapped.widgets, preferences.widgetsLow))
        }
        // It changes places within its row before the row itself moves on.
        startOf(neighbors)?.let { placesBeside(it, starts.toMap()) }?.forEach { (move, place) ->
            if (others[move] !in row) {
                put(move, WidgetOrder(preferences.widgets.at(place), preferences.widgetsLow))
            }
        }
        // From the clock to the apps and back they all go together.
        val forAll = if (preferences.widgetsLow) WidgetMove.UP else WidgetMove.DOWN
        if (!widget.isAside && state.hasSpareHeight && forAll !in this) {
            put(forAll, WidgetOrder(preferences.widgets, !preferences.widgetsLow))
        }
    }
}

/** The widgets around [widget], itself included, and how they stand. */
fun placesOf(
    widget: Widget,
    preferences: Preferences,
    state: HomeState
): Pair<List<Widget>, WidgetPlaces> = if (widget.isAside) {
    preferences.asideWidgets to state.asideWidgets.places
} else {
    preferences.homeWidgets to state.homeWidgets.places
}

/** Less is only a matter of rounding. */
private val LEAST_STEP = 1.dp
