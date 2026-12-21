package uz.lexsim.app

import java.io.File
import java.io.IOException
import org.json.JSONObject
import uz.lexsim.app.ai.AiGateway
import uz.lexsim.app.ai.AiRefused
import uz.lexsim.app.ai.ChatRequest
import uz.lexsim.app.ai.GroqGateway

class DayIsOver(text: String) : RuntimeException(text)

/** Ждёт восстановления минутного лимита, чтобы мерить качество, а не отказы. Повтор на 429 не больше трёх раз. */
class Paced(private val gateway: AiGateway, private val log: File) : AiGateway by gateway {
    private class State(var left: Int = 99_999, var full: Long = 0)
    private val states = HashMap<String, State>()
    var calls = 0
    var spent = 0
    private var day = ""

    init {
        GroqGateway.trace = { model, status, header, usage, trouble ->
            calls++
            val tokens = usage?.optInt("total_tokens") ?: 0
            spent += tokens
            val state = states.getOrPut(model) { State() }
            state.left = header("x-ratelimit-remaining-tokens")?.toIntOrNull() ?: 0
            state.full = System.currentTimeMillis() + millis(header("x-ratelimit-reset-tokens") ?: header("retry-after")?.plus("s") ?: "60s")
            if ("per day" in trouble) day = trouble
            log.appendText(listOf(System.currentTimeMillis(), model, status, usage?.optInt("prompt_tokens"), usage?.optInt("completion_tokens"),
                "req " + header("x-ratelimit-remaining-requests") + "/" + header("x-ratelimit-limit-requests"),
                "tok " + header("x-ratelimit-remaining-tokens") + "/" + header("x-ratelimit-limit-tokens"), trouble).joinToString("\t") + "\n")
        }
    }

    private fun millis(text: String): Long = Regex("([\\d.]+)(ms|s|m|h)").findAll(text).sumOf {
        val n = it.groupValues[1].toDouble()
        (n * when (it.groupValues[2]) { "ms" -> 1.0; "s" -> 1000.0; "m" -> 60_000.0; else -> 3_600_000.0 }).toLong()
    }

    override fun chat(request: ChatRequest): JSONObject {
        val model = if (request.light) "openai/gpt-oss-20b" else "openai/gpt-oss-120b"
        val need = (request.system.length + request.user.length) / 2 + request.maxTokens
        var last: IOException? = null
        repeat(3) {
            val state = states.getOrPut(model) { State() }
            if (state.left < need) Thread.sleep((state.full - System.currentTimeMillis()).coerceIn(0, 65_000) + 500)
            try {
                val reply = gateway.chat(request)
                if (day.isNotEmpty()) throw DayIsOver(day)
                if (request.light || reply.optString(AiGateway.MODEL) == model) return reply
                last = AiRefused(429)
            } catch (failure: IOException) {
                if (day.isNotEmpty()) throw DayIsOver(day)
                last = failure
                if ((failure as? AiRefused)?.status in setOf(401, 403)) throw failure
            }
            Thread.sleep(20_000)
        }
        throw last!!
    }
}
