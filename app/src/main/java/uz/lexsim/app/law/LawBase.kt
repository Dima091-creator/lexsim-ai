package uz.lexsim.app.law

import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.ln

data class LawAct(
    val id: Int,
    val lex: String,
    val kind: String,
    /** Номер закона. У кодекса и Конституции его нет. */
    val number: String,
    /** Номер закона, которым утверждён кодекс, если он подтверждён текстом базы. */
    val approvedBy: String,
    val adopted: String,
    val titleUz: String,
    val titleRu: String,
    val shortUz: String,
    val shortRu: String,
    val url: String,
    val articles: Int,
) {
    fun short(russian: Boolean) = if (russian) shortRu else shortUz
    fun title(russian: Boolean) = if (russian) titleRu else titleUz
}

data class LawArticle(
    val uid: String,
    val act: LawAct,
    val number: String,
    val heading: String,
    val chapter: String,
    val body: String,
    val url: String,
)

/** [strong] означает, что статья найдена по правилу для частого вопроса, а не только по словам. */
data class Found(val article: LawArticle, val score: Double, val strong: Boolean)

/** База законов внутри приложения. Запросы читают диск, поэтому не для главного потока. */
class LawBase(private val db: SQLiteDatabase) {
    val acts: List<LawAct> = db.query("SELECT id,lex,kind,number,approved_by,adopted,title,title_ru,short,short_ru,url,articles FROM acts ORDER BY id") {
        LawAct(
            id = getInt(0), lex = getString(1), kind = getString(2), number = getString(3), approvedBy = getString(4),
            adopted = getString(5), titleUz = getString(6), titleRu = getString(7), shortUz = getString(8),
            shortRu = getString(9), url = getString(10), articles = getInt(11),
        )
    }
    private val actById = acts.associateBy(LawAct::id)
    private val rules = db.query("SELECT pattern, uids FROM hints") { Regex(getString(0)) to getString(1).split(' ') }
    private val dictionary = db.query("SELECT ru, uz FROM dictionary") { getString(0) to getString(1) }
        .sortedByDescending { it.first.length }

    /** День, на который взяты тексты, например `2026-12-20`. */
    val checked: String = db.query("SELECT value FROM meta WHERE key='checked'") { getString(0) }.first()

    fun act(lex: String): LawAct? = acts.find { it.lex == lex }

    fun article(uid: String): LawArticle? = articles("uid=?", arrayOf(uid)).firstOrNull()

    fun summary(uid: String, russian: Boolean): String? =
        db.query("SELECT uz,ru FROM summaries WHERE uid=?", arrayOf(uid)) {
            getString(if (russian) 1 else 0)
        }.firstOrNull()

    /** Все статьи акта по порядку, вместе с текстом. */
    fun articlesOf(act: LawAct): List<LawArticle> = articles("act=?", arrayOf(act.id.toString()))

    private fun articles(where: String, arguments: Array<String>): List<LawArticle> =
        db.query("SELECT uid,act,number,heading,chapter,body,url FROM articles WHERE $where ORDER BY id", arguments) { readArticle() }

    private fun Cursor.readArticle() = LawArticle(
        uid = getString(0), act = actById.getValue(getInt(1)), number = getString(2), heading = getString(3),
        chapter = getString(4), body = getString(5), url = getString(6),
    )

    /**
     * Ищет статьи по вопросу на любом языке. [keywords] добавляет узбекские слова, которые подобрала нейросеть,
     * [likelyActs] поднимает статьи из актов, где ответ вероятнее.
     */
    fun search(question: String, keywords: String = "", likelyActs: List<String> = emptyList(), limit: Int = 6): List<Found> {
        exact(question)?.let { return listOf(Found(it, Double.MAX_VALUE, true)) }
        val weights = LinkedHashMap<String, Double>()
        LawText.stems(keywords).forEach { weights[it] = 1.0 }
        LawText.stems(question + " " + translate(question)).forEach { weights.putIfAbsent(it, if (keywords.isBlank()) 1.0 else 0.6) }

        val scores = HashMap<Long, Double>()
        rank(weights.entries.take(MAX_TERMS).associate { it.key to it.value }, scores)
        val best = scores.values.maxOrNull() ?: 1.0
        val favoured = acts.filter { it.lex in likelyActs }.map(LawAct::id).toSet()

        val hinted = HashMap<String, Double>()
        val line = question.lowercase().replace('\u0451', '\u0435') + " " + LawText.norm(question)
        rules.filter { it.first.containsMatchIn(line) }.take(MAX_RULES).forEachIndexed { rule, (_, uids) ->
            uids.forEachIndexed { place, uid -> hinted.putIfAbsent(uid, best * (1.5 - 0.35 * rule - 0.1 * place)) }
        }

        val words = scores.entries.sortedByDescending { it.value }.take(CANDIDATES).map { it.key }
        val marks = List(hinted.size) { "?" }.joinToString(",")
        val candidates = db.query(
            "SELECT uid,act,number,heading,chapter,body,url,id FROM articles WHERE id IN (${words.joinToString(",")}) OR uid IN ($marks)",
            hinted.keys.toTypedArray(),
        ) { readArticle() to getLong(7) }
        return candidates.map { (article, id) ->
            var score = scores[id] ?: 0.0
            if (article.act.id in favoured) score *= 1.35
            val hint = hinted[article.uid]
            Found(article, score + (hint ?: 0.0), hint != null)
        }.sortedByDescending(Found::score).take(limit)
    }

