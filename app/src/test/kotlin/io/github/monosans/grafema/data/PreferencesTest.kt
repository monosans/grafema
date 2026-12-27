package io.github.monosans.grafema.data

import java.io.ByteArrayOutputStream
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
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
    fun `sizes are read by number and by the names they once had`() = runBlocking {
        val large =
            Preferences(iconSizes = IconSizes(56, 64), edge = 30, clock = Clock(digits = 112))
        assertEquals(
            large,
            read("""{"iconSize":"LARGE","edgeWidth":"WIDE","clock":{"size":"LARGE"}}""")
        )
        assertEquals(
            large,
            read(
                """{"iconSizes":{"list":56,"grid":64},"edge":30,"clock":{"digits":112}}"""
            )
        )
        assertEquals(
            Preferences(),
            read("""{"iconSize":"MEDIUM","edgeWidth":"NORMAL","clock":{"size":null}}""")
        )
    }

    @Test
    fun `version 0_1_0 finds none of the numbers where it expects names`() = runBlocking {
        val output = ByteArrayOutputStream()
        PreferencesSerializer.writeTo(
            Preferences(iconSizes = IconSizes(56, 64), edge = 30, clock = Clock(digits = 112)),
            output
        )
        val json = Json.parseToJsonElement("$output").jsonObject
        assertEquals(setOf("iconSizes", "edge", "clock"), json.keys)
        assertEquals(setOf("digits"), json.getValue("clock").jsonObject.keys)
    }

    @Test
    fun `a size stays within its limits`() {
        assertEquals(48, IconSizes().listOn(isTablet = false))
        assertEquals(60, IconSizes().gridOn(isTablet = true))
        assertEquals(LIST_ICONS.first, IconSizes(list = 1).listOn(isTablet = false))
        assertEquals(GRID_ICONS.last, IconSizes(grid = 900).gridOn(isTablet = false))
    }
}
