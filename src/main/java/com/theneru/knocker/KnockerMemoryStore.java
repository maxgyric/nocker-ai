package com.theneru.knocker;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.util.WorldSavePath;
import net.minecraft.server.MinecraftServer;

public final class KnockerMemoryStore {
    /** 2.0: the whole conversation is kept like a chat log; older parts also live on as a summary. */
    public static final int HISTORY_LIMIT = 600;
    public static final int DIARY_LIMIT = 80;
    public static final int STYLE_LIMIT = 80;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final Map<UUID, KnockerMemoryStore.Memory> CACHE = new HashMap<>();
    private static final String[] JUNK = new String[]{
        "испытывает",
        "считает",
        "не любит, когда",
        "хочет, чтобы я",
        "хочет, чтобы он",
        "не хочет, чтобы",
        "предпочитает, чтобы",
        "ощущает",
        "старается показать",
        "потребность",
        "по её мнению",
        "по ее мнению"
    };

    private KnockerMemoryStore() {
    }

    private static Path file(UUID player) {
        MinecraftServer server = AiKnocker.server;
        Path dir = server != null
            ? server.getSavePath(WorldSavePath.ROOT).resolve("aiknocker_memory")
            : FabricLoader.getInstance().getConfigDir().resolve("aiknocker_memory");
        return dir.resolve(player + ".json");
    }

    private static Path globalFile(UUID player) {
        return FabricLoader.getInstance().getConfigDir().resolve("aiknocker_global").resolve(player + ".txt");
    }

    public static synchronized Set<String> globalMarks(UUID player) {
        try {
            Path f = globalFile(player);
            return Files.exists(f) ? new HashSet<>(Files.readAllLines(f, StandardCharsets.UTF_8)) : new HashSet<>();
        } catch (IOException var2) {
            return new HashSet<>();
        }
    }

    public static synchronized void addGlobalMark(UUID player, String mark) {
        Set<String> marks = globalMarks(player);
        if (marks.add(mark)) {
            try {
                Files.createDirectories(globalFile(player).getParent());
                Files.write(globalFile(player), marks, StandardCharsets.UTF_8);
            } catch (IOException var4) {
                AiKnocker.LOGGER.warn("Не удалось сохранить отметку", var4);
            }
        }
    }

    public static synchronized UUID worldChosen() {
        MinecraftServer server = AiKnocker.server;
        if (server == null) {
            return null;
        } else {
            Path f = server.getSavePath(WorldSavePath.ROOT).resolve("aiknocker_memory").resolve("chosen.txt");

            try {
                return Files.exists(f) ? UUID.fromString(Files.readString(f, StandardCharsets.UTF_8).trim()) : null;
            } catch (Exception var3) {
                return null;
            }
        }
    }

    public static synchronized void setWorldChosen(UUID player) {
        MinecraftServer server = AiKnocker.server;
        if (server != null) {
            Path f = server.getSavePath(WorldSavePath.ROOT).resolve("aiknocker_memory").resolve("chosen.txt");

            try {
                Files.createDirectories(f.getParent());
                if (player == null) {
                    Files.deleteIfExists(f);
                } else {
                    Files.writeString(f, player.toString(), StandardCharsets.UTF_8);
                }
            } catch (IOException var4) {
                AiKnocker.LOGGER.warn("Не удалось сохранить избранного", var4);
            }
        }
    }

    public static synchronized void clearCache() {
        CACHE.clear();
    }

    public static synchronized KnockerMemoryStore.Memory get(UUID player) {
        return CACHE.computeIfAbsent(player, id -> {
            Path path = file(id);
            if (Files.exists(path)) {
                try (Reader r = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
                    KnockerMemoryStore.Memory m = (KnockerMemoryStore.Memory)GSON.fromJson(r, KnockerMemoryStore.Memory.class);
                    if (m != null) {
                        if (m.history == null) {
                            m.history = new ArrayList<>();
                        }

                        if (m.diary == null) {
                            m.diary = new ArrayList<>();
                        }

                        if (m.herLines == null) {
                            m.herLines = new ArrayList<>();
                        }

                        if (m.facts == null) {
                            m.facts = new HashMap<>();
                        }

                        cleanDiary(m);
                        return m;
                    }

                    return new KnockerMemoryStore.Memory();
                } catch (Exception var7) {
                    AiKnocker.LOGGER.warn("Не удалось прочитать память {}", path, var7);
                }
            }

            return new KnockerMemoryStore.Memory();
        });
    }

    public static synchronized void save(UUID player) {
        KnockerMemoryStore.Memory m = CACHE.get(player);
        if (m != null) {
            Path path = file(player);

            try {
                Files.createDirectories(path.getParent());

                try (Writer w = Files.newBufferedWriter(path, StandardCharsets.UTF_8)) {
                    GSON.toJson(m, w);
                }
            } catch (IOException var8) {
                AiKnocker.LOGGER.warn("Не удалось сохранить память {}", path, var8);
            }
        }
    }

    public static synchronized void addMessage(UUID player, String role, String text) {
        KnockerMemoryStore.Memory m = get(player);
        m.history.add(new String[]{role, text});
        int extra = m.history.size() - HISTORY_LIMIT;
        if (extra > 0) {
            m.history.subList(0, extra).clear();
            m.summarized = Math.max(0, m.summarized - extra);
        }
        save(player);
    }

    /**
     * The most recent messages that fit the budget, oldest first. Meta entries like
     * "(молчит)" are skipped. This is the part of the chat the model sees verbatim.
     */
    public static synchronized List<String[]> window(UUID player, int maxMessages, int maxChars) {
        List<String[]> h = get(player).history;
        List<String[]> out = new ArrayList<>();
        int chars = 0;
        for (int i = h.size() - 1; i >= 0 && out.size() < maxMessages; i--) {
            String[] m = h.get(i);
            if (m[1] == null || m[1].startsWith("(")) {
                continue;
            }
            chars += m[1].length();
            if (chars > maxChars && !out.isEmpty()) {
                break;
            }
            out.add(0, m);
        }
        return out;
    }

