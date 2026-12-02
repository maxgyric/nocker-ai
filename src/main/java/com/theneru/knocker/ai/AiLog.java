package com.theneru.knocker.ai;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.theneru.knocker.KnockerConfig;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import net.fabricmc.loader.api.FabricLoader;

/**
 * One JSON line per exchange in .minecraft/aiknocker/logs/ai-YYYY-MM-DD.jsonl:
 * the player's message, the raw understanding JSON, the decision, the raw speech JSON,
 * what was said, the source and timings. This is what to send when a reply looks wrong.
 * Written on a background thread; disable with ai_log=false.
 */
public final class AiLog {
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();
    private static final ExecutorService IO = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "aiknocker-log");
        t.setDaemon(true);
        return t;
    });

    private AiLog() {
    }

    public static Path dir() {
        return FabricLoader.getInstance().getGameDir().resolve("aiknocker").resolve("logs");
    }

    public static void write(JsonObject entry) {
        if (!KnockerConfig.aiLog) {
            return;
        }
        entry.addProperty("time", LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss")));
        String line = GSON.toJson(entry) + "\n";
        IO.execute(() -> {
            try {
                Path d = dir();
                Files.createDirectories(d);
                Files.writeString(d.resolve("ai-" + LocalDate.now() + ".jsonl"), line, StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            } catch (IOException ignored) {
                // logging must never break the game
            }
        });
    }
}
