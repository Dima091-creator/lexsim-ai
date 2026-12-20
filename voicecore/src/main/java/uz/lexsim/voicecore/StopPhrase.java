package uz.lexsim.voicecore;

import java.util.List;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Решает, сказал ли человек именно «Мадина, стоп». Пороги уверенности и длительности из Sofi. */
final class StopPhrase {
    private static final double MIN_CONFIDENCE = .73;
    /** Похожие слова: если модель слышит их, это не команда. */
    private static final String[] COMPETITORS = {"марина", "машина", "стол", "стоит", "сто", "сколько"};

    private StopPhrase() {
    }

    /** Слова, которые ищет модель. Всё остальное она помечает как {@code [unk]}. */
    static String grammar(boolean withCompetitors) {
        JSONArray grammar = new JSONArray();
        for (String phrase : VoiceConfig.VOICE_STOP_PHRASES_RU) grammar.put(phrase);
        if (withCompetitors) for (String word : COMPETITORS) grammar.put(word);
        return grammar.put("[unk]").toString();
    }

    /** Если ответ сам содержит команду, микрофон услышит её из динамика, поэтому не слушаем вовсе. */
    static boolean quotedIn(String reply) {
        String plain = " " + reply.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", " ").trim() + " ";
        for (String phrase : VoiceConfig.VOICE_STOP_PHRASES_RU) if (plain.contains(" " + phrase + " ")) return true;
        return false;
    }

    /** Начало и конец команды в секундах или {@code null}, если фраза другая или модель не уверена. */
    static double[] find(String json) throws JSONException {
        JSONArray words = new JSONObject(json).optJSONArray("result");
        if (words == null) return null;
        for (String phrase : VoiceConfig.VOICE_STOP_PHRASES_RU) {
            double[] span = match(words, List.of(phrase.split(" ")));
            if (span != null) return span;
        }
        return null;
    }

    private static double[] match(JSONArray words, List<String> phrase) throws JSONException {
        if (words.length() != phrase.size()) return null;
        double start = 0;
        double end = 0;
        for (int i = 0; i < phrase.size(); i++) {
            JSONObject word = words.getJSONObject(i);
            double from = word.optDouble("start", -1);
            double to = word.optDouble("end", -1);
            if (!phrase.get(i).equals(word.optString("word")) || word.optDouble("conf", 0) < MIN_CONFIDENCE) return null;
            if (from < 0 || to <= from) return null;
            if (i == 0) start = from;
            else if (from < end - .03 || from > end + .60) return null;
            end = to;
        }
        return end - start >= .24 && end - start <= 2.4 ? new double[]{start, end} : null;
    }
}
