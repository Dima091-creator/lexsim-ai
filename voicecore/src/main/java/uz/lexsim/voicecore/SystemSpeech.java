package uz.lexsim.voicecore;

import android.content.Context;
import android.media.AudioAttributes;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Системный голос Android. Если голос по умолчанию не знает языка, ищет среди остальных
 * установленных: так узбекский текст может прочитать eSpeak NG.
 */
public final class SystemSpeech implements SpeechEngine {
    private final Context app;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Map<VoiceLanguage, TextToSpeech> voices = new EnumMap<>(VoiceLanguage.class);
    private TextToSpeech speaking;
    /** Меняется при каждой остановке, чтобы события прерванной фразы не попали в новую. */
    private int turn;

    public SystemSpeech(Context context) {
        app = context.getApplicationContext();
    }

    /** Язык проверяется при подключении голоса: заранее Android этого не сообщает. */
    @Override public boolean supports(VoiceLanguage language) {
        return true;
    }

    @Override public void speak(String text, VoiceLanguage language, Listener listener) {
        stop();
        TextToSpeech ready = voices.get(language);
        if (ready != null) start(ready, text, language, listener);
        else connect(null, new ArrayDeque<>(), text, language, turn, listener);
    }

    /** Подключает голоса по одному: сначала выбранный в системе ({@code engine == null}), затем остальные. */
    private void connect(String engine, Deque<String> others, String text, VoiceLanguage language,
                         int token, Listener listener) {
        TextToSpeech[] created = new TextToSpeech[1];
        created[0] = new TextToSpeech(app, status -> main.post(() -> {
            TextToSpeech voice = created[0];
            if (token == turn && status == TextToSpeech.SUCCESS) {
                if (voice.setLanguage(Locale.forLanguageTag(language.tag)) >= TextToSpeech.LANG_AVAILABLE) {
                    voices.put(language, voice);
                    start(voice, text, language, listener);
                    return;
                }
                if (engine == null) {
                    for (TextToSpeech.EngineInfo info : voice.getEngines()) {
                        if (!info.name.equals(voice.getDefaultEngine())) others.add(info.name);
                    }
                }
            }
            voice.shutdown();
            if (token != turn) return;
            if (others.isEmpty()) listener.onFailed();
            else connect(others.poll(), others, text, language, token, listener);
        }), engine);
    }

    private void start(TextToSpeech voice, String text, VoiceLanguage language, Listener listener) {
        List<String> parts = SpeechText.split(SpeechText.prepare(text, language), language);
        if (parts.isEmpty()) {
            listener.onFinished();
            return;
        }
        int token = turn;
        speaking = voice;
        voice.setAudioAttributes(new AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANT)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build());
        String last = id(token, parts.size() - 1);
        String first = id(token, 0);
        voice.setOnUtteranceProgressListener(new UtteranceProgressListener() {
            @Override public void onStart(String id) {
                if (first.equals(id)) main.post(() -> {
                    if (token == turn) listener.onStarted();
                });
            }

            @Override public void onDone(String id) {
                if (last.equals(id)) main.post(() -> end(token, listener::onFinished));
            }

            @Override public void onError(String id) {
                main.post(() -> end(token, listener::onFailed));
            }
        });
        for (int i = 0; i < parts.size(); i++) {
            int mode = i == 0 ? TextToSpeech.QUEUE_FLUSH : TextToSpeech.QUEUE_ADD;
            if (voice.speak(parts.get(i), mode, new Bundle(), id(token, i)) != TextToSpeech.SUCCESS) {
                // Служба голоса могла перезапуститься: в следующий раз подключимся заново.
                voices.remove(language);
                stop();
                voice.shutdown();
                listener.onFailed();
                return;
            }
        }
    }

    private static String id(int token, int part) {
        return token + "/" + part;
    }

    private void end(int token, Runnable event) {
        if (token != turn) return;
        stop();
        event.run();
    }

    @Override public void stop() {
        turn++;
        if (speaking != null) speaking.stop();
        speaking = null;
    }

    @Override public void release() {
        stop();
        voices.values().forEach(TextToSpeech::shutdown);
        voices.clear();
    }
}
