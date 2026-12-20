package uz.lexsim.app.ai

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import uz.lexsim.voicecore.VoiceConfig
import uz.lexsim.voicecore.VoiceLanguage

private const val SPEECH_MODEL = "whisper-large-v3-turbo"

/** На узбекском turbo путает слова и алфавиты, полная модель заметно точнее. */
private const val SPEECH_MODEL_UZ = "whisper-large-v3"
private const val MAIN_MODEL = "openai/gpt-oss-120b"
private const val LIGHT_MODEL = "openai/gpt-oss-20b"

private const val CONNECT_TIMEOUT_MS = 5_000
private const val SPEECH_TIMEOUT_MS = 8_000
private const val CHAT_TIMEOUT_MS = 25_000

/** Прямые запросы к Groq. Ключ берётся из local.properties и никогда не попадает в журнал. */
class GroqGateway(
    private val key: String,
    private val online: () -> Boolean,
    private val baseUrl: String = "https://api.groq.com/openai/v1",
) : AiGateway {

    override val available: Boolean get() = key.isNotBlank() && online()

    override fun transcribe(pcm: ShortArray, language: VoiceLanguage): String {
        val boundary = "lexsim-${UUID.randomUUID()}"
        val body = ByteArrayOutputStream(pcm.size * 2 + 1024)
        fun field(name: String, value: String) = body.write(
            "--$boundary\r\nContent-Disposition: form-data; name=\"$name\"\r\n\r\n$value\r\n".toByteArray(),
        )
        field("model", if (language == VoiceLanguage.UZ) SPEECH_MODEL_UZ else SPEECH_MODEL)
        field("language", language.tag)
        field("response_format", "json")
        field("temperature", "0")
        field("prompt", VoiceConfig.speechHint(language))
        body.write(
            ("--$boundary\r\nContent-Disposition: form-data; name=\"file\"; filename=\"question.wav\"\r\n" +
                "Content-Type: audio/wav\r\n\r\n").toByteArray(),
        )
        body.write(wav(pcm))
        body.write("\r\n--$boundary--\r\n".toByteArray())

        val answer = post("/audio/transcriptions", "multipart/form-data; boundary=$boundary", SPEECH_TIMEOUT_MS) {
            body.writeTo(it)
        }
        return answer.optString("text").trim()
    }

    /** Если у большой модели кончился лимит или она молчит, отвечает малая. */
    override fun chat(request: ChatRequest): JSONObject {
        if (request.light) return complete(LIGHT_MODEL, request)
        return try {
            complete(MAIN_MODEL, request)
        } catch (failure: IOException) {
            // С неверным ключом вторая модель откажет точно так же.
            if (failure is AiRefused && failure.status in listOf(401, 403)) throw failure
            complete(LIGHT_MODEL, request)
        }
    }

    private fun complete(model: String, request: ChatRequest): JSONObject {
        val body = JSONObject()
            .put("model", model)
            .put("temperature", 0.2)
            .put("reasoning_effort", if (request.light) "low" else "medium")
            .put("max_completion_tokens", request.maxTokens)
            .put(
                "messages",
                JSONArray()
                    .put(JSONObject().put("role", "system").put("content", request.system))
                    .put(JSONObject().put("role", "user").put("content", request.user)),
            )
            .put(
                "response_format",
                JSONObject().put("type", "json_schema").put(
                    "json_schema",
                    JSONObject().put("name", "answer").put("strict", true).put("schema", request.schema),
                ),
            )
        val answer = post("/chat/completions", "application/json", CHAT_TIMEOUT_MS) {
            it.write(body.toString().toByteArray())
        }
        return try {
            JSONObject(answer.getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content"))
                .put(AiGateway.MODEL, model)
        } catch (broken: JSONException) {
            throw IOException("Unexpected answer of $model", broken)
        }
    }

    private fun post(path: String, type: String, timeout: Int, write: (OutputStream) -> Unit): JSONObject {
        if (key.isBlank()) throw IOException("No key")
        val connection = URL(baseUrl + path).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.connectTimeout = CONNECT_TIMEOUT_MS
            connection.readTimeout = timeout
            connection.setRequestProperty("Authorization", "Bearer $key")
            connection.setRequestProperty("Content-Type", type)
            connection.outputStream.use(write)
            val status = connection.responseCode
            if (status !in 200..299) throw AiRefused(status)
            return JSONObject(connection.inputStream.use { it.readBytes() }.decodeToString())
        } catch (broken: JSONException) {
            throw IOException("Answer is not JSON", broken)
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        fun create(context: Context, key: String): GroqGateway {
            val network = context.getSystemService(ConnectivityManager::class.java)
            return GroqGateway(key, online = {
                network.getNetworkCapabilities(network.activeNetwork)
                    ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
            })
        }
    }
}

/** Заголовок WAV и звук одним куском. */
internal fun wav(pcm: ShortArray): ByteArray {
    val data = pcm.size * 2
    val out = ByteBuffer.allocate(44 + data).order(ByteOrder.LITTLE_ENDIAN)
    out.put("RIFF".toByteArray()).putInt(36 + data).put("WAVEfmt ".toByteArray())
    out.putInt(16).putShort(1).putShort(1)
    out.putInt(VoiceConfig.SAMPLE_RATE).putInt(VoiceConfig.SAMPLE_RATE * 2).putShort(2).putShort(16)
    out.put("data".toByteArray()).putInt(data)
    pcm.forEach(out::putShort)
    return out.array()
}
