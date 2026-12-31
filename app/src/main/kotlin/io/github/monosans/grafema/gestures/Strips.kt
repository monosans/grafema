package io.github.monosans.grafema.gestures

import android.graphics.Insets
import android.graphics.Rect
import android.os.Build
import android.view.WindowInsets
import android.view.WindowMetrics
import androidx.annotation.RequiresApi
import kotlin.math.abs

/** The edges of the screen that swipes start from. */
enum class Edge { LEFT, RIGHT, BOTTOM }

/**
 * What the strips along the edges have to fit in with, in pixels.
 *
 * @property hasButtons Whether the phone has navigation buttons, even if a full screen hides them now.
 * @property buttons The space they take at the moment.
 * @property keyboard The height of the keyboard, 0 without one.
 * @property letters The edges with the letters of the launcher, which need the touches themselves.
 */
data class Surroundings(
    val width: Int,
    val height: Int,
    val hasButtons: Boolean,
    val buttons: Insets,
    val keyboard: Int,
    val letters: Set<Edge>
)

/** Where swipes start: in strips [sideWidth] wide at the sides and [bottomHeight] high at the bottom. */
fun stripsIn(screen: Surroundings, sideWidth: Int, bottomHeight: Int): Map<Edge, Rect> = buildMap {
    val left = screen.buttons.left
    val right = screen.width - screen.buttons.right
    val bottom = screen.height - screen.buttons.bottom
    val showsButtons = left > 0 || right < screen.width || bottom < screen.height
    // With buttons at the bottom it covers their lower part, since a finger that comes from
    // outside the screen touches them first. When a full screen has hidden the buttons, the swipe
    // that brings them back belongs to the system.
    if (!screen.hasButtons || showsButtons) {
        // It stays over a keyboard too, or there would be no way out of a chat. Without buttons a
        // keyboard has a row for its own ones there, and the keys are above it.
        put(Edge.BOTTOM, Rect(left, screen.height - bottomHeight, right, screen.height))
    }
    // The notifications come from the top, and apps have their menus in the corners there.
    val sideTop = screen.height / 4
    val sideBottom =
        minOf(
            bottom,
            screen.height - bottomHeight,
            screen.height - screen.keyboard
        )
    if (sideTop < sideBottom) {
        put(Edge.LEFT, Rect(left, sideTop, left + sideWidth, sideBottom))
        put(Edge.RIGHT, Rect(right - sideWidth, sideTop, right, sideBottom))
    }
    keys -= screen.letters
}

/** Whether an app has hidden the status bar. */
@get:RequiresApi(Build.VERSION_CODES.R)
val WindowMetrics.isFullScreen
    get() =
        !windowInsets.isVisible(WindowInsets.Type.statusBars()) &&
            windowInsets.getInsetsIgnoringVisibility(WindowInsets.Type.statusBars()) != Insets.NONE

/**
 * Whether a swipe is easily made by chance, as in a game or a video that fills the screen sideways.
 * Upright it is a photo, the camera or a book, which people leave all the time.
 */
@get:RequiresApi(Build.VERSION_CODES.R)
val WindowMetrics.isRisky
    get() = isFullScreen && bounds.width() > bounds.height()

/**
 * A touch that began in the strip along [edge].
 *
 * @property startTime When this finger came down. Another one may have started the touch before.
 * @param slop How far a finger moves without meaning to.
 * @param reach How far it has to go for a swipe to count.
 * @param regret How far it has to turn back for the swipe to stop counting, or to count again.
 * @param sideReach The same as [reach] for a swipe along the edge, or null if there is none.
 */
class EdgeTouch(
    val edge: Edge,
    val startX: Float,
    val startY: Float,
    val startTime: Long,
    private val slop: Float,
    private val reach: Float,
    private val regret: Float,
    private val sideReach: Float? = null
) {
    /** Where a swipe along the edge goes: 1 to the right, -1 to the left, 0 if it is none. */
    var side = 0
        private set

    /** Whether this is a swipe and not something for the app below. Null until the finger has gone somewhere. */
    var isSwipe: Boolean? = null
        private set

    /** Whether letting go now does what the swipe is for. */
    var isFar = false
        private set

    /** How far the finger has gone from the edge, without what it took to tell a swipe from a tap. */
    var distance = 0f
        private set

    /** Whether the finger is on its way back to the edge. */
    val isReturning get() = !isFar && distance < farthest - minOf(slop, farthest / 2)

    private var farthest = 0f

    /** The point the finger last turned at. */
    private var turn = Float.NEGATIVE_INFINITY

    /** Follows the finger to where it is at [time]. */
    fun moveTo(x: Float, y: Float, time: Long) {
        val right = x - startX
        val down = y - startY
        val (inward, along) =
            when {
                side != 0 -> right * side to abs(down)
                edge == Edge.LEFT -> right to abs(down)
                edge == Edge.RIGHT -> -right to abs(down)
                else -> -down to abs(right)
            }
        if (isSwipe == null) {
            if (edge != Edge.BOTTOM && time - startTime > PATIENCE) {
                isSwipe = false
            } else if (maxOf(abs(inward), along) > slop) {
                isSwipe = inward >= along
                if (sideReach != null && along > abs(inward)) {
                    isSwipe = true
                    side = if (right > 0) 1 else -1
                    return moveTo(x, y, time)
                }
            }
        }
        if (isSwipe != true) return
        val reach = sideReach?.takeIf { side != 0 } ?: reach
        distance = (inward - slop).coerceAtLeast(0f)
        farthest = maxOf(farthest, distance)
        val counts = inward >= reach && inward * 2 >= along
        if (isFar) {
            turn = maxOf(turn, inward)
            if (counts && inward > turn - regret) return
        } else {
            turn = minOf(turn, inward)
            if (!counts || inward < turn + regret) return
        }
        isFar = !isFar
        turn = inward
    }

    private companion object {
        /** A finger that rests at a side for longer, in milliseconds, is there for the app. */
        const val PATIENCE = 250L
    }
}
