package io.github.monosans.grafema.ui

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import io.github.monosans.grafema.data.App
import io.github.monosans.grafema.data.ListLayoutChoice
import io.github.monosans.grafema.data.Section
import io.github.monosans.grafema.fakeApp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class GlidingAppsTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val names = listOf("Alpha", "Atlas", "Avenue", "Axis", "Azure")
    private val apps = names.map { App(fakeApp(it), it) }

    /** How high on the screen each app is, as long as it is there. */
    private val heights = mutableMapOf<String, Float>()

    private var shown by mutableStateOf(apps.take(3))

    private fun show(cells: AppCells) {
        ActivityScenario.launch(HomeActivity::class.java).onActivity { activity ->
            activity.setContent {
                Box {
                    GlidingApps(shown, cells, shrink = false) { app, modifier ->
                        Box(
                            modifier.onGloballyPositioned {
                                heights[app.name] = it.positionInRoot().y
                            }
                        )
                        DisposableEffect(app.name) { onDispose { heights -= app.name } }
                    }
                }
            }
        }
        compose.waitForIdle()
        assertEquals(names.take(3).toSet(), heights.keys)
    }

    @Test
    fun `an app that goes fades where it was while the others close the gap`() {
        show(AppCells(1, 100.dp, 50.dp))
        val before = heights.toMap()

        compose.mainClock.autoAdvance = false
        compose.runOnUiThread { shown -= apps[1] }
        repeat(6) {
            compose.mainClock.advanceTimeByFrame()
            compose.waitForIdle()
        }
        assertEquals(before["Alpha"], heights["Alpha"])
        assertEquals(before["Atlas"], heights["Atlas"])
        val onItsWay = heights.getValue("Avenue")
        assertTrue(
            "$onItsWay $before",
            onItsWay > before.getValue("Atlas") && onItsWay < before.getValue("Avenue")
        )

        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        assertEquals(setOf("Alpha", "Avenue"), heights.keys)
        assertEquals(before["Atlas"], heights["Avenue"])
    }

    @Test
    fun `apps that come back at once stay`() {
        show(AppCells(3, 300.dp, 50.dp))
        compose.mainClock.autoAdvance = false
        compose.runOnUiThread { shown = emptyList() }
        compose.mainClock.advanceTimeBy(50)
        compose.runOnUiThread { shown = apps.take(3) }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        assertEquals(names.take(3).toSet(), heights.keys)
    }

    @Test
    fun `apps in the list fill the gap from the row below`() {
        val before = itemsOf(apps)
        val after = itemsOf(apps - apps[0])
        val rearrangement = Rearrangement(before.spots(false), after.spots(false))
        val (first, second) = after.items
        assertEquals(apps[0], rearrangement.goneFrom(first.spotAt(0)))
        assertNull(rearrangement.goneFrom(first.spotAt(1)))
        assertEquals(IntOffset(1, 0), rearrangement.wayTo(first.spotAt(0), apps[1]))
        // The third stood at the start of the second row and is now at the end of the first.
        assertEquals(IntOffset(-1, 1), rearrangement.wayTo(first.spotAt(1), apps[2]))
        assertEquals(IntOffset(1, 0), rearrangement.wayTo(second.spotAt(0), apps[3]))
        assertEquals(before.items.take(2).map(ListItem::key), after.items.map(ListItem::key))
    }

    @Test
    fun `apps at the end of a row that isn't full stay in line with the others`() {
        val items = itemsOf(apps)
        assertEquals(apps[4], items.items.last().appAt(1, isAtEnd = true))
        assertNull(items.items.last().appAt(0, isAtEnd = true))
        assertEquals(apps[4], items.items.last().appAt(0, isAtEnd = false))
    }

    @Test
    fun `the first look at the list moves nothing`() {
        val spots = itemsOf(apps).spots(false)
        assertEquals(0f, Rearrangement(spots, spots).rest)
        assertEquals(0f, Rearrangement(emptyMap(), spots).rest)
    }

    private fun itemsOf(apps: List<App>) = ListItems(
        listOf(Section("A", apps)),
        ListRoom(columns = 1, rows = 5, gridColumns = 2, ListLayoutChoice.GRID)
    )
}
