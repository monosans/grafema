package io.github.monosans.grafema.data

import android.content.Context
import androidx.datastore.core.CorruptionException
import androidx.datastore.core.DataStore
import androidx.datastore.core.Serializer
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.dataStore
import java.io.InputStream
import java.io.OutputStream
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNames

/**
 * What the user has set.
 *
 * @property language BCP 47 tag of the alphabet. The introduction leaves one. Null after it stands
 *   for the language of the phone.
 * @property everyWord Whether an app is listed under the letters of all its words.
 * @property theme Whether the colors are light or dark.
 * @property palette Where the colors come from.
 * @property hue The hue of [Palette.OWN], see [Tones].
 * @property black Whether the dark theme has a pure black background, which saves power on OLED.
 * @property iconPack Package of the icon pack, [THEMED_ICONS], or null for the apps' own icons.
 * @property moreIconPacks Where the icons come from that [iconPack] lacks, see [iconSources].
 * @property iconShape What the apps' own icons are cut out to.
 * @property icon How big icons are, in dp, see [iconOn]. Null for what suits the device.
 * @property rails The sides of the screen with letters, see [sides].
 * @property secondLanguage The alphabet of the letters at the start of the screen when they are on both
 * sides, or null for the same one.
 * @property railHeight See [Fit.railHeight]. This is for a device held upright, see [fitOn].
 * @property railPosition See [Fit.railPosition], likewise.
 * @property privateSpace Whether Grafema shows the private space of the phone.
 * @property rotate Whether the home screen turns with a phone. On a tablet it always does.
 * @property favorites Keys of the apps on the home screen, in order.
 * @property onlyOnHome The [favorites] that are left out of the list.
 * @property grid Whether they are in a grid rather than one below the other.
 * @property columns See [Fit.columns], likewise.
 * @property sideways What is chosen for a device held sideways.
 * @property gridNames Whether the names stand below the icons there.
 * @property listLayout How the apps stand under one letter and in a folder.
 * @property listColumns See [Fit.listColumns], for a device held upright as well.
 * @property listGridColumns See [Fit.listGridColumns], likewise.
 * @property listSide The side the apps in the list stand on.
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
 * @property edge How far from the sides a swipe back may start, in dp, see [backEdge].
 * @property gestureLine Whether a line shows the bottom edge while there are no buttons.
 * @property asksInFullScreen Whether a gesture works there only when repeated.
 * @property switchesApps Whether a swipe along the bottom edge goes from one app to another.
 * @property withoutGestures Keys of the apps that don't work along with the gestures.
 * @property gesturesPaused Whether the gestures are off for one of them and have to come back.
 * @property previewSize How large the previews in the settings are, see [previewPoints].
 * @property introduced Whether the introduction has been shown.
 * @property seenVersion The code of the last version whose news the settings have shown, or null if
 * it was one that didn't have any.
 * @property furnished Whether the home screen has been given its first apps.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class Preferences(
    val language: String? = null,
    val everyWord: Boolean = true,
    val theme: Theme = Theme.SYSTEM,
    val palette: Palette = Palette.WALLPAPER,
    val hue: Int = LOGO_HUE,
    val black: Boolean = false,
    val iconPack: String? = null,
    val moreIconPacks: List<String> = emptyList(),
    val iconShape: IconShape = IconShape.SYSTEM,
    @JsonNames("iconSizes", "iconSize")
    @Serializable(IconSerializer::class)
    val icon: Int? = null,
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
    val sideways: Fit = Fit(),
    val gridNames: Boolean = true,
    val listLayout: ListLayoutChoice = ListLayoutChoice.AUTO,
    val listColumns: Int? = null,
    val listGridColumns: Int? = null,
    @JsonNames("listPlace")
    val listSide: RailSide = RailSide.START,
    val place: Place? = null,
    val topPlace: Place? = null,
    val onlyOnHome: Set<String> = emptySet(),
    val folders: List<Folder> = emptyList(),
    val widgets: List<Widget> = emptyList(),
    val widgetsLow: Boolean = false,
    val customizations: Map<String, Customization> = emptyMap(),
    val hidden: Set<String> = emptySet(),
    val buttonsHidden: Boolean = false,
    val hidesButtons: Boolean = false,
    @JsonNames("edgeWidth")
    @Serializable(EdgeSerializer::class)
    val edge: Int? = null,
    val gestureLine: Boolean = true,
    val asksInFullScreen: Boolean = true,
    val switchesApps: Boolean = false,
    val withoutGestures: Set<String> = emptySet(),
    val gesturesPaused: Boolean = false,
    val previewSize: Int = 0,
    val introduced: Boolean = false,
    val seenVersion: Int? = null,
    val furnished: Boolean = false
) {
    /** The sides with letters, in order and at least one, whatever a file edited by hand says. */
    val sides: List<RailSide> get() = rails.sorted().ifEmpty { listOf(RailSide.END) }

    val backEdge: Int get() = edge?.coerceIn(EDGE_WIDTHS) ?: XIAOMI_EDGE

    /** One of the [PREVIEW_SIZES]. */
    val previewPoints: Int get() = previewSize.coerceIn(PREVIEW_SIZES)

    fun iconOn(isTablet: Boolean): Int = icon?.coerceIn(ICON_SIZES) ?: suitedIcon(isTablet, grid)

    fun fitOn(isSideways: Boolean): Fit = if (isSideways) {
        sideways
    } else {
        Fit(columns, railHeight, railPosition, listColumns, listGridColumns)
    }

    fun withFit(isSideways: Boolean, fit: Fit): Preferences = if (isSideways) {
        copy(sideways = fit)
    } else {
        copy(
            columns = fit.columns,
            railHeight = fit.railHeight,
            railPosition = fit.railPosition,
            listColumns = fit.listColumns,
            listGridColumns = fit.listGridColumns
        )
    }

    /**
     * What is chosen for an app goes along when something else opens it from now on, such as its
     * icon for the season.
     *
     * A [hidden] one stays behind: it may have been one of two icons of an app, and hiding the
     * other as well would leave no way to open the app.
     *
     * @param apps All that are installed.
     */
    fun following(apps: List<InstalledApp>): Preferences {
        val installed = apps.mapTo(mutableSetOf(), InstalledApp::key)
        val only = apps.filter(InstalledApp::isOnly).associate { packageIn(it.key) to it.key }
        val moved =
            (favorites + changedApps + folders.flatMap { it.apps + it.kept })
                .filter { it !in installed }
                .mapNotNull { key -> only[packageIn(key)]?.let { key to it } }
                .toMap()
        if (moved.isEmpty()) return this
        fun Set<String>.moved() = mapTo(mutableSetOf()) { moved[it] ?: it }
        val (gone, others) = customizations.entries.partition { it.key in moved }
        return copy(
            favorites = favorites.map { moved[it] ?: it }.distinct(),
            // One that is on the home screen itself stays in the list if it was there.
            onlyOnHome = onlyOnHome.filter { moved[it] !in favorites }.toSet().moved(),
            folders = folders.map { it.copy(apps = it.apps.moved(), kept = it.kept.moved()) },
            customizations =
                gone.associate { moved.getValue(it.key) to it.value } +
                    others.associate { it.key to it.value },
            withoutGestures = withoutGestures.moved()
        )
    }

    /** Keys of the apps with anything chosen for them alone. */
    val changedApps: Set<String> get() = customizations.keys + withoutGestures

    /** An icon comes from the first of them that has it, and otherwise from the app itself. */
    val iconSources: List<String>
        get() = iconPack?.let { (listOf(it) + moreIconPacks).distinct() }.orEmpty()

    /** Makes [source] the last of the [iconSources] or takes it off them. */
    fun withIconSource(source: String, isUsed: Boolean): Preferences {
        val others = iconSources - source
        return withIconSources(if (isUsed) others + source else others)
    }

    fun withSwappedIconSources(one: String, other: String): Preferences =
        withIconSources(iconSources.swap(one, other))

    private fun withIconSources(sources: List<String>): Preferences =
        copy(iconPack = sources.firstOrNull(), moreIconPacks = sources.drop(1))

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

    /** What is new to the home screen comes last there. */
    fun withFavorite(key: String, favorite: Boolean): Preferences {
        val others = favorites - key
        return copy(
            favorites = if (favorite) others + key else others,
            onlyOnHome = if (favorite) onlyOnHome else onlyOnHome - key,
            folders =
                folders.map { folder ->
                    val keeps = favorite && key in folder.apps
                    folder.copy(kept = if (keeps) folder.kept + key else folder.kept - key)
                }
        )
    }

    /**
     * Puts the apps with these [keys] in this order. Others, like those of a locked profile, stay.
     *
     * @param added The key of the one that is new to the home screen, if any.
     */
    fun withArrangedFavorites(keys: List<String>, added: String? = null): Preferences {
        val all = if (added == null || added in favorites) favorites else favorites + added
        val arranged = all.intersect(keys.toSet())
        val next = keys.filter(arranged::contains).iterator()
        val preferences = added?.let { withFavorite(it, true) } ?: this
        return preferences.copy(
            favorites = all.map { key -> if (key in arranged) next.next() else key }
        )
    }

    /** Has the widgets stand like the [arranged] ones. Some may have come or gone meanwhile. */
    fun withArrangedWidgets(arranged: List<Widget>, isLow: Boolean): Preferences {
        val current = widgets.associateBy(Widget::id)
        val known = arranged.map(Widget::id).toSet()
        val placed =
            arranged.mapNotNull { current[it.id]?.copy(place = it.place, isAside = it.isAside) }
        return copy(
            widgets = placed + widgets.filterNot { it.id in known },
            widgetsLow = isLow
        )
    }

    /** Puts the widgets with these ids in each other's place unless they are on different pages. */
    fun withSwappedWidgets(one: Int, other: Int): Preferences {
        val pair = widgets.filter { it.id == one || it.id == other }
        if (pair.size != 2 || pair[0].isAside != pair[1].isAside) return this
        return copy(widgets = widgets.swap(pair[0], pair[1]))
    }
}

