package uz.lexsim.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import uz.lexsim.app.R
import uz.lexsim.app.settings.AppLanguage
import uz.lexsim.app.settings.DemoMethod
import uz.lexsim.app.ui.UpdateSettings
import uz.lexsim.app.ui.components.*
import uz.lexsim.app.ui.theme.LexColors

@Composable
internal fun DemoMethod.label() = when (this) {
    DemoMethod.ONE_ID -> "OneID"
    DemoMethod.MY_ID -> "MyID"
    DemoMethod.GOOGLE -> "Google"
    DemoMethod.PHONE -> stringResource(R.string.login_phone)
}

@Composable
fun LoginScreen(language: AppLanguage, updateSettings: UpdateSettings) {
    var phone by rememberSaveable { mutableStateOf(false) }
    val enter: (DemoMethod) -> Unit = { method -> updateSettings { it.copy(demoMethod = method) } }
    BackHandler(phone) { phone = false }
    ScreenColumn(Modifier.safeDrawingPadding(), maxWidth = 480.dp) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            LogoMark()
            LanguageSwitch(language) { choice -> updateSettings { it.copy(language = choice) } }
        }
        LexCard(Modifier.fillMaxWidth(), color = LexColors.PrimarySoft, padding = PaddingValues(0.dp)) {
            Text(
                stringResource(R.string.login_title),
                Modifier.padding(start = 20.dp, top = 20.dp, end = 20.dp),
                style = MaterialTheme.typography.headlineMedium,
                color = LexColors.PrimaryDark,
            )
            SamarkandSilhouette(Modifier.fillMaxWidth().height(100.dp))
        }
        if (phone) {
            TopBar(stringResource(R.string.login_phone), { phone = false })
            PhoneLogin { enter(DemoMethod.PHONE) }
        } else {
            SectionTitle(stringResource(R.string.login_choose))
            DemoMethod.entries.forEach { method ->
                val icon = when (method) {
                    DemoMethod.ONE_ID -> R.drawable.ic_shield
                    DemoMethod.MY_ID -> R.drawable.ic_user
                    DemoMethod.GOOGLE -> R.drawable.ic_globe
                    DemoMethod.PHONE -> R.drawable.ic_phone
                }
                ListRow(method.label(), {
                    if (method == DemoMethod.PHONE) phone = true else enter(method)
                }, icon = icon)
            }
        }
        DemoNote(stringResource(R.string.login_note))
    }
}

@Composable
private fun PhoneLogin(enter: () -> Unit) {
    var digits by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }
    val keyboard = KeyboardOptions(keyboardType = KeyboardType.Number)
    OutlinedTextField(
        digits,
        { value -> digits = value.filter { it in '0'..'9' }.removePrefixIfFull().take(9) },
        Modifier.fillMaxWidth(),
        label = { Text(stringResource(R.string.login_number)) },
        prefix = { Text("+998 ") },
        placeholder = { Text("00 000 00 00") },
        keyboardOptions = keyboard,
        singleLine = true,
    )
    OutlinedTextField(
        code,
        { value ->
            code = value.filter { it in '0'..'9' }.take(4)
            error = false
        },
        Modifier.fillMaxWidth(),
        label = { Text(stringResource(R.string.login_code)) },
        supportingText = { Text(stringResource(if (error) R.string.login_error else R.string.login_hint)) },
        isError = error,
        keyboardOptions = keyboard,
        singleLine = true,
    )
    PrimaryButton(
        stringResource(R.string.login_submit),
        { if (code == "1234") enter() else error = true },
        enabled = digits.length == 9 && code.length == 4,
    )
}

private fun String.removePrefixIfFull() = if (length == 12) removePrefix("998") else this
