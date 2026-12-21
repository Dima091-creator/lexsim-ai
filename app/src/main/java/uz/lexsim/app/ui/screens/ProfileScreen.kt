package uz.lexsim.app.ui.screens

import android.content.Intent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.TextButton
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import uz.lexsim.app.ui.components.IconTile
import uz.lexsim.app.ui.components.LexCard
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import uz.lexsim.app.R
import uz.lexsim.app.settings.UserMode
import uz.lexsim.app.settings.UserSettings
import uz.lexsim.app.ui.Routes
import uz.lexsim.app.ui.UpdateSettings
import uz.lexsim.app.ui.components.ListRow
import uz.lexsim.app.ui.components.ScreenColumn
import uz.lexsim.app.ui.components.SectionTitle
import uz.lexsim.app.ui.components.TopBar
import uz.lexsim.app.ui.theme.LexColors

private const val VOICE_LAB = "uz.lexsim.app.VOICE_LAB"

@Composable
fun ProfileScreen(settings: UserSettings, open: (String) -> Unit, logout: () -> Unit) {
    Column {
        TopBar(stringResource(R.string.profile_title))
        ScreenColumn {
            LexCard(Modifier.fillMaxWidth(), color = LexColors.PrimarySoft) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    IconTile(R.drawable.ic_user, color = LexColors.Surface)
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.demo_account), style = MaterialTheme.typography.titleMedium)
                        settings.demoMethod?.let { Text(it.label(), style = MaterialTheme.typography.bodyMedium) }
                    }
                    TextButton(onClick = logout) { Text(stringResource(R.string.demo_logout)) }
                }
            }
            ListRow(stringResource(R.string.settings_title), { open(Routes.SETTINGS) }, icon = R.drawable.ic_settings)
            ListRow(
                stringResource(
                    if (settings.mode == UserMode.PRO) R.string.analytics_title else R.string.progress_title,
                ),
                { open(Routes.PROGRESS) },
                icon = R.drawable.ic_chart,
            )
            ListRow(
                stringResource(R.string.subscription_title),
                { open(Routes.SUBSCRIPTION) },
                icon = R.drawable.ic_star,
                subtitle = stringResource(R.string.profile_subscription_value),
            )
            ListRow(stringResource(R.string.favorites_title), { open(Routes.FAVORITES) }, icon = R.drawable.ic_bookmark)
            ListRow(stringResource(R.string.documents_title), { open(Routes.DOCUMENTS) }, icon = R.drawable.ic_analysis)

        }
    }
}

@Composable
fun SettingsScreen(settings: UserSettings, updateSettings: UpdateSettings, back: () -> Unit) {
    val context = LocalContext.current
    Column {
        TopBar(stringResource(R.string.settings_title), back)
        ScreenColumn {
            SectionTitle(stringResource(R.string.profile_language))
            LanguageChoice(settings.language) { language -> updateSettings { it.copy(language = language) } }
            SectionTitle(stringResource(R.string.profile_mode))
            ModeChoice(settings.mode) { mode -> updateSettings { it.copy(mode = mode) } }
            SectionTitle(stringResource(R.string.profile_topics))
            TopicsChoice(settings.topics) { topics -> updateSettings { it.copy(topics = topics) } }

            // Экран замера голоса есть только в отладочной сборке.
            val lab = remember {
                val intent = Intent(VOICE_LAB).setPackage(context.packageName)
                intent.resolveActivityInfo(context.packageManager, 0)?.let { intent to it.loadLabel(context.packageManager) }
            }
            if (lab != null) {
                val (intent, label) = lab
                ListRow(label.toString(), { context.startActivity(intent) }, icon = R.drawable.ic_mic)
            }

            val version = context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
            Text(
                stringResource(R.string.profile_version, version),
                color = LexColors.InkSoft,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}
