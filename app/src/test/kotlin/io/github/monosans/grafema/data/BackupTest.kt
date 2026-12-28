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
            read(backupOf(preferences))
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
        assertEquals(Preferences(), read(backupOf(state)))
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
            read(backupOf(edited))
        )
    }

    @Test
    fun `a backup with many pictures comes back whole`() {
        val picture = "A".repeat(100_000)
        val customizations =
            (1..100).associate { "a/$it#0" to Customization(icon = IconChoice(picture = picture)) }
        val preferences = Preferences(customizations = customizations)
        assertEquals(preferences, read(backupOf(preferences)))
    }

    @Test
    fun `what is too much for an icon is left out`() {
        val large = Customization("Maps", icon = IconChoice(picture = "A".repeat(1_000_000)))
        val edited =
            Preferences(
                iconPack = "a",
                moreIconPacks = listOf("b", "b"),
                customizations = mapOf("a/a#0" to large)
            )
        assertEquals(
            edited.copy(
                moreIconPacks = listOf("b"),
                customizations = mapOf("a/a#0" to Customization("Maps"))
            ),
            read(backupOf(edited))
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
            assertNull(text, read(text))
        }
    }

    private fun read(backup: String) = preferencesFrom(backup.byteInputStream())
}