    /** «161-modda Mehnat kodeksi» или «статья 161 трудового кодекса». */
    private fun exact(question: String): LawArticle? {
        val text = LawText.norm(question)
        val number = ARTICLE.find(text)?.let { it.groupValues.drop(1).first(String::isNotEmpty) } ?: return null
        val words = LawText.stems(text)
        val act = acts.maxByOrNull { named(it, words) }?.takeIf { named(it, words) > 0 } ?: return null
        val key = number.replace('s', '^')
        return article("lex:${act.lex}:m$key") ?: article("lex:${act.lex}:m${key}_2")
    }

    private fun named(act: LawAct, words: List<String>): Int {
        val names = (LawText.stems(act.shortUz) + LawText.stems(act.shortRu)).toSet() - GENERIC
        return words.count { it in names }
    }

    private fun translate(question: String): String {
        if (!LawText.isCyrillic(question)) return ""
        return question.lowercase().replace('\u0451', '\u0435').split(Regex("[^\\p{L}]+")).mapNotNull { word ->
            dictionary.find { word.startsWith(it.first) }?.second
        }.joinToString(" ")
    }

    /** BM25 по трём полям: заголовок, текст и слова-подсказки вместе с названием главы. */
    private fun rank(terms: Map<String, Double>, scores: MutableMap<Long, Double>) {
        if (terms.isEmpty()) return
        val weights = terms.values.toDoubleArray()
        db.query("SELECT docid, matchinfo(search,'pcnalx') FROM search WHERE search MATCH ?", arrayOf(terms.keys.joinToString(" OR "))) {
            val info = ByteBuffer.wrap(getBlob(1)).order(ByteOrder.nativeOrder()).asIntBuffer()
            val columns = info.get(1)
            val total = info.get(2).toDouble()
            var score = 0.0
            var matched = 0.0
            for (term in weights.indices) {
                var frequency = 0.0
                var documents = 1
                for (column in 0 until columns) {
                    val place = 3 + 2 * columns + 3 * (column + term * columns)
                    documents = maxOf(documents, info.get(place + 2))
                    val hits = info.get(place)
                    if (hits == 0) continue
                    val average = maxOf(1, info.get(3 + column)).toDouble()
                    val length = info.get(3 + columns + column)
                    frequency += COLUMN_WEIGHTS[column] * hits / (1 - B + B * length / average)
                }
                if (frequency == 0.0) continue
                matched += weights[term]
                val rarity = ln(1 + (total - documents + 0.5) / (documents + 0.5))
                score += weights[term] * rarity * frequency * (K + 1) / (frequency + K)
            }
            scores[getLong(0)] = score * (0.5 + 0.5 * matched / weights.sum())
        }
    }

    companion object {
        private const val K = 1.4
        private const val B = 0.6
        private const val MAX_TERMS = 24
        private const val MAX_RULES = 3
        private const val CANDIDATES = 40
        private val COLUMN_WEIGHTS = doubleArrayOf(3.0, 1.0, 2.0)
        private val ARTICLE = Regex("(?:^| )(\\d{1,4}(?:s\\d{1,2})?) ?(?:chi |inchi )?(?:modda|stat)|(?:modda|stat)\\w* (\\d{1,4}(?:s\\d{1,2})?)")
        private val GENERIC = setOf("kodek", "qism", "toriq", "chast", "himoy", "davla", "gosud")

        /** При первом запуске и после обновления копирует базу из APK: SQLite не читает файлы внутри него. */
        fun open(context: Context): LawBase {
            val updated = context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime
            val folder = File(context.noBackupFilesDir, "law").apply { mkdirs() }
            val file = File(folder, "law-$updated.db")
            if (!file.exists()) {
                folder.listFiles()?.forEach(File::delete)
                val partial = File(folder, "law.part")
                context.assets.open("law.db").use { source -> partial.outputStream().use(source::copyTo) }
                check(partial.renameTo(file)) { "Cannot save the law base" }
            }
            return LawBase(SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS))
        }
    }
}

private fun <T> SQLiteDatabase.query(sql: String, arguments: Array<String> = emptyArray(), read: Cursor.() -> T): List<T> =
    rawQuery(sql, arguments).use { cursor -> buildList { while (cursor.moveToNext()) add(cursor.read()) } }
