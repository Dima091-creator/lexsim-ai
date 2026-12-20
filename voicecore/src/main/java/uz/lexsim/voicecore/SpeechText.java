package uz.lexsim.voicecore;

import java.text.BreakIterator;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Готовит текст к чтению вслух: убирает разметку и раскрывает сокращения из ссылок на законы. */
final class SpeechText {
    /** Короткие куски быстрее начинают звучать и быстрее прерываются. */
    private static final int MAX_PART = 400;

    private SpeechText() {
    }

    static String prepare(String text, VoiceLanguage language) {
        String plain = text
            .replaceAll("\\[([^\\]]+)]\\(https?://[^)]*\\)", "$1")
            .replaceAll("(?i)(?:https?://|www\\.)\\S+", "")
            .replaceAll("(?m)^\\s*(?:#{1,6}\\s+|>\\s?|[-*•]\\s+)", "")
            .replaceAll("\\*\\*|__|`+", "")
            .replace('·', ',');
        if (language == VoiceLanguage.RU) {
            plain = plain
                .replaceAll("(?iu)(?<!\\p{L})ст\\.\\s*(?=\\d)", "статья ")
                .replaceAll("(?iu)(?<!\\p{L})ч\\.\\s*(?=\\d)", "часть ")
                .replaceAll("(?iu)(?<!\\p{L})п\\.\\s*(?=\\d)", "пункт ")
                .replaceAll("№\\s*", "номер ");
        } else if (language == VoiceLanguage.UZ) {
            plain = plain.replaceAll("№\\s*", "raqami ");
        }
        return plain.replaceAll("[ \\t]+", " ").replaceAll(" ?\\n+ ?", "\n").replace(" ,", ",").trim();
    }

    static List<String> split(String text, VoiceLanguage language) {
        List<String> parts = new ArrayList<>();
        BreakIterator sentences = BreakIterator.getSentenceInstance(Locale.forLanguageTag(language.tag));
        sentences.setText(text);
        StringBuilder part = new StringBuilder();
        int from = sentences.first();
        for (int to = sentences.next(); to != BreakIterator.DONE; from = to, to = sentences.next()) {
            String sentence = text.substring(from, to);
            if (part.length() + sentence.length() > MAX_PART) flush(part, parts);
            while (sentence.length() > MAX_PART) {
                int space = sentence.lastIndexOf(' ', MAX_PART);
                int cut = space > 0 ? space : MAX_PART;
                part.append(sentence, 0, cut);
                flush(part, parts);
                sentence = sentence.substring(cut);
            }
            part.append(sentence);
        }
        flush(part, parts);
        return parts;
    }

    private static void flush(StringBuilder part, List<String> parts) {
        String text = part.toString().trim();
        if (!text.isEmpty()) parts.add(text);
        part.setLength(0);
    }
}
