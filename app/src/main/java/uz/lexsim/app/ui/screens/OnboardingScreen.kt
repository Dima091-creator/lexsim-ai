package uz.lexsim.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import uz.lexsim.app.R
import uz.lexsim.app.data.Topic
import uz.lexsim.app.settings.AppLanguage
import uz.lexsim.app.settings.UserMode
import uz.lexsim.app.settings.UserSettings
import uz.lexsim.app.ui.UpdateSettings
import uz.lexsim.app.ui.components.IconTile
import uz.lexsim.app.ui.components.LogoMark
import uz.lexsim.app.ui.components.PrimaryButton
import uz.lexsim.app.ui.components.ProgressLine
import uz.lexsim.app.ui.components.ScreenColumn
import uz.lexsim.app.ui.theme.LexColors

private const val STEPS = 3

@Composable
fun OnboardingScreen(settings: UserSettings, updateSettings: UpdateSettings) {
    var step by rememberSaveable { mutableIntStateOf(1) }
    val finish = { updateSettings { it.copy(onboardingDone = true) } }
    BackHandler(step > 1) { step-- }

    Column(
        Modifier.fillMaxSize().background(LexColors.Background).safeDrawingPadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        ScreenColumn(Modifier.weight(1f), maxWidth = 520.dp) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                LogoMark(44.dp)
                Text(
                    stringResource(R.string.app_name),
                    Modifier.weight(1f).padding(start = 12.dp),
                    style = MaterialTheme.typography.titleLarge,
                )
                TextButton(onClick = finish) { Text(stringResource(R.string.action_skip)) }
            }
            ProgressLine(step, STEPS)
            Text(
                stringResource(R.string.onboarding_step, step, STEPS),
                color = LexColors.InkSoft,
                style = MaterialTheme.typography.bodySmall,
            )
            when (step) {
                1 -> LanguageStep(settings, updateSettings)
                2 -> ModeStep(settings, updateSettings)
                else -> TopicsStep(settings, updateSettings)
            }
        }
        Column(
            Modifier.widthIn(max = 520.dp).padding(horizontal = 16.dp, vertical = 12.dp),
            Arrangement.spacedBy(8.dp),
            Alignment.CenterHorizontally,
        ) {
            PrimaryButton(
                stringResource(if (step < STEPS) R.string.action_next else R.string.action_start),
                onClick = { if (step < STEPS) step++ else finish() },
            )
            Text(
                stringResource(R.string.onboarding_change_later),
                color = LexColors.InkSoft,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun StepHeader(title: String, text: String) {
    Column(Modifier.padding(vertical = 8.dp), Arrangement.spacedBy(6.dp)) {
        Text(title, style = MaterialTheme.typography.headlineMedium)
        Text(text, color = LexColors.InkSoft, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun LanguageStep(settings: UserSettings, updateSettings: UpdateSettings) {
    StepHeader(
        stringResource(R.string.onboarding_language_title),
        stringResource(R.string.onboarding_language_text),
    )
    LanguageChoice(settings.language) { language -> updateSettings { it.copy(language = language) } }
}

@Composable
private fun ModeStep(settings: UserSettings, updateSettings: UpdateSettings) {
    StepHeader(stringResource(R.string.onboarding_mode_title), stringResource(R.string.onboarding_mode_text))
    ModeChoice(settings.mode) { mode -> updateSettings { it.copy(mode = mode) } }
}

@Composable
private fun TopicsStep(settings: UserSettings, updateSettings: UpdateSettings) {
    StepHeader(stringResource(R.string.onboarding_topics_title), stringResource(R.string.onboarding_topics_text))
    TopicsChoice(settings.topics) { topics -> updateSettings { it.copy(topics = topics) } }
}

@Composable
fun LanguageChoice(current: AppLanguage, onSelect: (AppLanguage) -> Unit) {
    Column(Modifier.selectableGroup(), Arrangement.spacedBy(10.dp)) {
        ChoiceRow(stringResource(R.string.language_uz), null, R.drawable.ic_globe, current == AppLanguage.UZ) {
            onSelect(AppLanguage.UZ)
        }
        ChoiceRow(stringResource(R.string.language_ru), null, R.drawable.ic_globe, current == AppLanguage.RU) {
            onSelect(AppLanguage.RU)
        }
    }
}

@Composable
fun ModeChoice(current: UserMode, onSelect: (UserMode) -> Unit) {
    Column(Modifier.selectableGroup(), Arrangement.spacedBy(10.dp)) {
        ChoiceRow(
            stringResource(R.string.mode_citizen_title),
            stringResource(R.string.mode_citizen_text),
            R.drawable.ic_shield,
            current == UserMode.CITIZEN,
        ) { onSelect(UserMode.CITIZEN) }
        ChoiceRow(
            stringResource(R.string.mode_pro_title),
            stringResource(R.string.mode_pro_text),
            R.drawable.ic_scale,
            current == UserMode.PRO,
        ) { onSelect(UserMode.PRO) }
    }
}

@Composable
fun TopicsChoice(selected: Set<Topic>, onChange: (Set<Topic>) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Topic.entries.forEach { topic ->
            val on = topic in selected
            ChoiceSurface(
                on,
                Modifier.toggleable(on, role = Role.Checkbox) {
                    onChange(if (on) selected - topic else selected + topic)
                },
            ) { ChoiceContent(stringResource(topic.label), null, topic.icon, on) }
        }
    }
}

@Composable
private fun ChoiceRow(title: String, text: String?, icon: Int, selected: Boolean, onSelect: () -> Unit) {
    ChoiceSurface(selected, Modifier.selectable(selected, role = Role.RadioButton, onClick = onSelect)) {
        ChoiceContent(title, text, icon, selected)
    }
}

@Composable
private fun ChoiceSurface(selected: Boolean, interaction: Modifier, content: @Composable () -> Unit) {
    val shape = MaterialTheme.shapes.medium
    Surface(
        Modifier.fillMaxWidth().clip(shape).then(interaction),
        shape = shape,
        color = LexColors.Surface,
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) LexColors.Primary else LexColors.Line),
        content = content,
    )
}

@Composable
private fun ChoiceContent(title: String, text: String?, icon: Int, selected: Boolean) {
    Row(Modifier.padding(12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        IconTile(icon)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (text != null) {
                Text(text, color = LexColors.InkSoft, style = MaterialTheme.typography.bodyMedium)
            }
        }
        if (selected) {
            Icon(painterResource(R.drawable.ic_check), null, Modifier.size(24.dp), tint = LexColors.Primary)
        }
    }
}
