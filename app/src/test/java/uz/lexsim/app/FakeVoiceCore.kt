package uz.lexsim.app

import uz.lexsim.voicecore.VoiceCore
import uz.lexsim.voicecore.VoiceLanguage

/** Запоминает, о чём просило приложение. События микрофона и голоса вызывает сам тест. */
class FakeVoiceCore : VoiceCore {
    var spokenLanguage: VoiceLanguage? = null
    var listening: VoiceCore.ListenCallback? = null
    var speaking: VoiceCore.SpeakCallback? = null
    var spoken: String? = null
    var played: String? = null
    var finishRequested = false
    var isSilent = true

    override fun setLanguage(language: VoiceLanguage) {
        spokenLanguage = language
    }

    override fun listen(callback: VoiceCore.ListenCallback) {
        isSilent = false
        listening = callback
    }

    override fun finishListening() {
        finishRequested = true
    }

    override fun speak(text: String, callback: VoiceCore.SpeakCallback) {
        isSilent = false
        spoken = text
        speaking = callback
    }

    override fun play(asset: String, callback: VoiceCore.SpeakCallback) {
        isSilent = false
        played = asset
        speaking = callback
    }

    override fun stop() {
        isSilent = true
    }

    override fun release() = Unit
}
