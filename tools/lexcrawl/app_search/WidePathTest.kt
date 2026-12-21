package uz.lexsim.app

import android.database.sqlite.SQLiteDatabase
import java.io.File
import java.util.Properties
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import uz.lexsim.app.ai.GroqGateway
import uz.lexsim.app.ai.LawAssistant
import uz.lexsim.app.ai.WideSearch
import uz.lexsim.app.law.LawBase

/** Новая схема: запросы, 30 кандидатов, выбор, ответ только по выбранным статьям. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class WidePathTest {
    private fun open(name: String) =
        LawBase(SQLiteDatabase.openDatabase("../bases/$name.db", null, SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS))

    @Test
    fun wide() {
        assumeTrue(System.getenv("LLM_RUN") == "wide")
        val key = Properties().apply { File(System.getenv("LEXSIM_PROPERTIES")).inputStream().use(::load) }.getProperty("GROQ_API_KEY").trim()
        val name = System.getenv("LLM_BASE")
        val base = open(name)
        val gateway = Paced(GroqGateway(key, { true }), File("../llm/usage-wide.tsv"))
        val assistant = LawAssistant(base, gateway)
        val limit = System.getenv("LLM_LIMIT")?.toInt() ?: 999
        var done = 0
        for (set in System.getenv("LLM_SETS").split(',')) {
            val rows = JSONArray(File("../tests/eval/$set.json").readText())
            val out = File("../llm/wide-$name-$set.jsonl")
            val ready = if (out.exists()) out.readLines().map { JSONObject(it) }.map { it.getInt("n") to it.getString("lang") }.toSet() else emptySet()
            for (i in 0 until rows.length()) {
                val lang = if (i % 2 == 0) "ru" else "uz" // 40 вопросов на оба набора: дневного лимита на 80 не хватает
                if ((i + 1 to lang) in ready || done >= limit) continue
                val question = rows.getJSONObject(i).getString(lang)
                val calls = gateway.calls
                val spent = gateway.spent
                val found = WideSearch(base, gateway).find(question)
                val answer = assistant.answer(question, null, LawAssistant.Search(found.chosen, found.queries.take(2).joinToString(" ")))
                fun uids(list: List<uz.lexsim.app.law.Found>) = JSONArray(list.map { it.article.uid })
                out.appendText(JSONObject().put("n", i + 1).put("lang", lang).put("question", question)
                    .put("queries", JSONArray(found.queries)).put("candidates", uids(found.candidates)).put("found", uids(found.chosen))
                    .put("kind", answer.kind.name).put("sources", JSONArray(answer.sources)).put("right", answer.right)
                    .put("steps", JSONArray(answer.steps)).put("model", answer.model)
                    .put("calls", gateway.calls - calls).put("tokens", gateway.spent - spent).toString() + "\n")
                done++
            }
        }
    }
}
