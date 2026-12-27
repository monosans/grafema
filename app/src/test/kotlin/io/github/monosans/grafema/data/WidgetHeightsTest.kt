package io.github.monosans.grafema.data

import android.view.View.MeasureSpec
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class WidgetHeightsTest {
    @Test
    fun `heights are rounded up to the rows of Android's own home screen`() {
        val heights = listOf(0f, 40f, 102f, 103f, 110f, 220f, 221f)
        assertEquals(listOf(1, 1, 1, 2, 2, 2, 3), heights.map(WidgetHeights::rowsFor))
        assertEquals(WidgetHeights(220, 102..338), WidgetHeights(least = 1, initial = 2, most = 3))
    }

    @Test
    fun `the height at first is always among the choices`() {
        assertEquals(WidgetHeights(220, 220..220), WidgetHeights(least = 3, initial = 2, most = 1))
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
