package io.github.monosans.grafema.ui

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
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

    private val pressed = mutableListOf<String>()

    private var shown by mutableStateOf(apps.take(3))

    private fun show(cells: AppCells) {
        ActivityScenario.launch(HomeActivity::class.java).onActivity { activity ->
            activity.setContent {
                Box {
                    GlidingApps(shown, cells, shrink = false) { app, isGone, modifier ->
                        val press = { pressed += app.name }.takeUnless { isGone }
                        Box(
                            modifier
                                .onGloballyPositioned {
                                    heights[app.name] = it.positionInRoot().y
                                }.pressable(press) {}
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
    fun `an app that goes on its way to another place fades right there`() {
        show(AppCells(1, 100.dp, 50.dp))
        val before = heights.toMap()
        fun run(frames: Int) = repeat(frames) {
            compose.mainClock.advanceTimeByFrame()
            compose.waitForIdle()
        }

        compose.mainClock.autoAdvance = false
        compose.runOnUiThread { shown -= apps[0] }
        run(6)
        val onItsWay = heights.getValue("Atlas")
        assertTrue(
            "$onItsWay $before",
            onItsWay > before.getValue("Alpha") && onItsWay < before.getValue("Atlas")
        )
        compose.runOnUiThread { shown -= apps[1] }
        run(1)
        val stopped = heights.getValue("Atlas")
        assertTrue("$stopped $onItsWay", stopped > before.getValue("Alpha") && stopped <= onItsWay)
        val next = heights.getValue("Avenue")
        run(5)
        assertEquals(stopped, heights["Atlas"])
        assertTrue(heights.getValue("Avenue") < next)

        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        assertEquals(mapOf("Avenue" to before["Alpha"]), heights)
    }

    @Test
    fun `an app that fades can't be opened`() {
        show(AppCells(1, 100.dp, 50.dp))
        fun press(name: String) = compose.onRoot().performTouchInput {
            click(Offset(10f, heights.getValue(name) + 10f))
        }
        press("Avenue")
        compose.waitUntil { pressed == listOf("Avenue") }

        compose.mainClock.autoAdvance = false
        compose.runOnUiThread { shown -= apps[2] }
        compose.mainClock.advanceTimeByFrame()
        compose.waitForIdle()
        assertTrue("Avenue" in heights)
        press("Avenue")
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        assertEquals(listOf("Avenue"), pressed)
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
        val rearrangement =
            Rearrangement(after.spots(false), Rearrangement(before.spots(false)))
        val first = after.items.first()
        assertEquals(apps[0], rearrangement.goneFrom(first.spotAt(0)).single().app)
        assertTrue(rearrangement.goneFrom(first.spotAt(1)).isEmpty())
        assertEquals(Offset(1f, 0f), rearrangement.wayOf("A", apps[1]))
        // The third stood at the start of the second row and is now at the end of the first.
        assertEquals(Offset(-1f, 1f), rearrangement.wayOf("A", apps[2]))
        assertEquals(Offset(1f, 0f), rearrangement.wayOf("A", apps[3]))
        assertEquals(before.items.take(2).map(ListItem::key), after.items.map(ListItem::key))
    }

    @Test
    fun `an app that goes while others are on their way stops none of them`() {
        val first = Rearrangement(spotsOf(apps - apps[0]), Rearrangement(spotsOf(apps)))
        compose.mainClock.autoAdvance = false
        ActivityScenario.launch(HomeActivity::class.java).onActivity { activity ->
            activity.setContent { LaunchedEffect(Unit) { first.run() } }
        }
        compose.mainClock.advanceTimeUntil { first.rest < 0.7f }
        val rest = first.rest
        assertTrue("$rest", rest > 0f)

        val second = Rearrangement(spotsOf(apps - apps[0] - apps[1]), first)
        val gone = second.goneFrom(Spot("A", 0, 0, 2, true))
        assertEquals(listOf(apps[0], apps[1]), gone.map(PlacedAt::app))
        assertEquals(listOf(Offset.Zero, Offset(rest, 0f)), gone.map(PlacedAt::way))
        assertEquals(listOf(rest * rest, 1f), gone.map(second::presenceOf))
        // The third was on its way from the second row to the end of the first.
        assertEquals(Offset(1f - rest, rest), second.wayOf("A", apps[2]))
    }

    @Test
    fun `an app that goes along with its row fades below the last one`() {
        val rearrangement = Rearrangement(spotsOf(apps - apps[4]), Rearrangement(spotsOf(apps)))
        val gone = rearrangement.goneFrom(Spot("A", 1, 0, 2, true)).single()
        assertEquals(apps[4], gone.app)
        assertEquals(Offset(0f, 1f), gone.way)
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
        assertEquals(0f, Rearrangement(spots).rest)
        assertEquals(0f, Rearrangement(spots, Rearrangement(spots)).rest)
        assertEquals(0f, Rearrangement(spots, Rearrangement(emptyMap())).rest)
    }

    private fun spotsOf(apps: List<App>) = itemsOf(apps).spots(false)

    private fun itemsOf(apps: List<App>) = ListItems(
        listOf(Section("A", apps)),
        ListRoom(columns = 1, rows = 5, gridColumns = 2, ListLayoutChoice.GRID)
    )
}
