package io.github.monosans.grafema.ui

import android.content.Intent
import android.graphics.Typeface
import android.text.format.DateFormat
import android.util.TypedValue
import android.widget.TextClock
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import io.github.monosans.grafema.data.Clock
import io.github.monosans.grafema.data.clockSizesOn
import io.github.monosans.grafema.data.isTablet
import io.github.monosans.grafema.data.suitedClockSize
import java.util.Locale

/**
 * The system's own clock view follows the time, the time zone and the 12 or 24 hour setting.
 *
 * @param onHold Null where holding it does nothing.
 */
@Composable
fun HomeClock(
    clock: Clock,
    color: Color,
    modifier: Modifier = Modifier,
    alignment: Alignment.Horizontal = Alignment.Start,
    onHold: (() -> Unit)? = null
) {
    val context = LocalContext.current
    BoxWithConstraints(modifier) {
        val density = LocalDensity.current
        val isTablet = LocalConfiguration.current.isTablet
        // On a narrow screen the settings go below the usual sizes.
        val size =
            clock.digits?.coerceIn(1, clockSizesOn(isTablet).last) ?: suitedClockSize(isTablet)
        // The largest size has to fit a narrow screen and a large font.
        val time = with(density) {
            minOf(
                size.sp.toPx(),
                maxWidth.toPx() / WIDEST_TIME
            )
        }
        val date = with(density) { (if (isTablet) TABLET_DATE_SIZE else DATE_SIZE).sp.toPx() }
        Column(horizontalAlignment = alignment) {
            if (clock.time) {
                SystemClock("Hm", "hm", time, clock.weight.value, color, onHold, context::openClock)
            }
            if (clock.date) {
                SystemClock("EEEEdMMMM", "EEEEdMMMM", date, clock.weight.value, color, onHold) {
                    context.tryStart(
                        Intent.makeMainSelectorActivity(
                            Intent.ACTION_MAIN,
                            Intent.CATEGORY_APP_CALENDAR
                        )
                    )
                }
            }
        }
    }
}

/** The largest digits in sp for which the time fits into this [width]. */
@Composable
@ReadOnlyComposable
fun digitRoom(width: Dp): Int =
    with(LocalDensity.current) { (width / WIDEST_TIME).toSp() }.value.toInt()

/** @param size In pixels. */
@Composable
private fun SystemClock(
    skeleton24: String,
    skeleton12: String,
    size: Float,
    weight: Int,
    color: Color,
    onHold: (() -> Unit)?,
    onClick: () -> Unit
) {
    val locale = LocalConfiguration.current.locales[0]
    AndroidView(
        factory = { context -> TextClock(context).apply { includeFontPadding = false } },
        modifier = Modifier.combinedClickable(
            interactionSource = null,
            indication = null,
            onLongClick = onHold,
            onClick = onClick
        )
    ) { clock ->
        clock.format24Hour = patternOf(locale, skeleton24)
        clock.format12Hour = patternOf(locale, skeleton12)
        clock.typeface = Typeface.create(Typeface.DEFAULT, weight, false)
        clock.setTextSize(TypedValue.COMPLEX_UNIT_PX, size)
        clock.setTextColor(color.toArgb())
        shadowFor(color).run {
            clock.setShadowLayer(blurRadius, offset.x, offset.y, this.color.toArgb())
        }
    }
}

/** The way [locale] writes a date or a time, the time without "PM" or a word for "o'clock". */
internal fun patternOf(locale: Locale, skeleton: String): String {
    val pattern = DateFormat.getBestDateTimePattern(locale, skeleton)
    if (!skeleton.endsWith("m")) return pattern
    // Japanese counts the hours of a half-day from zero, which is a K.
    val start = pattern.indexOfAny(charArrayOf('H', 'h', 'K', 'k')).coerceAtLeast(0)
    return pattern.substring(start, pattern.lastIndexOf('m') + 1)
}

private const val DATE_SIZE = 20
private const val TABLET_DATE_SIZE = 25

/** Width of "00:00" in bold digits, in their heights. */
private const val WIDEST_TIME = 2.8f
