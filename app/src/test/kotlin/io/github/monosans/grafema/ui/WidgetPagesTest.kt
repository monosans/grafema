package io.github.monosans.grafema.ui

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

class WidgetPagesTest {
    private val heights = listOf(100.dp, 200.dp, 60.dp, 80.dp)

    @Test
    fun `widgets stand one below the other as long as there is room`() {
        assertEquals(
            WidgetStack(listOf(listOf(0, 1, 2, 3)), 440.dp),
            stackOf(heights, room = 440.dp, most = 500.dp)
        )
    }

    @Test
    fun `small widgets share a page as high as the highest widget`() {
        assertEquals(
            WidgetStack(listOf(listOf(0), listOf(1), listOf(2, 3)), 200.dp),
            stackOf(heights, room = 439.dp, most = 500.dp)
        )
    }

    @Test
    fun `a widget shrinks rather than scroll`() {
        assertEquals(
            WidgetStack(listOf(listOf(0), listOf(1), listOf(2, 3)), 150.dp),
            stackOf(heights, room = 0.dp, most = 150.dp)
        )
        assertEquals(
            WidgetStack(listOf(listOf(0)), 90.dp),
            stackOf(heights.take(1), room = 0.dp, most = 90.dp)
        )
    }
}
