package io.github.monosans.grafema.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import io.github.monosans.grafema.R
import io.github.monosans.grafema.data.Preferences
import io.github.monosans.grafema.data.RailSide
import io.github.monosans.grafema.data.isTablet
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.collectLatest

/**
 * Which of the letters on both sides a finger picks from. With a thumb on each side the one that
 * came last has the say, and the other one waits. Once the first is gone, it goes on as soon as it
 * moves: a thumb that only rests there changes nothing.
 */
@Stable
class RailHold {
    var side by mutableStateOf<RailSide?>(null)
        private set

    fun take(side: RailSide) {
        this.side = side
    }

    fun release(side: RailSide) {
        if (this.side == side) this.side = null
    }
}

/**
 * The letters along the edge. A finger on them picks the letter it touches, and the picked letter
 * comes out from under the finger.
 *
 * @param letters At least one.
 * @param current Index of the letter to highlight, or null. It is read outside of composition, so a
 * new one costs no layout.
 * @param pressed Whether a finger is on the letters.
 * @param side The side they are on. The picked one comes out the other way.
 * @param hold Shared with the letters on the other side.
 * @param color Read only while drawing, as it changes with every frame on the way to the list.
 * @param share How much of the highlight shows, from 0 to 1. Under a finger it always does.
 */
@Composable
fun LetterRail(
    letters: List<String>,
    current: () -> Int?,
    pressed: Boolean,
    side: RailSide,
    hold: RailHold,
    color: () -> Color,
    onLetter: (Int) -> Unit,
    modifier: Modifier = Modifier,
    share: () -> Float = { 1f }
) {
    val haptics = LocalHapticFeedback.current
    val currentCurrent by rememberUpdatedState(current)
    val currentShare by rememberUpdatedState(share)
    val currentOnLetter by rememberUpdatedState(onLetter)
    val currentColor by rememberUpdatedState(color)
    val pressing by animateFloatAsState(if (pressed) 1f else 0f, spring(stiffness = 900f))
    // Runs after the current letter, so the highlight slides along the edge instead of jumping.
    val position = remember { Animatable(NOWHERE) }
    LaunchedEffect(position) {
        snapshotFlow { currentCurrent() }.collectLatest {
            when {
                it == null -> position.snapTo(NOWHERE)
                position.value == NOWHERE -> position.snapTo(it.toFloat())
                else -> position.animateTo(it.toFloat(), spring(stiffness = Spring.StiffnessMedium))
            }
        }
    }
    // Each is there in two sizes.
    val measurer = rememberTextMeasurer(cacheSize = letters.size * 2)
    val style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
    val highlight = MaterialTheme.colorScheme.primary
    val onHighlight = MaterialTheme.colorScheme.onPrimary
    val description = stringResource(R.string.all_apps)
    Spacer(
        modifier
            // Otherwise a finger on the edge would start the back gesture.
            .systemGestureExclusion()
            .semantics {
                contentDescription = description
                if (letters.size > 1) {
                    val index = currentCurrent()
                    index?.let(letters::getOrNull)?.let { stateDescription = it }
                    val last = letters.lastIndex
                    progressBarRangeInfo =
                        ProgressBarRangeInfo((index ?: 0).toFloat(), 0f..last.toFloat(), last - 1)
                    setProgress {
                        currentOnLetter(it.roundToInt().coerceIn(letters.indices))
                        true
                    }
                }
            }
            // For screen readers and keyboards. What a finger does comes first, below.
            .clickable(role = Role.Button) { currentOnLetter(0) }
            .pointerInput(letters, side, hold) {
                awaitEachGesture {
                    val cells = RailCells(letters.size, size.height.toFloat(), this)
                    var picked = -1

                    fun pick(y: Float) {
                        val index = cells.indexAt(y)
                        if (index == picked) return
                        picked = index
                        haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
                        currentOnLetter(index)
                    }

                    val down = awaitFirstDown()
                    down.consume()
                    hold.take(side)
                    // Where the finger was when it last had the say or had to wait.
                    var last = down.position.y
                    try {
                        pick(last)
                        verticalDrag(down.id) {
                            it.consume()
                            val y = it.position.y
                            if (hold.side == null) {
                                if (abs(y - last) < viewConfiguration.touchSlop) return@verticalDrag
                                hold.take(side)
                                // The list has gone elsewhere, so the same letter counts as a new one.
                                picked = -1
                            }
                            last = y
                            if (hold.side == side) pick(y)
                        }
                    } finally {
                        hold.release(side)
                    }
                }
            }.drawWithCache {
                val cells = RailCells(letters.size, size.height, this)
                // Where letters would be too small to read, dots stand in for some of them.
                val step = ceil(MIN_CELL.toPx() / cells.height).toInt().coerceAtLeast(1)
                val fontSize = minOf(style.fontSize.toPx(), cells.height * step * 0.8f).toSp()
                val layouts = letters.map { measurer.measure(it, style.copy(fontSize = fontSize)) }
                val bigLetters =
                    letters.map { measurer.measure(it, style.copy(fontSize = BUBBLE_FONT.toSp())) }
                val radius = minOf(HIGHLIGHT_RADIUS.toPx(), cells.height)
                val isRight = (layoutDirection == LayoutDirection.Ltr) == (side == RailSide.END)
                val outwards = if (isRight) -1 else 1
                onDrawBehind {
                    fun drawCentered(
                        text: TextLayoutResult,
                        center: Offset,
                        color: Color,
                        shadow: Shadow = Shadow.None
                    ) {
                        val half = Offset(text.size.width / 2f, text.size.height / 2f)
                        drawText(text, color, center - half, shadow = shadow)
                    }

                    val selected = position.value
                    val highlighted = selected.roundToInt()
                    val strength = maxOf(currentShare(), pressing)
                    val color = currentColor()
                    for (index in letters.indices) {
                        if (index == highlighted && pressing == 0f && strength == 1f) continue
                        val center = Offset(size.width / 2, cells.centerOf(index.toFloat()))
                        if (index % step == 0) {
                            drawCentered(layouts[index], center, color, shadowFor(color))
                        } else {
                            drawCircle(color, DOT_RADIUS.toPx(), center)
                        }
                    }
                    if (highlighted !in letters.indices) return@onDrawBehind
                    val center =
                        Offset(
                            size.width / 2 + outwards * BUBBLE_SHIFT.toPx() * pressing,
                            cells.centerOf(selected)
                        )
                    val full = lerp(radius, BUBBLE_RADIUS.toPx(), pressing)
                    drawCircle(highlight, full * lerp(0.5f, 1f, strength), center, strength)
                    val text = bigLetters[highlighted]
                    val scale = lerp(fontSize.toPx() / BUBBLE_FONT.toPx(), 1f, pressing)
                    scale(scale, center) {
                        drawCentered(text, center, onHighlight.copy(alpha = strength))
                    }
                }
            }
    )
}

