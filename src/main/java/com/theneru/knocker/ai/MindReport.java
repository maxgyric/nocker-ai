package com.theneru.knocker.ai;

import com.theneru.knocker.entity.KnockerEntity;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.entity.player.PlayerEntity;

/** Text for /knockerstate until the O menu gets its emotion and memory tabs. */
public final class MindReport {
    private MindReport() {
    }

    public static List<String> lines(KnockerEntity k, PlayerEntity player) {
        KnockerMind m = k.getMind();
        List<String> out = new ArrayList<>();
        PhaseProfile profile = PhaseProfile.of(k.getPhase());
        out.add("§d--- Кнокер: состояние ---");
        out.add("§7Фаза: §f" + (k.getPhase().ordinal() + 1) + " — " + profile.title + " §8(" + k.getObsessionPoints() + "/1000)");
        out.add("§7Настроение: §f" + m.emotions().mood().ru);
        List<EmotionState.Active> top = m.emotions().top(6);
        if (top.isEmpty()) {
            out.add("§7Чувства: §8ровно, ничего особенного");
        } else {
            out.add("§7Чувства:");
            for (EmotionState.Active a : top) {
                out.add("§f  " + a.type.ru + " §8" + bar(a.intensity) + " §7" + (a.cause == null ? "" : a.cause));
            }
        }
        out.add("§7Характер:");
        for (Personality.Trait t : Personality.Trait.values()) {
            out.add("§f  " + t.ru + " §8" + bar(m.personality().get(t) / 100.0) + " §7" + m.personality().phrase(t));
        }
        List<String> places = m.places().describe(WorldSnapshot.dimensionName(player.getWorld().getRegistryKey()), player.getBlockPos(), 6);
        if (!places.isEmpty()) {
            out.add("§7Знакомые места:");
            for (String p : places) {
                out.add("§f  " + p);
            }
        }
        List<String> bio = m.autobiography();
        if (!bio.isEmpty()) {
            out.add("§7Его история:");
            for (String b : bio.subList(Math.max(0, bio.size() - 5), bio.size())) {
                out.add("§f  " + b);
            }
        }
        String coll = m.items().collections();
        out.add("§7Личные вещи: §f" + m.items().kept() + " в скрине" + (coll.isEmpty() ? "" : " §8— " + coll));
        List<ItemMemory.Entry> things = m.items().all();
        for (ItemMemory.Entry e : things.subList(Math.max(0, things.size() - 4), things.size())) {
            out.add("§f  " + e.describe());
        }
        out.add("§7До следующей фазы: §f" + m.nextMilestone(k.getPhase().ordinal()));
        List<String> journal = m.emotions().journal();
        if (!journal.isEmpty()) {
            out.add("§7Недавние эмоциональные события:");
            for (String j : journal.subList(Math.max(0, journal.size() - 4), journal.size())) {
                out.add("§8  " + j);
            }
        }
        return out;
    }

    private static String bar(double v) {
        int n = (int) Math.round(Math.max(0.0, Math.min(1.0, v)) * 10);
        return "▮".repeat(n) + "▯".repeat(10 - n);
    }
}
