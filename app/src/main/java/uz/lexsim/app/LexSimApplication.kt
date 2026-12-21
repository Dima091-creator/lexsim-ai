package uz.lexsim.app

import android.app.Application
import java.io.File
import uz.lexsim.app.ai.AiGateway
import uz.lexsim.app.ai.GroqGateway
import uz.lexsim.app.ai.ChatFailover
import uz.lexsim.app.ai.LawAssistant
import uz.lexsim.app.chat.ChatStore
import uz.lexsim.app.data.ProgressStore
import uz.lexsim.app.law.LawBase
import uz.lexsim.app.settings.SettingsStore
import uz.lexsim.app.voice.VoiceController
import uz.lexsim.voicecore.CloudEngine
import uz.lexsim.voicecore.LocalVoiceCore
import uz.lexsim.voicecore.VoiceLanguage

class LexSimApplication : Application() {
    val settingsStore: SettingsStore by lazy { SettingsStore(this) }
    val ai: AiGateway by lazy {
        val regular = GroqGateway.create(this, BuildConfig.GROQ_API_KEY, BuildConfig.GROQ_CHAT_BACKUP_KEY)
        val demo = BuildConfig.GROQ_DEMO_CHAT_KEY
        if (demo.isBlank() || demo == BuildConfig.GROQ_API_KEY || demo == BuildConfig.GROQ_CHAT_BACKUP_KEY) regular
        else ChatFailover(GroqGateway.create(this, demo), regular)
    }
    private val speechAi: AiGateway by lazy { GroqGateway.create(this, BuildConfig.GROQ_SPEECH_API_KEY) }
    val voiceCore: LocalVoiceCore by lazy { LocalVoiceCore(this, BuildConfig.OFFLINE_SPEECH).apply { useCloud(cloudSpeech) } }
    val voice: VoiceController by lazy { VoiceController(voiceCore) }

    /** Первое обращение копирует базу из APK, поэтому не для главного потока. */
    val lawBase: LawBase by lazy { LawBase.open(this) }
    val assistant: LawAssistant by lazy { LawAssistant(lawBase, ai) }
    val progress: ProgressStore by lazy { ProgressStore(File(filesDir, "progress.json")) }
    val chatStore: ChatStore by lazy { ChatStore(File(filesDir, "chats.json")) }

    private val cloudSpeech = object : CloudEngine.Transcriber {
        /** Узбекскую речь модель на телефоне распознаёт намного точнее: замеры в docs/DECISIONS_TODAY.md. */
        override fun available(language: VoiceLanguage) =
            speechAi.available && (language == VoiceLanguage.RU || !BuildConfig.OFFLINE_SPEECH || settingsStore.settings.value.cloudUzbek)

        override fun transcribe(pcm: ShortArray, language: VoiceLanguage) = speechAi.transcribe(pcm, language)
    }
}
