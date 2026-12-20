package uz.lexsim.voicecore;

import java.util.EnumMap;
import java.util.Map;

/** Хранит, какой движок распознаёт какой язык. Движок можно заменить в любой момент между вопросами. */
public final class RecognitionRouter {
    private final Map<VoiceLanguage, RecognitionEngine> engines = new EnumMap<>(VoiceLanguage.class);

    public synchronized void use(VoiceLanguage language, RecognitionEngine engine) {
        if (!engine.supports(language)) {
            throw new IllegalArgumentException("Engine does not support " + language.tag);
        }
        engines.put(language, engine);
    }

    /** Возвращает движок или {@code null}, если для языка ничего не подключено. */
    public synchronized RecognitionEngine engineFor(VoiceLanguage language) {
        return engines.get(language);
    }
}
