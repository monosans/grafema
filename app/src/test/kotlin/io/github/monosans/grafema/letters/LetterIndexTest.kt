package io.github.monosans.grafema.letters

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [Config.OLDEST_SDK, Config.NEWEST_SDK])
class LetterIndexTest {
    private val russian = LetterIndex(Locale.forLanguageTag("ru"))
    private val english = LetterIndex(Locale.ENGLISH)

    @Test
    fun `names in different scripts share a letter`() {
        for (name in listOf("Lucky App", "Луковый рыцарь")) {
            assertEquals(setOf("Л"), russian.lettersOf(name, everyWord = false))
            assertEquals(setOf("L"), english.lettersOf(name, everyWord = false))
        }
    }

    @Test
    fun `Latin names go under the Russian letter they sound like`() {
        val expected =
            mapOf(
                "Avito" to "А", "Booking" to "Б", "Camera" to "К", "Chat" to "Ч", "Chrome" to "Х",
                "Cinema" to "С", "Discord" to "Д", "Excel" to "Э", "Firefox" to "Ф", "Gmail" to "Г",
                "Habr" to "Х", "Instagram" to "И", "Java" to "Д", "KFC" to "К", "Maps" to "М",
                "Netflix" to "Н", "Ozon" to "О", "Photos" to "Ф", "Quora" to "К", "Reddit" to "Р",
                "Shazam" to "Ш", "Telegram" to "Т", "Uber" to "У", "VK" to "В", "WhatsApp" to "В",
                "Xiaomi" to "К", "Yandex" to "Я", "YouTube" to "Ю", "Zoom" to "З"
            )
        assertEquals(expected, expected.mapValues { russian.letterOf(it.key) })
    }

    @Test
    fun `Russian names go under the English letter they sound like`() {
        val expected =
            mapOf(
                "Авито" to "A", "Вконтакте" to "V", "Ёлка" to "Y", "Еда" to "E", "Жук" to "Z",
                "Йога" to "Y", "Хабр" to "H", "Царь" to "T", "Часы" to "C", "Шум" to "S",
                "Электричка" to "E", "Юла" to "Y", "Яндекс" to "Y"
            )
        assertEquals(expected, expected.mapValues { english.letterOf(it.key) })
    }

    @Test
    fun `names are spelled to the end in every alphabet`() {
        val names = listOf("Unity", "Community", "Excel", "Yyy", "Europe", "Xx", "Ünicode")
        for (language in listOf("be", "bg", "el", "hy", "ka", "kk", "mk", "ru", "sr", "uk")) {
            val sorted = LetterIndex(Locale.forLanguageTag(language)).sort(names) { it }
            assertEquals(language, names.toSet(), sorted.toSet())
        }
        val serbian = LetterIndex(Locale.forLanguageTag("sr"))
        assertEquals("Ј", serbian.letterOf("Unity"))
        val between = listOf("Јован", "Unity", "Кула")
        assertEquals(between, serbian.sort(between.reversed()) { it })
    }

    @Test
    fun `Latin names go where each language writes them`() {
        val names = listOf("Instagram", "Telegram", "Netflix", "WhatsApp", "Zoom", "Home")
        val expected =
            mapOf(
                "ar" to "اتنوزه", "el" to "ΙΤΝΟΖΧ", "fa" to "اتنوزه", "he" to "אטנוזה",
                "hi" to "इटनवजह", "ja" to "あたなわさは", "ka" to "იტნვზჰ", "ko" to "ㅇㅌㄴㅇㅈㅎ",
                "sr" to "ИТНВЗХ", "th" to "อทนวซฮ", "uk" to "ІТНВЗХ"
            )
        val actual =
            expected.mapValues { (language, _) ->
                val index = LetterIndex(Locale.forLanguageTag(language))
                names.joinToString("", transform = index::letterOf)
            }
        assertEquals(expected, actual)
    }

    @Test
    fun `names in different scripts stand in one order`() {
        val names =
            listOf(
                "Garden", "Google", "Spotify", "Telegram", "YouTube", "Галерея", "Графема",
                "Сбер", "Спорт", "Теннис", "Торг", "Юла", "Яндекс"
            )
        assertEquals(
            listOf(
                "Галерея", "Garden", "Google", "Графема", "Сбер", "Спорт", "Spotify", "Telegram",
                "Теннис", "Торг", "Юла", "YouTube", "Яндекс"
            ),
            russian.sort(names) { it }
        )
        assertEquals(
            listOf(
                "Галерея", "Garden", "Google", "Графема", "Сбер", "Спорт", "Spotify", "Telegram",
                "Теннис", "Торг", "Яндекс", "YouTube", "Юла"
            ),
            english.sort(names) { it }
        )
        val chinese = LetterIndex(Locale.forLanguageTag("zh-CN"))
        assertEquals(
            listOf("WeChat", "微信", "WhatsApp"),
            chinese.sort(listOf("微信", "WhatsApp", "WeChat")) { it }
        )
    }

