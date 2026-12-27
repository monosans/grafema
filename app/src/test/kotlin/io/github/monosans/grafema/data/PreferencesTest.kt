package io.github.monosans.grafema.data

import kotlinx.coroutines.runBlocking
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
}
