package com.theneru.knocker.ai;

import java.util.Locale;
import java.util.regex.Pattern;

/** Detects whether the player writes in Ukrainian or Russian (mixed speech is common). */
public enum Lang {
    RU("русском"),
    UK("украинском");

    /** Prepositional form for the prompt: "отвечай на русском". */
    public final String promptName;

    Lang(String promptName) {
        this.promptName = promptName;
    }

    private static final Pattern UK_LETTERS = Pattern.compile("[іїєґІЇЄҐ]");
    private static final Pattern RU_LETTERS = Pattern.compile("[ыэъёЫЭЪЁ]");
    private static final Pattern UK_WORDS = Pattern.compile(
        "(?iu)(^|[^\\p{L}])(що|шо|як|де|чому|навіщо|але|тепер|зараз|дуже|будь ласка|дякую|привіт|бувай|мені|ти|він|вона|воно|ми|ви|вони|ні|можеш|можна|йди|іди|ходімо|гаразд|добре|звідки|куди|коли|хто|бачиш|знаєш|розкажи|чекай|зачекай|подивись)(?=$|[^\\p{L}])"
    );

    /**
     * @param text     what the player wrote
     * @param previous the language used in the conversation so far (kept for ambiguous short replies)
     */
    public static Lang detect(String text, Lang previous) {
        if (text == null || text.isBlank()) {
            return previous;
        }
        int uk = count(UK_LETTERS, text) * 3;
        int ru = count(RU_LETTERS, text) * 3;
        String low = text.toLowerCase(Locale.ROOT);
        var m = UK_WORDS.matcher(low);
        while (m.find()) {
            uk++;
        }
        if (uk > ru) {
            return UK;
        }
        if (ru > uk) {
            return RU;
        }
        return previous;
    }

    public static Lang fromConfig(String value, Lang fallback) {
        if (value == null) {
            return fallback;
        }
        return switch (value.trim().toLowerCase(Locale.ROOT)) {
            case "uk", "ua", "ukrainian", "українська" -> UK;
            case "ru", "russian", "русский" -> RU;
            default -> fallback;
        };
    }

    private static int count(Pattern p, String s) {
        int n = 0;
        var m = p.matcher(s);
        while (m.find()) {
            n++;
        }
        return n;
    }
}
