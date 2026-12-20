package uz.lexsim.voicecore;

import android.content.Context;
import android.media.MediaRecorder;
import android.media.audiofx.AcousticEchoCanceler;
import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONException;
import org.vosk.Model;
import org.vosk.Recognizer;

/**
 * Пока Мадина говорит, ждёт «Мадина, стоп». Из ядра Sofi, без профиля владельца и музыки.
 * Без эхоподавления не включается: микрофон слышал бы сам ответ.
 */
final class StopListener {
    private static final ExecutorService WORK =
        Executors.newSingleThreadExecutor(work -> new Thread(work, "lexsim-voice-stop"));

    private final Context app;
    private final Runnable ready;
    private final Runnable heard;
    private volatile boolean cancelled;

    private StopListener(Context app, Runnable ready, Runnable heard) {
        this.app = app;
        this.ready = ready;
        this.heard = heard;
    }

    /** Возвращает {@code null}, если на этом устройстве или для этого ответа голосовой STOP невозможен. */
    static StopListener start(Context app, String reply, Runnable ready, Runnable heard) {
        if (!AcousticEchoCanceler.isAvailable() || StopPhrase.quotedIn(reply)) return null;
        StopListener listener = new StopListener(app, ready, heard);
        WORK.execute(listener::listen);
        return listener;
    }

    void cancel() {
        cancelled = true;
    }

    private void listen() {
        if (cancelled) return;
        try (AsrModel.Lease<Model> lease = VoskRussian.acquire(app);
             Recognizer recognizer = new Recognizer(lease.model, Microphone.RATE, StopPhrase.grammar(false))) {
            recognizer.setWords(true);
            recognizer.setEndpointerDelays(5f, .20f, 12f);
            if (cancelled) return;
            try (Microphone mic = new Microphone(Microphone.AEC, MediaRecorder.AudioSource.VOICE_COMMUNICATION)) {
                if (mic.echoEnabled()) listen(mic, recognizer, lease.model);
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        } catch (IOException | JSONException | RuntimeException | LinkageError unavailable) {
            // Кнопка «Стоп» остаётся, поэтому человека не беспокоим.
            android.util.Log.w("LexVoice", "Voice stop is unavailable", unavailable);
        }
    }

    private void listen(Microphone mic, Recognizer recognizer, Model model) throws IOException, JSONException {
        AudioHistory history = new AudioHistory();
        byte[] frame = new byte[Microphone.FRAME_BYTES];
        boolean announced = false;
        while (mic.readFrame(frame, () -> cancelled)) {
            if (!announced) {
                announced = true;
                ready.run();
            }
            history.add(frame);
            if (!recognizer.acceptWaveForm(frame, frame.length)) continue;
            double[] span = StopPhrase.find(recognizer.getResult());
            if (span == null || history.stopBoundary(span[0], span[1]) != 0 || !confirmed(history, span, model)) continue;
            if (!cancelled) heard.run();
            return;
        }
    }

    /** Второй проход по тому же отрезку, где команде мешают похожие слова. */
    private static boolean confirmed(AudioHistory history, double[] span, Model model) throws IOException, JSONException {
        byte[] clip = history.clip(Math.max(0, span[0] - .10), span[1] + .18);
        if (clip == null) return false;
        try (Recognizer check = new Recognizer(model, Microphone.RATE, StopPhrase.grammar(true))) {
            check.setWords(true);
            check.acceptWaveForm(clip, clip.length);
            return StopPhrase.find(check.getFinalResult()) != null;
        }
    }
}
