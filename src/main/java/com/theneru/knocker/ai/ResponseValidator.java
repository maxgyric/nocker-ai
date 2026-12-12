package com.theneru.knocker.ai;

import java.lang.Character.UnicodeBlock;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Checks and tidies the model's chat line before it reaches the player. Pure logic, unit-tested. */
public final class ResponseValidator {
    public static final int MAX_CHARS = 360;

    public enum Problem { NONE, EMPTY, FOREIGN_SCRIPT, REPEAT, PARROT, TOO_LONG_JSON }

    private ResponseValidator() {
    }

    /** Removes stage directions, emoji-ish symbols, quotes and whitespace noise. */
    public static String clean(String text) {
        if (text == null) {
            return "";
        }
        String t = text
            .replaceAll("(?s)<think>.*?</think>", "")
            .replaceAll("\\*[^*]{0,80}\\*", "")
            .replaceAll("\\((?:[^()]{0,60})\\)", "")
            .replaceAll("[«»\"“”]", "")
            .replaceAll("[\\x{1F300}-\\x{1FAFF}\\x{2600}-\\x{27BF}]", "")
            .replaceAll("^\\s*[—–-]+\\s*", "")
            .replaceAll("\\s+", " ")
            .trim();
        if (t.length() > MAX_CHARS) {
            int cut = Math.max(t.lastIndexOf(". ", MAX_CHARS), Math.max(t.lastIndexOf("! ", MAX_CHARS), t.lastIndexOf("? ", MAX_CHARS)));
            t = cut > 40 ? t.substring(0, cut + 1) : t.substring(0, MAX_CHARS) + "…";
        }
        return t;
    }

    /**
     * @param line         cleaned line
     * @param playerText   what the player wrote (null for initiative lines)
     * @param recentLines  Knocker's own recent lines, newest last
     * @param allowEmpty   initiative lines may be silent
     */
    public static Problem check(String line, String playerText, List<String> recentLines, boolean allowEmpty) {
        if (line == null || line.isBlank()) {
            return allowEmpty ? Problem.NONE : Problem.EMPTY;
        }
        if (line.trim().startsWith("{")) {
            return Problem.TOO_LONG_JSON;
        }
        if (hasForeignScript(line)) {
            return Problem.FOREIGN_SCRIPT;
        }
        for (String prev : recentLines) {
            if (similar(line, prev) >= 0.8) {
                return Problem.REPEAT;
            }
        }
        if (playerText != null && isParrot(line, playerText)) {
            return Problem.PARROT;
        }
        return Problem.NONE;
    }

    private static final java.util.regex.Pattern REFUSAL_START = java.util.regex.Pattern.compile(
        "(?iuU)^\\s*(нет|ні|неа|не\\s+(пойду|подойду|могу|буду|хочу|стану|піду|підійду|можу|буду|хочу))\\b"
    );
    private static final java.util.regex.Pattern MOVING = java.util.regex.Pattern.compile(
        "(?iuU)(?<!не )(?<!не\\s)\\b(иду|подхожу|подойду|бегу|уже иду|сейчас подойду|іду|йду|підходжу|підійду|біжу|вже йду)\\b"
    );

    /** "I've arrived" while the action has only just started. */
    private static final java.util.regex.Pattern DONE_CLAIM = java.util.regex.Pattern.compile(
        "(?iuU)(?<!не )\\b(подош[её]л|подошла|приш[её]л|дош[её]л|уже на месте|підійшов|прийшов|дійшов)\\b"
    );

    /**
     * Words must match deeds: an accepted action is not answered with "no" nor reported as already done,
     * and a refused or impossible one is not answered with "I'm coming".
     */
    public static boolean consistent(String line, PlanRules.Verdict verdict) {
        if (line == null || line.isBlank()) {
            return true;
        }
        return switch (verdict) {
            case ACCEPT -> !REFUSAL_START.matcher(line).find() && !DONE_CLAIM.matcher(line).find();
            case REFUSE, IMPOSSIBLE -> !MOVING.matcher(line).find();
            default -> true;
        };
    }

    /** CJK/kana/hangul, or a mostly-Latin line (the player writes in Cyrillic). */
    static boolean hasForeignScript(String text) {
        int cyr = 0;
        int lat = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            UnicodeBlock b = UnicodeBlock.of(c);
            if (b == UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS || b == UnicodeBlock.HIRAGANA || b == UnicodeBlock.KATAKANA
                || b == UnicodeBlock.HANGUL_SYLLABLES || b == UnicodeBlock.CJK_SYMBOLS_AND_PUNCTUATION) {
                return true;
            }
            if (b == UnicodeBlock.CYRILLIC) {
                cyr++;
            } else if (c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z') {
                lat++;
            }
        }
        // Allow short Latin words (item names, "ok", "Minecraft") inside Cyrillic speech.
        return lat > 0 && cyr == 0 && lat > 8 || cyr > 0 && lat > cyr;
    }

    /** Jaccard similarity over normalized words. */
    public static double similar(String a, String b) {
        Set<String> wa = words(a);
        Set<String> wb = words(b);
        if (wa.isEmpty() || wb.isEmpty()) {
            return 0.0;
        }
        Set<String> inter = new HashSet<>(wa);
        inter.retainAll(wb);
        Set<String> union = new HashSet<>(wa);
        union.addAll(wb);
        return (double) inter.size() / union.size();
    }

    private static boolean isParrot(String reply, String message) {
        Set<String> mine = words(reply);
        Set<String> hers = words(message);
        return mine.size() >= 2 && mine.size() <= 5 && hers.containsAll(mine);
    }

    static Set<String> words(String s) {
        String n = s.toLowerCase(Locale.ROOT).replace('ё', 'е').replaceAll("[^\\p{L}\\p{N} ]", " ").trim();
        if (n.isEmpty()) {
            return Set.of();
        }
        return new HashSet<>(Arrays.asList(n.split("\\s+")));
    }
}
