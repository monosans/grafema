package io.github.monosans.grafema.ui

/** The rows of a section, all of the same [height]. */
data class Rows(val count: Int, val height: Float)

/**
 * Where everything in the app list is, in pixels. How high the rows are is known, so it takes no
 * measuring.
 *
 * The section of a letter stands level with that letter on the rail, right next to the finger, but
 * never above the rail. That is as far as a thumb goes, so a long section only ever goes on below.
 *
 * @param rows Those of each section, in order. At least one section.
 * @param gap Empty space above every section.
 * @param top Where the rail begins.
 * @param bottom Where the navigation bar covers the screen.
 * @param letterAt Height of the middle of a letter on the rail by its index.
 */
class ListLayout(
    rows: List<Rows>,
    private val gap: Float,
    val height: Float,
    private val top: Float,
    private val bottom: Float,
    letterAt: (Int) -> Float
) {
    private class Placed(
        val row: Int,
        val rowHeight: Float,
        val offset: Float,
        val height: Float,
        val onScreen: Float
    )

    private val sections =
        run {
            val firstRows = rows.runningFold(0) { row, (count) -> row + count }
            val offsets =
                rows.runningFold(0f) { offset, (count, rowHeight) ->
                    offset + (gap + count * rowHeight)
                }
            rows.mapIndexed { index, (count, rowHeight) ->
                val sectionHeight = count * rowHeight
                val onScreen =
                    (letterAt(index) - sectionHeight / 2)
                        .coerceAtMost(bottom - sectionHeight)
                        .coerceAtLeast(top)
                Placed(firstRows[index], rowHeight, offsets[index], sectionHeight, onScreen)
            }
        }

    /** The space the first and the last section need to get to their letters. */
    val paddingTop = (sections.first().onScreen - gap).coerceAtLeast(0f)
    val paddingBottom =
        sections.last().run {
            (this@ListLayout.height - onScreen - height)
                .coerceAtLeast(this@ListLayout.height - bottom)
        }

    fun firstRowOf(section: Int): Int = sections[section].row

    /** How far the list is scrolled when [section], or the closest there is, stands at its letter. */
    fun scrollOf(section: Int): Float {
        val index = section.coerceIn(sections.indices)
        return sections[index].offset + offsetOf(index)
    }

    /** The same distance counted from the first row of [section]. */
    fun offsetOf(section: Int): Float = paddingTop + gap - sections[section].onScreen

    /** How far the list is scrolled when the first [row] in sight has [offset] pixels cut off. */
    fun scrollAt(row: Int, offset: Int): Float {
        val section = sections.last { it.row <= row }
        val above = row - section.row
        return section.offset + above * section.rowHeight + (if (above > 0) gap else 0f) + offset
    }

    /** The section that stands at its letter, with a fraction on the way to the next one. */
    fun positionAt(scroll: Float): Float {
        val next = sections.indices.firstOrNull { scrollOf(it) > scroll }
        if (next == null) return sections.lastIndex.toFloat()
        if (next == 0) return 0f
        val start = scrollOf(next - 1)
        return next - 1 + (scroll - start) / (scrollOf(next) - start)
    }

    /** The section closest to its letter. One that is too long for it stays there while it passes. */
    fun sectionAt(scroll: Float): Int = sections.indices.minBy { index ->
        val start = scrollOf(index)
        val end = start + (sections[index].height - (bottom - top)).coerceAtLeast(0f)
        maxOf(start - scroll, scroll - end, 0f)
    }
}
