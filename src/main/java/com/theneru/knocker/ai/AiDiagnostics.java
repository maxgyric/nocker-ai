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
    /** Share of the model in video memory from Ollama's /api/ps (-1 = unknown). */
    public static volatile double vramShare = -1.0;
    public static volatile long warmupMs = 0;
    /** Why replies may be slow (shown once in chat and in /knockerdiag). */
    public static volatile String hardwareNote = "";
    public static volatile boolean hardwareNoticeShown = false;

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
        out.add("§7Сервер: " + (connected == null ? "§eне проверялся" : connected ? "§aотвечает" : "§cне отвечает")
            + (warmupMs > 0 ? " §8(загрузка модели " + warmupMs / 1000 + " с)" : ""));
        if (vramShare >= 0) {
            out.add("§7Видеопамять: " + (vramShare >= 0.9 ? "§aмодель целиком на видеокарте"
                : vramShare < 0.05 ? "§cмодель на процессоре — ответы медленные" : "§eмодель на видеокарте частично (" + Math.round(vramShare * 100) + "%)"));
        }
        out.add("§7Ожидание ответа: §f" + AiClient.timeoutSec() + " с, контекст " + AiClient.numCtx() + " токенов");
        if (!hardwareNote.isEmpty()) {
            out.add("§e" + hardwareNote);
        }
        out.add("§7Последний запрос: §f" + lastStatus + " §8(" + lastLatencyMs + " мс)");
        out.add("§7Источник последнего ответа: §f" + lastSource.ru);
        out.add("§7Контекст: §f" + lastPromptChars + " символов, " + lastPromptTokens + " токенов промпта, " + lastOutputTokens + " токенов ответа");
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
