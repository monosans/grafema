package io.github.monosans.grafema.ui

import androidx.compose.runtime.MonotonicFrameClock
import androidx.compose.runtime.snapshots.Snapshot
import io.github.monosans.grafema.data.RailSide
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeStateTest {
    private val state = HomeState()
    private val frames = Frames()
    private val layout =
        ListLayout(listOf(Rows(1, 64f)), 16f, 640f, 64f, 600f, letterAt = { 100f })

    @Test
    fun `a list that is let go closes without showing up again`() {
        open()
        state.startPull(layout, RailSide.END)
        state.pull(-0.6f)
        state.endPull(opens = false, speed = -2f)
        settle()
        assertEquals(0f, state.openness)
        assertFalse(state.listOpen)
        assertEquals(frames.seen.sortedDescending(), frames.seen)
        assertTrue(frames.seen.all { it <= 0.41f })
    }

    @Test
    fun `a pulled list goes on from where the finger has left it`() {
        state.startPull(layout, RailSide.END)
        state.pull(0.5f)
        state.endPull(opens = true, speed = 2f)
        settle()
        assertEquals(1f, state.openness)
        assertEquals(frames.seen.sorted(), frames.seen)
        assertTrue(frames.seen.all { it >= 0.5f })
    }

    @Test
    fun `search results stay until they are out of sight`() {
        state.openSearch()
        settle()
        state.query = "a"
        state.goHome()
        assertEquals("a", state.query)
        settle()
        assertNull(state.query)
    }

    @Test
    fun `nobody sees the list go behind another app`() {
        open()
        state.goHome(animated = false)
        assertEquals(0f, state.openness)
    }

    @Test
    fun `the page beside the home screen is there as long as the user looks at it`() {
        assertEquals(1, state.pager.pageCount)
        state.hasAside = true
        assertEquals(2, state.pager.pageCount)
        state.pager.requestScrollToPage(1)
        state.hasAside = false
        assertEquals(2, state.pager.pageCount)
    }

    @Test
    fun `back leads from there to the home screen and not to another app`() {
        state.hasAside = true
        state.pager.requestScrollToPage(1)
        state.goBack()
        assertEquals(1, state.homePresses)
    }

    @Test
    fun `the home button turns the page at once where nobody sees it`() {
        state.hasAside = true
        state.pager.requestScrollToPage(1)
        open()
        state.goHome()
        assertTrue(state.isAside)
        state.openSearch()
        settle()
        state.startOver(animated = true)
        assertFalse(state.isAside)
    }

    private fun open() {
        state.openList(0, layout, RailSide.END)
        settle()
        assertEquals(1f, state.openness)
    }

    private fun settle() {
        frames.seen.clear()
        runBlocking(frames) { state.settle() }
        frames.seen += state.openness
    }

    /** Notes the openness before every frame. */
    private inner class Frames : MonotonicFrameClock {
        val seen = mutableListOf<Float>()
        private var time = 0L

        override suspend fun <R> withFrameNanos(onFrame: (Long) -> R): R {
            seen += state.openness
            time += 16_000_000
            return onFrame(time).also { Snapshot.sendApplyNotifications() }
        }
    }
}
