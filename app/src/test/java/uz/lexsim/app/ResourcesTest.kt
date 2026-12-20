package uz.lexsim.app

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ResourcesTest {
    private val cyrillic = Regex("[\\u0400-\\u04FF]")
    private val placeholder = Regex("%\\d+\\$[sd]")

    private fun strings(folder: String): Map<String, String> {
        val nodes = DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(File("src/main/res/$folder/strings.xml"))
            .getElementsByTagName("string")
        return (0 until nodes.length).associate { index ->
            val node = nodes.item(index)
            node.attributes.getNamedItem("name").nodeValue to node.textContent
        }
    }

    @Test
    fun bothLanguagesHaveTheSameStringsAndParameters() {
        val russian = strings("values")
        val uzbek = strings("values-uz")
        assertEquals(russian.keys, uzbek.keys)
        russian.forEach { (key, text) ->
            fun parameters(value: String) = placeholder.findAll(value).map { it.value }.toSet()
            assertEquals(key, parameters(text), parameters(uzbek.getValue(key)))
        }
    }

    @Test
    fun uzbekIsWrittenInLatin() {
        val wrong = strings("values-uz").filter { (key, text) -> key != "language_ru" && cyrillic.containsMatchIn(text) }
        assertEquals(emptyMap<String, String>(), wrong)
    }

    /** На записи нет разрешения автора: они лежат только в `src/debug`. */
    @Test
    fun recordedPhrasesStayOutOfRelease() {
        val recordings = File("src/main").walk().filter { it.extension in setOf("mp3", "levels") }.toList()
        assertEquals(emptyList<File>(), recordings)
    }

    @Test
    fun codeHasNoHardcodedRussianText() {
        val comment = Regex("/\\*.*?\\*/|//[^\\n]*", RegexOption.DOT_MATCHES_ALL)
        val wrong = File("src/main/java").walk()
            .filter { it.extension == "kt" && cyrillic.containsMatchIn(it.readText().replace(comment, "")) }
            .map { it.name }
            .toList()
        assertTrue(wrong.toString(), wrong.isEmpty())
    }
}
