package uz.lexsim.voicecore;

import android.content.Context;
import android.content.res.AssetManager;
import android.os.SystemClock;
import com.k2fsa.sherpa.onnx.OfflineModelConfig;
import com.k2fsa.sherpa.onnx.OfflineRecognizer;
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig;
import com.k2fsa.sherpa.onnx.OfflineStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONException;
import org.json.JSONObject;
import org.vosk.Model;
import org.vosk.Recognizer;

/** Русский: Vosk показывает текст на лету, Zipformer перепроверяет готовую запись. Схема из Sofi. */
public final class RussianEngine implements RecognitionEngine {
    private static final String ASSETS = "ru-zipformer/";
    /** Сколько ждать точную модель, если к концу вопроса она ещё загружается. */
    private static final long WAIT_MS = 4_000;
    private static final long IDLE_MS = 10 * 60_000;

    private static final ExecutorService LOADER =
        Executors.newSingleThreadExecutor(work -> new Thread(work, "lexsim-ru-load"));
    private static final AsrModel<OfflineRecognizer> ACCURATE =
        new AsrModel<>(LOADER, OfflineRecognizer::release, IDLE_MS);

    private final Context app;
    private final ExecutorService worker = Executors.newSingleThreadExecutor(work -> new Thread(work, "lexsim-asr-ru"));

    public RussianEngine(Context context) {
        app = context.getApplicationContext();
    }

    @Override public boolean supports(VoiceLanguage language) {
        return language == VoiceLanguage.RU;
    }

    @Override public boolean needsNetwork() {
        return false;
    }

    @Override public Session open(VoiceLanguage language, Listener listener) {
        ACCURATE.warm(() -> load(app.getAssets()));
        StreamSession session = new StreamSession(language, listener) {
            private short[] audio = new short[VoiceConfig.SAMPLE_RATE * 10];
            private int size;

            @Override String recognize() throws Exception {
                String draft = draft();
                if (cancelled()) return "";
                String exact = exact();
                return cancelled() ? "" : choose(draft, exact);
            }

            private String draft() throws IOException, InterruptedException, JSONException {
                StringBuilder text = new StringBuilder();
                try (AsrModel.Lease<Model> lease = VoskRussian.acquire(app);
                     Recognizer recognizer = new Recognizer(lease.model, VoiceConfig.SAMPLE_RATE)) {
                    for (short[] block; (block = next()) != null; ) {
                        keep(block);
                        if (recognizer.acceptWaveForm(block, block.length)) {
                            append(text, new JSONObject(recognizer.getResult()).optString("text"));
                        } else {
                            String tail = new JSONObject(recognizer.getPartialResult()).optString("partial");
                            partial((text + " " + tail).trim());
                        }
                    }
                    append(text, new JSONObject(recognizer.getFinalResult()).optString("text"));
                }
                return text.toString();
            }

            private void keep(short[] block) {
                if (size + block.length > audio.length) audio = Arrays.copyOf(audio, (size + block.length) * 2);
                System.arraycopy(block, 0, audio, size, block.length);
                size += block.length;
            }

            private String exact() throws InterruptedException {
                try (AsrModel.Lease<OfflineRecognizer> lease = ACCURATE.acquire(SystemClock.elapsedRealtime() + WAIT_MS)) {
                    if (lease == null) return "";
                    PhraseEndpoint speech = new PhraseEndpoint(VoiceConfig.SAMPLE_RATE);
                    int frame = VoiceConfig.SAMPLE_RATE / 50;
                    for (int from = 0; from + frame <= size; from += frame) speech.add(audio, from, frame);
                    int count = speech.trimSamples(audio, size);
                    StringBuilder text = new StringBuilder();
                    List<Integer> cuts = SpeechCuts.of(audio, count);
                    for (int i = 1; i < cuts.size() && !cancelled(); i++) {
                        append(text, decode(lease.model, floats(audio, cuts.get(i - 1), cuts.get(i))));
                    }
                    return text.toString();
                } catch (IOException | RuntimeException | LinkageError unavailable) {
                    android.util.Log.w("LexVoice", "Accurate Russian model is unavailable", unavailable);
                    return "";
                }
            }
        };
        worker.execute(session);
        return session;
    }

    /** Точный текст лучше, кроме случая, когда модель потеряла заметную часть речи. */
    static String choose(String draft, String exact) {
        return words(exact) * 10 >= words(draft) * 6 ? exact : draft;
    }

    private static int words(String text) {
        return text.isBlank() ? 0 : text.trim().split("\\s+").length;
    }

    private static void append(StringBuilder text, String part) {
        if (part.isBlank()) return;
        if (text.length() > 0) text.append(' ');
        text.append(part.trim());
    }

    private static OfflineRecognizer load(AssetManager assets) {
        android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
        OfflineRecognizerConfig config = new OfflineRecognizerConfig();
        config.getFeatConfig().setSampleRate(VoiceConfig.SAMPLE_RATE);
        config.getFeatConfig().setFeatureDim(80);
        config.setDecodingMethod("greedy_search");
        OfflineModelConfig model = config.getModelConfig();
        model.setNumThreads(2);
        model.setProvider("cpu");
        model.setTokens(ASSETS + "tokens.txt");
        model.getTransducer().setEncoder(ASSETS + "encoder.int8.onnx");
        model.getTransducer().setDecoder(ASSETS + "decoder.onnx");
        model.getTransducer().setJoiner(ASSETS + "joiner.int8.onnx");
        return new OfflineRecognizer(assets, config);
    }

    private static String decode(OfflineRecognizer recognizer, float[] samples) {
        OfflineStream stream = recognizer.createStream();
        try {
            stream.acceptWaveform(samples, VoiceConfig.SAMPLE_RATE);
            recognizer.decode(stream);
            return recognizer.getResult(stream).getText().trim().toLowerCase(Locale.ROOT);
        } finally {
            stream.release();
        }
    }
}
