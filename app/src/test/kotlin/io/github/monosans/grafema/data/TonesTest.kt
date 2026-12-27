package io.github.monosans.grafema.data

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TonesTest {
    @Test
    fun `text is readable in every hue`() {
        for (hue in 0..360) {
            val tones = primaryTones(hue)
            for ((text, background) in listOf(100 to 40, 30 to 90, 20 to 80, 90 to 30)) {
                val contrast = contrast(tones[text], tones[background])
                assertTrue("$text on $background in $hue: $contrast", contrast >= 4.5f)
            }
        }
    }

    @Test
    fun `the ends are black and white`() {
        assertEquals(Color.Black, primaryTones(LOGO_HUE)[0])
        assertEquals(Color.White, primaryTones(LOGO_HUE)[100])
    }

    private fun contrast(one: Color, other: Color): Float {
        val (dark, light) = listOf(one.luminance(), other.luminance()).sorted()
        return (light + 0.05f) / (dark + 0.05f)
    }
}
