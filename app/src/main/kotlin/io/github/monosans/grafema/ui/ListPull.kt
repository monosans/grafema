package io.github.monosans.grafema.ui

import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import io.github.monosans.grafema.gestures.BottomPull

/**
 * A finger that takes the list of all apps along: up from the home screen, and down again from the
 * top of the list. Down from the home screen it calls the notifications instead. A swipe that has
 * scrolled something first does nothing else.
 *
 * @param onPullDown Called once in a swipe.
 * @param onStart Gets the list ready. Returns whether there is anything to pull.
 */
@Stable
class ListPull(
    private val state: HomeState,
    density: Density,
    private val onPullDown: () -> Unit,
    private val onStart: () -> Boolean
) : NestedScrollConnection {
    private val distance = with(density) { PULL_DISTANCE.toPx() }
    private val fling = with(density) { FLING.toPx() }
    private val enoughDown = with(density) { PULL_DOWN.toPx() }
    private var hasScrolled = false

    /** How far down a finger has gone that has nothing else to do, in pixels. */
    private var down = 0f

    /** Whether the notifications have been called. The rest of the swipe is of no use then. */
    private val hasPulledDown get() = down >= enoughDown

    /**
     * The same from the bottom edge. The home screen only leans towards the list there, since a pause
     * leads to the recent apps, and a list that opens on the way to them would be in the way.
     */
    val fromEdge: BottomPull =
        object : BottomPull {
            private var gone = 0f

            override val isReady get() = state.isAtRest

            override fun follow(distance: Float): Boolean {
                if (!onStart()) return false
                gone = distance
                val lean = LEAN * distance / (distance + this@ListPull.distance / 4)
                state.pull(lean - state.openness)
                return true
            }

            override fun release(velocity: Float) = end(velocity, gone / distance > ENOUGH)

            override fun cancel() {
                if (state.isPulled) state.endPull(opens = false, speed = 0f)
            }
        }

    fun drag(amount: Float): Boolean {
        if (hasPulledDown) return true
        if (state.moving != null) return false
        if (!state.isBetween && !state.listOpen && amount > 0f) {
            down += amount
            if (hasPulledDown) onPullDown()
            return true
        }
        down = 0f
        val isWayThere = if (state.listOpen) amount > 0f else amount < 0f
        if (!(state.isBetween || isWayThere) || !onStart()) return false
        state.pull(-amount / distance)
        return true
    }

    fun release(velocity: Float) {
        down = 0f
        end(velocity, state.openness > if (state.listOpen) 1f - ENOUGH else ENOUGH)
    }

    /** A quick swipe decides, or else whether it [isEnough]. */
    private fun end(velocity: Float, isEnough: Boolean) {
        if (!state.isPulled) return
        val opens =
            when {
                velocity < -fling -> true
                velocity > fling -> false
                else -> isEnough
            }
        state.endPull(opens, -velocity / distance)
    }

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (source != NestedScrollSource.UserInput) return Offset.Zero
        if (!state.isBetween && !hasPulledDown) return Offset.Zero
        return if (drag(available.y)) Offset(0f, available.y) else Offset.Zero
    }

    override fun onPostScroll(
        consumed: Offset,
        available: Offset,
        source: NestedScrollSource
    ): Offset {
        if (source != NestedScrollSource.UserInput) return Offset.Zero
        if (consumed.y != 0f) hasScrolled = true
        if (hasScrolled || available.y == 0f || !drag(available.y)) return Offset.Zero
        return Offset(0f, available.y)
    }

    override suspend fun onPreFling(available: Velocity): Velocity {
        hasScrolled = false
        val isTaken = state.isPulled || hasPulledDown
        release(available.y)
        return if (isTaken) available else Velocity.Zero
    }
}

@Composable
fun rememberListPull(state: HomeState, onPullDown: () -> Unit, onStart: () -> Boolean): ListPull {
    val density = LocalDensity.current
    val currentOnPullDown by rememberUpdatedState(onPullDown)
    val currentOnStart by rememberUpdatedState(onStart)
    return remember(state, density) {
        ListPull(state, density, { currentOnPullDown() }) { currentOnStart() }
    }
}

/** Takes the swipes from here and those that a scrolling part in here has no use for. */
@Composable
fun Modifier.pullsList(pull: ListPull): Modifier {
    val drag = rememberDraggableState { pull.drag(it) }
    return nestedScroll(pull)
        .draggable(drag, Orientation.Vertical, onDragStopped = { pull.release(it) })
}

/** How far a finger goes to open the list all the way. */
val PULL_DISTANCE = 192.dp

/** How far down one goes for the notifications, on top of what tells a swipe from a tap. */
private val PULL_DOWN = 16.dp

/** The share of it that opens the list even if the finger stops there. */
private const val ENOUGH = 0.25f

/** The most the list opens before a finger from the bottom edge lets go. It is not in sight yet. */
private const val LEAN = 0.1f

/** The speed in a second from which a swipe counts as a quick one. */
private val FLING = 125.dp
