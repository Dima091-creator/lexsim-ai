package uz.lexsim.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import uz.lexsim.app.R
import uz.lexsim.app.data.CaseOption
import uz.lexsim.app.data.DemoData
import uz.lexsim.app.data.LegalCase
import uz.lexsim.app.data.LocalProgress
import uz.lexsim.app.data.ProgressSummary
import uz.lexsim.app.settings.UserMode
import uz.lexsim.app.ui.components.DemoNote
import uz.lexsim.app.ui.components.LexCard
import uz.lexsim.app.ui.components.PrimaryButton
import uz.lexsim.app.ui.components.ProgressLine
import uz.lexsim.app.ui.components.ScreenColumn
import uz.lexsim.app.ui.components.SecondaryButton
import uz.lexsim.app.ui.components.SectionTitle
import uz.lexsim.app.ui.components.SourceCard
import uz.lexsim.app.ui.components.Tag
import uz.lexsim.app.ui.components.TopBar
import uz.lexsim.app.ui.theme.LexColors

@Composable
fun CasesScreen(caseId: String, mode: UserMode, onBack: () -> Unit, openArticle: (String) -> Unit) {
    var index by rememberSaveable { mutableIntStateOf(DemoData.cases.indexOfFirst { it.id == caseId }.coerceAtLeast(0)) }
    val case = DemoData.cases[index]
    val progress = LocalProgress.current.summary
    Column {
        TopBar(
            stringResource(if (mode == UserMode.PRO) R.string.cases_title_pro else R.string.cases_title_citizen),
            onBack,
        )
        // Ключ возвращает прокрутку к началу, когда открывается следующая ситуация.
        key(case.id) {
            ScreenColumn {
                LexCard(Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), Arrangement.SpaceBetween) {
                        Text(stringResource(R.string.cases_week), style = MaterialTheme.typography.titleSmall)
                        Text(
                            stringResource(R.string.progress_of, progress.casesThisWeek, ProgressSummary.WEEK_GOAL),
                            color = LexColors.InkSoft,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    ProgressLine(progress.casesThisWeek, ProgressSummary.WEEK_GOAL)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Tag(stringResource(R.string.cases_number, index + 1))
                    Tag(stringResource(case.topic.label))
                }
                CaseCard(case, openArticle, onNext = { index = (index + 1) % DemoData.cases.size })
                DemoNote()
            }
        }
    }
}

/** Ситуация с вариантами ответа. Используется в тренажёре и в конце урока. */
@Composable
fun CaseCard(case: LegalCase, openArticle: (String) -> Unit, onNext: (() -> Unit)? = null) {
    var choice by rememberSaveable(case.id) { mutableIntStateOf(-1) }
    var checked by rememberSaveable(case.id) { mutableStateOf(false) }
    val progress = LocalProgress.current
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        LexCard(Modifier.fillMaxWidth()) {
            Text(stringResource(case.question), style = MaterialTheme.typography.titleMedium)
            Column(Modifier.padding(top = 14.dp).selectableGroup(), Arrangement.spacedBy(8.dp)) {
                case.options.forEachIndexed { index, option ->
                    OptionRow(index, stringResource(option.text), index == choice, enabled = !checked) { choice = index }
                }
            }
        }
        if (!checked) {
            PrimaryButton(stringResource(R.string.cases_check), {
                checked = true
                progress.caseSolved(case.id, case.options[choice].isLawful)
            }, enabled = choice >= 0)
        } else {
            SectionTitle(stringResource(R.string.cases_review))
            case.options.forEachIndexed { index, option -> Review(index, option, index == choice) }
            case.articleIds.forEach { SourceCard(it, openArticle) }
            if (onNext != null) PrimaryButton(stringResource(R.string.cases_next), onNext)
            SecondaryButton(
                stringResource(R.string.cases_retry),
                {
                    checked = false
                    choice = -1
                },
            )
        }
    }
}

private fun letter(index: Int): String = ('A' + index).toString()

@Composable
private fun Letter(index: Int, color: Color, ink: Color) {
    Box(Modifier.size(32.dp).clip(CircleShape).background(color), Alignment.Center) {
        Text(letter(index), color = ink, style = MaterialTheme.typography.titleSmall)
    }
}

@Composable
private fun OptionRow(index: Int, text: String, selected: Boolean, enabled: Boolean, onSelect: () -> Unit) {
    val shape = MaterialTheme.shapes.small
    Surface(
        Modifier.fillMaxWidth().clip(shape).selectable(selected, enabled, Role.RadioButton, onClick = onSelect),
        shape = shape,
        color = if (selected) LexColors.PrimarySoft else LexColors.Field,
        contentColor = LexColors.Ink,
        border = if (selected) BorderStroke(2.dp, LexColors.Primary) else null,
    ) {
        Row(Modifier.padding(12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            if (selected) {
                Letter(index, LexColors.Primary, Color.White)
            } else {
                Letter(index, LexColors.Surface, LexColors.Navy)
            }
            Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
private fun Review(index: Int, option: CaseOption, chosen: Boolean) {
    val ink = if (option.isLawful) LexColors.Good else LexColors.Bad
    LexCard(
        Modifier.fillMaxWidth(),
        color = if (option.isLawful) LexColors.GoodSoft else LexColors.BadSoft,
    ) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            Letter(index, LexColors.Surface, LexColors.Navy)
            Icon(
                painterResource(if (option.isLawful) R.drawable.ic_shield else R.drawable.ic_alert),
                null,
                Modifier.size(20.dp),
                tint = ink,
            )
            Text(
                stringResource(if (option.isLawful) R.string.cases_lawful else R.string.cases_risky),
                Modifier.weight(1f),
                color = ink,
                style = MaterialTheme.typography.titleSmall,
            )
            if (chosen) Tag(stringResource(R.string.cases_your_choice), LexColors.Surface)
        }
        Text(
            stringResource(option.result),
            Modifier.padding(top = 8.dp),
            style = MaterialTheme.typography.bodyLarge,
        )
    }
}
