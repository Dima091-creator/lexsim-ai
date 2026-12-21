package uz.lexsim.voicecore;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class UzbekSpeechText {
    private static final String LATIN = "abdefghijklmnopqrstuvxyz'";
    private static final String CYR = "абдефгҳижклмнопқрстувхйзъ";
    private static final String[] ONES = {"", "бир", "икки", "уч", "тўрт", "беш", "олти", "етти", "саккиз", "тўққиз"};
    private static final String[] TENS = {"", "ўн", "йигирма", "ўттиз", "қирқ", "эллик", "олтмиш", "етмиш", "саксон", "тўқсон"};
    private static final String[] GROUPS = {"", "минг", "миллион", "миллиард", "триллион"};
    private static final Pattern NUMBER = Pattern.compile("([0-9]{1,15})(-модда)?");

    static String normalize(String raw) {
        String s = raw.toLowerCase(Locale.ROOT).replaceAll("[‘’ʻʼ`´]", "'")
            .replace("o'", "ў").replace("g'", "ғ").replace("sh", "ш").replace("ch", "ч")
            .replace("ya", "я").replace("yo", "ё").replace("yu", "ю").replace("ye", "е")
            .replaceAll("(?<!\\p{L})e", "э").replace("%", " фоиз ");
        StringBuilder text = new StringBuilder();
        for (char c : s.toCharArray()) {
            int index = LATIN.indexOf(c);
            text.append(index < 0 ? c : CYR.charAt(index));
        }
        Matcher m = NUMBER.matcher(text);
        StringBuffer out = new StringBuffer();
        while (m.find()) {
            String n = number(Long.parseLong(m.group(1)));
            if (m.group(2) != null) n += (n.endsWith("и") ? "нчи" : "инчи") + " модда";
            m.appendReplacement(out, " " + n + " ");
        }
        return m.appendTail(out).toString().replaceAll("[^а-яёўғқҳ]+", " ").trim();
    }

    private static String number(long value) {
        if (value == 0) return "нол";
        String result = "";
        for (int i = 0; value > 0; i++, value /= 1000) {
            int n = (int)(value % 1000);
            if (n == 0) continue;
            String hundreds = n >= 100 ? ONES[n / 100] + " юз " : "";
            result = hundreds + TENS[n / 10 % 10] + " " + ONES[n % 10] + " " + GROUPS[i] + " " + result;
        }
        return result.trim();
    }
}
