package uz.lexsim.voicecore;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class UzbekSpeechTextTest {
    @Test public void readsLatinAndArticleNumbers() {
        assertEquals("ўзбекистон ғишт учун тўлов", UzbekSpeechText.normalize("O‘zbekiston, g‘isht uchun to‘lov."));
        assertEquals("олти юз ўн биринчи модда", UzbekSpeechText.normalize("611-modda"));
        assertEquals("қонун бўйича", UzbekSpeechText.normalize("Qonun bo‘yicha"));
        assertEquals("йигирма беш фоиз", UzbekSpeechText.normalize("25%"));
    }
}
