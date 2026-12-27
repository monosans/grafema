package io.github.monosans.grafema.letters

import android.icu.lang.UScript
import android.icu.text.AlphabeticIndex
import android.icu.text.Collator
import android.icu.util.ULocale
import java.util.Locale

/** Holds names that start with a digit or have no letters at all. */
const val OTHER = "#"

/**
 * The alphabet of one language, able to place a name written in any script under one of its letters.
 *
 * With Russian, "Podcasts" and "Погода" both go under П. With English, both go under P.
 */
class LetterIndex(val locale: Locale) {
    /** Tells the alphabet from others. */
    val language: String = locale.toLanguageTag()

    // Older versions of Android give the old codes of Hebrew and Indonesian, their tags the new ones.
    private val icuLocale = ULocale.forLanguageTag(language).forIndex()
    private val index = AlphabeticIndex<Unit>(icuLocale).buildImmutableIndex()

    /** Every letter a name can be placed under, in alphabetical order, [OTHER] last. */
    val letters: List<String> =
        (0 until index.bucketCount)
            .map(index::getBucket)
            .filter { it.labelType == AlphabeticIndex.Bucket.LabelType.NORMAL }
            .map { it.label }
            .distinct() + OTHER

    private val script = UScript.getScript(letters.first().codePointAt(0))

    private val scripts: Set<Int> =
        letters.dropLast(1).mapTo(mutableSetOf()) { UScript.getScript(it.codePointAt(0)) } +
            scriptsOf(icuLocale)

    /** Letters by the way they sound in Latin: "l" and "zh" for Л and Ж. */
    private val lettersBySound: Map<String, String> by lazy {
        buildMap {
            for ((letter, sounds) in FOREIGN_SOUNDS[icuLocale.language].orEmpty()) {
                if (letter in letters) sounds.split(' ').associateWithTo(this) { letter }
            }
            for (letter in letters.dropLast(1)) {
                putIfAbsent(soundOf(letter), letter)
            }
            // Syllabic letters stand for every syllable of their consonant: か takes "ko" too.
            for ((sound, letter) in entries.map { it.key to it.value }) {
                sound.trimEnd(*VOWELS).takeIf(String::isNotEmpty)?.let { putIfAbsent(it, letter) }
            }
        }
    }

    /** [SPELLINGS] and before them those that only this alphabet hears. */
    private val spellings by lazy {
        buildList {
            if (script == UScript.CYRILLIC || script == UScript.GREEK) add(CHI)
            if (script == UScript.CYRILLIC) add(X)
            if ("ye" in lettersBySound) add(EURO)
            addAll(SPELLINGS)
        }
    }

    private val collator = Collator.getInstance(icuLocale).freeze()

    /** Doesn't tell a letter from the same one with an accent, unless they are two letters here. */
    private val letterCollator =
        Collator.getInstance(icuLocale).apply { strength = Collator.PRIMARY }.freeze()

    /**
     * Orders [items] by name the way this language does. Names in other scripts go by their sound:
     * in Russian "Garden" stands between "Галерея" and "Графема".
     */
    fun <T> sort(items: List<T>, nameOf: (T) -> String): List<T> = items
        .map { it to collator.getCollationKey(spell(nameOf(it))) }
        .sortedWith(compareBy({ it.second }, { nameOf(it.first) }))
        .map { it.first }

    /** [name] in the letters of this alphabet. */
    private fun spell(name: String): String {
        if (script !in FULL_ALPHABETS) return name
        return WORD.replace(name) {
            val word = it.value
            if (UScript.getScript(word.codePointAt(0)) == script) return@replace word
            val romanized = Romanizer.romanize(word)
            if (script == UScript.LATIN) romanized else spellBySound(romanized)
        }
    }

    private fun spellBySound(word: String): String = buildString {
        var rest = word.filter { it in 'a'..'z' }
        // The rest of a spelling that has just been resolved can look like the same one again: where
        // no letter stands for "yu", "uni" is й and once more "uni".
        var isResolved = false
        while (rest.isNotEmpty()) {
            // Two sounds are written with other letters inside a word than at its start.
            val sound =
                when {
                    isEmpty() -> rest
                    rest == "y" -> "i"
                    rest[0] == 'e' && "Э" in letters -> "y$rest"
                    else -> rest
                }
            val (letter, tail) = letterBySound(sound, isResolved) ?: ("" to rest.drop(1))
            append(letter)
            isResolved = tail.length >= rest.length
            rest = tail
        }
    }

    /** The letters of [name], those of all its words with [everyWord]. See [wordsOf]. */
    fun lettersOf(name: String, everyWord: Boolean): Set<String> =
        wordsOf(name, everyWord).mapTo(mutableSetOf(), ::letterOf)

