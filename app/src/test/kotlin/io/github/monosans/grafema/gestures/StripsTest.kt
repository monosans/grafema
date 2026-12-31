package io.github.monosans.grafema.gestures

import android.graphics.Insets
import android.graphics.Rect
import android.view.WindowInsets
import android.view.WindowMetrics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class StripsTest {
    private val phone =
        Surroundings(
            width = 1000,
            height = 2000,
            hasButtons = false,
            buttons = Insets.of(0, 100, 0, 0),
            keyboard = 0,
            letters = emptySet()
        )

    @Test
    fun `only a sideways full screen is risky`() {
        val bars = WindowInsets.Type.statusBars()
        fun isRisky(width: Int, height: Int, showsBar: Boolean): Boolean {
            val insets =
                WindowInsets
                    .Builder()
                    .setInsetsIgnoringVisibility(bars, Insets.of(0, 100, 0, 0))
                    .setVisible(bars, showsBar)
                    .build()
            return WindowMetrics(Rect(0, 0, width, height), insets, 1f).isRisky
        }
        assertTrue(isRisky(2000, 1000, showsBar = false))
        assertFalse(isRisky(2000, 1000, showsBar = true))
        assertFalse(isRisky(1000, 2000, showsBar = false))
    }

    @Test
    fun `without buttons every edge has a strip and they don't overlap`() {
        val strips = stripsIn(phone, 30, 30)
        assertEquals(
            mapOf(
                Edge.BOTTOM to Rect(0, 1970, 1000, 2000),
                Edge.LEFT to Rect(0, 500, 30, 1970),
                Edge.RIGHT to Rect(970, 500, 1000, 1970)
            ),
            strips
        )
    }

    @Test
    fun `wider sides leave the bottom as it is`() {
        assertEquals(
            mapOf(
                Edge.BOTTOM to Rect(0, 1970, 1000, 2000),
                Edge.LEFT to Rect(0, 500, 50, 1970),
                Edge.RIGHT to Rect(950, 500, 1000, 1970)
            ),
            stripsIn(phone, sideWidth = 50, bottomHeight = 30)
        )
    }

    @Test
    fun `with buttons a swipe from the very bottom still goes home`() {
        val below = phone.copy(hasButtons = true, buttons = Insets.of(0, 100, 0, 120))
        assertEquals(
            mapOf(
                Edge.BOTTOM to Rect(0, 1970, 1000, 2000),
                Edge.LEFT to Rect(0, 500, 30, 1880),
                Edge.RIGHT to Rect(970, 500, 1000, 1880)
            ),
            stripsIn(below, 30, 30)
        )
        val typing = stripsIn(below.copy(keyboard = 900), 30, 30)
        assertEquals(Rect(0, 1970, 1000, 2000), typing[Edge.BOTTOM])
        val aside = phone.copy(hasButtons = true, buttons = Insets.of(0, 100, 120, 0))
        assertEquals(Rect(850, 500, 880, 1970), stripsIn(aside, 30, 30)[Edge.RIGHT])
        assertEquals(Rect(0, 1970, 880, 2000), stripsIn(aside, 30, 30)[Edge.BOTTOM])
        // A video in full screen hides them, a swipe from the bottom brings them back.
        val hidden = phone.copy(hasButtons = true, buttons = Insets.NONE)
        assertNull(stripsIn(hidden, 30, 30)[Edge.BOTTOM])
    }

    @Test
    fun `the sides stay off the keys of a keyboard, and the way home stays open`() {
        val strips = stripsIn(phone.copy(keyboard = 800), 30, 30)
        assertEquals(Rect(0, 500, 30, 1200), strips[Edge.LEFT])
        assertEquals(Rect(0, 1970, 1000, 2000), strips[Edge.BOTTOM])
        assertEquals(setOf(Edge.BOTTOM), stripsIn(phone.copy(keyboard = 1600), 30, 30).keys)
    }

    @Test
    fun `the letters keep their edges`() {
        val strips = stripsIn(phone.copy(letters = setOf(Edge.RIGHT)), 30, 30)
        assertEquals(setOf(Edge.LEFT, Edge.BOTTOM), strips.keys)
    }

    @Test
    fun `a swipe counts once it is far enough, and turning back takes it back`() {
        val touch = touch(Edge.RIGHT, 995f, 1000f)
        touch.moveTo(990f, 1002f, 10)
        assertNull(touch.isSwipe)
        touch.moveTo(970f, 1010f, 20)
        assertEquals(true, touch.isSwipe)
        assertEquals(15f, touch.distance)
        assertFalse(touch.isFar)
        touch.moveTo(600f, 1100f, 400)
        assertTrue(touch.isFar)
        touch.moveTo(650f, 1100f, 420)
        assertTrue("A small step back is no regret", touch.isFar)
        touch.moveTo(700f, 1100f, 440)
        assertFalse(touch.isFar)
        touch.moveTo(650f, 1100f, 460)
        assertFalse(touch.isFar)
        touch.moveTo(600f, 1100f, 480)
        assertTrue(touch.isFar)
        touch.moveTo(980f, 1100f, 500)
        assertFalse(touch.isFar)
    }

    @Test
    fun `a swipe that turns along the edge doesn't count`() {
        val touch = touch(Edge.LEFT, 5f, 1000f)
        touch.moveTo(105f, 1000f, 20)
        assertTrue(touch.isFar)
        touch.moveTo(105f, 1300f, 60)
        assertFalse(touch.isFar)
    }

    @Test
    fun `a scroll along the edge is no swipe, wherever it goes after`() {
        val side = touch(Edge.LEFT, 5f, 1000f)
        side.moveTo(10f, 900f, 10)
        side.moveTo(300f, 900f, 50)
        assertEquals(false, side.isSwipe)
        assertFalse(side.isFar)
        val bottom = touch(Edge.BOTTOM, 500f, 1995f)
        bottom.moveTo(700f, 1980f, 10)
        assertEquals(false, bottom.isSwipe)
    }

    @Test
    fun `a finger that rested at a side is there for the app`() {
        val side = touch(Edge.LEFT, 5f, 1000f)
        side.moveTo(8f, 1000f, 200)
        side.moveTo(300f, 1000f, 600)
        assertEquals(false, side.isSwipe)
        val bottom = touch(Edge.BOTTOM, 500f, 1995f)
        bottom.moveTo(500f, 1500f, 600)
        assertTrue(bottom.isFar)
    }

    @Test
    fun `a swipe along the edge counts only where there is something to switch`() {
        fun touch(sideReach: Float?) =
            EdgeTouch(Edge.BOTTOM, 500f, 990f, 0, 10f, 50f, 100f, sideReach)
        val taken = touch(sideReach = 60f)
        taken.moveTo(530f, 985f, 0)
        assertEquals(1, taken.side)
        assertEquals(false, taken.isFar)
        taken.moveTo(600f, 980f, 0)
        assertEquals(true, taken.isFar)
        // The finger has turned back.
        taken.moveTo(480f, 980f, 0)
        assertEquals(false, taken.isFar)

        val left = touch(sideReach = null)
        left.moveTo(530f, 985f, 0)
        assertEquals(false, left.isSwipe)
        assertEquals(0, left.side)
    }

    @Test
    fun `a finger is on its way back once the swipe no longer counts`() {
        val far = EdgeTouch(Edge.BOTTOM, 500f, 990f, 0, 10f, 50f, 100f)
        far.moveTo(500f, 930f, 0)
        assertFalse(far.isReturning)
        // No hand is quite still.
        far.moveTo(500f, 941f, 0)
        far.moveTo(500f, 935f, 0)
        assertFalse(far.isReturning)
        far.moveTo(500f, 945f, 0)
        assertTrue(far.isReturning)

        // Too short to count, it returns the same way.
        val short = EdgeTouch(Edge.BOTTOM, 500f, 990f, 0, 10f, 50f, 100f)
        short.moveTo(500f, 950f, 0)
        assertFalse(short.isReturning)
        short.moveTo(500f, 970f, 0)
        assertTrue(short.isReturning)
    }

    private fun touch(edge: Edge, x: Float, y: Float) =
        EdgeTouch(edge, x, y, startTime = 0, slop = 10f, reach = 50f, regret = 100f)
}
