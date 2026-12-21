package uz.lexsim.app

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.os.Bundle
import android.os.LocaleList
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import java.util.Locale
import uz.lexsim.app.settings.AppLanguage
import uz.lexsim.app.settings.SettingsStore
import uz.lexsim.app.ui.LexSimApp
import uz.lexsim.app.voice.VoiceController

class MainActivity : ComponentActivity() {
    private val viewModel: AppViewModel by viewModels {
        viewModelFactory {
            initializer {
                val app = application as LexSimApplication
                AppViewModel(
                    createSavedStateHandle(), app.chatStore,
                    correctSpeech = { uz.lexsim.app.ai.UzbekTranscript.correct(app.ai, it) },
                    answer = { question, previous -> app.assistant.answer(question, previous) },
                )
            }
        }
    }
    private lateinit var store: SettingsStore
    private val voice: VoiceController by lazy { (application as LexSimApplication).voice }
    private lateinit var shownLanguage: AppLanguage

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(newBase)
        store = (newBase.applicationContext as LexSimApplication).settingsStore
        shownLanguage = store.settings.value.language
        // Единственный язык в списке: иначе Android подставит язык телефона вместо русского по умолчанию.
        applyOverrideConfiguration(
            Configuration().apply {
                setLocales(LocaleList(Locale.forLanguageTag(shownLanguage.tag)))
            },
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val bars = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
        super.onCreate(savedInstanceState)
        setContent {
            val settings by store.settings.collectAsStateWithLifecycle()
            LaunchedEffect(settings.language) {
                if (settings.language != shownLanguage) recreate()
            }
            LexSimApp(settings, store::update, viewModel, voice)
        }
    }

    override fun onStop() {
        super.onStop()
        // В фоне Мадина не слушает и не говорит. Поворот экрана разговор не прерывает.
        if (!isChangingConfigurations) voice.stop()
    }
}
