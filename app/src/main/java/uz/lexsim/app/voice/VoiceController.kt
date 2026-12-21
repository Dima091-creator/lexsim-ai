package uz.lexsim.app.voice

import android.os.SystemClock
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import uz.lexsim.app.R
import uz.lexsim.app.settings.AppLanguage
import uz.lexsim.voicecore.RecognitionError
import uz.lexsim.voicecore.RecognitionResult
import uz.lexsim.voicecore.VoiceCore
import uz.lexsim.voicecore.VoiceLanguage

enum class VoicePhase(val isInput: Boolean = false) {
    IDLE,
    PERMISSION(isInput = true),
    STARTING(isInput = true),
    LISTENING(isInput = true),
    PROCESSING(isInput = true),
    LOADING,

    /** Звучит записанная фраза Мадины. */
    RECORDING,

    /** Текст читает системный голос. */
    READING,
}

/** Состояние голосовой панели. Живёт дольше экрана, чтобы поворот не обрывал вопрос. */
class VoiceController(private val core: VoiceCore) {
    var phase by mutableStateOf(VoicePhase.IDLE)
        private set

    /** Что уже услышано в текущем вопросе. */
    var heard by mutableStateOf("")
        private set

    /** Ответ можно остановить словами «Мадина, стоп». */
    var canStopByVoice by mutableStateOf(false)
        private set

    /** Последняя неудача, о которой ещё не сказали человеку. */
    var problem: Int? by mutableStateOf(null)
        private set

    private var microphoneLevel by mutableFloatStateOf(0f)
    private var recording: Recording? = null
    private var recordingStartedAt = 0L
    private var language = VoiceLanguage.RU

    val isActive: Boolean get() = phase != VoicePhase.IDLE

    /** Громкость от 0 до 1 или `null`, если она неизвестна и панель рисует спокойное движение. */
    fun level(): Float? = when (phase) {
        VoicePhase.LISTENING -> microphoneLevel
        VoicePhase.RECORDING -> recording?.levelAt(SystemClock.elapsedRealtime() - recordingStartedAt)
        else -> null
    }

    fun use(language: AppLanguage) {
        val next = if (language == AppLanguage.UZ) VoiceLanguage.UZ else VoiceLanguage.RU
        if (next == this.language) return
        stop()
        this.language = next
    }

    /** Экран показывает окно Android с разрешением. Дальше будет [listen] или [permissionDenied]. */
    fun waitForPermission() {
        stop()
        phase = VoicePhase.PERMISSION
    }

    fun permissionDenied() = fail(R.string.voice_no_permission)

    fun listen(onText: (String, Boolean) -> Unit) {
        begin(VoicePhase.STARTING)
        core.listen(object : VoiceCore.ListenCallback {
            override fun onListening() {
                phase = VoicePhase.LISTENING
            }

            override fun onLevel(level: Float) {
                microphoneLevel = level
            }

            override fun onPartial(text: String) {
                heard = text
            }

            override fun onProcessing() {
                phase = VoicePhase.PROCESSING
            }

            override fun onResult(result: RecognitionResult) {
                phase = VoicePhase.IDLE
                onText(result.text, result.fromCloud && result.language == VoiceLanguage.UZ)
            }

            override fun onError(error: RecognitionError) = fail(error.message)
        })
    }

    /** Человек договорил: не ждать паузы, сразу распознавать. */
    fun finishListening() = core.finishListening()

    /** Читает [text] на языке приложения или ответа. Если есть [recording] с теми же словами, звучит она. */
    fun speak(text: String, recording: Recording? = null, russian: Boolean = language == VoiceLanguage.RU) {
        begin(VoicePhase.LOADING, if (russian) VoiceLanguage.RU else VoiceLanguage.UZ)
        this.recording = recording
        val callback = object : VoiceCore.SpeakCallback {
            override fun onStarted() {
                recordingStartedAt = SystemClock.elapsedRealtime()
                phase = if (recording == null) VoicePhase.READING else VoicePhase.RECORDING
            }

            override fun onFinished() {
                phase = VoicePhase.IDLE
            }

            override fun onFailed() = fail(R.string.voice_no_voice)

            override fun onVoiceStopReady() {
                canStopByVoice = true
            }
        }
        if (recording == null) core.speak(text, callback) else core.play(recording.asset, callback)
    }

    fun stop() {
        core.stop()
        phase = VoicePhase.IDLE
    }

    fun problemShown() {
        problem = null
    }

    private fun begin(next: VoicePhase, language: VoiceLanguage = this.language) {
        core.stop()
        core.setLanguage(language)
        phase = next
        heard = ""
        microphoneLevel = 0f
        canStopByVoice = false
        problem = null
    }

    private fun fail(@StringRes message: Int) {
        phase = VoicePhase.IDLE
        problem = message
    }

    private val RecognitionError.message: Int
        get() = when (this) {
            RecognitionError.NO_MICROPHONE_PERMISSION -> R.string.voice_no_permission
            RecognitionError.MICROPHONE_BUSY -> R.string.voice_busy
            RecognitionError.NO_SPEECH -> R.string.voice_silence
            RecognitionError.NO_NETWORK -> R.string.voice_no_network
            RecognitionError.ENGINE_UNAVAILABLE, RecognitionError.ENGINE_FAILED -> R.string.voice_failed
        }
}