    @Test
    fun `a name of any script can be put in order`() {
        val names = listOf("Ъ", "Ь", "y", "x", "Wi-Fi", "2048", "", "★", "الو", "微信", "ß", "ª")
        for (language in listOf("be", "bg", "el", "en", "hy", "ja", "ka", "ru", "sr", "uk")) {
            val index = LetterIndex(Locale.forLanguageTag(language))
            assertEquals(names.toSet(), index.sort(names) { it }.toSet())
            names.forEach(index::letterOf)
        }
    }

    @Test
    fun `letters of a neighbouring alphabet go by their sound`() {
        val ukrainian = LetterIndex(Locale.forLanguageTag("uk"))
        assertEquals("Е", ukrainian.letterOf("Электро"))
        assertEquals("Е", ukrainian.letterOf("Ёлка"))
        assertEquals("Ї", ukrainian.letterOf("Їжа"))
        assertEquals("И", russian.letterOf("Їжа"))
        assertEquals("Е", russian.letterOf("Ёлка"))
        assertEquals("І", LetterIndex(Locale.forLanguageTag("be")).letterOf("Инстаграм"))
        assertEquals("Ј", LetterIndex(Locale.forLanguageTag("sr")).letterOf("Яндекс"))
    }

    @Test
    fun `scripts without capitals have words too`() {
        val hebrew = LetterIndex(Locale.forLanguageTag("he"))
        assertEquals(setOf("צ", "ב"), hebrew.lettersOf("צ'אט בוט", everyWord = true))
        val georgian = LetterIndex(Locale.forLanguageTag("ka"))
        assertEquals(setOf("ჩ", "ბ"), georgian.lettersOf("ჩემი ბანკი", everyWord = true))
    }

    @Test
    fun `every capitalized word adds its letter`() {
        assertEquals(setOf("А"), russian.lettersOf("АЗС Татнефть", everyWord = false))
        assertEquals(setOf("А", "Т"), russian.lettersOf("АЗС Татнефть", everyWord = true))
        assertEquals(setOf("A", "T"), english.lettersOf("АЗС Татнефть", everyWord = true))
        assertEquals(setOf("Я", "Г"), russian.lettersOf("Яндекс Go", everyWord = true))
        assertEquals(setOf("К"), russian.lettersOf("Камера и фото", everyWord = true))
        assertEquals(setOf("П", "М"), russian.lettersOf("Почта (Mail)", everyWord = true))
    }

    @Test
    fun `a capital inside a word starts a new one`() {
        assertEquals(setOf("Я", "Г"), russian.lettersOf("YandexGo", everyWord = true))
        assertEquals(setOf("Я"), russian.lettersOf("YandexGo", everyWord = false))
        assertEquals(setOf("Г", "Б"), russian.lettersOf("ГдеБЕНЗ", everyWord = true))
        assertEquals(setOf("O", "V"), english.lettersOf("OpenVPN", everyWord = true))
        assertEquals(setOf("В"), russian.lettersOf("ВКУСНО", everyWord = true))
    }

    @Test
    fun `a Latin Y on its own stands for the Russian Я`() {
        for (name in listOf("Y.Cloud", "Y.Weather", "Y Cloud")) {
            assertEquals(setOf("Я"), russian.lettersOf(name, everyWord = false))
            assertEquals(setOf("Y"), english.lettersOf(name, everyWord = false))
        }
        assertEquals(setOf("Я", "К"), russian.lettersOf("Y.Cloud", everyWord = true))
        assertEquals("Й", russian.letterOf("Yogurt"))
        assertEquals("Ю", russian.letterOf("YouTube"))
    }

    @Test
    fun `a lowercase name still has its first letter`() {
        assertEquals(setOf("E"), english.lettersOf("ebay", everyWord = true))
        assertEquals(setOf("E", "B"), english.lettersOf("eBay", everyWord = true))
    }

