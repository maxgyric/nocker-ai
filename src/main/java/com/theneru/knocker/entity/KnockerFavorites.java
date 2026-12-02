package com.theneru.knocker.entity;

import com.theneru.knocker.KnockerMemoryStore;
import com.theneru.knocker.util.KnockerMessages;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.Map.Entry;
import net.minecraft.item.Item;
import net.minecraft.item.Items;

public final class KnockerFavorites {
    private static final Map<String, Item> FLOWERS = new LinkedHashMap<>();
    private static final Map<String, Item> FOOD = new LinkedHashMap<>();

    private KnockerFavorites() {
    }

    private static void f(Map<String, Item> map, String stem, Item item) {
        map.put(KnockerMessages.fold(stem), item);
    }

    private static Item match(Map<String, Item> map, String answer) {
        if (answer == null) {
            return null;
        } else {
            for (String w : KnockerMessages.normalize(answer).split(" ")) {
                String f = KnockerMessages.fold(w);

                for (Entry<String, Item> e : map.entrySet()) {
                    if (f.startsWith(e.getKey())) {
                        return e.getValue();
                    }
                }
            }

            return null;
        }
    }

    public static Item flower(UUID player) {
        return match(FLOWERS, KnockerMemoryStore.facts(player).get("flower"));
    }

    public static Item food(UUID player) {
        return match(FOOD, KnockerMemoryStore.facts(player).get("food"));
    }

    static {
        f(FLOWERS, "орхиде", Items.BLUE_ORCHID);
        f(FLOWERS, "тюльпан", Items.RED_TULIP);
        f(FLOWERS, "ромашк", Items.OXEYE_DAISY);
        f(FLOWERS, "одуванч", Items.DANDELION);
        f(FLOWERS, "васил", Items.CORNFLOWER);
        f(FLOWERS, "ландыш", Items.LILY_OF_THE_VALLEY);
        f(FLOWERS, "подсолнух", Items.SUNFLOWER);
        f(FLOWERS, "сирен", Items.LILAC);
        f(FLOWERS, "пион", Items.PEONY);
        f(FLOWERS, "роз", Items.ROSE_BUSH);
        f(FLOWERS, "мак", Items.POPPY);
        f(FLOWERS, "гвозд", Items.PINK_TULIP);
        f(FLOWERS, "хризантем", Items.AZURE_BLUET);
        f(FLOWERS, "лили", Items.LILY_OF_THE_VALLEY);
        f(FLOWERS, "сакур", Items.PINK_PETALS);
        f(FLOWERS, "лаванд", Items.ALLIUM);
        f(FOOD, "хлеб", Items.BREAD);
        f(FOOD, "бутер", Items.BREAD);
        f(FOOD, "пицц", Items.BREAD);
        f(FOOD, "торт", Items.CAKE);
        f(FOOD, "печеньк", Items.COOKIE);
        f(FOOD, "печень", Items.COOKIE);
        f(FOOD, "пирог", Items.PUMPKIN_PIE);
        f(FOOD, "яблок", Items.APPLE);
        f(FOOD, "яблоч", Items.APPLE);
        f(FOOD, "стейк", Items.COOKED_BEEF);
        f(FOOD, "мяс", Items.COOKED_BEEF);
        f(FOOD, "шашлык", Items.COOKED_BEEF);
        f(FOOD, "курин", Items.COOKED_CHICKEN);
        f(FOOD, "куриц", Items.COOKED_CHICKEN);
        f(FOOD, "наггетс", Items.COOKED_CHICKEN);
        f(FOOD, "рыб", Items.COOKED_SALMON);
        f(FOOD, "суши", Items.COOKED_SALMON);
        f(FOOD, "ролл", Items.COOKED_SALMON);
        f(FOOD, "картош", Items.BAKED_POTATO);
        f(FOOD, "картофел", Items.BAKED_POTATO);
        f(FOOD, "морков", Items.GOLDEN_CARROT);
        f(FOOD, "арбуз", Items.MELON_SLICE);
        f(FOOD, "дын", Items.MELON_SLICE);
        f(FOOD, "мёд", Items.HONEY_BOTTLE);
        f(FOOD, "суп", Items.MUSHROOM_STEW);
        f(FOOD, "борщ", Items.BEETROOT_SOUP);
        f(FOOD, "свёкл", Items.BEETROOT_SOUP);
        f(FOOD, "ягод", Items.SWEET_BERRIES);
        f(FOOD, "клубник", Items.SWEET_BERRIES);
        f(FOOD, "малин", Items.SWEET_BERRIES);
        f(FOOD, "шоколад", Items.COOKIE);
        f(FOOD, "сладк", Items.COOKIE);
        f(FOOD, "конфет", Items.COOKIE);
        f(FOOD, "молок", Items.MILK_BUCKET);
    }
}
