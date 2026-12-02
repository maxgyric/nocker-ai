package com.theneru.knocker.ai;

import com.theneru.knocker.KnockerConfig;
import java.util.ArrayList;
import java.util.List;

/**
 * What the player can see about the AI: is it connected, which model answered,
 * whether the last line came from the model or from the fallback, timings and errors.
 * Written from the HTTP thread and read on the server thread, so fields are volatile.
 */
public final class AiDiagnostics {
    public enum Source {
        NONE("—"),
        AI("нейросеть"),
        AI_RETRY("нейросеть (со 2-й попытки)"),
        FALLBACK("резервный режим"),
        SCRIPT("игровая механика");

        public final String ru;

        Source(String ru) {
            this.ru = ru;
        }
    }

    public static volatile Boolean connected = null;
    public static volatile Boolean modelInstalled = null;
    public static volatile String lastStatus = "запросов ещё не было";
    public static volatile Source lastSource = Source.NONE;
    public static volatile long lastLatencyMs = 0;
    public static volatile int lastPromptTokens = 0;
    public static volatile int lastOutputTokens = 0;
    public static volatile int lastPromptChars = 0;
    public static volatile int requests = 0;
    public static volatile int errors = 0;
    public static volatile int fallbacks = 0;
    public static volatile int invalidReplies = 0;
    public static volatile String lastError = "";
    public static volatile String lastUnderstood = "";
    public static volatile String lastAction = "";
    public static volatile String lastActionResult = "";
    public static volatile long lastFallbackNoticeMs = 0;

    private AiDiagnostics() {
    }

    public static void onRequest(int promptChars) {
        requests++;
        lastPromptChars = promptChars;
        lastStatus = "ждёт ответа";
    }

    public static void onSuccess(long ms, int promptTokens, int outputTokens) {
        connected = true;
        lastLatencyMs = ms;
        lastPromptTokens = promptTokens;
        lastOutputTokens = outputTokens;
        lastStatus = "ответ получен";
    }

    public static void onError(String message) {
        errors++;
        lastError = message == null ? "неизвестная ошибка" : message;
        lastStatus = "ошибка";
    }

    public static void onFallback() {
        fallbacks++;
        lastSource = Source.FALLBACK;
    }

    /** True at most once per interval, so the "AI is not answering" notice is visible but not spammy. */
    public static boolean shouldNotifyFallback(long intervalMs) {
        long now = System.currentTimeMillis();
        if (now - lastFallbackNoticeMs >= intervalMs) {
            lastFallbackNoticeMs = now;
            return true;
        }
        return false;
    }

    public static List<String> lines() {
        List<String> out = new ArrayList<>();
        out.add("§d--- AI Knocker: диагностика ИИ ---");
        out.add("§7Режим: §f" + (KnockerConfig.useExternalAI() ? "нейросеть" : "только резервные ответы (ai_mode=offline или нет подключения)"));
        out.add("§7Провайдер: §f" + (AiClient.nativeOllama() ? "Ollama" : "OpenAI-совместимый API") + " §8" + AiClient.baseUrl());
        out.add("§7Модель: §f" + KnockerConfig.model + modelState());
        out.add("§7Сервер: " + (connected == null ? "§eне проверялся" : connected ? "§aотвечает" : "§cне отвечает"));
        out.add("§7Последний запрос: §f" + lastStatus + " §8(" + lastLatencyMs + " мс)");
        out.add("§7Источник последнего ответа: §f" + lastSource.ru);
        out.add("§7Контекст: §f" + lastPromptChars + " символов, " + lastPromptTokens + " токенов промпта, " + lastOutputTokens + " токенов ответа §8(num_ctx=" + KnockerConfig.aiNumCtx + ")");
        out.add("§7Запросов: §f" + requests + " §7ошибок: §f" + errors + " §7резервных ответов: §f" + fallbacks + " §7отбраковано: §f" + invalidReplies);
        if (!lastUnderstood.isEmpty()) {
            out.add("§7Как понял последнее сообщение: §f" + lastUnderstood);
        }
        if (!lastAction.isEmpty()) {
            out.add("§7Последнее действие: §f" + lastAction + " §8→ " + lastActionResult);
        }
        if (KnockerConfig.aiLog) {
            out.add("§7Лог обменов: §f.minecraft/aiknocker/logs §8(сырые JSON понимания и реплик)");
        }
        if (!lastError.isEmpty()) {
            out.add("§7Последняя ошибка: §c" + lastError);
        }
        return out;
    }

    private static String modelState() {
        if (modelInstalled == null) {
            return "";
        }
        return modelInstalled ? " §a(установлена)" : " §c(не найдена на сервере)";
    }
}
