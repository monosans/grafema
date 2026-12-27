package io.github.monosans.grafema.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.nullable
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonTransformingSerializer

/**
 * How big icons are, in dp. Null for what suits the device.
 *
 * @property list Those beside a name.
 * @property grid Those above one.
 */
@Serializable
data class IconSizes(val list: Int? = null, val grid: Int? = null) {
    fun listOn(isTablet: Boolean): Int = list?.coerceIn(LIST_ICONS) ?: suitedListIcon(isTablet)

    fun gridOn(isTablet: Boolean): Int = grid?.coerceIn(GRID_ICONS) ?: suitedGridIcon(isTablet)
}

val LIST_ICONS = 36..72
val GRID_ICONS = 40..84

/** What Android has, and on a tablet more, since it is looked at from further away. */
fun suitedListIcon(isTablet: Boolean): Int = if (isTablet) 60 else 48

/** What the home screen of Android has. */
fun suitedGridIcon(isTablet: Boolean): Int = if (isTablet) 60 else 56

/** What the digits of the clock can be, in sp. */
fun clockSizesOn(isTablet: Boolean): IntRange = 40..if (isTablet) 140 else 112

/** That of the lock screen of Android, on a tablet a quarter more. */
fun suitedClockSize(isTablet: Boolean): Int = if (isTablet) 108 else LOCK_SCREEN_CLOCK

const val LOCK_SCREEN_CLOCK = 86

/** How much of the screen may catch a swipe back, in dp. The setting of Android ends at 40 as well. */
val EDGE_WIDTHS = 12..40

/** What people know from Xiaomi's own gestures. */
const val XIAOMI_EDGE = 18

/** What plain Android has. */
const val ANDROID_EDGE = 30

/** Reads what is under the key from before the sizes were numbers, where a name stands for both. */
internal object IconSizesSerializer :
    JsonTransformingSerializer<IconSizes>(IconSizes.serializer()) {
    private val names = mapOf("SMALL" to IconSizes(40, 48), "LARGE" to IconSizes(56, 64))

    override fun transformDeserialize(element: JsonElement): JsonElement {
        if (element is JsonObject) return element
        val size = names[(element as? JsonPrimitive)?.content] ?: IconSizes()
        return JsonObject(
            mapOf("list" to JsonPrimitive(size.list), "grid" to JsonPrimitive(size.grid))
        )
    }
}

/** The same for a single size that went by one of the [names]. */
internal abstract class SizeSerializer(private val names: Map<String, Int>) :
    JsonTransformingSerializer<Int?>(Int.serializer().nullable) {
    override fun transformDeserialize(element: JsonElement): JsonElement {
        val text = (element as? JsonPrimitive)?.content
        return (names[text] ?: text?.toIntOrNull())?.let(::JsonPrimitive) ?: JsonNull
    }
}

internal object DigitsSerializer : SizeSerializer(mapOf("SMALL" to 64, "LARGE" to 112))

internal object EdgeSerializer : SizeSerializer(mapOf("NARROW" to 12, "WIDE" to 30))
