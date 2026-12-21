package uz.lexsim.app.settings

import uz.lexsim.app.data.Topic

enum class AppLanguage(val tag: String) { RU("ru"), UZ("uz") }

enum class UserMode { CITIZEN, PRO }

enum class DemoMethod { ONE_ID, MY_ID, GOOGLE, PHONE }

data class UserSettings(
    val language: AppLanguage,
    val mode: UserMode = UserMode.CITIZEN,
    val topics: Set<Topic> = emptySet(),
    val onboardingDone: Boolean = false,
    /** Узбекскую речь распознаёт сервер, а не модель на телефоне. */
    val cloudUzbek: Boolean = false,
    val demoMethod: DemoMethod? = null,
)
