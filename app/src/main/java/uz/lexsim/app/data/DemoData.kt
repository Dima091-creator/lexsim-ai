package uz.lexsim.app.data

import uz.lexsim.app.R
import uz.lexsim.app.settings.UserMode

/**
 * Статичные уроки и ситуации. `articleIds` — номера статей из базы законов.
 *
 * Разборы юрист не проверял.
 */
object DemoData {

    val cases = listOf(
        LegalCase(
            id = "work",
            topic = Topic.WORK,
            question = R.string.case_work_question,
            options = listOf(
                CaseOption(R.string.case_work_a, R.string.case_work_a_result, isLawful = true),
                CaseOption(R.string.case_work_b, R.string.case_work_b_result),
                CaseOption(R.string.case_work_c, R.string.case_work_c_result),
            ),
            articleIds = listOf("lex:-6257288:m253", "lex:-6257288:m333"),
        ),
        LegalCase(
            id = "housing",
            topic = Topic.HOUSING,
            question = R.string.case_housing_question,
            options = listOf(
                CaseOption(R.string.case_housing_b, R.string.case_housing_b_result),
                CaseOption(R.string.case_housing_a, R.string.case_housing_a_result, isLawful = true),
                CaseOption(R.string.case_housing_c, R.string.case_housing_c_result),
            ),
            articleIds = listOf("lex:-180552:m611"),
        ),
        LegalCase(
            id = "shopping",
            topic = Topic.SHOPPING,
            question = R.string.case_shopping_question,
            options = listOf(
                CaseOption(R.string.case_shopping_b, R.string.case_shopping_b_result),
                CaseOption(R.string.case_shopping_c, R.string.case_shopping_c_result),
                CaseOption(R.string.case_shopping_a, R.string.case_shopping_a_result, isLawful = true),
            ),
            articleIds = listOf("lex:-4704:m18"),
        ),
    )

    val courses = listOf(
        Course(
            id = "pro-labor",
            title = R.string.course_pro,
            description = R.string.course_pro_text,
            topic = Topic.WORK,
            audience = UserMode.PRO,
            completedLessons = 1,
            lessons = listOf(
                Lesson("pro-1", R.string.lesson_pro_1, 5, articleIds = listOf("lex:-6257288:m253")),
                Lesson("pro-2", R.string.lesson_pro_2, 5, articleIds = listOf("lex:-6257288:m333")),
                Lesson("pro-3", R.string.lesson_pro_3, 5, isPremium = true),
            ),
        ),
        Course(
            id = "work",
            title = R.string.course_work,
            description = R.string.course_work_text,
            topic = Topic.WORK,
            audience = UserMode.CITIZEN,
            lessons = listOf(
                Lesson(
                    id = "work-1",
                    title = R.string.lesson_work_1,
                    minutes = 3,
                    paragraphs = listOf(
                        R.string.lesson_work_1_p1,
                        R.string.lesson_work_1_p2,
                        R.string.lesson_work_1_p3,
                    ),
                    caseId = "work",
                    articleIds = listOf("lex:-6257288:m253", "lex:-6257288:m333"),
                ),
                Lesson("work-2", R.string.lesson_work_2, 4),
                Lesson("work-3", R.string.lesson_work_3, 5),
                Lesson("work-4", R.string.lesson_work_4, 5, isPremium = true),
            ),
        ),
        Course(
            id = "housing",
            title = R.string.course_housing,
            description = R.string.course_housing_text,
            topic = Topic.HOUSING,
            audience = UserMode.CITIZEN,
            completedLessons = 1,
            lessons = listOf(
                Lesson("housing-1", R.string.lesson_housing_1, 4),
                Lesson(
                    id = "housing-2",
                    title = R.string.lesson_housing_2,
                    minutes = 3,
                    paragraphs = listOf(R.string.lesson_housing_2_p1, R.string.lesson_housing_2_p2),
                    caseId = "housing",
                    articleIds = listOf("lex:-180552:m611"),
                ),
                Lesson("housing-3", R.string.lesson_housing_3, 5, isPremium = true),
            ),
        ),
        Course(
            id = "family",
            title = R.string.course_family,
            description = R.string.course_family_text,
            topic = Topic.FAMILY,
            audience = UserMode.CITIZEN,
            lessons = listOf(
                Lesson("family-1", R.string.lesson_family_1, 4, articleIds = listOf("lex:-104720:m99")),
                Lesson("family-2", R.string.lesson_family_2, 5),
                Lesson("family-3", R.string.lesson_family_3, 5, isPremium = true),
            ),
        ),
        Course(
            id = "shopping",
            title = R.string.course_shopping,
            description = R.string.course_shopping_text,
            topic = Topic.SHOPPING,
            audience = UserMode.CITIZEN,
            completedLessons = 1,
            lessons = listOf(
                Lesson("shopping-1", R.string.lesson_shopping_1, 3, caseId = "shopping", articleIds = listOf("lex:-4704:m18")),
                Lesson("shopping-2", R.string.lesson_shopping_2, 4),
                Lesson("shopping-3", R.string.lesson_shopping_3, 4, isPremium = true),
            ),
        ),
        Course(
            id = "pension",
            title = R.string.course_pension,
            description = R.string.course_pension_text,
            topic = Topic.PENSION,
            audience = UserMode.CITIZEN,
            lessons = listOf(
                Lesson("pension-1", R.string.lesson_pension_1, 4),
                Lesson("pension-2", R.string.lesson_pension_2, 3),
                Lesson("pension-3", R.string.lesson_pension_3, 4, isPremium = true),
            ),
        ),
        Course(
            id = "business",
            title = R.string.course_business,
            description = R.string.course_business_text,
            topic = Topic.BUSINESS,
            audience = UserMode.CITIZEN,
            lessons = listOf(
                Lesson("business-1", R.string.lesson_business_1, 4),
                Lesson("business-2", R.string.lesson_business_2, 5),
                Lesson("business-3", R.string.lesson_business_3, 5, isPremium = true),
            ),
        ),
    )

    val progress = ProgressSummary(
        lessons = 2,
        cases = 24,
        accuracyPercent = 86,
        streakDays = 7,
        week = listOf(1, 2, 1, 1, 3, 1, 1),
        casesThisWeek = 8,
        casesWeekGoal = 10,
        weakTopics = listOf(Topic.HOUSING, Topic.FAMILY),
        risks = listOf(
            ArticleRisk("lex:-180552:m611", 45, RiskLevel.HIGH),
            ArticleRisk("lex:-104720:m99", 25, RiskLevel.MEDIUM),
            ArticleRisk("lex:-6257288:m253", 10, RiskLevel.LOW),
            ArticleRisk("lex:-4704:m18", 5, RiskLevel.LOW),
        ),
    )

    fun case(id: String): LegalCase = cases.first { it.id == id }
    fun course(id: String): Course = courses.first { it.id == id }

    /** Курсы для режима: свои сверху, затем по выбранным темам. Граждане не видят курсы для юристов. */
    fun coursesFor(mode: UserMode, topics: Set<Topic>): List<Course> = courses
        .filter { mode == UserMode.PRO || it.audience == UserMode.CITIZEN }
        .sortedWith(compareBy({ it.audience != mode }, { it.topic !in topics }))
}
