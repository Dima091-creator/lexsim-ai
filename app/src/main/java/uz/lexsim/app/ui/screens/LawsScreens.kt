package uz.lexsim.app.ui.screens

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import uz.lexsim.app.R
import uz.lexsim.app.law.Found
import uz.lexsim.app.law.LawAct
import uz.lexsim.app.law.LawArticle
import uz.lexsim.app.ui.LocalLaws
import uz.lexsim.app.ui.Routes
import uz.lexsim.app.ui.components.DemoNote
import uz.lexsim.app.ui.components.EmptyState
import uz.lexsim.app.ui.components.LexCard
import uz.lexsim.app.ui.components.ListRow
import uz.lexsim.app.ui.components.ScreenColumn
import uz.lexsim.app.ui.components.SecondaryButton
import uz.lexsim.app.ui.components.SectionTitle
import uz.lexsim.app.ui.components.TopBar
import uz.lexsim.app.ui.components.actNumberAndDate
import uz.lexsim.app.ui.isRussian
import uz.lexsim.app.ui.isTwoPane
import uz.lexsim.app.ui.theme.LexColors

@Composable
fun LawsScreen(open: (String) -> Unit) {
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    if (!isTwoPane()) {
        ActList(selected = null, { open(Routes.act(it)) }) { open(Routes.article(it)) }
        return
    }
    Row(Modifier.fillMaxSize()) {
        Box(Modifier.width(360.dp)) { ActList(selected, { selected = it }) { open(Routes.article(it)) } }
        Box(Modifier.weight(1f)) {
            val id = selected
            if (id == null) {
                EmptyState(R.drawable.ic_book, stringResource(R.string.laws_pick), stringResource(R.string.laws_explain))
            } else {
                ActContent(id, header = { ActTitle(it) }) { open(Routes.article(it)) }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ActList(selected: String?, onOpen: (String) -> Unit, openArticle: (String) -> Unit) {
    val laws = LocalLaws.current
    val russian = isRussian()
    var query by rememberSaveable { mutableStateOf("") }
    var codes by rememberSaveable { mutableStateOf<Boolean?>(null) }
    val acts = laws?.acts.orEmpty().filter { (codes == null || codes == it.isCode) && matches(it, query) }
    val articles by produceState(emptyList<LawArticle>(), laws, query) {
        value = emptyList()
        if (laws == null || query.trim().length < 3) return@produceState
        delay(300)
        value = withContext(Dispatchers.IO) { laws.search(query, limit = 10).map(Found::article) }
    }
    Column {
        TopBar(stringResource(R.string.laws_title))
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Text(
                    stringResource(R.string.laws_explain),
                    color = LexColors.InkSoft,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            item { SearchField(query) { query = it } }
            item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TypeChip(R.string.laws_filter_all, codes == null) { codes = null }
                    TypeChip(R.string.laws_filter_codes, codes == true) { codes = true }
                    TypeChip(R.string.laws_filter_laws, codes == false) { codes = false }
                }
            }
            items(acts, key = LawAct::lex) { act ->
                ListRow(
                    title = act.title(russian),
                    subtitle = actNumberAndDate(act),
                    icon = if (act.isCode) R.drawable.ic_book else R.drawable.ic_document,
                    selected = act.lex == selected,
                    onClick = { onOpen(act.lex) },
                )
            }
            if (articles.isNotEmpty()) item { SectionTitle(stringResource(R.string.laws_found_articles)) }
            items(articles, key = LawArticle::uid) { article ->
                ListRow(
                    title = stringResource(R.string.article_heading, article.number) + " · " + article.act.short(russian),
                    subtitle = article.heading,
                    onClick = { openArticle(article.uid) },
                )
            }
            if (laws != null && acts.isEmpty() && articles.isEmpty()) {
                item { Text(stringResource(R.string.laws_empty), style = MaterialTheme.typography.bodyLarge) }
            }
        }
    }
}

private val LawAct.isCode: Boolean get() = kind != "Qonun"

private fun matches(act: LawAct, query: String): Boolean =
    matchesQuery(listOf(act.titleRu, act.titleUz, act.shortRu, act.shortUz, act.number, act.approvedBy), query)

/** Ищет все слова запроса. Разные апострофы в узбекских словах считает одинаковыми. */
internal fun matchesQuery(texts: List<String>, query: String): Boolean {
    val haystack = normalize(texts.joinToString(" "))
    return normalize(query).split(' ').all { it in haystack }
}

private fun normalize(text: String): String =
    text.trim().lowercase().replace(Regex("[\u2018\u2019\u02BB\u02BC`\u00B4]"), "'").replace(Regex("\\s+"), " ")

@Composable
private fun SearchField(query: String, onChange: (String) -> Unit) {
    TextField(
        value = query,
        onValueChange = onChange,
        modifier = Modifier.fillMaxWidth(),
        placeholder = { Text(stringResource(R.string.laws_search_hint)) },
        leadingIcon = { Icon(painterResource(R.drawable.ic_search), null, tint = LexColors.InkSoft) },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton({ onChange("") }) {
                    Icon(painterResource(R.drawable.ic_close), stringResource(R.string.laws_search_clear))
                }
            }
        },
        singleLine = true,
        shape = RoundedCornerShape(18.dp),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = LexColors.Surface,
            unfocusedContainerColor = LexColors.Surface,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
        ),
    )
}

