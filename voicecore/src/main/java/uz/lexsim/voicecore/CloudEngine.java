package uz.lexsim.voicecore;

import java.io.IOException;
import java.util.Arrays;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Распознавание через сервер с запасной моделью на телефоне.
 *
 * <p>Модель телефона слушает параллельно: она показывает слова во время речи и сразу готова
 * ответить, если сервер недоступен, молчит или вернул пустой текст.
 */
public final class CloudEngine implements RecognitionEngine {

    /** Сам запрос к серверу. Приложение решает, к какому именно. */
    public interface Transcriber {
        /** Есть ли сейчас смысл пробовать: ключ задан, сеть подключена, сервер хорош для этого языка. */
        boolean available(VoiceLanguage language);

        /** Звук: моно, 16 бит, {@link VoiceConfig#SAMPLE_RATE}. Вызывается в рабочем потоке. */
        String transcribe(short[] pcm, VoiceLanguage language) throws IOException;
    }

    static final long TIMEOUT_MS = 9_000;

    private final Transcriber cloud;
    private final RecognitionEngine local;
    private final long timeoutMs;
    private final ExecutorService workers = Executors.newCachedThreadPool(work -> new Thread(work, "lexsim-cloud-asr"));

    public CloudEngine(Transcriber cloud, RecognitionEngine local) {
        this(cloud, local, TIMEOUT_MS);
    }

    CloudEngine(Transcriber cloud, RecognitionEngine local, long timeoutMs) {
        this.cloud = cloud;
        this.local = local;
        this.timeoutMs = timeoutMs;
    }

    @Override public boolean supports(VoiceLanguage language) {
        return local.supports(language);
    }

    /** Без сети вопрос распознаёт телефон, поэтому сеть желательна, но не обязательна. */
    @Override public boolean needsNetwork() {
        return false;
    }

    @Override public Session open(VoiceLanguage language, Listener listener) {
        if (!cloud.available(language)) return local.open(language, listener);
        CloudSession session = new CloudSession(language, listener);
        session.backup = local.open(language, session);
        return session;
    }

    private final class CloudSession implements Session, Listener {
        private final VoiceLanguage language;
        private final Listener listener;
        private Session backup;
        private short[] sound = new short[VoiceConfig.SAMPLE_RATE * 8];
        private int length;
        private boolean finishing;
        private boolean fellBack;
        /** Сервер ответил, но слов не услышал: винить сеть нельзя. */
        private boolean heardNothing;
        private boolean closed;
        private RecognitionError backupError;

        CloudSession(VoiceLanguage language, Listener listener) {
            this.language = language;
            this.listener = listener;
        }

        @Override public void accept(short[] pcm, int count) {
            synchronized (this) {
                if (closed || finishing) return;
                if (length + count > sound.length) {
                    sound = Arrays.copyOf(sound, Math.max(sound.length * 2, length + count));
                }
                System.arraycopy(pcm, 0, sound, length, count);
                length += count;
            }
            backup.accept(pcm, count);
        }

        @Override public void finish() {
            short[] question;
            synchronized (this) {
                if (closed || finishing) return;
                finishing = true;
                question = Arrays.copyOf(sound, length);
                sound = new short[0];
            }
            workers.execute(() -> {
                String text = ask(question);
                if (text.isEmpty()) fallBack();
                else if (close()) {
                    backup.cancel();
                    listener.onFinal(new RecognitionResult(text, language, true));
                }
            });
        }

        private String ask(short[] question) {
            Future<String> answer = workers.submit(() -> cloud.transcribe(question, language));
            try {
                String text = answer.get(timeoutMs, TimeUnit.MILLISECONDS);
                if (text == null || text.isBlank()) {
                    heardNothing = true;
                    return "";
                }
                return (language == VoiceLanguage.UZ ? UzbekText.normalize(text) : text).trim();
            } catch (TimeoutException slow) {
                answer.cancel(true);
                android.util.Log.w("LexVoice", "Cloud recognition timed out");
            } catch (ExecutionException failure) {
                android.util.Log.w("LexVoice", "Cloud recognition failed: " + failure.getCause().getMessage());
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            }
            return "";
        }

        /** Запасная модель уже слышала весь вопрос. Если она сломалась раньше, сообщаем об этом сейчас. */
        private void fallBack() {
            RecognitionError failed;
            synchronized (this) {
                if (closed) return;
                fellBack = true;
                failed = backupError;
                if (failed != null) closed = true;
            }
            if (failed != null) listener.onError(failed);
            else backup.finish();
        }

        private synchronized boolean close() {
            if (closed) return false;
            closed = true;
            return true;
        }

        @Override public void cancel() {
            synchronized (this) {
                closed = true;
                sound = new short[0];
            }
            backup.cancel();
        }

        @Override public void onPartial(String text) {
            synchronized (this) {
                if (closed) return;
            }
            listener.onPartial(text);
        }

        @Override public void onFinal(RecognitionResult result) {
            if (close()) listener.onFinal(result);
        }

        @Override public void onError(RecognitionError error) {
            synchronized (this) {
                if (closed) return;
                if (!fellBack) {
                    backupError = error;
                    return;
                }
                closed = true;
            }
            listener.onError(heardNothing && error == RecognitionError.NO_NETWORK ? RecognitionError.NO_SPEECH : error);
        }
    }
}
