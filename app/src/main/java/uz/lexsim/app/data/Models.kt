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
) {
    /** Есть что почитать или решить. Остальные уроки помечены «Скоро». */
    val isReady: Boolean get() = paragraphs.isNotEmpty() || caseId != null || articleIds.isNotEmpty()
}

data class Course(
    val id: String,
    @param:StringRes val title: Int,
    @param:StringRes val description: Int,
    val topic: Topic,
    val audience: UserMode,
    val lessons: List<Lesson>,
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

enum class RiskLevel { LOW, MEDIUM, HIGH }

data class ArticleRisk(val articleId: String, val mistakesPercent: Int, val level: RiskLevel)
