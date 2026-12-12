package com.theneru.knocker.ai;

import com.google.gson.JsonArray;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * The model-facing half of the conversation pipeline, free of Minecraft types so the
 * same code runs in the game and in the Gemma integration tests:
 * <ol>
 *   <li>{@link #understand} — neutral comprehension of the message;</li>
 *   <li>(the game decides and starts the action with {@link PlanRules} / {@link ActionExecutor});</li>
 *   <li>{@link #speak} — Knocker's line, checked for language, repeats and words-vs-deeds.</li>
 * </ol>
 */
public final class Dialogue {
    /** @param error non-null when the model did not answer at all (timeout, server down) */
    public record Heard(Understanding understanding, String raw, long ms, String error) {
    }

    /**
     * @param say        null when the model could not produce a usable line
     * @param consistent false if words still contradict the decision after the retry
     */
    public record Spoken(String say, Emotion emotion, Gesture gesture, String raw, AiDiagnostics.Source source, boolean consistent, long ms, String problem) {
    }

    private Dialogue() {
    }

    public static CompletableFuture<Heard> understand(List<String[]> recent, String playerText) {
        AiRequest req = UnderstandPrompt.build(recent, playerText);
        AiDiagnostics.onRequest(req.promptChars());
        return AiClient.chat(req.messages(), req.schema(), req.maxTokens(), req.temperature()).handle((r, err) -> {
            if (err != null) {
                AiDiagnostics.onError("понимание: " + rootMessage(err));
                return new Heard(Understanding.fallback(playerText), "", 0L, rootMessage(err));
            }
            AiDiagnostics.onSuccess(r.latencyMs(), r.promptTokens(), r.outputTokens());
            return new Heard(Understanding.parse(r.content(), playerText), r.content(), r.latencyMs(), null);
        });
    }

    public static CompletableFuture<Spoken> speak(AiRequest req, String playerText, List<String> recentOwn, PlanRules.Verdict verdict, boolean allowEmpty) {
        AiDiagnostics.onRequest(req.promptChars());
        return AiClient.chat(req.messages(), req.schema(), req.maxTokens(), req.temperature()).thenCompose(r -> {
            AiDiagnostics.onSuccess(r.latencyMs(), r.promptTokens(), r.outputTokens());
            KnockerDecision d = DecisionParser.parse(r.content());
            String line = ResponseValidator.clean(d.say());
            ResponseValidator.Problem problem = ResponseValidator.check(line, playerText, recentOwn, allowEmpty);
            boolean consistent = ResponseValidator.consistent(line, verdict);
            if (problem == ResponseValidator.Problem.NONE && consistent) {
                return CompletableFuture.completedFuture(new Spoken(line, d.emotion(), d.gesture(), r.content(), AiDiagnostics.Source.AI, true, r.latencyMs(), ""));
            }
            AiDiagnostics.invalidReplies++;
            String note = problem != ResponseValidator.Problem.NONE ? correction(problem) : wordsNote(verdict);
            JsonArray retry = req.messages().deepCopy();
            retry.add(AiRequest.msg("assistant", r.content()));
            retry.add(AiRequest.msg("system", note));
            long first = r.latencyMs();
            String why = problem != ResponseValidator.Problem.NONE ? problem.name() : "WORDS_VS_DEEDS";
            return AiClient.chat(retry, req.schema(), req.maxTokens(), Math.min(1.1, req.temperature() + 0.1)).thenApply(r2 -> {
                AiDiagnostics.onSuccess(r2.latencyMs(), r2.promptTokens(), r2.outputTokens());
                KnockerDecision d2 = DecisionParser.parse(r2.content());
                String line2 = ResponseValidator.clean(d2.say());
                ResponseValidator.Problem p2 = ResponseValidator.check(line2, playerText, recentOwn, allowEmpty);
                if (p2 != ResponseValidator.Problem.NONE) {
                    AiDiagnostics.invalidReplies++;
                    return new Spoken(null, Emotion.CALM, Gesture.NONE, r2.content(), AiDiagnostics.Source.FALLBACK, false, first + r2.latencyMs(), why + " → " + p2.name());
                }
                boolean ok2 = ResponseValidator.consistent(line2, verdict);
                return new Spoken(line2, d2.emotion(), d2.gesture(), r2.content(), AiDiagnostics.Source.AI_RETRY, ok2, first + r2.latencyMs(), why);
            });
        });
    }

    private static String correction(ResponseValidator.Problem problem) {
        return switch (problem) {
            case EMPTY -> "Поле say пустое. Ответь игроку по смыслу из ЗАДАНИЯ. Верни JSON.";
            case FOREIGN_SCRIPT -> "Ты ответил не на том языке. Ответь на языке из ЗАДАНИЯ. Верни JSON.";
            case REPEAT -> "Ты почти дословно повторил свою прошлую фразу. Скажи по-другому, по смыслу ЗАДАНИЯ. Верни JSON.";
            case PARROT -> "Ты просто повторил слова игрока. Ответь своими словами по смыслу ЗАДАНИЯ. Верни JSON.";
            case TOO_LONG_JSON -> "В say должен быть обычный текст реплики. Верни JSON.";
            default -> "Ответь ещё раз по ЗАДАНИЮ. Верни JSON.";
        };
    }

    private static String wordsNote(PlanRules.Verdict verdict) {
        return verdict == PlanRules.Verdict.ACCEPT
            ? "Твои слова противоречат решению: ты СОГЛАСИЛСЯ и только начинаешь это делать. Не отказывайся и не говори, что уже закончил (не «подошёл», а «иду»). Скажи заново. Верни JSON."
            : "Твои слова противоречат решению: ты НЕ делаешь этого. Не говори, что идёшь или делаешь. Скажи заново. Верни JSON.";
    }

    static String rootMessage(Throwable t) {
        Throwable c = t;
        while (c.getCause() != null && c != c.getCause()) {
            c = c.getCause();
        }
        return c.getClass().getSimpleName() + (c.getMessage() == null ? "" : ": " + c.getMessage());
    }
}
