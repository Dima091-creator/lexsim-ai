package uz.lexsim.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import uz.lexsim.app.R
import uz.lexsim.app.data.DemoData
import uz.lexsim.app.data.LocalProgress
import uz.lexsim.app.data.Topic
import uz.lexsim.app.settings.AppLanguage
import uz.lexsim.app.settings.UserMode
import uz.lexsim.app.settings.UserSettings
import uz.lexsim.app.ui.Routes
import uz.lexsim.app.ui.Tab
import uz.lexsim.app.ui.UpdateSettings
import uz.lexsim.app.ui.components.IconTile
import uz.lexsim.app.ui.components.LexCard
import uz.lexsim.app.ui.components.ListenButton
import uz.lexsim.app.ui.components.LogoMark
import uz.lexsim.app.ui.components.MicButton
import uz.lexsim.app.ui.components.ProgressLine
import uz.lexsim.app.ui.components.SamarkandSilhouette
import uz.lexsim.app.ui.components.ScreenColumn
import uz.lexsim.app.ui.components.SectionTitle
import uz.lexsim.app.ui.components.Tag
import uz.lexsim.app.ui.theme.LexColors
import uz.lexsim.app.voice.Recordings
import uz.lexsim.app.voice.VoiceController

private const val TWO_COLUMNS_WIDTH_DP = 960

/** Ширина с поправкой на размер шрифта, ниже которой три плитки в ряд не помещаются. */
private const val CRAMPED_WIDTH_DP = 350

@Composable
fun HomeScreen(
    settings: UserSettings,
    updateSettings: UpdateSettings,
    voice: VoiceController,
    onAsk: () -> Unit,
    open: (String) -> Unit,
    openTab: (Tab) -> Unit,
) {
    val wide = LocalConfiguration.current.screenWidthDp >= TWO_COLUMNS_WIDTH_DP
    ScreenColumn(maxWidth = if (wide) 1200.dp else 720.dp) {
        Header(settings.language, { language -> updateSettings { it.copy(language = language) } }, open)
        if (wide) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(24.dp)) {
                Column(Modifier.weight(1f), Arrangement.spacedBy(12.dp)) { Assistant(settings.language, voice, onAsk) }
                Column(Modifier.weight(1f), Arrangement.spacedBy(12.dp)) { Content(settings, open, openTab) }
            }
        } else {
            Assistant(settings.language, voice, onAsk)
            Content(settings, open, openTab)
        }
    }
}

@Composable
private fun Header(language: AppLanguage, onLanguage: (AppLanguage) -> Unit, open: (String) -> Unit) {
    // На узком экране с крупным шрифтом подзаголовок уходит под логотип.
    val cramped = isCramped()
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(if (cramped) 6.dp else 10.dp), Alignment.CenterVertically) {
        LogoMark(if (cramped) 36.dp else 48.dp)
        Column(Modifier.weight(1f)) {
            val name = stringResource(R.string.app_name)
            val brand = name.substringBefore(' ')
            Text(
                buildAnnotatedString {
                    append(brand)
                    withStyle(SpanStyle(color = LexColors.Primary)) { append(name.removePrefix(brand)) }
                },
                maxLines = 1,
                softWrap = false,
                autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = 20.sp),
                style = MaterialTheme.typography.titleLarge,
            )
            if (!cramped) Tagline()
        }
        LanguageSwitch(language, onLanguage)
        IconButton({ open(Routes.NOTIFICATIONS) }) {
            Icon(painterResource(R.drawable.ic_bell), stringResource(R.string.home_notifications), tint = LexColors.Ink)
        }
    }
    if (cramped) Tagline()
}

@Composable
private fun Tagline() {
    Text(
        stringResource(R.string.app_tagline),
        color = LexColors.InkSoft,
        style = MaterialTheme.typography.labelMedium,
    )
}

@Composable
private fun isCramped(): Boolean {
    val configuration = LocalConfiguration.current
    return configuration.screenWidthDp / configuration.fontScale < CRAMPED_WIDTH_DP
}

@Composable
internal fun LanguageSwitch(current: AppLanguage, onSelect: (AppLanguage) -> Unit) {
    val description = stringResource(R.string.language_switch_description)
    Row(
        Modifier
            .clip(CircleShape)
            .background(LexColors.Surface)
            .selectableGroup()
            .semantics { contentDescription = description }
            .padding(3.dp),
    ) {
        listOf(AppLanguage.UZ, AppLanguage.RU).forEach { language ->
            val selected = language == current
            Box(
                Modifier
                    .clip(CircleShape)
                    .background(if (selected) LexColors.Primary else LexColors.Surface)
                    .selectable(selected, role = Role.RadioButton) { onSelect(language) }
                    .heightIn(min = 42.dp)
                    .padding(horizontal = 9.dp),
                Alignment.Center,
            ) {
                Text(
                    language.name,
                    color = if (selected) LexColors.Surface else LexColors.InkSoft,
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }
    }
}

@Composable
private fun Assistant(language: AppLanguage, voice: VoiceController, onAsk: () -> Unit) {
    val greeting = stringResource(R.string.home_greeting_title)
    val text = stringResource(R.string.home_greeting_text)
    val assets = LocalContext.current.assets
    val recording = remember(language) {
        if (language == AppLanguage.UZ) Recordings(assets).find(Recordings.GREETING_UZ) else null
    }
    Box(Modifier.fillMaxWidth()) {
        SamarkandSilhouette(Modifier.align(Alignment.TopEnd).width(230.dp).height(126.dp))
        Column(Modifier.padding(top = 84.dp), Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                OnlineBadge()
                ListenButton { voice.speak("$greeting $text", recording) }
            }
            Text(
                greeting,
                Modifier.semantics { heading() },
                style = MaterialTheme.typography.headlineSmall,
            )
            Text(
                text,
                color = LexColors.InkSoft,
                style = MaterialTheme.typography.bodyLarge,
            )
        }
    }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        MicButton(stringResource(R.string.home_speak), enabled = !voice.isActive, onClick = onAsk)
        Text(
            stringResource(R.string.home_speak),
            color = LexColors.Navy,
            style = MaterialTheme.typography.titleMedium,
        )
    }
}