    public static synchronized String summary(UUID player) {
        String s = get(player).summary;
        return s == null ? "" : s;
    }

    public static synchronized int historySize(UUID player) {
        return get(player).history.size();
    }

    /**
     * Messages that have scrolled out of the verbatim window but are not in the summary yet.
     * @return {fromIndex, toIndex} or null when there is not enough to summarise
     */
    public static synchronized int[] pendingSummaryRange(UUID player, int keepRecent) {
        KnockerMemoryStore.Memory m = get(player);
        int end = m.history.size() - keepRecent;
        if (end - m.summarized < 16) {
            return null;
        }
        return new int[]{m.summarized, Math.min(end, m.summarized + 40)};
    }

    public static synchronized List<String[]> slice(UUID player, int from, int to) {
        List<String[]> h = get(player).history;
        return new ArrayList<>(h.subList(Math.max(0, Math.min(from, h.size())), Math.max(0, Math.min(to, h.size()))));
    }

    public static synchronized void applySummary(UUID player, String summary, int upTo) {
        KnockerMemoryStore.Memory m = get(player);
        if (summary != null && !summary.isBlank()) {
            m.summary = summary.trim();
        }
        m.summarized = Math.max(m.summarized, Math.min(upTo, m.history.size()));
        save(player);
    }

    public static synchronized List<String[]> recent(UUID player, int n) {
        List<String[]> h = get(player).history;
        return new ArrayList<>(h.subList(Math.max(0, h.size() - n), h.size()));
    }

    public static synchronized List<String[]> takeOldestIfLong(UUID player) {
        KnockerMemoryStore.Memory m = get(player);
        if (m.history.size() <= 30) {
            return null;
        } else {
            int count = m.history.size() - 30 + 10;
            List<String[]> old = new ArrayList<>(m.history.subList(0, count));
            m.history.subList(0, count).clear();
            save(player);
            return old;
        }
    }

    public static synchronized void addDiary(UUID player, List<String> facts) {
        KnockerMemoryStore.Memory m = get(player);

        for (String f : facts) {
            String fact = f.trim();
            if (goodFact(fact) && !isDuplicate(m.diary, fact)) {
                m.diary.add(fact);
            }
        }

        while (m.diary.size() > 80) {
            m.diary.remove(0);
        }

        save(player);
    }

    private static boolean goodFact(String fact) {
        if (fact.length() >= 6 && fact.length() <= 160) {
            String low = fact.toLowerCase();

            for (String j : JUNK) {
                if (low.contains(j)) {
                    return false;
                }
            }

            return !low.matches(".*\\s(я|он|она|что|чтобы|и|а|но|как)$");
        } else {
            return false;
        }
    }

    private static boolean isDuplicate(List<String> diary, String fact) {
        Set<String> a = words(fact);

        for (String d : diary) {
            Set<String> b = words(d);
            if (!a.isEmpty() && !b.isEmpty()) {
                Set<String> common = new HashSet<>(a);
                common.retainAll(b);
                if ((double)common.size() >= 0.7 * (double)Math.min(a.size(), b.size())) {
                    return true;
                }
            }
        }

        return false;
    }

    private static Set<String> words(String s) {
        Set<String> w = new HashSet<>();

        for (String x : s.toLowerCase().replace('ё', 'е').split("[^\\p{L}]+")) {
            if (x.length() > 2) {
                w.add(x);
            }
        }

        return w;
    }

    private static void cleanDiary(KnockerMemoryStore.Memory m) {
        List<String> clean = new ArrayList<>();

        for (String f : m.diary) {
            if (goodFact(f) && !isDuplicate(clean, f)) {
                clean.add(f);
            }
        }

        m.diary = clean;
    }

    public static synchronized List<String> diary(UUID player) {
        return new ArrayList<>(get(player).diary);
    }

    public static synchronized void addHerLine(UUID player, String text) {
        if (text != null) {
            String t = text.trim();
            if (!t.isEmpty() && !t.startsWith("/") && t.length() <= 150) {
                KnockerMemoryStore.Memory m = get(player);
                m.herLines.add(t);

                while (m.herLines.size() > 80) {
                    m.herLines.remove(0);
                }

                save(player);
            }
        }
    }

    public static synchronized List<String> herLines(UUID player) {
        return new ArrayList<>(get(player).herLines);
    }

    public static synchronized String gender(UUID player) {
        return get(player).gender;
    }

    public static synchronized void setGender(UUID player, String gender) {
        get(player).gender = gender;
        save(player);
    }

    public static synchronized Map<String, String> facts(UUID player) {
        return new HashMap<>(get(player).facts);
    }

    public static synchronized void setFact(UUID player, String key, String value) {
        get(player).facts.put(key, value);
        save(player);
    }

    public static synchronized void forgetExcept(UUID player, String keepFact) {
        KnockerMemoryStore.Memory m = new KnockerMemoryStore.Memory();
        m.herLines = get(player).herLines;
        m.diary.add(keepFact);
        CACHE.put(player, m);
        save(player);
    }

    public static synchronized void forget(UUID player) {
        CACHE.put(player, new KnockerMemoryStore.Memory());
        save(player);
    }

    public static final class Memory {
        public List<String[]> history = new ArrayList<>();
        public String summary = "";
        public int summarized = 0;
        public List<String> diary = new ArrayList<>();
        public List<String> herLines = new ArrayList<>();
        public String gender = null;
        public Map<String, String> facts = new HashMap<>();
    }
}
