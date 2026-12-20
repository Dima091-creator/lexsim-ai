package uz.lexsim.voicecore;

/** Готовый текст вопроса. Приложение кладёт его в поле ввода, отправляет сам человек. */
public final class RecognitionResult {
    public final String text;
    public final VoiceLanguage language;

    public RecognitionResult(String text, VoiceLanguage language) {
        this.text = text;
        this.language = language;
    }
}
