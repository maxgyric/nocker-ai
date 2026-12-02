package com.theneru.knocker.ai;

import com.theneru.knocker.entity.KnockerEntity;
import com.theneru.knocker.entity.KnockerNav;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryKey;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/**
 * Facts about the world, read on the server thread right before a request.
 * The prompt tells the model to talk about places and its own state only from these lines,
 * which is what stops "I'm right next to you" while Knocker is in another dimension.
 */
public final class WorldSnapshot {
    private WorldSnapshot() {
    }

    public static String dimensionName(RegistryKey<World> key) {
        if (key == World.OVERWORLD) {
            return "Верхний мир";
        }
        if (key == World.NETHER) {
            return "Незер";
        }
        if (key == World.END) {
            return "Энд";
        }
        return key.getValue().toString();
    }

    public static boolean sameDimension(Entity a, Entity b) {
        return a.getWorld().getRegistryKey() == b.getWorld().getRegistryKey();
    }

    public static List<String> capture(KnockerEntity knocker, PlayerEntity player) {
        List<String> out = new ArrayList<>();
        World world = player.getWorld();
        long tod = world.getTimeOfDay();
        long day = tod / 24000L + 1L;
        int t = (int) (tod % 24000L);
        String part = t < 1000 ? "рассвет" : t < 6000 ? "утро" : t < 11000 ? "день" : t < 13000 ? "вечер" : t < 23000 ? "ночь" : "рассвет";
        String weather = world.isThundering() ? "гроза" : world.isRaining() ? "дождь" : "ясно";
        out.add("Время: игровой день " + day + ", " + part + "; погода: " + weather + ".");

        out.add("Игрок: " + where(player) + "; здоровье " + Math.round(player.getHealth()) + "/20, сытость "
            + player.getHungerManager().getFoodLevel() + "/20; в руке: " + held(player.getMainHandStack()) + ".");

        if (knocker.isAway()) {
            out.add("Ты: сейчас далеко, бродишь сам по себе и вернёшься позже. Игрок тебя не видит, ты не рядом.");
        } else {
            out.add("Ты: " + where(knocker) + ".");
            if (sameDimension(knocker, player)) {
                int dist = Math.round(knocker.distanceTo(player));
                int dy = (int) Math.round(knocker.getY() - player.getY());
                String height = Math.abs(dy) < 3 ? "" : dy > 0 ? ", ты выше на " + dy : ", ты ниже на " + (-dy);
                String sight = knocker.canSee(player) ? "ты видишь игрока" : "между вами препятствия, ты не видишь игрока";
                String near = dist <= 4 ? "вы стоите рядом" : dist <= 16 ? "недалеко" : dist <= 48 ? "на расстоянии" : "далеко";
                out.add("Расстояние до игрока: " + dist + " блоков (" + near + height + "), " + sight + ".");
            } else {
                out.add("Вы в РАЗНЫХ измерениях: ты не рядом с игроком и не можешь к нему подойти.");
            }
            out.add("Сейчас ты: " + activity(knocker) + ".");
        }

        BlockPos home = knocker.getHomePos();
        out.add(home == null ? "Дом игрока: ты пока не знаешь, где он." : "Дом игрока: знаешь, примерно в " + Math.round(Math.sqrt(home.getSquaredDistance(player.getBlockPos()))) + " блоках от игрока.");

        Map<String, Integer> hostiles = new LinkedHashMap<>();
        for (Entity e : world.getOtherEntities(player, player.getBoundingBox().expand(16.0), e -> e instanceof Monster && e.isAlive())) {
            hostiles.merge(Registries.ENTITY_TYPE.getId(e.getType()).getPath(), 1, Integer::sum);
        }
        if (!hostiles.isEmpty()) {
            StringBuilder sb = new StringBuilder("Враждебные мобы рядом с игроком: ");
            hostiles.forEach((k, v) -> sb.append(k).append(v > 1 ? " ×" + v : "").append(", "));
            out.add(sb.substring(0, sb.length() - 2) + ".");
        }
        return out;
    }

    private static String where(Entity e) {
        BlockPos p = e.getBlockPos();
        World w = e.getWorld();
        String biome = w.getBiome(p).getKey().map(k -> k.getValue().getPath()).orElse("?");
        String under = w.isSkyVisible(p.up()) ? "под открытым небом" : p.getY() < 50 ? "под землёй" : "под крышей или в пещере";
        return dimensionName(w.getRegistryKey()) + ", x=" + p.getX() + " y=" + p.getY() + " z=" + p.getZ() + ", биом " + biome + ", " + under;
    }

    private static String held(ItemStack stack) {
        if (stack.isEmpty()) {
            return "ничего";
        }
        var id = Registries.ITEM.getId(stack.getItem());
        // Items from other mods: the model cannot know them, so give the namespace and the in-game name.
        String name = id.getNamespace().equals("minecraft") ? id.getPath() : id + " «" + stack.getName().getString() + "»";
        return name + (stack.getCount() > 1 ? " ×" + stack.getCount() : "");
    }

    private static String activity(KnockerEntity k) {
        if (k.getGuard().isFighting()) {
            return "сражаешься с мобом";
        }
        if (k.getGames().isBusy()) {
            return "играешь с игроком в игру";
        }
        if (k.getActions().isSitting()) {
            return "сидишь";
        }
        if (k.getMood().isSulking()) {
            return "обижен и стоишь отвернувшись";
        }
        KnockerNav.Mode mode = k.getNav().getMode();
        return switch (mode) {
            case COME -> "идёшь к игроку";
            case ESCORT -> "ведёшь игрока к месту";
            case HOME -> "идёшь к дому игрока";
            case FOLLOW -> "идёшь следом за игроком";
            case STAY -> "стоишь на месте и ждёшь";
            case HAND -> "идёшь рядом, держа игрока за руку";
            default -> k.getNavigation().isIdle() ? "стоишь и наблюдаешь" : "куда-то идёшь сам";
        };
    }
}
