package uz.lexsim.voicecore;

/** Находит начало речи и паузу в конце по громкости. Из ядра Sofi, паузы подстроены под рассказ. */
final class PhraseEndpoint {
    private static final int MIN_SPEECH_MS = 160;
    private static final int BEGIN_WAIT_MS = 7000;
    private static final int ONSET_GRACE_MS = 700;
    private static final int MAX_RECORDING_MS = VoiceConfig.MAX_QUESTION_MILLIS;
    // Final-pass normalization uses the calibrated leading context. The live decoder receives every frame.
    private static final int PREROLL_MS = 640;
    private static final int TAIL_MS = 560;
    private static final double SENSITIVITY = 1.0;

    private final int rate;
    private double background = 28;
    private double backgroundAtOnset = 28;
    private double initialLow = Double.MAX_VALUE;
    private double initialHigh;
    private int total;
    private int voiced;
    private int voiceStart = -1;
    private int voiceEnd;
    private int longestPause;
    private int voicedRun;
    private int strongRun;
    private int strongEnd;
    private boolean sustainedOnset;
    private final double[] roomLevels = new double[24];
    private final double[] orderedLevels = new double[24];
    private int frameCount;
    private double speechLevel;
    private int steady;
    private double steadyLow;
    private double steadyHigh;

    PhraseEndpoint(int rate) {
        this.rate = rate;
    }

    boolean add(short[] pcm, int start, int count) {
        if (count <= 0) return false;
        long sum = 0;
        long squares = 0;
        int peak = 0;
        for (int i = start; i < start + count; ++i) {
            int sample = pcm[i];
            sum += sample;
            squares += (long) sample * sample;
            peak = Math.max(peak, Math.abs(sample));
        }
        return accept(squares, sum, count, peak);
    }

    private boolean accept(long squares, long sum, int count, int peak) {
        if (count <= 0) return false;
        double mean = (double) sum / count;
        double level = Math.sqrt(Math.max(0, (double) squares / count - mean * mean));
        // A sparse high-energy strike must not seed the room floor or the speech peak.
        if (peak >= 12000 && peak > 8 * level && level > Math.max(160, background * 3))
            level = background;
        int start = total;
        total += count;
        // A steady fan already running when the microphone opens is a noise floor, not a speech onset.
        if (start < samples(120)) {
            initialLow = Math.min(initialLow, level);
            initialHigh = Math.max(initialHigh, level);
            if (total >= samples(120) && initialHigh < initialLow * 1.30 && start > 0) {
                background = Math.max(background, initialLow);
                voiced = 0;
                voicedRun = 0;
                strongRun = 0;
                strongEnd = 0;
                sustainedOnset = false;
                voiceStart = -1;
                voiceEnd = 0;
            }
        }
        double scale = SENSITIVITY;
        trackRoom(level);
        double onset = Math.max(36 * scale, background * Math.max(1.2, 2.35 * Math.sqrt(scale)));
        // Weak frames can extend a syllable, but cannot continuously renew the weak threshold.
        boolean recent = voiceStart >= 0 && start - (hasSpeech() ? strongEnd : voiceEnd) <= samples(240);
        double threshold = recent ? Math.max(16 * scale, background * Math.max(1.2, 1.55 * Math.sqrt(scale))) : onset;
        if (hasSpeech() && level >= threshold && level < speechLevel * 0.70) {
            if (steady == 0 || level < steadyHigh * 0.82 || level > steadyLow * 1.22) {
                steady = 0;
                steadyLow = steadyHigh = level;
            }
            steadyLow = Math.min(steadyLow, level);
            steadyHigh = Math.max(steadyHigh, level);
            steady += count;
            if (steady >= samples(320)) background = Math.max(background, steadyLow);
        } else steady = 0;
        if (level >= threshold && steady < samples(320)) {
            double anchor = hasSpeech() ? Math.max(onset, speechLevel * 0.16) : onset;
            strongRun = level >= anchor ? strongRun + count : 0;
            if (strongRun >= samples(40)) strongEnd = total;
            voicedRun += count;
            if (voicedRun >= samples(60) && strongRun >= samples(40)) sustainedOnset = true;
            if (voicedRun >= samples(40) || !hasSpeech()) {
                int runStart = total - voicedRun;
                if (voiceStart < 0) {
                    voiceStart = runStart;
                    backgroundAtOnset = background;
                }
                if (hasSpeech() && voicedRun >= samples(80) && runStart - voiceEnd > longestPause) {
                    longestPause = runStart - voiceEnd;
                }
                // The first strong frames of a new burst must not renew an old pause.
                boolean sameSyllable = recent && runStart - voiceEnd <= samples(240);
                if (!hasSpeech() || sameSyllable || voicedRun >= samples(80)) {
                    voiced += total - Math.max(runStart, voiceEnd);
                    voiceEnd = total;
                    speechLevel = Math.max(level, speechLevel * 0.995);
                    if (voiced >= samples(MIN_SPEECH_MS) && voiceEnd - voiceStart <= samples(380)) sustainedOnset = true;
                }
            }
        } else {
            voicedRun = 0;
            strongRun = 0;
            background = Math.max(10, 0.93 * background + 0.07 * level);
        }
        if (!hasSpeech() && total - voiceEnd > samples(620)) {
            voiceStart = -1;
            voiced = 0;
            sustainedOnset = false;
        }
        if (total >= samples(MAX_RECORDING_MS)) return true;
        if (!hasSpeech()) return silenceExpired(BEGIN_WAIT_MS);
        return endedNaturally();
    }

