package com.theneru.knocker.ai;

import java.util.EnumMap;
import java.util.Map;
import net.minecraft.nbt.NbtCompound;

/**
 * Dynamic traits that grow from what actually happens in the world. They are not decorative:
 * trust gates touch actions, curiosity sets how often Knocker speaks up on his own,
 * openness decides how much of his past he reveals, and all of them shape the prompt.
 */
public final class Personality {
    public enum Trait {
        SELF_AWARENESS("самосознание", 10, "ты почти не понимаешь, что ты такое", "ты начинаешь понимать, кто ты", "ты ясно осознаёшь себя"),
        TRUST("доверие к игроку", 15, "ты насторожен и держишь дистанцию", "ты понемногу доверяешь игроку", "ты доверяешь игроку"),
        OPENNESS("открытость", 10, "ты почти ничего о себе не рассказываешь", "иногда делишься мыслями", "охотно говоришь о себе и прошлом"),
        CURIOSITY("любознательность", 60, "мир тебе мало интересен", "тебе интересно, что вокруг", "тебя тянет всё изучить"),
        CONFIDENCE("уверенность", 25, "ты сомневаешься в себе", "ты держишься ровно", "ты уверен в себе"),
        STABILITY("эмоциональная стабильность", 50, "чувства легко тебя захлёстывают", "ты держишь себя в руках", "тебя трудно выбить из равновесия"),
        SINCERITY("искренность", 55, "ты уклончив", "ты обычно честен", "ты прямой и честный"),
        COOPERATION("готовность сотрудничать", 30, "ты предпочитаешь делать по-своему", "ты готов помогать", "тебе нравится делать что-то вместе"),
        MEMORY_RECOVERY("восстановление памяти", 0, "прошлое почти не помнишь", "помнишь обрывки прошлого", "помнишь, как утонул и кого ждал"),
        SUPERNATURAL("влияние сверхъестественной природы", 30, "сверхъестественное в тебе спит", "что-то потустороннее иногда берёт верх", "потусторонняя природа давит на тебя");

        public final String ru;
        public final int initial;
        final String low;
        final String mid;
        final String high;

        Trait(String ru, int initial, String low, String mid, String high) {
            this.ru = ru;
            this.initial = initial;
            this.low = low;
            this.mid = mid;
            this.high = high;
        }
    }

    private final Map<Trait, Double> values = new EnumMap<>(Trait.class);

    public Personality() {
        for (Trait t : Trait.values()) {
            values.put(t, (double) t.initial);
        }
    }

    public double get(Trait t) {
        return values.get(t);
    }

    public void shift(Trait t, double delta) {
        values.put(t, Math.max(0.0, Math.min(100.0, values.get(t) + delta)));
    }

    /** Some traits have a floor set by the story phase (e.g. self-awareness grows with every phase). */
    public void atLeast(Trait t, double floor) {
        if (values.get(t) < floor) {
            values.put(t, floor);
        }
    }

    public String phrase(Trait t) {
        double v = values.get(t);
        return v < 34 ? t.low : v < 67 ? t.mid : t.high;
    }

    /** Text for the prompt. */
    public String describe() {
        StringBuilder sb = new StringBuilder();
        for (Trait t : new Trait[]{Trait.SELF_AWARENESS, Trait.TRUST, Trait.OPENNESS, Trait.CURIOSITY, Trait.CONFIDENCE, Trait.COOPERATION, Trait.MEMORY_RECOVERY, Trait.SUPERNATURAL}) {
            sb.append(phrase(t)).append("; ");
        }
        return sb.substring(0, sb.length() - 2);
    }

    public void write(NbtCompound nbt) {
        NbtCompound c = new NbtCompound();
        values.forEach((k, v) -> c.putDouble(k.name(), v));
        nbt.put("Traits", c);
    }

    public void read(NbtCompound nbt) {
        NbtCompound c = nbt.getCompound("Traits");
        for (Trait t : Trait.values()) {
            if (c.contains(t.name())) {
                values.put(t, c.getDouble(t.name()));
            }
        }
    }
}
