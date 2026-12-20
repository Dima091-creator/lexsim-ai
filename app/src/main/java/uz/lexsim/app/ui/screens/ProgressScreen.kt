package uz.lexsim.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import uz.lexsim.app.R
import uz.lexsim.app.data.ArticleRisk
import uz.lexsim.app.data.LocalProgress
import uz.lexsim.app.data.RiskLevel
import uz.lexsim.app.settings.UserMode
import uz.lexsim.app.ui.LocalLaws
import uz.lexsim.app.ui.Routes
import uz.lexsim.app.ui.components.DemoNote
import uz.lexsim.app.ui.components.LexCard
import uz.lexsim.app.ui.components.ListRow
import uz.lexsim.app.ui.components.ScreenColumn
import uz.lexsim.app.ui.components.SectionTitle
import uz.lexsim.app.ui.components.TopBar
import uz.lexsim.app.ui.isRussian
import uz.lexsim.app.ui.theme.LexColors

@Composable
fun ProgressScreen(mode: UserMode, onBack: () -> Unit, open: (String) -> Unit) {
    val progress = LocalProgress.current.summary
    Column {
        TopBar(
            stringResource(if (mode == UserMode.PRO) R.string.analytics_title else R.string.progress_title),
            onBack,
        )
        ScreenColumn {
            if (progress.week.sum() == 0 && progress.lessons + progress.cases == 0) DemoNote(stringResource(R.string.progress_empty))
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
                Stat("${progress.lessons}", R.string.progress_lessons, Modifier.weight(1f))
                Stat("${progress.cases}", R.string.progress_cases, Modifier.weight(1f))
            }
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
                Stat(
                    progress.accuracyPercent?.let { stringResource(R.string.percent, it) } ?: "—",
                    R.string.progress_accuracy,
                    Modifier.weight(1f),
                )
                Stat("${progress.streakDays}", R.string.progress_streak, Modifier.weight(1f))
            }
            WeekChart(progress.week)
            if (progress.weakTopics.isNotEmpty()) SectionTitle(stringResource(R.string.progress_weak))
            progress.weakTopics.forEach {
                ListRow(stringResource(it.label), { open(Routes.topic(it.name)) }, icon = it.icon)
            }
            if (mode == UserMode.PRO && progress.risks.isNotEmpty()) RiskMap(progress.risks) { open(Routes.article(it)) }
        }
    }
}

@Composable
private fun Stat(value: String, label: Int, modifier: Modifier) {
    LexCard(modifier) {
        Text(value, style = MaterialTheme.typography.headlineMedium)
        Text(stringResource(label), color = LexColors.InkSoft, style = MaterialTheme.typography.bodyMedium)
    }
}

private val days = listOf(
    R.string.day_mon,
    R.string.day_tue,
    R.string.day_wed,
    R.string.day_thu,
    R.string.day_fri,
    R.string.day_sat,
    R.string.day_sun,
)

@Composable
private fun WeekChart(values: List<Int>) {
    val max = values.max().coerceAtLeast(1)
    LexCard(Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.progress_week), style = MaterialTheme.typography.titleMedium)
        Text(
            stringResource(R.string.progress_week_unit),
            color = LexColors.InkSoft,
            style = MaterialTheme.typography.bodySmall,
        )
        Row(Modifier.fillMaxWidth().padding(top = 16.dp), verticalAlignment = Alignment.Bottom) {
            values.forEach { value ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("$value", style = MaterialTheme.typography.labelMedium)
                    Box(
                        Modifier
                            .padding(top = 4.dp)
                            .width(22.dp)
                            .height((110f * value / max).dp)
                            .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                            .background(LexColors.Primary),
                    )
                }
            }
        }
        HorizontalDivider(color = LexColors.Line)
        Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
            days.forEach { day ->
                Text(
                    stringResource(day),
                    Modifier.weight(1f),
                    color = LexColors.InkSoft,
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }
    }
}

private class RiskLook(val label: Int, val color: Color, val icon: Int)

private fun look(level: RiskLevel): RiskLook = when (level) {
    RiskLevel.LOW -> RiskLook(R.string.risk_low, LexColors.Good, R.drawable.ic_shield)
    RiskLevel.MEDIUM -> RiskLook(R.string.risk_medium, LexColors.Warning, R.drawable.ic_info)
    RiskLevel.HIGH -> RiskLook(R.string.risk_high, LexColors.Bad, R.drawable.ic_alert)
}

@Composable
private fun RiskMap(risks: List<ArticleRisk>, openArticle: (String) -> Unit) {
    val laws = LocalLaws.current ?: return
    SectionTitle(stringResource(R.string.risk_title))
    LexCard(Modifier.fillMaxWidth()) {
        Text(
            stringResource(R.string.risk_text),
            color = LexColors.InkSoft,
            style = MaterialTheme.typography.bodySmall,
        )
        risks.forEach { risk -> RiskRow(risk) }
    }
    risks.filter { it.level == RiskLevel.HIGH }.forEach {
        val article = laws.article(it.articleId) ?: return@forEach
        ListRow(
            stringResource(R.string.article_heading, article.number),
            { openArticle(it.articleId) },
            icon = R.drawable.ic_book,
            subtitle = article.heading,
        )
    }
}

@Composable
private fun RiskRow(risk: ArticleRisk) {
    val article = LocalLaws.current?.article(risk.articleId) ?: return
    val look = look(risk.level)
    Column(Modifier.padding(top = 14.dp).semantics(mergeDescendants = true) {}, Arrangement.spacedBy(6.dp)) {
        Text(
            article.act.short(isRussian()) + " · " +
                stringResource(R.string.source_article, article.number),
            style = MaterialTheme.typography.titleSmall,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f).height(8.dp).clip(CircleShape).background(LexColors.Field)) {
                Box(
                    Modifier
                        .fillMaxWidth(risk.mistakesPercent / 100f)
                        .height(8.dp)
                        .clip(CircleShape)
                        .background(look.color),
                )
            }
            Text(
                stringResource(R.string.percent, risk.mistakesPercent),
                Modifier.width(44.dp),
                textAlign = TextAlign.End,
                style = MaterialTheme.typography.labelMedium,
            )
            Icon(painterResource(look.icon), null, Modifier.size(18.dp), tint = look.color)
            Text(stringResource(look.label), Modifier.width(72.dp), style = MaterialTheme.typography.labelMedium)
        }
    }
}
