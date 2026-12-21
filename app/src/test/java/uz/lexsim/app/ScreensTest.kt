package uz.lexsim.app

import android.os.Looper
import android.Manifest
import android.animation.ValueAnimator
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.util.ReflectionHelpers
import org.robolectric.util.ReflectionHelpers.ClassParameter
import uz.lexsim.app.data.Topic
import uz.lexsim.app.settings.AppLanguage
import uz.lexsim.app.settings.DemoMethod
import uz.lexsim.app.settings.UserMode
import uz.lexsim.app.settings.UserSettings
import uz.lexsim.app.ui.LexSimApp
import uz.lexsim.app.ui.Routes
import uz.lexsim.app.voice.VoiceController
import uz.lexsim.voicecore.RecognitionError
import uz.lexsim.voicecore.RecognitionResult
import uz.lexsim.voicecore.VoiceLanguage

private const val PHONE = "w411dp-h891dp-port-xhdpi"
private const val PHONE_SIDEWAYS = "w891dp-h411dp-land-xhdpi"
private const val LONG_PHONE = "w411dp-h1900dp-port-xhdpi"
private const val SMALL = "w320dp-h1400dp-port-xhdpi"
private const val TABLET = "w1280dp-h800dp-land-hdpi"
private const val TABLET_PORTRAIT = "w800dp-h1280dp-port-hdpi"

