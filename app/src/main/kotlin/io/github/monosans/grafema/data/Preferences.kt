package io.github.monosans.grafema.data

import android.content.Context
import androidx.datastore.core.CorruptionException
import androidx.datastore.core.DataStore
import androidx.datastore.core.Serializer
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.dataStore
import java.io.InputStream
import java.io.OutputStream
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/**
 * What the user has set.
 *
 * @property language BCP 47 tag of the alphabet, or null to choose it automatically.
 * @property everyWord Whether an app is listed under the letters of all its words.
 * @property theme Whether the colors are light or dark.
 * @property palette Where the colors come from.
 * @property hue The hue of [Palette.OWN], see [Tones].
 * @property black Whether the dark theme has a pure black background, which saves power on OLED.
 * @property iconPack Package of the icon pack, [THEMED_ICONS], or null for the apps' own icons.
 * @property iconShape What the apps' own icons are cut out to.
 * @property iconSize How big icons are, on the home screen and in the list.
 * @property rails The sides of the screen with letters, see [sides].
 * @property secondLanguage The alphabet of the letters at the start of the screen when they are on both
 * sides, or null for the same one.
 * @property railHeight How much of the screen's height the letters take, in percent, see
 * [RAIL_HEIGHTS]. Null for what suits the device.
 * @property railPosition Where they are in what is left of the height, in percent from the bottom.
 * Null for what suits the device.
 * @property privateSpace Whether Grafema shows the private space of the phone.
 * @property rotate Whether the home screen turns with a phone. On a tablet it always does.
 * @property favorites Keys of the apps on the home screen, in order.
 * @property onlyOnHome The [favorites] that are left out of the list.
 * @property grid Whether they are in a grid rather than one below the other.
 * @property columns How many are in a row of the grid, or null for as many as fit well.
 * @property gridNames Whether the names stand below the icons there.
 * @property listLayout How the apps stand under one letter and in a folder.
 * @property place Where the apps on the home screen of a tablet stand, or null for what suits it.
 * @property topPlace The same for the clock and the widgets, on a phone as well.
 * @property folders The folders for apps, on the home screen or not.
 * @property widgets Widgets on the home screen and the page beside it, in order.
 * @property widgetsLow Whether those on the home screen stand above the apps instead of under the
 * clock.
 * @property customizations Changes to single apps by their keys.
 * @property hidden Keys of the apps to show nowhere.
 * @property buttonsHidden Whether the user has hidden the navigation buttons and wants them to stay so.
 * @property hidesButtons Whether to hide them from here, over and over again.
 * @property edgeWidth How far from the sides a swipe back may start.
 * @property gestureLine Whether a line shows the bottom edge while there are no buttons.
 * @property asksInFullScreen Whether a gesture works there only when repeated.
 * @property switchesApps Whether a swipe along the bottom edge goes from one app to another.
 * @property withoutGestures Keys of the apps that don't work along with the gestures.
 * @property gesturesPaused Whether the gestures are off for one of them and have to come back.
 * @property introduced Whether the introduction has been shown.
 * @property furnished Whether the home screen has been given its first apps.
 */
@Serializable
data class Preferences(
    val language: String? = null,
    val everyWord: Boolean = true,
    val theme: Theme = Theme.SYSTEM,
    val palette: Palette = Palette.WALLPAPER,
    val hue: Int = LOGO_HUE,
    val black: Boolean = false,
    val iconPack: String? = null,
    val iconShape: IconShape = IconShape.SYSTEM,
    val iconSize: IconSize = IconSize.MEDIUM,
    val rails: Set<RailSide> = setOf(RailSide.END),
    val secondLanguage: String? = null,
    val railHeight: Int? = null,
    val railPosition: Int? = null,
    val privateSpace: Boolean = false,
    val rotate: Boolean = false,
    val clock: Clock = Clock(),
    val favorites: List<String> = emptyList(),
    val grid: Boolean = false,
    val columns: Int? = null,
    val gridNames: Boolean = true,
    val listLayout: ListLayoutChoice = ListLayoutChoice.AUTO,
    val place: HomePlace? = null,
    val topPlace: HomePlace? = null,
    val onlyOnHome: Set<String> = emptySet(),
    val folders: List<Folder> = emptyList(),
    val widgets: List<Widget> = emptyList(),
    val widgetsLow: Boolean = false,
    val customizations: Map<String, Customization> = emptyMap(),
    val hidden: Set<String> = emptySet(),
    val buttonsHidden: Boolean = false,
    val hidesButtons: Boolean = false,
    val edgeWidth: EdgeWidth = EdgeWidth.NORMAL,
    val gestureLine: Boolean = true,
    val asksInFullScreen: Boolean = true,
    val switchesApps: Boolean = false,
    val withoutGestures: Set<String> = emptySet(),
    val gesturesPaused: Boolean = false,
    val introduced: Boolean = false,
    val furnished: Boolean = false
) {
    /** The sides with letters, in order and at least one, whatever a file edited by hand says. */
    val sides: List<RailSide> get() = rails.sorted().ifEmpty { listOf(RailSide.END) }

    val homeWidgets: List<Widget> get() = widgets.filterNot(Widget::isAside)

    val asideWidgets: List<Widget> get() = widgets.filter(Widget::isAside)

    fun placementOf(key: String): Placement = when (key) {
        !in favorites -> Placement.LIST
        in onlyOnHome -> Placement.HOME
        else -> Placement.BOTH
    }

    /** What is new to the home screen comes last there. */
    fun withPlacement(key: String, placement: Placement): Preferences = copy(
        favorites =
            when {
                placement == Placement.LIST -> favorites - key
                key in favorites -> favorites
                else -> favorites + key
            },
        onlyOnHome = if (placement == Placement.HOME) onlyOnHome + key else onlyOnHome - key
    )

    /** Puts the widgets with these ids in each other's place unless they are on different pages. */
    fun withSwappedWidgets(one: Int, other: Int): Preferences {
        val pair = widgets.filter { it.id == one || it.id == other }
        if (pair.size != 2 || pair[0].isAside != pair[1].isAside) return this
        val swapped =
            widgets.map {
                when (it) {
                    pair[0] -> pair[1]
                    pair[1] -> pair[0]
                    else -> it
                }
            }
        return copy(widgets = swapped)
    }
}

