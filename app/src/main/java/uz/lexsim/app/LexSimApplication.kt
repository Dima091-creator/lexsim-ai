package uz.lexsim.app

import android.app.Application
import uz.lexsim.app.settings.SettingsStore
import uz.lexsim.app.voice.VoiceController
import uz.lexsim.voicecore.LocalVoiceCore

class LexSimApplication : Application() {
    val settingsStore: SettingsStore by lazy { SettingsStore(this) }
    val voiceCore: LocalVoiceCore by lazy { LocalVoiceCore(this) }
    val voice: VoiceController by lazy { VoiceController(voiceCore) }
}
