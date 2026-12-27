package io.github.monosans.grafema.letters

import android.icu.text.Transliterator

/** Writes text of any script in plain lowercase Latin letters, close to how it sounds. */
object Romanizer {
    // ICU follows the scholarly romanizations, where я is "â" and х is "x" or "kh". People look
    // for Яндекс under Y and for Хабр under H, so these letters are spelled out first.
    private val spelling =
        mapOf(
            'ж' to "zh", 'й' to "y", 'х' to "h", 'ц' to "ts", 'ч' to "ch", 'ш' to "sh",
            'щ' to "shch", 'ъ' to "", 'ь' to "", 'э' to "e", 'ю' to "yu", 'я' to "ya",
            'ё' to "yo", 'є' to "ye", 'ї' to "yi", 'ў' to "w", 'ђ' to "dj", 'ћ' to "c",
            'џ' to "dz", 'љ' to "lj", 'њ' to "nj",
            // These carry a vowel. ICU drops them or writes a consonant.
            'א' to "a", 'ע' to "a", 'ع' to "a", 'ㅇ' to "a", 'อ' to "a"
        )

    private val toLatin by lazy { Transliterator.getInstance("Any-Latin; Latin-ASCII; Lower") }

    fun romanize(text: String): String {
        val lowercase = text.lowercase()
        if (lowercase.all { it < '\u0080' }) return lowercase
        val spelled = buildString { lowercase.forEach { append(spelling[it] ?: it) } }
        // A transliterator keeps state while it works.
        return synchronized(this) { toLatin.transliterate(spelled) }
    }
}
