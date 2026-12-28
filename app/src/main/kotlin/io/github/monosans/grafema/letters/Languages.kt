package io.github.monosans.grafema.letters

import android.icu.lang.UScript
import android.icu.util.ULocale
import java.util.Locale

/**
 * The languages [names] start in, the most common first.
 *
 * A name shows only its script, so the language comes from [systemLocales]: Cyrillic is Russian for
 * someone whose phone speaks Russian and Bulgarian for someone whose phone speaks Bulgarian. A script
 * none of them uses gets the language that uses it most.
 */
fun languagesOf(names: Collection<String>, systemLocales: List<Locale>): List<Locale> {
    val systemScripts = systemLocales.map { it to scriptsOf(ULocale.forLocale(it)) }
    return names
        .mapNotNull(::firstScript)
        .groupingBy { it }
        .eachCount()
        .entries
        .sortedByDescending { it.value }
        .flatMap { (script) ->
            systemScripts
                .filter { (_, scripts) -> script in scripts }
                .map { (locale) -> Locale.forLanguageTag(locale.indexTag()) }
                .ifEmpty { listOfNotNull(likelyLanguageOf(script)) }
        }.distinct()
}

/**
 * The one with Latin letters, English unless the phone speaks another. Most apps are named in them,
 * and other scripts are easier to put under them than the other way around: "Погода" is clearly P,
 * while "Chrome" in Russian is anyone's guess. Without a single name in them their alphabet would only
 * be in the way.
 */
fun defaultLanguage(languages: List<Locale>): Locale =
    languages.firstOrNull { UScript.LATIN in scriptsOf(ULocale.forLocale(it)) }
        ?: languages.firstOrNull()
        ?: Locale.ENGLISH

/** The system language if apps are named in it, otherwise the one most of them are named in. */
fun phoneLanguage(languages: List<Locale>, systemLocales: List<Locale>): Locale =
    systemLocales.map { Locale.forLanguageTag(it.indexTag()) }.firstOrNull { it in languages }
        ?: languages.firstOrNull()
        ?: Locale.ENGLISH

/** The script [name] starts in, or null if it has no letters. */
fun firstScript(name: String): Int? = name
    .codePoints()
    .filter(Character::isLetter)
    .findFirst()
    .takeIf { it.isPresent }
    ?.let { UScript.getScript(it.asInt) }
    ?.takeIf { it > UScript.INHERITED }

internal fun scriptsOf(locale: ULocale): Set<Int> = UScript.getCode(locale)?.toSet().orEmpty()

private fun likelyLanguageOf(script: Int): Locale? {
    val undetermined = ULocale("und_${UScript.getShortName(script)}")
    val language = ULocale.addLikelySubtags(undetermined).language
    return language.takeIf { it.isNotEmpty() && it != "und" }?.let(Locale::forLanguageTag)
}

/** Regions share an alphabet, scripts don't: sr-Latn differs from sr. */
private fun Locale.indexTag(): String = if (script.isEmpty()) language else "$language-$script"
