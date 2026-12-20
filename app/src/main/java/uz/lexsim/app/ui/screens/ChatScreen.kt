package uz.lexsim.app.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import uz.lexsim.app.AppViewModel
import uz.lexsim.app.R
import uz.lexsim.app.Rating
import uz.lexsim.app.SentQuestion
import uz.lexsim.app.data.Conversation
import uz.lexsim.app.data.DemoData
import uz.lexsim.app.settings.UserMode
import uz.lexsim.app.ui.LocalNotice
import uz.lexsim.app.ui.Routes
import uz.lexsim.app.ui.components.DemoNote
import uz.lexsim.app.ui.components.ListRow
import uz.lexsim.app.ui.components.ListenButton
import uz.lexsim.app.ui.components.LogoMark
import uz.lexsim.app.ui.components.ScreenColumn
import uz.lexsim.app.ui.components.SecondaryButton
import uz.lexsim.app.ui.components.SourceCard
import uz.lexsim.app.ui.components.TopBar
import uz.lexsim.app.ui.isTwoPane
import uz.lexsim.app.ui.theme.LexColors
import uz.lexsim.app.voice.VoiceController

@Composable
fun ChatScreen(
    mode: UserMode,
    viewModel: AppViewModel,
    voice: VoiceController,
    onAsk: () -> Unit,
    open: (String) -> Unit,
    openArticle: (String) -> Unit,
) {
    val twoPane = isTwoPane()
    Row(Modifier.fillMaxSize()) {
        if (twoPane) {
            Surface(Modifier.width(300.dp).fillMaxHeight(), color = LexColors.Surface) {
                Column(Modifier.verticalScroll(rememberScrollState()).padding(12.dp), Arrangement.spacedBy(10.dp)) {
                    Text(
                        stringResource(R.string.chat_history),
                        Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                        style = MaterialTheme.typography.titleLarge,
                    )
                    ConversationList(viewModel.conversationId, viewModel::openConversation)
                }
            }
        }
        Dialog(
            mode,
            viewModel,
            voice,
            onAsk,
            if (twoPane) null else ({ open(Routes.HISTORY) }),
            openArticle,
            Modifier.weight(1f),
        )
    }
}

@Composable
private fun ConversationList(current: String?, onOpen: (String?) -> Unit) {
    SecondaryButton(stringResource(R.string.chat_new), { onOpen(null) }, icon = R.drawable.ic_plus)
    DemoData.conversations.forEach {
        ListRow(
            title = stringResource(it.title),
            subtitle = stringResource(it.topic.label) + " · " + it.answeredAt,
            icon = it.topic.icon,
            selected = it.id == current,
            trailing = null,
            onClick = { onOpen(it.id) },
        )
    }
}

@Composable
fun HistoryScreen(onBack: () -> Unit, onOpen: (String?) -> Unit) {
    Column {
        TopBar(stringResource(R.string.chat_history), onBack)
        ScreenColumn { ConversationList(current = null, onOpen) }
    }
}

@Composable
private fun Dialog(
    mode: UserMode,
    viewModel: AppViewModel,
    voice: VoiceController,
    onAsk: () -> Unit,
    onHistory: (() -> Unit)?,
    openArticle: (String) -> Unit,
    modifier: Modifier,
) {
    val id = viewModel.conversationId
    val sent = viewModel.sentIn(id)
    val scroll = rememberScrollState()
    LaunchedEffect(id, sent.size) {
        if (sent.isNotEmpty()) scroll.animateScrollTo(Int.MAX_VALUE)
    }
    Column(modifier.fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
        ChatHeader(onHistory)
        Box(Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll), Alignment.TopCenter) {
            Column(
                Modifier.widthIn(max = 760.dp).padding(horizontal = 12.dp, vertical = 12.dp),
                Arrangement.spacedBy(12.dp),
            ) {
                FromMadina { Text(stringResource(R.string.chat_greeting), style = MaterialTheme.typography.bodyLarge) }
                if (id != null) {
                    val conversation = DemoData.conversation(id)
                    Question(stringResource(conversation.question), conversation.askedAt)
                    FromMadina { Answer(conversation, mode, viewModel, voice, openArticle) }
                }
                sent.forEach { SentPair(it, voice) }
            }
        }
        Text(
            stringResource(R.string.chat_disclaimer),
            Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            color = LexColors.InkSoft,
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.labelSmall,
        )
        InputBar(viewModel, voice, onAsk)
    }
}

@Composable
private fun ChatHeader(onHistory: (() -> Unit)?) {
    Surface(Modifier.fillMaxWidth(), color = LexColors.Surface) {
        Row(
            Modifier.padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            Arrangement.spacedBy(12.dp),
            Alignment.CenterVertically,
        ) {
            LogoMark(44.dp)
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.home_assistant_name), style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    OnlineDot()
                    Text(
                        stringResource(R.string.home_assistant_online),
                        color = LexColors.InkSoft,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            if (onHistory != null) {
                IconButton(onHistory) {
                    Icon(
                        painterResource(R.drawable.ic_history),
                        stringResource(R.string.chat_history),
                        tint = LexColors.Ink,
                    )
                }
            }
        }
    }
}

