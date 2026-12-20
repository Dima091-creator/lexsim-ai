package uz.lexsim.app.lab

import java.io.File
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceLabTest {
    @Test
    fun wordErrorsCountOnlyDifferentWords() {
        assertEquals(0, wordErrors("Oʻzim yozdim, toʻlashmadi!", "o'zim yozdim to‘lashmadi"))
        assertEquals(1, wordErrors("мне не платят зарплату", "мне не платит зарплату"))
        assertEquals(2, wordErrors("ещё два слова", "еще"))
        assertEquals(3, wordErrors("раз два три", ""))
        assertEquals(1, wordErrors("раз два", "раз и два"))
    }

    @Test
    fun recordingIsReadBackUnchanged() {
        val file = File.createTempFile("lab", ".wav")
        val pcm = shortArrayOf(0, 1, -1, Short.MAX_VALUE, Short.MIN_VALUE)
        writeWav(file, pcm)
        assertArrayEquals(pcm, readWav(file))
        file.delete()
    }

    @Test
    fun ownerReadsThirtyDifferentPhrases() {
        assertEquals(30, prompts.map { it.id }.toSet().size)
        assertEquals(20, prompts.count { it.speech == Speech.UZ || it.speech == Speech.UZ_LONG })
    }

    @Test
    fun tableKeepsQuotesAndSeparators() {
        val row = csv(listOf(Measured(prompts.first(), "телефон, uz", "a \"b\"; c", null, 1f, 10)))
        assertTrue(row, row.contains("\"a \"\"b\"\"; c\""))
    }
}
