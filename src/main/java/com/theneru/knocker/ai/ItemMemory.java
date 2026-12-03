package com.theneru.knocker.ai;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;

/**
 * Where Knocker's things came from: a gift from the player, a flower he picked himself, something
 * he found while wandering. Every entry is created by a real event; nothing is back-filled.
 * Entries also say where the thing is now (in his chest, given back, eaten).
 */
public final class ItemMemory {
    public static final class Entry {
        public final String itemId;
        public final String name;
        public final int count;
        public final String origin;
        public final long day;
        public final String place;
        public String now;

        Entry(String itemId, String name, int count, String origin, long day, String place, String now) {
            this.itemId = itemId;
            this.name = name;
            this.count = count;
            this.origin = origin;
            this.day = day;
            this.place = place;
            this.now = now;
        }

        public String describe() {
            return name + (count > 1 ? " ×" + count : "") + " — " + origin + ", день " + day + (place.isEmpty() ? "" : ", " + place) + " (" + now + ")";
        }
    }

    public static final String IN_CHEST = "в моей скрине";
    private static final int LIMIT = 60;
    private final List<Entry> entries = new ArrayList<>();

    public void add(String itemId, String name, int count, String origin, long day, String place, String now) {
        entries.add(new Entry(itemId, name, count, origin, day, place, now));
        while (entries.size() > LIMIT) {
            // forget the oldest thing that is no longer his before anything he still keeps
            int drop = 0;
            for (int i = 0; i < entries.size(); i++) {
                if (!IN_CHEST.equals(entries.get(i).now)) {
                    drop = i;
                    break;
                }
            }
            entries.remove(drop);
        }
    }

    /** The oldest kept entry of this item changes its whereabouts (given away, eaten). */
    public void moved(String itemId, String now) {
        for (Entry e : entries) {
            if (e.itemId.equals(itemId) && IN_CHEST.equals(e.now)) {
                e.now = now;
                return;
            }
        }
    }

    public List<Entry> all() {
        return entries;
    }

    public int kept() {
        int n = 0;
        for (Entry e : entries) {
            if (IN_CHEST.equals(e.now)) {
                n++;
            }
        }
        return n;
    }

    /** Category of a kept thing, for collections. */
    public static String category(String itemId) {
        String id = itemId.contains(":") ? itemId.substring(itemId.indexOf(':') + 1) : itemId;
        if (id.matches(".*(poppy|dandelion|daisy|orchid|allium|bluet|tulip|cornflower|lily_of_the_valley|torchflower|wither_rose|pitcher|sunflower|lilac|peony|rose_bush|pink_petals).*")) {
            return "цветы";
        }
        if (id.matches(".*(diamond|emerald|amethyst|quartz|lapis|_ingot|coal|redstone|raw_|_nugget|flint|prismarine).*")) {
            return "камни и минералы";
        }
        if (id.matches(".*(book|paper|map|written).*")) {
            return "книги и записки";
        }
        if (id.matches(".*(netherrack|nether_|blaze|ghast|soul_|crimson|warped|magma|glowstone|ender_|end_stone|chorus|shulker|elytra|dragon).*")) {
            return "вещи из других миров";
        }
        if (id.matches(".*(berries|apple|bread|carrot|potato|beef|pork|mutton|chicken|cod|salmon|cookie|melon|pie|stew|mushroom|honey|cake).*")) {
            return "еда";
        }
        return "памятные мелочи";
    }

    /** "цветы ×4 (мак, ромашка), еда ×2 (сладкие ягоды)" */
    public String collections() {
        Map<String, List<String>> byCat = new LinkedHashMap<>();
        for (Entry e : entries) {
            if (IN_CHEST.equals(e.now)) {
                List<String> names = byCat.computeIfAbsent(category(e.itemId), k -> new ArrayList<>());
                if (!names.contains(e.name)) {
                    names.add(e.name);
                }
            }
        }
        StringBuilder sb = new StringBuilder();
        for (var c : byCat.entrySet()) {
            if (sb.length() > 0) {
                sb.append("; ");
            }
            List<String> n = c.getValue();
            sb.append(c.getKey()).append(": ").append(String.join(", ", n.subList(0, Math.min(5, n.size())))).append(n.size() > 5 ? "…" : "");
        }
        return sb.toString();
    }

    public void write(NbtCompound nbt) {
        NbtList list = new NbtList();
        for (Entry e : entries) {
            NbtCompound c = new NbtCompound();
            c.putString("Id", e.itemId);
            c.putString("N", e.name);
            c.putInt("C", e.count);
            c.putString("O", e.origin);
            c.putLong("D", e.day);
            c.putString("P", e.place);
            c.putString("W", e.now);
            list.add(c);
        }
        nbt.put("Items", list);
    }

    public void read(NbtCompound nbt) {
        entries.clear();
        NbtList list = nbt.getList("Items", NbtElement.COMPOUND_TYPE);
        for (int i = 0; i < list.size(); i++) {
            NbtCompound c = list.getCompound(i);
            entries.add(new Entry(c.getString("Id"), c.getString("N"), c.getInt("C"), c.getString("O"), c.getLong("D"), c.getString("P"), c.getString("W")));
        }
    }
}