/** With [AUTO] a grid takes over where a list would be too long for a thumb. */
enum class ListLayoutChoice { LIST, AUTO, GRID }

/** The code of version 0.3.1. */
const val LAST_WITHOUT_NEWS = 4

/** Where something shows. */
enum class Placement { HOME, LIST, BOTH }

/** Where something stands that is narrower than the screen. */
enum class Place { START, CENTER, END }

/** Where lines of text begin, or where they end. */
enum class RailSide { START, END }

/**
 * @property time Whether the time is on the home screen.
 * @property date Whether the date is.
 * @property digits How big the digits of the time are, in sp, or null for what suits the device.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class Clock(
    val time: Boolean = true,
    val date: Boolean = true,
    @JsonNames("size")
    @Serializable(DigitsSerializer::class)
    val digits: Int? = null,
    val weight: ClockWeight = ClockWeight.LIGHT
)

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
 * @property icon Shows instead of the one that the chosen icon pack has.
 */
@Serializable
data class Customization(
    val name: String? = null,
    val letters: ChosenLetters = emptyMap(),
    val icon: IconChoice? = null
)

typealias ChosenLetters = Map<String, Set<String>>

val Context.preferences: DataStore<Preferences> by dataStore(
    fileName = "preferences.json",
    serializer = PreferencesSerializer,
    corruptionHandler = ReplaceFileCorruptionHandler { Preferences() }
)

/** The package and the profile in the [key] of an app, see [appsOf]. */
private fun packageIn(key: String): Pair<String, String> =
    key.substringBefore('/') to key.substringAfterLast('#')

/** One of them may be gone by now. The other then stays where it is. */
private fun <T> List<T>.swap(one: T, other: T): List<T> = map {
    when {
        one !in this || other !in this -> it
        it == one -> other
        it == other -> one
        else -> it
    }
}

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
