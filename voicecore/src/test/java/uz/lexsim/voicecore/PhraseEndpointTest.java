package uz.lexsim.voicecore;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.List;
import java.util.Random;
import org.junit.Test;

public class PhraseEndpointTest {
    private static final int FRAME = VoiceConfig.SAMPLE_RATE / 50;
    private final Random random = new Random(1);
    private final PhraseEndpoint phrase = new PhraseEndpoint(VoiceConfig.SAMPLE_RATE);
    private int elapsed;

    /** Возвращает, на какой миллисекунде этого куска запись закончилась, или −1. */
    private int feed(int millis, int loudness) {
        for (int time = 0; time < millis; time += 20) {
            short[] frame = new short[FRAME];
            // Слоги: громкость речи всё время меняется, ровный гул речью не считается.
            double syllable = loudness < 100 ? 1 : .35 + .65 * Math.abs(Math.sin(elapsed / 110.0));
            for (int i = 0; i < FRAME; i++) frame[i] = (short) (random.nextGaussian() * loudness * syllable);
            elapsed += 20;
            if (phrase.add(frame, 0, FRAME)) return time + 20;
        }
        return -1;
    }

    @Test
    public void pauseToThinkDoesNotEndTheQuestion() {
        assertEquals(-1, feed(500, 15));
        assertEquals(-1, feed(3_000, 2_000));
        assertEquals(-1, feed(1_500, 15));
        assertEquals(-1, feed(3_000, 2_000));
        int end = feed(6_000, 15);
        assertTrue("" + end, end >= VoiceConfig.END_PAUSE_MILLIS && end <= VoiceConfig.MAX_END_PAUSE_MILLIS + 100);
        assertTrue(phrase.hasSpeech());
    }

    @Test
    public void silenceEndsWithoutSpeech() {
        int end = feed(10_000, 15);
        assertTrue("" + end, end >= 7_000 && end <= 7_800);
        assertFalse(phrase.hasSpeech());
    }

    @Test
    public void questionStopsAfterOneMinute() {
        feed(500, 15);
        assertEquals(59_500, feed(70_000, 2_000));
    }

    @Test
    public void longStoryIsCutInPauses() {
        short[] story = new short[VoiceConfig.SAMPLE_RATE * 40];
        java.util.Arrays.fill(story, (short) 3_000);
        int pause = VoiceConfig.SAMPLE_RATE * 12;
        java.util.Arrays.fill(story, pause, pause + VoiceConfig.SAMPLE_RATE / 2, (short) 0);

        List<Integer> cuts = SpeechCuts.of(story, story.length);

        assertTrue(cuts.get(1) >= pause && cuts.get(1) <= pause + VoiceConfig.SAMPLE_RATE / 2);
        assertEquals(story.length, (int) cuts.get(cuts.size() - 1));
        for (int i = 1; i < cuts.size(); i++) {
            int length = cuts.get(i) - cuts.get(i - 1);
            assertTrue(length > 0 && length <= VoiceConfig.SAMPLE_RATE * 18);
        }
        assertEquals(List.of(0, 16_000), SpeechCuts.of(story, 16_000));
    }
}
