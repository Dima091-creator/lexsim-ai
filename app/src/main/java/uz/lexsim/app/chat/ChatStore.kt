package uz.lexsim.app.chat

import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import uz.lexsim.app.ai.AnswerKind
import uz.lexsim.app.ai.LawAnswer

/** Вопрос и ответ. [answer] равен `null`, пока Мадина ищет. */
data class Exchange(val id: String, val question: String, val askedAt: Long, val answer: LawAnswer? = null)

data class Chat(val id: String, val exchanges: List<Exchange>)

data class ChatHistory(val chats: List<Chat> = emptyList(), val favorites: List<String> = emptyList())

/** Хранит разговоры и избранное на устройстве, в закрытой папке приложения. */
class ChatStore(private val file: File) {
    fun load(): ChatHistory = try {
        if (file.exists()) read(JSONObject(file.readText())) else ChatHistory()
    } catch (_: IOException) {
        ChatHistory()
    } catch (_: JSONException) {
        ChatHistory()
    }

    /** Сначала пишет рядом и только потом заменяет: сбой на середине не испортит историю. */
    @Synchronized
    fun save(history: ChatHistory) {
        try {
            val partial = File(file.path + ".part")
            partial.writeText(write(history).toString())
            Files.move(partial.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
        } catch (_: IOException) {
            // Нет места: разговор остаётся на экране, сохранится при следующем ответе.
        }
    }

    private fun write(history: ChatHistory) = JSONObject()
        .put("favorites", JSONArray(history.favorites))
        .put(
            "chats",
            JSONArray(
                history.chats.map { chat ->
                    JSONObject().put("id", chat.id).put("exchanges", JSONArray(chat.exchanges.mapNotNull(::write)))
                },
            ),
        )

    /** Вопрос без ответа не сохраняется: после перезапуска его уже никто не ищет. */
    private fun write(exchange: Exchange): JSONObject? {
        val answer = exchange.answer ?: return null
        return JSONObject()
            .put("id", exchange.id).put("question", exchange.question).put("askedAt", exchange.askedAt)
            .put("kind", answer.kind.name).put("russian", answer.russian).put("right", answer.right)
            .put("steps", JSONArray(answer.steps)).put("where", answer.where).put("sources", JSONArray(answer.sources))
    }

    private fun read(json: JSONObject) = ChatHistory(
        chats = json.getJSONArray("chats").objects().map { chat ->
            Chat(chat.getString("id"), chat.getJSONArray("exchanges").objects().map(::readExchange))
        }.filter { it.exchanges.isNotEmpty() },
        favorites = json.getJSONArray("favorites").strings(),
    )

    private fun readExchange(json: JSONObject) = Exchange(
        id = json.getString("id"),
        question = json.getString("question"),
        askedAt = json.getLong("askedAt"),
        answer = LawAnswer(
            kind = AnswerKind.valueOf(json.getString("kind")),
            russian = json.getBoolean("russian"),
            right = json.getString("right"),
            steps = json.getJSONArray("steps").strings(),
            where = json.getString("where"),
            sources = json.getJSONArray("sources").strings(),
        ),
    )
}

private fun JSONArray.objects() = List(length(), ::getJSONObject)
private fun JSONArray.strings() = List(length(), ::getString)
