package io.github.monosans.grafema.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toOffset
import androidx.compose.ui.util.lerp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import kotlin.math.roundToInt

/**
 * Where a finger is and how far it reaches.
 *
 * @property touch Where it last came down, in pixels. Null if it never did.
 * @property top How far up a thumb reaches, in pixels.
 * @property onTouch Gets each touch, since a card has a window of its own.
 */
class Finger(val touch: () -> Offset?, val top: Float, val onTouch: (Offset) -> Unit)

/**
 * A card that opens right where the finger is, so that nothing in it is far.
 *
 * @param item What the card is about, or null when it is closed.
 * @param keyOf Tells whether the card is still about the same thing and has to stay where it is.
 * @param place Where a card of a size goes, given the finger and the room.
 * @param scrim How much darker everything else gets.
 */
@Composable
fun <T : Any> FingerCard(
    item: T?,
    keyOf: (T) -> Any,
    titleOf: (T) -> String,
    finger: Finger,
    place: (Offset, IntSize, IntRect) -> IntOffset,
    shape: Shape,
    color: Color,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    scrim: Float = 0f,
    content: @Composable (T, IntRect) -> Unit
) {
    val transition = updateTransition(item)
    // On its way out it still shows what was in it.
    val shown = transition.targetState ?: transition.currentState ?: return
    val share by
        transition.animateFloat({ tween(if (targetState == null) CLOSING else OPENING) }) {
            if (it == null) 0f else 1f
        }
    if (scrim > 0f) {
        val dark = MaterialTheme.colorScheme.scrim
        Spacer(Modifier.fillMaxSize().drawBehind { drawRect(dark, alpha = scrim * share) })
    }

    val key = keyOf(shown)
    // The keyboard goes away as the card opens, so its place is free.
    val room = cardRoom(finger.top)
    val origin = remember(key) { finger.touch() ?: Offset.Unspecified }
    var pivot by remember { mutableStateOf(TransformOrigin.Center) }
    val position = remember(origin, room) { AtFinger(origin, room, place) { pivot = it } }
    Popup(position, onDismiss, PopupProperties(focusable = true)) {
        Surface(
            modifier
                .pointerInput(finger, position) {
                    awaitPointerEventScope {
                        while (true) {
                            awaitPointerEvent(PointerEventPass.Initial)
                                .changes
                                .find { it.changedToDownIgnoreConsumed() }
                                ?.let { finger.onTouch(position.place.toOffset() + it.position) }
                        }
                    }
                }.graphicsLayer {
                    val scale = lerp(SMALLEST, 1f, share)
                    scaleX = scale
                    scaleY = scale
                    alpha = share
                    transformOrigin = pivot
                }.semantics { paneTitle = titleOf(shown) },
            shape,
            color,
            shadowElevation = 3.dp
        ) { content(shown, room) }
    }
}

/** Where a card may be, in pixels. */
@Composable
private fun cardRoom(top: Float): IntRect {
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val window = LocalWindowInfo.current.containerSize
    val bars = screenInsets
    val margin = with(density) { MARGIN.roundToPx() }
    val bottom = window.height - bars.getBottom(density) - margin
    val lowest = bottom - with(density) { MIN_HEIGHT.roundToPx() }
    return IntRect(
        left = bars.getLeft(density, direction) + margin,
        top = minOf(top.roundToInt(), lowest).coerceAtLeast(bars.getTop(density) + margin),
        right = window.width - bars.getRight(density, direction) - margin,
        bottom = bottom
    )
}

/** The middle of a card of this [size] is at the [finger], as far as the [room] allows. */
fun placeUnder(finger: Offset, size: IntSize, room: IntRect): IntOffset = IntOffset(
    (finger.x.roundToInt() - size.width / 2)
        .coerceAtMost(room.right - size.width)
        .coerceAtLeast(room.left),
    (finger.y.roundToInt() - size.height / 2)
        .coerceAtMost(room.bottom - size.height)
        .coerceAtLeast(room.top)
)

/**
 * A card of this [size] is above or below the [finger], where there is more space, and [gap] away
 * from it to leave in sight what the finger is on. One too high for that is under the finger.
 */
