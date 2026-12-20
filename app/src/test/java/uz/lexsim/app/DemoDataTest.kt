package uz.lexsim.app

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
        val articles = lessons.flatMap { it.articleIds } + DemoData.cases.flatMap { it.articleIds } +
            DemoData.progress.risks.map { it.articleId }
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
}
