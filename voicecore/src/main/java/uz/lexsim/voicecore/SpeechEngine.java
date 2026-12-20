package uz.lexsim.voicecore;

/** Один способ озвучить текст: системный голос Android или голос с сервера. Работает в главном потоке. */
public interface SpeechEngine {

    boolean supports(VoiceLanguage language);

    void speak(String text, VoiceLanguage language, Listener listener);

    /** Замолчать. Слушатель прерванной фразы больше не вызывается. */
    void stop();

    void release();

    interface Listener {
        void onStarted();

        void onFinished();

        void onFailed();
    }
}
