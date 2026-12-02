package com.theneru.knocker.ai;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.util.math.BlockPos;

/**
 * Places that mean something to Knocker: the player's home, his own chest, where they first met,
 * places he led the player to, the first steps in a new dimension. Only real events create entries.
 */
public final class PlaceMemory {
    public record Place(String name, String dimension, BlockPos pos, long day, String event, int importance) {
    }

    private static final int LIMIT = 40;
    private final List<Place> places = new ArrayList<>();

    /** Adds or refreshes a place; places within 24 blocks with the same name are merged. */
    public void remember(String name, String dimension, BlockPos pos, long day, String event, int importance) {
        for (int i = 0; i < places.size(); i++) {
            Place p = places.get(i);
            if (p.name().equals(name) && p.dimension().equals(dimension) && p.pos().getSquaredDistance(pos) < 24 * 24) {
                places.set(i, new Place(name, dimension, pos.toImmutable(), p.day(), p.event(), Math.max(importance, p.importance())));
                return;
            }
        }
        places.add(new Place(name, dimension, pos.toImmutable(), day, event, importance));
        if (places.size() > LIMIT) {
            int least = 0;
            for (int i = 1; i < places.size(); i++) {
                if (places.get(i).importance() < places.get(least).importance()) {
                    least = i;
                }
            }
            places.remove(least);
        }
    }

    public List<Place> all() {
        return places;
    }

    /** The most relevant places for the prompt: important ones and the ones near the player. */
    public List<String> describe(String playerDim, BlockPos playerPos, int max) {
        List<Place> sorted = new ArrayList<>(places);
        sorted.sort((a, b) -> Double.compare(score(b, playerDim, playerPos), score(a, playerDim, playerPos)));
        List<String> out = new ArrayList<>();
        for (Place p : sorted.subList(0, Math.min(max, sorted.size()))) {
            String where = p.dimension().equals(playerDim)
                ? Math.round(Math.sqrt(p.pos().getSquaredDistance(playerPos))) + " блоков от игрока"
                : p.dimension();
            out.add(p.name() + " (" + where + ", день " + p.day() + ": " + p.event() + ")");
        }
        return out;
    }

    private static double score(Place p, String dim, BlockPos pos) {
        double s = p.importance();
        if (p.dimension().equals(dim)) {
            s += Math.max(0.0, 5.0 - Math.sqrt(p.pos().getSquaredDistance(pos)) / 64.0);
        }
        return s;
    }

    public void write(NbtCompound nbt) {
        NbtList list = new NbtList();
        for (Place p : places) {
            NbtCompound c = new NbtCompound();
            c.putString("N", p.name());
            c.putString("D", p.dimension());
            c.putLong("P", p.pos().asLong());
            c.putLong("Day", p.day());
            c.putString("E", p.event());
            c.putInt("I", p.importance());
            list.add(c);
        }
        nbt.put("Places", list);
    }

    public void read(NbtCompound nbt) {
        places.clear();
        NbtList list = nbt.getList("Places", NbtElement.COMPOUND_TYPE);
        for (int i = 0; i < list.size(); i++) {
            NbtCompound c = list.getCompound(i);
            places.add(new Place(c.getString("N"), c.getString("D"), BlockPos.fromLong(c.getLong("P")), c.getLong("Day"), c.getString("E"), c.getInt("I")));
        }
    }
}
