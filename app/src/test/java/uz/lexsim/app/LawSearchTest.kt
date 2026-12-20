package uz.lexsim.app

import java.io.File
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import uz.lexsim.app.ai.LawAssistant
import uz.lexsim.app.law.LawBase
import uz.lexsim.app.law.LawText

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class LawSearchTest {
    private val base by lazy { LawBase.open(RuntimeEnvironment.getApplication()) }

    /** Индекс построен на Python, поэтому основы слов в Kotlin должны совпадать буква в букву. */
    @Test
    fun stemsMatchTheIndexBuilder() {
        val samples = JSONArray(File("../tests/eval/norm_vectors.json").readText())
        for (index in 0 until samples.length()) {
            val sample = samples.getJSONObject(index)
            val text = sample.getString("text")
            assertEquals(sample.getString("norm"), LawText.norm(text))
            assertEquals(text, List(sample.getJSONArray("stems").length()) { sample.getJSONArray("stems").getString(it) }, LawText.stems(text))
        }
    }

    @Test
    fun articleNumberWithActOpensTheArticle() {
        assertEquals("lex:-6257288:m161", base.search("Mehnat kodeksi 161-modda").single().article.uid)
        assertEquals("lex:-104720:m99", base.search("статья 99 семейного кодекса").single().article.uid)
        assertEquals("lex:-111189:m26^1", base.search("26¹-modda Fuqarolik kodeksi").first().article.uid)
    }

    @Test
    fun amendmentNotesAndLawsAreRemoved() {
        assertTrue(base.acts.none { it.lex in setOf("-8263187", "-7380871", "-1369505") })
        assertTrue(base.acts.none { "Узбекистан" in it.number })
        assertEquals("O‘RQ-798", base.act("-6257288")!!.approvedBy)
        val notes = base.acts.flatMap(base::articlesOf).filter { "sonli Qonuni tahririda" in it.body }
        assertEquals(emptyList<String>(), notes.map { it.uid })
    }

    /** Поиск без нейросети: верная статья среди шести первых. Отчёт лежит в build/eval. */
    @Test
    fun localSearchFindsTheRightArticles() {
        val rows = (evalQuestions() + evalQuestions("holdout.csv")).map { question ->
            val found = base.search(question.text).map { it.article.uid }
            question to found.indexOfFirst { it in question.expected }
        }
        val report = rows.joinToString("\n") { (q, place) -> "${q.id};${if (place < 0) "MISS" else (place + 1).toString()};${q.text}" }
        File("build/eval").mkdirs()
        File("build/eval/local-search.csv").writeText(report)
        val top6 = rows.count { it.second >= 0 }
        assertTrue(report, top6 >= rows.size * 0.85)
    }

    @Test
    fun articleNumbersAreRemovedFromTheAnswerText() {
        assertEquals(
            "Oshirish qonuniy emas. Ijara haqini tomonlar belgilaydi.",
            LawAssistant.withoutReferences("Oshirish qonuniy emas. Uy‑joy kodeksining 611-moddasiga ko‘ra ijara haqini tomonlar belgilaydi."),
        )
        assertEquals("Ijara haqi oshmaydi.", LawAssistant.withoutReferences("611-modda bo‘yicha ijara haqi oshmaydi."))
        assertEquals("Суд взыщет одну треть.", LawAssistant.withoutReferences("Согласно статье 99 Семейного кодекса, суд взыщет одну треть."))
        assertEquals("Размер — 26,5 % от минимума.", LawAssistant.withoutReferences("Размер — 26,5 % от минимума."))
    }
}

class EvalQuestion(val id: String, val topic: String, val language: String, val text: String, val expected: List<String>)

fun evalQuestions(file: String = "questions.csv"): List<EvalQuestion> = File("../tests/eval/$file").readLines().drop(1).filter(String::isNotBlank).map {
    val (id, topic, language, text, expected) = it.split(';')
    EvalQuestion(id, topic, language, text, expected.split('|'))
}
