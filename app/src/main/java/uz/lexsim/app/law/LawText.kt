package uz.lexsim.app.law

/**
 * Приводит текст к основам слов. То же самое делает tools/import/textnorm.py, когда строит индекс,
 * поэтому менять их можно только вместе. Общие примеры: tests/eval/norm_vectors.json.
 */
object LawText {
    private const val STEM = 5
    private const val SUPERSCRIPT = "\u2070\u00b9\u00b2\u00b3\u2074\u2075\u2076\u2077\u2078\u2079"
    private const val APOSTROPHES = "'\u2018\u2019\u02bb\u02bc`\u00b4\u2032"

    // Буквы а-я, ё, ў, қ, ғ, ҳ записаны кодами, чтобы в коде не было русского текста.
    private const val CYRILLIC_START = '\u0430'
    private const val YE = '\u0435'
    private val basic = listOf(
        "a", "b", "v", "g", "d", "e", "j", "z", "i", "y", "k", "l", "m", "n", "o", "p", "r", "s", "t", "u", "f",
        "x", "s", "ch", "sh", "sh", "", "i", "", "e", "yu", "ya",
    )
    private val extra = mapOf('\u0451' to "yo", '\u045e' to "o", '\u049b' to "q", '\u0493' to "g", '\u04b3' to "h")
    private const val VOWELS = "aeiou\u0430\u0435\u0451\u0438\u043e\u0443\u045e\u044d\u044e\u044f"

    private val stop = (
        "va bilan uchun qanday kerak qaysi nima haqida boyicha menga ayting mumkin bu yoki ham deb qilib " +
            "bir men siz ozbekiston respublikasi respublikasining togrisida togrisidagi modda moddasi ushbu kodeks " +
            "qonun agar esa emas bolsa boladi bolgan qilish lozim shart hamda shuningdek boshqa"
        ).split(" ").toSet()

    fun isCyrillic(text: String): Boolean = text.any { it in '\u0400'..'\u04ff' }

    /** Русский вопрос. Узбекский на кириллице узнаётся по своим буквам. */
    fun isRussian(text: String): Boolean =
        isCyrillic(text) && text.lowercase().none { it in "\u045e\u049b\u0493\u04b3" }

    fun norm(text: String): String {
        val out = StringBuilder(text.length + 8)
        var previous = ' '
        for (char in text.lowercase()) {
            if (char in APOSTROPHES) continue
            val digit = SUPERSCRIPT.indexOf(char)
            when {
                digit >= 0 -> {
                    if (previous.isDigit()) out.append('s')
                    out.append(digit)
                }
                char == YE -> out.append(if (!previous.isLetter() || previous in VOWELS) "ye" else "e")
                char in extra -> out.append(extra[char])
                char - CYRILLIC_START in basic.indices -> out.append(basic[char - CYRILLIC_START])
                char in 'a'..'z' || char in '0'..'9' -> out.append(char)
                else -> if (out.isNotEmpty() && out.last() != ' ') out.append(' ')
            }
            previous = char
        }
        return out.toString().trim()
    }

    fun stems(text: String): List<String> =
        norm(text).split(' ').filter { it.length > 1 && it !in stop }.map { it.take(STEM) }
}
