package io.github.monosans.grafema.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import io.github.monosans.grafema.data.Place
import io.github.monosans.grafema.data.RailSide

/**
 * The letters on their way in and out when the user puts them on another side. What stands beside
 * them moves along. All of it is read only while measuring and drawing.
 */
@Stable
class LetterEdges(private val shares: Map<RailSide, State<Float>>) {
    /** The sides with letters, those they are just leaving included. */
    val sides: List<RailSide> by derivedStateOf { RailSide.entries.filter { shareOf(it) > 0f } }

    /** Keeps everything else clear of the letters. */
    val padding: PaddingValues = SidePadding(::widthOf)

    /** As much space opposite the letters as they take, for the middle to be that of the screen. */
    val centering: PaddingValues =
        SidePadding { side ->
            val opposite = RailSide.entries.first { it != side }
            (widthOf(opposite) - widthOf(side)).coerceAtLeast(0.dp)
        }

    /** How much of the letters is there, from 0 to 1. */
    fun shareOf(side: RailSide): Float = shares.getValue(side).value.coerceIn(0f, 1f)

    private fun widthOf(side: RailSide): Dp = RAIL_WIDTH * shareOf(side)
}

@Composable
fun rememberLetterEdges(sides: List<RailSide>): LetterEdges {
    val shares = RailSide.entries.associateWith { shareAsState(it in sides) }
    return remember { LetterEdges(shares) }
}

/** Pushes the letters on [side] over the edge of the screen while they come or go. */
@Composable
@ReadOnlyComposable
fun Modifier.slidesOver(side: RailSide, edges: LetterEdges): Modifier {
    val isLeft = (side == RailSide.START) == (LocalLayoutDirection.current == LayoutDirection.Ltr)
    return graphicsLayer {
        val share = edges.shareOf(side)
        translationX = size.width * (1f - share) * if (isLeft) -1 else 1
        alpha = share
        // The picked letter stands out of the edge and would be cut off.
        compositingStrategy = CompositingStrategy.ModulateAlpha
    }
}

/** The alignment to [place]. What it aligns glides to a new one. */
@Composable
fun rememberGlidingAlignment(place: Place): Alignment.Horizontal {
    val bias =
        animateFloatAsState(
            when (place) {
                Place.START -> -1f
                Place.CENTER -> 0f
                Place.END -> 1f
            },
            GLIDE
        )
    return remember {
        Alignment.Horizontal { size, space, direction ->
            BiasAlignment.Horizontal(bias.value).align(size, space, direction)
        }
    }
}

@Composable
private fun shareAsState(isThere: Boolean): State<Float> =
    animateFloatAsState(if (isThere) 1f else 0f, GLIDE)

private class SidePadding(private val widthOf: (RailSide) -> Dp) : PaddingValues {
    override fun calculateLeftPadding(layoutDirection: LayoutDirection): Dp =
        widthOf(if (layoutDirection == LayoutDirection.Ltr) RailSide.START else RailSide.END)

    override fun calculateRightPadding(layoutDirection: LayoutDirection): Dp =
        widthOf(if (layoutDirection == LayoutDirection.Ltr) RailSide.END else RailSide.START)

    override fun calculateTopPadding(): Dp = 0.dp

    override fun calculateBottomPadding(): Dp = 0.dp
}

/** Slow enough for the eye to follow it across the screen. */
private val GLIDE = spring<Float>(stiffness = Spring.StiffnessMediumLow)