/**
 * The edge of the screen with the letters and, below them, the search.
 *
 * @param rail The letters, for which this has the place.
 */
@Composable
fun BoxScope.Edge(
    side: RailSide,
    place: RailPlace,
    color: () -> Color,
    onSearch: () -> Unit,
    modifier: Modifier = Modifier,
    rail: @Composable (Modifier) -> Unit
) {
    val height = place.height / 100f
    val below = (1f - height) * place.position / 100f
    Column(
        modifier
            .align(if (side == RailSide.START) Alignment.CenterStart else Alignment.CenterEnd)
            .fillMaxHeight()
            .windowInsetsPadding(screenInsets),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Space(1f - height - below)
        rail(Modifier.weight(height).width(RAIL_WIDTH))
        IconButton(onSearch) {
            Icon(
                painterResource(R.drawable.ic_search),
                tint = color,
                contentDescription = stringResource(R.string.search)
            )
        }
        Space(below)
    }
}

@Composable
private fun ColumnScope.Space(share: Float) {
    if (share > 0f) Spacer(Modifier.weight(share))
}

/**
 * Where the letters are on the edge.
 *
 * @property height How much of it they take, in percent.
 * @property position How far up they are in the rest, in percent.
 */
class RailPlace(val height: Int, val position: Int)

/**
 * What the user has chosen, or else what suits the device: as long as a thumb reaches, at the bottom
 * of a phone, which rests on the fingers, and in the middle of a tablet, which is held by the sides.
 * On a phone held sideways that is all of the height.
 */
