package uz.lexsim.app

import android.app.Application
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import uz.lexsim.app.data.Topic
import uz.lexsim.app.ai.AnswerKind
import uz.lexsim.app.ai.LawAnswer
import uz.lexsim.app.chat.Chat
import uz.lexsim.app.chat.ChatHistory
import uz.lexsim.app.chat.ChatStore
import uz.lexsim.app.chat.Exchange
import uz.lexsim.app.settings.AppLanguage
import uz.lexsim.app.settings.DemoMethod
import uz.lexsim.app.settings.SettingsStore
import uz.lexsim.app.settings.UserMode
import uz.lexsim.app.settings.UserSettings

@RunWith(RobolectricTestRunner::class)
class AppStateTest {
    private val app: Application = RuntimeEnvironment.getApplication()

    @Test
    fun settingsSurviveRestart() {
        val saved = UserSettings(AppLanguage.UZ, UserMode.PRO, setOf(Topic.WORK, Topic.FAMILY), onboardingDone = true, demoMethod = DemoMethod.GOOGLE)
        SettingsStore(app).update { saved }
        assertEquals(saved, SettingsStore(app).settings.value)
    }

    @Test
    @Config(qualifiers = "uz")
    fun firstLaunchFollowsPhoneLanguage() {
        assertEquals(AppLanguage.UZ, SettingsStore(app).settings.value.language)
    }

    @Test
    @Config(qualifiers = "uz")
    fun russianChosenOnUzbekPhoneStaysRussian() {
        (app as LexSimApplication).settingsStore.update { it.copy(language = AppLanguage.RU, onboardingDone = true) }
        val activity = Robolectric.buildActivity(MainActivity::class.java).create().get()
        assertEquals("\u0413\u043B\u0430\u0432\u043D\u0430\u044F", activity.getString(R.string.tab_home))
    }

    @Test
    @Config(qualifiers = "ru")
    fun uzbekChosenOnRussianPhoneStaysUzbek() {
        (app as LexSimApplication).settingsStore.update { it.copy(language = AppLanguage.UZ, onboardingDone = true) }
        val activity = Robolectric.buildActivity(MainActivity::class.java).create().get()
        assertEquals("Asosiy", activity.getString(R.string.tab_home))
    }

    @Test
    fun emptyQuestionIsNotSent() {
        val viewModel = AppViewModel()
        assertFalse(viewModel.send("   \n"))
        assertTrue(viewModel.exchangesIn(viewModel.conversationId).isEmpty())
        assertTrue(viewModel.send("  aliment  "))
        assertEquals("aliment", viewModel.exchangesIn(viewModel.conversationId).single().question)
    }

    @Test
    fun questionsStayInTheirConversation() {
        val viewModel = AppViewModel()
        viewModel.openConversation(null)
        viewModel.send("pensiya")
        val first = viewModel.conversationId
        viewModel.openConversation(null)
        assertTrue(viewModel.exchangesIn(viewModel.conversationId).isEmpty())
        assertEquals(1, viewModel.exchangesIn(first).size)
    }

    @Test
    fun historySurvivesRestart() {
        val file = java.io.File.createTempFile("chats", ".json")
        val answer = LawAnswer(AnswerKind.ANSWER, true, "right", listOf("a", "b"), "court", listOf("lex:-1:m1"))
        val history = ChatHistory(listOf(Chat("c", listOf(Exchange("e", "question", 5, answer)))), listOf("e"))
        ChatStore(file).save(history)
        assertEquals(history, ChatStore(file).load())
    }
}
