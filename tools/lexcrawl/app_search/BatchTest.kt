package uz.lexsim.app

import java.io.File
import java.util.Properties
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import uz.lexsim.app.ai.ChatRequest
import uz.lexsim.app.ai.GroqGateway
import uz.lexsim.app.ai.WideSearch

/** Запросы для десяти вопросов за одно обращение: дневного лимита не хватает, чтобы спрашивать по одному. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class BatchTest {
    @Test
    fun queries() {
        assumeTrue(System.getenv("LLM_RUN") == "batch")
        val key = Properties().apply { File(System.getenv("LEXSIM_PROPERTIES")).inputStream().use(::load) }.getProperty("GROQ_API_KEY").trim()
        val gateway = Paced(GroqGateway(key, { true }), File("../llm/usage-batch.tsv"))
        val fields = listOf("title", "rule", "russian")
        for (set in listOf("citizen_questions_2", "citizen_questions")) for (lang in listOf("ru", "uz")) for (part in 0..1) {
            val out = File("../llm/queries-$set-$lang-$part.json")
            if (out.exists()) continue
            val rows = JSONArray(File("../tests/eval/$set.json").readText())
            val user = (part * 10 until part * 10 + 10).joinToString("\n") { "Question ${it + 1}: ${rows.getJSONObject(it).getString(lang)}" }
            val item = JSONObject().put("type", "object")
                .put("properties", JSONObject().put("question", JSONObject().put("type", "integer")).apply { fields.forEach { put(it, JSONObject().put("type", "string")) } })
                .put("required", JSONArray(listOf("question") + fields)).put("additionalProperties", false)
            val schema = JSONObject().put("type", "object")
                .put("properties", JSONObject().put("answers", JSONObject().put("type", "array").put("items", item)))
                .put("required", JSONArray(listOf("answers"))).put("additionalProperties", false)
            val reply = gateway.chat(ChatRequest(
                system = WideSearch.REWRITE + "\nThere are ten unrelated questions. Treat each one separately and return one item per question.",
                user = user, schema = schema, maxTokens = 4000, light = true,
            ))
            check(reply.getJSONArray("answers").length() == 10)
            out.writeText(reply.toString(1))
        }
    }
}
