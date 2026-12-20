package uz.lexsim.voicecore;

import java.util.List;

/** Решения владельца о работе голоса, собранные в одном месте. */
public final class VoiceConfig {
    public static final int SAMPLE_RATE = 16_000;

    /** В Sofi предел 20 секунд. Здесь люди описывают ситуацию, а не дают команду. */
    public static final int MAX_QUESTION_MILLIS = 60_000;

    /** Тишина, после которой запись заканчивается сама. Если человек говорит с паузами, ждём дольше. */
    static final int END_PAUSE_MILLIS = 1_800;
    static final int MAX_END_PAUSE_MILLIS = 3_200;

    /** Спросить может любой, поэтому проверка голоса владельца (CAM++) выключена. */
    public static final boolean SPEAKER_CHECK_ENABLED = false;

    /** Голосом ответ прерывается только на русском. Для остальных языков есть кнопка «Стоп». */
    public static final List<String> VOICE_STOP_PHRASES_RU = List.of("мадина стоп");

    /** Слова, которые распознавание узбекской речи должно узнавать увереннее. */
    public static final List<String> HOTWORDS_UZ = List.of(
            "ish haqi",
            "ijara",
            "ajrashish",
            "aliment",
            "nafaqa",
            "pensiya",
            "iste'molchi",
            "mehnat shartnomasi",
            "ishdan bo'shatish");

    /**
     * Подсказка серверному распознаванию: задаёт алфавит и знакомит с частыми словами.
     * По-русски её нет: качество и так хорошее, а на тихой записи модель повторяет подсказку вместо вопроса.
     */
    public static String speechHint(VoiceLanguage language) {
        return switch (language) {
            case UZ -> "Assalomu alaykum. Menga aytib bering, nima qilsam boʻladi? Uyda, ishda, bozorda, doʻkonda, "
                + "qoʻshnim, bolalarim, pul, oylik, kecha, bugun. " + String.join(", ", HOTWORDS_UZ) + ".";
            case RU, EN -> "";
        };
    }

    private VoiceConfig() {
    }

    public static boolean supportsVoiceStop(VoiceLanguage language) {
        return language == VoiceLanguage.RU;
    }
}
