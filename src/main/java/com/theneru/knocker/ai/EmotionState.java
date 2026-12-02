package com.theneru.knocker.ai;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.minecraft.nbt.NbtCompound;

/**
 * Several emotions at once, each with an intensity, a cause and its own natural fade.
 * A slow-moving mood (valence/arousal averaged over minutes) sits on top: it colours how
 * Knocker behaves but never stops him from understanding a question.
 */
public final class EmotionState {
    public static final class Active {
        public final Emotion type;
        public double intensity;
        public String cause;
        public long since;
        public double lastChange;

        Active(Emotion type, double intensity, String cause, long since) {
            this.type = type;
            this.intensity = intensity;
            this.cause = cause;
            this.since = since;
        }
    }

    public enum Mood {
        CALM("спокойное"),
        UPBEAT("приподнятое"),
        PENSIVE("задумчивое"),
        CURIOUS("любопытное"),
        TIRED("усталое"),
        ANXIOUS("тревожное"),
        FOCUSED("сосредоточенное"),
        GLOOMY("мрачное"),
        INSPIRED("воодушевлённое");

        public final String ru;

        Mood(String ru) {
            this.ru = ru;
        }
    }

    private static final double MIN = 0.05;
    private static final double MOOD_TAU_SEC = 600.0;

    private final Map<Emotion, Active> active = new EnumMap<>(Emotion.class);
    private double moodValence = 0.1;
    private double moodArousal = 0.2;
    private final List<String> journal = new ArrayList<>();

    /**
     * Strengthens an emotion. Repeated triggers add with diminishing returns,
     * so one event cannot pin an emotion at maximum.
     *
     * @param now game time in seconds (world time / 20)
     */
    public void feel(Emotion e, double amount, String cause, long now) {
        if (amount <= 0.0) {
            return;
        }
        Active a = active.get(e);
        if (a == null) {
            a = new Active(e, 0.0, cause, now);
            active.put(e, a);
        }
        double before = a.intensity;
        a.intensity = Math.min(1.0, a.intensity + amount * (1.0 - a.intensity));
        a.lastChange = a.intensity - before;
        if (amount >= 0.2 || a.cause == null || a.cause.isEmpty()) {
            a.cause = cause;
            a.since = now;
        }
        if (a.lastChange >= 0.25) {
            journal.add(e.ru + " ↑ — " + cause);
            while (journal.size() > 20) {
                journal.remove(0);
            }
        }
    }

    /** Opposite feelings soften each other: joy eases sadness, calm eases fear. */
    public void soothe(Emotion e, double amount) {
        Active a = active.get(e);
        if (a != null) {
            a.intensity = Math.max(0.0, a.intensity - amount);
        }
    }

    /** Natural fading plus the slow mood drift. Call once per game second. */
    public void tick(double seconds) {
        double v = 0.0;
        double ar = 0.0;
        double w = 0.0;
        var it = active.values().iterator();
        while (it.hasNext()) {
            Active a = it.next();
            a.intensity *= Math.pow(0.5, seconds / Math.max(1, a.type.halfLifeSec));
            if (a.intensity < MIN) {
                it.remove();
                continue;
            }
            v += a.type.valence * a.intensity;
            ar += a.type.arousal * a.intensity;
            w += a.intensity;
        }
        double k = 1.0 - Math.exp(-seconds / MOOD_TAU_SEC);
        double targetV = w > 0 ? v / w : 0.1;
        double targetA = w > 0 ? ar / Math.max(1.0, w) : 0.15;
        moodValence += (targetV - moodValence) * k;
        moodArousal += (targetA - moodArousal) * k;
    }

    public List<Active> top(int n) {
        List<Active> list = new ArrayList<>(active.values());
        list.sort(Comparator.comparingDouble((Active a) -> a.intensity).reversed());
        return list.subList(0, Math.min(n, list.size()));
    }

    public double intensity(Emotion e) {
        Active a = active.get(e);
        return a == null ? 0.0 : a.intensity;
    }

    public Mood mood() {
        double v = moodValence;
        double a = moodArousal;
        if (intensity(Emotion.TIRED) > 0.5) {
            return Mood.TIRED;
        }
        if (v < -0.35) {
            return a > 0.45 ? Mood.ANXIOUS : Mood.GLOOMY;
        }
        if (v > 0.45) {
            return a > 0.45 ? Mood.INSPIRED : Mood.UPBEAT;
        }
        if (intensity(Emotion.CURIOUS) > 0.4) {
            return Mood.CURIOUS;
        }
        if (intensity(Emotion.DETERMINED) > 0.4) {
            return Mood.FOCUSED;
        }
        if (a < 0.2 && v < 0.15) {
            return Mood.PENSIVE;
        }
        return Mood.CALM;
    }

    public List<String> journal() {
        return journal;
    }

    /** Text for the prompt: the strongest feelings and why. */
    public String describe() {
        StringBuilder sb = new StringBuilder("настроение ").append(mood().ru);
        List<Active> t = top(3);
        if (!t.isEmpty()) {
            sb.append("; чувства: ");
            for (int i = 0; i < t.size(); i++) {
                Active a = t.get(i);
                sb.append(a.type.ru).append(' ').append(level(a.intensity));
                if (a.cause != null && !a.cause.isEmpty()) {
                    sb.append(" (").append(a.cause).append(')');
                }
                if (i < t.size() - 1) {
                    sb.append(", ");
                }
            }
        }
        return sb.toString();
    }

    static String level(double i) {
        return i > 0.7 ? "сильно" : i > 0.4 ? "заметно" : "слегка";
    }

    public void write(NbtCompound nbt) {
        NbtCompound e = new NbtCompound();
        for (Active a : active.values()) {
            NbtCompound c = new NbtCompound();
            c.putDouble("I", a.intensity);
            c.putString("C", a.cause == null ? "" : a.cause);
            c.putLong("S", a.since);
            e.put(a.type.name(), c);
        }
        nbt.put("Emotions", e);
        nbt.putDouble("MoodV", moodValence);
        nbt.putDouble("MoodA", moodArousal);
    }

    public void read(NbtCompound nbt) {
        active.clear();
        NbtCompound e = nbt.getCompound("Emotions");
        for (String key : e.getKeys()) {
            try {
                Emotion type = Emotion.valueOf(key);
                NbtCompound c = e.getCompound(key);
                active.put(type, new Active(type, c.getDouble("I"), c.getString("C"), c.getLong("S")));
            } catch (IllegalArgumentException ignored) {
                // emotion removed in a newer version
            }
        }
        if (nbt.contains("MoodV")) {
            moodValence = nbt.getDouble("MoodV");
            moodArousal = nbt.getDouble("MoodA");
        }
    }
}