    // The hard limit may coincide with a complete trailing pause. Do not
    // reject a complete utterance just because the last silent frame hit it.
    boolean endedNaturally() {
        if (!hasSpeech()) return false;
        // A returning word near the boundary gets time to accumulate a confirmed run.
        // The first above-threshold frame can coincide with the endpoint. A
        // returning word still needs the full run before it moves voiceEnd.
        boolean resuming = voicedRun > 0 && voicedRun < samples(80);
        return !resuming && total - voiceEnd >= samples(pauseMs());
    }

    boolean silenceExpired(int waitMs) {
        return !hasSpeech() && total >= samples(waitMs) &&
            (total >= samples(waitMs + ONSET_GRACE_MS) || !startingSpeech());
    }

    private boolean startingSpeech() {
        return voiceStart >= 0 && (voicedRun > 0 || voiced >= samples(80)) && voiceEnd - voiceStart <= samples(400) &&
            total - voiceEnd <= samples(100);
    }

    private void trackRoom(double level) {
        roomLevels[frameCount++ % roomLevels.length] = level;
        if (frameCount < roomLevels.length || frameCount % 6 != 0) return;
        System.arraycopy(roomLevels, 0, orderedLevels, 0, roomLevels.length);
        java.util.Arrays.sort(orderedLevels);
        double quiet = orderedLevels[6];
        boolean roomIsSteady = orderedLevels[18] < quiet * 1.6;
        if (hasSpeech()) quiet = Math.min(quiet, backgroundAtOnset * 1.35 + 12);
        if (quiet > background && (hasSpeech() ? quiet < speechLevel * .58 : voiceStart < 0 && roomIsSteady)) {
            background += (quiet - background) * .38;
        }
    }

    // Человек рассказывает и подбирает слова, поэтому ждём дольше, чем Sofi ждёт команду.
    private int pauseMs() {
        return Math.min(VoiceConfig.MAX_END_PAUSE_MILLIS,
            Math.max(VoiceConfig.END_PAUSE_MILLIS, millis(longestPause) + 500));
    }

    int trailingMs() { return millis(total - voiceEnd); }

    int voicedMs() { return millis(voiced); }

    boolean hasSpeech() {
        return sustainedOnset && voiced >= samples(MIN_SPEECH_MS);
    }

    int firstSample() {
        return voiceStart < 0 ? 0 : Math.max(0, voiceStart - samples(PREROLL_MS));
    }

    int lastSample() {
        return Math.min(total, voiceEnd + samples(TAIL_MS));
    }

    int speechDurationMs() {
        return voiceStart < 0 ? 0 : millis(voiceEnd - voiceStart);
    }

    int trimSamples(short[] audio, int count) {
        int start = firstSample();
        int end = Math.min(count, lastSample());
        if (!hasSpeech() || end <= start) return 0;
        System.arraycopy(audio, start, audio, 0, end - start);
        QuietSpeech.boost(audio, end - start);
        return end - start;
    }

    private int samples(int milliseconds) {
        return milliseconds * rate / 1000;
    }

    private int millis(int count) {
        return (int) ((long) count * 1000 / rate);
    }
}
