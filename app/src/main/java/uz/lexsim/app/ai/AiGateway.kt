package uz.lexsim.app.ai

import java.io.IOException
import org.json.JSONObject
import uz.lexsim.voicecore.VoiceLanguage

/**
 * Единственный выход приложения к нейросетям. Сейчас за ним Groq с временным ключом,
 * после сдачи его место займёт наш сервер, а остальной код не изменится.
 *
 * Все вызовы блокируют поток, поэтому делаются не из главного.
 */
interface AiGateway {
    /** Ключ задан и сеть подключена. */
    val available: Boolean

    /** Звук: моно, 16 бит, 16 кГц. */
    @Throws(IOException::class)
    fun transcribe(pcm: ShortArray, language: VoiceLanguage): String

    /** Ответ всегда JSON, который подходит под [ChatRequest.schema]. */
    @Throws(IOException::class)
    fun chat(request: ChatRequest): JSONObject

    companion object {
        /** Служебное поле ответа: какая модель отвечала. */
        const val MODEL = "_model"
    }
}

class ChatRequest(
    val system: String,
    val user: String,
    val schema: JSONObject,
    val maxTokens: Int,
    /** Для коротких служебных задач хватает малой модели, и она не тратит лимит большой. */
    val light: Boolean = false,
    /** A draft can be sent immediately, so a late retry is not useful. */
    val bestEffort: Boolean = false,
)

/** Сервер ответил отказом. Текст ответа не храним: в нём могут быть данные ключа. */
class AiRefused(val status: Int) : IOException("HTTP $status")

/** Квоты и Retry-After у двух подключений учитываются независимо. */
class ChatFailover(private val primary: AiGateway, private val reserve: AiGateway) : AiGateway by primary {
    override val available: Boolean get() = primary.available || reserve.available

    override fun chat(request: ChatRequest): JSONObject {
        if (!primary.available) return reserve.chat(request)
        return try {
            primary.chat(request)
        } catch (failure: IOException) {
            // Перефразирование необязательно. Не повторяем его и не ждём ещё один сетевой таймаут.
            if (request.light || failure is java.io.InterruptedIOException || !reserve.available) throw failure
            reserve.chat(request)
        }
    }
}
