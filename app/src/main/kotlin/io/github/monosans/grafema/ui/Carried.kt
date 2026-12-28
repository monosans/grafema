package io.github.monosans.grafema.ui

import androidx.compose.animation.core.animate
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.round
import androidx.compose.ui.unit.toSize
import io.github.monosans.grafema.data.App
import io.github.monosans.grafema.data.Catalog
import io.github.monosans.grafema.data.Launcher
import io.github.monosans.grafema.data.Place
import io.github.monosans.grafema.data.Preferences
import io.github.monosans.grafema.data.Widget
import io.github.monosans.grafema.data.WidgetSizes
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.dropWhile
import kotlinx.coroutines.flow.filterNotNull

/**
 * What a finger has held and now takes to another place on the home screen: an [app] or a [widget].
 * All positions are in pixels from the corner of the screen.
 *
 * @param at Where the finger is.
 * @property grip How far the finger is from the corner of what it holds.
 * @property size That of the widget.
 * @param share See [share].
 */
@Stable
class Carried(
    at: Offset,
    val app: App? = null,
    val widget: Int? = null,
    val grip: Offset = Offset.Zero,
    val size: Size = Size.Zero,
    share: Float = 1f
) {
    var at by mutableStateOf(at)

    /** Where it would stand if the finger let go now, or null if that is out of sight. */
    var slot by mutableStateOf<Rect?>(null)

    /** How far it is on the way from its [slot] to the finger, from 0 to 1. */
    var share by mutableFloatStateOf(share)
        private set

    /** Whether the finger has let go. */
    var isDropped by mutableStateOf(false)

    /** Whether a page turns for it. */
    var isTurning by mutableStateOf(false)

    /** Whether it is on its way to its [slot] and nothing makes way for it any more. */
    var isLanding by mutableStateOf(false)

    suspend fun goTo(share: Float) = animate(this.share, share) { value, _ -> this.share = value }
}

/** @property isLow Whether they all stand next to the apps. */
data class WidgetOrder(val widgets: List<Widget>, val isLow: Boolean)

/**
 * Takes along what the finger has held to open its menu, once it moves on, or the widget in the
 * frame.
 */
fun Modifier.carries(state: HomeState): Modifier = pointerInput(state) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, PointerEventPass.Initial)
        val isInFrame =
            state.steeredWidget != null && state.widgetBounds?.contains(down.position) == true
        // A menu that is open already is none of this finger's.
        if ((state.canBeTaken && !isInFrame) || state.carried != null) return@awaitEachGesture
        val start = leaves(down) ?: return@awaitEachGesture
        // Another finger has opened the menu, while this one may rest on the letters.
        if (state.touch != down.position) return@awaitEachGesture
        val carried = state.take(down.position) ?: return@awaitEachGesture
        start.consume()
        carried.at = start.position
        try {
            while (true) {
                val change = changeOf(down) ?: break
                if (!change.pressed) {
                    // The system has taken the finger away if something else has used up its end.
                    carried.isDropped = !change.isConsumed
                    break
                }
                change.consume()
                carried.at = change.position
            }
        } finally {
            if (!carried.isDropped) state.letGo()
        }
    }
}

/** Where the finger is once it goes elsewhere, or null if it lets go before that. */
suspend fun AwaitPointerEventScope.leaves(down: PointerInputChange): PointerInputChange? {
    while (true) {
        val change = nextOf(down) ?: return null
        val way = (change.position - down.position).getDistance()
        if (way > viewConfiguration.touchSlop) return change
    }
}

/** What the finger does next, ahead of everything below it, or null when it lets go. */
suspend fun AwaitPointerEventScope.nextOf(down: PointerInputChange): PointerInputChange? =
    changeOf(down)?.takeIf { it.pressed }

private suspend fun AwaitPointerEventScope.changeOf(down: PointerInputChange) =
    awaitPointerEvent(PointerEventPass.Initial).changes.find { it.id == down.id }