@Composable
private fun TypeChip(label: Int, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(stringResource(label)) },
        shape = CircleShape,
        colors = FilterChipDefaults.filterChipColors(
            containerColor = LexColors.Surface,
            labelColor = LexColors.Ink,
            selectedContainerColor = LexColors.Primary,
            selectedLabelColor = Color.White,
        ),
    )
}

@Composable
fun ActScreen(actId: String, onBack: () -> Unit, openArticle: (String) -> Unit) {
    val act = LocalLaws.current?.act(actId)
    Column {
        TopBar(act?.short(isRussian()).orEmpty(), onBack)
        ActContent(actId, header = { ActTitle(it) }, openArticle)
    }
}

@Composable
private fun ActTitle(act: LawAct) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(act.title(isRussian()), style = MaterialTheme.typography.titleLarge)
        Text(actNumberAndDate(act), color = LexColors.InkSoft, style = MaterialTheme.typography.bodyLarge)
        LexUzButton(act.url)
        SectionTitle(stringResource(R.string.act_articles))
    }
}

/** В кодексе сотни статей, поэтому строки создаются только для видимой части списка. */
@Composable
private fun ActContent(actId: String, header: @Composable (LawAct) -> Unit, openArticle: (String) -> Unit) {
    val laws = LocalLaws.current ?: return
    val act = laws.act(actId) ?: return
    val articles by produceState(emptyList<LawArticle>(), act) {
        value = emptyList()
        value = withContext(Dispatchers.IO) { laws.articlesOf(act) }
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { header(act) }
        items(articles, key = LawArticle::uid) { article ->
            ListRow(
                title = stringResource(R.string.article_heading, article.number),
                subtitle = article.heading.ifEmpty { article.body.take(90) + "…" },
                onClick = { openArticle(article.uid) },
            )
        }
    }
}

@Composable
fun ArticleScreen(uid: String, onBack: () -> Unit) {
    val laws = LocalLaws.current
    val article = remember(uid, laws) { laws?.article(uid) }
    Column {
        TopBar(article?.let { stringResource(R.string.article_heading, it.number) }.orEmpty(), onBack)
        if (article == null) return@Column
        ScreenColumn {
            if (article.heading.isNotEmpty()) Text(article.heading, style = MaterialTheme.typography.titleLarge)
            Text(
                article.act.title(isRussian()) + " · " + actNumberAndDate(article.act),
                color = LexColors.InkSoft,
                style = MaterialTheme.typography.bodyMedium,
            )
            LexCard(Modifier.fillMaxWidth()) {
                SelectionContainer {
                    Text(article.body.replace("\n", "\n\n"), style = MaterialTheme.typography.bodyLarge)
                }
            }
            DemoNote(stringResource(R.string.article_note))
            LexUzButton(article.url)
        }
    }
}

@Composable
private fun LexUzButton(url: String) {
    val context = LocalContext.current
    SecondaryButton(
        stringResource(R.string.act_open_lex),
        onClick = {
            try {
                context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
            } catch (_: ActivityNotFoundException) {
                // На устройстве нет браузера: открывать нечем.
            }
        },
        icon = R.drawable.ic_external,
    )
}
