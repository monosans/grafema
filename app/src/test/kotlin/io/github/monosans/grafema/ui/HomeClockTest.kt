package io.github.monosans.grafema.ui

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class HomeClockTest {
    private fun patternOf(language: String, skeleton: String) =
        patternOf(Locale.forLanguageTag(language), skeleton)

    @Test
    fun `the time has only hours and minutes`() {
        assertEquals("h:mm", patternOf("en", "hm"))
        assertEquals("h:mm", patternOf("zh", "hm"))
        assertEquals("K:mm", patternOf("ja", "hm"))
        assertEquals("HH:mm", patternOf("ru", "Hm"))
        assertEquals("HH:mm", patternOf("bg", "Hm"))
    }

    @Test
    fun `every language has a time`() {
        for (locale in Locale.getAvailableLocales()) {
            for (skeleton in listOf("Hm", "hm")) {
                val pattern = patternOf(locale, skeleton)
                assertTrue("$locale: $pattern", Regex("[HhKk]{1,2}.*mm").matches(pattern))
            }
        }
    }

    @Test
    fun `the date keeps its words`() {
        assertTrue("'de'" in patternOf("es", "EEEEdMMMM"))
    }
}