@Composable
private fun OnlineBadge() {
    Row(
        Modifier.clip(CircleShape).background(LexColors.Surface).padding(horizontal = 14.dp, vertical = 8.dp),
        Arrangement.spacedBy(6.dp),
        Alignment.CenterVertically,
    ) {
        Icon(painterResource(R.drawable.ic_assistant), null, Modifier.size(18.dp), tint = LexColors.Primary)
        Text(stringResource(R.string.home_assistant_name), style = MaterialTheme.typography.titleSmall)
        OnlineDot()
        Text(
            stringResource(R.string.home_assistant_online),
            color = LexColors.InkSoft,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
fun OnlineDot() {
    Box(Modifier.size(8.dp).clip(CircleShape).background(LexColors.Good))
}

@Composable
private fun Content(settings: UserSettings, open: (String) -> Unit, openTab: (Tab) -> Unit) {
    ContinueLesson(settings, open)
    if (settings.mode == UserMode.CITIZEN) {
        SectionTitle(stringResource(R.string.home_topics))
        Tiles(Topic.entries.map { TileData(it.label, it.icon) { open(Routes.topic(it.name)) } })
    } else {
        SectionTitle(stringResource(R.string.home_tools))
        Tiles(
            listOf(
                TileData(R.string.tile_cases, R.drawable.ic_cases) { open(Routes.cases(DemoData.cases.first().id)) },
                TileData(R.string.tile_laws, R.drawable.ic_book) { openTab(Tab.LAWS) },
                TileData(R.string.tile_documents, R.drawable.ic_analysis) { open(Routes.DOCUMENTS) },
                TileData(R.string.tile_learning, R.drawable.ic_learn) { openTab(Tab.LEARN) },
                TileData(R.string.tile_favorites, R.drawable.ic_bookmark) { open(Routes.FAVORITES) },
                TileData(R.string.tile_analytics, R.drawable.ic_chart) { open(Routes.PROGRESS) },
            ),
        )
    }
    SituationOfTheDay(open)
}

@Composable
private fun ContinueLesson(settings: UserSettings, open: (String) -> Unit) {
    val courses = DemoData.coursesFor(settings.mode, settings.topics)
    val progress = LocalProgress.current
    val next = courses.map { course -> course to course.lessons.find { it.isReady && !it.isPremium && !progress.isDone(it.id) } }
        .filter { it.second != null }
    // Начатый курс важнее нового.
    val (course, lesson) = next.find { (course, _) -> course.lessons.any { progress.isDone(it.id) } } ?: next.firstOrNull() ?: return
    if (lesson == null) return
    val done = completedIn(course)
    LexCard(
        Modifier.fillMaxWidth(),
        onClick = { open(Routes.lesson(course.id, lesson.id)) },
        padding = PaddingValues(14.dp),
    ) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            IconTile(R.drawable.ic_lesson, tint = LexColors.Surface, color = LexColors.Primary)
            Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                Text(
                    stringResource(R.string.home_continue),
                    color = LexColors.InkSoft,
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(stringResource(lesson.title), style = MaterialTheme.typography.titleMedium)
            }
        }
        Row(Modifier.padding(top = 12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            ProgressLine(done, course.lessons.size, Modifier.weight(1f))
            Text(
                stringResource(R.string.progress_of, done, course.lessons.size),
                color = LexColors.InkSoft,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

private class TileData(val label: Int, val icon: Int, val onClick: () -> Unit)

@Composable
private fun Tiles(tiles: List<TileData>) {
    val columns = if (isCramped()) 2 else 3
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        tiles.chunked(columns).forEach { row ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), Arrangement.spacedBy(10.dp)) {
                row.forEach { tile ->
                    LexCard(
                        Modifier.weight(1f).fillMaxHeight(),
                        onClick = tile.onClick,
                        padding = PaddingValues(horizontal = 6.dp, vertical = 14.dp),
                    ) {
                        Column(
                            Modifier.fillMaxWidth(),
                            Arrangement.spacedBy(8.dp),
                            Alignment.CenterHorizontally,
                        ) {
                            IconTile(tile.icon)
                            Text(
                                stringResource(tile.label),
                                textAlign = TextAlign.Center,
                                style = MaterialTheme.typography.titleSmall,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SituationOfTheDay(open: (String) -> Unit) {
    val case = DemoData.cases[(LocalDate.now().toEpochDay() % DemoData.cases.size).toInt()]
    SectionTitle(stringResource(R.string.home_situation))
    LexCard(Modifier.fillMaxWidth(), onClick = { open(Routes.cases(case.id)) }) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Tag(stringResource(case.topic.label))
            Text(
                stringResource(R.string.home_situation_hint),
                color = LexColors.InkSoft,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        Text(
            stringResource(case.question),
            Modifier.padding(top = 10.dp),
            style = MaterialTheme.typography.bodyLarge,
        )
    }
}
