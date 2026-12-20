package uz.lexsim.app.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** Пройденный урок или решённая ситуация. У урока [correct] всегда `true`. */
data class StudyEvent(val day: LocalDate, val isCase: Boolean, val id: String, val correct: Boolean = true)

/** Занятия человека. Хранятся только на устройстве. */
class ProgressStore(private val file: File? = null, private val today: () -> LocalDate = LocalDate::now) {
    private var events by mutableStateOf(load())

    val summary: ProgressSummary get() = ProgressSummary.of(events, today())

    fun lessonDone(id: String) {
        if (!isDone(id)) add(StudyEvent(today(), isCase = false, id))
    }

    fun isDone(lesson: String): Boolean = events.any { !it.isCase && it.id == lesson }

    fun caseSolved(id: String, correct: Boolean) = add(StudyEvent(today(), isCase = true, id, correct))

    private fun add(event: StudyEvent) {
        events = events + event
        save()
    }

    private fun load(): List<StudyEvent> = try {
        if (file == null || !file.exists()) {
            emptyList()
        } else {
            val saved = JSONArray(file.readText())
            List(saved.length()) {
                val event = saved.getJSONObject(it)
                StudyEvent(
                    LocalDate.ofEpochDay(event.getLong("day")),
                    event.getBoolean("case"),
                    event.getString("id"),
                    event.getBoolean("correct"),
                )
            }
        }
    } catch (_: IOException) {
        emptyList()
    } catch (_: JSONException) {
        emptyList()
    }

    private fun save() {
        if (file == null) return
        val json = JSONArray(
            events.map {
                JSONObject().put("day", it.day.toEpochDay()).put("case", it.isCase).put("id", it.id).put("correct", it.correct)
            },
        )
        try {
            val partial = File(file.path + ".part")
            partial.writeText(json.toString())
            Files.move(partial.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
        } catch (_: IOException) {
            // Нет места: прогресс виден до закрытия приложения.
        }
    }
}

val LocalProgress = staticCompositionLocalOf { ProgressStore() }

data class ProgressSummary(
    val lessons: Int,
    val cases: Int,
    /** `null`, пока человек не решил ни одной ситуации. */
    val accuracyPercent: Int?,
    val streakDays: Int,
    /** Занятия с понедельника по воскресенье текущей недели. */
    val week: List<Int>,
    val casesThisWeek: Int,
    val weakTopics: List<Topic>,
    val risks: List<ArticleRisk>,
) {
    companion object {
        const val WEEK_GOAL = 5

        fun of(events: List<StudyEvent>, today: LocalDate): ProgressSummary {
            val answers = events.filter(StudyEvent::isCase)
            val days = events.map(StudyEvent::day).toSet()
            // Серия не прерывается утром: сегодня ещё можно позаниматься.
            val last = if (today in days) today else today.minusDays(1)
            val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            return ProgressSummary(
                lessons = events.filterNot(StudyEvent::isCase).map(StudyEvent::id).toSet().size,
                cases = answers.map(StudyEvent::id).toSet().size,
                accuracyPercent = if (answers.isEmpty()) null else 100 - mistakes(answers),
                streakDays = generateSequence(last) { it.minusDays(1) }.takeWhile { it in days }.count(),
                week = List(7) { offset -> events.count { it.day == monday.plusDays(offset.toLong()) } },
                casesThisWeek = answers.count { it.day >= monday },
                weakTopics = answers.mapNotNull { answer -> caseOf(answer)?.let { it.topic to answer } }
                    .groupBy({ it.first }, { it.second }).filter { mistakes(it.value) >= 50 }.keys.toList(),
                risks = answers.flatMap { answer -> caseOf(answer)?.articleIds.orEmpty().map { it to answer } }
                    .groupBy({ it.first }, { it.second })
                    .map { (article, given) -> risk(article, mistakes(given)) }
                    .sortedByDescending(ArticleRisk::mistakesPercent),
            )
        }

        private fun caseOf(event: StudyEvent): LegalCase? = DemoData.cases.find { it.id == event.id }

        private fun mistakes(answers: List<StudyEvent>): Int = 100 * answers.count { !it.correct } / answers.size

        private fun risk(article: String, percent: Int) = ArticleRisk(
            article,
            percent,
            when {
                percent >= 50 -> RiskLevel.HIGH
                percent >= 20 -> RiskLevel.MEDIUM
                else -> RiskLevel.LOW
            },
        )
    }
}
