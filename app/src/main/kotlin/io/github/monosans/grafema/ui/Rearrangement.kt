package io.github.monosans.grafema.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.geometry.Offset
import io.github.monosans.grafema.data.App

/**
 * The way of the apps in rows for several to where they stand now. When one goes, those after it
 * fill the gap, some of them from the row below. A lazy list by itself moves only whole rows.
 *
 * @param now Where they stand.
 * @param last What this one takes over from, maybe halfway.
 */
@Stable
class Rearrangement(now: Map<Spot, App>, last: Rearrangement? = null) {
    private val placed: Map<Pair<String, String>, PlacedAt> =
        now.entries.associate { (spot, app) ->
            val key = spot.letter to app.key
            key to
                PlacedAt(spot, app, last?.placed?.get(key)?.wayTo(spot, last.rest) ?: Offset.Zero)
        }

    /** The last one under each letter. */
    private val rows = now.keys.groupBy(Spot::letter) { it.row }.mapValues { it.value.max() }
    private val gone: List<PlacedAt> =
        last
            ?.run {
                gone.map { it.copy(presence = presenceOf(it)) } +
                    placed.values.map { it.copy(way = it.way * rest) }
            }.orEmpty()
            .filter { it.presence > 0f && it.spot.letter to it.app.key !in placed }
            .map { gone -> rows[gone.spot.letter]?.let(gone::notBelow) ?: gone }
    private val progress =
        Animatable(if (gone.isEmpty() && placed.values.all { it.way == Offset.Zero }) 1f else 0f)

    /** What is left of the way, from 1 to 0. */
    val rest: Float get() = 1f - progress.value
    private val isOver by derivedStateOf { progress.value == 1f }

    /** At the pace of the rows below, which the list moves. */
    suspend fun run() {
        progress.animateTo(1f, spring(stiffness = GLIDE_STIFFNESS))
    }

    /** The apps that have just gone from that [spot], until the others are at their places. */
    fun goneFrom(spot: Spot): List<PlacedAt> =
        if (isOver) emptyList() else gone.filter { it.spot == spot }

    /** What is left to see of one of the [gone]. It makes way for those that come. */
    fun presenceOf(gone: PlacedAt): Float = gone.presence * rest * rest

    /** How many columns and rows the [app] was away from its place under that [letter]. */
    fun wayOf(letter: String, app: App): Offset = placed[letter to app.key]?.way ?: Offset.Zero
}

/**
 * @property way How many columns and rows it was away from the [spot] when the apps began to move.
 * @property presence What there was to see of it then, from 0 to 1.
 */
data class PlacedAt(val spot: Spot, val app: App, val way: Offset, val presence: Float = 1f) {
    /** From where it is with [rest] of its way left. */
    fun wayTo(other: Spot, rest: Float): Offset {
        // Rows of another kind have cells of another size.
        if (spot.copy(row = other.row, column = other.column) != other) return Offset.Zero
        val columns = spot.column - other.column
        return Offset(columns.toFloat(), (spot.row - other.row).toFloat()) + way * rest
    }

    /** The same place on the screen, but as a part of that [row] if its own is no longer there. */
    fun notBelow(row: Int): PlacedAt {
        val spot = spot.copy(row = minOf(spot.row, row))
        return copy(spot = spot, way = wayTo(spot, 1f))
    }
}

/** @param isAtEnd See [ListItem.appAt]. */
@Composable
fun rememberRearrangement(items: ListItems, isAtEnd: Boolean): Rearrangement {
    val spots = remember(items, isAtEnd) { items.spots(isAtEnd) }
    val last = remember { LastRearrangement() }
    // The same order again must not end a way that is not over.
    val rearrangement =
        remember(spots.mapValues { it.value.key }) {
            // Each step of the last one would compose the whole list anew.
            Snapshot.withoutReadObservation { Rearrangement(spots, last.value) }
                .also { last.value = it }
        }
    LaunchedEffect(rearrangement) { rearrangement.run() }
    return rearrangement
}

private class LastRearrangement(var value: Rearrangement? = null)
