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
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import uz.lexsim.app.law.LawText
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
    backupKey: String = "",
) : AiGateway {

    private val chatKeys = listOf(key, backupKey).filter(String::isNotBlank).distinct()
    @Volatile private var preferred = 0
    override val available: Boolean get() = chatKeys.isNotEmpty() && online()

    private val retryAt = ConcurrentHashMap<String, Long>()

    private fun paused(model: String): Boolean =
        retryAt[model]?.let { System.nanoTime() - it < 0 } == true

    override fun transcribe(pcm: ShortArray, language: VoiceLanguage): String {
        val boundary = "lexsim-${UUID.randomUUID()}"
        val body = ByteArrayOutputStream(pcm.size * 2 + 1024)
        fun field(name: String, value: String) = body.write(
            "--$boundary\r\nContent-Disposition: form-data; name=\"$name\"\r\n\r\n$value\r\n".toByteArray(),
        )
        field("model", if (language == VoiceLanguage.UZ) SPEECH_MODEL_UZ else SPEECH_MODEL)
        field("language", language.tag)
        field("response_format", "verbose_json")
        field("temperature", "0")
        val hint = VoiceConfig.speechHint(language)
        if (hint.isNotEmpty()) field("prompt", hint)
        body.write(
            ("--$boundary\r\nContent-Disposition: form-data; name=\"file\"; filename=\"question.wav\"\r\n" +
                "Content-Type: audio/wav\r\n\r\n").toByteArray(),
        )
        body.write(wav(pcm))
        body.write("\r\n--$boundary--\r\n".toByteArray())

        val answer = post("/audio/transcriptions", "multipart/form-data; boundary=$boundary", SPEECH_TIMEOUT_MS) {
            body.writeTo(it)
        }
        val text = answer.optString("text").trim()
        return if (isSilence(answer) || isEcho(text, hint) || INVENTED.containsMatchIn(text)) "" else text
    }

    /** На тишине и шуме модель придумывает слова, но сама помечает, что речи не было. */
    private fun isSilence(answer: JSONObject): Boolean {
        val segments = answer.optJSONArray("segments") ?: return false
        return segments.length() > 0 && (0 until segments.length()).all {
            segments.getJSONObject(it).optDouble("no_speech_prob", 0.0) > 0.6
        }
    }

    /** На неразборчивой записи модель повторяет слова подсказки. */
    private fun isEcho(text: String, hint: String): Boolean {
        val known = LawText.norm(hint).split(' ').toSet()
        val words = LawText.norm(text).split(' ').filter(String::isNotEmpty)
        return hint.isNotEmpty() && words.size >= 3 && words.all { it in known }
    }

    /** У ключей организации общая квота модели. При 429 переключаем и ключ, и модель. */
    override fun chat(request: ChatRequest): JSONObject {
        if (chatKeys.isEmpty()) throw IOException("No chat key")
        val first = preferred
        val second = (first + 1) % chatKeys.size
        if (request.light && paused(MAIN_MODEL)) throw AiRefused(429)
        val models = if (request.light) listOf(LIGHT_MODEL) else listOf(MAIN_MODEL, LIGHT_MODEL)
        val rejected = mutableSetOf<Int>()
        var last: IOException = AiRefused(429)
        var attempts = 0
        for (model in models) {
            if (paused(model)) continue
            // Если основная модель исчерпала квоту, малую запрашиваем с другим ключом.
            val order = if (model == LIGHT_MODEL && !request.light) listOf(second, first) else listOf(first, second)
            for (index in order.distinct()) {
                if (index in rejected) continue
                attempts++
                try {
                    val reply = complete(model, request, chatKeys[index])
                    if (first in rejected) preferred = index
                    return reply
                } catch (failure: IOException) {
                    if (request.bestEffort) throw failure
                    last = failure
                    val status = (failure as? AiRefused)?.status
                    if (status == 401 || status == 403) rejected += index
                    if (attempts >= 3 || (attempts >= 2 && failure is java.io.InterruptedIOException)) throw failure
                    if (status == 429) break
                }
            }
        }
        throw last
    }

    private fun complete(model: String, request: ChatRequest, token: String): JSONObject {
        if (paused(model)) throw AiRefused(429)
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
        val payload = body.toString().toByteArray()
        val timeout = if (request.bestEffort) 4_000 else CHAT_TIMEOUT_MS
        val answer = post("/chat/completions", "application/json", timeout, model, token) {
            it.write(payload)
        }
        return try {
            val reply = JSONObject(answer.getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content"))
            val required = request.schema.optJSONArray("required")
            if (required != null && (0 until required.length()).any { reply.isNull(required.getString(it)) }) {
                throw IOException("Incomplete chat response")
            }
            reply.put(AiGateway.MODEL, model)
        } catch (broken: JSONException) {
            throw IOException("Unexpected answer of $model", broken)
        }
    }

    private fun post(
        path: String, type: String, timeout: Int, chatModel: String? = null,
        token: String = key, write: (OutputStream) -> Unit,
    ): JSONObject {
        if (token.isBlank()) throw IOException("No key")
        val connection = URL(baseUrl + path).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.connectTimeout = CONNECT_TIMEOUT_MS
            connection.readTimeout = timeout
            connection.setRequestProperty("Authorization", "Bearer $token")
            connection.setRequestProperty("Content-Type", type)
            connection.outputStream.use(write)
            val status = connection.responseCode
            if (status == 429 && chatModel != null) {
                val seconds = connection.getHeaderFieldInt("Retry-After", 0)
                if (seconds > 0) retryAt[chatModel] = System.nanoTime() + TimeUnit.SECONDS.toNanos(seconds.toLong())
            }
            if (status !in 200..299) throw AiRefused(status)
            return JSONObject(connection.inputStream.use { it.readBytes() }.decodeToString())
        } catch (broken: JSONException) {
            throw IOException("Answer is not JSON", broken)
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        /** Концовки роликов, на которых модель училась: она пишет их вместо тишины. */
        private val INVENTED = Regex(
            "(?:\u043F\u0440\u043E\u0434\u043E\u043B\u0436\u0435\u043D\u0438\u0435 \u0441\u043B\u0435\u0434\u0443\u0435\u0442|\u0441\u0443\u0431\u0442\u0438\u0442\u0440\u044B|\u0440\u0435\u0434\u0430\u043A\u0442\u043E\u0440 \u0441\u0443\u0431\u0442\u0438\u0442\u0440\u043E\u0432|\u0441\u043F\u0430\u0441\u0438\u0431\u043E \u0437\u0430 (\u043F\u0440\u043E\u0441\u043C\u043E\u0442\u0440|\u0432\u043D\u0438\u043C\u0430\u043D\u0438\u0435)|davomi bor|eʼtiboringiz uchun rahmat)",
            RegexOption.IGNORE_CASE,
        )

        fun create(context: Context, key: String, backupKey: String = ""): GroqGateway {
            val network = context.getSystemService(ConnectivityManager::class.java)
            return GroqGateway(key, backupKey = backupKey, online = {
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
