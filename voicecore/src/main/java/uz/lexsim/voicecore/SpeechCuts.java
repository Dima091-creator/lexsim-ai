package uz.lexsim.voicecore;

import java.util.ArrayList;
import java.util.List;

/** Делит длинный рассказ на части в самых тихих местах: точная русская модель рассчитана на короткие фразы. */
final class SpeechCuts {
    private static final int MIN = VoiceConfig.SAMPLE_RATE * 8;
    private static final int MAX = VoiceConfig.SAMPLE_RATE * 18;
    private static final int WINDOW = VoiceConfig.SAMPLE_RATE / 10;
    private static final int STEP = VoiceConfig.SAMPLE_RATE / 50;

    private SpeechCuts() {
    }

    /** Границы частей: первая 0, последняя {@code count}. */
    static List<Integer> of(short[] pcm, int count) {
        List<Integer> cuts = new ArrayList<>();
        int from = 0;
        cuts.add(from);
        while (count - from > MAX) {
            long quietest = Long.MAX_VALUE;
            int cut = from + MAX;
            for (int start = from + MIN; start + WINDOW <= from + MAX; start += STEP) {
                long energy = 0;
                for (int i = start; i < start + WINDOW; i++) energy += (long) pcm[i] * pcm[i];
                if (energy < quietest) {
                    quietest = energy;
                    cut = start + WINDOW / 2;
                }
            }
            cuts.add(cut);
            from = cut;
        }
        cuts.add(count);
        return cuts;
    }
}
