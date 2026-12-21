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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import uz.lexsim.app.AppViewModel
import uz.lexsim.app.R
import uz.lexsim.app.Rating
import uz.lexsim.app.ai.AnswerKind
import uz.lexsim.app.ai.LawAnswer
import uz.lexsim.app.chat.AnswerText
import uz.lexsim.app.chat.Exchange
import uz.lexsim.app.settings.UserMode
import uz.lexsim.app.ui.LocalLaws
import uz.lexsim.app.ui.LocalNotice
import uz.lexsim.app.ui.Routes
import uz.lexsim.app.ui.components.ListRow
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
                    ConversationList(viewModel, viewModel.conversationId, viewModel::openConversation)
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
private fun ConversationList(viewModel: AppViewModel, current: String?, onOpen: (String?) -> Unit) {
    SecondaryButton(stringResource(R.string.chat_new), { onOpen(null) }, icon = R.drawable.ic_plus)
    viewModel.chats.forEach {
        ListRow(
            title = it.exchanges.first().question,
            subtitle = dateAndTime(it.exchanges.last().askedAt),
            icon = R.drawable.ic_chat,
            selected = it.id == current,
            trailing = null,
            onClick = { onOpen(it.id) },
        )
    }
}

internal fun dateAndTime(millis: Long): String = format(millis, "dd.MM.yyyy, HH:mm")

private fun format(millis: Long, pattern: String): String =
    Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern(pattern))

