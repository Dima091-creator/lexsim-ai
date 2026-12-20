package uz.lexsim.app.ui.screens

import android.content.Intent
import androidx.compose.foundation.layout.Column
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
fun ProfileScreen(settings: UserSettings, updateSettings: UpdateSettings, open: (String) -> Unit) {
    val context = LocalContext.current
    Column {
        TopBar(stringResource(R.string.profile_title))
        ScreenColumn {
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
            ListRow(stringResource(R.string.documents_title), { open(Routes.DOCUMENTS) }, icon = R.drawable.ic_document)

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
