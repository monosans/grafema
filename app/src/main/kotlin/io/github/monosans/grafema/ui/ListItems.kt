package io.github.monosans.grafema.ui

import io.github.monosans.grafema.data.App
import io.github.monosans.grafema.data.ListLayoutChoice
import io.github.monosans.grafema.data.Section
import kotlin.math.ceil

/**
 * A row of apps under one letter: one app on a phone, several on a wide screen or in a grid.
 *
 * @property columns How many apps have room in it.
 * @property isGrid Whether the names stand below the icons.
 */
class ListItem(
    val section: Int,
    val letter: String,
    val isFirst: Boolean,
    val apps: List<App>,
    val columns: Int,
    val isGrid: Boolean
) {
    /** An app under several letters needs a key for each of them. */
    val key get() = "$letter/${apps.first().key}"
}

/** Sections laid out one after another, the letter standing next to its first app. */
class ListItems(sections: List<Section>, room: ListRoom) {
    val letters = sections.map { it.letter }
    private val most = sections.maxOfOrNull { it.apps.size } ?: 0
    private val rowsPerSection =
        sections.mapIndexed { position, section ->
            val gridColumns = room.gridColumnsFor(section.apps.size, most)
            val columns = gridColumns ?: room.columns
            section.apps.chunked(columns).mapIndexed { index, apps ->
                ListItem(position, section.letter, index == 0, apps, columns, gridColumns != null)
            }
        }
    val items = rowsPerSection.flatten()

    /** @param rowHeight That of a list. */
    fun heights(rowHeight: Float, tileHeight: Float): List<Rows> = rowsPerSection.map {
        Rows(it.size, if (it.first().isGrid) tileHeight else rowHeight)
    }
}

/**
 * How much of the list a thumb reaches: from the top of the letters on the edge, whose height the
 * user chooses, to the bottom of the screen. A letter with more apps than that shows them in a grid,
 * which brings them all together next to the finger, unless the user has chosen one for all letters.
 *
 * @property columns How many apps stand side by side in the list.
 * @property rows How many rows of the list are within reach.
 * @property gridColumns How many icons may stand side by side: with fewer the names would gain
 * nothing, with more too little of them would be left.
 * @property gridRows How many rows of a grid are within reach.
 */
data class ListRoom(
    val columns: Int,
    val rows: Int,
    val gridColumns: IntRange,
    val gridRows: Int,
    val layout: ListLayoutChoice = ListLayoutChoice.AUTO
) {
    /**
     * As few as keep [count] apps within reach, for the names. A grid for all letters goes by the one
     * with the [most] apps, so that the icons line up. Null for a list.
     */
    fun gridColumnsFor(count: Int, most: Int = count): Int? = when (layout) {
        ListLayoutChoice.LIST -> null

        ListLayoutChoice.GRID ->
            gridColumns.run { firstOrNull { most <= it * gridRows } ?: last }.takeIf { it > 1 }

        ListLayoutChoice.AUTO if count <= columns * rows || gridColumns.last <= columns -> null

        ListLayoutChoice.AUTO ->
            gridColumns.firstOrNull { it > columns && count <= it * gridRows } ?: gridColumns.last
    }
}

/**
 * How many icons may stand side by side under a letter where [fitting] names have room, a part of
 * one included. Two save too little height, so three stand a bit closer if they have to.
 */
fun letterColumns(fitting: Float): IntRange {
    val most = maxOf(fitting, minOf(3f, fitting * TIGHT)).toInt().coerceAtLeast(1)
    return ceil(fitting / ROOMY).toInt().coerceAtLeast(3).coerceAtMost(most)..most
}

/** How much wider than it has to be a name gets at most. Nearly all fit into that. */
private const val ROOMY = 1.5f

/** What still leaves a name about nine letters on a phone. */
private const val TIGHT = 1.2f