/** Draws what the finger takes along, above everything else. */
@Composable
fun BoxScope.CarriedItem(
    catalog: Catalog,
    launcher: Launcher,
    state: HomeState,
    modifier: Modifier = Modifier
) {
    val carried = state.carried ?: return
    if (carried.widget == null) LaunchedEffect(carried) { carried.goTo(1f) }
    val density = LocalDensity.current
    val lifted = modifier.align(AbsoluteAlignment.TopLeft)
    val app = carried.app
    if (app != null) {
        val size = iconSize(catalog.preferences)
        AppIcon(
            app,
            catalog.icons,
            lifted
                .absoluteOffset {
                    val slot = carried.slot?.center ?: carried.at
                    (
                        lerp(slot, carried.at, carried.share) - size.toPx().let {
                            Offset(it, it) / 2f
                        }
                        )
                        .round()
                }.graphicsLayer {
                    val scale = 1f + APP_LIFT * carried.share
                    scaleX = scale
                    scaleY = scale
                },
            size
        )
    } else if (carried.widget != null) {
        val least =
            remember(carried) {
                val rows = launcher.widgets.sizesOf(carried.widget)?.rows
                WidgetSizes.heightOf(rows?.choices?.first ?: 1).dp
            }
        Box(
            lifted
                .absoluteOffset {
                    val corner = carried.at - carried.grip
                    lerp(carried.slot?.topLeft ?: corner, corner, carried.share).round()
                }.graphicsLayer {
                    val scale = 1f + WIDGET_LIFT * carried.share
                    scaleX = scale
                    scaleY = scale
                }.size(with(density) { carried.size.toDpSize() })
        ) { WidgetContent(carried.widget, least, launcher.widgets, state) }
    }
}

/** Has the other widgets make way for the one that a finger carries among them. */
@Composable
fun WidgetsMakeWay(preferences: Preferences, state: HomeState) {
    val carried = state.carried ?: return
    val id = carried.widget ?: return
    val currentPreferences by rememberUpdatedState(preferences)
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
    LaunchedEffect(carried, density, isLtr) {
        snapshotFlow {
            // The rest would go on for a moment after the end.
            if (carried.isLanding || state.carried != carried) return@snapshotFlow null
            val order = state.widgetOrder ?: currentPreferences.widgetOrder
            val isAside = order.widgets.find { it.id == id }?.isAside ?: return@snapshotFlow null
            val area = if (isAside) state.asideWidgets else state.homeWidgets
            val page =
                area.pageInSight()?.takeUnless { state.pages.isTurning } ?: return@snapshotFlow null
            val (around, others) = order.widgets.partition { it.isAside == isAside }
            if (area.arrange(around) == null) return@snapshotFlow null

            val middle = carried.at - carried.grip + carried.size.center
            val target =
                with(density) {
                    val x = area.bounds.run { if (isLtr) middle.x - left else right - middle.x }
                    DpOffset(
                        (x + area.bounds.width * page).toDp(),
                        (middle.y - area.top).toDp()
                    )
                }
            val before = order.copy(widgets = around)
            val nearest =
                nearestOrder(before, id, target) { choice ->
                    val arranged = checkNotNull(area.arrange(choice.widgets))
                    val lowness = if (isAside) {
                        0.5f
                    } else if (choice.isLow) {
                        1f
                    } else {
                        0f
                    }
                    val shift = arranged.spare.coerceAtLeast(0.dp) * lowness
                    arranged.middleOf(choice.widgets.indexOfFirst { it.id == id }) +
                        DpOffset(0.dp, shift)
                }
            nearest.takeIf { it != before }?.let { it.copy(widgets = it.widgets + others) }
        }.filterNotNull().collect {
            haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
            state.widgetOrder = it
        }
    }
}

/**
 * Turns the page for a widget that a finger keeps at the side of the screen, up to the page of
 * widgets beside the home screen.
 *
 * @param modifier Gives it the size of a page.
 */
@Composable
fun PagesTurnFor(preferences: Preferences, state: HomeState, modifier: Modifier = Modifier) {
    // A turn that has begun goes on after the finger has let go.
    val scope = rememberCoroutineScope()
    val carried = state.carried ?: return
    val id = carried.widget ?: return
    val currentPreferences by rememberUpdatedState(preferences)
    var bounds by remember { mutableStateOf<Rect?>(null) }
    Spacer(modifier.onGloballyPositioned { bounds = it.boundsWithoutClip() })
    val edge = with(LocalDensity.current) { TURN_EDGE.toPx() }
    val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
    LaunchedEffect(carried, edge, isLtr) {
        snapshotFlow {
            val (left, _, right) = bounds ?: return@snapshotFlow 1
            when {
                carried.isDropped -> 0
                carried.at.x < left + edge -> -1
                carried.at.x > right - edge -> 1
                else -> 0
            }
        }
            // It may have been held there.
            .dropWhile { it != 0 }
            .collectLatest { side ->
                if (side == 0) return@collectLatest
                do {
                    delay(TURN_DELAY)
                    carried.isTurning = true
                    val hasMore =
                        scope.async {
                            try {
                                val order = state.widgetOrder ?: currentPreferences.widgetOrder
                                state.turnFor(id, order, toRight = side > 0, isLtr)
                            } finally {
                                carried.isTurning = false
                            }
                        }
                } while (hasMore.await())
            }
    }
}

