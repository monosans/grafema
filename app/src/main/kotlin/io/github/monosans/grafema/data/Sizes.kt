package io.github.monosans.grafema.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.nullable
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonTransformingSerializer

/** How big icons can be, in dp. They have the same size everywhere. */
val ICON_SIZES = 36..84

/**
 * What the lists of Android have, or its home screen where the user has a grid as well. On a tablet
 * it is more, since that is looked at from further away.
 */
fun suitedIcon(isTablet: Boolean, isGrid: Boolean): Int = when {
    isTablet -> 60
    isGrid -> ANDROID_ICON
    else -> 48
}

/** What the home screen of Android has. */
const val ANDROID_ICON = 56

/**
 * What the user has chosen for one way of holding the device. Null for what suits it.
 *
 * @property columns How many apps are in a row of the grid on the home screen.
 * @property railHeight How much of the screen's height the letters take, in percent.
 * @property railPosition Where they are in what is left of the height, in percent from the bottom.
 * @property listColumns How many apps are in a row of the app list where the names stand beside the
 * icons.
 * @property listGridColumns The same where they stand below.
 */
@Serializable
data class Fit(
    val columns: Int? = null,
    val railHeight: Int? = null,
    val railPosition: Int? = null,
    val listColumns: Int? = null,
    val listGridColumns: Int? = null
)

/** What the digits of the clock can be, in sp. */
fun clockSizesOn(isTablet: Boolean): IntRange = 40..if (isTablet) 140 else 112

/** That of the lock screen of Android, on a tablet a quarter more. */
fun suitedClockSize(isTablet: Boolean): Int = if (isTablet) 108 else LOCK_SCREEN_CLOCK

const val LOCK_SCREEN_CLOCK = 86

/** How much of the screen may catch a swipe back, in dp. The setting of Android ends at 40 as well. */
val EDGE_WIDTHS = 12..40

/**
 * How much larger than usual the previews in the settings can be, in percent of the height of the
 * screen.
 */
val PREVIEW_SIZES = -16..24

/** What people know from Xiaomi's own gestures. */
const val XIAOMI_EDGE = 18

/** What plain Android has. */
const val ANDROID_EDGE = 30

/** Reads what is under the key from before the size was a number and went by one of the [names]. */
internal abstract class SizeSerializer(private val names: Map<String, Int>) :
    JsonTransformingSerializer<Int?>(Int.serializer().nullable) {
    override fun transformDeserialize(element: JsonElement): JsonElement {
        val text = (element as? JsonPrimitive)?.content
        return (names[text] ?: text?.toIntOrNull())?.let(::JsonPrimitive) ?: JsonNull
    }
}

/** The icons once had two sizes, one beside a name and one above it. */
internal object IconSerializer : SizeSerializer(mapOf("SMALL" to 40, "LARGE" to 56)) {
    override fun transformDeserialize(element: JsonElement): JsonElement {
        val sizes = element as? JsonObject ?: return super.transformDeserialize(element)
        return listOf(sizes["list"], sizes["grid"]).firstOrNull { it != null && it != JsonNull }
            ?: JsonNull
    }
}

internal object DigitsSerializer : SizeSerializer(mapOf("SMALL" to 64, "LARGE" to 112))

internal object EdgeSerializer : SizeSerializer(mapOf("NARROW" to 12, "WIDE" to 30))