/** With [AUTO] a grid takes over where a list would be too long for a thumb. */
enum class ListLayoutChoice { LIST, AUTO, GRID }

/** Where something shows. */
enum class Placement { HOME, LIST, BOTH }

/** Where something on the home screen stands that is narrower than the screen. */
enum class HomePlace { START, CENTER, END }

/** Where lines of text begin, or where they end. */
enum class RailSide { START, END }

/** Any lower, and the letters of a long alphabet are too close to each other to pick one. */
val RAIL_HEIGHTS = 40..100

/**
 * @property time Whether the time is on the home screen.
 * @property date Whether the date is.
 */
@Serializable
data class Clock(
    val time: Boolean = true,
    val date: Boolean = true,
    val size: ClockSize = ClockSize.MEDIUM,
    val weight: ClockWeight = ClockWeight.LIGHT
)

/**
 * The medium sizes are Android's own: that of app icons in general and that on its home screen.
 *
 * @property dp The sides of an icon in a list, beside its name.
 * @property gridDp The same in a grid.
 */
enum class IconSize(val dp: Int, val gridDp: Int) { SMALL(40, 48), MEDIUM(48, 56), LARGE(56, 64) }

/**
 * [NORMAL] is what people know from Xiaomi's own gestures, [WIDE] from plain Android.
 *
 * @property dp How much of the screen catches the swipes.
 */
enum class EdgeWidth(val dp: Int) { NARROW(12), NORMAL(18), WIDE(30) }

/**
 * [MEDIUM] is the clock on the lock screen of Android, [SMALL] the one in its clock app.
 *
 * @property sp Height of the digits.
 */
enum class ClockSize(val sp: Float) { SMALL(64f), MEDIUM(86f), LARGE(112f) }

/** @property value As in fonts, where 400 is regular. */
enum class ClockWeight(val value: Int) { LIGHT(300), MEDIUM(500), BOLD(700) }

enum class Theme { SYSTEM, LIGHT, DARK }

enum class Palette {
    /** The colors Android makes from the wallpaper. Before Android 12 it is the same as [OWN]. */
    WALLPAPER,

    /** The color the user has chosen, that of the logo until then. */
    OWN,

    /** Shades of gray. */
    NEUTRAL
}

/**
 * @property name Replaces the app's own name unless null.
 * @property letters Those chosen instead of the automatic ones, by the language of the alphabet they
 * are from, the last chosen at the end. An empty set takes the app off the list.
 */
@Serializable
data class Customization(val name: String? = null, val letters: ChosenLetters = emptyMap())

typealias ChosenLetters = Map<String, Set<String>>

val Context.preferences: DataStore<Preferences> by dataStore(
    fileName = "preferences.json",
    serializer = PreferencesSerializer,
    corruptionHandler = ReplaceFileCorruptionHandler { Preferences() }
)

internal object PreferencesSerializer : Serializer<Preferences> {
    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    override val defaultValue = Preferences()

    override suspend fun readFrom(input: InputStream): Preferences = try {
        json.decodeFromString(input.readBytes().decodeToString())
    } catch (e: SerializationException) {
        throw CorruptionException("The preferences are not valid JSON", e)
    }

    override suspend fun writeTo(t: Preferences, output: OutputStream) {
        output.write(json.encodeToString(t).encodeToByteArray())
    }
}
