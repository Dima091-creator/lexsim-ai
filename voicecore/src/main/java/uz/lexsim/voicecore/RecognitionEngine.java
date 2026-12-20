package uz.lexsim.voicecore;

/**
 * Один способ превратить речь в текст: модель на телефоне или сервер.
 *
 * <p>Движок получает только звук и ничего не знает о микрофоне, поэтому серверный вариант
 * подключается через {@link RecognitionRouter} без изменений в {@link VoiceCore} и экранах.
 */
public interface RecognitionEngine {

    boolean supports(VoiceLanguage language);

    boolean needsNetwork();

    /** Начинает новый вопрос. Ответы приходят в {@code listener} из рабочего потока. */
    Session open(VoiceLanguage language, Listener listener);

    interface Session {
        /** Звук: моно, 16 бит, {@link VoiceConfig#SAMPLE_RATE}. Массив после вызова используется повторно. */
        void accept(short[] pcm, int count);

        /** Речь закончилась. Дальше движок вызывает {@code onFinal} или {@code onError}. */
        void finish();

        /** Вопрос отменён. После этого движок молчит. */
        void cancel();
    }

    interface Listener {
        void onPartial(String text);

        void onFinal(RecognitionResult result);

        void onError(RecognitionError error);
    }
}
