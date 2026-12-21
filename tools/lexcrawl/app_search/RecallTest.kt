package uz.lexsim.app

import android.database.sqlite.SQLiteDatabase
import java.io.File
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import uz.lexsim.app.ai.AiGateway
import uz.lexsim.app.ai.ChatRequest
import uz.lexsim.app.ai.WideSearch
import uz.lexsim.app.law.LawBase
import uz.lexsim.voicecore.VoiceLanguage

/** Место верной статьи среди кандидатов. Запросы уже сохранены, сеть не нужна. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class RecallTest {
    private val silent = object : AiGateway {
        override val available = false
        override fun transcribe(pcm: ShortArray, language: VoiceLanguage): String = error("no")
        override fun chat(request: ChatRequest): JSONObject = error("no")
    }

    @Test
    fun recall() {
        val out = StringBuilder("base\tset\tlang\tn\tlocal\twide\tquestion\n")
        for (file in File("../bases").listFiles()!!.filter { it.extension == "db" }.sortedBy { it.name }) {
            val base = LawBase(SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS))
            val wide = WideSearch(base, silent)
            for (set in listOf("citizen_questions", "citizen_questions_2")) for (lang in listOf("ru", "uz")) {
                val rows = JSONArray(File("../tests/eval/$set.json").readText())
                val queries = HashMap<Int, List<String>>()
                for (part in 0..1) {
                    val answers = JSONObject(File("../llm/queries-$set-$lang-$part.json").readText()).getJSONArray("answers")
                    for (i in 0 until answers.length()) answers.getJSONObject(i).let { a ->
                        queries[a.getInt("question")] = listOf("title", "rule", "russian").map { a.getString(it) }
                    }
                }
                for (i in 0 until rows.length()) {
                    val question = rows.getJSONObject(i).getString(lang)
                    val expected = rows.getJSONObject(i).getJSONArray("expected").let { a -> List(a.length()) { a.getString(it) } }
                    fun place(list: List<uz.lexsim.app.law.Found>) = list.indexOfFirst { it.article.uid in expected } + 1
                    out.append(listOf(file.nameWithoutExtension, set, lang, i + 1, place(base.search(question)),
                        place(wide.candidates(question, queries.getValue(i + 1))), question).joinToString("\t")).append('\n')
                }
            }
        }
        File("../llm/recall.tsv").writeText(out.toString())
    }
}
