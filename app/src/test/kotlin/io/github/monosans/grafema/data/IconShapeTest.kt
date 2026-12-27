package io.github.monosans.grafema.data

import android.graphics.RectF
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class IconShapeTest {
    @Test
    fun `every shape fills the icon`() {
        for (shape in IconShape.entries) {
            val bounds = RectF()
            shape.path().computeBounds(bounds, true)
            assertEquals("$shape is too narrow", IconShape.SIZE, bounds.width(), TOLERANCE)
            assertEquals("$shape is too low", IconShape.SIZE, bounds.height(), TOLERANCE)
            assertEquals("$shape is off center", IconShape.SIZE / 2, bounds.centerX(), TOLERANCE)
        }
    }

    private companion object {
        const val TOLERANCE = 6f
    }
}
