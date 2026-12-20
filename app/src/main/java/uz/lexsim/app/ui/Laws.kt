package uz.lexsim.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import uz.lexsim.app.LexSimApplication
import uz.lexsim.app.law.LawBase
import uz.lexsim.app.settings.AppLanguage

/** База законов или `null`, пока она открывается: в первый раз приложение копирует её из APK. */
val LocalLaws = staticCompositionLocalOf<LawBase?> { null }

@Composable
fun rememberLaws(): LawBase? {
    val app = LocalContext.current.applicationContext as LexSimApplication
    val laws by produceState<LawBase?>(null) { value = withContext(Dispatchers.IO) { app.lawBase } }
    return laws
}

@Composable
fun isRussian(): Boolean = LocalConfiguration.current.locales[0].language == AppLanguage.RU.tag
