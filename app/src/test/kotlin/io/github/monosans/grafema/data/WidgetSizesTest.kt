package io.github.monosans.grafema.data

import android.view.View.MeasureSpec
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class WidgetSizesTest {
    @Test
    fun `sizes are rounded up to the cells of Android's own home screen`() {
        val widths = listOf(40f, 110f, 130f, 180f, 276f, 600f)
        assertEquals(listOf(1, 2, 2, 3, 4, 4), widths.map(WidgetSizes::columnsFor))
        val heights = listOf(0f, 40f, 102f, 103f, 110f, 220f, 221f)
        assertEquals(listOf(1, 1, 1, 2, 2, 2, 3), heights.map(WidgetSizes::rowsFor))
    }

    @Test
    fun `heights are those of whole rows`() {
        assertEquals(listOf(102, 220, 338), listOf(1, 2, 3).map(WidgetSizes::heightOf))
        assertEquals(listOf(0, 1, 1, 2), listOf(101f, 102f, 219f, 220f).map(WidgetSizes::rowsIn))
        assertEquals(2, Widget(1, height = 171).rows)
    }

    @Test
    fun `the size at first is always among the choices`() {
        assertEquals(CellRange(2, 1..4), CellRange.of(2, least = 1, most = 4, canChange = true))
        assertEquals(CellRange(2, 2..2), CellRange.of(2, least = 3, most = 1, canChange = true))
        assertEquals(CellRange(2, 2..2), CellRange.of(2, least = 1, most = 4, canChange = false))
    }

    @Test
    fun `a widget with too little space gets smaller as a whole`() {
        val context = RuntimeEnvironment.getApplication()
        val widget = WidgetView(context)
        val frame = WidgetFrame(context)
        frame.least = 200
        frame.addView(widget)

        fun showIn(height: Int): Triple<Int, Int, Float> {
            frame.measure(
                MeasureSpec.makeMeasureSpec(300, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY)
            )
            frame.layout(0, 0, 300, height)
            return Triple(widget.width, widget.height, widget.scaleY)
        }
        assertEquals(Triple(600, 200, 0.5f), showIn(100))
        assertEquals(Triple(300, 250, 1f), showIn(250))
    }
}
