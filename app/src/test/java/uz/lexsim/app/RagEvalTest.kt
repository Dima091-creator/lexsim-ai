package uz.lexsim.app

import java.io.File
import java.util.Properties
import org.json.JSONObject
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import uz.lexsim.app.ai.AiGateway
import uz.lexsim.app.ai.ChatRequest
import uz.lexsim.app.ai.GroqGateway
import uz.lexsim.app.ai.LawAssistant
import uz.lexsim.app.law.LawBase

/**
 * Прогон контрольных вопросов через настоящую цепочку с Groq. Тратит лимит ключа, поэтому включается отдельно:
 * `gradlew :app:testDebugUnitTest --tests *RagEval* -Peval`. Отчёт: build/eval/rag.csv и rag.md.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class RagEvalTest {
    @Test
    fun liveDemo() {
        assumeTrue(System.getProperty("eval") == "true")
        assumeTrue(BuildConfig.GROQ_DEMO_CHAT_KEY.isNotBlank())
        val base = LawBase.open(RuntimeEnvironment.getApplication())
        val gateway = GroqGateway(BuildConfig.GROQ_DEMO_CHAT_KEY, { true })
        val reply = LawAssistant(base, gateway).answer("Uy egasi ijara haqini birdan ikki baravar oshirdi, haqqi bormi?")
        check(reply.kind == uz.lexsim.app.ai.AnswerKind.ANSWER && reply.model.isNotBlank()) { reply.kind.name }
        check("lex:-180552:m611" in reply.sources)
    }

    @Test
    fun evaluate() {
        assumeTrue(System.getProperty("eval") == "true")
        val key = Properties().apply { File("../local.properties").inputStream().use(::load) }.getProperty("GROQ_API_KEY")
        val base = LawBase.open(RuntimeEnvironment.getApplication())
        val assistant = LawAssistant(base, Thrifty(GroqGateway(key, { true })))
        val rows = StringBuilder("id;found_place;kind;cited;first_correct;any_correct;model;question\n")
        val texts = StringBuilder()
        var first = 0
        var any = 0
        var retrieved = 0
        val questions = evalQuestions()
        questions.forEach { question ->
            val search = assistant.find(question.text)
            val place = search.articles.indexOfFirst { it.article.uid in question.expected } + 1
            val answer = assistant.answer(question.text, null, search)
            val firstCorrect = answer.sources.firstOrNull() in question.expected
            val anyCorrect = answer.sources.any { it in question.expected }
            if (place > 0) retrieved++
            if (firstCorrect) first++
            if (anyCorrect) any++
            rows.append("${question.id};$place;${answer.kind};${answer.sources.joinToString("|")};$firstCorrect;$anyCorrect;")
                .append("${answer.model};${question.text}\n")
            texts.append("### ${question.id}. ${question.text}\n\n_${search.standard}_\n\n${answer.kind}: ${answer.right}\n\n")
                .append(answer.steps.joinToString("\n") { "- $it" }).append("\n\nWhere: ${answer.where}\n\nSources: ${answer.sources}\n\n")
            File("build/eval").mkdirs()
            File("build/eval/rag.csv").writeText(rows.toString())
            File("build/eval/rag.md").writeText(texts.toString())
        }
        File("build/eval/rag-summary.txt")
            .writeText("retrieved=$retrieved first=$first any=$any of ${questions.size}\n")
    }

    /**
     * Бесплатный ключ даёт 100 запросов в сутки и 8000 токенов в минуту на модель. Поэтому переписанные вопросы
     * хранятся в tests/eval/rewrites.json, а между ответами есть пауза, чтобы отвечала большая модель.
     */
    private class Thrifty(private val gateway: AiGateway) : AiGateway by gateway {
        private val file = File("../tests/eval/rewrites.json")
        private val cache = if (file.exists()) JSONObject(file.readText()) else JSONObject()

        override fun chat(request: ChatRequest): JSONObject {
            if (!request.light) {
                Thread.sleep(42_000)
                return gateway.chat(request)
            }
            val id = Integer.toHexString((request.system + request.user).hashCode())
            cache.optJSONObject(id)?.let { return it }
            return gateway.chat(request).also {
                cache.put(id, it)
                file.writeText(cache.toString(1))
            }
        }
    }
}
