package uz.lexsim.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import uz.lexsim.app.R
import uz.lexsim.app.ui.LocalNotice
import uz.lexsim.app.ui.components.LexCard
import uz.lexsim.app.ui.components.PrimaryButton
import uz.lexsim.app.ui.components.ScreenColumn
import uz.lexsim.app.ui.components.Tag
import uz.lexsim.app.ui.components.TopBar
import uz.lexsim.app.ui.theme.LexColors

/** Цен здесь нет намеренно: они придут из базы, когда появится оплата. */
@Composable
fun SubscriptionScreen(onBack: () -> Unit) {
    val notice = LocalNotice.current
    val notReady = stringResource(R.string.subscription_not_ready)
    Column {
        TopBar(stringResource(R.string.subscription_title), onBack)
        ScreenColumn {
            Text(stringResource(R.string.subscription_headline), style = MaterialTheme.typography.headlineMedium)
            Text(
                stringResource(R.string.subscription_text),
                color = LexColors.InkSoft,
                style = MaterialTheme.typography.bodyLarge,
            )
            Plan(
                R.string.subscription_free,
                listOf(R.string.subscription_free_1, R.string.subscription_free_2, R.string.subscription_free_3),
                current = true,
            )
            Plan(
                R.string.subscription_paid,
                listOf(R.string.subscription_paid_1, R.string.subscription_paid_2, R.string.subscription_paid_3),
                current = false,
            )
            PrimaryButton(stringResource(R.string.subscription_button), { notice(notReady) })
            Text(notReady, color = LexColors.InkSoft, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun Plan(title: Int, features: List<Int>, current: Boolean) {
    LexCard(Modifier.fillMaxWidth(), color = if (current) LexColors.Surface else LexColors.PrimarySoft) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Text(stringResource(title), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            if (current) Tag(stringResource(R.string.subscription_current))
        }
        features.forEach {
            Row(Modifier.padding(top = 12.dp), Arrangement.spacedBy(10.dp)) {
                Icon(painterResource(R.drawable.ic_check), null, Modifier.size(22.dp), tint = LexColors.Primary)
                Text(stringResource(it), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}
