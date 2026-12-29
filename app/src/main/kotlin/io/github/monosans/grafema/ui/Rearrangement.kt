package io.github.monosans.grafema.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.IntOffset
import io.github.monosans.grafema.data.App

/**
 * The way of the apps in rows for several to where they stand now. When one goes, those after it
 * fill the gap, some of them from the row below. A lazy list by itself moves only whole rows.
 *
 * @param before Where they stood.
 * @param now Where they stand.
 */
@Stable
class Rearrangement(private val before: Map<Spot, App>, now: Map<Spot, App>) {
    private val old = before.byApp()
    private val new = now.byApp()
    private val progress = Animatable(if (old.isEmpty() || old == new) 1f else 0f)

    /** What is left of the way, from 1 to 0. */
    val rest: Float get() = 1f - progress.value

    /** What is left to see of what has gone. It makes way for those that come. */
    val presence: Float get() = rest * rest
    private val isOver by derivedStateOf { progress.value == 1f }

    /** At the pace of the rows below, which the list moves. */
    suspend fun run() {
        progress.animateTo(1f, spring(stiffness = GLIDE_STIFFNESS))
    }

    /** The app that has just gone from that [spot], until the others are at their places. */
    fun goneFrom(spot: Spot): App? =
        before[spot]?.takeIf { spot.letter to it.key !in new && !isOver }

    /** How many columns and rows the [app] was away from that [spot]. */
    fun wayTo(spot: Spot, app: App): IntOffset {
        val from = old[spot.letter to app.key] ?: return IntOffset.Zero
        // Rows of another kind have cells of another size.
        if (from.copy(row = spot.row, column = spot.column) != spot) return IntOffset.Zero
        return IntOffset(from.column - spot.column, from.row - spot.row)
    }

    private fun Map<Spot, App>.byApp(): Map<Pair<String, String>, Spot> =
        entries.associate { (spot, app) -> (spot.letter to app.key) to spot }
}

/** @param isAtEnd See [ListItem.appAt]. */
@Composable
fun rememberRearrangement(items: ListItems, isAtEnd: Boolean): Rearrangement {
    val spots = remember(items, isAtEnd) { items.spots(isAtEnd) }
    val last = remember { LastSpots(spots) }
    // The same order again must not end a way that is not over.
    val rearrangement =
        remember(spots.mapValues { it.value.key }) {
            Rearrangement(last.spots, spots).also { last.spots = spots }
        }
    LaunchedEffect(rearrangement) { rearrangement.run() }
    return rearrangement
}

private class LastSpots(var spots: Map<Spot, App>)
