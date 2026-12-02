package com.theneru.knocker.entity;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.theneru.knocker.KnockerConfig;
import com.theneru.knocker.ai.AiClient;
import com.theneru.knocker.ai.AiDiagnostics;
import com.theneru.knocker.ai.DecisionParser;
import com.theneru.knocker.ai.KnockerDecision;
import com.theneru.knocker.ai.PromptBuilder;
import com.theneru.knocker.ai.ResponseValidator;
import java.lang.Character.UnicodeBlock;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * Conversation with the language model (2.0).
 *
 * <p>1.0.0 asked for free text, filtered it with Russian-only heuristics and, when a reply was
 * short, repeated or "not Russian", silently replaced it with a keyword-template answer.
 * Now the model returns a structured decision; a bad reply gets one corrective retry, and if
 * that fails too the caller is told so honestly instead of being handed a random template.
 */
public final class KnockerAI {
    /**
     * @param decision usable decision, or null when the model could not produce one
     * @param raw      last raw model output (for the follow-up correction request)
     */
    public record Outcome(KnockerDecision decision, AiDiagnostics.Source source, String raw) {
    }

    private KnockerAI() {
    }

    public static CompletableFuture<Outcome> decide(PromptBuilder.Request req, String playerText, boolean allowEmpty) {
        AiDiagnostics.onRequest(req.promptChars());
        return AiClient.chat(req.messages(), req.schema(), KnockerConfig.aiMaxTokens, req.temperature()).thenCompose(r -> {
            AiDiagnostics.onSuccess(r.latencyMs(), r.promptTokens(), r.outputTokens());
            KnockerDecision d = DecisionParser.parse(r.content());
            String line = ResponseValidator.clean(d.say());
            ResponseValidator.Problem problem = ResponseValidator.check(line, playerText, req.recentOwnLines(), allowEmpty);
            if (problem == ResponseValidator.Problem.NONE) {
                return CompletableFuture.completedFuture(new Outcome(d.withSay(line), AiDiagnostics.Source.AI, r.content()));
            }
            AiDiagnostics.invalidReplies++;
            return followUp(req, r.content(), correction(problem), playerText, allowEmpty, AiDiagnostics.Source.AI_RETRY);
        });
    }

    /**
     * Asks the model to rewrite its previous answer after a problem was found
     * (invalid line, or an action the game rejected). Never retries more than once.
     */
    public static CompletableFuture<Outcome> followUp(
        PromptBuilder.Request req, String previousRaw, String note, String playerText, boolean allowEmpty, AiDiagnostics.Source source
    ) {
        JsonArray messages = req.messages().deepCopy();
        messages.add(msg("assistant", previousRaw == null ? "{}" : previousRaw));
        messages.add(msg("system", note));
        AiDiagnostics.onRequest(req.promptChars() + note.length());
        double temp = Math.min(1.2, req.temperature() + 0.15);
        return AiClient.chat(messages, req.schema(), KnockerConfig.aiMaxTokens, temp).thenApply(r -> {
            AiDiagnostics.onSuccess(r.latencyMs(), r.promptTokens(), r.outputTokens());
            KnockerDecision d = DecisionParser.parse(r.content());
            String line = ResponseValidator.clean(d.say());
            if (ResponseValidator.check(line, playerText, req.recentOwnLines(), allowEmpty) != ResponseValidator.Problem.NONE) {
                AiDiagnostics.invalidReplies++;
                return new Outcome(null, AiDiagnostics.Source.FALLBACK, r.content());
            }
            return new Outcome(d.withSay(line), source, r.content());
        });
    }

    private static String correction(ResponseValidator.Problem problem) {
        return switch (problem) {
            case EMPTY -> "Поле say пустое. Ответь игроку по смыслу его последнего сообщения. Верни JSON.";
            case FOREIGN_SCRIPT -> "Ты ответил не на том языке. Ответь на том же языке, на котором пишет игрок (русский или украинский). Верни JSON.";
            case REPEAT -> "Ты почти дословно повторил свою прошлую фразу. Ответь иначе, по смыслу последнего сообщения игрока. Верни JSON.";
            case PARROT -> "Ты просто повторил слова игрока. Ответь по смыслу, своими словами. Верни JSON.";
            case TOO_LONG_JSON -> "В поле say должен быть обычный текст реплики, а не JSON. Верни JSON-объект ответа.";
            default -> "Ответь ещё раз. Верни JSON.";
        };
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

    /** Diary: condense an old stretch of conversation into a couple of durable facts. */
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
