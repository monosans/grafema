package io.github.monosans.grafema.data

import android.content.pm.ShortcutInfo
import io.github.monosans.grafema.fakeApp
import io.github.monosans.grafema.launcherActivity
import io.github.monosans.grafema.letters.LetterIndex
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class CatalogTest {
    private val station = fakeApp("АЗС Рядом")
    private val lucky = fakeApp("Lucky App")
    private val knight = fakeApp("Луковый рыцарь")

    private fun catalog(preferences: Preferences, vararg more: Installed) = buildCatalog(
        installed = listOf(station, lucky, knight) + more,
        privateSpace = null,
        preferences = preferences,
        systemLocales = listOf(Locale.forLanguageTag("ru")),
        iconPacks = emptyList(),
        icons = Icons(
            RuntimeEnvironment.getApplication(),
            IconStyle(
                sources = emptyList(),
                colors = null,
                shape = IconShape.SYSTEM,
                size = 48,
                density = 160
            ),
            MutableStateFlow(emptySet())
        ),
        indexOf = ::LetterIndex
    )

    private fun Catalog.names() = sections.associate { section ->
        section.letter to section.apps.map(App::name)
    }

    @Test
    fun `the chosen language decides the letters`() {
        assertEquals(
            mapOf(
                "А" to listOf("АЗС Рядом", "Lucky App"),
                "Л" to listOf("Lucky App", "Луковый рыцарь"),
                "Р" to listOf("АЗС Рядом")
            ),
            catalog(Preferences(language = "ru")).names()
        )
        assertEquals(
            mapOf("A" to listOf("АЗС Рядом"), "L" to listOf("Lucky App", "Луковый рыцарь")),
            catalog(Preferences(language = "en", everyWord = false)).names()
        )
    }

    private fun opened(key: String, isOnly: Boolean = true) =
        InstalledApp(key, "Bank", launcherActivity("Bank"), isOnly)

    @Test
    fun `what is chosen for an app follows it to its new icon`() {
        val old = "bank/.Usual#0"
        val new = "bank/.NewYear#0"
        val name = Customization(name = "Money")
        fun chosen(key: String) = Preferences(
            favorites = listOf("a", key, "b"),
            onlyOnHome = setOf(key),
            folders = listOf(Folder("folder:1", "F", setOf(key, "a"), kept = setOf(key))),
            customizations = mapOf(key to name),
            withoutGestures = setOf(key)
        )
        assertEquals(chosen(new), chosen(old).following(listOf(opened(new))))
        val unchanged =
            listOf(
                emptyList(),
                listOf(opened(old, isOnly = false), opened(new, isOnly = false)),
                // The same app in the work profile.
                listOf(opened("bank/.NewYear#10")),
                // It could be either of them.
                listOf(opened(new, isOnly = false), opened("bank/.Winter#0", isOnly = false))
            )
        unchanged.forEach { assertEquals(chosen(old), chosen(old).following(it)) }
    }

    @Test
    fun `the last icon of an app keeps its own settings and stays in sight`() {
        val old = "bank/.Usual#0"
        val new = "bank/.NewYear#0"
        val own = Customization(name = "Own")
        val preferences =
            Preferences(
                favorites = listOf(new, "a", old),
                onlyOnHome = setOf(old),
                customizations = mapOf(old to Customization(name = "Old"), new to own),
                hidden = setOf(old)
            )
        assertEquals(
            Preferences(
                favorites = listOf(new, "a"),
                customizations = mapOf(new to own),
                hidden = setOf(old)
            ),
            preferences.following(listOf(opened(new)))
        )
    }

    @Test
    fun `only those who never chose keep the alphabet of the phone`() {
        assertEquals("en", catalog(Preferences()).alphabet.language)
        assertEquals("ru", catalog(Preferences(introduced = true)).alphabet.language)
        val english = Preferences(language = "en", introduced = true)
        assertEquals("en", catalog(english).alphabet.language)
    }

    @Test
    fun `under a letter the apps that begin with it come first`() {
        val apps = listOf("WhiteMax", "Mail", "Messages", "Open Maps", "Maxim").map(::fakeApp)
        val names = catalog(Preferences(language = "en"), *apps.toTypedArray()).names()
        assertEquals(
            listOf("Mail", "Maxim", "Messages", "Open Maps", "WhiteMax"),
            names["M"]
        )
        assertEquals(listOf("WhiteMax"), names["W"])
    }

    @Test
    fun `a letter the user has chosen finds its word too`() {
        val white = fakeApp("WhiteMax")
        val chosen = mapOf(white.key to Customization(letters = mapOf("en" to setOf("M", "Z"))))
        val preferences =
            Preferences(language = "en", everyWord = false, customizations = chosen)
        val names = catalog(preferences, white, fakeApp("Messages"), fakeApp("Zoom")).names()
        assertEquals(listOf("Messages", "WhiteMax"), names["M"])
        assertEquals(listOf("Zoom", "WhiteMax"), names["Z"])
    }

    @Test
    fun `the second alphabet takes letters on both sides`() {
        val preferences = Preferences(language = "ru", secondLanguage = "en", everyWord = false)
        assertNull(catalog(preferences).secondSections)

        val both = catalog(preferences.copy(rails = RailSide.entries.toSet()))
        assertEquals(listOf("А", "Л"), both.sections.map(Section::letter))
        assertEquals(listOf("A", "L"), both.secondSections?.map(Section::letter))

        val same = preferences.copy(rails = RailSide.entries.toSet(), secondLanguage = "ru")
        assertNull(catalog(same).secondSections)
    }

    @Test
    fun `a language with an impossible sort order counts without it`() {
        assertEquals(
            catalog(Preferences(language = "en")).names(),
            catalog(Preferences(language = "en-u-ks-foo")).names()
        )
    }

    @Test
    fun `a new name moves the app to its letter`() {
        val renamed = mapOf(lucky.key to Customization(name = "Яблоко"))
        assertEquals(
            listOf("Яблоко"),
            catalog(Preferences(language = "ru", customizations = renamed)).names()["Я"]
        )
    }

    @Test
    fun `chosen letters replace the automatic ones and follow the alphabet`() {
        val chosen = mapOf(lucky.key to Customization(letters = mapOf("ru" to setOf("Ш", "Р"))))
        val russian = catalog(Preferences(language = "ru", customizations = chosen)).names()
        assertEquals(listOf("Луковый рыцарь"), russian["Л"])
        assertEquals(listOf("Lucky App"), russian["Ш"])
        // Neither begins with the letter, so they go by their names.
        assertEquals(listOf("АЗС Рядом", "Lucky App"), russian["Р"])
        val english = catalog(Preferences(language = "en", customizations = chosen)).names()
        assertEquals(listOf("Lucky App"), english["S"])
        assertEquals(listOf("АЗС Рядом", "Lucky App"), english["R"])
    }

    @Test
    fun `chosen letters carry over word by word`() {
        fun english(name: String, vararg russian: String) =
            lettersOf(name, mapOf("ru" to russian.toSet()), true, LetterIndex(Locale.ENGLISH)) {
                LetterIndex(it)
            }
        assertEquals(setOf("C", "B"), english("Chrome", "Х", "Б"))
        assertEquals(setOf("P", "G"), english("Photos", "Ф", "Г"))
        assertEquals(setOf("B"), english("Chrome", "Б"))
        assertEquals(setOf("G"), english("Яндекс Go", "Г"))
        assertEquals(emptySet<String>(), english("Chrome"))
    }

    @Test
    fun `each alphabet has letters of its own`() {
        val chosen = linkedMapOf("ru" to setOf("Ч"), "en" to setOf("M"))
        val preferences =
            Preferences(
                language = "ru",
                rails = RailSide.entries.toSet(),
                secondLanguage = "en",
                customizations = mapOf(lucky.key to Customization(letters = chosen))
            )
        val catalog = catalog(preferences)
        assertEquals(listOf("Lucky App"), catalog.names()["Ч"])
        val second = catalog.secondSections!!.associate { it.letter to it.apps.map(App::name) }
        assertEquals(listOf("Lucky App"), second["M"])
        assertEquals(null, second["C"])
    }

    @Test
    fun `a hidden app is nowhere until it is shown again`() {
        val preferences =
            Preferences(language = "ru", favorites = listOf(lucky.key), hidden = setOf(lucky.key))
        val catalog = catalog(preferences)
        assertEquals(listOf("Lucky App"), catalog.hidden.map(App::name))
        assertEquals(2, catalog.apps.size)
        assertEquals(emptyList<App>(), catalog.favorites)
        assertEquals(listOf("Луковый рыцарь"), catalog.names()["Л"])
        assertEquals(1, catalog(preferences.copy(hidden = emptySet())).favorites.size)
    }

    @Test
    fun `an app without letters stays out of the list but not out of the search`() {
        val hidden = mapOf(lucky.key to Customization(letters = mapOf("ru" to emptySet())))
        val catalog = catalog(Preferences(language = "ru", customizations = hidden))
        assertEquals(listOf("Луковый рыцарь"), catalog.names()["Л"])
        assertEquals(3, catalog.apps.size)
    }

    @Test
    fun `a shortcut is listed, renamed and put on the home screen like an app`() {
        val info =
            ShortcutInfo
                .Builder(RuntimeEnvironment.getApplication(), "page")
                .setShortLabel("Мой банк")
                .build()
        val page = PinnedShortcut(info, 0)
        val preferences =
            Preferences(
                language = "ru",
                favorites = listOf(page.key),
                customizations = mapOf(page.key to Customization(name = "Bank"))
            )
        assertEquals(listOf("Мой банк"), catalog(Preferences(language = "ru"), page).names()["М"])
        val catalog = catalog(preferences, page)
        assertEquals(listOf("Bank"), catalog.names()["Б"])
        assertEquals(listOf("Bank"), catalog.favorites.map(App::name))

        val onlyOnHome = preferences.copy(onlyOnHome = setOf(page.key))
        val short = catalog(onlyOnHome, page)
        assertEquals(null, short.names()["Б"])
        assertEquals(listOf("Bank"), short.favorites.map(App::name))
        assertEquals(4, short.apps.size)
        val offHome = catalog(onlyOnHome.copy(favorites = emptyList()), page)
        assertEquals(listOf("Bank"), offHome.names()["Б"])
    }

    @Test
    fun `favorites keep their order and lose removed apps`() {
        val favorites = listOf(knight.key, "gone", station.key)
        assertEquals(
            listOf("Луковый рыцарь", "АЗС Рядом"),
            catalog(Preferences(language = "ru", favorites = favorites)).favorites.map(App::name)
        )
    }

    @Test
    fun `a folder is listed among the apps and takes its own off the list only when told to`() {
        val folder = Folder("folder:1", "Рыцари", setOf(knight.key, lucky.key, "gone"))
        val preferences =
            Preferences(
                language = "ru",
                everyWord = false,
                favorites = listOf(folder.key),
                folders = listOf(folder)
            )
        val catalog = catalog(preferences)
        val content = (catalog.favorites.single().installed as AppFolder).content
        assertEquals(listOf("Lucky App", "Луковый рыцарь"), content.map(App::name))
        assertEquals(listOf("Рыцари"), catalog.names()["Р"])
        assertEquals(listOf("Lucky App", "Луковый рыцарь"), catalog.names()["Л"])

        val exclusive = preferences.copy(folders = listOf(folder.copy(isExclusive = true)))
        assertEquals(setOf("А", "Р"), catalog(exclusive).names().keys)
        assertEquals(4, catalog(exclusive).apps.size)

        // A folder that isn't in the list takes nothing off it.
        val onlyHome = exclusive.withPlacement(folder.key, Placement.HOME)
        assertEquals(setOf("А", "Л"), catalog(onlyHome).names().keys)
        assertEquals(4, catalog(onlyHome).apps.size)
    }

    @Test
    fun `a hidden app is not in its folder either`() {
        val folder = Folder("folder:1", "Рыцари", setOf(knight.key, lucky.key))
        val preferences =
            Preferences(language = "ru", folders = listOf(folder), hidden = setOf(lucky.key))
        val shown = catalog(preferences).apps.first { it.key == folder.key }.installed as AppFolder
        assertEquals(listOf("Луковый рыцарь"), shown.content.map(App::name))
    }
}
