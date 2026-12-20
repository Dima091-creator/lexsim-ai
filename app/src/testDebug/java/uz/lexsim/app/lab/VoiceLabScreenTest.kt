package uz.lexsim.app.lab

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "ru-w800dp-h1280dp-port-hdpi")
class VoiceLabScreenTest {
    @get:Rule
    val compose = createAndroidComposeRule<VoiceLabActivity>()

    @Test
    fun phrasesAreShownOneByOne() {
        compose.onNodeWithText(prompts[0].text).assertIsDisplayed()
        compose.onNodeWithText("Распознать всё (0)").assertIsNotEnabled()
        compose.onRoot().captureRoboImage("build/screens/voice-lab.png")
        compose.onNodeWithText("Дальше").performClick()
        compose.onNodeWithText(prompts[1].text).assertIsDisplayed()
    }
}
