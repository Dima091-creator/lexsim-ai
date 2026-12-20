package uz.lexsim.voicecore;

/**
 * Голосовое ядро LexSim: вопрос голосом в текст, текст в голос.
 *
 * <p>Все методы вызываются из главного потока, ответы приходят в главный поток.
 */
public interface VoiceCore {

    void setLanguage(VoiceLanguage language);

    /** Слушает один вопрос, не дольше {@link VoiceConfig#MAX_QUESTION_MILLIS}. */
    void listen(ListenCallback callback);

    /** Человек нажал «Готово»: закончить запись и распознать то, что уже сказано. */
    void finishListening();

    void speak(String text, SpeakCallback callback);

    /** Проигрывает готовую запись из assets. */
    void play(String asset, SpeakCallback callback);

    /** Прерывает и запись, и озвучку. Вызовы прерванного действия больше не приходят. */
    void stop();

    void release();

    interface ListenCallback {
        /** Микрофон открыт, можно говорить. */
        void onListening();

        /** Громкость от 0 до 1, для анимации волны. */
        void onLevel(float level);

        void onPartial(String text);

        /** Запись закончена, идёт распознавание. */
        void onProcessing();

        void onResult(RecognitionResult result);

        void onError(RecognitionError error);

        /** Звук вопроса для сравнения движков. Никуда не сохраняется, если этого не сделает вызывающий. */
        default void onRecorded(short[] pcm) {
        }
    }

    interface SpeakCallback extends SpeechEngine.Listener {
        /** Теперь ответ можно прервать голосом. */
        default void onVoiceStopReady() {
        }
    }
}
