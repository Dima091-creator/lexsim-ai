package uz.lexsim.app

import android.os.Looper
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import uz.lexsim.app.ai.AiGateway
import uz.lexsim.app.ai.ChatRequest
import uz.lexsim.app.ai.UzbekTranscript
import uz.lexsim.voicecore.VoiceLanguage

@RunWith(RobolectricTestRunner::class)
class UzbekTranscriptTest {
    private val raw = "Ish xaqimni berishmayapti"
    private val fixed = "Ish haqimni berishmayapti"

    private class Fake(var reply: String?) : AiGateway {
        override var available = true
        var calls = 0
        override fun transcribe(pcm: ShortArray, language: VoiceLanguage): String = error("Unexpected audio")
        override fun chat(request: ChatRequest): JSONObject {
            assertTrue(request.light)
            assertTrue(request.bestEffort)
            calls++
            return JSONObject().put("text", reply ?: throw IOException())
        }
    }

    @Test fun acceptsSmallFixAndRejectsChangesOfMeaning() {
        assertEquals(fixed, UzbekTranscript.correct(Fake(fixed), raw))
        fun reject(input: String, output: String?) =
            assertEquals(input, UzbekTranscript.correct(Fake(output), input))
        reject(raw, "Ish haqimni berishyapti")
        reject("Menga 150 000 som kerak", "Menga 250 000 som kerak")
        reject("Menga ikki million som kerak", "Menga uch million som kerak")
        reject(raw, "Advokatga murojaat qiling.")
        reject(raw, null)
        val offline = Fake(fixed).apply { available = false }
        assertEquals(raw, UzbekTranscript.correct(offline, raw))
        assertEquals(0, offline.calls)
    }

    private fun drainUntil(done: () -> Boolean) {
        repeat(200) {
            shadowOf(Looper.getMainLooper()).idle()
            if (done()) return
            Thread.sleep(10)
        }
        fail("Correction timed out")
    }

    @Test fun preservesTypedPrefixAndCanUndo() {
        var received = ""
        val model = AppViewModel(correctSpeech = { received = it; fixed })
        model.edit("Salom.")
        model.dictate(raw, true)
        drainUntil { !model.checkingSpeech }
        assertEquals(raw, received)
        assertEquals("Salom. $fixed", model.draft)
        assertTrue(model.canUndoCorrection)
        model.undoCorrection()
        assertEquals("Salom. $raw", model.draft)
        assertFalse(model.canUndoCorrection)
    }

    @Test fun manualEditWinsAndLocalSpeechSkipsCloud() {
        val ready = CountDownLatch(1)
        val model = AppViewModel(correctSpeech = { ready.countDown(); fixed })
        model.dictate(raw, false)
        assertFalse(model.checkingSpeech)
        assertEquals(raw, model.draft)
        model.edit("")
        model.dictate(raw, true)
        model.edit("Salom")
        assertTrue(ready.await(2, TimeUnit.SECONDS))
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals("Salom", model.draft)
        assertFalse(model.canUndoCorrection)
    }
}
