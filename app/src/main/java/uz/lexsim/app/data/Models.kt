package uz.lexsim.app.data

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import uz.lexsim.app.R
import uz.lexsim.app.settings.UserMode

enum class Topic(@param:StringRes val label: Int, @param:DrawableRes val icon: Int) {
    WORK(R.string.topic_work, R.drawable.ic_work),
    HOUSING(R.string.topic_housing, R.drawable.ic_housing),
    FAMILY(R.string.topic_family, R.drawable.ic_family),
    SHOPPING(R.string.topic_shopping, R.drawable.ic_shopping),
    PENSION(R.string.topic_pension, R.drawable.ic_pension),
    BUSINESS(R.string.topic_business, R.drawable.ic_business),
}

data class Lesson(
    val id: String,
    @param:StringRes val title: Int,
    val minutes: Int,
    val isPremium: Boolean = false,
    val paragraphs: List<Int> = emptyList(),
    val caseId: String? = null,
    val articleIds: List<String> = emptyList(),
)

data class Course(
    val id: String,
    @param:StringRes val title: Int,
    @param:StringRes val description: Int,
    val topic: Topic,
    val audience: UserMode,
    val lessons: List<Lesson>,
    val completedLessons: Int = 0,
)

enum class ActType { CODE, LAW }

data class Act(
    val id: String,
    @param:StringRes val title: Int,
    @param:StringRes val shortTitle: Int,
    val type: ActType,
    /** `null`, если номер ещё не сверен с lex.uz. */
    @param:StringRes val number: Int?,
    val date: String,
    val lexIdRu: Int,
    val lexIdUz: Int,
    val articles: List<Article> = emptyList(),
)

data class Article(
    val id: String,
    val number: String,
    @param:StringRes val title: Int,
    @param:StringRes val text: Int,
)

data class CaseOption(
    @param:StringRes val text: Int,
    @param:StringRes val result: Int,
    val isLawful: Boolean = false,
)

data class LegalCase(
    val id: String,
    val topic: Topic,
    @param:StringRes val question: Int,
    val options: List<CaseOption>,
    val articleIds: List<String>,
)

data class Conversation(
    val id: String,
    val topic: Topic,
    @param:StringRes val title: Int,
    @param:StringRes val question: Int,
    @param:StringRes val right: Int,
    val steps: List<Int>,
    @param:StringRes val where: Int,
    val articleIds: List<String>,
    val askedAt: String,
    val answeredAt: String,
)

enum class RiskLevel { LOW, MEDIUM, HIGH }

data class ArticleRisk(val articleId: String, val mistakesPercent: Int, val level: RiskLevel)

data class ProgressSummary(
    val lessons: Int,
    val cases: Int,
    val accuracyPercent: Int,
    val streakDays: Int,
    val week: List<Int>,
    val casesThisWeek: Int,
    val casesWeekGoal: Int,
    val weakTopics: List<Topic>,
    val risks: List<ArticleRisk>,
)
