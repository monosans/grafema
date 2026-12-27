package io.github.monosans.grafema.ui

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import io.github.monosans.grafema.data.RailSide
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class LetterRailTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val picked = mutableListOf<String>()

    @Test
    fun `the thumb that came last picks and the other one waits`() {
        showBothSides()
        touch {
            down(0, letter(RailSide.START, 0))
            down(1, letter(RailSide.END, 3))
            moveTo(0, letter(RailSide.START, 1))
            moveTo(1, letter(RailSide.END, 2))
            moveTo(0, letter(RailSide.START, 2))
        }
        assertEquals(listOf("START 0", "END 3", "END 2"), picked)
    }

    @Test
    fun `a thumb goes on once the other one is gone and it moves`() {
        showBothSides()
        touch {
            down(0, letter(RailSide.START, 0))
            down(1, letter(RailSide.END, 3))
            moveTo(0, letter(RailSide.START, 1))
            up(1)
            moveBy(0, Offset(0f, 1f))
        }
        assertEquals(listOf("START 0", "END 3"), picked)
        touch {
            moveTo(0, letter(RailSide.START, 2))
            up(0)
        }
        assertEquals(listOf("START 0", "END 3", "START 2"), picked)
    }

    @Test
    fun `a thumb that has rested picks its own letter again once it moves`() {
        showBothSides()
        touch {
            down(0, letter(RailSide.START, 1) - Offset(0f, 10.dp.toPx()))
            down(1, letter(RailSide.END, 3))
            up(1)
            moveBy(0, Offset(0f, 20.dp.toPx()))
            up(0)
        }
        assertEquals(listOf("START 1", "END 3", "START 1"), picked)
    }

    @Test
    fun `a thumb that waited and left takes nothing from the other one`() {
        showBothSides()
        touch {
            down(0, letter(RailSide.START, 0))
            down(1, letter(RailSide.END, 3))
            up(0)
            moveTo(1, letter(RailSide.END, 2))
            down(0, letter(RailSide.START, 0))
            up(0)
            moveTo(1, letter(RailSide.END, 0))
        }
        assertEquals(listOf("START 0", "END 3", "END 2", "START 0", "END 0"), picked)
    }

    private fun showBothSides() {
        ActivityScenario.launch(HomeActivity::class.java).onActivity {
            it.setContent { BothSides() }
        }
    }

    @Composable
    private fun BothSides() {
        val hold = remember { RailHold() }
        Row(Modifier.testTag("rails").width(WIDTH * 2).height(CELL * LETTERS.size)) {
            for (side in RailSide.entries) {
                LetterRail(
                    letters = LETTERS,
                    current = { null },
                    pressed = false,
                    side = side,
                    hold = hold,
                    color = { Color.White },
                    onLetter = { picked += "$side $it" },
                    modifier = Modifier.width(WIDTH).height(CELL * LETTERS.size)
                )
            }
        }
    }

    private fun touch(block: TouchInjectionScope.() -> Unit) {
        compose.onNodeWithTag("rails").performTouchInput(block)
    }

    private fun TouchInjectionScope.letter(side: RailSide, index: Int): Offset {
        val x = if (side == RailSide.START) WIDTH / 2 else WIDTH * 1.5f
        return Offset(x.toPx(), (CELL * (index + 0.5f)).toPx())
    }

    private companion object {
        val LETTERS = listOf("A", "B", "C", "D")
        val WIDTH = 48.dp
        val CELL = 28.dp
    }
}
