package uz.lexsim.voicecore;

import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;

/**
 * Передаёт звук от микрофона в рабочий поток модели. Очередь не ограничена: вопрос короче минуты
 * занимает до 2 МБ, зато ничего не теряется, пока модель загружается.
 */
abstract class StreamSession implements RecognitionEngine.Session, Runnable {
    private static final short[] END = new short[0];

    final VoiceLanguage language;
    private final RecognitionEngine.Listener listener;
    private final BlockingQueue<short[]> blocks = new LinkedBlockingQueue<>();
    private volatile boolean cancelled;
    private String lastPartial = "";

    StreamSession(VoiceLanguage language, RecognitionEngine.Listener listener) {
        this.language = language;
        this.listener = listener;
    }

    @Override public final void accept(short[] pcm, int count) {
        if (count > 0) blocks.add(java.util.Arrays.copyOf(pcm, count));
    }

    @Override public final void finish() {
        blocks.add(END);
    }

    @Override public final void cancel() {
        cancelled = true;
        blocks.add(END);
    }

    final boolean cancelled() {
        return cancelled;
    }

    /** Следующий кусок звука или {@code null}, когда вопрос закончился или отменён. */
    final short[] next() throws InterruptedException {
        if (cancelled) return null;
        short[] block = blocks.take();
        return block == END || cancelled ? null : block;
    }

    final void partial(String text) {
        if (cancelled || text.isEmpty() || text.equals(lastPartial)) return;
        lastPartial = text;
        listener.onPartial(text);
    }

    /** Возвращает готовый текст; пустая строка означает, что речь не разобрана. */
    abstract String recognize() throws Exception;

    @Override public final void run() {
        try {
            String text = cancelled ? "" : recognize();
            if (cancelled) return;
            if (text.isEmpty()) listener.onError(RecognitionError.NO_SPEECH);
            else listener.onFinal(new RecognitionResult(text, language));
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        } catch (Exception | LinkageError failure) {
            android.util.Log.w("LexVoice", "Recognition failed: " + language.tag, failure);
            if (!cancelled) listener.onError(RecognitionError.ENGINE_FAILED);
        }
    }

    static float[] floats(short[] pcm, int from, int to) {
        float[] samples = new float[to - from];
        for (int i = from; i < to; i++) samples[i - from] = pcm[i] / 32768f;
        return samples;
    }
}