@Composable
fun HistoryScreen(viewModel: AppViewModel, onBack: () -> Unit, onOpen: (String?) -> Unit) {
    Column {
        TopBar(stringResource(R.string.chat_history), onBack)
        ScreenColumn { ConversationList(viewModel, current = null, onOpen) }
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
    val exchanges = viewModel.exchangesIn(id)
    val scroll = rememberScrollState()
    var lastQuestion by remember { mutableIntStateOf(0) }
    LaunchedEffect(id, exchanges.size, exchanges.lastOrNull()?.answer) {
        // Ответ бывает длиннее экрана, читать его начинают с вопроса.
        withFrameNanos {}
        if (exchanges.isNotEmpty()) scroll.animateScrollTo(lastQuestion)
    }
    Column(modifier.fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
        ChatHeader(onHistory)
        Box(Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll), Alignment.TopCenter) {
            Column(
                Modifier.widthIn(max = 760.dp).padding(horizontal = 12.dp, vertical = 12.dp),
                Arrangement.spacedBy(12.dp),
            ) {
                FromMadina { Text(stringResource(R.string.chat_greeting), style = MaterialTheme.typography.bodyLarge) }
                exchanges.forEachIndexed { index, exchange ->
                    val place = if (index == exchanges.lastIndex) {
                        Modifier.onGloballyPositioned { lastQuestion = it.positionInParent().y.toInt() }
                    } else {
                        Modifier
                    }
                    Question(exchange.question, format(exchange.askedAt, "HH:mm"), place)
                    FromMadina {
                        when (val answer = exchange.answer) {
                            null -> Searching()
                            else -> Answer(exchange, answer, mode, viewModel, voice, openArticle)
                        }
                    }
                }
            }
        }
        Text(
            stringResource(R.string.chat_disclaimer),
            Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            color = LexColors.InkSoft,
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.labelSmall,
        )
        if (viewModel.checkingSpeech) {
            Text(stringResource(R.string.chat_check_speech), style = MaterialTheme.typography.bodySmall)
        } else if (viewModel.canUndoCorrection) {
            TextButton(onClick = viewModel::undoCorrection) {
                Text(stringResource(R.string.chat_undo_speech))
            }
        }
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
private fun Question(text: String, time: String, modifier: Modifier) {
    Row(modifier.fillMaxWidth(), Arrangement.End) {
        Spacer(Modifier.width(48.dp))
        Surface(
            Modifier.weight(1f, fill = false).widthIn(max = 520.dp),
            shape = RoundedCornerShape(18.dp, 4.dp, 18.dp, 18.dp),
            color = LexColors.Primary,
            contentColor = Color.White,
        ) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), horizontalAlignment = Alignment.End) {
                Text(text, style = MaterialTheme.typography.bodyLarge)
                Text(time, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
private fun Searching() {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
        Text(stringResource(R.string.chat_searching), style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun Answer(
    exchange: Exchange,
    answer: LawAnswer,
    mode: UserMode,
    viewModel: AppViewModel,
    voice: VoiceController,
    openArticle: (String) -> Unit,
) {
    val context = LocalContext.current
    val laws = LocalLaws.current
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        when (answer.kind) {
            AnswerKind.ADVICE -> {
                Text(
                    AnswerText(context, answer, laws).adviceNotice(),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(answer.right, style = MaterialTheme.typography.bodyLarge)
            }
            AnswerKind.NOT_FOUND -> Text(stringResource(R.string.chat_no_answer), style = MaterialTheme.typography.bodyLarge)
            AnswerKind.ARTICLES, AnswerKind.RATE_LIMITED, AnswerKind.UNAVAILABLE ->
                Text(AnswerText(context, answer, null).forListening(), style = MaterialTheme.typography.bodyLarge)
            AnswerKind.ANSWER, AnswerKind.LOCAL -> {
                AnswerTitle(if (answer.kind == AnswerKind.LOCAL) R.string.chat_local_summary else R.string.chat_right)
                Text(answer.right, style = MaterialTheme.typography.bodyLarge)
                if (answer.steps.isNotEmpty()) AnswerTitle(R.string.chat_steps)
                answer.steps.forEachIndexed { index, step -> Step(index + 1, step) }
                if (answer.where.isNotEmpty()) {
                    AnswerTitle(R.string.chat_where)
                    Text(answer.where, style = MaterialTheme.typography.bodyLarge)
                }
                // Юристу нужен сам текст нормы рядом с объяснением.
                if (mode == UserMode.PRO) Norm(answer.sources.first())
            }
        }
        answer.sources.forEach { SourceCard(it, openArticle) }
        if (!viewModel.isAnswering && answer.kind in listOf(AnswerKind.RATE_LIMITED, AnswerKind.UNAVAILABLE, AnswerKind.ARTICLES)) {
            SecondaryButton(stringResource(R.string.chat_retry), { viewModel.retry(exchange.id) })
        }
        SecondaryButton(
            stringResource(R.string.voice_listen),
            { voice.speak(AnswerText(context, answer, laws).forListening(), russian = answer.russian) },
            icon = R.drawable.ic_sound,
        )
        if (answer.kind in listOf(AnswerKind.ANSWER, AnswerKind.ADVICE) || answer.sources.isNotEmpty()) {
            AnswerActions(exchange, answer, viewModel)
        }
    }
}

@Composable
private fun Norm(uid: String) {
    val laws = LocalLaws.current ?: return
    val article = remember(uid, laws) { laws.article(uid) } ?: return
    AnswerTitle(R.string.chat_norm)
    Text(
        article.body,
        maxLines = 8,
        overflow = TextOverflow.Ellipsis,
        style = MaterialTheme.typography.bodyMedium,
    )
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
private fun AnswerActions(exchange: Exchange, answer: LawAnswer, viewModel: AppViewModel) {
    val context = LocalContext.current
    val notice = LocalNotice.current
    val laws = LocalLaws.current
    val copied = stringResource(R.string.notice_copied)
    val text = { AnswerText(context, answer, laws).forSharing(exchange.question) }
    val rating = viewModel.ratings[exchange.id]
    val saved = exchange.id in viewModel.favorites
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        ActionIcon(
            if (rating == Rating.LIKE) R.drawable.ic_like_filled else R.drawable.ic_like,
            R.string.chat_like,
            rating == Rating.LIKE,
        ) {
            viewModel.rate(exchange.id, Rating.LIKE)
        }
        ActionIcon(
            if (rating == Rating.DISLIKE) R.drawable.ic_dislike_filled else R.drawable.ic_dislike,
            R.string.chat_dislike,
            rating == Rating.DISLIKE,
        ) {
            viewModel.rate(exchange.id, Rating.DISLIKE)
        }
        ActionIcon(R.drawable.ic_copy, R.string.chat_copy) {
            context.getSystemService(ClipboardManager::class.java)
                .setPrimaryClip(ClipData.newPlainText(null, text()))
            // Начиная с Android 13 система сама показывает, что текст скопирован.
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) notice(copied)
        }
        ActionIcon(R.drawable.ic_share, R.string.chat_share) { share(context, text()) }
        ActionIcon(
            if (saved) R.drawable.ic_bookmark_filled else R.drawable.ic_bookmark,
            if (saved) R.string.chat_saved else R.string.chat_save,
            saved,
        ) { viewModel.toggleFavorite(exchange.id) }
    }
}

private fun share(context: Context, text: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    context.startActivity(Intent.createChooser(send, null))
}

@Composable
private fun ActionIcon(@DrawableRes icon: Int, description: Int, active: Boolean? = null, onClick: () -> Unit) {
    IconButton(onClick, Modifier.size(44.dp).semantics { if (active != null) selected = active }) {
        Icon(
            painterResource(icon),
            stringResource(description),
            Modifier.size(22.dp),
            tint = if (active == true) LexColors.Primary else LexColors.InkSoft,
        )
    }
}

@Composable
private fun InputBar(viewModel: AppViewModel, voice: VoiceController, onAsk: () -> Unit) {
    val text = viewModel.draft
    val notice = LocalNotice.current
    val soon = stringResource(R.string.notice_soon)
    val description = stringResource(R.string.chat_input_description)
    val focus = LocalFocusManager.current
    val send = {
        viewModel.sendDraft()
        // Открытая клавиатура закрыла бы ответ.
        focus.clearFocus()
    }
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
                val free = if (ready) !viewModel.isAnswering else microphoneFree
                FilledIconButton(
                    onClick = { if (ready) send() else onAsk() },
                    enabled = free,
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
