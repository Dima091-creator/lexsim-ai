package uz.lexsim.voicecore;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.List;
import org.junit.Test;

public class SpeechTextTest {

    @Test
    public void russianLawReferencesAreReadInFull() {
        assertEquals("Трудовой кодекс, статья 253, часть 2, номер 1234",
            SpeechText.prepare("Трудовой кодекс · Ст. 253, ч. 2, № 1234", VoiceLanguage.RU));
        assertEquals("Восст. 5", SpeechText.prepare("Восст. 5", VoiceLanguage.RU));
    }

    @Test
    public void markupAndLinksAreNotRead() {
        assertEquals("Важно\nнапишите заявление\nИсточник",
            SpeechText.prepare("## **Важно**\n- напишите заявление\n\n[Источник](https://lex.uz/docs/1)", VoiceLanguage.RU));
        assertEquals("raqami 5", SpeechText.prepare("№5 https://lex.uz/docs/1", VoiceLanguage.UZ));
    }

    @Test
    public void longAnswerIsSplitWithoutLosingWords() {
        String text = "Первое предложение ответа. ".repeat(40) + "слово ".repeat(200).trim();
        List<String> parts = SpeechText.split(text, VoiceLanguage.RU);
        assertTrue(parts.size() > 2);
        assertTrue(parts.stream().allMatch(part -> part.length() <= 400));
        assertEquals(text, String.join(" ", parts));
        assertTrue(SpeechText.split("  \n ", VoiceLanguage.UZ).isEmpty());
    }

    @Test
    public void uzbekTextUsesOneSpelling() {
        assertEquals("oʻgʻlim ma'no", UzbekText.normalize("▁o'g‘lim <noise> ma’no"));
        assertEquals("Oʻzbekiston", UzbekText.normalize("Ўзбекистон"));
    }

    @Test
    public void exactRussianTextWinsUnlessItLostSpeech() {
        assertEquals("мне не платят", RussianEngine.choose("мне не плотят", "мне не платят"));
        assertEquals("мне не платят уже третью неделю", RussianEngine.choose("мне не платят уже третью неделю", "мне не"));
        assertEquals("слово", RussianEngine.choose("слово", ""));
    }

    @Test
    public void loudnessGrowsFromSilenceToSpeech() {
        short[] quiet = new short[320];
        short[] speech = new short[320];
        java.util.Arrays.fill(speech, (short) 2000);
        assertEquals(0, VoiceLevel.of(quiet, quiet.length), 0);
        float level = VoiceLevel.of(speech, speech.length);
        assertTrue(level > 0.4f && level < 1f);
        assertFalse(VoiceLevel.of(new short[]{32767}, 1) > 1f);
    }
}
