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

    public static CompletableFuture<Result> chat(JsonArray messages, JsonObject schema, int maxTokens, double temperature) {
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
            opt.addProperty("num_ctx", KnockerConfig.aiNumCtx);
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

        long timeout = KnockerConfig.aiTimeoutSec * ("cpu".equals(KnockerConfig.aiDevice) ? 3L : 1L);
        HttpRequest.Builder req = HttpRequest.newBuilder(URI.create(chatUrl()))
            .timeout(Duration.ofSeconds(Math.max(5L, timeout)))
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
                        return chat(messages, schema, maxTokens, temperature);
                    }
                    if (!ollama && !responseFormatRejected && b.contains("response_format")) {
                        responseFormatRejected = true;
                        return chat(messages, schema, maxTokens, temperature);
                    }
                }
                return CompletableFuture.completedFuture(parse(r, ollama, System.currentTimeMillis() - started));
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