    /** The letter of this alphabet that [word] starts with, or the closest one to how it sounds. */
    fun letterOf(word: String): String {
        if (word.isEmpty()) return OTHER
        val codePoint = word.codePointAt(0)
        if (!Character.isLetter(codePoint)) return OTHER
        val script = UScript.getScript(codePoint)
        if (script in scripts) {
            val letter = nativeLetterOf(word)
            // Russian names are common on Ukrainian phones, where the alphabet has no Э or Ы.
            val isForeign =
                script == UScript.CYRILLIC &&
                    letterCollator.compare(letter, String(Character.toChars(codePoint))) != 0
            if (!isForeign) return letter
            return letterBySound(Romanizer.romanize(word))?.first ?: letter
        }
        val romanized = Romanizer.romanize(word).dropWhile { it !in 'a'..'z' }
        if (romanized.isEmpty()) return OTHER
        if (UScript.LATIN in scripts) return nativeLetterOf(romanized)
        return letterBySound(romanized)?.first ?: OTHER
    }

    private fun nativeLetterOf(word: String): String {
        val bucket = index.getBucket(index.getBucketIndex(word))
        return if (bucket.labelType == AlphabeticIndex.Bucket.LabelType.NORMAL) {
            bucket.label
        } else {
            OTHER
        }
    }

    /**
     * The letter for the first sound of a romanized [word], and the rest of the word.
     *
     * @param isResolved Whether it is written the way it sounds, so that [spellings] don't apply.
     */
    private fun letterBySound(word: String, isResolved: Boolean = false): Pair<String, String>? {
        val sound =
            if (isResolved) {
                word
            } else {
                spellings.fold(word) { text, (spelling, sound) -> spelling.replace(text, sound) }
            }
        return lettersBySound.longestPrefixOf(sound)
            ?: SIMILAR_SOUNDS[sound.firstOrNull()]
                .orEmpty()
                .firstNotNullOfOrNull {
                    lettersBySound.longestPrefixOf(it + sound.drop(1), it.length)
                }
    }

    private fun soundOf(letter: String): String = when (letter) {
        // Е sounds like "ye" at the start of a word, which leaves "e" to Э.
        "Е" if "Э" in letters -> "ye"

        "Ξ" -> "ks"

        else -> Romanizer.romanize(letter)
    }

