package uz.lexsim.app.lab

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import uz.lexsim.voicecore.LocalVoiceCore
import uz.lexsim.voicecore.RecognitionEngine
import uz.lexsim.voicecore.RecognitionError
import uz.lexsim.voicecore.RecognitionResult
import uz.lexsim.voicecore.SystemRecognition
import uz.lexsim.voicecore.VoiceConfig
import uz.lexsim.voicecore.VoiceCore
import uz.lexsim.voicecore.VoiceLanguage

class Measured(
    val prompt: Prompt,
    val engine: String,
    val heard: String,
    val failure: String?,
    val audioSeconds: Float,
    val millis: Long,
) {
    val words = spokenWords(prompt.text).size
    val errors = wordErrors(prompt.text, heard)
}

/** Записывает фразы один раз и прогоняет каждую запись через все движки. */
class VoiceLab(private val context: Context, private val core: LocalVoiceCore) {
    private val main = Handler(Looper.getMainLooper())
    private val system = SystemRecognition(context)
    private val jobs = ArrayDeque<() -> Unit>()
    val folder: File = File(context.getExternalFilesDir(null), "lab").apply { mkdirs() }

    val recorded = mutableStateListOf<String>().apply { addAll(prompts.map { it.id }.filter { wav(it).exists() }) }
    val results = mutableStateListOf<Measured>()
    var status by mutableStateOf("")
        private set
    var isRecording by mutableStateOf(false)
        private set
    var isMeasuring by mutableStateOf(false)
        private set

    private fun wav(id: String) = File(folder, "$id.wav")

    fun record(prompt: Prompt, onSaved: () -> Unit) {
        isRecording = true
        status = "Включаю микрофон…"
        core.setLanguage(languages(prompt.speech).first())
        core.listen(object : VoiceCore.ListenCallback {
            override fun onListening() {
                status = "Читайте вслух"
            }

            override fun onLevel(level: Float) = Unit

            override fun onPartial(text: String) = Unit

            override fun onProcessing() = Unit

            // Распознавать будем потом, все движки по одной записи.
            override fun onRecorded(pcm: ShortArray) {
                stopRecording()
                writeWav(wav(prompt.id), pcm)
                if (prompt.id !in recorded) recorded.add(prompt.id)
                status = "Записано: %.1f с".format(pcm.size / VoiceConfig.SAMPLE_RATE.toFloat())
                onSaved()
            }

            override fun onResult(result: RecognitionResult) = Unit

            override fun onError(error: RecognitionError) {
                isRecording = false
                status = "Не записалось: $error"
            }
        })
    }

    fun finishRecording() = core.finishListening()

    fun stopRecording() {
        core.stop()
        isRecording = false
    }

    fun measureAll() {
        results.clear()
        jobs.clear()
        isMeasuring = true
        prompts.filter { it.id in recorded }.forEach { prompt ->
            languages(prompt.speech).forEach { language ->
                jobs.add { onDevice(prompt, language) }
                if (system.acceptsRecordings()) jobs.add { bySystem(prompt, language) }
            }
        }
        next()
    }

    private fun next() {
        val job = jobs.removeFirstOrNull()
        status = if (job == null) "Готово: ${File(folder, "results.csv")}" else "Осталось прогонов: ${jobs.size + 1}"
        if (job == null) isMeasuring = false else job()
    }

    private fun onDevice(prompt: Prompt, language: VoiceLanguage) {
        val pcm = readWav(wav(prompt.id))
        val started = SystemClock.elapsedRealtime()
        val engine = checkNotNull(core.router().engineFor(language))
        val done = { heard: String, failure: String? ->
            main.post { save(prompt, "телефон, ${language.tag}", pcm, heard, failure, started) }
            Unit
        }
        val session = engine.open(language, object : RecognitionEngine.Listener {
            override fun onPartial(text: String) = Unit
            override fun onFinal(result: RecognitionResult) = done(result.text, null)
            override fun onError(error: RecognitionError) = done("", error.name)
        })
        // Такими же кусками звук приходит от микрофона.
        val frame = VoiceConfig.SAMPLE_RATE / 50
        for (from in pcm.indices step frame) {
            val block = pcm.copyOfRange(from, minOf(from + frame, pcm.size))
            session.accept(block, block.size)
        }
        session.finish()
    }

