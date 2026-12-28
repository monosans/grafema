package io.github.monosans.grafema.data

import io.github.monosans.grafema.letters.LetterIndex
import io.github.monosans.grafema.letters.defaultLanguage
import io.github.monosans.grafema.letters.languagesOf
import io.github.monosans.grafema.letters.phoneLanguage
import io.github.monosans.grafema.letters.wordsOf
import java.util.Locale

/**
 * An app, a shortcut or a folder the way the user sees it, with their own name for it if they gave
 * one.
 *
 * @property icon The one they have chosen for it, if any.
 */
class App(val installed: Installed, val name: String, val icon: IconChoice? = null) {
    val key: String get() = installed.key

    /** Changes whenever the icon may have changed. */
    val iconKey = if (icon == null) installed.iconKey else "${installed.iconKey}#${icon.hashCode()}"
}

class Section(val letter: String, val apps: List<App>)

/**
 * Everything the screens show, worked out from the installed apps and the preferences.
 *
 * @property languages Languages of the app names, which the alphabet can be chosen from.
 * @property alphabet The one the letters come from.
 * @property apps All apps but the hidden ones, and the folders, by name.
 * @property hidden The hidden ones, by name.
 * @property privateSpace That of the phone, whether or not the user wants it here.
 * @property icons The icons of the chosen pack.
 * @property indexes The alphabets of the letters on the screen: the main one and the second, if any.
 * @property sections The same apps under their letters. An app can be in several or in none.
 * @property secondSections The same in the second alphabet, or null if there is none.
 */
class Catalog(
    val preferences: Preferences,
    val languages: List<Locale>,
    val alphabet: Locale,
    val indexes: List<LetterIndex>,
    val apps: List<App>,
    val hidden: List<App>,
    val favorites: List<App>,
    val sections: List<Section>,
    val secondSections: List<Section>?,
    val privateSpace: PrivateSpace?,
    val iconPacks: List<IconPackInfo>,
    val icons: Icons,
    private val indexOf: (Locale) -> LetterIndex
) {
    /** The main alphabet. */
    val index: LetterIndex get() = indexes.first()

    /** What the letters on that side of the screen stand for. */
    fun sectionsOn(side: RailSide): List<Section> =
        secondSections?.takeIf { side == RailSide.START } ?: sections

    /** Whether the home screen has widgets and no apps, see [favorites]. */
    val hasOnlyWidgets: Boolean
        get() = favorites.isEmpty() && preferences.homeWidgets.isNotEmpty()

    /** The letters of [index] an app would be under if it had this name and these letters. */
    fun lettersOf(name: String, chosen: ChosenLetters, index: LetterIndex): Set<String> =
        lettersOf(name, chosen, preferences.everyWord, index, indexOf)

    /** The same with other [preferences] that change nothing about the apps and their letters. */
    fun with(preferences: Preferences): Catalog = Catalog(
        preferences = preferences,
        languages = languages,
        alphabet = alphabet,
        indexes = indexes,
        apps = apps,
        hidden = hidden,
        favorites = favorites,
        sections = sections,
        secondSections = secondSections,
        privateSpace = privateSpace,
        iconPacks = iconPacks,
        icons = icons,
        indexOf = indexOf
    )
}

