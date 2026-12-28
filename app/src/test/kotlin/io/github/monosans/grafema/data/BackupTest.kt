package io.github.monosans.grafema.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BackupTest {
    @Test
    fun `a backup brings back everything but the widgets`() {
        val preferences =
            Preferences(
                language = "ru",
                everyWord = false,
                favorites = listOf("a/a#0"),
                widgets = listOf(Widget(7, 120)),
                customizations =
                    mapOf(
                        "a/a#0" to Customization("Карта", mapOf("ru" to setOf("К"))),
                        "b/b#0" to Customization(icon = IconChoice(picture = "AAAA"))
                    )
            )
        assertEquals(
            preferences.copy(widgets = emptyList()),
            preferencesFrom(backupOf(preferences))
        )
    }

    @Test
    fun `what is true of one phone only stays there`() {
        val state =
            Preferences(
                widgets = listOf(Widget(7, 120)),
                buttonsHidden = true,
                hidesButtons = true,
                gesturesPaused = true,
                seenVersion = 3
            )
        assertEquals(Preferences(), preferencesFrom(backupOf(state)))
        assertEquals(state.copy(language = "ru"), Preferences(language = "ru").withStateOf(state))
    }

    @Test
    fun `nothing is there twice after someone has edited the file`() {
        val folder = Folder("folder:1", "Games", setOf("a/a#0"))
        val edited =
            Preferences(
                favorites = listOf("a/a#0", "a/a#0"),
                folders = listOf(folder, folder.copy(name = "Work"), folder.copy(key = "a/a#0"))
            )
        assertEquals(
            Preferences(favorites = listOf("a/a#0"), folders = listOf(folder)),
            preferencesFrom(backupOf(edited))
        )
    }

    @Test
    fun `other files are refused`() {
        for (text in listOf(
            "",
            "{}",
            "[1]",
            "PNG",
            """{"preferences":{}}""",
            """{"grafema":1}""",
            """{"grafema":2,"preferences":{}}"""
        )) {
            assertNull(text, preferencesFrom(text))
        }
    }
}