    private fun bySystem(prompt: Prompt, language: VoiceLanguage) {
        val pcm = readWav(wav(prompt.id))
        val started = SystemClock.elapsedRealtime()
        var finished = false
        val done = { heard: String, failure: String? ->
            if (!finished) {
                finished = true
                system.cancel()
                save(prompt, "система, ${language.tag}", pcm, heard, failure, started)
            }
        }
        // Не каждая служба принимает готовую запись: некоторые молчат и не отвечают.
        main.postDelayed({ done("", "NO_ANSWER") }, 90_000)
        system.recognize(pcm, language, object : VoiceCore.ListenCallback {
            override fun onListening() = Unit
            override fun onLevel(level: Float) = Unit
            override fun onPartial(text: String) = Unit
            override fun onProcessing() = Unit
            override fun onResult(result: RecognitionResult) = done(result.text, null)
            override fun onError(error: RecognitionError) = done("", error.name)
        })
    }

    private fun save(prompt: Prompt, engine: String, pcm: ShortArray, heard: String, failure: String?, started: Long) {
        val seconds = pcm.size / VoiceConfig.SAMPLE_RATE.toFloat()
        results.add(Measured(prompt, engine, heard, failure, seconds, SystemClock.elapsedRealtime() - started))
        File(folder, "results.csv").writeText(csv(results))
        next()
    }

    fun deleteRecordings() {
        folder.listFiles()?.forEach { it.delete() }
        recorded.clear()
        results.clear()
        status = "Записи удалены"
    }
}

/** Смешанную фразу проверяем на обоих языках: заранее неизвестно, какая модель справится лучше. */
private fun languages(speech: Speech): List<VoiceLanguage> = when (speech) {
    Speech.UZ, Speech.UZ_LONG -> listOf(VoiceLanguage.UZ)
    Speech.RU, Speech.RU_LONG -> listOf(VoiceLanguage.RU)
    Speech.MIXED -> listOf(VoiceLanguage.UZ, VoiceLanguage.RU)
}

/** Точка с запятой и BOM: такой файл Excel открывает без настройки. */
fun csv(results: List<Measured>): String = buildString {
    append("\uFEFFid;speech;engine;audio_s;time_ms;words;errors;failure;expected;heard\n")
    results.forEach {
        val cells = listOf(
            it.prompt.id, it.prompt.speech.label, it.engine, "%.1f".format(it.audioSeconds), it.millis, it.words,
            it.errors, it.failure.orEmpty(), it.prompt.text, it.heard,
        )
        append(cells.joinToString(";") { cell -> "\"" + cell.toString().replace("\"", "\"\"") + "\"" }).append('\n')
    }
}

fun writeWav(file: File, pcm: ShortArray) {
    val size = pcm.size * 2
    val buffer = ByteBuffer.allocate(44 + size).order(ByteOrder.LITTLE_ENDIAN)
    buffer.put("RIFF".toByteArray()).putInt(36 + size).put("WAVEfmt ".toByteArray())
    buffer.putInt(16).putShort(1).putShort(1)
    buffer.putInt(VoiceConfig.SAMPLE_RATE).putInt(VoiceConfig.SAMPLE_RATE * 2).putShort(2).putShort(16)
    buffer.put("data".toByteArray()).putInt(size)
    pcm.forEach(buffer::putShort)
    file.writeBytes(buffer.array())
}

fun readWav(file: File): ShortArray {
    val buffer = ByteBuffer.wrap(file.readBytes()).order(ByteOrder.LITTLE_ENDIAN)
    buffer.position(44)
    return ShortArray(buffer.remaining() / 2) { buffer.getShort() }
}
