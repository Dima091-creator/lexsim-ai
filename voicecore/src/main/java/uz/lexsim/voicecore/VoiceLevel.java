package uz.lexsim.voicecore;

/** Громкость для волны: тихая комната около 0, обычная речь примерно 0,4–0,9. */
final class VoiceLevel {
    private static final double QUIET_DB = -55;
    private static final double LOUD_DB = -15;

    private VoiceLevel() {
    }

    static float of(short[] pcm, int count) {
        double sum = 0;
        for (int i = 0; i < count; i++) sum += (double) pcm[i] * pcm[i];
        double db = 20 * Math.log10(Math.sqrt(sum / count) / 32768 + 1e-9);
        return (float) Math.max(0, Math.min(1, (db - QUIET_DB) / (LOUD_DB - QUIET_DB)));
    }
}
