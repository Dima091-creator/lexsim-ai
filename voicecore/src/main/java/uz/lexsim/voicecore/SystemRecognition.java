package uz.lexsim.voicecore;

import android.content.Context;
import android.content.Intent;
import android.media.AudioFormat;
import android.os.Build;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import java.io.IOException;
import java.io.OutputStream;
import java.util.List;

/**
 * Запасное распознавание через службу телефона, обычно Google и обычно через интернет.
 * Служба сама открывает микрофон, поэтому это отдельная ветка, а не {@link RecognitionEngine}.
 * По умолчанию выключено. Все вызовы из главного потока.
 */
public final class SystemRecognition {
    private final Context app;
    private SpeechRecognizer current;

    public SystemRecognition(Context context) {
        app = context.getApplicationContext();
    }

    public boolean available() {
        return SpeechRecognizer.isRecognitionAvailable(app);
    }

    /** Готовую запись служба принимает только с Android 13, и не каждая служба это умеет. */
    public boolean acceptsRecordings() {
        return available() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU;
    }

    void listen(VoiceLanguage language, VoiceCore.ListenCallback callback) {
        start(intent(language), language, callback);
    }

    /** Распознаёт готовую запись: моно, 16 бит, {@link VoiceConfig#SAMPLE_RATE}. */
    public void recognize(short[] pcm, VoiceLanguage language, VoiceCore.ListenCallback callback) {
        if (!acceptsRecordings()) {
            callback.onError(RecognitionError.ENGINE_UNAVAILABLE);
            return;
        }
        try {
            ParcelFileDescriptor[] pipe = ParcelFileDescriptor.createPipe();
            start(intent(language)
                .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, pipe[0])
                .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, 1)
                .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
                .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, VoiceConfig.SAMPLE_RATE),
                language, callback);
            new Thread(() -> feed(pcm, pipe[1]), "lexsim-system-asr").start();
        } catch (IOException failure) {
            callback.onError(RecognitionError.ENGINE_FAILED);
        }
    }

    private static void feed(short[] pcm, ParcelFileDescriptor target) {
        byte[] bytes = new byte[pcm.length * 2];
        for (int i = 0; i < pcm.length; i++) {
            bytes[i * 2] = (byte) pcm[i];
            bytes[i * 2 + 1] = (byte) (pcm[i] >> 8);
        }
        try (OutputStream out = new ParcelFileDescriptor.AutoCloseOutputStream(target)) {
            out.write(bytes);
        } catch (IOException closed) {
            android.util.Log.w("LexVoice", "Speech service stopped reading the recording");
        }
    }

    private static Intent intent(VoiceLanguage language) {
        String tag = switch (language) {
            case RU -> "ru-RU";
            case UZ -> "uz-UZ";
            case EN -> "en-US";
        };
        return new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, tag)
            .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1);
    }

    private void start(Intent intent, VoiceLanguage language, VoiceCore.ListenCallback callback) {
        cancel();
        if (!available()) {
            callback.onError(RecognitionError.ENGINE_UNAVAILABLE);
            return;
        }
        SpeechRecognizer recognizer = SpeechRecognizer.createSpeechRecognizer(app);
        current = recognizer;
        recognizer.setRecognitionListener(new RecognitionListener() {
            @Override public void onReadyForSpeech(Bundle params) {
                if (current == recognizer) callback.onListening();
            }

            /** Служба сообщает громкость примерно от −2 до 10 дБ. */
            @Override public void onRmsChanged(float rms) {
                if (current == recognizer) callback.onLevel(Math.max(0, Math.min(1, (rms + 2) / 12)));
            }

            @Override public void onEndOfSpeech() {
                if (current == recognizer) callback.onProcessing();
            }

            @Override public void onPartialResults(Bundle results) {
                String text = text(results);
                if (current == recognizer && !text.isEmpty()) callback.onPartial(text);
            }

            @Override public void onResults(Bundle results) {
                if (current != recognizer) return;
                cancel();
                String text = text(results);
                if (text.isEmpty()) callback.onError(RecognitionError.NO_SPEECH);
                else callback.onResult(new RecognitionResult(text, language));
            }

            @Override public void onError(int error) {
                if (current != recognizer) return;
                cancel();
                callback.onError(reason(error));
            }

            @Override public void onBeginningOfSpeech() {
            }

            @Override public void onBufferReceived(byte[] buffer) {
            }

            @Override public void onEvent(int type, Bundle params) {
            }
        });
        recognizer.startListening(intent);
    }

    private static String text(Bundle results) {
        List<String> texts = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        return texts == null || texts.isEmpty() || texts.get(0) == null ? "" : texts.get(0).trim();
    }

    private static RecognitionError reason(int error) {
        return switch (error) {
            case SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> RecognitionError.NO_SPEECH;
            case SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> RecognitionError.NO_NETWORK;
            case SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> RecognitionError.NO_MICROPHONE_PERMISSION;
            case SpeechRecognizer.ERROR_AUDIO, SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> RecognitionError.MICROPHONE_BUSY;
            case SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED, SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ->
                RecognitionError.ENGINE_UNAVAILABLE;
            default -> RecognitionError.ENGINE_FAILED;
        };
    }

    void finish() {
        if (current != null) current.stopListening();
    }

    public void cancel() {
        SpeechRecognizer recognizer = current;
        current = null;
        if (recognizer != null) {
            recognizer.cancel();
            recognizer.destroy();
        }
    }
}
