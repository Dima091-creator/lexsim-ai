package uz.lexsim.voicecore;

import java.text.Normalizer;
import java.util.regex.Pattern;

/** Приводит ответ узбекской модели к обычному письму на латинице. */
final class UzbekText {
    private static final Pattern NOISE =
        Pattern.compile("<(?:blk|sos/eos|noise|music|unk)>", Pattern.CASE_INSENSITIVE);
    private static final String CYRILLIC = "абвгдеёжзийклмнопрстуфхцчшъьэюяўқғҳ";
    private static final String[] LATIN = {"a", "b", "v", "g", "d", "e", "yo", "j", "z", "i", "y", "k", "l", "m", "n",
        "o", "p", "r", "s", "t", "u", "f", "x", "ts", "ch", "sh", "'", "", "e", "yu", "ya", "o'", "q", "g'", "h"};

    private UzbekText() {
    }

    static String normalize(String raw) {
        String input = NOISE.matcher(Normalizer.normalize(raw, Normalizer.Form.NFC)).replaceAll(" ");
        StringBuilder text = new StringBuilder(input.length());
        for (int i = 0; i < input.length(); ++i) {
            char value = input.charAt(i);
            int letter = CYRILLIC.indexOf(Character.toLowerCase(value));
            if (letter < 0) {
                text.append(value == '▁' ? ' ' : value);
                continue;
            }
            String latin = LATIN[letter];
            text.append(Character.isUpperCase(value) && !latin.isEmpty()
                ? Character.toUpperCase(latin.charAt(0)) + latin.substring(1) : latin);
        }
        return text.toString().replaceAll("[‘’ʻʼ`´]", "'")
            .replaceAll("(?i)([og])'", "$1ʻ").replaceAll(" +", " ").trim();
    }
}
