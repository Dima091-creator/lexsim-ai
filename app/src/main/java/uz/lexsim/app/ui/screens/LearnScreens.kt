package uz.lexsim.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import uz.lexsim.app.R
import uz.lexsim.app.data.Course
import uz.lexsim.app.data.DemoData
import uz.lexsim.app.data.Lesson
import uz.lexsim.app.data.LocalProgress
import uz.lexsim.app.data.ProgressSummary
import uz.lexsim.app.data.Topic
import uz.lexsim.app.settings.UserMode
import uz.lexsim.app.settings.UserSettings
import uz.lexsim.app.ui.Routes
import uz.lexsim.app.ui.components.DemoNote
import uz.lexsim.app.ui.components.IconTile
import uz.lexsim.app.ui.components.LexCard
import uz.lexsim.app.ui.components.ListRow
import uz.lexsim.app.ui.components.PrimaryButton
import uz.lexsim.app.ui.components.ProgressLine
import uz.lexsim.app.ui.components.ScreenColumn
import uz.lexsim.app.ui.components.SecondaryButton
import uz.lexsim.app.ui.components.SectionTitle
import uz.lexsim.app.ui.components.SourceCard
import uz.lexsim.app.ui.components.TopBar
import uz.lexsim.app.ui.theme.LexColors
import uz.lexsim.app.voice.VoiceController

@Composable
fun LearnScreen(settings: UserSettings, open: (String) -> Unit) {
    val courses = DemoData.coursesFor(settings.mode, settings.topics)
    val progress = LocalProgress.current.summary
    val (mine, others) = courses.partition { it.topic in settings.topics || it.audience == settings.mode && settings.topics.isEmpty() }
    Column {
        TopBar(stringResource(R.string.learn_title))
        ScreenColumn {
            Text(
                stringResource(R.string.learn_subtitle),
                color = LexColors.InkSoft,
                style = MaterialTheme.typography.bodyLarge,
            )
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
                StatCard("${progress.streakDays}", stringResource(R.string.learn_streak), R.drawable.ic_flame, Modifier.weight(1f))
                StatCard("${progress.lessons}", stringResource(R.string.learn_done), R.drawable.ic_check, Modifier.weight(1f))
            }
            if (settings.topics.isNotEmpty()) SectionTitle(stringResource(R.string.learn_your_topics))
            mine.forEach { CourseCard(it) { open(Routes.course(it.id)) } }
            if (others.isNotEmpty()) {
                SectionTitle(stringResource(R.string.learn_other_topics))
                others.forEach { CourseCard(it) { open(Routes.course(it.id)) } }
            }
            SectionTitle(stringResource(R.string.learn_badges))
            Badges(progress)
        }
    }
}

