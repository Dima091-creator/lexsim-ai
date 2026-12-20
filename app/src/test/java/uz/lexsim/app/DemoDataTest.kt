package uz.lexsim.app

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import uz.lexsim.app.data.DemoData
import uz.lexsim.app.data.ProgressSummary
import uz.lexsim.app.data.StudyEvent
import uz.lexsim.app.data.Topic
import uz.lexsim.app.law.LawBase
import uz.lexsim.app.settings.UserMode
import uz.lexsim.app.ui.screens.matchesQuery

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class DemoDataTest {

    @Test
    fun everyReferenceLeadsSomewhere() {
        val lessons = DemoData.courses.flatMap { it.lessons }
        val articles = lessons.flatMap { it.articleIds } + DemoData.cases.flatMap { it.articleIds }
        val laws = LawBase.open(RuntimeEnvironment.getApplication())
        articles.forEach { assertNotNull(it, laws.article(it)) }
        lessons.mapNotNull { it.caseId }.forEach { DemoData.case(it) }
        assertEquals(lessons.size, lessons.map { it.id }.toSet().size)
    }

    @Test
    fun everyCaseHasThreeOptionsAndOneLawfulWay() {
        DemoData.cases.forEach { case ->
            assertEquals(3, case.options.size)
            assertEquals(1, case.options.count { it.isLawful })
        }
    }

    @Test
    fun everyTopicHasCitizenCourse() {
        Topic.entries.forEach { topic ->
            assertTrue(DemoData.courses.any { it.topic == topic && it.audience == UserMode.CITIZEN })
        }
    }

    @Test
    fun citizenSeesChosenTopicsFirstAndNoProfessionalCourses() {
        val courses = DemoData.coursesFor(UserMode.CITIZEN, setOf(Topic.FAMILY))
        assertEquals("family", courses.first().id)
        assertFalse(courses.any { it.audience == UserMode.PRO })
        assertEquals("pro-labor", DemoData.coursesFor(UserMode.PRO, emptySet()).first().id)
    }

    @Test
    fun searchIgnoresCaseSpacesAndApostropheKind() {
        val law = listOf("Iste\u02BCmolchilarning huquqlari to\u02BBg\u02BBrisida", "221-I", "18")
        assertTrue(matchesQuery(law, "  ISTE'MOLCHI  "))
        assertTrue(matchesQuery(law, "to\u2018g\u2018risida 18"))
        assertTrue(matchesQuery(law, ""))
        assertFalse(matchesQuery(law, "aliment"))
    }

    @Test
    fun progressCountsRealStudy() {
        val monday = LocalDate.of(2026, 12, 14)
        val events = listOf(
            StudyEvent(monday.minusDays(1), isCase = false, "work-1"),
            StudyEvent(monday, isCase = true, "family", correct = false),
            StudyEvent(monday.plusDays(1), isCase = true, "pension"),
        )
        val summary = ProgressSummary.of(events, monday.plusDays(2))
        assertEquals(3, summary.streakDays)
        assertEquals(listOf(1, 1, 0, 0, 0, 0, 0), summary.week)
        assertEquals(50, summary.accuracyPercent)
        assertEquals(listOf(Topic.FAMILY), summary.weakTopics)
    }
}