    private companion object {
        val VOWELS = charArrayOf('a', 'e', 'i', 'o', 'u')
        val WORD = Regex("""[\p{L}\p{M}]+""")

        /** Scripts that write every vowel, so a name can be spelled in them sound by sound. */
        val FULL_ALPHABETS =
            setOf(
                UScript.ARMENIAN,
                UScript.CYRILLIC,
                UScript.GEORGIAN,
                UScript.GREEK,
                UScript.LATIN
            )

        /**
         * Letters by language with the sounds of foreign names they are used for, where that isn't
         * the first letter romanized this way.
         */
        val FOREIGN_SOUNDS =
            mapOf(
                "ar" to mapOf("ا" to "e i o u", "ت" to "ch", "ج" to "g", "ه" to "h", "ف" to "v"),
                "el" to mapOf("Χ" to "h", "Φ" to "f", "Τ" to "ch j", "Ο" to "u"),
                "fa" to mapOf("ا" to "e i o u", "ه" to "h"),
                "he" to mapOf("א" to "e i o u", "ג" to "j", "צ" to "ch", "ק" to "k"),
                "hi" to
                    mapOf(
                        "च" to "ch",
                        "ज" to "z",
                        "न" to "n",
                        "र" to "r",
                        "श" to "sh",
                        "स" to "s"
                    ),
                "hy" to
                    mapOf(
                        "Է" to "e", "Ժ" to "zh", "Խ" to "kh", "Շ" to "sh", "Ո" to "u",
                        "Չ" to "ch", "Ջ" to "j", "Ս" to "s", "Վ" to "w", "Ց" to "ts", "Օ" to "o"
                    ),
                "ja" to
                    mapOf(
                        "あ" to "e i o u",
                        "か" to "g",
                        "さ" to "j sh z",
                        "た" to "ch d",
                        "は" to "b f p v",
                        "ら" to "l"
                    ),
                "ka" to mapOf("ი" to "y", "კ" to "k", "პ" to "p", "ტ" to "t", "ფ" to "f ph"),
                "ko" to mapOf("ㅂ" to "v", "ㅇ" to "e i o u w y", "ㅈ" to "z"),
                "th" to
                    mapOf(
                        "ก" to "g", "ค" to "k", "จ" to "j", "ช" to "ch sh", "ด" to "d",
                        "ท" to "t", "น" to "n", "พ" to "p", "ฟ" to "f", "ย" to "y", "ว" to "v w",
                        "ซ" to "z", "ส" to "s", "อ" to "e i o u", "ฮ" to "h"
                    ),
                "uk" to mapOf("І" to "i")
            )

        /** Хром, but not what came through English: Christie's and Chrysler begin with К. */
        val CHI = Regex("^ch(?=l|r[^iy]|aos|emi|arac|or[du])") to "h"

        /** Иксбокс. */
        val X = Regex("^x(?![aeiouy])") to "iks"

        /** Евро, where Е and Є sound like "ye". */
        val EURO = Regex("^euro") to "yevro"

        /** Spellings at the start of a word that don't sound the way they are written. */
        val SPELLINGS =
            listOf(
                Regex("^chef") to "shef",
                Regex("^ch(?=[lr]|aos|emi|arac|or[du])") to "k",
                Regex("^c(?=[eiy])") to "s",
                Regex("^c(?!h)") to "k",
                Regex("^ph") to "f",
                Regex("^wh") to "w",
                Regex("^wr") to "r",
                Regex("^kn") to "n",
                Regex("^x") to "ks",
                // On its own, as in Y.Cloud, this is how Я is written in Latin.
                Regex("^y(?![a-z])") to "ya",
                Regex("^you") to "yu",
                // Unity and Union, but not Uninstaller.
                Regex("^uni(?!n)") to "yuni",
                // Ї, where it isn't a letter of its own.
                Regex("^yi") to "i"
            )

        /** What to try, in order, when an alphabet has no letter for a sound. */
        val SIMILAR_SOUNDS =
            mapOf(
                'a' to listOf("e", "o"),
                'b' to listOf("p", "v", "h"),
                'c' to listOf("ch", "ts", "s", "k"),
                'd' to listOf("t"),
                'e' to listOf("i", "a"),
                'f' to listOf("ph", "p", "h", "v"),
                'g' to listOf("k", "j"),
                'h' to listOf("kh", "x", "ch", "g"),
                'i' to listOf("y", "e", "a"),
                'j' to listOf("dzh", "dz", "d", "zh", "z", "y"),
                'k' to listOf("g", "q", "c"),
                'l' to listOf("r"),
                'm' to listOf("n"),
                'n' to listOf("m"),
                'o' to listOf("u", "a"),
                'p' to listOf("b", "f", "h"),
                'q' to listOf("k"),
                'r' to listOf("l"),
                's' to listOf("sh", "z"),
                't' to listOf("d"),
                'u' to listOf("w", "o", "y", "a"),
                'v' to listOf("w", "b", "f", "h", "u"),
                'w' to listOf("v", "u", "o"),
                'y' to listOf("j", "i", "a"),
                'z' to listOf("dz", "s", "j")
            )

        fun Map<String, String>.longestPrefixOf(
            word: String,
            atLeast: Int = 1
        ): Pair<String, String>? =
            (minOf(word.length, 4) downTo atLeast).firstNotNullOfOrNull { length ->
                get(word.take(length))?.let { it to word.drop(length) }
            }

        /** Chinese is indexed by pinyin everywhere: stroke counts can't hold names in Latin. */
        fun ULocale.forIndex(): ULocale =
            if (language == "zh") setKeywordValue("collation", "pinyin") else this
    }
}

/**
 * What decides the letters of [name]: its first word and, with [everyWord], the other words that
 * start with a capital. Scripts without capitals count as capital, and a capital inside a word starts
 * a new one, as in OpenVPN.
 *
 * A name that starts with a digit is there as a whole, for [OTHER], and from its first letter as
 * well, since people look for 2GIS under G.
 */
fun wordsOf(name: String, everyWord: Boolean): List<String> {
    val start = name.indexOfFirst(Char::isLetterOrDigit)
    val firstLetter = name.indexOfFirst(Char::isLetter)
    if (start < 0) return listOf(name)
    return buildList {
        if (name[start].isDigit()) add(name.substring(start))
        if (firstLetter >= 0) add(name.substring(firstLetter))
        if (everyWord) {
            name.substring(start).replace(HEBREW_MARK, "").split(WORD_BREAK).mapNotNullTo(this) {
                it.dropWhile { char -> !char.isLetter() }.takeIf { word ->
                    word.isNotEmpty() && word[0].isCapital()
                }
            }
        }
    }
}

private val WORD_BREAK = Regex("""[\s\p{Pd}\p{Ps}\p{Pe}\p{Po}\p{Sm}|_]+|(?<=\p{Ll})(?=\p{Lu})""")

/** They stand inside words, as in צ'אט and מד"א. */
private val HEBREW_MARK = Regex("""(?<=\p{InHebrew})['"\u05F3\u05F4](?=\p{InHebrew})""")

/** Georgian letters count as lowercase, but no words are capitalized with others. */
private fun Char.isCapital(): Boolean = !isLowerCase() || titlecaseChar() == this
