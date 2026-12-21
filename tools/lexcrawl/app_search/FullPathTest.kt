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
import uz.lexsim.app.law.LawBase

/** Нынешняя цепочка приложения: переписать, найти, ответить. Готовые ответы хранятся и не запрашиваются снова. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class FullPathTest {
    @Test
    fun current() {
        assumeTrue(System.getenv("LLM_RUN") == "current")
        val key = Properties().apply { File(System.getenv("LEXSIM_PROPERTIES")).inputStream().use(::load) }.getProperty("GROQ_API_KEY").trim()
        val base = LawBase(SQLiteDatabase.openDatabase("../bases/old.db", null, SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS))
        val gateway = Paced(GroqGateway(key, { true }), File("../llm/usage-current.tsv"))
        val assistant = LawAssistant(base, gateway)
        val limit = System.getenv("LLM_LIMIT")?.toInt() ?: 999
        var done = 0
        for (set in System.getenv("LLM_SETS").split(',')) {
            val rows = JSONArray(File("../tests/eval/$set.json").readText())
            val out = File("../llm/current-$set.jsonl")
            val ready = if (out.exists()) out.readLines().map { JSONObject(it) }.map { it.getInt("n") to it.getString("lang") }.toSet() else emptySet()
            for (i in 0 until rows.length()) for (lang in listOf("ru", "uz")) {
                if ((i + 1 to lang) in ready || done >= limit) continue
                val question = rows.getJSONObject(i).getString(lang)
                val calls = gateway.calls
                val spent = gateway.spent
                val search = assistant.find(question)
                val answer = assistant.answer(question, null, search)
                out.appendText(JSONObject().put("n", i + 1).put("lang", lang).put("question", question)
                    .put("found", JSONArray(search.articles.map { it.article.uid })).put("standard", search.standard)
                    .put("kind", answer.kind.name).put("sources", JSONArray(answer.sources)).put("right", answer.right)
                    .put("steps", JSONArray(answer.steps)).put("model", answer.model)
                    .put("calls", gateway.calls - calls).put("tokens", gateway.spent - spent).toString() + "\n")
                done++
            }
        }
    }
}
