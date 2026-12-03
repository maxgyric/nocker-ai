package com.theneru.knocker.ai;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.theneru.knocker.KnockerConfig;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;

/**
 * Transport to the language model. Supports Ollama's native /api/chat (with a JSON schema
 * as the output format) and any OpenAI-compatible /v1/chat/completions endpoint.
 * The model, URL, context size and limits all come from config/aiknocker.properties.
 * All calls are asynchronous: nothing here runs on the game thread.
 */
public final class AiClient {
    public record Result(String content, long latencyMs, int promptTokens, int outputTokens) {
    }

    public static final class AiException extends RuntimeException {
        public AiException(String message) {
            super(message);
        }
    }

    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5L)).build();
    private static volatile boolean schemaRejected = false;
    /** Runtime context size override (0 = use the config) after slow-hardware detection or timeouts. */
    private static volatile int ctxOverride = 0;
    /** False until the first successful reply: the first request also pays for loading the model. */
    private static volatile boolean warmed = false;
    /** Requests go out one at a time, so a queued request does not burn its timeout waiting in Ollama. */
    private static CompletableFuture<?> tail = CompletableFuture.completedFuture(null);
    private static volatile boolean responseFormatRejected = false;

    private AiClient() {
    }

    public static boolean nativeOllama() {
        return switch (KnockerConfig.aiProvider) {
            case "ollama" -> true;
            case "openai" -> false;
            default -> KnockerConfig.apiUrl.contains(":11434") || KnockerConfig.apiUrl.contains("/api/chat");
        };
    }

    public static boolean isLocal() {
        String u = KnockerConfig.apiUrl.toLowerCase(Locale.ROOT);
        return u.contains("://localhost") || u.contains("://127.") || u.contains("://[::1]") || u.contains("://0.0.0.0");
    }

    /** External services only receive chat history after the player opts in. */
    public static boolean allowedToSend() {
        return isLocal() || KnockerConfig.aiExternalConsent;
    }

    /** scheme://host:port of the configured URL. */
    public static String baseUrl() {
        try {
            URI u = URI.create(KnockerConfig.apiUrl.trim());
            return u.getScheme() + "://" + u.getHost() + (u.getPort() > 0 ? ":" + u.getPort() : "");
        } catch (RuntimeException e) {
            return "http://127.0.0.1:11434";
        }
    }

    private static String chatUrl() {
        if (nativeOllama()) {
            return baseUrl() + "/api/chat";
        }
        String u = KnockerConfig.apiUrl.trim();
        return u.contains("/chat/completions") ? u : u.replaceAll("/+$", "") + "/v1/chat/completions";
    }

    public static int numCtx() {
        int c = KnockerConfig.aiNumCtx;
        return ctxOverride > 0 ? Math.min(ctxOverride, c) : c;
    }

    static void reduceContext(int ctx, String why) {
        if (numCtx() > ctx) {
            ctxOverride = ctx;
            AiDiagnostics.hardwareNote = why + " — контекст уменьшен до " + ctx + " токенов";
        }
    }

    /** Seconds to wait for one reply: config value, ×3 for CPU or the first (cold) request, at least 180 on slow hardware. */
    public static long timeoutSec() {
        long t = KnockerConfig.aiTimeoutSec;
        boolean slow = "cpu".equals(KnockerConfig.aiDevice) || AiDiagnostics.vramShare >= 0 && AiDiagnostics.vramShare < 0.9;
        if (slow || !warmed) {
            t *= 3L;
        }
        if (slow) {
            t = Math.max(t, 180L);
        }
        return Math.max(5L, t);
    }

    public static synchronized CompletableFuture<Result> chat(JsonArray messages, JsonObject schema, int maxTokens, double temperature) {
        CompletableFuture<Result> next = tail.handle((x, e) -> null).thenCompose(x -> send(messages, schema, maxTokens, temperature));
        tail = next;
        return next;
    }

    private static CompletableFuture<Result> send(JsonArray messages, JsonObject schema, int maxTokens, double temperature) {
        if (!allowedToSend()) {
            return CompletableFuture.failedFuture(new AiException(
                "внешний API выключен: история чата не отправляется на чужой сервер без согласия (ai_external_consent=true)"
            ));
        }
        boolean ollama = nativeOllama();
        JsonObject body = new JsonObject();
        body.addProperty("model", KnockerConfig.model);
        body.add("messages", messages);
        if (ollama) {
            body.addProperty("stream", false);
            body.addProperty("keep_alive", "30m");
            if (schema != null) {
                if (schemaRejected) {
                    body.addProperty("format", "json");
                } else {
                    body.add("format", schema);
                }
            }
            JsonObject opt = new JsonObject();
            opt.addProperty("temperature", temperature);
            opt.addProperty("num_predict", maxTokens);
            opt.addProperty("num_ctx", numCtx());
            opt.addProperty("repeat_penalty", 1.1);
            if ("cpu".equals(KnockerConfig.aiDevice)) {
                opt.addProperty("num_gpu", 0);
            }
            body.add("options", opt);
        } else {
            body.addProperty("temperature", temperature);
            body.addProperty("max_tokens", maxTokens);
            if (schema != null && !responseFormatRejected) {
                JsonObject rf = new JsonObject();
                rf.addProperty("type", "json_object");
                body.add("response_format", rf);
            }
        }

        long timeout = timeoutSec();
        HttpRequest.Builder req = HttpRequest.newBuilder(URI.create(chatUrl()))
            .timeout(Duration.ofSeconds(timeout))
            .header("Content-Type", "application/json; charset=utf-8");
        if (!KnockerConfig.apiKey.isBlank() && !ollama) {
            req.header("Authorization", "Bearer " + KnockerConfig.apiKey);
        }
        long started = System.currentTimeMillis();
        return HTTP.sendAsync(req.POST(BodyPublishers.ofString(body.toString(), StandardCharsets.UTF_8)).build(), BodyHandlers.ofString(StandardCharsets.UTF_8))
            .thenCompose(r -> {
                if (r.statusCode() == 400 && schema != null) {
                    String b = r.body() == null ? "" : r.body().toLowerCase(Locale.ROOT);
                    if (ollama && !schemaRejected && b.contains("format")) {
                        schemaRejected = true;
                        return send(messages, schema, maxTokens, temperature);
                    }
                    if (!ollama && !responseFormatRejected && b.contains("response_format")) {
                        responseFormatRejected = true;
                        return send(messages, schema, maxTokens, temperature);
                    }
                }
                Result res = parse(r, ollama, System.currentTimeMillis() - started);
                warmed = true;
                return CompletableFuture.completedFuture(res);
            })
            .whenComplete((r, e) -> {
                Throwable c = e;
                while (c != null && c.getCause() != null && c != c.getCause()) {
                    c = c.getCause();
                }
                if (c instanceof java.net.http.HttpTimeoutException) {
                    // Too slow for this context size: shrink it so the next request has a chance.
                    reduceContext(numCtx() > 4096 ? 4096 : 2048, "модель отвечала дольше " + timeout + " с");
                }
            });
    }

    private static Result parse(HttpResponse<String> r, boolean ollama, long ms) {
        if (r.statusCode() != 200) {
            throw new AiException(describeError(r.statusCode(), r.body()));
        }
        JsonObject json = JsonParser.parseString(r.body()).getAsJsonObject();
        if (json.has("error")) {
            throw new AiException(json.get("error").toString());
        }
        String content;
        int promptTokens = 0;
        int outputTokens = 0;
        if (ollama) {
            content = json.getAsJsonObject("message").get("content").getAsString();
            promptTokens = intOr(json.get("prompt_eval_count"));
            outputTokens = intOr(json.get("eval_count"));
        } else {
            content = json.getAsJsonArray("choices").get(0).getAsJsonObject().getAsJsonObject("message").get("content").getAsString();
            JsonObject usage = json.getAsJsonObject("usage");
            if (usage != null) {
                promptTokens = intOr(usage.get("prompt_tokens"));
                outputTokens = intOr(usage.get("completion_tokens"));
            }
        }
        return new Result(content, ms, promptTokens, outputTokens);
    }

    private static int intOr(JsonElement e) {
        try {
            return e == null || e.isJsonNull() ? 0 : e.getAsInt();
        } catch (RuntimeException ex) {
            return 0;
        }
    }

    private static String describeError(int code, String body) {
        String b = body == null ? "" : body.replaceAll("\\s+", " ");
        if (code == 404 && b.contains("not found")) {
            return "модель «" + KnockerConfig.model + "» не найдена на сервере (404). Проверь model= в config/aiknocker.properties и `ollama list`";
        }
        return switch (code) {
            case 401 -> "неверный API-ключ (401)";
            case 402 -> "закончился баланс у провайдера API (402)";
            case 429 -> "слишком много запросов (429)";
            default -> "HTTP " + code + ": " + (b.length() > 160 ? b.substring(0, 160) + "…" : b);
        };
    }

    /**
     * Loads the model in Ollama before anyone talks (an empty prompt only loads it), then asks
     * /api/ps how much of it sits in video memory. Partly or fully on the CPU means slow replies:
     * the context is reduced and the timeouts are raised, and the player is told why.
     */
    public static CompletableFuture<Void> warmUp() {
        if (!nativeOllama() || !isLocal()) {
            return CompletableFuture.completedFuture(null);
        }
        JsonObject body = new JsonObject();
        body.addProperty("model", KnockerConfig.model);
        body.addProperty("prompt", "");
        body.addProperty("keep_alive", "30m");
        JsonObject opt = new JsonObject();
        opt.addProperty("num_ctx", numCtx());
        if ("cpu".equals(KnockerConfig.aiDevice)) {
            opt.addProperty("num_gpu", 0);
        }
        body.add("options", opt);
        HttpRequest load = HttpRequest.newBuilder(URI.create(baseUrl() + "/api/generate"))
            .timeout(Duration.ofSeconds(300L))
            .header("Content-Type", "application/json; charset=utf-8")
            .POST(BodyPublishers.ofString(body.toString(), StandardCharsets.UTF_8)).build();
        long started = System.currentTimeMillis();
        return HTTP.sendAsync(load, BodyHandlers.ofString(StandardCharsets.UTF_8))
            .thenCompose(r -> {
                AiDiagnostics.warmupMs = System.currentTimeMillis() - started;
                if (r.statusCode() == 200) {
                    warmed = true;
                    AiDiagnostics.connected = true;
                }
                HttpRequest ps = HttpRequest.newBuilder(URI.create(baseUrl() + "/api/ps")).timeout(Duration.ofSeconds(5L)).GET().build();
                return HTTP.sendAsync(ps, BodyHandlers.ofString(StandardCharsets.UTF_8));
            })
            .thenAccept(r -> {
                try {
                    for (JsonElement m : JsonParser.parseString(r.body()).getAsJsonObject().getAsJsonArray("models")) {
                        JsonObject o = m.getAsJsonObject();
                        String n = o.get("name").getAsString();
                        if (!n.equals(KnockerConfig.model) && !n.equals(KnockerConfig.model + ":latest")) {
                            continue;
                        }
                        double size = o.get("size").getAsDouble();
                        double vram = o.has("size_vram") ? o.get("size_vram").getAsDouble() : 0.0;
                        AiDiagnostics.vramShare = size > 0 ? vram / size : -1.0;
                        if (AiDiagnostics.vramShare < 0.05) {
                            reduceContext(4096, "модель работает на процессоре, ответы будут медленными (до минуты)");
                            if (AiDiagnostics.hardwareNote.isEmpty()) {
                                AiDiagnostics.hardwareNote = "модель работает на процессоре, ответы будут медленными (до минуты)";
                            }
                        } else if (AiDiagnostics.vramShare < 0.9) {
                            reduceContext(4096, "модель не поместилась в видеопамять целиком (" + Math.round(AiDiagnostics.vramShare * 100) + "%)");
                        }
                    }
                } catch (RuntimeException ignored) {
                    // older Ollama without /api/ps: keep defaults
                }
            })
            .exceptionally(e -> {
                AiDiagnostics.connected = false;
                return null;
            });
    }

    /** Checks the server and whether the configured model is installed. Updates diagnostics. */
    public static CompletableFuture<Boolean> ping() {
        if (!nativeOllama()) {
            return CompletableFuture.completedFuture(AiDiagnostics.connected != null && AiDiagnostics.connected);
        }
        HttpRequest req = HttpRequest.newBuilder(URI.create(baseUrl() + "/api/tags")).timeout(Duration.ofSeconds(3L)).GET().build();
        return HTTP.sendAsync(req, BodyHandlers.ofString(StandardCharsets.UTF_8)).handle((r, err) -> {
            if (err != null || r.statusCode() != 200) {
                AiDiagnostics.connected = false;
                return false;
            }
            AiDiagnostics.connected = true;
            try {
                boolean found = false;
                for (JsonElement m : JsonParser.parseString(r.body()).getAsJsonObject().getAsJsonArray("models")) {
                    String n = m.getAsJsonObject().get("name").getAsString();
                    if (n.equals(KnockerConfig.model) || n.equals(KnockerConfig.model + ":latest")) {
                        found = true;
                    }
                }
                AiDiagnostics.modelInstalled = found;
            } catch (RuntimeException e) {
                AiDiagnostics.modelInstalled = null;
            }
            return true;
        });
    }
}
