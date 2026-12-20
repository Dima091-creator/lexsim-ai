package uz.lexsim.app.ui.screens

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import uz.lexsim.app.R
import uz.lexsim.app.data.Act
import uz.lexsim.app.data.ActType
import uz.lexsim.app.data.DemoData
import uz.lexsim.app.settings.AppLanguage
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
import uz.lexsim.app.ui.isTwoPane
import uz.lexsim.app.ui.theme.LexColors

@Composable
fun LawsScreen(open: (String) -> Unit) {
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    if (!isTwoPane()) {
        ActList(selected = null, onOpen = { open(Routes.act(it)) })
        return
    }
    Row(Modifier.fillMaxSize()) {
        Box(Modifier.width(360.dp)) { ActList(selected) { selected = it } }
        Box(Modifier.weight(1f)) {
            val id = selected
            if (id == null) {
                EmptyState(R.drawable.ic_book, stringResource(R.string.laws_pick), stringResource(R.string.laws_explain))
            } else {
                ScreenColumn { ActContent(DemoData.act(id), showTitle = true) { open(Routes.article(it)) } }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ActList(selected: String?, onOpen: (String) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var type by rememberSaveable { mutableStateOf<ActType?>(null) }
    val found = DemoData.acts.filter { (type == null || it.type == type) && matches(it, query) }
    Column {
        TopBar(stringResource(R.string.laws_title))
        ScreenColumn {
            Text(
                stringResource(R.string.laws_explain),
                color = LexColors.InkSoft,
                style = MaterialTheme.typography.bodyMedium,
            )
            SearchField(query) { query = it }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TypeChip(R.string.laws_filter_all, type == null) { type = null }
                TypeChip(R.string.laws_filter_codes, type == ActType.CODE) { type = ActType.CODE }
                TypeChip(R.string.laws_filter_laws, type == ActType.LAW) { type = ActType.LAW }
            }
            found.forEach { act ->
                ListRow(
                    title = stringResource(act.title),
                    subtitle = actNumberAndDate(act),
                    icon = if (act.type == ActType.CODE) R.drawable.ic_scale else R.drawable.ic_book,
                    selected = act.id == selected,
                    onClick = { onOpen(act.id) },
                )
            }
            if (found.isEmpty()) {
                Text(stringResource(R.string.laws_empty), style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

@Composable
private fun matches(act: Act, query: String): Boolean {
    val words = listOf(stringResource(act.title), act.number?.let { stringResource(it) }.orEmpty()) +
        act.articles.flatMap { listOf(it.number, stringResource(it.title)) }
    return matchesQuery(words, query)
}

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
    val act = DemoData.act(actId)
    Column {
        TopBar(stringResource(act.title), onBack)
        ScreenColumn { ActContent(act, showTitle = false, openArticle) }
    }
}

@Composable
private fun ColumnScope.ActContent(act: Act, showTitle: Boolean, openArticle: (String) -> Unit) {
    if (showTitle) Text(stringResource(act.title), style = MaterialTheme.typography.titleLarge)
    Text(actNumberAndDate(act), color = LexColors.InkSoft, style = MaterialTheme.typography.bodyLarge)
    LexUzButton(act)
    SectionTitle(stringResource(R.string.act_articles))
    act.articles.forEach { article ->
        ListRow(
            title = stringResource(R.string.article_heading, article.number),
            subtitle = stringResource(article.title),
            onClick = { openArticle(article.id) },
        )
    }
    if (act.articles.isEmpty()) {
        Text(
            stringResource(R.string.act_articles_empty),
            color = LexColors.InkSoft,
            style = MaterialTheme.typography.bodyLarge,
        )
    }
}

@Composable
fun ArticleScreen(articleId: String, onBack: () -> Unit) {
    val act = DemoData.actOf(articleId)
    val article = DemoData.article(articleId)
    Column {
        TopBar(stringResource(R.string.article_heading, article.number), onBack)
        ScreenColumn {
            Text(stringResource(article.title), style = MaterialTheme.typography.titleLarge)
            Text(
                stringResource(act.title) + " · " + actNumberAndDate(act),
                color = LexColors.InkSoft,
                style = MaterialTheme.typography.bodyMedium,
            )
            LexCard(Modifier.fillMaxWidth()) {
                Text(stringResource(article.text), style = MaterialTheme.typography.bodyLarge)
            }
            DemoNote(stringResource(R.string.article_excerpt))
            LexUzButton(act)
        }
    }
}

@Composable
private fun LexUzButton(act: Act) {
    val context = LocalContext.current
    val uzbek = LocalConfiguration.current.locales[0].language == AppLanguage.UZ.tag
    val url = if (uzbek) "https://lex.uz/uz/docs/${act.lexIdUz}" else "https://lex.uz/ru/docs/${act.lexIdRu}"
    SecondaryButton(
        stringResource(R.string.act_open_lex),
        onClick = {
            try {
                context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
            } catch (_: ActivityNotFoundException) {
                // На устройстве нет браузера: открывать нечем.
            }
        },
        icon = R.drawable.ic_globe,
    )
}
