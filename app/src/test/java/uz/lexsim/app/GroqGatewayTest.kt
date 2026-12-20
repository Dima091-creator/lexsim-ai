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
    private var answer: (body: String) -> Pair<Int, String> = { 200 to "{}" }
    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        createContext("/") { exchange ->
            assertEquals("Bearer test-key", exchange.requestHeaders.getFirst("Authorization"))
            val body = exchange.requestBody.readBytes().toString(Charsets.ISO_8859_1)
            bodies += body
            val (status, text) = answer(body)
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
    fun limitOfTheMainModelSwitchesToTheLightOne() {
        answer = { body -> if ("gpt-oss-120b" in body) 429 to "{}" else 200 to completion("{\"ok\":true}") }
        assertTrue(gateway.chat(request).getBoolean("ok"))
        assertEquals(2, bodies.size)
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
