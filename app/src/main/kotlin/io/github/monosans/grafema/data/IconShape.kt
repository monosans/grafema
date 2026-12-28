package io.github.monosans.grafema.data

import android.graphics.Matrix
import android.graphics.Path
import android.graphics.RectF
import android.graphics.drawable.AdaptiveIconDrawable
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.vector.PathParser
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.toPath

/**
 * What icons are cut out to: the shapes that Android 16 and later offer on a Pixel, and the squircle
 * of earlier versions.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
enum class IconShape(private val outline: () -> Path) {
    SYSTEM({ AdaptiveIconDrawable(null, null).iconMask.filled() }),
    CIRCLE({ MaterialShapes.Circle.outline() }),
    SQUARE({ MaterialShapes.Square.outline() }),
    SQUIRCLE({
        PathParser()
            .parsePathString("M50 0C10 0 0 10 0 50S10 100 50 100S100 90 100 50S90 0 50 0Z")
            .toPath()
            .asAndroidPath()
    }),
    COOKIE_4({ MaterialShapes.Cookie4Sided.outline() }),
    COOKIE_7({ MaterialShapes.Cookie7Sided.outline() }),
    ARCH({ MaterialShapes.Arch.outline() });

    /** The outline in a square whose sides are [SIZE] long. */
    fun path(): Path = outline()

    /**
     * Where the outline meets the line from the middle to the upper right corner: how far that is
     * from the left and from the bottom, as a share of [SIZE].
     */
    fun corner(): Float {
        val middle = SIZE / 2
        val points = path().approximate(0.5f).toList().chunked(3) { (_, x, y) -> x to y }
        val crossings =
            points.zipWithNext { (x, y), (nextX, nextY) ->
                // How far from the line the points are, on one side of it or on the other.
                val distance = x + y - SIZE
                val nextDistance = nextX + nextY - SIZE
                val isCrossing = distance * nextDistance <= 0f && distance != nextDistance
                if (!isCrossing) return@zipWithNext middle
                x + (nextX - x) * distance / (distance - nextDistance)
            }
        return crossings.max() / SIZE
    }

    companion object {
        const val SIZE = 100f
    }
}

private fun RoundedPolygon.outline() = toPath().filled()

/**
 * As on a Pixel, where every shape reaches the edges of the icon. Material leaves some space around
 * a few, and so may the maker of the phone, whose icons would come out smaller than the others.
 */
fun Path.filled(): Path = apply {
    val bounds = RectF()
    computeBounds(bounds, true)
    val icon = RectF(0f, 0f, IconShape.SIZE, IconShape.SIZE)
    transform(Matrix().apply { setRectToRect(bounds, icon, Matrix.ScaleToFit.CENTER) })
}
