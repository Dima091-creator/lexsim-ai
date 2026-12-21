package uz.lexsim.app.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import uz.lexsim.app.AppViewModel
import uz.lexsim.app.R
import uz.lexsim.app.ui.LocalNotice
import uz.lexsim.app.ui.components.EmptyState
import uz.lexsim.app.ui.components.ListRow
import uz.lexsim.app.ui.components.PrimaryButton
import uz.lexsim.app.ui.components.ScreenColumn
import uz.lexsim.app.ui.components.TopBar

@Composable
fun FavoritesScreen(viewModel: AppViewModel, onBack: () -> Unit, onOpen: (String) -> Unit) {
    Column {
        TopBar(stringResource(R.string.favorites_title), onBack)
        ScreenColumn {
            if (viewModel.favorites.isEmpty()) {
                EmptyState(
                    R.drawable.ic_bookmark,
                    stringResource(R.string.favorites_empty_title),
                    stringResource(R.string.favorites_empty_text),
                )
            }
            viewModel.favorites.forEach { id ->
                val chat = viewModel.chatOf(id) ?: return@forEach
                val exchange = chat.exchanges.first { it.id == id }
                ListRow(
                    title = exchange.question,
                    subtitle = dateAndTime(exchange.askedAt),
                    icon = R.drawable.ic_bookmark_filled,
                    onClick = { onOpen(chat.id) },
                )
            }
        }
    }
}

@Composable
fun DocumentsScreen(onBack: () -> Unit) {
    val notice = LocalNotice.current
    val soon = stringResource(R.string.notice_soon)
    Column {
        TopBar(stringResource(R.string.documents_title), onBack)
        ScreenColumn {
            EmptyState(
                R.drawable.ic_analysis,
                stringResource(R.string.documents_empty_title),
                stringResource(R.string.documents_empty_text),
            ) { PrimaryButton(stringResource(R.string.documents_button), { notice(soon) }) }
        }
    }
}

@Composable
fun NotificationsScreen(onBack: () -> Unit) {
    Column {
        TopBar(stringResource(R.string.home_notifications), onBack)
        ScreenColumn {
            EmptyState(
                R.drawable.ic_bell,
                stringResource(R.string.notifications_empty_title),
                stringResource(R.string.notifications_empty_text),
            )
        }
    }
}
