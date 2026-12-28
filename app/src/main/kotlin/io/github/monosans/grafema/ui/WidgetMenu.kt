package io.github.monosans.grafema.ui

import android.appwidget.AppWidgetProviderInfo
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.monosans.grafema.R
import io.github.monosans.grafema.data.Catalog
import io.github.monosans.grafema.data.HomePlace
import io.github.monosans.grafema.data.Launcher
import io.github.monosans.grafema.data.Widget
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * What the menu shows until it is gone, even if the widget is already on its way.
 *
 * @property moves The widget to change places with, or null where all of them go together.
 */
private data class OpenWidget(val widget: Widget, val moves: List<Pair<WidgetMove, Widget?>>)

/** The menu of the widget the finger holds. */
@Composable
fun WidgetMenu(catalog: Catalog, launcher: Launcher, state: HomeState, finger: Finger) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val open = catalog.preferences.widgets.find { it.id == state.menuWidget }
    FingerMenu(
        item =
            open
                ?.takeUnless { state.isResizing }
                ?.let { OpenWidget(it, movesOf(it, catalog, state)) },
        keyOf = { it.widget.id },
        titleOf = {
            launcher.widgets
                .infoOf(it.widget.id)
                ?.loadLabel(context.packageManager)
                .orEmpty()
        },
        finger = finger,
        onDismiss = state::closeWidgetMenu
    ) { (widget, moves) ->
        val info = remember(widget.id) { launcher.widgets.infoOf(widget.id) }
        val isAside = widget.isAside
        val remove = if (isAside) R.string.remove else R.string.remove_from_home
        FingerMenuItem(remove, R.drawable.ic_close) {
            launcher.removeWidget(widget)
            state.closeWidgetMenu()
        }
        if (remember(widget.id) { launcher.widgets.sizesOf(widget.id) }?.isFixed == false) {
            FingerMenuItem(R.string.size_and_position, R.drawable.ic_resize) {
                state.isResizing = true
            }
        }
        for ((move, other) in moves) {
            MoveItem(move) {
                if (other == null) {
                    launcher.setWidgetsLow(move == WidgetMove.DOWN)
                } else {
                    launcher.swapWidgets(widget, other)
                }
                state.closeWidgetMenu()
                if (other != null) state.movedWidget = widget.id
            }
        }
        FingerMenuItem(
            if (isAside) R.string.to_home else R.string.to_widget_page,
            if (isAside) R.drawable.ic_home else R.drawable.ic_widgets
        ) {
            launcher.setAside(widget, !isAside)
            state.closeWidgetMenu()
            state.movedWidget = widget.id
        }
        if (info?.isReconfigurable == true && activity != null) {
            FingerMenuItem(R.string.configure, R.drawable.ic_settings) {
                context.tryOpen { launcher.widgets.configure(activity, widget.id, 0) }
                state.closeWidgetMenu()
            }
        }
    }
}

@Composable
private fun MoveItem(move: WidgetMove, onClick: () -> Unit) {
    val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
    val (text, icon, turn) =
        when (move) {
            WidgetMove.UP -> Triple(R.string.move_up, R.drawable.ic_up, 0f)

            WidgetMove.DOWN -> Triple(R.string.move_down, R.drawable.ic_up, 180f)

            WidgetMove.PREVIOUS_PAGE ->
                Triple(R.string.to_previous_page, R.drawable.ic_next_page, 180f)

            WidgetMove.NEXT_PAGE -> Triple(R.string.to_next_page, R.drawable.ic_next_page, 0f)

            else ->
                if ((move == WidgetMove.BACK) == isLtr) {
                    Triple(R.string.move_left, R.drawable.ic_up, -90f)
                } else {
                    Triple(R.string.move_right, R.drawable.ic_up, 90f)
                }
        }
    FingerMenuItem(
        text = stringResource(text),
        icon = { Icon(painterResource(icon), null, Modifier.rotate(turn)) },
        onClick = onClick
    )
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

private fun movesOf(
    widget: Widget,
    catalog: Catalog,
    state: HomeState
): List<Pair<WidgetMove, Widget?>> {
    val (neighbors, places) = placesOf(widget, catalog, state)
    val area = if (widget.isAside) state.asideWidgets else state.homeWidgets
    val moves = movesOf(neighbors.indexOf(widget), places, area.spans, area.pagesFor)
    // From the clock to the apps and back they all go together.
    val forAll = if (catalog.preferences.widgetsLow) WidgetMove.UP else WidgetMove.DOWN
    val canAllGo = !widget.isAside && state.hasSpareHeight
    return WidgetMove.entries.mapNotNull { move ->
        val other = moves[move]?.let(neighbors::getOrNull)
        if (other != null || (canAllGo && move == forAll)) move to other else null
    }
}

/** The widgets around [widget], itself included, and how they stand. */
fun placesOf(widget: Widget, catalog: Catalog, state: HomeState): Pair<List<Widget>, WidgetPlaces> =
    if (widget.isAside) {
        catalog.preferences.asideWidgets to state.asideWidgets.places
    } else {
        catalog.preferences.homeWidgets to state.homeWidgets.places
    }

private val AppWidgetProviderInfo.isReconfigurable: Boolean
    get() =
        configure != null &&
            widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_RECONFIGURABLE != 0
