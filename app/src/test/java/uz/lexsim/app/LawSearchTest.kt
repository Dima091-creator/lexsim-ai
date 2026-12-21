package uz.lexsim.app

import java.io.File
import org.json.JSONArray
import org.json.JSONObject
import uz.lexsim.app.ai.AiGateway
import uz.lexsim.app.ai.ChatRequest
import uz.lexsim.voicecore.VoiceLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import uz.lexsim.app.ai.LawAssistant
import uz.lexsim.app.ai.AnswerKind
import uz.lexsim.app.chat.AnswerText
import uz.lexsim.app.law.LawBase
import uz.lexsim.app.law.LawText

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class LawSearchTest {
    private val base by lazy { LawBase.open(RuntimeEnvironment.getApplication()) }

    private fun assistantWith(reply: (ChatRequest) -> JSONObject) = LawAssistant(base, object : AiGateway {
        override val available = true
        override fun transcribe(pcm: ShortArray, language: VoiceLanguage): String = error("Unexpected audio")
        override fun chat(request: ChatRequest) = reply(request)
    })

    @Test
    fun studentRightsWorkWithoutAnyServerCalls() {
        val assistant = assistantWith { error("Unexpected network request") }
        val uid = "lex:-5013007:m47"
        val questions = listOf(
            "men studentman meni qanday huquqlarim bor",
            "men studentman va menda qanday huquqlarim bor",
            "Men talabaman. Mening qanday huquqlarim bor?",
            "Talabalarning huquqlari",
            "Я студент, какие у меня права?",
            "Права студентов",
        )
        for (question in questions) {
            val result = assistant.answer(question)
            assertEquals(question, AnswerKind.LOCAL, result.kind)
            assertEquals(listOf(uid), result.sources)
            assertTrue(result.right.contains(if (result.russian) "студент" else "Talaba"))
            assertEquals(question, uid, base.search(question).first().article.uid)
        }
        assertTrue(base.article(uid)!!.body.contains("sifatli taʼlim"))
        assertTrue(base.article(uid)!!.url.endsWith("#-5013934"))
    }

    @Test
    fun juryQuestionsStillHaveSourceAndExplanationWhenServiceIsLimited() {
        val assistant = assistantWith { throw uz.lexsim.app.ai.AiRefused(429) }
        val cases = mapOf(
            "Я беременна, могут ли меня уволить?" to "lex:-6257288:m408",
            "Uy egasi ijara haqini birdan ikki baravar oshirdi, haqqi bormi?" to "lex:-180552:m611",
            "Сколько алиментов платят на двоих детей?" to "lex:-104720:m99",
        )
        for ((question, uid) in cases) {
            val answer = assistant.answer(question)
            assertEquals(question, AnswerKind.LOCAL, answer.kind)
            assertEquals(listOf(uid), answer.sources)
            assertTrue(answer.right.isNotBlank())
            assertTrue(AnswerText(RuntimeEnvironment.getApplication(), answer, base).forListening().contains(answer.right))
        }
    }

    @Test
    fun specificStudentDisputeDoesNotGetGenericSummary() {
        val assistant = assistantWith { JSONObject().put("found", false).put("advice", "Qaysi ish joyida?") }
        assertEquals(AnswerKind.ADVICE, assistant.answer("Men studentman ishda qanday huquqlarim bor?").kind)
    }

    @Test
    fun quotaMessageIsDifferentFromConnectionFailureWithOrWithoutLocalMatches() {
        val assistant = assistantWith { throw uz.lexsim.app.ai.AiRefused(429) }
        val question = "статья 99 семейного кодекса"
        val answer = assistant.answer(question)
        assertEquals(AnswerKind.RATE_LIMITED, answer.kind)
        assertTrue(answer.sources.isNotEmpty())
        assertTrue(AnswerText(RuntimeEnvironment.getApplication(), answer, base).forListening().contains("ограничил"))
        val empty = LawAssistant.Search(emptyList(), "")
        assertEquals(AnswerKind.RATE_LIMITED, assistant.answer(question, null, empty).kind)
        val unavailable = assistantWith { throw java.io.IOException() }.answer(question, null, empty)
        assertEquals(AnswerKind.UNAVAILABLE, unavailable.kind)
    }

    @Test
    fun noArticlesProducesSpokenAndSharedAdviceInUzbek() {
        val tip = "Shartnomani birga ko‘rib chiqishingiz mumkin."
        val answer = assistantWith {
            assertTrue(it.user.contains("Oldingi savol"))
            JSONObject().put("advice", tip)
        }.answer("Nima qilsam bo‘ladi?", "Oldingi savol", LawAssistant.Search(emptyList(), ""))
        assertEquals(AnswerKind.ADVICE, answer.kind)
        val text = AnswerText(RuntimeEnvironment.getApplication(), answer, base)
        assertTrue(text.forListening().startsWith("Qonunlar bazasidan"))
        assertTrue(text.forListening().endsWith(tip))
        assertTrue(text.forSharing("Savol").contains(text.adviceNotice()))
    }

    @Test
    fun rejectedArticlesCannotAppearAsSourcesForAdvice() {
        val question = "статья 99 семейного кодекса"
        val tip = "Можно было бы обсудить расходы вместе."
        val answer = assistantWith {
            JSONObject().put("found", false).put("right", "Обязаны").put("advice", tip)
                .put("sources", JSONArray().put("lex:-104720:m99"))
        }.answer(question)
        assertEquals(AnswerKind.ADVICE, answer.kind)
        assertEquals(tip, answer.right)
        assertTrue(answer.sources.isEmpty() && answer.steps.isEmpty() && answer.where.isEmpty())
        val text = AnswerText(RuntimeEnvironment.getApplication(), answer, base)
        assertTrue(text.forListening().startsWith("Я не нашла"))
        assertTrue(text.forSharing(question).contains(text.adviceNotice()))
    }

    @Test
    fun unsupportedDeadlinesAndInvalidSourcesAreRejected() {
        val answer = assistantWith {
            if (it.schema.getJSONObject("properties").has("found")) {
                JSONObject().put("found", true).put("right", "Ответ").put("sources", JSONArray().put("fake"))
            } else JSONObject().put("advice", "Подайте заявление за 3 дня.")
        }.answer("статья 99 семейного кодекса")
        assertEquals(AnswerKind.NOT_FOUND, answer.kind)
    }

    @Test
    fun confirmedAnswerKeepsOnlySourceBasedText() {
        val answer = assistantWith {
            JSONObject().put("found", true).put("right", "Ответ").put("advice", "Совет")
                .put("sources", JSONArray().put("lex:-104720:m99"))
        }.answer("статья 99 семейного кодекса")
        assertEquals(AnswerKind.ANSWER, answer.kind)
        assertEquals("Ответ", answer.right)
        assertEquals(listOf("lex:-104720:m99"), answer.sources)
    }

    @Test
    fun strongMatchSkipsRewriteButFollowUpKeepsContext() {
        val calls = mutableListOf<Boolean>()
        val assistant = LawAssistant(base, object : AiGateway {
            override val available = true
            override fun transcribe(pcm: ShortArray, language: VoiceLanguage): String = error("Unexpected audio")
            override fun chat(request: ChatRequest): JSONObject {
                calls += request.light
                return JSONObject()
            }
        })
        val question = "статья 99 семейного кодекса"
        assistant.answer(question)
        assertEquals(listOf(false), calls)
        calls.clear()
        assistant.answer(question, previous = "Как рассчитываются алименты?")
        assertEquals(listOf(true, false), calls)
    }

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
        // Статья, которая сама вносит поправки в другие законы, цитирует такие слова в своём тексте: это не пометка.
        val notes = base.acts.flatMap(base::articlesOf).filter { "sonli Qonuni tahririda" in it.body && "oʻzgartish" !in it.heading }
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