/** Проверяет поведение экранов и сохраняет их снимки в `app/build/screens`. */
private const val LABOR_CODE = "Трудовой кодекс Республики Узбекистан"

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScreensTest {
    @get:Rule
    val compose = createComposeRule()

    private val viewModel = AppViewModel()
    private val core = FakeVoiceCore()
    private val voice = VoiceController(core)
    private lateinit var nav: NavHostController
    private var settings by mutableStateOf(UserSettings(AppLanguage.RU, onboardingDone = true, demoMethod = DemoMethod.ONE_ID))

    /** Без анимаций волна на снимках зависит только от громкости. */
    @Before
    fun stopAnimations() {
        ReflectionHelpers.callStaticMethod<Unit>(
            ValueAnimator::class.java,
            "setDurationScale",
            ClassParameter.from(Float::class.javaPrimitiveType, 0f),
        )
    }

    private fun text(id: Int, vararg args: Any): String = RuntimeEnvironment.getApplication().getString(id, *args)

    private fun start(initial: UserSettings = settings, signedIn: Boolean = true) {
        settings = initial.copy(demoMethod = if (signedIn) DemoMethod.ONE_ID else null)
        compose.setContent {
            nav = rememberNavController()
            LexSimApp(settings, { change -> settings = change(settings) }, viewModel, voice, nav)
        }
    }

    private fun go(route: String) {
        compose.runOnIdle { nav.navigate(route) { launchSingleTop = true } }
        compose.waitForIdle()
    }

    /** Ответ готовится в фоновом потоке, а Robolectric сам главный поток не двигает. */
    private fun waitForAnswer() {
        compose.waitUntil(5_000) {
            shadowOf(Looper.getMainLooper()).idle()
            !viewModel.isAnswering
        }
        compose.waitForIdle()
    }

    private fun shot(name: String) = compose.onRoot().captureRoboImage("build/screens/$name.png")

    private fun allScreens(prefix: String) {
        shot("$prefix-home")
        mapOf(
            "learn" to Routes.LEARN,
            "course" to Routes.course("housing"),
            "lesson" to Routes.lesson("work", "work-1"),
            "topic" to Routes.topic(Topic.WORK.name),
            "chat" to Routes.CHAT,
            "history" to Routes.HISTORY,
            "laws" to Routes.LAWS,
            "act" to Routes.act("-6257288"),
            "article" to Routes.article("lex:-6257288:m253"),
            "cases" to Routes.cases("work"),
            "progress" to Routes.PROGRESS,
            "subscription" to Routes.SUBSCRIPTION,
            "favorites" to Routes.FAVORITES,
            "documents" to Routes.DOCUMENTS,
            "notifications" to Routes.NOTIFICATIONS,
            "profile" to Routes.PROFILE,
            "settings" to Routes.SETTINGS,
        ).forEach { (name, route) ->
            go(route)
            shot("$prefix-$name")
        }
    }

    @Test
    @Config(qualifiers = "ru-$LONG_PHONE")
    fun phoneRussian() {
        start()
        allScreens("ru")
    }

    @Test
    @Config(qualifiers = "uz-$LONG_PHONE")
    fun phoneUzbek() {
        start(UserSettings(AppLanguage.UZ, onboardingDone = true))
        allScreens("uz")
    }

    @Test
    @Config(qualifiers = "ru-$PHONE")
    fun phoneFirstView() {
        start()
        shot("phone-home")
        go(Routes.CHAT)
        shot("phone-chat")
    }

    @Test
    @Config(qualifiers = "ru-$LONG_PHONE")
    fun professional() {
        start(UserSettings(AppLanguage.RU, UserMode.PRO, onboardingDone = true))
        shot("pro-home")
        go(Routes.CHAT)
        shot("pro-chat")
        go(Routes.PROGRESS)
        shot("pro-analytics")
        go(Routes.LEARN)
        shot("pro-learn")
    }

    @Test
    @Config(qualifiers = "uz-$SMALL", fontScale = 1.5f)
    fun smallScreenWithLargeText() {
        start(UserSettings(AppLanguage.UZ, onboardingDone = true))
        allScreens("small")
    }

    @Test
    @Config(qualifiers = "ru-$TABLET")
    fun tabletShowsListNextToChat() {
        start()
        shot("tablet-home")
        go(Routes.CHAT)
        compose.runOnIdle {
            viewModel.send("test")
            viewModel.openConversation(null)
        }
        compose.onNodeWithText("test").performClick()
        compose.onAllNodesWithText("test").assertCountEquals(2)
        shot("tablet-chat")
        go(Routes.LAWS)
        compose.waitUntil(20_000) { compose.onAllNodesWithText(LABOR_CODE).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText(LABOR_CODE).performClick()
        compose.waitUntil(20_000) {
            compose.onAllNodesWithText(text(R.string.article_heading, "1")).fetchSemanticsNodes().isNotEmpty()
        }
        shot("tablet-laws")
    }

    @Test
    @Config(qualifiers = "uz-$TABLET_PORTRAIT")
    fun tabletPortrait() {
        start(UserSettings(AppLanguage.UZ, onboardingDone = true))
        shot("tablet-portrait-home")
        go(Routes.CHAT)
        shot("tablet-portrait-chat")
    }

    @Test
    @Config(qualifiers = "ru-$PHONE")
    fun demoLoginAndSettings() {
        start(signedIn = false)
        shot("demo-login")
        for (provider in listOf("OneID", "MyID", "Google")) {
            compose.onNodeWithText(provider).performClick()
            go(Routes.PROFILE)
            compose.onNodeWithText(provider).assertExists()
            if (provider == "OneID") {
                shot("demo-profile")
                compose.onNodeWithText(text(R.string.settings_title)).performClick()
                compose.onNodeWithText(text(R.string.mode_pro_title)).performScrollTo().performClick()
                assertEquals(UserMode.PRO, settings.mode)
                shot("demo-settings")
                compose.runOnIdle { nav.popBackStack() }
            }
            compose.onNodeWithText(text(R.string.demo_logout)).performClick()
            compose.waitForIdle()
            assertNull(settings.demoMethod)
        }
        compose.onNodeWithText(text(R.string.login_phone)).performScrollTo().performClick()
        val submit = compose.onNodeWithText(text(R.string.login_submit))
        submit.assertIsNotEnabled()
        compose.onNodeWithText(text(R.string.login_number)).performTextInput("000000000")
        compose.onNodeWithText(text(R.string.login_code)).performTextInput("1111")
        submit.performScrollTo().performClick()
        compose.onNodeWithText(text(R.string.login_error)).assertExists()
        compose.onNodeWithText(text(R.string.login_code)).performTextReplacement("1234")
        submit.performClick()
        compose.waitForIdle()
        assertEquals(DemoMethod.PHONE, settings.demoMethod)
        assertEquals(Routes.HOME, nav.currentDestination?.route)
    }

    @Test
    @Config(qualifiers = "ru-$PHONE")
    fun onboardingSavesChoice() {
        start(UserSettings(AppLanguage.RU))
        shot("onboarding-1")
        compose.onNodeWithText(text(R.string.action_next)).performClick()
        compose.onNodeWithText(text(R.string.mode_pro_title)).performClick()
        shot("onboarding-2")
        compose.onNodeWithText(text(R.string.action_next)).performClick()
        compose.onNodeWithText(text(R.string.topic_family)).performScrollTo().performClick()
        shot("onboarding-3")
        compose.onNodeWithText(text(R.string.action_start)).performClick()
        assertEquals(UserSettings(AppLanguage.RU, UserMode.PRO, setOf(Topic.FAMILY), true, demoMethod = DemoMethod.ONE_ID), settings)
        compose.onNodeWithText(text(R.string.home_greeting_title)).assertExists()
    }

    @Test
    @Config(qualifiers = "ru-$PHONE")
    fun unknownQuestionGetsHonestRefusal() {
        start()
        compose.runOnIdle { viewModel.openConversation(null) }
        go(Routes.CHAT)
        compose.onNode(hasSetTextAction()).performTextInput("test?")
        compose.onNodeWithContentDescription(text(R.string.chat_send)).performClick()
        waitForAnswer()
        compose.onNodeWithText(text(R.string.chat_no_answer)).assertExists()
        compose.onNodeWithText(text(R.string.chat_disclaimer)).assertIsDisplayed()
        shot("phone-chat-refusal")
    }

    @Test
    @Config(qualifiers = "ru-$PHONE")
    fun spokenQuestionGoesToTheFieldAndTheAnswerIsReadAloud() {
        allowMicrophone()
        start()
        compose.onNodeWithContentDescription(text(R.string.home_speak)).performClick()
        compose.onNodeWithText(text(R.string.voice_starting)).assertIsDisplayed()
        compose.runOnIdle {
            core.listening!!.onListening()
            core.listening!!.onLevel(0.8f)
            core.listening!!.onPartial("aliment")
        }
        compose.onNodeWithText("aliment").assertIsDisplayed()
        shot("voice-listening")

        compose.onNodeWithText(text(R.string.voice_done)).performClick()
        assertTrue(core.finishRequested)
        compose.runOnIdle { core.listening!!.onResult(RecognitionResult("aliment uchun", VoiceLanguage.RU)) }
        compose.onNode(hasSetTextAction()).assertTextContains("Aliment uchun")
        compose.runOnIdle { assertEquals(Routes.CHAT, nav.currentDestination?.route) }
        assertTrue(viewModel.chats.isEmpty())
        shot("voice-question-in-field")

        compose.onNodeWithContentDescription(text(R.string.chat_send)).performClick()
        waitForAnswer()
        // Вопрос латиницей, поэтому и ответ звучит по-узбекски, хотя приложение на русском.
        assertEquals(VoiceLanguage.UZ, core.spokenLanguage)
        compose.runOnIdle { core.speaking!!.onStarted() }
        compose.onNodeWithText(text(R.string.voice_reading)).assertIsDisplayed()
        compose.runOnIdle { core.speaking!!.onVoiceStopReady() }
        compose.onNodeWithText(text(R.string.voice_stop_hint)).assertIsDisplayed()
        shot("voice-answer")

        compose.onNodeWithText(text(R.string.voice_stop)).performClick()
        assertTrue(core.isSilent)
        compose.onNodeWithText(text(R.string.voice_reading)).assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "ru-$PHONE")
    fun typedQuestionIsAnsweredSilently() {
        start()
        go(Routes.CHAT)
        compose.onNode(hasSetTextAction()).performTextInput("test?")
        compose.onNodeWithContentDescription(text(R.string.chat_send)).performClick()
        waitForAnswer()
        compose.runOnIdle { assertNull(core.spoken) }
    }

    @Test
    @Config(qualifiers = "ru-$PHONE")
    fun voiceIsAddedToTypedText() {
        allowMicrophone()
        start()
        go(Routes.CHAT)
        compose.onNode(hasSetTextAction()).performTextInput("test")
        compose.onNodeWithContentDescription(text(R.string.chat_mic)).performClick()
        compose.runOnIdle { core.listening!!.onResult(RecognitionResult("aliment", VoiceLanguage.RU)) }
        compose.onNode(hasSetTextAction()).assertTextContains("test aliment")
        compose.runOnIdle { assertNull(viewModel.conversationId) }
    }

    @Test
    @Config(qualifiers = "ru-$PHONE")
    fun failureIsExplained() {
        allowMicrophone()
        start()
        compose.onNodeWithContentDescription(text(R.string.home_speak)).performClick()
        compose.runOnIdle { core.listening!!.onError(RecognitionError.NO_SPEECH) }
        compose.onNodeWithText(text(R.string.voice_silence)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.voice_starting)).assertDoesNotExist()
        shot("voice-no-speech")
    }

    @Test
    @Config(qualifiers = "ru-$PHONE")
    fun refusedMicrophoneOffersSettings() {
        start()
        compose.runOnIdle {
            voice.waitForPermission()
            voice.permissionDenied()
        }
        compose.onNodeWithText(text(R.string.voice_no_permission)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.voice_settings)).assertIsDisplayed()
        assertNull(core.listening)
    }

    @Test
    @Config(qualifiers = "uz-$PHONE")
    fun uzbekGreetingIsSpoken() {
        start(UserSettings(AppLanguage.UZ, onboardingDone = true))
        compose.onNodeWithContentDescription(text(R.string.voice_listen)).performClick()
        compose.runOnIdle {
            // В отладочной сборке звучит запись, в выпуске тот же текст читает системный голос.
            if (BuildConfig.DEBUG) {
                assertEquals("madina/hello.mp3", core.played)
            } else {
                assertTrue(core.spoken!!.startsWith(text(R.string.home_greeting_title)))
            }
            assertEquals(VoiceLanguage.UZ, core.spokenLanguage)
            core.speaking!!.onStarted()
        }
        shot("voice-greeting-uz")
    }

    @Test
    @Config(qualifiers = "ru-$TABLET")
    fun tabletShowsVoicePanel() {
        allowMicrophone()
        start()
        go(Routes.CHAT)
        compose.onNodeWithContentDescription(text(R.string.chat_mic)).performClick()
        compose.runOnIdle {
            core.listening!!.onListening()
            core.listening!!.onLevel(0.6f)
            core.listening!!.onPartial(text(R.string.chat_greeting))
        }
        shot("voice-tablet")
    }

    @Test
    @Config(qualifiers = "ru-$PHONE_SIDEWAYS")
    fun voicePanelLeavesRoomOnLowScreen() {
        allowMicrophone()
        start()
        go(Routes.CHAT)
        compose.onNodeWithContentDescription(text(R.string.chat_mic)).performClick()
        compose.runOnIdle {
            core.listening!!.onListening()
            core.listening!!.onPartial(text(R.string.chat_greeting))
        }
        compose.onNode(hasSetTextAction()).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.voice_done)).assertIsDisplayed()
        shot("voice-sideways")
    }

    @Test
    @Config(qualifiers = "uz-$SMALL", fontScale = 1.5f)
    fun voicePanelFitsLargeText() {
        allowMicrophone()
        start(UserSettings(AppLanguage.UZ, onboardingDone = true))
        compose.onNodeWithContentDescription(text(R.string.home_speak)).performClick()
        compose.runOnIdle { core.listening!!.onListening() }
        compose.onNodeWithText(text(R.string.voice_cancel)).assertIsDisplayed()
        shot("voice-small")
    }

    private fun allowMicrophone() =
        shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(Manifest.permission.RECORD_AUDIO)

    @Test
    @Config(qualifiers = "ru-$LONG_PHONE")
    fun caseShowsLawfulAndRiskyWays() {
        start()
        go(Routes.cases("work"))
        compose.onNodeWithText(text(R.string.cases_check)).assertIsNotEnabled()
        compose.onNodeWithText(text(R.string.case_work_b)).performClick()
        compose.onNodeWithText(text(R.string.cases_check)).performClick()
        compose.onNodeWithText(text(R.string.cases_lawful)).assertExists()
        compose.onNodeWithText(text(R.string.case_work_b_result)).assertExists()
        shot("ru-cases-review")
    }

    @Test
    @Config(qualifiers = "ru-$PHONE")
    fun lockedLessonLeadsToSubscription() {
        start()
        go(Routes.course("work"))
        compose.onNodeWithText(text(R.string.lesson_work_4), substring = true).performScrollTo().performClick()
        compose.waitForIdle()
        compose.runOnIdle { assertEquals(Routes.SUBSCRIPTION, nav.currentDestination?.route) }
    }

    @Test
    @Config(qualifiers = "ru-$PHONE")
    fun rotationKeepsScreenAndTypedText() {
        val restoration = StateRestorationTester(compose)
        restoration.setContent {
            nav = rememberNavController()
            LexSimApp(settings, { change -> settings = change(settings) }, viewModel, voice, nav)
        }
        go(Routes.CHAT)
        compose.onNode(hasSetTextAction()).performTextInput("test?")
        restoration.emulateSavedInstanceStateRestore()
        compose.onNodeWithText("test?").assertIsDisplayed()
    }
}
