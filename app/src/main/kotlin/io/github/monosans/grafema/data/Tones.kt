package io.github.monosans.grafema.data

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/** The hue of the logo in degrees, the way [Tones] count them. */
const val LOGO_HUE = 285

/**
 * Shades of one color by their tone, as in Material: 0 is black and 100 is white. The tone is how
 * light a shade looks, so shades far enough apart are readable on each other in every hue.
 *
 * @param hue In degrees on the color wheel of Oklab.
 * @param chroma How colorful the shades are, as far as a screen can show it. 0 is gray.
 */
class Tones(hue: Int, private val chroma: Float) {
    private val a = cos(hue * PI / 180).toFloat()
    private val b = sin(hue * PI / 180).toFloat()

    operator fun get(tone: Int): Color {
        val luminance = if (tone > 8) ((tone + 16) / 116f).pow(3) else tone / 903.3f
        var darkest = 0f
        var lightest = 1f
        repeat(PRECISION) {
            val middle = (darkest + lightest) / 2
            if (luminanceOf(shade(middle)) < luminance) darkest = middle else lightest = middle
        }
        val (red, green, blue) = shade(lightest).map { it.coerceIn(0f, 1f) }
        return Color(red, green, blue, 1f, ColorSpaces.LinearSrgb).convert(ColorSpaces.Srgb)
    }

    /** As colorful as [chroma] asks for, or less where a screen has no such color. */
    private fun shade(lightness: Float): List<Float> {
        var chroma = chroma
        while (true) {
            val shade = linearRgb(lightness, a * chroma, b * chroma)
            if (chroma == 0f || shade.all { it in 0f..1f }) return shade
            chroma = if (chroma > FAINTEST) chroma * 0.95f else 0f
        }
    }

    private companion object {
        /** Halvings of the range, enough to tell 8-bit colors apart. */
        const val PRECISION = 12

        const val FAINTEST = 0.002f

        /** From Oklab, see https://bottosson.github.io/posts/oklab/. */
        fun linearRgb(lightness: Float, a: Float, b: Float): List<Float> {
            val l = (lightness + 0.39633778f * a + 0.21580376f * b).pow(3)
            val m = (lightness - 0.10556135f * a - 0.06385417f * b).pow(3)
            val s = (lightness - 0.08948418f * a - 1.2914855f * b).pow(3)
            return listOf(
                4.0767417f * l - 3.3077116f * m + 0.23096994f * s,
                -1.268438f * l + 2.6097574f * m - 0.34131938f * s,
                -0.0041960863f * l - 0.7034186f * m + 1.7076147f * s
            )
        }

        fun luminanceOf(linearRgb: List<Float>): Float =
            linearRgb.let { (red, green, blue) -> 0.2126f * red + 0.7152f * green + 0.0722f * blue }
    }
}

fun primaryTones(hue: Int) = Tones(hue, 0.12f)

fun secondaryTones(hue: Int) = Tones(hue, 0.047f)
