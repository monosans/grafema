package io.github.monosans.grafema.ui

import androidx.activity.compose.setContent
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SliderState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalMaterial3Api::class)
@RunWith(RobolectricTestRunner::class)
class NumberSliderTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private var value by mutableIntStateOf(40)
    private lateinit var state: SliderState

    private fun show() {
        ActivityScenario.launch(HomeActivity::class.java).onActivity { activity ->
            activity.setContent { state = rememberSliderState(value, 40..100) }
        }
        compose.waitForIdle()
    }

    /** Stops halfway to the new value. */
    private fun glideTo(number: Int) {
        compose.mainClock.autoAdvance = false
        value = number
        Snapshot.sendApplyNotifications()
        compose.mainClock.advanceTimeBy(100)
        assertTrue("${state.value}", state.value > 40f && state.value < number)
    }

    @Test
    fun `a slider glides to a number chosen in another way`() {
        show()
        glideTo(80)
        compose.mainClock.autoAdvance = true
        compose.runOnIdle { assertEquals(80, state.number) }
    }

    @Test
    fun `a finger stops the slider on its way`() {
        show()
        glideTo(80)
        state.value = 95f
        compose.mainClock.autoAdvance = true
        compose.runOnIdle { assertEquals(95, state.number) }
    }
}
