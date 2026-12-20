package uz.lexsim.app.data

import uz.lexsim.app.R
import uz.lexsim.app.settings.UserMode

/**
 * Статичное наполнение Этапа 1. На Этапах 3 и 4 его заменит база.
 *
 * Номера, даты и тексты статей сверены с lex.uz 19.12.2026. Ответы и разборы юрист не проверял.
 */
object DemoData {

    val acts = listOf(
        Act(
            id = "labor",
            title = R.string.act_labor,
            shortTitle = R.string.act_labor_short,
            type = ActType.CODE,
            number = R.string.act_labor_number,
            date = "28.10.2022",
            lexIdRu = 6257291,
            lexIdUz = 6257288,
            articles = listOf(
                Article("labor-253", "253", R.string.article_labor_253_title, R.string.article_labor_253_text),
                Article("labor-333", "333", R.string.article_labor_333_title, R.string.article_labor_333_text),
            ),
        ),
        Act(
            id = "civil",
            title = R.string.act_civil,
            shortTitle = R.string.act_civil_short,
            type = ActType.CODE,
            number = null,
            date = "29.08.1996",
            lexIdRu = 180550,
            lexIdUz = 180552,
            articles = listOf(
                Article("civil-611", "611", R.string.article_civil_611_title, R.string.article_civil_611_text),
            ),
        ),
        Act(
            id = "family",
            title = R.string.act_family,
            shortTitle = R.string.act_family_short,
            type = ActType.CODE,
            number = null,
            date = "30.04.1998",
            lexIdRu = 104723,
            lexIdUz = 104720,
            articles = listOf(
                Article("family-99", "99", R.string.article_family_99_title, R.string.article_family_99_text),
            ),
        ),
        Act(
            id = "consumer",
            title = R.string.act_consumer,
            shortTitle = R.string.act_consumer_short,
            type = ActType.LAW,
            number = R.string.act_consumer_number,
            date = "26.04.1996",
            lexIdRu = 14643,
            lexIdUz = 4704,
            articles = listOf(
                Article("consumer-18", "18", R.string.article_consumer_18_title, R.string.article_consumer_18_text),
            ),
        ),
        Act(
            id = "employment",
            title = R.string.act_employment,
            shortTitle = R.string.act_employment_short,
            type = ActType.LAW,
            number = R.string.act_employment_number,
            date = "20.10.2020",
            lexIdRu = 5055690,
            lexIdUz = 5055690,
        ),
        Act(
            id = "pension",
            title = R.string.act_pension,
            shortTitle = R.string.act_pension_short,
            type = ActType.LAW,
            number = R.string.act_pension_number,
            date = "03.09.1993",
            lexIdRu = 112312,
            lexIdUz = 112312,
        ),
    )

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
            articleIds = listOf("labor-253", "labor-333"),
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
            articleIds = listOf("civil-611"),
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
            articleIds = listOf("consumer-18"),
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
                Lesson("pro-1", R.string.lesson_pro_1, 5, articleIds = listOf("labor-253")),
                Lesson("pro-2", R.string.lesson_pro_2, 5, articleIds = listOf("labor-333")),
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
                    articleIds = listOf("labor-253", "labor-333"),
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
                    articleIds = listOf("civil-611"),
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
                Lesson("family-1", R.string.lesson_family_1, 4, articleIds = listOf("family-99")),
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
                Lesson("shopping-1", R.string.lesson_shopping_1, 3, caseId = "shopping", articleIds = listOf("consumer-18")),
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

    val conversations = listOf(
        Conversation(
            id = "salary",
            topic = Topic.WORK,
            title = R.string.chat_1_title,
            question = R.string.chat_1_question,
            right = R.string.chat_1_right,
            steps = listOf(R.string.chat_1_step1, R.string.chat_1_step2, R.string.chat_1_step3),
            where = R.string.chat_1_where,
            articleIds = listOf("labor-253", "labor-333"),
            askedAt = "13:57",
            answeredAt = "13:58",
        ),
        Conversation(
            id = "rent",
            topic = Topic.HOUSING,
            title = R.string.chat_2_title,
            question = R.string.chat_2_question,
            right = R.string.chat_2_right,
            steps = listOf(R.string.chat_2_step1, R.string.chat_2_step2, R.string.chat_2_step3),
            where = R.string.chat_2_where,
            articleIds = listOf("civil-611"),
            askedAt = "11:20",
            answeredAt = "11:20",
        ),
        Conversation(
            id = "shoes",
            topic = Topic.SHOPPING,
            title = R.string.chat_3_title,
            question = R.string.chat_3_question,
            right = R.string.chat_3_right,
            steps = listOf(R.string.chat_3_step1, R.string.chat_3_step2, R.string.chat_3_step3),
            where = R.string.chat_3_where,
            articleIds = listOf("consumer-18"),
            askedAt = "09:05",
            answeredAt = "09:06",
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
            ArticleRisk("civil-611", 45, RiskLevel.HIGH),
            ArticleRisk("family-99", 25, RiskLevel.MEDIUM),
            ArticleRisk("labor-253", 10, RiskLevel.LOW),
            ArticleRisk("consumer-18", 5, RiskLevel.LOW),
        ),
    )

    fun act(id: String): Act = acts.first { it.id == id }
    fun actOf(articleId: String): Act = acts.first { act -> act.articles.any { it.id == articleId } }
    fun article(id: String): Article = acts.flatMap { it.articles }.first { it.id == id }
    fun case(id: String): LegalCase = cases.first { it.id == id }
    fun course(id: String): Course = courses.first { it.id == id }
    fun conversation(id: String): Conversation = conversations.first { it.id == id }

    /** Курсы для режима: свои сверху, затем по выбранным темам. Граждане не видят курсы для юристов. */
    fun coursesFor(mode: UserMode, topics: Set<Topic>): List<Course> = courses
        .filter { mode == UserMode.PRO || it.audience == UserMode.CITIZEN }
        .sortedWith(compareBy({ it.audience != mode }, { it.topic !in topics }))
}