/** Gives whether the next turn the same way leads on rather than back. */
private suspend fun HomeState.turnFor(
    id: Int,
    order: WidgetOrder,
    toRight: Boolean,
    isLtr: Boolean
): Boolean {
    val isAside = order.widgets.find { it.id == id }?.isAside ?: return false
    val area = if (isAside) asideWidgets else homeWidgets
    if (area.turn(toRight == isLtr)) return true
    widgetOrder =
        order.copy(
            widgets = order.widgets.map { if (it.id == id) it.copy(isAside = !isAside) else it }
        )
    // The other page may only be on its way.
    withFrameNanos {}
    pages.turnTo(if (isAside) 0 else 1, toRight)
    return false
}

private val Preferences.widgetOrder get() = WidgetOrder(widgets, widgetsLow)

/** Scrolls on while something is carried along the upper or the lower edge. */
@Composable
fun Modifier.scrollsFor(
    carried: Carried?,
    scroll: ScrollState,
    isReversed: Boolean = false
): Modifier {
    if (carried == null) return this
    var bounds by remember { mutableStateOf<Rect?>(null) }
    val edge = with(LocalDensity.current) { SCROLL_EDGE.toPx() }
    LaunchedEffect(carried, scroll, edge) {
        snapshotFlow {
            val (_, top, _, bottom) = bounds ?: return@snapshotFlow 0f
            when {
                carried.isDropped -> 0f
                carried.at.y < top + edge -> -1f
                carried.at.y > bottom - edge -> 1f
                else -> 0f
            }
        }.collectLatest { way ->
            val along = if (isReversed) -way else way
            var last = withFrameNanos { it }
            while (if (along >
                    0f
                ) {
                    scroll.canScrollForward
                } else {
                    along < 0f && scroll.canScrollBackward
                }
            ) {
                val now = withFrameNanos { it }
                scroll.dispatchRawDelta(along * edge * SCROLL_SPEED * (now - last) / NANOS)
                last = now
            }
        }
    }
    return onGloballyPositioned { bounds = it.boundsWithoutClip() }
}

/** Those of the whole, even where it reaches beyond the screen. */
fun LayoutCoordinates.boundsWithoutClip(): Rect = Rect(positionInRoot(), size.toSize())

/**
 * Puts the widget with this [id] among the [order] where it would come closest to [target].
 *
 * @param middleOf Where the middle of that widget is in some other order.
 */
fun nearestOrder(
    order: WidgetOrder,
    id: Int,
    target: DpOffset,
    middleOf: (WidgetOrder) -> DpOffset
): WidgetOrder {
    val (moved, others) = order.widgets.partition { it.id == id }
    val widget = moved.singleOrNull() ?: return order
    val choices =
        (0..others.size).flatMap { index ->
            (listOf(widget.place) + Place.entries).distinct().flatMap { place ->
                val widgets = others.toMutableList().apply {
                    add(index, widget.copy(place = place))
                }
                listOf(order.isLow, !order.isLow).map { WidgetOrder(widgets, it) }
            }
        }

    fun distanceOf(choice: WidgetOrder) = (middleOf(choice) - target).run {
        Offset(x.value, y.value).getDistance()
    }
    val nearest = choices.minBy(::distanceOf)
    // A finger is never quite still.
    val isBetter = distanceOf(nearest) < distanceOf(order) - LEAST_GAIN.value
    return if (isBetter) nearest else order
}

/** How much larger something is while a finger carries it. */
private const val APP_LIFT = 0.15f
private const val WIDGET_LIFT = 0.03f

private val SCROLL_EDGE = 56.dp
private val TURN_EDGE = 24.dp

/** In milliseconds. Long enough to pass along the side without a turn. */
private const val TURN_DELAY = 700L

/** In heights of the edge per second. */
private const val SCROLL_SPEED = 8f
private const val NANOS = 1e9f

private val LEAST_GAIN: Dp = 8.dp
