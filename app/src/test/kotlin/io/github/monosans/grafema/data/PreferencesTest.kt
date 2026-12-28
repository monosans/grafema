package io.github.monosans.grafema.data

import java.io.ByteArrayOutputStream
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PreferencesTest {
    private suspend fun read(json: String) = PreferencesSerializer.readFrom(json.byteInputStream())

    @Test
    fun `settings of other versions are read as far as they are known`() = runBlocking {
        assertEquals(Preferences(), read("{}"))
        assertEquals(
            Preferences(language = "ru", widgets = listOf(Widget(7, 120))),
            read(
                """{"language":"ru","palette":"SEPIA","new":1,"widgets":[{"id":7,"height":120}]}"""
            )
        )
        assertEquals(
            Preferences(
                customizations = mapOf("a" to Customization(letters = mapOf("ru" to setOf("Я"))))
            ),
            read("""{"customizations":{"a":{"letters":{"ru":["Я"]},"new":1}}}""")
        )
    }

    @Test
    fun `the icon packs keep their order while one comes, goes or moves`() {
        val preferences = Preferences(iconPack = "a", moreIconPacks = listOf("b", "a", "c"))
        assertEquals(listOf("a", "b", "c"), preferences.iconSources)
        fun sourcesOf(change: Preferences.() -> Preferences) = preferences.change().iconSources
        assertEquals(listOf("b", "a", "c"), sourcesOf { withSwappedIconSources("b", "a") })
        assertEquals(listOf("a", "b", "c"), sourcesOf { withSwappedIconSources("b", "gone") })
        assertEquals(listOf("b", "c"), sourcesOf { withIconSource("a", false) })
        assertEquals(listOf("a", "c", "b"), sourcesOf { withIconSource("b", true) })
        // The ones of a version that kept them for later don't come back.
        val own = Preferences(moreIconPacks = listOf("b", "c"))
        assertEquals(emptyList<String>(), own.iconSources)
        assertEquals(listOf("a"), own.withIconSource("a", true).iconSources)
    }

    @Test
    fun `widgets change places only on the same page`() {
        val (one, other, aside) =
            listOf(Widget(1, 102), Widget(2, 220), Widget(3, 102, isAside = true))
        val preferences = Preferences(widgets = listOf(one, aside, other))
        assertEquals(
            listOf(other, aside, one),
            preferences.withSwappedWidgets(one.id, other.id).widgets
        )
        assertEquals(preferences, preferences.withSwappedWidgets(one.id, aside.id))
        assertEquals(preferences, preferences.withSwappedWidgets(one.id, 4))
    }

    @Test
    fun `an app that comes to the home screen can stand anywhere`() {
        val folder = Folder("f", "Folder", apps = setOf("new"))
        val preferences =
            Preferences(favorites = listOf("a", "locked", "b", "f"), folders = listOf(folder))
        val arranged =
            preferences.withArrangedFavorites(listOf("new", "a", "b", "f"), "new")
        assertEquals(listOf("new", "locked", "a", "b", "f"), arranged.favorites)
        // It stays there although its folder is there too.
        assertEquals(setOf("new"), arranged.folders.single().kept)
        assertEquals(preferences.folders, arranged.withFavorite("new", false).folders)
    }

    @Test
    fun `an app in a folder on the home screen gets out of it without moving the hidden ones`() {
        val folder = Folder("f", "Folder", apps = setOf("new", "hidden"))
        val preferences =
            Preferences(favorites = listOf("new", "hidden", "a", "f"), folders = listOf(folder))
        val arranged = preferences.withArrangedFavorites(listOf("a", "new", "f"), "new")
        assertEquals(listOf("a", "hidden", "new", "f"), arranged.favorites)
        assertEquals(setOf("new"), arranged.folders.single().kept)
    }

    @Test
    fun `widgets that are arranged keep what has changed meanwhile`() {
        val (one, other) = List(2) { Widget(it, 102) }
        val resized = one.copy(height = 220)
        val preferences = Preferences(widgets = listOf(resized, other))
        assertEquals(
            listOf(other, resized.copy(place = Place.END, isAside = true)),
            preferences
                .withArrangedWidgets(
                    listOf(other, one.copy(place = Place.END, isAside = true)),
                    isLow = false
                ).widgets
        )
    }

    @Test
    fun `widgets that come or go while others are arranged stay that way`() {
        val (gone, one, other, new) = List(4) { Widget(it, 102) }
        val preferences = Preferences(widgets = listOf(one, other, new))
        assertEquals(
            listOf(other, one, new),
            preferences.withArrangedWidgets(listOf(gone, other, one), isLow = true).widgets
        )
    }

    @Test
    fun `sizes are read by number and by the names they once had`() = runBlocking {
        val large =
            Preferences(icon = 56, edge = 30, clock = Clock(digits = 112))
        assertEquals(
            large,
            read("""{"iconSize":"LARGE","edgeWidth":"WIDE","clock":{"size":"LARGE"}}""")
        )
        assertEquals(
            large,
            read(
                """{"icon":56,"edge":30,"clock":{"digits":112}}"""
            )
        )
        assertEquals(
            Preferences(),
            read("""{"iconSize":"MEDIUM","edgeWidth":"NORMAL","clock":{"size":null}}""")
        )
    }

    @Test
    fun `the list that once stood in the middle goes back to the start`() = runBlocking {
        val sides = listOf("START", "CENTER", "END").map {
            read("""{"listPlace":"$it"}""").listSide
        }
        assertEquals(listOf(RailSide.START, RailSide.START, RailSide.END), sides)
    }

    @Test
    fun `the two sizes icons once had become one`() = runBlocking {
        fun sizes(list: Int?, grid: Int?) = """{"iconSizes":{"list":$list,"grid":$grid}}"""
        assertEquals(40, read(sizes(40, 64)).icon)
        assertEquals(64, read(sizes(null, 64)).icon)
        assertNull(read(sizes(null, null)).icon)
        assertEquals(64, read("""{"iconSizes":{"grid":64}}""").icon)
        assertEquals(40, read("""{"iconSizes":{"grid":64,"list":40}}""").icon)
    }

    @Test
    fun `each way of holding the device has settings of its own`() {
        val upright = Fit(5, railHeight = 60, listColumns = 1, listGridColumns = 4)
        val sideways = Fit(columns = 9, railPosition = 20, listColumns = 3)
        val both = Preferences().withFit(false, upright).withFit(true, sideways)
        assertEquals(upright, both.fitOn(isSideways = false))
        assertEquals(sideways, both.fitOn(isSideways = true))
    }

    @Test
    fun `version 0_1_0 finds none of the numbers where it expects names`() = runBlocking {
        val output = ByteArrayOutputStream()
        PreferencesSerializer.writeTo(
            Preferences(icon = 56, edge = 30, clock = Clock(digits = 112)),
            output
        )
        val json = Json.parseToJsonElement("$output").jsonObject
        assertEquals(setOf("icon", "edge", "clock"), json.keys)
        assertEquals(setOf("digits"), json.getValue("clock").jsonObject.keys)
    }

    @Test
    fun `a size stays within its limits`() {
        assertEquals(48, Preferences().iconOn(isTablet = false))
        assertEquals(56, Preferences(grid = true).iconOn(isTablet = false))
        assertEquals(60, Preferences().iconOn(isTablet = true))
        assertEquals(ICON_SIZES.first, Preferences(icon = 1).iconOn(isTablet = false))
        assertEquals(ICON_SIZES.last, Preferences(icon = 900).iconOn(isTablet = false))
    }
}
