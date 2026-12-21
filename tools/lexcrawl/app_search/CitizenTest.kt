// Прогон tools/lexcrawl/citizen_questions.json через настоящий LawBase.search. Запускать только в копии проекта:
// файл положить в app/src/test/java/uz/lexsim/app, вопросы в tests/eval, базы *.db в папку bases. Нейросеть не вызывается.
package uz.lexsim.app

import android.database.sqlite.SQLiteDatabase
import java.io.File
import org.json.JSONArray
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import uz.lexsim.app.law.LawBase

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class CitizenTest {
    @Test
    fun run() {
        val folder = File("../bases")
        for (file in folder.listFiles()!!.filter { it.extension == "db" }.sortedBy { it.name }) {
            val base = LawBase(SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS))
            val out = StringBuilder()
            val rows = JSONArray(File("../tests/eval/citizen_questions.json").readText())
            for (i in 0 until rows.length()) for (lang in listOf("ru", "uz")) {
                val row = rows.getJSONObject(i)
                val expected = row.getJSONArray("expected").let { a -> List(a.length()) { a.getString(it) } }
                val found = base.search(row.getString(lang))
                val place = found.indexOfFirst { it.article.uid in expected } + 1
                out.append(listOf("Q", i + 1, lang, place, found.firstOrNull()?.strong, found.joinToString(" ") { it.article.uid }).joinToString("\t")).append('\n')
            }
            for (q in evalQuestions() + evalQuestions("holdout.csv")) {
                val place = base.search(q.text).indexOfFirst { it.article.uid in q.expected } + 1
                out.append("E\t${q.id}\t${q.language}\t$place\n")
            }
            File(folder, file.nameWithoutExtension + ".tsv").writeText(out.toString())
            base.acts.size
        }
    }
}