@Composable
private fun StatCard(value: String, label: String, icon: Int, modifier: Modifier) {
    LexCard(modifier, padding = PaddingValues(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            IconTile(icon, 40.dp)
            Text(value, style = MaterialTheme.typography.titleLarge)
        }
        Text(
            label,
            Modifier.padding(top = 6.dp),
            color = LexColors.InkSoft,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Badges(progress: ProgressSummary) {
    FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
        listOf(
            R.string.badge_first_lesson to (progress.lessons > 0),
            R.string.badge_three_days to (progress.streakDays >= 3),
            R.string.badge_first_case to (progress.cases > 0),
        ).forEach { (badge, earned) ->
            LexCard(Modifier.alpha(if (earned) 1f else 0.45f), padding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(painterResource(R.drawable.ic_award), null, Modifier.size(20.dp), tint = LexColors.Primary)
                    Text(stringResource(badge), style = MaterialTheme.typography.titleSmall)
                }
            }
        }
    }
}

@Composable
private fun CourseCard(course: Course, onClick: () -> Unit) {
    val done = completedIn(course)
    LexCard(Modifier.fillMaxWidth(), onClick = onClick, padding = PaddingValues(14.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            IconTile(course.topic.icon)
            Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                Text(stringResource(course.title), style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(course.description),
                    color = LexColors.InkSoft,
                    style = MaterialTheme.typography.bodySmall,
                )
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

@Composable
fun CourseScreen(courseId: String, onBack: () -> Unit, open: (String) -> Unit) {
    val course = DemoData.course(courseId)
    Column {
        TopBar(stringResource(course.title), onBack)
        ScreenColumn {
            Text(
                stringResource(course.description),
                color = LexColors.InkSoft,
                style = MaterialTheme.typography.bodyLarge,
            )
            ProgressLine(completedIn(course), course.lessons.size)
            course.lessons.forEachIndexed { index, lesson -> LessonRow(course, index, lesson, open) }
        }
    }
}

@Composable
private fun LessonRow(course: Course, index: Int, lesson: Lesson, open: (String) -> Unit) {
    val minutes = stringResource(R.string.minutes, lesson.minutes)
    val progress = LocalProgress.current
    val done = progress.isDone(lesson.id)
    val isNext = course.lessons.firstOrNull { !progress.isDone(it.id) } == lesson
    val state = when {
        lesson.isPremium -> stringResource(R.string.lesson_locked)
        done -> stringResource(R.string.lesson_completed)
        !lesson.isReady -> stringResource(R.string.lesson_soon)
        isNext -> stringResource(R.string.lesson_current)
        else -> null
    }
    ListRow(
        title = "${index + 1}. " + stringResource(lesson.title),
        subtitle = listOfNotNull(minutes, state).joinToString(" · "),
        icon = when {
            lesson.isPremium -> R.drawable.ic_lock
            done -> R.drawable.ic_check
            else -> R.drawable.ic_lesson
        },
        onClick = {
            open(if (lesson.isPremium) Routes.SUBSCRIPTION else Routes.lesson(course.id, lesson.id))
        },
    )
}

@Composable
fun LessonScreen(
    courseId: String,
    lessonId: String,
    voice: VoiceController,
    onBack: () -> Unit,
    openArticle: (String) -> Unit,
) {
    val lesson = DemoData.course(courseId).lessons.first { it.id == lessonId }
    val progress = LocalProgress.current
    val paragraphs = lesson.paragraphs.map { stringResource(it) }
    Column {
        TopBar(stringResource(lesson.title), onBack)
        ScreenColumn {
            if (!lesson.isReady) {
                LexCard(Modifier.fillMaxWidth(), color = LexColors.PrimarySoft) {
                    Text(stringResource(R.string.lesson_text_soon), style = MaterialTheme.typography.bodyLarge)
                }
            } else if (paragraphs.isNotEmpty()) {
                SecondaryButton(
                    stringResource(R.string.voice_listen),
                    { voice.speak(paragraphs.joinToString("\n")) },
                    icon = R.drawable.ic_sound,
                )
                LexCard(Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        paragraphs.forEach { Text(it, style = MaterialTheme.typography.bodyLarge) }
                    }
                }
            }
            lesson.articleIds.forEach { SourceCard(it, openArticle) }
            if (lesson.caseId != null) {
                SectionTitle(stringResource(R.string.lesson_situation))
                CaseCard(DemoData.case(lesson.caseId), openArticle)
            }
            if (lesson.isReady) {
                val done = progress.isDone(lesson.id)
                PrimaryButton(
                    stringResource(if (done) R.string.lesson_completed else R.string.lesson_finish),
                    { progress.lessonDone(lesson.id) },
                    enabled = !done,
                )
            }
            DemoNote()
        }
    }
}

@Composable
fun completedIn(course: Course): Int {
    val progress = LocalProgress.current
    return course.lessons.count { progress.isDone(it.id) }
}

@Composable
fun TopicScreen(topic: Topic, onBack: () -> Unit, open: (String) -> Unit, onAsk: () -> Unit) {
    Column {
        TopBar(stringResource(topic.label), onBack)
        ScreenColumn {
            PrimaryButton(stringResource(R.string.topic_ask), onAsk)
            SectionTitle(stringResource(R.string.topic_courses))
            DemoData.courses
                .filter { it.topic == topic && it.audience == UserMode.CITIZEN }
                .forEach { CourseCard(it) { open(Routes.course(it.id)) } }
            SectionTitle(stringResource(R.string.topic_situations))
            val cases = DemoData.cases.filter { it.topic == topic }
            if (cases.isEmpty()) {
                Text(
                    stringResource(R.string.topic_no_situations),
                    color = LexColors.InkSoft,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            cases.forEach { case ->
                ListRow(
                    title = stringResource(case.question),
                    icon = R.drawable.ic_cases,
                    onClick = { open(Routes.cases(case.id)) },
                )
            }
        }
    }
}