    @Test
    fun `a leading digit gives the number sign and the first letter`() {
        assertEquals(setOf(OTHER, "Г"), russian.lettersOf("2ГИС", everyWord = false))
        assertEquals(setOf(OTHER, "П"), russian.lettersOf("2 Players", everyWord = false))
        assertEquals(setOf(OTHER, "E"), english.lettersOf("7-Eleven", everyWord = false))
        assertEquals(setOf(OTHER), russian.lettersOf("2048", everyWord = true))
        assertEquals(setOf(OTHER), russian.lettersOf("", everyWord = false))
        assertEquals(setOf(OTHER), russian.lettersOf("★", everyWord = false))
        assertEquals(setOf("A"), english.lettersOf("★ App", everyWord = false))
    }

    @Test
    fun `any alphabet takes names in any script`() {
        val languages =
            listOf(
                "ar", "bg", "cs", "de", "el", "en", "fa", "he", "hi", "hu", "hy", "ja", "ka", "kk",
                "ko", "ru", "sr", "th", "tr", "uk", "vi", "zh-CN", "zh-TW"
            )
        val names =
            ('a'..'z').map(Char::toString) +
                listOf(
                    "Привет", "Γειά", "שלום", "אפליקציה", "مرحبا", "عربي", "नमस्ते", "สวัสดี",
                    "გამარჯობა", "Բարև", "안녕", "こんにちは", "カメラ", "微信"
                )
        val unplaced =
            languages.flatMap { language ->
                val index = LetterIndex(Locale.forLanguageTag(language))
                // How a kanji name is read isn't known, so Japanese keeps it under the number sign.
                val placeable = if (language == "ja") names - "微信" else names
                placeable.filter { index.letterOf(it) == OTHER }.map { "$language: $it" }
            }
        assertEquals(emptyList<String>(), unplaced)
    }

    @Test
    fun `languages come from the first letters and the system`() {
        val names = listOf("Lucky App", "Луковый рыцарь", "Почта", "2ГИС", "微信")
        val locales = listOf(Locale.forLanguageTag("ru-RU"))
        val languages = languagesOf(names, locales)
        assertEquals(setOf("ru", "en", "zh"), languages.map(Locale::getLanguage).toSet())
        assertEquals("ru", languages.first().language)
        assertEquals("ru", phoneLanguage(languages, locales).language)
        assertEquals("en", defaultLanguage(languages).language)
        assertEquals(
            "uk",
            languagesOf(listOf("Пошта"), listOf(Locale.forLanguageTag("uk-UA"))).single().language
        )
    }

    @Test
    fun `the default is the Latin alphabet of the phone or the English one`() {
        fun default(names: List<String>, vararg system: String) =
            defaultLanguage(languagesOf(names, system.map(Locale::forLanguageTag))).language
        val names = listOf("Почта", "Погода", "Mail")
        assertEquals("en", default(names, "ru"))
        assertEquals("sv", default(names, "ru", "sv"))
        assertEquals("en", default(listOf("メール", "Mail"), "ja"))
        assertEquals("ru", default(listOf("Почта"), "ru"))
        assertEquals("en", default(emptyList(), "ru"))
    }

    @Test
    fun `a system language no app is named in is not the default`() {
        val languages = languagesOf(listOf("Mail"), listOf(Locale.forLanguageTag("ru")))
        assertEquals(Locale.ENGLISH, languages.single())
        assertEquals(
            Locale.ENGLISH,
            phoneLanguage(languages, listOf(Locale.forLanguageTag("ru")))
        )
    }

    @Test
    fun `foreign names go by what is heard and not by how they are spelled`() {
        for (language in listOf("ru", "uk", "be", "bg", "sr", "kk")) {
            val index = LetterIndex(Locale.forLanguageTag(language))
            assertEquals(language, "Х", index.letterOf("Chrome"))
            assertEquals(language, "К", index.letterOf("Chrysler"))
            assertEquals(language, "Н", index.letterOf("Knox"))
        }
        val names =
            mapOf(
                "Chaos" to "Х", "Character" to "Х", "Charge" to "Ч", "Chef" to "Ш", "Europe" to "Е",
                "Unity" to "Ю", "Uninstaller" to "У", "Write" to "Р", "Xbox" to "И", "Xender" to "К"
            )
        assertEquals(names, names.mapValues { (name) -> russian.letterOf(name) })
        assertEquals("Є", LetterIndex(Locale.forLanguageTag("uk")).letterOf("Euronews"))
        assertEquals("Е", LetterIndex(Locale.forLanguageTag("bg")).letterOf("Euronews"))
        assertEquals("Χ", LetterIndex(Locale.forLanguageTag("el")).letterOf("Chrome"))
        assertEquals("か", LetterIndex(Locale.JAPANESE).letterOf("Chrome"))
    }
}
