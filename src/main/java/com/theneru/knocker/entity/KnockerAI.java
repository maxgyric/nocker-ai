package com.theneru.knocker.entity;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.theneru.knocker.ai.AiClient;
import java.lang.Character.UnicodeBlock;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * Long-term conversation memory: the rolling summary of older chat and diary facts.
 * The dialogue itself (understanding → decision → line) lives in {@code com.theneru.knocker.ai.Dialogue}.
 */
public final class KnockerAI {
    private KnockerAI() {
    }

    private static JsonObject msg(String role, String content) {
        JsonObject m = new JsonObject();
        m.addProperty("role", role);
        m.addProperty("content", content);
        return m;
    }

    public static boolean isCyrillicText(String text) {
        int cyr = 0;
        int lat = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            UnicodeBlock b = UnicodeBlock.of(c);
            if (b == UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS || b == UnicodeBlock.HIRAGANA || b == UnicodeBlock.KATAKANA || b == UnicodeBlock.HANGUL_SYLLABLES) {
                return false;
            }
            if (b == UnicodeBlock.CYRILLIC) {
                cyr++;
            } else if (c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z') {
                lat++;
            }
        }
        return cyr > 0 && cyr >= lat;
    }

    /**
     * Like a chat app that keeps the whole history: messages that scroll out of the verbatim
     * window are folded into a short running summary that is always in the prompt.
     */
    public static CompletableFuture<String> updateSummary(String oldSummary, List<String[]> chunk) {
        StringBuilder dialog = new StringBuilder();
        for (String[] m : chunk) {
            dialog.append("user".equals(m[0]) ? "Игрок: " : "Кнокер: ").append(m[1]).append('\n');
        }
        String prompt = """
            Ниже краткое содержание прошлых разговоров Кнокера с игроком и новый кусок разговора.
            Обнови краткое содержание: 3–7 предложений, только важное — о чём говорили, что решили или пообещали, что игрок рассказал о себе, что произошло. От третьего лица («игрок…», «Кнокер…»). Без оценок и догадок.
            Верни только новый текст краткого содержания.

            Было:
            %s

            Новый кусок разговора:
            %s""".formatted(oldSummary == null || oldSummary.isBlank() ? "(пока ничего)" : oldSummary, dialog);
        JsonArray messages = new JsonArray();
        messages.add(msg("user", prompt));
        return AiClient.chat(messages, null, 300, 0.2).handle((r, e) -> {
            if (r == null) {
                return oldSummary;
            }
            String t = r.content().replaceAll("(?s)<think>.*?</think>", "").trim();
            return t.length() > 40 && isCyrillicText(t) ? (t.length() > 1200 ? t.substring(0, 1200) : t) : oldSummary;
        });
    }

    /** Diary: condense a stretch of conversation into a couple of durable facts about the player. */
    public static CompletableFuture<List<String>> summarize(List<String[]> oldMessages, List<String> knownFacts) {
        StringBuilder dialog = new StringBuilder();
        for (String[] m : oldMessages) {
            dialog.append(m[0].equals("user") ? "Игрок: " : "Кнокер: ").append(m[1]).append('\n');
        }
        StringBuilder known = new StringBuilder();
        for (String f : knownFacts) {
            known.append("- ").append(f).append('\n');
        }
        String prompt = """
            Ты ведёшь дневник Кнокера. Ниже кусок его разговора с игроком.
            Выпиши до 2 НОВЫХ ВАЖНЫХ фактов — только то, что стоит помнить и через неделю, и что игрок ПРЯМО сказал или что реально произошло.
            Мелочи разговора не записывай (поздоровался, спросил время, попросил подойти).
            Важно: имя, что игрок любит и не любит, чего боится, куда вы ходили, что подарил, о ком говорил, о чём просил.
            Не пиши догадок о чувствах и мыслях игрока.
            Прозвище, которое игрок дал Кнокеру, записывай как «игрок зовёт меня ...» — это не имя игрока.
            Каждый факт — одна короткая строка, начинается с «- », от лица Кнокера, на том языке, на котором шёл разговор.
            Не повторяй уже записанное. Если нового нет — ответь одним словом: нет.

            Уже записано:
            %s
            Разговор:
            %s""".formatted(known, dialog);
        JsonArray messages = new JsonArray();
        messages.add(msg("user", prompt));
        return AiClient.chat(messages, null, 160, 0.3).handle((r, e) -> {
            List<String> facts = new ArrayList<>();
            if (r == null) {
                return facts;
            }
            for (String line : r.content().split("\n")) {
                String l = line.trim();
                if (l.startsWith("-") || l.startsWith("•")) {
                    l = l.substring(1).trim();
                    if (l.length() > 3 && l.length() < 200 && isCyrillicText(l)) {
                        facts.add(l);
                    }
                }
            }
            return facts;
        });
    }
}
