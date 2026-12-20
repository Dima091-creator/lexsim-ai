package uz.lexsim.app

import android.app.Application
import uz.lexsim.app.ai.AiGateway
import uz.lexsim.app.ai.GroqGateway
import uz.lexsim.app.settings.SettingsStore
import uz.lexsim.app.voice.VoiceController
import uz.lexsim.voicecore.CloudEngine
import uz.lexsim.voicecore.LocalVoiceCore
import uz.lexsim.voicecore.VoiceLanguage

class LexSimApplication : Application() {
    val settingsStore: SettingsStore by lazy { SettingsStore(this) }
    val ai: AiGateway by lazy { GroqGateway.create(this, BuildConfig.GROQ_API_KEY) }
    val voiceCore: LocalVoiceCore by lazy { LocalVoiceCore(this).apply { useCloud(cloudSpeech) } }
    val voice: VoiceController by lazy { VoiceController(voiceCore) }

    private val cloudSpeech = object : CloudEngine.Transcriber {
        override fun available() = ai.available

        override fun transcribe(pcm: ShortArray, language: VoiceLanguage) = ai.transcribe(pcm, language)
    }
}
