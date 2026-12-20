package uz.lexsim.voicecore;

/** Поднимает тихую запись одним коэффициентом на весь вопрос. Пороги подобраны на стенде Sofi. */
final class QuietSpeech {
    private static final int TARGET = 12_000;
    private static final double MAX_GAIN = 12.0;

    private QuietSpeech() {
    }

    static double gain(int peak) {
        return peak < 32 || peak >= TARGET ? 1 : Math.min(MAX_GAIN, (double) TARGET / peak);
    }

    static void boost(short[] pcm, int count) {
        int peak = 0;
        for (int i = 0; i < count; i++) peak = Math.max(peak, Math.abs((int) pcm[i]));
        double gain = gain(peak);
        if (gain != 1) for (int i = 0; i < count; i++) pcm[i] = (short) Math.round(pcm[i] * gain);
    }
}
