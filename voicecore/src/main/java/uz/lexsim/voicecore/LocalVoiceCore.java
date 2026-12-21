package uz.lexsim.voicecore;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.content.res.AssetFileDescriptor;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.os.Handler;
import android.os.Looper;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Управляет микрофоном, распознаванием и озвучкой: одновременно идёт только что-то одно. */
public final class LocalVoiceCore implements VoiceCore {
    private static final int LEVEL_EVERY_FRAMES = 3;

    private final Context app;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService capture = Executors.newSingleThreadExecutor(work -> new Thread(work, "lexsim-mic"));
    private final RecognitionRouter router = new RecognitionRouter();
    private final SystemRecognition system;
    private final SpeechEngine speech;
    private final AudioManager audio;
    private AudioFocusRequest focus;
    private VoiceLanguage language = VoiceLanguage.RU;
    private boolean useSystemRecognition;
    private final boolean offlineModels;
    private Question question;
    private Reply reply;

    public LocalVoiceCore(Context context) {
        this(context, true);
    }

    /** {@code offlineModels} выключен в лёгкой сборке: моделей в APK нет, распознаёт только сервер. */
    public LocalVoiceCore(Context context, boolean offlineModels) {
        this.offlineModels = offlineModels;
        app = context.getApplicationContext();
        audio = app.getSystemService(AudioManager.class);
        system = new SystemRecognition(app);
        speech = SpeechFactory.create(app);
        router.use(VoiceLanguage.RU, offlineModels ? new RussianEngine(app) : new NoModelEngine());
        router.use(VoiceLanguage.UZ, offlineModels ? new UzbekEngine(app) : new NoModelEngine());
    }

    /** Сюда подключается серверное распознавание, если узбекская модель на телефоне окажется слабой. */
    public RecognitionRouter router() {
        return router;
    }

    /** Вопросы распознаёт сервер, а модели телефона остаются запасными. */
    public void useCloud(CloudEngine.Transcriber cloud) {
        for (VoiceLanguage each : VoiceLanguage.values()) {
            RecognitionEngine local = router.engineFor(each);
            if (local != null) router.use(each, new CloudEngine(cloud, local));
        }
    }

    /** Запасной вариант: распознаёт служба телефона, а не модели внутри приложения. */
    public void useSystemRecognition(boolean enabled) {
        useSystemRecognition = enabled;
    }

    @Override public void setLanguage(VoiceLanguage language) {
        this.language = language;
    }

    @Override public void listen(ListenCallback callback) {
        stop();
        if (!microphoneAllowed()) {
            callback.onError(RecognitionError.NO_MICROPHONE_PERMISSION);
            return;
        }
        if (useSystemRecognition) {
            system.listen(language, callback);
            return;
        }
        RecognitionEngine engine = router.engineFor(language);
        if (engine == null) {
            callback.onError(RecognitionError.ENGINE_UNAVAILABLE);
            return;
        }
        takeFocus(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE);
        Question next = new Question(callback);
        question = next;
        next.session = engine.open(language, next);
        capture.execute(next::record);
    }

    @Override public void finishListening() {
        if (question != null) question.finishRequested = true;
        system.finish();
    }

    @Override public void speak(String text, SpeakCallback callback) {
        stop();
        Reply next = new Reply(text, callback);
        reply = next;
        takeFocus(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT);
        speech.speak(text, language, next);
    }

    @Override public void play(String asset, SpeakCallback callback) {
        stop();
        Reply next = new Reply("", callback);
        reply = next;
        takeFocus(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT);
        MediaPlayer player = new MediaPlayer();
        next.player = player;
        player.setAudioAttributes(speechAttributes());
        player.setOnPreparedListener(ready -> {
            if (reply != next) return;
            ready.start();
            next.onStarted();
        });
        player.setOnCompletionListener(done -> next.onFinished());
        player.setOnErrorListener((failed, what, extra) -> {
            next.onFailed();
            return true;
        });
        try (AssetFileDescriptor file = app.getAssets().openFd(asset)) {
            player.setDataSource(file);
            player.prepareAsync();
        } catch (IOException | IllegalStateException failure) {
            next.onFailed();
        }
    }

    @Override public void stop() {
        Question asked = question;
        question = null;
        if (asked != null) asked.cancel();
        system.cancel();
        Reply spoken = reply;
        reply = null;
        if (spoken != null) spoken.close();
        releaseFocus();
    }

    @Override public void release() {
        stop();
        speech.release();
        capture.shutdown();
    }

    private boolean microphoneAllowed() {
        return app.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
    }

