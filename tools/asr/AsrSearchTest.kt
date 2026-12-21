// Место верной статьи для распознанных текстов. Кладёт в копию проекта и запускает tools/asr/search.py. Нейросеть не вызывается.
package uz.lexsim.app

import android.database.sqlite.SQLiteDatabase
import java.io.File
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import uz.lexsim.app.law.LawBase

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class AsrSearchTest {
    @Test
    fun places() {
        val out = StringBuilder()
        for (name in listOf("old", "new")) {
            val base = LawBase(SQLiteDatabase.openDatabase("../asr/$name.db", null, SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS))
            for (line in File("../asr/input.tsv").readLines()) {
                val (candidate, id, uids, text) = line.split('\t')
                val expected = uids.split(' ')
                fun place(limit: Int) = base.search(text, limit = limit).indexOfFirst { it.article.uid in expected } + 1
                out.append(listOf(name, candidate, id, place(6), place(30)).joinToString("\t")).append('\n')
            }
        }
        File("../asr/output.tsv").writeText(out.toString())
    }
}
