package uz.lexsim.voicecore;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.json.JSONException;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

@RunWith(RobolectricTestRunner.class)
public class StopPhraseTest {

    private static String heard(String first, double confidence, double gap) {
        return "{\"result\":[{\"word\":\"" + first + "\",\"conf\":1,\"start\":1.0,\"end\":1.5},"
            + "{\"word\":\"стоп\",\"conf\":" + confidence + ",\"start\":" + (1.5 + gap) + ",\"end\":" + (1.9 + gap) + "}]}";
    }

    @Test
    public void clearCommandIsAccepted() throws JSONException {
        assertArrayEquals(new double[]{1.0, 2.0}, StopPhrase.find(heard("мадина", .9, .1)), 1e-9);
    }

    @Test
    public void unsureSlowOrDifferentSpeechIsIgnored() throws JSONException {
        assertNull(StopPhrase.find(heard("мадина", .5, .1)));
        assertNull(StopPhrase.find(heard("мадина", .9, 1)));
        assertNull(StopPhrase.find(heard("марина", .9, .1)));
        assertNull(StopPhrase.find("{\"text\":\"\"}"));
    }

    @Test
    public void replyWithTheCommandInsideIsNotListenedOver() {
        assertTrue(StopPhrase.quotedIn("Скажите «Мадина, стоп», и я замолчу."));
        assertFalse(StopPhrase.quotedIn("Мадина подскажет, где остановка."));
    }
}
