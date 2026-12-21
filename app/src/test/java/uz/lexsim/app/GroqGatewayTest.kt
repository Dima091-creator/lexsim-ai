package uz.lexsim.app

import com.sun.net.httpserver.HttpServer
import java.io.IOException
import java.net.InetSocketAddress
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import uz.lexsim.app.ai.AiRefused
import uz.lexsim.app.ai.ChatRequest
import uz.lexsim.app.ai.GroqGateway
import uz.lexsim.app.ai.wav
import uz.lexsim.voicecore.VoiceLanguage

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class GroqGatewayTest {
    private val bodies = mutableListOf<String>()
    private val auth = mutableListOf<String>()
    private var answer: (body: String) -> Pair<Int, String> = { 200 to "{}" }
    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        createContext("/") { exchange ->
            auth += exchange.requestHeaders.getFirst("Authorization")
            val body = exchange.requestBody.readBytes().toString(Charsets.ISO_8859_1)
            bodies += body
            val (status, text) = answer(body)
            if (status == 429) exchange.responseHeaders.add("Retry-After", "60")
            val bytes = text.toByteArray()
            exchange.sendResponseHeaders(status, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        start()
    }
    private val gateway = GroqGateway("test-key", { true }, "http://127.0.0.1:${server.address.port}")
    private val request = ChatRequest("system", "user", JSONObject().put("type", "object"), 100)

    @After
    fun stop() = server.stop(0)

    private fun completion(content: String) =
        JSONObject().put("choices", org.json.JSONArray().put(JSONObject().put("message", JSONObject().put("content", content)))).toString()

    @Test
    fun speechCorrectionNeverRetriesOnAnotherKeyOrModel() {
        val client = GroqGateway("first", { true }, "http://127.0.0.1:${server.address.port}", "second")
        answer = { 503 to "{}" }
        val input = "Ish xaqimni berishmayapti"
        assertEquals(input, uz.lexsim.app.ai.UzbekTranscript.correct(client, input))
        assertTrue("gpt-oss-20b" in bodies.single())
    }

    @Test
    fun limitOfTheMainModelSwitchesToTheLightOne() {
        answer = { body -> if ("gpt-oss-120b" in body) 429 to "{}" else 200 to completion("{\"ok\":true}") }
        assertTrue(gateway.chat(request).getBoolean("ok"))
        assertEquals(2, bodies.size)
    }

    @Test
    fun retryAfterReservesLightModelForAnswersAndStopsWhenBothAreLimited() {
        answer = { body -> if ("gpt-oss-120b" in body) 429 to "{}" else 200 to completion("{}") }
        gateway.chat(request)
        val rewrite = ChatRequest("system", "user", JSONObject(), 100, light = true)
        assertEquals(429, assertThrows(AiRefused::class.java) { gateway.chat(rewrite) }.status)
        gateway.chat(request)
        assertEquals(3, bodies.size)
        assertTrue("gpt-oss-20b" in bodies.last())
        answer = { 429 to "{}" }
        repeat(2) {
            assertEquals(429, assertThrows(AiRefused::class.java) { gateway.chat(request) }.status)
        }
        assertEquals(4, bodies.size)
    }

    @Test
    fun backupStaysActiveForChatOnlyAfterUnauthorized() {
        val client = GroqGateway("test-key", { true }, "http://127.0.0.1:${server.address.port}", "backup")
        answer = { if (auth.size == 1) 401 to "{}" else 200 to completion("{}") }
        repeat(2) { client.chat(request) }
        assertEquals(bodies[0], bodies[1])
        answer = { 200 to "{}" }
        client.transcribe(ShortArray(1600), VoiceLanguage.RU)
        assertEquals(listOf("Bearer test-key", "Bearer backup", "Bearer backup", "Bearer test-key"), auth)
    }

    @Test
    fun quotaSwitchesBothModelAndKey() {
        val client = GroqGateway("test-key", { true }, "http://127.0.0.1:${server.address.port}", "backup")
        answer = { if ("120b" in it) 429 to "{}" else 200 to completion("{}") }
        client.chat(request)
        assertEquals(listOf("Bearer test-key", "Bearer backup"), auth)
        assertTrue("20b" in bodies.last())
    }

    @Test
    fun transientFailureOrMalformedReplyRetriesSameQuestionOnBackup() {
        val client = GroqGateway("test-key", { true }, "http://127.0.0.1:${server.address.port}", "backup")
        val schema = JSONObject().put("required", org.json.JSONArray().put("ok"))
        val chat = ChatRequest("system", "question", schema, 100)
        for (bad in listOf(503 to "{}", 408 to "{}", 200 to "bad", 200 to completion("{}"))) {
            answer = { if (auth.last() == "Bearer test-key") bad else 200 to completion("{\"ok\":true}") }
            assertTrue(client.chat(chat).getBoolean("ok"))
            assertEquals(listOf("Bearer test-key", "Bearer backup"), auth.takeLast(2))
            assertEquals(bodies.last(), bodies[bodies.lastIndex - 1])
        }
    }

    @Test
    fun backupCanFailBackToPrimaryAndRetriesAreBounded() {
        val client = GroqGateway("test-key", { true }, "http://127.0.0.1:${server.address.port}", "backup")
        answer = { if (auth.size % 2 == 1) 401 to "{}" else 200 to completion("{}") }
        repeat(2) { client.chat(request) }
        assertEquals(listOf("Bearer test-key", "Bearer backup", "Bearer backup", "Bearer test-key"), auth)
        answer = { 503 to "{}" }
        assertThrows(AiRefused::class.java) { client.chat(request) }
        assertEquals(7, auth.size)
    }

    @Test
    fun bothQuotasPauseWithoutRepeatedRequests() {
        val client = GroqGateway("test-key", { true }, "http://127.0.0.1:${server.address.port}", "backup")
        answer = { 429 to "{}" }
        repeat(2) { assertEquals(429, assertThrows(AiRefused::class.java) { client.chat(request) }.status) }
        assertEquals(listOf("Bearer test-key", "Bearer backup"), auth)
    }

    @Test
    fun independentReserveStillWorksDuringPrimaryCooldown() {
        val url = "http://127.0.0.1:${server.address.port}"
        val client = uz.lexsim.app.ai.ChatFailover(
            GroqGateway("demo", { true }, url), GroqGateway("regular", { true }, url),
        )
        answer = { if (auth.last() == "Bearer demo") 429 to "{}" else 200 to completion("{\"ok\":true}") }
        repeat(2) { assertTrue(client.chat(request).getBoolean("ok")) }
        assertEquals(listOf("Bearer demo", "Bearer demo", "Bearer regular", "Bearer regular"), auth)
    }

    @Test
    fun wrongKeyIsNotRetried() {
        answer = { 401 to "{}" }
        assertEquals(401, assertThrows(AiRefused::class.java) { gateway.chat(request) }.status)
        assertEquals(1, bodies.size)
    }

    @Test
    fun textInsteadOfJsonIsAnError() {
        answer = { 200 to completion("sorry") }
        assertThrows(IOException::class.java) { gateway.chat(request) }
    }

    @Test
    fun speechIsSentAsWavWithLanguage() {
        answer = { 200 to "{\"text\":\" ish haqi \"}" }
        assertEquals("ish haqi", gateway.transcribe(ShortArray(1600), VoiceLanguage.UZ))
        assertTrue("name=\"language\"\r\n\r\nuz\r\n" in bodies.single())
        assertTrue("whisper-large-v3\r\n" in bodies.single())
        gateway.transcribe(ShortArray(1600), VoiceLanguage.RU)
        assertTrue("whisper-large-v3-turbo" in bodies.last())
        assertFalse("name=\"prompt\"" in bodies.last())
    }

    @Test
    fun inventedWordsAreNotAQuestion() {
        answer = { 200 to "{\"text\":\"Davom etadi\",\"segments\":[{\"no_speech_prob\":0.9}]}" }
        assertEquals("", gateway.transcribe(ShortArray(1600), VoiceLanguage.RU))
        answer = { 200 to "{\"text\":\"Продолжение следует...\"}" }
        assertEquals("", gateway.transcribe(ShortArray(1600), VoiceLanguage.RU))
        answer = { 200 to "{\"text\":\"Uyda, ishda, bozorda.\"}" }
        assertEquals("", gateway.transcribe(ShortArray(1600), VoiceLanguage.UZ))
    }

    @Test
    fun wavHeaderDescribesTheSound() {
        val file = ByteBuffer.wrap(wav(shortArrayOf(1, -2))).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(48, file.capacity())
        assertEquals(40, file.getInt(4))
        assertEquals(16_000, file.getInt(24))
        assertEquals(4, file.getInt(40))
        assertEquals(-2, file.getShort(46).toInt())
    }

    @Test
    fun noKeyOrNetworkMeansUnavailable() {
        assertFalse(GroqGateway("", { true }).available)
        assertFalse(GroqGateway("key", { false }).available)
    }
}
