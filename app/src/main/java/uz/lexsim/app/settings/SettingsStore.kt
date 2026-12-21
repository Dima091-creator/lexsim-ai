package uz.lexsim.app.settings

import android.content.Context
import androidx.core.content.edit
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import uz.lexsim.app.data.Topic

/** Настройки человека на этом устройстве. На Этапе 3 добавится копия в облаке. */
class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val state = MutableStateFlow(read())

    val settings: StateFlow<UserSettings> = state.asStateFlow()

    fun update(change: (UserSettings) -> UserSettings) {
        val next = change(state.value)
        prefs.edit {
            putString(LANGUAGE, next.language.name)
            putString(MODE, next.mode.name)
            putStringSet(TOPICS, next.topics.map { it.name }.toSet())
            putBoolean(ONBOARDING_DONE, next.onboardingDone)
            putString(DEMO_METHOD, next.demoMethod?.name)
            putBoolean(CLOUD_UZBEK, next.cloudUzbek)
        }
        state.value = next
    }

    private fun read(): UserSettings = UserSettings(
        language = AppLanguage.entries.find { it.name == prefs.getString(LANGUAGE, null) }
            ?: deviceLanguage(),
        mode = UserMode.entries.find { it.name == prefs.getString(MODE, null) } ?: UserMode.CITIZEN,
        topics = prefs.getStringSet(TOPICS, emptySet()).orEmpty()
            .mapNotNull { name -> Topic.entries.find { it.name == name } }
            .toSet(),
        onboardingDone = prefs.getBoolean(ONBOARDING_DONE, false),
        demoMethod = DemoMethod.entries.find { it.name == prefs.getString(DEMO_METHOD, null) },
        cloudUzbek = prefs.getBoolean(CLOUD_UZBEK, false),
    )

    private fun deviceLanguage(): AppLanguage =
        if (Locale.getDefault().language == AppLanguage.UZ.tag) AppLanguage.UZ else AppLanguage.RU

    private companion object {
        const val LANGUAGE = "language"
        const val MODE = "mode"
        const val TOPICS = "topics"
        const val ONBOARDING_DONE = "onboarding_done"
        const val DEMO_METHOD = "demo_method"
        const val CLOUD_UZBEK = "cloud_uzbek"
    }
}
