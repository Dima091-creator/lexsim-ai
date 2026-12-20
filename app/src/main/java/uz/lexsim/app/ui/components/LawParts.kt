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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import uz.lexsim.app.R
import uz.lexsim.app.law.LawAct
import uz.lexsim.app.ui.LocalLaws
import uz.lexsim.app.ui.isRussian
import uz.lexsim.app.ui.theme.LexColors

/** Номер и дата акта. У кодекса показан номер закона, которым он утверждён, если он известен. */
@Composable
fun actNumberAndDate(act: LawAct): String {
    val date = act.adopted.split('-').reversed().joinToString(".")
    val number = act.number.ifEmpty { act.approvedBy }
    return if (number.isEmpty()) stringResource(R.string.source_date, date) else stringResource(R.string.source_number_date, number, date)
}

/** Карточка источника под ответом. Открывает текст статьи. */
@Composable
fun SourceCard(uid: String, onOpen: (String) -> Unit, modifier: Modifier = Modifier) {
    val laws = LocalLaws.current ?: return
    val article = remember(uid, laws) { laws.article(uid) } ?: return
    LexCard(
        modifier.fillMaxWidth(),
        onClick = { onOpen(uid) },
        color = LexColors.PrimarySoft,
        padding = PaddingValues(12.dp),
    ) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            Icon(painterResource(R.drawable.ic_book), null, Modifier.size(24.dp), tint = LexColors.Primary)
            Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                Text(
                    stringResource(R.string.source_title, article.act.short(isRussian())),
                    color = LexColors.PrimaryDark,
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    stringResource(R.string.source_article, article.number) + " · " + actNumberAndDate(article.act),
                    color = LexColors.InkSoft,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Icon(painterResource(R.drawable.ic_next), null, Modifier.size(20.dp), tint = LexColors.Primary)
        }
    }
}