    private static AudioAttributes speechAttributes() {
        return new AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANT)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build();
    }

    /** Музыка замолкает на время вопроса и ответа. Если система откажет, голос всё равно работает. */
    private void takeFocus(int gain) {
        focus = new AudioFocusRequest.Builder(gain).setAudioAttributes(speechAttributes()).build();
        audio.requestAudioFocus(focus);
    }

    private void releaseFocus() {
        if (focus != null) audio.abandonAudioFocusRequest(focus);
        focus = null;
    }

    private static short[] shorts(byte[] bytes) {
        short[] pcm = new short[bytes.length / 2];
        for (int i = 0; i < pcm.length; i++) pcm[i] = (short) ((bytes[i * 2] & 255) | bytes[i * 2 + 1] << 8);
        return pcm;
    }

    /** Один вопрос: запись на потоке микрофона, события в главный поток. */
    private final class Question implements RecognitionEngine.Listener {
        private final ListenCallback callback;
        private RecognitionEngine.Session session;
        private volatile boolean cancelled;
        private volatile boolean finishRequested;

        Question(ListenCallback callback) {
            this.callback = callback;
        }

        void record() {
            try {
                Capture.run(Microphone::new, this::read, () -> cancelled, () -> post(callback::onListening));
            } catch (Capture.Failure | Microphone.Muted busy) {
                fail(RecognitionError.MICROPHONE_BUSY, busy);
            } catch (IOException | RuntimeException failure) {
                fail(RecognitionError.ENGINE_FAILED, failure);
            }
        }

        private Void read(Capture.Input mic, Runnable first) throws IOException {
            PhraseEndpoint phrase = new PhraseEndpoint(Microphone.RATE);
            ByteArrayOutputStream recorded = new ByteArrayOutputStream(Microphone.RATE * 2 * 8);
            byte[] frame = new byte[Microphone.FRAME_BYTES];
            for (int frames = 0; mic.readFrame(frame, () -> cancelled || finishRequested); frames++) {
                if (frames == 0) first.run();
                recorded.write(frame, 0, frame.length);
                short[] pcm = shorts(frame);
                session.accept(pcm, pcm.length);
                if (frames % LEVEL_EVERY_FRAMES == 0) {
                    float level = VoiceLevel.of(pcm, pcm.length);
                    post(() -> callback.onLevel(level));
                }
                if (phrase.add(pcm, 0, pcm.length)) break;
            }
            if (cancelled) return null;
            if (!phrase.hasSpeech()) {
                session.cancel();
                post(() -> end(() -> callback.onError(RecognitionError.NO_SPEECH)));
                return null;
            }
            short[] all = shorts(recorded.toByteArray());
            post(() -> {
                callback.onProcessing();
                callback.onRecorded(all);
            });
            session.finish();
            return null;
        }

        private void fail(RecognitionError error, Exception cause) {
            android.util.Log.w("LexVoice", "Recording failed", cause);
            session.cancel();
            post(() -> end(() -> callback.onError(error)));
        }

        void cancel() {
            cancelled = true;
            session.cancel();
        }

        private void post(Runnable event) {
            main.post(() -> {
                if (question == this) event.run();
            });
        }

        /** Вопрос закончен: микрофон можно открывать снова уже из самого ответа. */
        private void end(Runnable event) {
            question = null;
            cancelled = true;
            releaseFocus();
            event.run();
        }

        @Override public void onPartial(String text) {
            post(() -> callback.onPartial(text));
        }

        @Override public void onFinal(RecognitionResult result) {
            post(() -> end(() -> callback.onResult(result)));
        }

        @Override public void onError(RecognitionError error) {
            post(() -> end(() -> callback.onError(error)));
        }
    }

    /** Один ответ: системный голос или готовая запись плюс ожидание «Мадина, стоп». */
    private final class Reply implements SpeechEngine.Listener {
        private final String text;
        private final SpeakCallback callback;
        private MediaPlayer player;
        private StopListener stopListener;

        Reply(String text, SpeakCallback callback) {
            this.text = text;
            this.callback = callback;
        }

        @Override public void onStarted() {
            if (reply != this) return;
            callback.onStarted();
            if (reply != this || !offlineModels || !VoiceConfig.supportsVoiceStop(language) || !microphoneAllowed()) return;
            stopListener = StopListener.start(app, text,
                () -> main.post(() -> {
                    if (reply == this) callback.onVoiceStopReady();
                }),
                () -> main.post(this::onFinished));
        }

        @Override public void onFinished() {
            end(callback::onFinished);
        }

        @Override public void onFailed() {
            end(callback::onFailed);
        }

        private void end(Runnable event) {
            if (reply != this) return;
            stop();
            event.run();
        }

        void close() {
            if (stopListener != null) stopListener.cancel();
            speech.stop();
            if (player != null) player.release();
        }
    }
}
