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
import uz.lexsim.app.ai.WideSearch
import uz.lexsim.app.law.LawBase

/** Выбор из 30 кандидатов малой моделью. Запросы уже сохранены. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class SelectTest {
    @Test
    fun select() {
        assumeTrue(System.getenv("LLM_RUN") == "select")
        val key = Properties().apply { File(System.getenv("LEXSIM_PROPERTIES")).inputStream().use(::load) }.getProperty("GROQ_API_KEY").trim()
        val base = LawBase(SQLiteDatabase.openDatabase("../bases/new.db", null, SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS))
        val wide = WideSearch(base, Paced(GroqGateway(key, { true }), File("../llm/usage-select.tsv")))
        val set = "citizen_questions_2"
        val rows = JSONArray(File("../tests/eval/$set.json").readText())
        val out = File("../llm/select-$set.jsonl")
        val ready = if (out.exists()) out.readLines().map { JSONObject(it).getInt("n") }.toSet() else emptySet()
        for (n in 1..20) {
            if (n in ready) continue
            val lang = if (n % 2 == 1) "ru" else "uz"
            val answers = JSONObject(File("../llm/queries-$set-$lang-${(n - 1) / 10}.json").readText()).getJSONArray("answers")
            val queries = (0 until answers.length()).map { answers.getJSONObject(it) }.first { it.getInt("question") == n }
                .let { a -> listOf("title", "rule", "russian").map { a.getString(it) } }
            val question = rows.getJSONObject(n - 1).getString(lang)
            val candidates = wide.candidates(question, queries)
            val chosen = wide.choose(question, null, queries, candidates)
            val expected = rows.getJSONObject(n - 1).getJSONArray("expected").let { a -> List(a.length()) { a.getString(it) } }
            out.appendText(JSONObject().put("n", n).put("lang", lang).put("question", question).put("failed", chosen == null)
                .put("candidate_place", candidates.indexOfFirst { it.article.uid in expected } + 1)
                .put("chosen_place", chosen.orEmpty().indexOfFirst { it.article.uid in expected } + 1)
                .put("chosen", JSONArray(chosen.orEmpty().map { it.article.uid + " " + it.article.heading.take(70) })).toString() + "\n")
        }
    }
}