@Composable
private fun FromMadina(content: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
        LogoMark(32.dp)
        Surface(
            Modifier.weight(1f, fill = false).widthIn(max = 600.dp),
            shape = RoundedCornerShape(4.dp, 18.dp, 18.dp, 18.dp),
            color = LexColors.Surface,
            border = BorderStroke(1.dp, LexColors.Line.copy(alpha = 0.7f)),
        ) {
            Box(Modifier.padding(14.dp)) { content() }
        }
    }
}

@Composable
private fun Question(text: String, time: String) {
    Row(Modifier.fillMaxWidth(), Arrangement.End) {
        Spacer(Modifier.width(48.dp))
        Surface(
            Modifier.weight(1f, fill = false).widthIn(max = 520.dp),
            shape = RoundedCornerShape(18.dp, 4.dp, 18.dp, 18.dp),
            color = LexColors.Primary,
            contentColor = Color.White,
        ) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), horizontalAlignment = Alignment.End) {
                Text(text, style = MaterialTheme.typography.bodyLarge)
                Row(
                    Modifier.padding(top = 4.dp),
                    Arrangement.spacedBy(4.dp),
                    Alignment.CenterVertically,
                ) {
                    Text(time, style = MaterialTheme.typography.labelMedium)
                    Icon(
                        painterResource(R.drawable.ic_check_double),
                        stringResource(R.string.chat_read),
                        Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}

/** Базы ещё нет, поэтому на новый вопрос Мадина честно отвечает отказом. */
@Composable
private fun SentPair(question: SentQuestion, voice: VoiceController) {
    Question(question.text, question.time)
    val answer = stringResource(R.string.chat_no_answer)
    FromMadina {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(answer, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            ListenButton { voice.speak(answer) }
        }
    }
}

@Composable
private fun Answer(
    conversation: Conversation,
    mode: UserMode,
    viewModel: AppViewModel,
    voice: VoiceController,
    openArticle: (String) -> Unit,
) {
    val aloud = answerForListening(conversation, mode)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (mode == UserMode.CITIZEN) {
            AnswerTitle(R.string.chat_right)
            Text(stringResource(conversation.right), style = MaterialTheme.typography.bodyLarge)
        } else {
            AnswerTitle(R.string.chat_norm)
            conversation.articleIds.map(DemoData::article).forEach { article ->
                Text(
                    stringResource(R.string.source_article, article.number) + ". " + stringResource(article.text),
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        }
        AnswerTitle(R.string.chat_steps)
        conversation.steps.forEachIndexed { index, step -> Step(index + 1, stringResource(step)) }
        AnswerTitle(R.string.chat_where)
        Text(stringResource(conversation.where), style = MaterialTheme.typography.bodyLarge)
        conversation.articleIds.forEach { SourceCard(it, openArticle) }
        SecondaryButton(stringResource(R.string.voice_listen), { voice.speak(aloud) }, icon = R.drawable.ic_sound)
        DemoNote()
        AnswerActions(conversation, viewModel)
    }
}

@Composable
private fun AnswerTitle(text: Int) {
    Text(stringResource(text), color = LexColors.PrimaryDark, style = MaterialTheme.typography.titleSmall)
}

@Composable
private fun Step(number: Int, text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(26.dp).clip(CircleShape).background(LexColors.PrimarySoft), Alignment.Center) {
            Text("$number", color = LexColors.PrimaryDark, style = MaterialTheme.typography.titleSmall)
        }
        Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun AnswerActions(conversation: Conversation, viewModel: AppViewModel) {
    val context = LocalContext.current
    val notice = LocalNotice.current
    val copied = stringResource(R.string.notice_copied)
    val text = answerAsText(conversation)
    val rating = viewModel.ratings[conversation.id]
    val saved = conversation.id in viewModel.favorites
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        ActionIcon(R.drawable.ic_like, R.string.chat_like, rating == Rating.LIKE) {
            viewModel.rate(conversation.id, Rating.LIKE)
        }
        ActionIcon(R.drawable.ic_dislike, R.string.chat_dislike, rating == Rating.DISLIKE) {
            viewModel.rate(conversation.id, Rating.DISLIKE)
        }
        ActionIcon(R.drawable.ic_copy, R.string.chat_copy) {
            context.getSystemService(ClipboardManager::class.java)
                .setPrimaryClip(ClipData.newPlainText(null, text))
            // Начиная с Android 13 система сама показывает, что текст скопирован.
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) notice(copied)
        }
        ActionIcon(R.drawable.ic_share, R.string.chat_share) { share(context, text) }
        ActionIcon(
            R.drawable.ic_bookmark,
            if (saved) R.string.chat_saved else R.string.chat_save,
            saved,
        ) { viewModel.toggleFavorite(conversation.id) }
        Spacer(Modifier.weight(1f))
        Text(conversation.answeredAt, color = LexColors.InkSoft, style = MaterialTheme.typography.labelMedium)
    }
}

private fun share(context: Context, text: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    context.startActivity(Intent.createChooser(send, null))
}

/** То же, что на экране, но без служебных пометок: их слышать не нужно. */
@Composable
private fun answerForListening(conversation: Conversation, mode: UserMode): String {
    val main = if (mode == UserMode.CITIZEN) {
        listOf(stringResource(conversation.right))
    } else {
        conversation.articleIds.map(DemoData::article).map {
            stringResource(R.string.source_article, it.number) + ". " + stringResource(it.text)
        }
    }
    val steps = conversation.steps.map { stringResource(it) }
    val sources = conversation.articleIds.map { id ->
        stringResource(DemoData.actOf(id).shortTitle) + ", " +
            stringResource(R.string.source_article, DemoData.article(id).number) + "."
    }
    return (main + steps + stringResource(conversation.where) + sources + stringResource(R.string.chat_disclaimer))
        .joinToString("\n")
}

@Composable
private fun answerAsText(conversation: Conversation): String {
    val sources = conversation.articleIds.map { id ->
        stringResource(R.string.source_title, stringResource(DemoData.actOf(id).shortTitle)) + ", " +
            stringResource(R.string.source_article, DemoData.article(id).number)
    }
    val steps = conversation.steps.mapIndexed { index, step -> "${index + 1}. " + stringResource(step) }
    return (
        listOf(stringResource(conversation.question), stringResource(conversation.right)) + steps +
            stringResource(conversation.where) + sources + stringResource(R.string.demo_note) +
            stringResource(R.string.chat_disclaimer)
        ).joinToString("\n")
}

@Composable
private fun ActionIcon(@DrawableRes icon: Int, description: Int, active: Boolean = false, onClick: () -> Unit) {
    IconButton(onClick, Modifier.size(44.dp)) {
        Icon(
            painterResource(icon),
            stringResource(description),
            Modifier.size(22.dp),
            tint = if (active) LexColors.Primary else LexColors.InkSoft,
        )
    }
}

@Composable
private fun InputBar(viewModel: AppViewModel, voice: VoiceController, onAsk: () -> Unit) {
    val text = viewModel.draft
    val answer = stringResource(R.string.chat_no_answer)
    val notice = LocalNotice.current
    val soon = stringResource(R.string.notice_soon)
    val description = stringResource(R.string.chat_input_description)
    val send = { if (viewModel.sendDraft()) voice.speak(answer) }
    val microphoneFree = !voice.phase.isInput
    Surface(Modifier.fillMaxWidth(), color = LexColors.Surface) {
        Box(contentAlignment = Alignment.Center) {
            Row(
                Modifier.widthIn(max = 760.dp).padding(horizontal = 4.dp, vertical = 8.dp),
                Arrangement.spacedBy(4.dp),
                Alignment.CenterVertically,
            ) {
                IconButton({ notice(soon) }, Modifier.size(48.dp)) {
                    Icon(
                        painterResource(R.drawable.ic_attach),
                        stringResource(R.string.chat_attach),
                        tint = LexColors.InkSoft,
                    )
                }
                TextField(
                    value = text,
                    onValueChange = viewModel::edit,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).semantics { contentDescription = description },
                    placeholder = { Text(stringResource(R.string.chat_input_hint)) },
                    trailingIcon = if (text.isBlank()) {
                        null
                    } else {
                        {
                            // Надиктованное можно дополнить голосом, не стирая.
                            IconButton(onAsk, enabled = microphoneFree) {
                                Icon(
                                    painterResource(R.drawable.ic_mic),
                                    stringResource(R.string.chat_mic),
                                    tint = LexColors.Primary,
                                )
                            }
                        }
                    },
                    maxLines = 5,
                    shape = RoundedCornerShape(24.dp),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Send,
                    ),
                    keyboardActions = KeyboardActions(onSend = { send() }),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = LexColors.Field,
                        unfocusedContainerColor = LexColors.Field,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                    ),
                )
                val ready = text.isNotBlank()
                FilledIconButton(
                    onClick = { if (ready) send() else onAsk() },
                    enabled = ready || microphoneFree,
                    modifier = Modifier.padding(horizontal = 4.dp).size(52.dp),
                ) {
                    Icon(
                        painterResource(if (ready) R.drawable.ic_send else R.drawable.ic_mic),
                        stringResource(if (ready) R.string.chat_send else R.string.chat_mic),
                        Modifier.size(26.dp),
                    )
                }
            }
        }
    }
}
