package uz.lexsim.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import uz.lexsim.app.R
import uz.lexsim.app.data.Act
import uz.lexsim.app.data.DemoData
import uz.lexsim.app.ui.theme.LexColors

@Composable
fun actNumberAndDate(act: Act): String = act.number
    ?.let { stringResource(R.string.source_number_date, stringResource(it), act.date) }
    ?: stringResource(R.string.source_date, act.date)

/** Карточка источника под ответом. Открывает текст статьи. */
@Composable
fun SourceCard(articleId: String, onOpen: (String) -> Unit, modifier: Modifier = Modifier) {
    val act = DemoData.actOf(articleId)
    val article = DemoData.article(articleId)
    LexCard(
        modifier.fillMaxWidth(),
        onClick = { onOpen(articleId) },
        color = LexColors.PrimarySoft,
        padding = PaddingValues(12.dp),
    ) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            Icon(painterResource(R.drawable.ic_book), null, Modifier.size(24.dp), tint = LexColors.Primary)
            Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                Text(
                    stringResource(R.string.source_title, stringResource(act.shortTitle)),
                    color = LexColors.PrimaryDark,
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    stringResource(R.string.source_article, article.number) + " · " + actNumberAndDate(act),
                    color = LexColors.InkSoft,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Icon(painterResource(R.drawable.ic_next), null, Modifier.size(20.dp), tint = LexColors.Primary)
        }
    }
}