fun buildCatalog(
    installed: List<Installed>,
    privateSpace: PrivateSpace?,
    preferences: Preferences,
    systemLocales: List<Locale>,
    iconPacks: List<IconPackInfo>,
    icons: Icons,
    indexOf: (Locale) -> LetterIndex
): Catalog {
    val languages = languagesOf(installed.map { it.label }, systemLocales)
    val alphabet =
        preferences.language?.let(::localeOf)
            ?: if (preferences.introduced) {
                phoneLanguage(languages, systemLocales)
            } else {
                defaultLanguage(languages)
            }
    val index = indexOf(alphabet)
    val second =
        preferences.secondLanguage
            ?.takeIf { preferences.sides.size > 1 }
            ?.let(::localeOf)
            ?.takeIf { it != index.locale }
            ?.let(indexOf)

    val (hidden, visible) =
        index
            .sort(
                installed.map {
                    val customization = preferences.customizations[it.key]
                    App(it, customization?.name ?: it.label, customization?.icon)
                },
                App::name
            )
            .partition { it.key in preferences.hidden }
    val folders = preferences.folders.map { folder ->
        AppFolder(folder, visible.filter { it.key in folder.apps })
    }
    val shownFolders =
        folders.map { App(it, it.label, preferences.customizations[it.key]?.icon) }
    val apps = index.sort(visible + shownFolders, App::name)
    val byKey = apps.associateBy(App::key)
    val offHome =
        preferences.folders
            .filter { it.key in preferences.favorites }
            .flatMapTo(mutableSetOf()) { it.apps - it.kept }
    val favorites = preferences.favorites - offHome
    // Whatever isn't on the home screen after all has to be in the list.
    val onlyOnHome = preferences.onlyOnHome.intersect(favorites.toSet())
    val onlyInFolders =
        preferences.folders
            .filter { it.isExclusive && it.key !in onlyOnHome }
            .flatMapTo(mutableSetOf()) { it.apps }
    val unlisted = onlyInFolders + onlyOnHome
    val listed = apps.filterNot { it.key in unlisted }
    return Catalog(
        preferences = preferences,
        languages = languages,
        alphabet = alphabet,
        indexes = listOfNotNull(index, second),
        apps = apps,
        hidden = hidden,
        favorites = favorites.mapNotNull(byKey::get),
        sections = sectionsOf(listed, preferences, index, indexOf),
        secondSections =
            second?.let { sectionsOf(it.sort(listed, App::name), preferences, it, indexOf) },
        privateSpace = privateSpace,
        iconPacks = iconPacks,
        icons = icons,
        indexOf = indexOf
    )
}

/** Extensions, which only a file edited by hand has, could ask for an impossible sort order. */
private fun localeOf(tag: String): Locale = Locale.forLanguageTag(tag).stripExtensions()

/** @param apps They keep their order, but those that begin with a letter come first under it. */
private fun sectionsOf(
    apps: List<App>,
    preferences: Preferences,
    index: LetterIndex,
    indexOf: (Locale) -> LetterIndex
): List<Section> {
    val byLetter =
        apps
            .flatMap { app ->
                val chosen = preferences.customizations[app.key]?.letters.orEmpty()
                lettersOf(app.name, chosen, preferences.everyWord, index, indexOf).map { it to app }
            }.groupBy({ it.first }, { it.second })
    return index.letters.mapNotNull { letter ->
        byLetter[letter]?.let { found ->
            // An eye that looks for M goes by the first letters it sees, and WhiteMax begins with W.
            val (first, others) = found.partition { letter in index.lettersOf(it.name, false) }
            Section(letter, first + others)
        }
    }
}

/**
 * The letters of [index] an app called [name] is under.
 *
 * What the user has [chosen] in another alphabet carries over: a word they have left out stays out,
 * and a letter they have added goes by its sound. The other words keep the letters they have here,
 * so that Chrome under Х and Б in Russian is under C and B in English.
 */
fun lettersOf(
    name: String,
    chosen: ChosenLetters,
    everyWord: Boolean,
    index: LetterIndex,
    indexOf: (Locale) -> LetterIndex
): Set<String> {
    chosen[index.language]?.let { return it }
    val (language, letters) = chosen.entries.lastOrNull() ?: return index.lettersOf(name, everyWord)
    val words = wordsOf(name, everyWord)
    val source = indexOf(localeOf(language))
    val kept = words.filter { source.letterOf(it) in letters }
    val added = letters - words.map(source::letterOf).toSet()
    return (kept + added).mapTo(mutableSetOf(), index::letterOf)
}