@Composable
@ReadOnlyComposable
fun railPlace(preferences: Preferences, isSideways: Boolean = isSideways(preferences)): RailPlace {
    val window = homeWindow(preferences, isSideways)
    // Next to another app there is no height to leave out.
    if (!isSideways && window.height < LOW_WINDOW) return RailPlace(100, 0)
    val isTablet = LocalConfiguration.current.isTablet
    val fit = preferences.fitOn(isSideways)
    val height = fit.railHeight ?: (THUMB_REACH / window.height * 100).roundToInt()
    val position = fit.railPosition ?: if (isTablet) 50 else 0
    return RailPlace(
        height.coerceIn(railHeights(preferences, isSideways)),
        position.coerceIn(0, 100)
    )
}

/**
 * The heights to choose from: a thumb barely has to move for half of what it reaches. A phone held
 * sideways is lower than that, and there the letters only have to be high enough to pick one.
 */
@Composable
@ReadOnlyComposable
fun railHeights(preferences: Preferences, isSideways: Boolean): IntRange {
    val least = THUMB_REACH / 2 / homeWindow(preferences, isSideways).height * 100
    return (ceil(least / 5) * 5).toInt().coerceAtMost(LEAST_HEIGHT)..100
}

/** How far it is from the first letter to the bottom of the screen, where a thumb rests. */
@Composable
fun railReach(preferences: Preferences, isSideways: Boolean = isSideways(preferences)): Dp {
    val place = railPlace(preferences, isSideways)
    val taken = homeBars(isSideways).height + SEARCH_HEIGHT
    val below = (100 - place.height) * place.position / 100f
    val room = homeWindow(preferences, isSideways).height - taken
    return room * ((place.height + below) / 100f) + SEARCH_HEIGHT
}

/**
 * The heights between which [count] letters grow, in percent. Below them dots stand in for some of
 * the letters, and above them there is only more space around.
 */
@Composable
fun growthOf(
    count: Int,
    preferences: Preferences,
    isSideways: Boolean
): ClosedFloatingPointRange<Float> {
    val taken = homeBars(isSideways).height + SEARCH_HEIGHT
    val percent = (homeWindow(preferences, isSideways).height - taken) / 100
    return MIN_CELL * count / percent..MAX_CELL * count / percent
}

/** Keeps everything else clear of the [Edge]. Follows a change at once, unlike [LetterEdges]. */
fun edgePadding(preferences: Preferences, top: Dp = 0.dp, bottom: Dp = 0.dp): PaddingValues {
    val sides = preferences.sides
    return PaddingValues(
        start = if (RailSide.START in sides) RAIL_WIDTH else 0.dp,
        top = top,
        end = if (RailSide.END in sides) RAIL_WIDTH else 0.dp,
        bottom = bottom
    )
}

/** Letters share the height evenly but don't spread apart when there are few of them. */
class RailCells(private val count: Int, total: Float, density: Density) {
    val height = minOf(total / count, with(density) { MAX_CELL.toPx() })
    private val top = (total - height * count) / 2

    fun indexAt(y: Float): Int = ((y - top) / height).toInt().coerceIn(0, count - 1)

    fun centerOf(index: Float): Float = top + height * (index + 0.5f)
}

val RAIL_WIDTH = 48.dp

/** A phone on its side is lower. */
val LOW_WINDOW = 480.dp

/** About 10 cm, the search and the navigation bar below the letters included. */
private val THUMB_REACH = 640.dp

/** In percent of a low screen. */
private const val LEAST_HEIGHT = 70

/** That of an [IconButton] with the space around it. */
private val SEARCH_HEIGHT = 48.dp
private val MAX_CELL = 28.dp
private val MIN_CELL = 13.dp
private val DOT_RADIUS = 1.5.dp
private val HIGHLIGHT_RADIUS = 13.dp

/** The picked letter next to the finger: clear of it, but not over the names of the apps. */
private val BUBBLE_RADIUS = 31.dp
private val BUBBLE_SHIFT = 53.dp
private val BUBBLE_FONT = 32.dp
private const val NOWHERE = -1f