fun placeBeside(finger: Offset, size: IntSize, room: IntRect, gap: Int): IntOffset {
    val under = placeUnder(finger, size, room)
    val above = finger.y.roundToInt() - gap - size.height
    val below = finger.y.roundToInt() + gap
    val isLow = finger.y > (room.top + room.bottom) / 2f
    return when {
        isLow && above >= room.top -> under.copy(y = above)
        !isLow && below + size.height <= room.bottom -> under.copy(y = below)
        else -> under
    }
}

/** @param onPlaced Gets the point of the card that the finger is at, for the card to grow from. */
private class AtFinger(
    private val finger: Offset,
    private val room: IntRect,
    private val placeOf: (Offset, IntSize, IntRect) -> IntOffset,
    private val onPlaced: (TransformOrigin) -> Unit
) : PopupPositionProvider {
    var place = IntOffset.Zero
        private set

    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize
    ): IntOffset {
        val from = if (finger.isSpecified) finger else room.center.toOffset()
        place = placeOf(from, popupContentSize, room)
        onPlaced(
            TransformOrigin(
                ((from.x - place.x) / popupContentSize.width).coerceIn(0f, 1f),
                ((from.y - place.y) / popupContentSize.height).coerceIn(0f, 1f)
            )
        )
        return place
    }
}

/**
 * The menu of what the finger holds, right next to it.
 *
 * @param subtitleOf What stands below the title, if anything.
 * @param footer Stays in sight below what scrolls.
 */
@Composable
fun <T : Any> FingerMenu(
    item: T?,
    keyOf: (T) -> Any,
    titleOf: (T) -> String,
    finger: Finger,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    subtitleOf: (T) -> String? = { null },
    hasHeading: Boolean = true,
    footer: @Composable ColumnScope.(T) -> Unit = {},
    content: @Composable ColumnScope.(T) -> Unit
) {
    val gap = with(LocalDensity.current) { GAP.roundToPx() }
    FingerCard(
        item = item,
        keyOf = keyOf,
        titleOf = titleOf,
        finger = finger,
        place = { touch, size, room -> placeBeside(touch, size, room, gap) },
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        onDismiss = onDismiss,
        modifier = modifier
    ) { shown, room ->
        val scroll = rememberScrollState()
        Column(
            Modifier
                .width(IntrinsicSize.Max)
                .widthIn(MENU_WIDTH, MAX_MENU_WIDTH)
                .heightIn(max = with(LocalDensity.current) { room.height.toDp() })
        ) {
            Column(
                Modifier
                    .weight(1f, fill = false)
                    .showsMore(scroll, MaterialTheme.colorScheme.onSurfaceVariant)
                    .verticalScroll(scroll)
                    .padding(vertical = 8.dp)
            ) {
                if (hasHeading) {
                    Column(
                        Modifier
                            .padding(12.dp, 8.dp)
                            .semantics(mergeDescendants = true) { heading() }
                    ) {
                        val color = MaterialTheme.colorScheme.onSurfaceVariant
                        val fonts = MaterialTheme.typography
                        Text(titleOf(shown), color = color, style = fonts.titleSmall)
                        subtitleOf(shown)?.let { Text(it, color = color, style = fonts.bodySmall) }
                    }
                }
                content(shown)
            }
            footer(shown)
        }
    }
}

/** One of the things in a [FingerMenu]. */
@Composable
fun FingerMenuItem(
    text: String,
    modifier: Modifier = Modifier,
    icon: @Composable (() -> Unit)? = null,
    onClick: () -> Unit
) = DropdownMenuItem({ Text(text) }, onClick, modifier, icon)

@Composable
fun FingerMenuItem(
    @StringRes text: Int,
    @DrawableRes icon: Int,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) = FingerMenuItem(
    stringResource(text),
    modifier,
    { Icon(painterResource(icon), null) },
    onClick
)

private val MARGIN = 12.dp

/** However low a thumb reaches, about two rows of apps fit. */
private val MIN_HEIGHT = 320.dp

/** About half of a row in the app list. */
private val GAP = 28.dp
private val MENU_WIDTH = 200.dp
private val MAX_MENU_WIDTH = 280.dp

private const val SMALLEST = 0.6f

/** In milliseconds. */
private const val OPENING = 200
private const val CLOSING = 100
